package com.looi.app.pc

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Handler
import android.os.Looper
import android.util.Base64
import com.looi.app.model.PcConnectionState
import com.looi.app.model.PcLocalFlags
import com.looi.app.model.PcMode
import com.looi.app.model.PcMonitor
import com.looi.app.model.PcPairing
import com.looi.app.model.PcStatus
import com.looi.app.model.PcWatchFrame
import com.looi.app.model.ScreenResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.X509TrustManager
import kotlin.math.pow

class PcBridgeClient(private val context: Context) {
    private val main = Handler(Looper.getMainLooper())
    private val pending = ConcurrentHashMap<String, CompletableDeferred<ScreenResult>>()
    private var socket: WebSocket? = null
    private var client: OkHttpClient? = null
    private var current: PcPairing? = null
    private var wantConnected = false
    private var reconnectAttempt = 0
    private var reconnectRunnable: Runnable? = null
    private var authSentAt = 0L
    private var nsdManager: NsdManager? = null
    private var discoveryListener: NsdManager.DiscoveryListener? = null
    private var selectedMonitorId: Int? = null

    private val _state = MutableStateFlow(PcConnectionState.DISCONNECTED)
    val state: StateFlow<PcConnectionState> = _state.asStateFlow()
    private val _status = MutableStateFlow(PcStatus())
    val status: StateFlow<PcStatus> = _status.asStateFlow()
    private val _monitors = MutableStateFlow<List<PcMonitor>>(emptyList())
    val monitors: StateFlow<List<PcMonitor>> = _monitors.asStateFlow()
    private val _latencyMs = MutableStateFlow(-1)
    val latencyMs: StateFlow<Int> = _latencyMs.asStateFlow()
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()
    private val _watchFrame = MutableStateFlow<PcWatchFrame?>(null)
    val watchFrame: StateFlow<PcWatchFrame?> = _watchFrame.asStateFlow()
    private val _incomingChat = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val incomingChat: SharedFlow<String> = _incomingChat.asSharedFlow()

    fun connect(pairing: PcPairing) {
        wantConnected = true
        current = pairing
        selectedMonitorId = null
        reconnectAttempt = 0
        _error.value = null
        openSocket(pairing)
    }

    fun disconnect() {
        wantConnected = false
        cancelReconnect()
        stopNsd()
        pending.values.forEach { it.complete(ScreenResult.Error("Conexão encerrada.")) }
        pending.clear()
        try { socket?.close(1000, "LOOI desconectou") } catch (_: Exception) {}
        socket = null
        _state.value = PcConnectionState.DISCONNECTED
        _status.value = PcStatus()
        _monitors.value = emptyList()
        _latencyMs.value = -1
    }

    fun selectMonitor(id: Int) { selectedMonitorId = id }

    private fun openSocket(pairing: PcPairing) {
        cancelReconnect()
        try { socket?.cancel() } catch (_: Exception) {}
        _state.value = PcConnectionState.CONNECTING
        val scheme = if (pairing.tls) "wss" else "ws"
        val url = "$scheme://${pairing.host}:${pairing.port}/ws"
        val builder = OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .pingInterval(20, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
        if (pairing.tls) {
            val pin = parseFingerprint(pairing.fingerprint)
            if (pin == null || pin.size != 32) {
                _error.value = "Fingerprint TLS inválido no pareamento."
                _state.value = PcConnectionState.ERROR
                return
            }
            try {
                val tm = PinningTrustManager(pin)
                val ssl = SSLContext.getInstance("TLS").apply { init(null, arrayOf<X509TrustManager>(tm), SecureRandom()) }
                builder.sslSocketFactory(ssl.socketFactory, tm).hostnameVerifier { _, _ -> true }
            } catch (e: Exception) {
                _error.value = "Falha ao configurar TLS: ${e.message}"
                _state.value = PcConnectionState.ERROR
                return
            }
        }
        val ok = builder.build()
        client = ok
        authSentAt = System.nanoTime()
        val ws = ok.newWebSocket(Request.Builder().url(url).build(), object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                if (current !== pairing) return
                val auth = JSONObject().put("type", "auth").put("token", pairing.token).toString()
                webSocket.send(auth)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                if (current !== pairing) return
                handleMessage(text)
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                try { webSocket.close(1000, null) } catch (_: Exception) {}
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (current !== pairing) return
                onSocketLost("Conexão fechada pelo PC ($code)")
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (current !== pairing) return
                _error.value = "Falha no PC: ${t.message ?: "rede indisponível"}"
                onSocketLost(_error.value ?: "Falha")
            }
        })
        socket = ws
    }

    private fun onSocketLost(message: String) {
        socket = null
        pending.values.forEach { it.complete(ScreenResult.Error(message)) }
        pending.clear()
        if (!wantConnected) {
            _state.value = PcConnectionState.DISCONNECTED
            return
        }
        _state.value = PcConnectionState.ERROR
        scheduleReconnect()
    }

    private fun scheduleReconnect() {
        cancelReconnect()
        val pairing = current ?: return
        reconnectAttempt++
        val delayMs = (1500.0 * 1.7.pow((reconnectAttempt - 1).coerceAtMost(5))).toLong().coerceAtMost(20_000L)
        if (reconnectAttempt >= 2) discoverLan(pairing)
        reconnectRunnable = Runnable {
            val p = current ?: return@Runnable
            if (wantConnected) openSocket(p)
        }.also { main.postDelayed(it, delayMs) }
    }

    private fun cancelReconnect() {
        reconnectRunnable?.let { main.removeCallbacks(it) }
        reconnectRunnable = null
    }

    private fun handleMessage(text: String) {
        try {
            val o = JSONObject(text)
            when (o.optString("type")) {
                "hello_ok" -> {
                    val ms = ((System.nanoTime() - authSentAt) / 1_000_000L).toInt().coerceAtLeast(0)
                    _latencyMs.value = ms
                    reconnectAttempt = 0
                    _error.value = null
                    val arr = o.optJSONArray("monitors") ?: JSONArray()
                    val list = ArrayList<PcMonitor>()
                    for (i in 0 until arr.length()) {
                        val m = arr.optJSONObject(i) ?: continue
                        list.add(PcMonitor(m.optInt("id", i + 1), m.optInt("w", 0), m.optInt("h", 0), m.optBoolean("primary", false)))
                    }
                    _monitors.value = list
                    val paused = o.optBoolean("paused", false)
                    _state.value = if (paused) PcConnectionState.PAUSED else PcConnectionState.CONNECTED
                }
                "pc_status" -> {
                    val s = PcStatus(
                        app = o.optString("app", ""), title = o.optString("title", ""),
                        idleSec = o.optInt("idleSec", 0), blocked = o.optBoolean("blocked", false),
                        paused = o.optBoolean("paused", false), monitorId = o.optInt("monitorId", 1)
                    )
                    _status.value = s
                    _state.value = when {
                        s.paused -> PcConnectionState.PAUSED
                        s.blocked -> PcConnectionState.BLOCKED
                        else -> PcConnectionState.CONNECTED
                    }
                }
                "pc_watch" -> {
                    val raw = try { Base64.decode(o.optString("data", ""), Base64.DEFAULT) } catch (_: Exception) { ByteArray(0) }
                    if (raw.isNotEmpty()) {
                        _watchFrame.value = PcWatchFrame(raw, o.optInt("width", 0), o.optInt("height", 0), o.optLong("at", System.currentTimeMillis()))
                    }
                }
                "screen_frame" -> {
                    val id = o.optString("requestId", "")
                    val d = pending.remove(id) ?: return
                    val raw = try { Base64.decode(o.optString("data", ""), Base64.DEFAULT) } catch (_: Exception) { ByteArray(0) }
                    if (raw.isEmpty()) d.complete(ScreenResult.Error("Frame vazio recebido do PC."))
                    else d.complete(ScreenResult.Frame(raw, o.optInt("width", 0), o.optInt("height", 0), o.optBoolean("changed", true)))
                }
                "screen_blocked" -> {
                    val id = o.optString("requestId", "")
                    val d = pending.remove(id) ?: return
                    d.complete(ScreenResult.Blocked(o.optString("reason", "janela_privada")))
                }
                "looi_chat" -> {
                    val text = o.optString("text", "").trim()
                    if (text.isNotBlank()) _incomingChat.tryEmit(text)
                }
                "error" -> {
                    val message = o.optString("message", "Erro no PC Agent.")
                    val id = o.optString("requestId", "")
                    if (id.isNotBlank()) pending.remove(id)?.complete(ScreenResult.Error(message))
                    _error.value = message
                }
            }
        } catch (e: Exception) {
            _error.value = "Mensagem inválida do PC: ${e.message}"
        }
    }

    private fun send(o: JSONObject): Boolean = try { socket?.send(o.toString()) == true } catch (_: Exception) { false }

    fun sendReply(text: String): Boolean {
        val clean = text.replace(Regex("\\s+"), " ").trim().take(600)
        if (clean.isBlank()) return false
        return send(JSONObject().put("type", "looi_reply").put("text", clean))
    }

    suspend fun requestScreen(maxWidth: Int, quality: Int, focusActiveWindow: Boolean): ScreenResult {
        if (_state.value != PcConnectionState.CONNECTED && _state.value != PcConnectionState.BLOCKED) {
            return ScreenResult.Error("PC não está conectado.")
        }
        val id = UUID.randomUUID().toString()
        val deferred = CompletableDeferred<ScreenResult>()
        pending[id] = deferred
        val monitorId = selectedMonitorId ?: _monitors.value.firstOrNull { it.primary }?.id ?: _monitors.value.firstOrNull()?.id ?: 1
        val msg = JSONObject().apply {
            put("type", "request_screen"); put("requestId", id); put("monitorId", monitorId)
            put("maxWidth", maxWidth); put("quality", quality)
            put("mode", if (focusActiveWindow) "active_window" else "full_or_active_window")
            put("focusActiveWindow", focusActiveWindow)
        }
        if (!send(msg)) {
            pending.remove(id)
            return ScreenResult.Error("Não consegui enviar o pedido ao PC.")
        }
        val result = withTimeoutOrNull(12_000L) { deferred.await() }
        pending.remove(id)
        return result ?: ScreenResult.Error("O PC demorou demais para responder.")
    }

    fun applyWatchMode(flags: PcLocalFlags, paused: Boolean = false, enabled: Boolean = flags.mode == PcMode.WATCH && !paused) {
        send(JSONObject().apply {
            put("type", "set_watch_mode"); put("enabled", enabled)
            put("intervalSec", flags.watchIntervalSec.coerceIn(30, 300)); put("minDiffBits", 10)
        })
    }

    fun setPaused(paused: Boolean) {
        if (send(JSONObject().put("type", "set_paused").put("paused", paused))) {
            if (_state.value == PcConnectionState.CONNECTED && paused) _state.value = PcConnectionState.PAUSED
            if (!paused && _state.value == PcConnectionState.PAUSED) _state.value = PcConnectionState.CONNECTED
        }
    }

    fun clipboardSet(text: String): Boolean = send(JSONObject().put("type", "clipboard_set").put("text", text.take(4000)))

    fun mediaControl(action: String): Boolean {
        if (action !in setOf("play_pause", "next", "prev", "vol_up", "vol_down", "mute")) return false
        return send(JSONObject().put("type", "media_control").put("action", action))
    }

    fun openUrl(url: String): Boolean {
        if (!url.startsWith("https://")) return false
        return send(JSONObject().put("type", "open_url").put("url", url))
    }

    private fun discoverLan(pairing: PcPairing) {
        try {
            val nm = context.getSystemService(Context.NSD_SERVICE) as? NsdManager ?: return
            nsdManager = nm
            if (discoveryListener != null) return
            val listener = object : NsdManager.DiscoveryListener {
                override fun onDiscoveryStarted(regType: String) {}
                override fun onServiceFound(service: NsdServiceInfo) {
                    if (!service.serviceType.contains("_looi-pc")) return
                    try {
                        @Suppress("DEPRECATION")
                        nm.resolveService(service, object : NsdManager.ResolveListener {
                            override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
                            override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                                @Suppress("DEPRECATION")
                                val host = serviceInfo.host?.hostAddress ?: return
                                val cur = current ?: return
                                if (host.isNotBlank() && host != cur.host) {
                                    val updated = cur.copy(host = host)
                                    current = updated
                                    runCatching { com.looi.app.data.PcPairingStore(context).save(updated) }
                                    if (wantConnected) openSocket(updated)
                                }
                            }
                        })
                    } catch (_: Exception) {}
                }
                override fun onServiceLost(service: NsdServiceInfo) {}
                override fun onDiscoveryStopped(serviceType: String) {}
                override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) { stopNsd() }
                override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) { stopNsd() }
            }
            discoveryListener = listener
            @Suppress("DEPRECATION")
            nm.discoverServices("_looi-pc._tcp.", NsdManager.PROTOCOL_DNS_SD, listener)
        } catch (_: Exception) {
        }
    }

    private fun stopNsd() {
        try {
            discoveryListener?.let { nsdManager?.stopServiceDiscovery(it) }
        } catch (_: Exception) {}
        discoveryListener = null
        nsdManager = null
    }

    private class PinningTrustManager(private val pin: ByteArray) : X509TrustManager {
        override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
        override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
            val cert = chain?.firstOrNull() ?: throw java.security.cert.CertificateException("Sem certificado do PC.")
            val digest = MessageDigest.getInstance("SHA-256").digest(cert.encoded)
            if (!MessageDigest.isEqual(digest, pin)) {
                throw java.security.cert.CertificateException("Fingerprint do PC não confere. Pareamento recusado.")
            }
        }
        override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
    }

    companion object {
        fun parseFingerprint(raw: String): ByteArray? {
            val s = raw.trim().removePrefix("SHA256:").removePrefix("sha256:").trim()
            if (s.isEmpty()) return null
            if (Regex("[0-9a-fA-F]{64}").matches(s)) {
                return ByteArray(32) { i -> s.substring(i * 2, i * 2 + 2).toInt(16).toByte() }
            }
            return try {
                Base64.decode(s, Base64.DEFAULT).takeIf { it.size == 32 }
                    ?: Base64.decode(s, Base64.URL_SAFE or Base64.NO_WRAP).takeIf { it.size == 32 }
            } catch (_: Exception) { null }
        }
    }
}
