package com.looi.app.alarm

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.IBinder
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.looi.app.R
import com.looi.app.data.SettingsStore
import com.looi.app.data.TtsCache
import com.looi.app.engine.GeminiClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

class AlarmSpeechService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    private var tts: TextToSpeech? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        val buildBriefing = intent.getBooleanExtra(EXTRA_BUILD_BRIEFING, false)
        val forcedText = intent.getStringExtra(EXTRA_TEXT)?.trim().orEmpty()
        val kind = intent.getStringExtra(EXTRA_KIND) ?: KIND_ALARM
        if (!buildBriefing && forcedText.isBlank()) {
            stopSelf()
            return START_NOT_STICKY
        }
        try {
            val notification = NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_launcher)
                .setContentTitle(if (kind == KIND_BRIEFING) "LOOI trazendo seu briefing" else "LOOI está falando")
                .setContentText("Prepare-se para ouvir...")
                .setOngoing(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setSilent(true)
                .build()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (_: Exception) {
            stopSelf()
            return START_NOT_STICKY
        }
        job?.cancel()
        job = scope.launch {
            try {
                val text = if (buildBriefing) BriefingComposer.compose(this@AlarmSpeechService) else forcedText
                if (kind == KIND_BRIEFING && text.isNotBlank()) {
                    sendBroadcast(
                        Intent(ReminderScheduler.ACTION_BRIEFING_FIRED).setPackage(packageName)
                            .putExtra("briefing_text", text)
                    )
                }
                if (text.isNotBlank()) speakNow(text)
            } catch (_: Throwable) {
            } finally {
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private suspend fun speakNow(text: String) {
        val settings = SettingsStore(this).load()
        val style = "calm, warm and clear, pt-BR morning alarm"
        var pcm: ByteArray? = null
        var rate = 24_000
        if (settings.charonVoice && settings.hasKey) {
            val voice = com.looi.app.engine.GeminiVoices.normalize(settings.voiceName)
            val cache = TtsCache(this)
            val cached = cache.get(text, style, voice, 24_000)
            if (cached != null && cached.isNotEmpty()) {
                pcm = cached
            } else {
                runCatching {
                    withContext(Dispatchers.IO) { GeminiClient.speak(settings.apiKey, text, style, voice) }
                }.onSuccess { audio ->
                    pcm = audio.pcm
                    rate = audio.sampleRate
                    runCatching { cache.put(text, audio.pcm, style, voice, audio.sampleRate) }
                }
            }
        }
        if (pcm != null && pcm!!.isNotEmpty()) {
            playPcm(pcm!!, rate)
        } else {
            speakWithAndroidTts(text)
        }
    }

    private suspend fun playPcm(pcm: ByteArray, sampleRate: Int) {
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val focus = audioManager?.requestAudioFocus(
            null, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT
        )
        var track: AudioTrack? = null
        try {
            val minBuf = AudioTrack.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT).coerceAtLeast(4096)
            track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(maxOf(pcm.size, minBuf * 2))
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            track.write(pcm, 0, pcm.size)
            track.play()
            val ms = (pcm.size.toLong() * 1000L / (sampleRate.toLong() * 2L)).coerceAtMost(180_000L)
            delay(ms + 250L)
        } finally {
            try { track?.stop() } catch (_: Exception) {}
            try { track?.release() } catch (_: Exception) {}
            if (focus == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
                try { audioManager?.abandonAudioFocus(null) } catch (_: Exception) {}
            }
        }
    }

    private suspend fun speakWithAndroidTts(text: String) {
        val initialized = CountDownLatch(1)
        val ref = AtomicReference<TextToSpeech?>()
        val engine = TextToSpeech(applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) ref.get()?.let { e ->
                runCatching {
                    e.setLanguage(Locale("pt", "BR"))
                    e.setPitch(0.92f)
                    e.setSpeechRate(1.0f)
                }
            }
            initialized.countDown()
        }
        ref.set(engine)
        tts = engine
        try {
            if (!initialized.await(6, TimeUnit.SECONDS)) return
            runCatching {
                engine.setLanguage(Locale("pt", "BR"))
                engine.setPitch(0.92f)
                engine.setSpeechRate(1.0f)
            }
            val done = CountDownLatch(1)
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) { done.countDown() }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) { done.countDown() }
            })
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "looi_alarm")
            done.await(120, TimeUnit.SECONDS)
        } catch (_: Exception) {
        } finally {
            runCatching { engine.stop() }
            runCatching { engine.shutdown() }
            tts = null
        }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(CHANNEL_ID, "Fala de alarmes e briefing", NotificationManager.IMPORTANCE_LOW).apply {
                        description = "Serviço que fala lembretes e o briefing com o app fechado"
                        setShowBadge(false)
                    }
                )
            }
        }
    }

    override fun onDestroy() {
        job?.cancel()
        scope.cancel()
        runCatching { tts?.stop() }
        runCatching { tts?.shutdown() }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val EXTRA_TEXT = "speech_text"
        const val EXTRA_KIND = "speech_kind"
        const val EXTRA_BUILD_BRIEFING = "build_briefing"
        const val KIND_ALARM = "alarm"
        const val KIND_BRIEFING = "briefing"
        private const val CHANNEL_ID = "looi_alarm_speech"
        private const val NOTIFICATION_ID = 9960

        fun speakText(context: Context, text: String, kind: String = KIND_ALARM) {
            if (text.isBlank()) return
            try {
                val i = Intent(context, AlarmSpeechService::class.java).apply {
                    putExtra(EXTRA_TEXT, text)
                    putExtra(EXTRA_KIND, kind)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(i) else context.startService(i)
            } catch (_: Exception) {
            }
        }

        fun speakBriefing(context: Context) {
            try {
                val i = Intent(context, AlarmSpeechService::class.java).apply {
                    putExtra(EXTRA_BUILD_BRIEFING, true)
                    putExtra(EXTRA_KIND, KIND_BRIEFING)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(i) else context.startService(i)
            } catch (_: Exception) {
            }
        }
    }
}
