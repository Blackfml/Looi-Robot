package com.looi.app.wake

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.looi.app.mic.MicCoordinator
import com.looi.app.mic.MicState
import com.looi.app.util.LooiLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File

class WakeWordService : Service() {

    private val main = Handler(Looper.getMainLooper())
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var stateJob: Job? = null
    private var recognizer: SpeechRecognizer? = null
    private var running = false
    private var recognizing = false
    private var lastWakeAt = 0L
    private var lastRestartAt = 0L

    @Volatile private var offlineActive = false
    @Volatile private var offlineThread: Thread? = null
    @Volatile private var wakePausedUntil = 0L
    @Volatile private var wakeMicHeld = false
    private var voskModel: Model? = null
    private var voskRecognizer: Recognizer? = null
    private var audioRecord: AudioRecord? = null

    private val restartRunnable = Runnable { startRecognitionIfReady() }
    private val wakeCooldownRunnable = Runnable {
        if (running && MicCoordinator.state.value == MicState.WAKE && !wakeMicHeld) {
            markWakeMicHeld(true)
            resumeAfterYield()
        }
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            stopSelf()
            return START_NOT_STICKY
        }
        try {
            val notification = buildNotification()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (error: Exception) {
            LooiLog.e("Wake", "Falha ao iniciar serviço em primeiro plano", error)
            stopSelf()
            return START_NOT_STICKY
        }
        running = true
        LooiLog.i("Wake", "Serviço de palavra-chave iniciado")
        observeMicState()
        main.post { startOfflineOrFallback() }
        return START_STICKY
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val ch = NotificationChannel(CHANNEL_ID, "Palavra-chave LOOI", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Escuta local da palavra-chave LOOI"
                    setShowBadge(false)
                }
                nm.createNotificationChannel(ch)
            }
        }
    }

    private fun buildNotification(): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("LOOI está ouvindo")
            .setContentText("Diga “LOOI” e fale comigo sem abrir o chat")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setSilent(true)
            .build()
    }

    private fun observeMicState() {
        stateJob?.cancel()
        stateJob = serviceScope.launch {
            MicCoordinator.state.collect { state ->
                if (!running) return@collect
                if (state == MicState.WAKE) {
                    if (!wakeMicHeld) {
                        markWakeMicHeld(true)
                        resumeAfterYield()
                    }
                } else if (wakeMicHeld) {
                    releaseMicForYield()
                    markWakeMicHeld(false)
                }
            }
        }
    }

    private fun markWakeMicHeld(held: Boolean) {
        wakeMicHeld = held
        MicCoordinator.setWakeMicHeld(held)
    }

    private fun shouldHoldWakeMic(): Boolean =
        running && wakeMicHeld && MicCoordinator.state.value == MicState.WAKE &&
            System.currentTimeMillis() >= wakePausedUntil

    private fun startOfflineOrFallback() {
        if (!running) return
        val active = offlineThread
        if (active != null && active.isAlive) return
        val hasModel = WakeModelFiles.installedDir(filesDir) != null || WakeModelFiles.assetSource(assets) != null
        if (hasModel) {
            LooiLog.i("Wake", "Modelo offline disponível; usando Vosk")
            offlineActive = true
            val t = Thread({ runOfflineRecognizer() }, "looi-vosk-wake")
            offlineThread = t
            t.start()
        } else {
            LooiLog.w("Wake", "Modelo offline ausente; usando reconhecimento do sistema")
            startRecognitionIfReady()
        }
    }

    private fun createAudioRecord(): AudioRecord? {
        val minBuf = AudioRecord.getMinBufferSize(16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val bufferSize = maxOf(minBuf.coerceAtLeast(4096), 8192)
        val record = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            16000,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            bufferSize * 2
        )
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            LooiLog.w("Wake", "AudioRecord não inicializou para a palavra-chave")
            try { record.release() } catch (_: Exception) {}
            return null
        }
        return record
    }

    private fun runOfflineRecognizer() {
        offlineActive = true
        var fallback = false
        try {
            val dir: File = WakeModelFiles.install(assets, filesDir) ?: run {
                fallback = true
                return
            }
            var failures = 0
            while (running && !Thread.currentThread().isInterrupted) {
                var model: Model? = null
                var rec: Recognizer? = null
                var record: AudioRecord? = null
                try {
                    model = Model(dir.absolutePath)
                    rec = Recognizer(model, 16000f, WakePhraseMatcher.WAKE_GRAMMAR)
                    voskModel = model
                    voskRecognizer = rec
                    record = createAudioRecord() ?: throw IllegalStateException("AudioRecord não inicializou")
                    audioRecord = record
                    record.startRecording()
                    val buf = ShortArray(2048)
                    var readErrors = 0
                    while (running && !Thread.currentThread().isInterrupted) {
                        if (!shouldHoldWakeMic()) {
                            stopRecording(record)
                            while (running && !Thread.currentThread().isInterrupted && !shouldHoldWakeMic()) {
                                try { Thread.sleep(60) } catch (_: InterruptedException) {
                                    Thread.currentThread().interrupt()
                                    break
                                }
                            }
                            if (!running || Thread.currentThread().isInterrupted) break
                            try {
                                record.startRecording()
                            } catch (_: Exception) {
                                break
                            }
                            readErrors = 0
                            continue
                        }
                        val n = record.read(buf, 0, buf.size)
                        if (n <= 0) {
                            readErrors++
                            if (readErrors >= 6) throw IllegalStateException("Falha de leitura do microfone")
                            try { Thread.sleep((40L * readErrors).coerceAtMost(300)) } catch (_: InterruptedException) {
                                Thread.currentThread().interrupt()
                                break
                            }
                            continue
                        }
                        readErrors = 0
                        if (!shouldHoldWakeMic()) continue
                        val complete = rec.acceptWaveForm(buf, n)
                        val json = if (complete) rec.result else rec.partialResult
                        val text = try { JSONObject(json).optString("text", "") } catch (_: Exception) { "" }
                        if (text.isNotBlank()) handleCandidates(listOf(text))
                    }
                    failures = 0
                } catch (_: Throwable) {
                    if (!running || Thread.currentThread().isInterrupted) break
                    failures++
                } finally {
                    if (audioRecord === record) audioRecord = null
                    try { record?.stop() } catch (_: Exception) {}
                    try { record?.release() } catch (_: Exception) {}
                    if (voskRecognizer === rec) voskRecognizer = null
                    try { rec?.close() } catch (_: Exception) {}
                    if (voskModel === model) voskModel = null
                    try { model?.close() } catch (_: Exception) {}
                }
                if (!running || Thread.currentThread().isInterrupted) break
                if (failures >= 4) {
                    LooiLog.w("Wake", "Vosk falhou 4 vezes; alternando para reconhecimento do sistema")
                    fallback = true
                    break
                }
                try {
                    Thread.sleep((500L * failures).coerceAtMost(3000))
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                    break
                }
            }
        } catch (_: Throwable) {
            fallback = true
        } finally {
            offlineActive = false
            main.post { if (running && fallback) startRecognitionIfReady() }
        }
    }

    private fun startRecognitionIfReady() {
        if (!running || offlineActive) return
        if (!shouldHoldWakeMic()) return
        val now = System.currentTimeMillis()
        if (now - lastRestartAt < 400L) return
        lastRestartAt = now
        if (recognizing) return
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            LooiLog.w("Wake", "Reconhecimento do sistema indisponível; tentando de novo")
            scheduleRestart(2500)
            return
        }
        try {
            if (recognizer == null) recognizer = SpeechRecognizer.createSpeechRecognizer(this).also { it.setRecognitionListener(listener) }
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR")
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "pt-BR")
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 900L)
            }
            recognizing = true
            recognizer?.startListening(intent)
        } catch (_: Exception) {
            recognizing = false
            scheduleRestart(1500)
        }
    }

    private fun scheduleRestart(delayMs: Long = 400) {
        if (offlineActive) return
        main.removeCallbacks(restartRunnable)
        main.postDelayed(restartRunnable, delayMs)
    }

    private fun stopRecording(record: AudioRecord) {
        try {
            if (record.recordingState == AudioRecord.RECORDSTATE_RECORDING) record.stop()
        } catch (_: Exception) {
        }
    }

    private fun releaseMicForYield() {
        try { audioRecord?.let { stopRecording(it) } } catch (_: Exception) {}
        try {
            if (recognizing) recognizer?.cancel()
        } catch (_: Exception) {}
        recognizing = false
        main.removeCallbacks(restartRunnable)
    }

    private fun resumeAfterYield() {
        if (!running) return
        if (offlineActive) return
        if (!shouldHoldWakeMic()) return
        main.removeCallbacks(restartRunnable)
        main.postDelayed(restartRunnable, 80L)
    }

    private fun handleCandidates(texts: List<String>) {
        val now = System.currentTimeMillis()
        if (!shouldHoldWakeMic() || now - lastWakeAt < 2200L) return
        val hit = texts.any { WakePhraseMatcher.matches(it) }
        if (hit) {
            LooiLog.i("Wake", "Palavra-chave detectada")
            lastWakeAt = now
            wakePausedUntil = now + 1600L
            try { audioRecord?.let { stopRecording(it) } } catch (_: Exception) {}
            try { recognizer?.cancel() } catch (_: Exception) {}
            recognizing = false
            main.removeCallbacks(restartRunnable)
            markWakeMicHeld(false)
            val intent = Intent(ACTION_WAKE).setPackage(packageName).putExtra(EXTRA_WAKE_TEXT, texts.firstOrNull().orEmpty())
            sendBroadcast(intent)
            main.removeCallbacks(wakeCooldownRunnable)
            main.postDelayed(wakeCooldownRunnable, 1600)
        }
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onPartialResults(partialResults: Bundle?) {
            val list = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION) ?: return
            handleCandidates(list)
        }
        override fun onResults(results: Bundle?) {
            recognizing = false
            val list = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            if (!list.isNullOrEmpty()) handleCandidates(list)
            if (shouldHoldWakeMic()) scheduleRestart(400)
        }
        override fun onError(error: Int) {
            recognizing = false
            if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                stopSelf(); return
            }
            if (!shouldHoldWakeMic()) return
            val delay = when (error) {
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> {
                    try { recognizer?.destroy() } catch (_: Exception) {}
                    recognizer = null
                    1400L
                }
                SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> 1800L
                else -> 500L
            }
            scheduleRestart(delay)
        }
        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        stopSelf()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        LooiLog.i("Wake", "Serviço de palavra-chave encerrado")
        running = false
        if (instance === this) instance = null
        stateJob?.cancel()
        stateJob = null
        serviceScope.cancel()
        markWakeMicHeld(false)
        main.removeCallbacks(restartRunnable)
        main.removeCallbacks(wakeCooldownRunnable)
        main.removeCallbacksAndMessages(null)
        offlineThread?.interrupt()
        offlineThread = null
        try { audioRecord?.stop() } catch (_: Exception) {}
        try { audioRecord?.release() } catch (_: Exception) {}
        audioRecord = null
        try { recognizer?.cancel() } catch (_: Exception) {}
        try { recognizer?.destroy() } catch (_: Exception) {}
        recognizer = null
        recognizing = false
        offlineActive = false
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_WAKE = "com.looi.app.WAKE_WORD"
        const val EXTRA_WAKE_TEXT = "wake_text"
        const val ACTION_START = "com.looi.app.action.WAKE_START"
        const val ACTION_STOP = "com.looi.app.action.WAKE_STOP"
        private const val CHANNEL_ID = "looi_wake"
        private const val NOTIFICATION_ID = 9950

        @Volatile
        private var instance: WakeWordService? = null

        fun start(context: Context) {
            try {
                val i = Intent(context, WakeWordService::class.java).setAction(ACTION_START)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(i) else context.startService(i)
            } catch (_: Exception) {}
        }

        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, WakeWordService::class.java))
            } catch (_: Exception) {}
        }
    }
}
