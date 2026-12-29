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
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File
import java.io.FileOutputStream
import java.text.Normalizer

class WakeWordService : Service() {

    private val main = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var running = false
    private var recognizing = false
    private var lastWakeAt = 0L
    private var lastRestartAt = 0L

    @Volatile private var offlineActive = false
    @Volatile private var offlineThread: Thread? = null
    @Volatile private var yieldMicUntil = 0L
    private var voskModel: Model? = null
    private var voskRecognizer: Recognizer? = null
    private var audioRecord: AudioRecord? = null

    private val restartRunnable = Runnable { startRecognitionIfReady() }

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
        } catch (_: Exception) {
            stopSelf()
            return START_NOT_STICKY
        }
        running = true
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
            .setContentText("Diga “LOOI” para me chamar")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setSilent(true)
            .build()
    }

    private fun modelDir(): File {
        val a = File(filesDir, "vosk-model")
        if (File(a, "am/final.mdl").exists() || File(a, "final.mdl").exists()) return a
        val b = File(filesDir, "vosk-model-small-pt-0.3")
        if (File(b, "am/final.mdl").exists() || File(b, "final.mdl").exists()) return b
        return a
    }

    private fun copyAssetDir(assetPath: String, targetDir: File): Boolean {
        return try {
            val children = assets.list(assetPath) ?: return false
            if (children.isEmpty()) return false
            targetDir.mkdirs()
            var ok = false
            children.forEach { child ->
                val full = "$assetPath/$child"
                val nested = assets.list(full)
                if (!nested.isNullOrEmpty()) {
                    ok = copyAssetDir(full, File(targetDir, child)) || ok
                } else {
                    ok = copyAssetFile(full, File(targetDir, child)) || ok
                }
            }
            ok
        } catch (_: Exception) {
            false
        }
    }

    private fun copyAssetFile(assetPath: String, out: File): Boolean = try {
        out.parentFile?.mkdirs()
        assets.open(assetPath).use { input -> FileOutputStream(out).use { output -> input.copyTo(output) } }
        true
    } catch (_: Exception) {
        false
    }

    private fun startOfflineOrFallback() {
        if (!running) return
        val active = offlineThread
        if (active != null && active.isAlive) return
        val hasAssets = try { !assets.list("vosk-model").isNullOrEmpty() || !assets.list("vosk-model-small-pt-0.3").isNullOrEmpty() } catch (_: Exception) { false }
        if (modelDir().let { File(it, "am/final.mdl").exists() || File(it, "final.mdl").exists() } || hasAssets) {
            val t = Thread({ runOfflineRecognizer() }, "looi-vosk-wake")
            offlineThread = t
            t.start()
        } else {
            startRecognitionIfReady()
        }
    }

    private fun runOfflineRecognizer() {
        try {
            var dir = modelDir()
            val ready = File(dir, "am/final.mdl").exists() || File(dir, "final.mdl").exists()
            if (!ready) {
                val source = when {
                    !assets.list("vosk-model").isNullOrEmpty() -> "vosk-model"
                    !assets.list("vosk-model-small-pt-0.3").isNullOrEmpty() -> "vosk-model-small-pt-0.3"
                    else -> null
                }
                if (source != null) {
                    dir = File(filesDir, "vosk-model")
                    dir.mkdirs()
                    copyAssetDir(source, dir)
                }
            }
            if (!running) return
            if (!File(dir, "am/final.mdl").exists() && !File(dir, "final.mdl").exists()) {
                main.post { if (running) startRecognitionIfReady() }
                return
            }
            val model = Model(dir.absolutePath)
            val rec = Recognizer(model, 16000f)
            voskModel = model
            voskRecognizer = rec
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
                try { record.release() } catch (_: Exception) {}
                main.post { if (running) startRecognitionIfReady() }
                return
            }
            audioRecord = record
            offlineActive = true
            record.startRecording()
            val buf = ShortArray(2048)
            while (running && !Thread.currentThread().isInterrupted) {
                if (assistantBusy || System.currentTimeMillis() < yieldMicUntil) {
                    stopRecording(record)
                    while (running && !Thread.currentThread().isInterrupted &&
                        (assistantBusy || System.currentTimeMillis() < yieldMicUntil)) {
                        try { Thread.sleep(60) } catch (_: InterruptedException) { Thread.currentThread().interrupt(); break }
                    }
                    if (!running || Thread.currentThread().isInterrupted) break
                    Thread.sleep(120)
                    try {
                        record.startRecording()
                    } catch (_: Exception) {
                        break
                    }
                    continue
                }
                val n = record.read(buf, 0, buf.size)
                if (n <= 0) {
                    try { Thread.sleep(30) } catch (_: InterruptedException) { Thread.currentThread().interrupt(); break }
                    continue
                }
                if (assistantBusy || System.currentTimeMillis() < yieldMicUntil) continue
                val complete = rec.acceptWaveForm(buf, n)
                val json = if (complete) rec.result else rec.partialResult
                val text = try { JSONObject(json).optString("text", "") } catch (_: Exception) { "" }
                if (text.isNotBlank()) handleCandidates(listOf(text))
            }
        } catch (_: Throwable) {
            main.post { if (running) { offlineActive = false; startRecognitionIfReady() } }
        } finally {
            offlineActive = false
            try { audioRecord?.stop() } catch (_: Exception) {}
            try { audioRecord?.release() } catch (_: Exception) {}
            audioRecord = null
            try { voskRecognizer?.close() } catch (_: Exception) {}
            voskRecognizer = null
            try { voskModel?.close() } catch (_: Exception) {}
            voskModel = null
        }
    }

    private fun startRecognitionIfReady() {
        if (!running || offlineActive) return
        if (assistantBusy) {
            main.removeCallbacks(restartRunnable)
            main.postDelayed(restartRunnable, 700)
            return
        }
        val now = System.currentTimeMillis()
        if (now - lastRestartAt < 500L) return
        lastRestartAt = now
        if (recognizing) return
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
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

    private fun scheduleRestart(delayMs: Long = 500) {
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

    private fun releaseMicForAssistant() {
        yieldMicUntil = System.currentTimeMillis() + 600L
        try { audioRecord?.let { stopRecording(it) } } catch (_: Exception) {}
        try {
            if (recognizing) {
                recognizer?.cancel()
            }
        } catch (_: Exception) {}
        recognizing = false
        main.removeCallbacks(restartRunnable)
    }

    private fun resumeAfterAssistant() {
        if (!running) return
        if (offlineActive) return
        main.removeCallbacks(restartRunnable)
        main.postDelayed(restartRunnable, 260)
    }

    private fun handleCandidates(texts: List<String>) {
        if (assistantBusy) return
        val now = System.currentTimeMillis()
        if (now - lastWakeAt < 2200L) return
        val hit = texts.any { containsWake(it) }
        if (hit) {
            lastWakeAt = now
            yieldMicUntil = now + 1600L
            try { audioRecord?.let { stopRecording(it) } } catch (_: Exception) {}
            try { recognizer?.cancel() } catch (_: Exception) {}
            recognizing = false
            val intent = Intent(ACTION_WAKE).setPackage(packageName).putExtra(EXTRA_WAKE_TEXT, texts.firstOrNull().orEmpty())
            sendBroadcast(intent)
            scheduleRestart(1600)
        }
    }

    private fun containsWake(raw: String): Boolean {
        val norm = Normalizer.normalize(raw.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
            .replace(Regex("[^a-z0-9\\s]"), " ").replace(Regex("\\s+"), " ").trim()
        if (norm.isEmpty()) return false
        val tokens = norm.split(" ")
        if (tokens.any { it == "looi" || it == "lui" || it == "luoi" || it == "looy" }) return true
        return norm.contains("ei looi") || norm.contains("oi looi") || norm.contains("ei lui") || norm.contains("oi lui") ||
            norm.contains("ei robo") || norm.contains("oi robo") || norm.contains("looi robô")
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
            scheduleRestart(400)
        }
        override fun onError(error: Int) {
            recognizing = false
            if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                stopSelf(); return
            }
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
        running = false
        if (instance === this) instance = null
        main.removeCallbacksAndMessages(null)
        offlineThread?.interrupt()
        offlineThread = null
        try { audioRecord?.stop() } catch (_: Exception) {}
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
        var assistantBusy: Boolean = false
            private set

        @Volatile
        private var instance: WakeWordService? = null

        fun setAssistantBusy(busy: Boolean) {
            if (assistantBusy == busy) return
            assistantBusy = busy
            if (busy) instance?.releaseMicForAssistant() else instance?.resumeAfterAssistant()
        }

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
