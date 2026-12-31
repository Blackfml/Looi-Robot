package com.looi.app.engine

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.os.Handler
import android.os.Looper
import android.util.Base64
import androidx.core.content.ContextCompat
import com.looi.app.util.LooiLog
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.sqrt

class GeminiLiveClient(
    private val context: Context,
    apiKey: String,
    private val models: List<String>,
    private val systemPrompt: String,
    private val onReady: (String) -> Unit,
    private val onAudioAmplitude: (Float) -> Unit,
    private val onUserTranscript: (String) -> Unit,
    private val onModelTranscript: (String) -> Unit,
    private val onActivity: () -> Unit,
    private val onError: (String) -> Unit,
    private val onClosed: (String) -> Unit,
    private val onToolCall: (id: String, name: String, argsJson: String, respond: (String) -> Unit) -> Unit,
    private val voiceName: String = "Charon"
) {
    private val key = apiKey.trim()
    private val main = Handler(Looper.getMainLooper())
    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .build()
    @Volatile private var ws: WebSocket? = null
    private var modelIndex = 0
    @Volatile private var ready = false
    @Volatile private var closed = false
    private var reconnects = 0
    @Volatile private var resizeHandle: String? = null
    private val micRunning = AtomicBoolean(false)
    private var micThread: Thread? = null
    private var record: AudioRecord? = null
    private val playbackLock = Any()
    private var playbackQueue: LinkedBlockingQueue<PlaybackCommand>? = null
    private var playbackThread: Thread? = null
    @Volatile private var playbackEpoch = 0L
    private var sessionStart = 0L
    private var lastGoAway = false
    private var socketGeneration = 0
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val focusRequest: AudioFocusRequest by lazy {
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setOnAudioFocusChangeListener { }
            .build()
    }
    private var hasFocus = false

    fun connect() {
        closed = false
        openSocket()
    }

    fun close() {
        closed = true
        LooiLog.i("LiveClient", "Fechando sessão ao vivo")
        abandonFocus()
        stopMic()
        try { ws?.close(1000, "LOOI encerrou o modo ao vivo") } catch (_: Exception) {}
        ws = null
        releaseTrack()
        onClosed("Sessão ao vivo encerrada.")
    }

    private fun currentModel(): String = models.getOrElse(modelIndex) { models.last() }

    private fun openSocket() {
        if (closed) return
        if (key.isBlank()) { onError("Configure a chave Gemini para usar o Modo Ao Vivo."); return }
        ready = false
        stopMic()
        releaseTrack()
        val generation = ++socketGeneration
        lastGoAway = false
        val model = currentModel()
        val url = "${GeminiLiveProtocol.ENDPOINT}?key=$key"
        LooiLog.i("LiveClient", "Abrindo socket ao vivo no modelo $model")
        sessionStart = System.currentTimeMillis()
        ws = client.newWebSocket(Request.Builder().url(url).build(), object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                if (generation != socketGeneration || closed) return
                webSocket.send(buildSetup(model).toString())
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                if (generation != socketGeneration || closed) return
                handleMessage(text)
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                try { webSocket.close(1000, null) } catch (_: Exception) {}
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (generation != socketGeneration || closed || lastGoAway) return
                val wasReady = ready
                markDisconnected()
                if (!wasReady && modelIndex + 1 < models.size) {
                    val failed = currentModel()
                    modelIndex++
                    LooiLog.w("LiveClient", "Modelo $failed fechou antes de ficar pronto (code=$code)")
                    onError("Modelo ao vivo indisponível ($failed: ${reason.ifBlank { "conexão fechada" }}). Tentando ${currentModel()}...")
                    openSocket()
                } else if (reconnects < 3) {
                    reconnects++
                    onError("Conexão ao vivo encerrada. Reconectando...")
                    scheduleReconnect(1200L * reconnects, generation)
                } else {
                    closed = true
                    LooiLog.w("LiveClient", "Socket fechado sem reconexão (code=$code)")
                    abandonFocus()
                    stopMic()
                    releaseTrack()
                    onClosed("Modo Ao Vivo encerrado: ${reason.ifBlank { "queda de conexão" }}")
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (generation != socketGeneration || closed || lastGoAway) return
                val wasReady = ready
                markDisconnected()
                if (!wasReady && modelIndex + 1 < models.size) {
                    val failed = currentModel()
                    modelIndex++
                    LooiLog.w("LiveClient", "Falha no modelo $failed: ${t.javaClass.simpleName}")
                    onError("Falha no $failed: ${t.message ?: "rede"}. Tentando ${currentModel()}...")
                    openSocket()
                    return
                }
                if (reconnects < 3) {
                    reconnects++
                    onError("Queda no Modo Ao Vivo (${t.message ?: "rede"}). Reconectando...")
                    scheduleReconnect(1500L * reconnects, generation)
                } else {
                    closed = true
                    LooiLog.e("LiveClient", "Socket falhou definitivamente", t)
                    abandonFocus()
                    stopMic()
                    releaseTrack()
                    onClosed("Modo Ao Vivo encerrado: ${t.message ?: "sem conexão"}")
                }
            }
        })
    }

    private fun buildSetup(model: String): JSONObject =
        GeminiLiveProtocol.buildSetup(
            model = model,
            systemPrompt = systemPrompt,
            voiceName = voiceName,
            handle = resizeHandle,
            functionDeclarations = functionDeclarations()
        )

    private fun markDisconnected() {
        ready = false
        stopMic()
        onAudioAmplitude(0f)
    }

    private fun functionDeclarations(): JSONArray {
        fun decl(name: String, desc: String, props: JSONObject = JSONObject(), required: List<String> = emptyList()) = JSONObject().apply {
            put("name", name); put("description", desc)
            put("parameters", JSONObject().apply {
                put("type", "OBJECT"); put("properties", props)
                if (required.isNotEmpty()) put("required", JSONArray(required))
            })
        }
        fun str(desc: String) = JSONObject().put("type", "STRING").put("description", desc)
        fun bool(desc: String) = JSONObject().put("type", "BOOLEAN").put("description", desc)
        fun num(desc: String) = JSONObject().put("type", "NUMBER").put("description", desc)
        return JSONArray().apply {
            put(decl("create_reminder", "Cria um lembrete falado com hora.", JSONObject().put("title", str("Título")).put("when", str("Quando: HH:mm, amanhã 08:00 ou dd/MM HH:mm")).put("repeatDaily", bool("Repetir todo dia")), listOf("title", "when")))
            put(decl("list_reminders", "Lista lembretes ativos."))
            put(decl("complete_reminder", "Conclui um lembrete pelo id.", JSONObject().put("id", num("Id do lembrete")), listOf("id")))
            put(decl("delete_reminder", "Apaga um lembrete pelo id.", JSONObject().put("id", num("Id do lembrete")), listOf("id")))
            put(decl("save_memory", "Salva uma memória sobre o usuário.", JSONObject().put("text", str("Fato curto")), listOf("text")))
            put(decl("forget_memory", "Esquece uma memória que contenha o texto.", JSONObject().put("text", str("Trecho da memória")), listOf("text")))
            put(decl("get_weather", "Consulta clima real da cidade.", JSONObject().put("city", str("Cidade opcional"))))
            put(decl("get_news", "Consulta manchetes do Brasil, cidade ou tema.", JSONObject().put("scope", str("BRASIL, CIDADE ou TEMA")).put("topic", str("NATION, BUSINESS, TECHNOLOGY, ENTERTAINMENT, SPORTS, SCIENCE ou HEALTH"))))
            put(decl("set_mood", "Muda o humor visual do LOOI.", JSONObject().put("mood", str("Humor")), listOf("mood")))
            put(decl("look_at_camera", "Olha a câmera e responde sobre a cena.", JSONObject().put("question", str("Pergunta sobre a câmera")), listOf("question")))
            put(decl("take_photo", "Tira uma foto com contagem regressiva."))
            put(decl("read_text_from_camera", "Lê texto visível pela câmera via OCR offline."))
            put(decl("play_game", "Abre um mini-jogo."))
            put(decl("inspect_pc_screen", "Pede ao PC uma captura para responder sobre a tela.", JSONObject().put("question", str("Pergunta")).put("focusActiveWindow", bool("Focar janela ativa")), listOf("question")))
            put(decl("look_at_phone_screen", "Olha a tela do celular do usuário e responde sobre ela (requer autorização de captura ativa).", JSONObject().put("question", str("Pergunta sobre a tela do celular")), listOf("question")))
            put(decl("music_control", "Controla o player de música do celular.", JSONObject().put("action", str("play_pause, next, previous, stop ou choose")), listOf("action")))
            put(decl("get_pc_status", "Retorna app e título da janela ativa do PC (sem imagem)."))
            put(decl("send_to_pc_clipboard", "Copia texto para o clipboard do PC (se permitido).", JSONObject().put("text", str("Texto")), listOf("text")))
            put(decl("pc_media_control", "Controla mídia do PC (se permitido).", JSONObject().put("action", str("play_pause|next|prev|vol_up|vol_down|mute")), listOf("action")))
            put(decl("open_url_on_pc", "Abre uma URL https no PC (se permitido).", JSONObject().put("url", str("URL https")), listOf("url")))
        }
    }

    private fun handleMessage(text: String) {
        onActivity()
        try {
            val o = JSONObject(text)
            if (o.has("setupComplete")) {
                ready = true; reconnects = 0; lastGoAway = false
                LooiLog.i("LiveClient", "Setup completo no modelo ${currentModel()}")
                requestFocus()
                startOutputTrack()
                onReady(currentModel())
                startMic()
                return
            }
            o.optJSONObject("sessionResumptionUpdate")?.let { u ->
                if (u.optBoolean("resumable", true)) u.optString("newHandle", "").takeIf { it.isNotBlank() }?.let { resizeHandle = it }
            }
            if (o.has("goAway") && !lastGoAway) {
                lastGoAway = true
                ready = false
                LooiLog.i("LiveClient", "GoAway recebido; renovando sessão")
                stopMic()
                if (reconnects < 3) {
                    reconnects++
                    onError("Sessão ao vivo vai renovar (GoAway). Reconectando com resumo...")
                    try { ws?.close(1000, "goaway") } catch (_: Exception) {}
                    scheduleReconnect(500L, socketGeneration)
                } else {
                    closed = true
                    abandonFocus()
                    stopMic()
                    releaseTrack()
                    onClosed("Modo Ao Vivo encerrado após renovações demais.")
                }
            }
            val tool = o.optJSONObject("toolCall")
            if (tool != null) {
                val calls = tool.optJSONArray("functionCalls") ?: JSONArray()
                for (i in 0 until calls.length()) {
                    val c = calls.optJSONObject(i) ?: continue
                    val id = c.optString("id", "")
                    val name = c.optString("name", "")
                    val args = c.optJSONObject("args")?.toString() ?: "{}"
                    if (name.isNotBlank()) {
                        onToolCall(id, name, args) { result ->
                            sendToolResponse(id, name, result)
                        }
                    }
                }
            }
            val sc = o.optJSONObject("serverContent")
            if (sc != null) {
                val interrupted = sc.optBoolean("interrupted", false)
                if (interrupted) handleInterrupted()
                sc.optJSONObject("inputTranscription")?.optString("text")?.takeIf { it.isNotBlank() }?.let(onUserTranscript)
                sc.optJSONObject("outputTranscription")?.optString("text")?.takeIf { it.isNotBlank() }?.let(onModelTranscript)
                val parts = sc.optJSONObject("modelTurn")?.optJSONArray("parts")
                if (parts != null && !interrupted) {
                    for (i in 0 until parts.length()) {
                        val p = parts.optJSONObject(i) ?: continue
                        p.optString("text", "").takeIf { it.isNotBlank() }?.let(onModelTranscript)
                        val data = p.optJSONObject("inlineData")?.optString("data", "").orEmpty()
                        if (data.isNotBlank()) playAudioChunk(data)
                    }
                }
            }
        } catch (e: Exception) {
            onError("Mensagem ao vivo inválida: ${e.message}")
        }
    }

    private fun scheduleReconnect(delayMs: Long, generation: Int) {
        main.postDelayed({ if (!closed && generation == socketGeneration) openSocket() }, delayMs)
    }

    private fun requestFocus() {
        try {
            if (!hasFocus && audioManager != null) {
                hasFocus = audioManager.requestAudioFocus(focusRequest) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            }
        } catch (_: Exception) {}
    }

    private fun abandonFocus() {
        try {
            if (hasFocus) audioManager?.abandonAudioFocusRequest(focusRequest)
        } catch (_: Exception) {}
        hasFocus = false
    }

    private fun sendToolResponse(id: String, name: String, result: String) {
        val safe = result.take(2000)
        val msg = JSONObject().put("toolResponse", JSONObject().put("functionResponses", JSONArray().put(JSONObject().apply {
            put("id", id); put("name", name)
            put("response", JSONObject().put("result", safe))
        })))
        try { ws?.send(msg.toString()) } catch (_: Exception) {}
    }

    fun sendUserText(text: String) {
        if (!ready) return
        val msg = GeminiLiveProtocol.buildUserTextMessage(text)
        try { ws?.send(msg.toString()) } catch (_: Exception) {}
    }

    fun sendVideoFrame(jpeg: ByteArray) {
        if (!ready) return
        val b64 = Base64.encodeToString(jpeg, Base64.NO_WRAP)
        val msg = JSONObject().put("realtimeInput", JSONObject().put("video", JSONObject().apply {
            put("data", b64); put("mimeType", "image/jpeg")
        }))
        try { ws?.send(msg.toString()) } catch (_: Exception) {}
    }

    private sealed interface PlaybackCommand {
        data class Audio(val pcm: ByteArray, val epoch: Long) : PlaybackCommand
        data object Flush : PlaybackCommand
        data object Stop : PlaybackCommand
    }

    private fun startOutputTrack() {
        synchronized(playbackLock) {
            if (playbackThread?.isAlive == true) return
            val queue = LinkedBlockingQueue<PlaybackCommand>()
            playbackQueue = queue
            playbackThread = Thread({ runPlaybackLoop(queue) }, "looi-live-audio").apply { start() }
        }
    }

    private fun runPlaybackLoop(queue: LinkedBlockingQueue<PlaybackCommand>) {
        var track: AudioTrack? = null
        try {
            val minBuf = AudioTrack.getMinBufferSize(24000, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
            if (minBuf <= 0) return
            val t = AudioTrack.Builder()
                .setAudioAttributes(android.media.AudioAttributes.Builder()
                    .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH).build())
                .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(24000).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setBufferSizeInBytes(maxOf(minBuf, 24000))
                .setTransferMode(AudioTrack.MODE_STREAM).build()
            if (t.state != AudioTrack.STATE_INITIALIZED) { t.release(); return }
            track = t
            t.play()
            while (true) {
                when (val cmd = queue.take()) {
                    is PlaybackCommand.Audio -> {
                        if (cmd.epoch != playbackEpoch) continue
                        var off = 0
                        while (off < cmd.pcm.size) {
                            if (cmd.epoch != playbackEpoch) break
                            val written = t.write(cmd.pcm, off, cmd.pcm.size - off)
                            if (written <= 0) break
                            off += written
                        }
                        if (off > 0 && cmd.epoch == playbackEpoch) reportAmplitude(cmd.pcm)
                    }
                    PlaybackCommand.Flush -> {
                        try { t.pause(); t.flush(); t.play() } catch (_: Exception) {}
                        onAudioAmplitude(0f)
                    }
                    PlaybackCommand.Stop -> break
                }
            }
        } catch (_: Exception) {
        } finally {
            try { track?.stop() } catch (_: Exception) {}
            try { track?.flush() } catch (_: Exception) {}
            try { track?.release() } catch (_: Exception) {}
            onAudioAmplitude(0f)
        }
    }

    private fun reportAmplitude(pcm: ByteArray) {
        var sum = 0.0; var count = 0
        var i = 0
        while (i + 1 < pcm.size) {
            val s = ((pcm[i + 1].toInt() shl 8) or (pcm[i].toInt() and 0xFF)).toShort().toInt()
            sum += s.toDouble() * s; count++; i += 2
        }
        if (count > 0) onAudioAmplitude((sqrt(sum / count) / 32768.0).toFloat().coerceIn(0f, 1f))
    }

    private fun playAudioChunk(base64: String) {
        try {
            val pcm = Base64.decode(base64, Base64.DEFAULT)
            if (pcm.isEmpty()) return
            val queue = playbackQueue ?: return
            queue.offer(PlaybackCommand.Audio(pcm, playbackEpoch))
        } catch (_: Exception) {
        }
    }

    private fun handleInterrupted() {
        playbackEpoch++
        playbackQueue?.clear()
        playbackQueue?.offer(PlaybackCommand.Flush)
        onAudioAmplitude(0f)
    }

    private fun releaseTrack() {
        val queue: LinkedBlockingQueue<PlaybackCommand>?
        val thread: Thread?
        synchronized(playbackLock) {
            playbackEpoch++
            queue = playbackQueue
            thread = playbackThread
            playbackQueue = null
            playbackThread = null
        }
        queue?.clear()
        queue?.offer(PlaybackCommand.Stop)
        try { if (thread != null && thread !== Thread.currentThread()) thread.join(800) } catch (_: Exception) {}
        onAudioAmplitude(0f)
    }

    @SuppressLint("MissingPermission")
    private fun startMic() {
        if (closed || micRunning.get()) return
        if (ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            onError("Permissão de microfone necessária para o Modo Ao Vivo. O áudio continua tocando.")
            return
        }
        micRunning.set(true)
        micThread = Thread {
            var rec: AudioRecord? = null
            var aec: AcousticEchoCanceler? = null
            try {
                val min = AudioRecord.getMinBufferSize(16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
                rec = AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION, 16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, 6400))
                if (rec.state != AudioRecord.STATE_INITIALIZED) { onError("Não consegui abrir o microfone ao vivo."); return@Thread }
                try { if (AcousticEchoCanceler.isAvailable()) { aec = AcousticEchoCanceler.create(rec.audioSessionId); aec?.enabled = true } } catch (_: Exception) {}
                record = rec
                rec.startRecording()
                val buf = ByteArray(3200)
                while (!closed && micRunning.get() && ready) {
                    val n = rec.read(buf, 0, buf.size)
                    if (n > 0) {
                        val b64 = Base64.encodeToString(buf, 0, n, Base64.NO_WRAP)
                        val msg = JSONObject().put("realtimeInput", JSONObject().put("audio", JSONObject().apply {
                            put("data", b64); put("mimeType", "audio/pcm;rate=16000")
                        }))
                        try { ws?.send(msg.toString()) } catch (_: Exception) {}
                    } else Thread.sleep(20)
                }
            } catch (_: Exception) {
            } finally {
                try { rec?.stop() } catch (_: Exception) {}
                try { rec?.release() } catch (_: Exception) {}
                try { aec?.release() } catch (_: Exception) {}
                record = null
                micRunning.set(false)
            }
        }.apply { name = "looI-live-mic"; start() }
    }

    private fun stopMic() {
        micRunning.set(false)
        try { record?.stop() } catch (_: Exception) {}
        try { micThread?.join(400) } catch (_: Exception) {}
        micThread = null
    }
}
