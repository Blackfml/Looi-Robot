package com.looi.app.viewmodel

import android.app.Application
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.looi.app.data.BrainStore
import com.looi.app.data.MemoryStore
import com.looi.app.data.SettingsStore
import com.looi.app.data.TtsCache
import com.looi.app.engine.AiTurn
import com.looi.app.engine.Brain
import com.looi.app.engine.GeminiClient
import com.looi.app.engine.Personality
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

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var ttsInitStarted = false
    private var pendingLocalSpeech: String? = null
    private var audioTrack: AudioTrack? = null

    private val _mood = MutableStateFlow(LooiMood.FELIZ)
    val mood: StateFlow<LooiMood> = _mood.asStateFlow()

    private val _behavior = MutableStateFlow<LooiBehavior?>(null)
    val behavior: StateFlow<LooiBehavior?> = _behavior.asStateFlow()

    private val _phrase = MutableStateFlow("")
    val phrase: StateFlow<String> = _phrase.asStateFlow()

    private val _agenda = MutableStateFlow(store.loadAgenda())
    val agenda: StateFlow<List<String>> = _agenda.asStateFlow()

    private val _muted = MutableStateFlow(false)
    val muted: StateFlow<Boolean> = _muted.asStateFlow()

    private val _facts = MutableStateFlow(brainStore.loadFacts())
    val facts: StateFlow<List<MemoryFact>> = _facts.asStateFlow()

    private val _conversation = MutableStateFlow(brainStore.loadConversation())
    val messages: StateFlow<List<ChatMessage>> = _conversation.asStateFlow()
    val conversation: StateFlow<List<ChatMessage>> = _conversation.asStateFlow()

    private val _settings = MutableStateFlow(settingsStore.load())
    val settings: StateFlow<LooiSettings> = _settings.asStateFlow()

    private val _usage = MutableStateFlow(settingsStore.loadUsageToday())
    val usage: StateFlow<UsageInfo> = _usage.asStateFlow()

    private val _thinking = MutableStateFlow(false)
    val thinking: StateFlow<Boolean> = _thinking.asStateFlow()

    private val _aiError = MutableStateFlow<String?>(null)
    val aiError: StateFlow<String?> = _aiError.asStateFlow()

    private val _testing = MutableStateFlow(false)
    val testing: StateFlow<Boolean> = _testing.asStateFlow()

    private val _testResult = MutableStateFlow<KeyTestResult?>(null)
    val testResult: StateFlow<KeyTestResult?> = _testResult.asStateFlow()

    private var nextMessageId = (_conversation.value.maxOfOrNull { it.id } ?: -1L) + 1
    private var lastInteraction = SystemClock.elapsedRealtime()
    private var lastAiCallAt = 0L
    private var lastThoughtAt = SystemClock.elapsedRealtime()
    private var thoughtDay = ""
    private var thoughtsToday = 0
    private var behaviorJob: Job? = null
    private var aiJob: Job? = null
    private var charonJob: Job? = null
    private var charonFailUntil = 0L

    init {
        val greeting = Brain.greeting(_settings.value.userName)
        _phrase.value = greeting
        if (_conversation.value.isEmpty()) {
            appendMessage(newMessage(false, greeting))
        }
        lastInteraction = SystemClock.elapsedRealtime()
        lastThoughtAt = lastInteraction
        initTts()
        speakOut(greeting)
        startAutonomousLoop()
    }

    private fun nextId(): Long = nextMessageId++

    private fun newMessage(fromUser: Boolean, text: String): ChatMessage =
        ChatMessage(nextId(), fromUser, text, System.currentTimeMillis())

    private fun appendMessage(msg: ChatMessage) {
        val updated = (_conversation.value + msg).takeLast(BrainStore.MAX_STORED_MESSAGES)
        _conversation.value = updated
        brainStore.saveConversation(updated)
    }

    private fun touch() {
        lastInteraction = SystemClock.elapsedRealtime()
    }

    private fun initTts() {
        if (ttsInitStarted) return
        ttsInitStarted = true
        try {
            tts = TextToSpeech(getApplication()) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    val engine = tts ?: return@TextToSpeech
                    val result = engine.setLanguage(Locale("pt", "BR"))
                    if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                        engine.setLanguage(Locale.getDefault())
                    }
                    engine.setSpeechRate(1.02f)
                    engine.setPitch(1.07f)
                    ttsReady = true
                    val pending = pendingLocalSpeech
                    pendingLocalSpeech = null
                    if (pending != null && !_muted.value) {
                        try {
                            engine.speak(pending, TextToSpeech.QUEUE_FLUSH, null, "looi_${System.currentTimeMillis()}")
                        } catch (_: Exception) {
                        }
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
                engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "looi_${System.currentTimeMillis()}")
            } catch (_: Exception) {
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

    private fun stopAudio() {
        val track = audioTrack
        audioTrack = null
        if (track != null) {
            try {
                track.stop()
            } catch (_: Exception) {
            }
            try {
                track.release()
            } catch (_: Exception) {
            }
        }
    }

    private fun stopSpeech() {
        charonJob?.cancel()
        charonJob = null
        stopAudio()
        stopLocalTts()
    }

    private fun playPcm(pcm: ByteArray, sampleRate: Int): Boolean {
        stopAudio()
        val rate = if (sampleRate in 8000..96000) sampleRate else 24_000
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
                .setBufferSizeInBytes(pcm.size)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            val written = track.write(pcm, 0, pcm.size)
            if (written <= 0) {
                track.release()
                return false
            }
            audioTrack = track
            track.play()
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun speakOut(text: String) {
        if (_muted.value) return
        val clean = text.replace(Regex("\\s+"), " ").trim()
        if (clean.isEmpty()) return
        stopSpeech()
        val settings = _settings.value
        if (settings.aiReady && settings.charonVoice && SystemClock.elapsedRealtime() >= charonFailUntil) {
            val cached = ttsCache.get(clean)
            if (cached != null) {
                if (playPcm(cached, 24_000)) return
            }
            if (canReserveCall()) {
                val apiKey = settings.apiKey
                charonJob = viewModelScope.launch {
                    try {
                        val audio = withContext(Dispatchers.IO) { GeminiClient.speak(apiKey, clean) }
                        if (_muted.value || !_settings.value.charonVoice) return@launch
                        recordUsage(1, 0, 0)
                        _aiError.value = null
                        if (audio.sampleRate == 24_000) ttsCache.put(clean, audio.pcm)
                        if (!playPcm(audio.pcm, audio.sampleRate)) {
                            speakLocal(clean)
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        charonFailUntil = SystemClock.elapsedRealtime() + 180_000L
                        _aiError.value = "Voz Charon: ${e.message ?: "falha"}. Usei a voz local por enquanto."
                        speakLocal(clean)
                    }
                }
                return
            }
        }
        speakLocal(clean)
    }

    private fun canReserveCall(): Boolean {
        val limit = _settings.value.economy.dailyCallLimit
        return settingsStore.loadUsageToday().calls < limit
    }

    private fun recordUsage(calls: Int, tokensIn: Int, tokensOut: Int) {
        val base = settingsStore.loadUsageToday()
        val updated = base.copy(
            calls = base.calls + calls,
            tokensIn = base.tokensIn + tokensIn,
            tokensOut = base.tokensOut + tokensOut
        )
        _usage.value = updated
        settingsStore.saveUsage(updated)
    }

    fun refreshUsage() {
        _usage.value = settingsStore.loadUsageToday()
    }

    private fun canUseAiText(): Boolean {
        val s = _settings.value
        if (!s.aiReady) return false
        if (settingsStore.loadUsageToday().calls >= s.economy.dailyCallLimit) return false
        return SystemClock.elapsedRealtime() - lastAiCallAt >= 1_200
    }

    private fun canThoughtNow(now: Long): Boolean {
        val mode = _settings.value.economy
        val today = settingsStore.loadUsageToday().date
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

    private fun buildHistory(turns: Int, includeLast: Boolean): List<AiTurn> {
        val list = _conversation.value
        val end = if (includeLast) list.size else (list.size - 1).coerceAtLeast(0)
        val prior = list.subList(0, end).filter { it.text.isNotBlank() }.takeLast(turns * 2)
        val out = prior.map { AiTurn(it.fromUser, it.text.take(400)) }.toMutableList()
        if (!includeLast) {
            val last = list.lastOrNull()
            if (last != null && last.fromUser) out.add(AiTurn(true, last.text.take(400)))
        }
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
        _thinking.value = false
    }

    private fun deliverBotReply(
        text: String,
        mood: LooiMood?,
        behavior: LooiBehavior?,
        speak: Boolean = true
    ) {
        _thinking.value = false
        appendMessage(newMessage(false, text))
        behaviorJob?.cancel()
        _behavior.value = behavior
        mood?.let { _mood.value = it }
        _phrase.value = text
        if (speak) speakOut(text)
        if (behavior != null) {
            val shown = behavior
            behaviorJob = viewModelScope.launch {
                delay(9_000)
                if (_behavior.value == shown) {
                    _behavior.value = null
                    _phrase.value = _mood.value.phrase
                }
            }
        }
    }

    private val autonomousMoods = listOf(
        LooiMood.FELIZ,
        LooiMood.CURIOSO,
        LooiMood.BRINCALHAO,
        LooiMood.EMPOLGADO,
        LooiMood.SURPRESO,
        LooiMood.ENVERGONHADO,
        LooiMood.SOLITARIO
    )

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
            var nextMoodShiftAt = SystemClock.elapsedRealtime() + Random.nextLong(15_000, 28_000)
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
                    idle > 80_000 && current != LooiMood.DORMINDO -> {
                        _mood.value = LooiMood.DORMINDO
                        _phrase.value = LooiMood.DORMINDO.phrase
                    }
                    idle > 35_000 && current != LooiMood.SONOLENTO && current != LooiMood.DORMINDO -> {
                        _mood.value = LooiMood.SONOLENTO
                        _phrase.value = LooiMood.SONOLENTO.phrase
                    }
                }
                if (now >= nextMoodShiftAt) {
                    nextMoodShiftAt = now + Random.nextLong(18_000, 36_000)
                    val moodNow = _mood.value
                    if (idle in 10_000 until 35_000 && moodNow != LooiMood.SONOLENTO && moodNow != LooiMood.DORMINDO) {
                        val pick = autonomousMoods.filter { it != moodNow }.random()
                        _mood.value = pick
                        _phrase.value = pick.phrase
                    }
                }
                val s = _settings.value
                if (s.proactivity && s.aiReady && idle >= 12_000 && idle < 30_000 && canThoughtNow(now)) {
                    requestThought()
                    continue
                }
                if (now >= nextIdleBehaviorAt && idle >= 12_000) {
                    nextIdleBehaviorAt = now + Random.nextLong(22_000, 55_000)
                    if (idle < 35_000 && !_muted.value) {
                        val pick = Brain.randomIdleBehavior()
                        if (pick != null) {
                            val (b, phrase) = pick
                            _behavior.value = b
                            _phrase.value = phrase
                            speakOut(phrase)
                            behaviorJob = viewModelScope.launch {
                                delay(9_000)
                                if (_behavior.value == b) {
                                    _behavior.value = null
                                    _phrase.value = _mood.value.phrase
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
        val mode = s.economy
        val now = SystemClock.elapsedRealtime()
        lastThoughtAt = now
        lastAiCallAt = now
        thoughtsToday++
        _thinking.value = true
        val history = buildHistory(mode.historyTurns, true) + AiTurn(true, Brain.thoughtInstruction(s))
        val systemPrompt = Brain.buildSystemPrompt(s, _facts.value, _agenda.value, mode)
        aiJob = viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    GeminiClient.chat(s.apiKey, history, systemPrompt, mode.thoughtMaxTokens, temperature = 1.0f)
                }
                recordUsage(1, result.tokensIn, result.tokensOut)
                _aiError.value = null
                deliverBotReply(result.reply, result.mood ?: LooiMood.CURIOSO, result.behavior)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _thinking.value = false
                _aiError.value = e.message ?: "Falha ao falar com o Gemini."
            }
        }
    }

    private fun requestAiReply() {
        val settings = _settings.value
        val mode = settings.economy
        lastAiCallAt = SystemClock.elapsedRealtime()
        _thinking.value = true
        val history = buildHistory(mode.historyTurns, includeLast = false)
        val systemPrompt = Brain.buildSystemPrompt(settings, _facts.value, _agenda.value, mode)
        val apiKey = settings.apiKey
        aiJob = viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    GeminiClient.chat(apiKey, history, systemPrompt, mode.maxOutputTokens)
                }
                if (result.facts.isNotEmpty()) applyFacts(result.facts)
                recordUsage(1, result.tokensIn, result.tokensOut)
                _aiError.value = null
                deliverBotReply(result.reply, result.mood, result.behavior)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _aiError.value = e.message ?: "Falha ao falar com o Gemini."
                deliverLocalFallback(history.lastOrNull()?.text ?: _phrase.value)
            }
        }
    }

    private fun deliverLocalFallback(userText: String) {
        val reply = Personality.replyTo(userText, _facts.value.map { it.text }, _agenda.value)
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
                    _phrase.value = _mood.value.phrase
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
                _phrase.value = _mood.value.phrase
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
                _phrase.value = _mood.value.phrase
            }
        }
    }

    fun checkWeather() {
        cancelAi()
        touch()
        behaviorJob?.cancel()
        _behavior.value = null
        _mood.value = LooiMood.CURIOSO
        _phrase.value = Personality.WEATHER_PHRASE
        speakOut(Personality.WEATHER_PHRASE)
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

    private fun addAgendaInternal(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val updated = _agenda.value + clean
        _agenda.value = updated
        store.saveAgenda(updated)
    }

    fun addAgendaItem(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        addAgendaInternal(clean)
        triggerBehavior(
            LooiBehavior.ATENTO,
            phrase = "Anotado! Compromisso adicionado à agenda: $clean"
        )
    }

    fun removeAgenda(index: Int) {
        val current = _agenda.value
        if (index !in current.indices) return
        val updated = current.toMutableList().also { it.removeAt(index) }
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
            if (name != _settings.value.userName) {
                updateSettings(_settings.value.copy(userName = name))
            }
        }
        if (extraction.drafts.isNotEmpty()) applyFacts(extraction.drafts)

        if (extraction.recallMemories || extraction.recallAgenda || extraction.storeMemory || extraction.storeAgenda) {
            handleLocalCommand(text, extraction)
            return
        }

        if (canUseAiText()) {
            requestAiReply()
        } else {
            val reply = Personality.replyTo(text, _facts.value.map { it.text }, _agenda.value)
            reply.addAgenda?.let { addAgendaInternal(it) }
            if (!extraction.recallMemories) {
                reply.addMemory?.let { mem ->
                    if (_facts.value.none { Brain.normalizeText(it.text) == Brain.normalizeText(mem) }) {
                        val matchedCanonical = Brain.extract("lembre que $mem")
                        if (matchedCanonical.drafts.isEmpty()) {
                            applyFacts(listOf(FactDraft(mem.take(160), FactCategory.OUTRO, "manual")))
                        }
                    }
                }
            }
            deliverBotReply(reply.text, reply.mood, reply.behavior)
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
                "Aqui estão seus compromissos: " + items.joinToString(". ") + "."
            }
            deliverBotReply(body, LooiMood.CURIOSO, LooiBehavior.ATENTO)
            return
        }
        val reply = Personality.replyTo(text, _facts.value.map { it.text }, _agenda.value)
        reply.addAgenda?.let { addAgendaInternal(it) }
        if (!e.storeMemory) {
            reply.addMemory?.let { mem ->
                applyFacts(listOf(FactDraft(mem.take(160), FactCategory.OUTRO, "manual")))
            }
        }
        deliverBotReply(reply.text, reply.mood, reply.behavior)
    }

    fun clearConversation() {
        brainStore.clearConversation()
        _conversation.value = emptyList()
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
    }

    fun setCharonVoice(enabled: Boolean) {
        updateSettings(_settings.value.copy(charonVoice = enabled))
        if (enabled) {
            charonFailUntil = 0L
        } else {
            charonJob?.cancel()
            charonJob = null
        }
    }

    fun setProactivity(enabled: Boolean) {
        updateSettings(_settings.value.copy(proactivity = enabled))
    }

    fun setEconomy(mode: EconomyMode) {
        updateSettings(_settings.value.copy(economy = mode))
    }

    fun clearAiError() {
        _aiError.value = null
    }

    fun clearTestResult() {
        _testResult.value = null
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
                charonFailUntil = 0L
                _aiError.value = null
                _testResult.value = KeyTestResult(true, "Chave válida! O Gemini respondeu certinho. Já salvei aqui.")
            } else {
                _testResult.value = KeyTestResult(false, error)
            }
        }
    }

    fun saveApiKey(key: String) {
        updateSettings(_settings.value.copy(apiKey = key.trim()))
    }

    fun resetUsage() {
        settingsStore.resetUsageToday()
        _usage.value = settingsStore.loadUsageToday()
    }

    override fun onCleared() {
        behaviorJob?.cancel()
        aiJob?.cancel()
        charonJob?.cancel()
        stopAudio()
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Exception) {
        }
        super.onCleared()
    }
}
