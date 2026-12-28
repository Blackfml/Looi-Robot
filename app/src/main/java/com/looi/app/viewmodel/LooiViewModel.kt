package com.looi.app.viewmodel

import android.app.Application
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.looi.app.data.BrainStore
import com.looi.app.data.MemoryStore
import com.looi.app.data.SettingsStore
import com.looi.app.data.TtsCache
import com.looi.app.engine.AiAudio
import com.looi.app.engine.AiTurn
import com.looi.app.engine.Brain
import com.looi.app.engine.GeminiClient
import com.looi.app.engine.Personality
import com.looi.app.engine.WeatherService
import com.looi.app.model.AgendaItem
import com.looi.app.model.EconomyMode
import com.looi.app.model.FactCategory
import com.looi.app.model.FactDraft
import com.looi.app.model.LooiBehavior
import com.looi.app.model.LooiMood
import com.looi.app.model.LooiSettings
import com.looi.app.model.MemoryFact
import com.looi.app.model.UsageInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

data class ChatMessage(
    val id: Long,
    val fromUser: Boolean,
    val text: String,
    val ts: Long = 0L
)

data class KeyTestResult(val ok: Boolean, val message: String)

class LooiViewModel(application: Application) : AndroidViewModel(application) {

    private val store = MemoryStore(application)
    private val brainStore = BrainStore(application)
    private val settingsStore = SettingsStore(application)
    private val ttsCache = TtsCache(application)
    private val weatherService by lazy { WeatherService(getApplication()) }
    private val audioManager by lazy {
        getApplication<Application>().getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var ttsInitStarted = false
    private var pendingLocalSpeech: String? = null
    private var audioTrack: AudioTrack? = null
    private var playbackGeneration = 0
    private var audioFocusRequest: AudioFocusRequest? = null

    private val _mood = MutableStateFlow(LooiMood.FELIZ)
    val mood: StateFlow<LooiMood> = _mood.asStateFlow()

    private val _behavior = MutableStateFlow<LooiBehavior?>(null)
    val behavior: StateFlow<LooiBehavior?> = _behavior.asStateFlow()

    private val _phrase = MutableStateFlow("")
    val phrase: StateFlow<String> = _phrase.asStateFlow()

    private val _agenda = MutableStateFlow(store.loadAgenda())
    val agenda: StateFlow<List<AgendaItem>> = _agenda.asStateFlow()

    private val _muted = MutableStateFlow(false)
    val muted: StateFlow<Boolean> = _muted.asStateFlow()

    private val _speaking = MutableStateFlow(false)
    val speaking: StateFlow<Boolean> = _speaking.asStateFlow()

    private val _facts = MutableStateFlow(brainStore.loadFacts())
    val facts: StateFlow<List<MemoryFact>> = _facts.asStateFlow()

    private val _messages = MutableStateFlow(brainStore.loadConversation())
    val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    private val _settings = MutableStateFlow(settingsStore.load())
    val settings: StateFlow<LooiSettings> = _settings.asStateFlow()

    private val _usage = MutableStateFlow(settingsStore.loadUsageToday())
    val usage: StateFlow<UsageInfo> = _usage.asStateFlow()

    private val _thinking = MutableStateFlow(false)
    val thinking: StateFlow<Boolean> = _thinking.asStateFlow()

    private val _aiError = MutableStateFlow<String?>(null)
    val aiError: StateFlow<String?> = _aiError.asStateFlow()

    private val _voiceNotice = MutableStateFlow<String?>(null)
    val voiceNotice: StateFlow<String?> = _voiceNotice.asStateFlow()

    private val _testing = MutableStateFlow(false)
    val testing: StateFlow<Boolean> = _testing.asStateFlow()

    private val _testResult = MutableStateFlow<KeyTestResult?>(null)
    val testResult: StateFlow<KeyTestResult?> = _testResult.asStateFlow()

    private val _testingVoice = MutableStateFlow(false)
    val testingVoice: StateFlow<Boolean> = _testingVoice.asStateFlow()

    private val _voiceTestResult = MutableStateFlow<KeyTestResult?>(null)
    val voiceTestResult: StateFlow<KeyTestResult?> = _voiceTestResult.asStateFlow()

    private var nextMessageId = (_messages.value.maxOfOrNull { it.id } ?: -1L) + 1
    private var nextAgendaId = (_agenda.value.maxOfOrNull { it.id } ?: 0L) + 1
    private var lastInteraction = SystemClock.elapsedRealtime()
    private var lastAiCallAt = 0L
    private var lastSpokenText: String? = null
    private var lastThoughtAt = SystemClock.elapsedRealtime()
    private var thoughtDay = ""
    private var thoughtsToday = 0
    private var thoughtStateLoaded = false
    private var behaviorJob: Job? = null
    private var aiJob: Job? = null
    private var charonJob: Job? = null
    private var weatherJob: Job? = null
    private var playbackJob: Job? = null
    private var sfxJob: Job? = null
    private var charonConsecutiveFails = 0
    private var charonCooldownUntil = 0L

    init {
        loadThoughtState()
        val greeting = Brain.greeting(_settings.value.userName)
        _phrase.value = greeting
        if (_messages.value.isEmpty()) {
            appendMessage(newMessage(false, greeting))
        }
        lastInteraction = SystemClock.elapsedRealtime()
        startAutonomousLoop()
    }

    private fun loadThoughtState() {
        if (thoughtStateLoaded) return
        thoughtStateLoaded = true
        val stored = settingsStore.loadThoughtState()
        val elapsedNow = SystemClock.elapsedRealtime()
        val wallNow = System.currentTimeMillis()
        thoughtDay = stored.day
        thoughtsToday = stored.count
        if (stored.lastAtWall > 0L && wallNow > stored.lastAtWall) {
            val diff = (wallNow - stored.lastAtWall).coerceIn(0L, elapsedNow)
            lastThoughtAt = elapsedNow - diff
        } else {
            lastThoughtAt = elapsedNow
        }
    }

    private fun persistThoughtState(nowElapsed: Long) {
        val today = settingsStore.todayKey()
        if (thoughtDay != today) {
            thoughtDay = today
            thoughtsToday = 0
        }
        val elapsedSince = (SystemClock.elapsedRealtime() - nowElapsed).coerceAtLeast(0L)
        settingsStore.saveThoughtState(thoughtDay, thoughtsToday, System.currentTimeMillis() - elapsedSince)
    }

    private fun nextId(): Long = nextMessageId++

    private fun newMessage(fromUser: Boolean, text: String): ChatMessage =
        ChatMessage(nextId(), fromUser, text, System.currentTimeMillis())

    private fun appendMessage(msg: ChatMessage) {
        val updated = (_messages.value + msg).takeLast(BrainStore.MAX_STORED_MESSAGES)
        _messages.value = updated
        brainStore.saveConversation(updated)
    }

    private fun touch() {
        lastInteraction = SystemClock.elapsedRealtime()
        val today = settingsStore.todayKey()
        if (thoughtDay != today) {
            thoughtDay = today
            thoughtsToday = 0
        }
    }

    // ---------------- Voz local / áudio ----------------

    private fun initTts() {
        if (ttsInitStarted) return
        ttsInitStarted = true
        try {
            tts = TextToSpeech(getApplication()) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    val engine = tts ?: return@TextToSpeech
                    try {
                        var result = engine.setLanguage(Locale("pt", "BR"))
                        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                            result = engine.setLanguage(Locale.getDefault())
                        }
                        if (result != TextToSpeech.LANG_MISSING_DATA && result != TextToSpeech.LANG_NOT_SUPPORTED) {
                            try {
                                engine.voices?.filter { it.locale.language == "pt" }?.let { voices ->
                                    val br = voices.filter { it.locale.country.equals("BR", ignoreCase = true) }
                                    val pool = if (br.isNotEmpty()) br else voices
                                    val male = pool.firstOrNull { v ->
                                        val n = (v.name + " " + v.features.joinToString(" ")).lowercase(Locale.ROOT)
                                        !n.contains("female") && (n.contains("male") || n.contains("-m-") ||
                                            n.contains("_m_") || n.contains("masculin"))
                                    } ?: pool.firstOrNull { it.name.lowercase(Locale.ROOT).contains("-br-") }
                                    if (male != null) {
                                        try {
                                            engine.voice = male
                                        } catch (_: Exception) {
                                        }
                                    }
                                }
                            } catch (_: Exception) {
                            }
                        }
                        engine.setSpeechRate(1.0f)
                        engine.setPitch(0.92f)
                        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                            override fun onStart(utteranceId: String?) {
                                _speaking.value = true
                            }

                            override fun onDone(utteranceId: String?) {
                                if (audioTrack == null && (playbackJob?.isActive != true)) {
                                    _speaking.value = false
                                    abandonAudioFocus()
                                }
                            }

                            @Deprecated("Deprecated in Java")
                            override fun onError(utteranceId: String?) {
                                _speaking.value = false
                            }
                        })
                        ttsReady = true
                        val pending = pendingLocalSpeech
                        pendingLocalSpeech = null
                        if (pending != null && !_muted.value) {
                            try {
                                requestAudioFocus()
                                _speaking.value = true
                                engine.speak(pending, TextToSpeech.QUEUE_FLUSH, null, "looi_${System.currentTimeMillis()}")
                            } catch (_: Exception) {
                                _speaking.value = false
                            }
                        }
                    } catch (_: Exception) {
                        ttsReady = false
                    }
                }
            }
        } catch (_: Exception) {
            tts = null
            ttsReady = false
        }
    }

    private fun speakLocal(text: String) {
        if (_muted.value) return
        val engine = tts
        if (ttsReady && engine != null) {
            try {
                requestAudioFocus()
                _speaking.value = true
                engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "looi_${System.currentTimeMillis()}")
            } catch (_: Exception) {
                _speaking.value = false
            }
        } else {
            pendingLocalSpeech = text
            initTts()
        }
    }

    private fun stopLocalTts() {
        pendingLocalSpeech = null
        try {
            tts?.stop()
        } catch (_: Exception) {
        }
    }

    private fun requestAudioFocus(): Boolean {
        return try {
            val req = audioFocusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setOnAudioFocusChangeListener { }
                .build()
                .also { audioFocusRequest = it }
            audioManager.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        } catch (_: Exception) {
            false
        }
    }

    private fun abandonAudioFocus() {
        try {
            audioFocusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
        } catch (_: Exception) {
        }
    }

    private fun stopAudio() {
        playbackGeneration++
        playbackJob?.cancel()
        playbackJob = null
        sfxJob?.cancel()
        sfxJob = null
        val track = audioTrack
        audioTrack = null
        if (track != null) {
            try {
                track.pause()
            } catch (_: Exception) {
            }
            try {
                track.stop()
            } catch (_: Exception) {
            }
            try {
                track.flush()
            } catch (_: Exception) {
            }
            try {
                track.release()
            } catch (_: Exception) {
            }
        }
        _speaking.value = false
        abandonAudioFocus()
    }

    private fun stopSpeech() {
        charonJob?.cancel()
        charonJob = null
        stopAudio()
        stopLocalTts()
        _speaking.value = false
    }

    private fun playPcm(pcm: ByteArray, sampleRate: Int): Boolean {
        if (pcm.isEmpty()) return false
        stopAudio()
        val rate = if (sampleRate in 8000..96000) sampleRate else 24_000
        val minBuf = try {
            AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        } catch (_: Exception) {
            -1
        }
        if (minBuf <= 0) return false
        val bufSize = max(minBuf, 4096)
        return try {
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(rate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(bufSize)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
            if (track.state != AudioTrack.STATE_INITIALIZED) {
                try {
                    track.release()
                } catch (_: Exception) {
                }
                return false
            }
            val gen = playbackGeneration
            audioTrack = track
            _speaking.value = true
            playbackJob = viewModelScope.launch(Dispatchers.IO) {
                try {
                    requestAudioFocus()
                    track.play()
                    val chunkMax = max(2048, (bufSize / 2)).let { it - (it % 2) }
                    var offset = 0
                    while (offset < pcm.size && gen == playbackGeneration) {
                        val toWrite = minOf(chunkMax, pcm.size - offset)
                        val written = track.write(pcm, offset, toWrite)
                        if (written <= 0) break
                        offset += written
                    }
                    if (gen == playbackGeneration) {
                        val totalFrames = pcm.size / 2
                        val durationMs = totalFrames.toLong() * 1000L / rate
                        val deadline = SystemClock.elapsedRealtime() + durationMs + 2500L
                        while (gen == playbackGeneration && SystemClock.elapsedRealtime() < deadline) {
                            val head = try {
                                track.playbackHeadPosition
                            } catch (_: Exception) {
                                -1
                            }
                            if (head < 0 || head >= totalFrames) break
                            Thread.sleep(25)
                        }
                    }
                } catch (_: Exception) {
                } finally {
                    try {
                        track.stop()
                    } catch (_: Exception) {
                    }
                    try {
                        track.flush()
                    } catch (_: Exception) {
                    }
                    try {
                        track.release()
                    } catch (_: Exception) {
                    }
                    if (audioTrack === track) {
                        audioTrack = null
                        if (gen == playbackGeneration) {
                            _speaking.value = false
                            abandonAudioFocus()
                        }
                    }
                }
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun playRobotChirp() {
        if (_muted.value) return
        stopAudio()
        val gen = playbackGeneration
        sfxJob = viewModelScope.launch(Dispatchers.IO) {
            var track: AudioTrack? = null
            try {
                val sampleRate = 16000
                val count = sampleRate * 220 / 1000
                val pcm = ByteArray(count * 2)
                for (i in 0 until count) {
                    val frac = i.toDouble() / count
                    val env = sin(PI * frac)
                    val freq = 860.0 + 560.0 * frac
                    val t = i.toDouble() / sampleRate
                    val sample = (sin(2.0 * PI * freq * t) * 7500.0 * env).toInt()
                    pcm[i * 2] = (sample and 0xFF).toByte()
                    pcm[i * 2 + 1] = ((sample shr 8) and 0xFF).toByte()
                }
                val minBuf = AudioTrack.getMinBufferSize(
                    sampleRate,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                )
                if (minBuf <= 0 || gen != playbackGeneration) return@launch
                track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(pcm.size)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                if (track.state != AudioTrack.STATE_INITIALIZED) return@launch
                requestAudioFocus()
                val written = track.write(pcm, 0, pcm.size)
                if (written <= 0 || gen != playbackGeneration) return@launch
                _speaking.value = true
                track.play()
                Thread.sleep(260)
            } catch (_: Exception) {
            } finally {
                try {
                    track?.stop()
                } catch (_: Exception) {
                }
                try {
                    track?.release()
                } catch (_: Exception) {
                }
                if (gen == playbackGeneration) {
                    _speaking.value = false
                    abandonAudioFocus()
                }
            }
        }
    }

    private fun speakFallback(clean: String) {
        if (_muted.value) return
        if (_settings.value.neverGoogleVoice) {
            playRobotChirp()
        } else {
            speakLocal(clean)
        }
    }

    private fun charonOnCooldown(): Boolean = SystemClock.elapsedRealtime() < charonCooldownUntil

    private fun resetCharonCooldown() {
        charonConsecutiveFails = 0
        charonCooldownUntil = 0L
    }

    private fun speakOut(text: String, allowApi: Boolean = true) {
        if (_muted.value) return
        val clean = text.replace(Regex("\\s+"), " ").trim()
        if (clean.isEmpty()) return
        lastSpokenText = clean
        stopSpeech()
        val settings = _settings.value
        val moodAtStart = _mood.value
        val style = Personality.ttsStyle(moodAtStart)
        val charonAvailable = settings.charonVoice && settings.aiReady
        if (charonAvailable) {
            val cached = ttsCache.get(clean, style)
            if (cached != null) {
                if (playPcm(cached, 24_000)) return
                speakFallback(clean)
                return
            }
            if (!allowApi) {
                speakFallback(clean)
                return
            }
            if (charonOnCooldown()) {
                _voiceNotice.value = "Voz Charon pausada por 30s depois de falhas seguidas. Use \"Tentar Charon agora\" para liberar."
                speakFallback(clean)
                return
            }
            if (!canReserveTtsCall()) {
                val u = settingsStore.loadUsageToday()
                _usage.value = u
                _voiceNotice.value = "Limite diário de voz Charon atingido (${u.ttsCalls}/${settings.economy.ttsDailyLimit})."
                speakFallback(clean)
                return
            }
            val apiKey = settings.apiKey
            charonJob = viewModelScope.launch {
                try {
                    val audio = withContext(Dispatchers.IO) {
                        GeminiClient.speak(apiKey, clean, Personality.ttsStyle(moodAtStart))
                    }
                    if (_muted.value || !_settings.value.charonVoice) return@launch
                    recordTtsUsage(clean, audio)
                    resetCharonCooldown()
                    _voiceNotice.value = null
                    _aiError.value = null
                    if (audio.sampleRate == 24_000) {
                        ttsCache.put(clean, audio.pcm, style)
                    }
                    if (!playPcm(audio.pcm, audio.sampleRate)) {
                        speakFallback(clean)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (_muted.value) return@launch
                    charonConsecutiveFails++
                    val cooldownActivated = charonConsecutiveFails >= CHARON_FAIL_THRESHOLD
                    if (cooldownActivated) {
                        charonCooldownUntil = SystemClock.elapsedRealtime() + CHARON_COOLDOWN_MS
                    }
                    _voiceNotice.value = "Voz Charon: ${e.message ?: "falha"}" +
                        if (cooldownActivated) ". Pausa de 30s ativada." else "."
                    speakFallback(clean)
                }
            }
            return
        }
        speakFallback(clean)
    }

    private fun canReserveTtsCall(): Boolean {
        val limit = _settings.value.economy.ttsDailyLimit
        return settingsStore.loadUsageToday().ttsCalls < limit
    }

    private fun recordTextUsage(calls: Int, tokensIn: Int, tokensOut: Int) {
        val base = settingsStore.loadUsageToday()
        val updated = base.copy(
            calls = base.calls + calls,
            tokensIn = base.tokensIn + tokensIn,
            tokensOut = base.tokensOut + tokensOut
        )
        _usage.value = updated
        settingsStore.saveUsage(updated)
    }

    private fun recordTtsUsage(calls: Int, tokensIn: Int, tokensOut: Int) {
        val base = settingsStore.loadUsageToday()
        val updated = base.copy(
            ttsCalls = base.ttsCalls + calls,
            ttsTokensIn = base.ttsTokensIn + tokensIn,
            ttsTokensOut = base.ttsTokensOut + tokensOut
        )
        _usage.value = updated
        settingsStore.saveUsage(updated)
    }

    private fun recordTtsUsage(text: String, audio: AiAudio) {
        val tokensIn = (text.length / 4).coerceAtLeast(1)
        val seconds = audio.pcm.size.toDouble() / (2.0 * audio.sampleRate.coerceAtLeast(1))
        val tokensOut = ceil(seconds * 25.0).toInt().coerceAtLeast(1)
        recordTtsUsage(1, tokensIn, tokensOut)
    }

    fun refreshUsage() {
        _usage.value = settingsStore.loadUsageToday()
    }

    private fun canUseAiText(): Boolean {
        val s = _settings.value
        if (!s.aiReady) return false
        if (settingsStore.loadUsageToday().calls >= s.economy.dailyCallLimit) return false
        return true
    }

    private fun canThoughtNow(now: Long): Boolean {
        val mode = _settings.value.economy
        val today = settingsStore.todayKey()
        if (thoughtDay != today) {
            thoughtDay = today
            thoughtsToday = 0
        }
        if (thoughtsToday >= mode.thoughtDailyCap) return false
        if (now - lastThoughtAt < mode.thoughtIntervalMs) return false
        val callLimit = mode.dailyCallLimit
        if (settingsStore.loadUsageToday().calls >= (callLimit * 3) / 4) return false
        return SystemClock.elapsedRealtime() - lastAiCallAt >= 2_000
    }

    private fun buildHistory(turns: Int): List<AiTurn> {
        val raw = _messages.value
            .filter { it.text.isNotBlank() }
            .map { AiTurn(it.fromUser, it.text.take(400)) }
        val out = mutableListOf<AiTurn>()
        raw.takeLast((turns * 2).coerceAtLeast(2)).forEach { t ->
            if (out.isEmpty()) {
                if (t.fromUser) out.add(t)
            } else if (out.last().fromUser == t.fromUser) {
                out[out.size - 1] = t
            } else {
                out.add(t)
            }
        }
        while (out.isNotEmpty() && !out.first().fromUser) out.removeAt(0)
        return out
    }

    private fun applyFacts(drafts: List<FactDraft>): Boolean {
        if (drafts.isEmpty()) return false
        val current = _facts.value
        var id = (current.maxOfOrNull { it.id } ?: 0L) + 1
        val updated = Brain.mergeFacts(current, drafts, { id++ })
        if (updated == current) return false
        _facts.value = updated
        brainStore.saveFacts(updated)
        return true
    }

    private fun cancelAi() {
        aiJob?.cancel()
        aiJob = null
        weatherJob?.cancel()
        weatherJob = null
        _thinking.value = false
    }

    private fun deliverBotReply(
        text: String,
        mood: LooiMood?,
        behavior: LooiBehavior?,
        speak: Boolean = true,
        appendToHistory: Boolean = true,
        allowApiSpeech: Boolean = true
    ) {
        _thinking.value = false
        if (appendToHistory) appendMessage(newMessage(false, text))
        behaviorJob?.cancel()
        _behavior.value = behavior
        mood?.let { _mood.value = it }
        _phrase.value = text
        if (speak) speakOut(text, allowApi = allowApiSpeech)
        if (behavior != null) {
            val shown = behavior
            behaviorJob = viewModelScope.launch {
                delay(9_000)
                if (_behavior.value == shown) {
                    _behavior.value = null
                }
            }
        }
    }

    private fun wakeIfSleeping() {
        val current = _mood.value
        if (current == LooiMood.DORMINDO || current == LooiMood.SONOLENTO) {
            _mood.value = LooiMood.CURIOSO
            _phrase.value = LooiMood.CURIOSO.phrase
        }
    }

    private fun startAutonomousLoop() {
        viewModelScope.launch {
            var tick = 0
            var nextIdleBehaviorAt = SystemClock.elapsedRealtime() + Random.nextLong(18_000, 40_000)
            while (true) {
                delay(1_000)
                tick++
                if (tick % 30 == 0) {
                    _usage.value = settingsStore.loadUsageToday()
                }
                if (_behavior.value != null || _thinking.value || aiJob?.isActive == true) continue
                val now = SystemClock.elapsedRealtime()
                val idle = now - lastInteraction
                val current = _mood.value
                when {
                    idle > IDLE_SLEEP_MS && current != LooiMood.DORMINDO -> {
                        _mood.value = LooiMood.DORMINDO
                        _phrase.value = LooiMood.DORMINDO.phrase
                    }
                    idle > IDLE_SLEEPY_MS && current != LooiMood.SONOLENTO && current != LooiMood.DORMINDO -> {
                        _mood.value = LooiMood.SONOLENTO
                        _phrase.value = LooiMood.SONOLENTO.phrase
                    }
                }
                val s = _settings.value
                if (s.proactivity && s.aiReady && idle >= 30_000 && idle < IDLE_SLEEP_MS && canThoughtNow(now)) {
                    requestThought()
                    continue
                }
                if (now >= nextIdleBehaviorAt && idle >= 12_000) {
                    nextIdleBehaviorAt = now + Random.nextLong(22_000, 55_000)
                    val moodNow = _mood.value
                    if (idle < IDLE_SLEEP_MS && moodNow != LooiMood.DORMINDO && moodNow != LooiMood.SONOLENTO && !_muted.value) {
                        val pick = Brain.randomIdleBehavior()
                        if (pick != null) {
                            val (b, phrase) = pick
                            _behavior.value = b
                            _phrase.value = phrase
                            speakOut(phrase, allowApi = false)
                            behaviorJob = viewModelScope.launch {
                                delay(9_000)
                                if (_behavior.value == b) {
                                    _behavior.value = null
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun requestThought() {
        val s = _settings.value
        if (!s.aiReady) return
        val mode = s.economy
        val now = SystemClock.elapsedRealtime()
        lastThoughtAt = now
        lastAiCallAt = now
        thoughtsToday++
        persistThoughtState(now)
        _thinking.value = true
        val history = buildHistory(mode.historyTurns).toMutableList()
        val instruction = Brain.thoughtInstruction(s)
        if (history.isEmpty() || !history.last().fromUser) {
            history.add(AiTurn(true, instruction))
        } else {
            history[history.size - 1] = AiTurn(true, history.last().text + "\n\n" + instruction)
        }
        val systemPrompt = Brain.buildSystemPrompt(s, _facts.value, _agenda.value, mode)
        val apiKey = s.apiKey
        val model = s.textModel
        aiJob = viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    GeminiClient.chat(
                        apiKey,
                        history,
                        systemPrompt,
                        mode.thoughtMaxTokens,
                        temperature = 1.0f,
                        preferredModel = model
                    )
                }
                if (result.facts.isNotEmpty()) applyFacts(result.facts)
                recordTextUsage(1, result.tokensIn, result.tokensOut)
                _aiError.value = null
                deliverBotReply(
                    result.reply,
                    result.mood ?: LooiMood.CURIOSO,
                    result.behavior,
                    appendToHistory = false,
                    allowApiSpeech = false
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _thinking.value = false
                _aiError.value = e.message ?: "Falha ao falar com o Gemini."
            }
        }
    }

    private fun requestAiReply(userText: String) {
        val settings = _settings.value
        if (!settings.aiReady) {
            deliverLocalFallback(userText)
            return
        }
        val mode = settings.economy
        val wait = (1200L - (SystemClock.elapsedRealtime() - lastAiCallAt)).coerceAtLeast(0L)
        _thinking.value = true
        val history = buildHistory(mode.historyTurns)
        val systemPrompt = Brain.buildSystemPrompt(settings, _facts.value, _agenda.value, mode)
        val apiKey = settings.apiKey
        val model = settings.textModel
        aiJob = viewModelScope.launch {
            try {
                if (wait > 0) delay(wait)
                lastAiCallAt = SystemClock.elapsedRealtime()
                val result = withContext(Dispatchers.IO) {
                    GeminiClient.chat(
                        apiKey,
                        history,
                        systemPrompt,
                        mode.maxOutputTokens,
                        preferredModel = model
                    )
                }
                if (result.facts.isNotEmpty()) applyFacts(result.facts)
                recordTextUsage(1, result.tokensIn, result.tokensOut)
                _aiError.value = null
                deliverBotReply(result.reply, result.mood, result.behavior)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _aiError.value = e.message ?: "Falha ao falar com o Gemini."
                deliverLocalFallback(userText)
            }
        }
    }

    private fun deliverLocalFallback(userText: String) {
        val reply = Personality.replyTo(
            userText,
            _facts.value.map { it.text },
            _agenda.value.map { it.text }
        )
        reply.addMemory?.let { mem ->
            applyFacts(listOf(FactDraft(mem.take(160), FactCategory.OUTRO, "manual")))
        }
        reply.addAgenda?.let { addAgendaInternal(it) }
        deliverBotReply(reply.text, reply.mood, reply.behavior)
    }

    fun selectMood(mood: LooiMood) {
        cancelAi()
        behaviorJob?.cancel()
        _behavior.value = null
        _mood.value = mood
        _phrase.value = mood.phrase
        touch()
        speakOut(mood.phrase)
    }

    fun triggerBehavior(behavior: LooiBehavior, phrase: String = behavior.phrase, autoReset: Boolean = true) {
        cancelAi()
        touch()
        if (_mood.value == LooiMood.DORMINDO || _mood.value == LooiMood.SONOLENTO) {
            _mood.value = LooiMood.FELIZ
        }
        behaviorJob?.cancel()
        _behavior.value = behavior
        _phrase.value = phrase
        speakOut(phrase)
        if (autoReset) {
            behaviorJob = viewModelScope.launch {
                delay(9_000)
                if (_behavior.value == behavior) {
                    _behavior.value = null
                }
            }
        }
    }

    fun triggerJoke() {
        cancelAi()
        touch()
        behaviorJob?.cancel()
        _mood.value = LooiMood.BRINCALHAO
        _behavior.value = LooiBehavior.TRAVESSO
        val joke = Personality.randomJoke()
        _phrase.value = joke
        speakOut(joke)
        behaviorJob = viewModelScope.launch {
            delay(9_000)
            if (_behavior.value == LooiBehavior.TRAVESSO) {
                _behavior.value = null
            }
        }
    }

    fun triggerTease() {
        cancelAi()
        touch()
        behaviorJob?.cancel()
        _mood.value = LooiMood.IRRITADO
        _behavior.value = LooiBehavior.SARCASTICO
        val tease = Personality.randomTease()
        _phrase.value = tease
        speakOut(tease)
        behaviorJob = viewModelScope.launch {
            delay(9_000)
            if (_behavior.value == LooiBehavior.SARCASTICO) {
                _behavior.value = null
            }
        }
    }

    fun checkWeather() {
        cancelAi()
        touch()
        behaviorJob?.cancel()
        _behavior.value = null
        _mood.value = LooiMood.CURIOSO
        val city = _settings.value.city.trim()
        if (city.isEmpty()) {
            deliverBotReply(
                "Ainda não sei qual é a sua cidade. Configure a cidade em Configurações que eu consulto o clima de verdade para você.",
                LooiMood.CURIOSO,
                null
            )
            return
        }
        _phrase.value = "Deixa eu olhar o céu por aqui..."
        _thinking.value = true
        weatherJob = viewModelScope.launch {
            try {
                val info = withContext(Dispatchers.IO) { weatherService.get(city) }
                deliverBotReply(info.spoken(), LooiMood.FELIZ, null)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                deliverBotReply(
                    "Não consegui consultar o clima agora: ${e.message ?: "tente novamente"}",
                    LooiMood.CURIOSO,
                    null
                )
            }
        }
    }

    fun onRobotTap() {
        cancelAi()
        touch()
        if (_mood.value == LooiMood.DORMINDO || _mood.value == LooiMood.SONOLENTO) {
            _mood.value = LooiMood.FELIZ
            triggerBehavior(
                LooiBehavior.CARINHOSO,
                phrase = "Ooi! Acordei! Que bom te ver! Tava sonhando com você."
            )
        } else {
            triggerBehavior(LooiBehavior.CARINHOSO)
        }
    }

    fun onRobotLongPress() {
        cancelAi()
        touch()
        behaviorJob?.cancel()
        _behavior.value = null
        _mood.value = LooiMood.IRRITADO
        _phrase.value = "Humpf! Para de me cutucar! Assim você me irrita!"
        speakOut(_phrase.value)
    }

    fun onRobotDoubleTap() {
        cancelAi()
        touch()
        behaviorJob?.cancel()
        _behavior.value = null
        _mood.value = LooiMood.ASSUSTADO
        _phrase.value = "Ih! Você me assustou! Meu coração de robô quase parou!"
        speakOut(_phrase.value)
    }

    fun addMemory(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val changed = applyFacts(listOf(FactDraft(clean.take(160), FactCategory.OUTRO, "manual")))
        if (changed) {
            triggerBehavior(
                LooiBehavior.CARINHOSO,
                phrase = "Memória guardada com sucesso! Nunca vou esquecer: $clean"
            )
        } else {
            triggerBehavior(LooiBehavior.ATENTO, phrase = "Isso eu já sabia! Mas fico feliz que você lembrou.")
        }
    }

    fun removeFact(id: Long) {
        val current = _facts.value
        val updated = current.filterNot { it.id == id }
        if (updated.size == current.size) return
        _facts.value = updated
        brainStore.saveFacts(updated)
    }

    private fun addAgendaInternal(text: String): AgendaItem? {
        val clean = text.trim()
        if (clean.isEmpty()) return null
        val item = AgendaItem(nextAgendaId++, clean.take(160))
        val updated = _agenda.value + item
        _agenda.value = updated
        store.saveAgenda(updated)
        return item
    }

    fun addAgendaItem(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val item = addAgendaInternal(clean) ?: return
        triggerBehavior(
            LooiBehavior.ATENTO,
            phrase = "Anotado! Compromisso adicionado à agenda: ${item.text}"
        )
    }

    fun removeAgenda(id: Long) {
        val current = _agenda.value
        val updated = current.filterNot { it.id == id }
        if (updated.size == current.size) return
        _agenda.value = updated
        store.saveAgenda(updated)
    }

    fun toggleMute() {
        _muted.value = !_muted.value
        if (_muted.value) {
            stopSpeech()
        }
    }

    fun sendMessage(raw: String) {
        val text = raw.trim()
        if (text.isEmpty()) return
        touch()
        cancelAi()
        wakeIfSleeping()

        appendMessage(newMessage(true, text))

        val extraction = Brain.extract(text)
        extraction.userName?.let { name ->
            val current = _settings.value.userName
            if (extraction.explicitName || current.isBlank()) {
                if (name != current) {
                    updateSettings(_settings.value.copy(userName = name))
                }
            }
        }
        if (extraction.drafts.isNotEmpty()) applyFacts(extraction.drafts)

        if (extraction.recallMemories || extraction.recallAgenda || extraction.storeMemory || extraction.storeAgenda) {
            handleLocalCommand(text, extraction)
            return
        }

        if (Brain.isWeatherQuestion(text)) {
            checkWeather()
            return
        }

        if (canUseAiText()) {
            requestAiReply(text)
        } else {
            if (_settings.value.aiReady) {
                val u = settingsStore.loadUsageToday()
                _usage.value = u
                _aiError.value = "Limite diário de texto atingido (${u.calls}/${_settings.value.economy.dailyCallLimit}). Respondendo localmente."
            }
            deliverLocalFallback(text)
        }
    }

    private fun handleLocalCommand(text: String, e: Brain.Extraction) {
        if (e.recallMemories) {
            val factsList = _facts.value.sortedByDescending { it.createdAt }
            val body = if (factsList.isEmpty()) {
                "Ainda não tenho memórias sobre você. Me conte algo importante e eu guardo!"
            } else {
                "O que eu lembro sobre você: " + factsList.take(12).joinToString(". ") { it.text } + "."
            }
            deliverBotReply(body, if (factsList.isEmpty()) LooiMood.CURIOSO else LooiMood.FELIZ, null)
            return
        }
        if (e.recallAgenda) {
            val items = _agenda.value
            val body = if (items.isEmpty()) {
                "Sua agenda está vazia no momento. Quer que eu anote algum compromisso?"
            } else {
                "Aqui estão seus compromissos: " + items.joinToString(". ") { it.text } + "."
            }
            deliverBotReply(body, LooiMood.CURIOSO, LooiBehavior.ATENTO)
            return
        }
        if (e.storeAgenda) {
            val item = e.agendaText?.trim().orEmpty().ifBlank { text.trim() }
            val added = addAgendaInternal(item)
            if (added != null) {
                deliverBotReply(
                    "Anotado! Compromisso adicionado à agenda: ${added.text}",
                    LooiMood.FELIZ,
                    LooiBehavior.ATENTO
                )
            } else {
                deliverBotReply("Me diga qual compromisso você quer que eu anote na agenda.", LooiMood.CURIOSO, null)
            }
            return
        }
        if (e.storeMemory) {
            val drafts = e.drafts
            if (drafts.isNotEmpty()) {
                deliverBotReply(
                    "Memória guardada com sucesso! Nunca vou esquecer: " + drafts.joinToString("; ") { it.text },
                    LooiMood.FELIZ,
                    LooiBehavior.CARINHOSO
                )
            } else {
                deliverBotReply("Pode dizer o que você quer que eu lembre?", LooiMood.CURIOSO, null)
            }
            return
        }
        val reply = Personality.replyTo(
            text,
            _facts.value.map { it.text },
            _agenda.value.map { it.text }
        )
        reply.addAgenda?.let { addAgendaInternal(it) }
        deliverBotReply(reply.text, reply.mood, reply.behavior)
    }

    fun clearConversation() {
        brainStore.clearConversation()
        _messages.value = emptyList()
    }

    fun updateSettings(newSettings: LooiSettings) {
        _settings.value = newSettings
        settingsStore.save(newSettings)
    }

    fun setUserName(name: String) {
        updateSettings(_settings.value.copy(userName = name))
    }

    fun setAiEnabled(enabled: Boolean) {
        updateSettings(_settings.value.copy(aiEnabled = enabled))
        if (!enabled) cancelAi()
    }

    fun setCharonVoice(enabled: Boolean) {
        updateSettings(_settings.value.copy(charonVoice = enabled))
        if (enabled) {
            resetCharonCooldown()
        } else {
            stopSpeech()
        }
        _voiceNotice.value = null
    }

    fun setProactivity(enabled: Boolean) {
        updateSettings(_settings.value.copy(proactivity = enabled))
    }

    fun setEconomy(mode: EconomyMode) {
        updateSettings(_settings.value.copy(economy = mode))
    }

    fun setTextModel(model: String) {
        if (model != LooiSettings.MODEL_FAST && model != LooiSettings.MODEL_DEEP) return
        updateSettings(_settings.value.copy(textModel = model))
    }

    fun setNeverGoogleVoice(enabled: Boolean) {
        updateSettings(_settings.value.copy(neverGoogleVoice = enabled))
        if (enabled) stopLocalTts()
    }

    fun setKeepScreenOn(enabled: Boolean) {
        updateSettings(_settings.value.copy(keepScreenOn = enabled))
    }

    fun setCity(city: String) {
        updateSettings(_settings.value.copy(city = city.trim()))
    }

    fun clearAiError() {
        _aiError.value = null
    }

    fun clearVoiceNotice() {
        _voiceNotice.value = null
    }

    fun clearTestResult() {
        _testResult.value = null
    }

    fun clearVoiceTestResult() {
        _voiceTestResult.value = null
    }

    fun clearTtsCache() {
        ttsCache.clear()
        _voiceNotice.value = "Cache de voz limpo."
    }

    fun retryCharonNow() {
        resetCharonCooldown()
        _voiceNotice.value = null
        val text = lastSpokenText?.takeIf { it.isNotBlank() } ?: _phrase.value
        if (text.isNotBlank()) {
            _speaking.value = false
            speakOut(text, allowApi = true)
        }
    }

    fun testKey(key: String) {
        if (_testing.value) return
        val clean = key.trim()
        if (clean.isEmpty()) {
            _testResult.value = KeyTestResult(false, "Cole sua chave da API Gemini primeiro.")
            return
        }
        _testing.value = true
        _testResult.value = null
        viewModelScope.launch {
            val error = withContext(Dispatchers.IO) { GeminiClient.testKey(clean) }
            _testing.value = false
            if (error == null) {
                updateSettings(_settings.value.copy(apiKey = clean))
                resetCharonCooldown()
                _voiceNotice.value = null
                _aiError.value = null
                _testResult.value = KeyTestResult(true, "Chave válida! O Gemini respondeu certinho. Já salvei aqui.")
            } else {
                _testResult.value = KeyTestResult(false, error)
            }
        }
    }

    fun testCharonVoice(key: String) {
        if (_testingVoice.value) return
        val clean = key.trim().ifBlank { _settings.value.apiKey.trim() }
        if (clean.isEmpty()) {
            _voiceTestResult.value = KeyTestResult(false, "Cole sua chave da API Gemini primeiro.")
            return
        }
        _testingVoice.value = true
        _voiceTestResult.value = null
        stopSpeech()
        val text = "Oi! Eu sou o Charon, a voz do seu LOOI. Teste concluído com sucesso!"
        viewModelScope.launch {
            try {
                val mood = _mood.value
                val audio = withContext(Dispatchers.IO) {
                    GeminiClient.speak(clean, text, Personality.ttsStyle(mood))
                }
                recordTtsUsage(text, audio)
                resetCharonCooldown()
                _voiceNotice.value = null
                if (_muted.value) {
                    _voiceTestResult.value = KeyTestResult(true, "Voz Charon funcionando! O áudio está silenciado no momento.")
                } else if (playPcm(audio.pcm, audio.sampleRate)) {
                    _voiceTestResult.value = KeyTestResult(true, "Voz Charon funcionando! Reproduzi uma amostra em pt-BR.")
                } else {
                    _voiceTestResult.value = KeyTestResult(false, "A voz Charon respondeu, mas não consegui reproduzir o áudio.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _voiceTestResult.value = KeyTestResult(false, "Voz Charon falhou: ${e.message ?: "erro desconhecido"}")
            } finally {
                _testingVoice.value = false
            }
        }
    }

    fun saveApiKey(key: String) {
        updateSettings(_settings.value.copy(apiKey = key.trim()))
        resetCharonCooldown()
        _voiceNotice.value = null
        _aiError.value = null
    }

    fun resetUsage() {
        settingsStore.resetUsageToday()
        _usage.value = settingsStore.loadUsageToday()
    }

    override fun onCleared() {
        behaviorJob?.cancel()
        aiJob?.cancel()
        weatherJob?.cancel()
        charonJob?.cancel()
        stopAudio()
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Exception) {
        }
        super.onCleared()
    }

    companion object {
        private const val IDLE_SLEEPY_MS = 10 * 60_000L
        private const val IDLE_SLEEP_MS = 15 * 60_000L
        private const val CHARON_FAIL_THRESHOLD = 3
        private const val CHARON_COOLDOWN_MS = 30_000L
    }
}
