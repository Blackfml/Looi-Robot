package com.looi.app.viewmodel

import android.content.Context
import com.looi.app.engine.GeminiLiveClient
import com.looi.app.util.LooiLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal class LiveSessionManager(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onExecuteTool: suspend (name: String, argsJson: String) -> String,
    private val onUsage: (calls: Int, seconds: Int) -> Unit,
    private val onUserActivity: () -> Unit,
    private val onStateChanged: () -> Unit
) {
    private val _active = MutableStateFlow(false)
    val active: StateFlow<Boolean> = _active.asStateFlow()
    private val _status = MutableStateFlow("")
    val status: StateFlow<String> = _status.asStateFlow()
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()
    private val _amplitude = MutableStateFlow(0f)
    val amplitude: StateFlow<Float> = _amplitude.asStateFlow()
    private val _userText = MutableStateFlow("")
    val userText: StateFlow<String> = _userText.asStateFlow()
    private val _aiText = MutableStateFlow("")
    val aiText: StateFlow<String> = _aiText.asStateFlow()
    private val _elapsed = MutableStateFlow(0)
    val elapsed: StateFlow<Int> = _elapsed.asStateFlow()

    private var client: GeminiLiveClient? = null
    private var startedAt = 0L
    @Volatile
    private var lastActivityAt = 0L
    private var elapsedRecorded = false

    fun clearError() {
        _error.value = null
    }

    fun reportError(message: String) {
        _error.value = message
    }

    fun start(apiKey: String, models: List<String>, systemPrompt: String, voiceName: String) {
        if (_active.value) return
        clearError()
        _userText.value = ""
        _aiText.value = ""
        _amplitude.value = 0f
        _status.value = "Conectando..."
        _elapsed.value = 0
        _active.value = true
        startedAt = System.currentTimeMillis()
        lastActivityAt = startedAt
        elapsedRecorded = false
        LooiLog.i("Live", "Iniciando sessão ao vivo (${models.size} modelos)")
        var clientRef: GeminiLiveClient? = null
        val created = GeminiLiveClient(
            context = context,
            apiKey = apiKey,
            models = models,
            systemPrompt = systemPrompt,
            onReady = { model ->
                _status.value = "Ao vivo • $model"
                _error.value = null
                LooiLog.i("Live", "Sessão ao vivo pronta: $model")
            },
            onAudioAmplitude = { amp -> if (_active.value) _amplitude.value = amp.coerceIn(0f, 1f) },
            onUserTranscript = { text ->
                if (text.isNotBlank()) {
                    _userText.value = text.take(300)
                    markActivity()
                    onUserActivity()
                }
            },
            onModelTranscript = { text ->
                if (text.isNotBlank()) {
                    _aiText.value = text.take(600)
                    markActivity()
                }
            },
            onActivity = { markActivity() },
            onError = { message ->
                if (_active.value) _error.value = message
                LooiLog.w("Live", "Erro/aviso do Modo Ao Vivo: $message")
            },
            onClosed = { reason ->
                if (client === clientRef) {
                    client = null
                    if (_active.value) {
                        _active.value = false
                        _amplitude.value = 0f
                        _status.value = ""
                        recordOnce()
                        _error.value = reason
                        LooiLog.w("Live", "Sessão ao vivo encerrada: $reason")
                        onStateChanged()
                    }
                }
            },
            onToolCall = { _, name, args, respond ->
                markActivity()
                scope.launch {
                    val result = onExecuteTool(name, args)
                    respond(result)
                }
            },
            voiceName = voiceName
        )
        clientRef = created
        client = created
        onStateChanged()
        created.connect()
    }

    fun stop(message: String? = null) {
        val current = client
        client = null
        val wasActive = _active.value
        _active.value = false
        _amplitude.value = 0f
        _status.value = ""
        if (wasActive) recordOnce()
        if (message != null) _error.value = message
        if (wasActive) LooiLog.i("Live", "Sessão ao vivo interrompida")
        try {
            current?.close()
        } catch (error: Exception) {
            LooiLog.w("Live", "Falha ao fechar cliente ao vivo: ${error.message.orEmpty()}")
        }
        onStateChanged()
    }

    fun updateElapsed() {
        if (!_active.value) return
        _elapsed.value = ((System.currentTimeMillis() - startedAt) / 1000L).toInt().coerceAtLeast(0)
    }

    fun isIdleOver(timeoutMs: Long, now: Long = System.currentTimeMillis()): Boolean =
        _active.value && now - lastActivityAt > timeoutMs

    fun stopIfIdle(timeoutMs: Long, message: String): Boolean {
        if (!isIdleOver(timeoutMs)) return false
        stop(message)
        return true
    }

    fun sendVideoFrame(jpeg: ByteArray) {
        if (_active.value) client?.sendVideoFrame(jpeg)
    }

    private fun markActivity() {
        lastActivityAt = System.currentTimeMillis()
    }

    private fun recordOnce() {
        if (elapsedRecorded) return
        elapsedRecorded = true
        val seconds = ((System.currentTimeMillis() - startedAt) / 1000L).toInt().coerceAtLeast(1)
        onUsage(1, seconds)
    }
}
