package com.looi.app.viewmodel

import android.app.Application
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Bundle
import android.os.SystemClock
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.looi.app.data.SettingsStore
import com.looi.app.data.TtsCache
import com.looi.app.engine.AiAudio
import com.looi.app.engine.AiTurn
import com.looi.app.engine.Brain
import com.looi.app.engine.GeminiClient
import com.looi.app.engine.GeminiVoices
import com.looi.app.engine.Personality
import com.looi.app.engine.WeatherService
import com.looi.app.engine.EmotionEngine
import com.looi.app.engine.EmotionState
import com.looi.app.engine.NewsItem
import com.looi.app.engine.NewsRepository
import com.looi.app.engine.ObjectPerceptionEngine
import com.looi.app.engine.NewsScope
import com.looi.app.engine.PhotoDecorator
import com.looi.app.engine.RemoteSkills
import com.looi.app.engine.RemoteSkillsLoader
import com.looi.app.engine.SeasonalEvents
import com.looi.app.engine.WeatherRepository
import com.looi.app.alarm.NotificationHelper
import com.looi.app.audio.MusicController
import com.looi.app.overlay.FloatingBubbleService
import com.looi.app.screen.PhoneScreenCapture
import com.looi.app.screen.PhoneScreenService
import com.looi.app.alarm.ReminderParser
import com.looi.app.alarm.ReminderScheduler
import com.looi.app.alarm.WellnessScheduler
import com.looi.app.alerts.LooiNotificationListener
import com.looi.app.data.BrainCodec
import com.looi.app.data.LooiDb
import com.looi.app.data.PcPairingStore
import com.looi.app.model.DreamNote
import com.looi.app.model.FamilyNote
import com.looi.app.model.FriendshipProgress
import com.looi.app.model.MoodLog
import com.looi.app.model.PcConnectionState
import com.looi.app.model.PcLocalFlags
import com.looi.app.model.PcMode
import com.looi.app.model.PcWatchFrame
import com.looi.app.model.PcPairing
import com.looi.app.model.PersonProfile
import com.looi.app.model.PhotoFilter
import com.looi.app.model.PhotoRecord
import com.looi.app.model.Reminder
import com.looi.app.model.SeasonalTheme
import com.looi.app.pc.PcBridgeClient
import com.looi.app.pc.PcRules
import com.looi.app.robot.RobotSoundSynth
import com.looi.app.robot.Sfx
import com.looi.app.vision.CameraController
import com.looi.app.vision.FaceSignal
import com.looi.app.mic.MicCoordinator
import com.looi.app.wake.WakeConversationStage
import com.looi.app.wake.WakeConversationState
import com.looi.app.wake.WakePhraseMatcher
import com.looi.app.wake.WakeWordService
import com.looi.app.util.LooiLog
import androidx.compose.ui.geometry.Offset
import android.Manifest
import android.content.BroadcastReceiver
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.provider.Settings as AndroidSettings
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.looi.app.engine.AiAction
import com.looi.app.engine.AiResult
import com.looi.app.model.ScreenResult
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import kotlin.coroutines.resume
import kotlin.math.sqrt
import com.looi.app.model.AgendaItem
import com.looi.app.model.ChatMessage
import com.looi.app.model.EconomyMode
import com.looi.app.model.FactCategory
import com.looi.app.model.FactDraft
import com.looi.app.model.LooiBehavior
import com.looi.app.model.LiveModel
import com.looi.app.model.LooiMood
import com.looi.app.model.LooiSettings
import com.looi.app.model.PcStatus
import com.looi.app.model.MemoryFact
import com.looi.app.model.UsageInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import android.net.Uri
import java.util.Locale
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

data class KeyTestResult(val ok: Boolean, val message: String)

class LooiViewModel(application: Application) : AndroidViewModel(application) {

    private val app = getApplication<Application>()
    private val db = LooiDb(application)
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

    private val _agenda = MutableStateFlow(db.loadAgenda())
    val agenda: StateFlow<List<AgendaItem>> = _agenda.asStateFlow()

    private val _muted = MutableStateFlow(false)
    val muted: StateFlow<Boolean> = _muted.asStateFlow()

    private val _speaking = MutableStateFlow(false)
    val speaking: StateFlow<Boolean> = _speaking.asStateFlow()

    private val _facts = MutableStateFlow(db.loadFacts())
    val facts: StateFlow<List<MemoryFact>> = _facts.asStateFlow()

    private val _messages = MutableStateFlow(db.loadConversation())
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
    private var wakeState = WakeConversationState()
    private var wakeRecognizer: SpeechRecognizer? = null
    private var wakeRecognizerJob: Job? = null
    private var wakeReplyJob: Job? = null
    private var wakeTimeoutJob: Job? = null
    private var wakeConversationId = 0L
    private var wakeListenGeneration = 0

    private val pcStore = PcPairingStore(application)
    private val skillsLoader = RemoteSkillsLoader(application)
    private val weatherRepo by lazy { WeatherRepository(application) }
    private val newsRepo by lazy { NewsRepository(application) }

    private val _speakingAmplitude = MutableStateFlow(0f)
    val speakingAmplitude: StateFlow<Float> = _speakingAmplitude.asStateFlow()

    private val _reminders = MutableStateFlow(db.loadReminders())
    val reminders: StateFlow<List<Reminder>> = _reminders.asStateFlow()
    private val _dreams = MutableStateFlow(db.loadDreams())
    val dreams: StateFlow<List<DreamNote>> = _dreams.asStateFlow()
    private val _people = MutableStateFlow(db.loadPeople())
    val people: StateFlow<List<PersonProfile>> = _people.asStateFlow()
    private val _moodLogs = MutableStateFlow(db.loadMoods())
    val moodLogs: StateFlow<List<MoodLog>> = _moodLogs.asStateFlow()
    private val _familyNotes = MutableStateFlow(db.loadFamilyNotes())
    val familyNotes: StateFlow<List<FamilyNote>> = _familyNotes.asStateFlow()
    private val _photos = MutableStateFlow(db.loadPhotos())
    val photos: StateFlow<List<PhotoRecord>> = _photos.asStateFlow()
    private val _friendship = MutableStateFlow(db.getFriendship())
    val friendship: StateFlow<FriendshipProgress> = _friendship.asStateFlow()

    private val _emotion = MutableStateFlow(EmotionState.fromJson(db.kvGet("emotion_state")) ?: EmotionState(affection = settingsStore.load().affection))
    val emotion: StateFlow<EmotionState> = _emotion.asStateFlow()
    private val _seasonal = MutableStateFlow(SeasonalEvents.themeFor(Calendar.getInstance(), settingsStore.load().birthday))
    val seasonal: StateFlow<SeasonalTheme> = _seasonal.asStateFlow()
    private val _autoNight = MutableStateFlow(false)
    val autoNight: StateFlow<Boolean> = _autoNight.asStateFlow()
    private val _batteryLow = MutableStateFlow(false)
    val batteryLow: StateFlow<Boolean> = _batteryLow.asStateFlow()
    private val _batteryPercent = MutableStateFlow<Int?>(null)
    val batteryPercent: StateFlow<Int?> = _batteryPercent.asStateFlow()
    private val _sensorGaze = MutableStateFlow(Offset(0f, 0f))
    val sensorGaze: StateFlow<Offset> = _sensorGaze.asStateFlow()
    private val _visionGaze = MutableStateFlow<Offset?>(null)
    val visionGaze: StateFlow<Offset?> = _visionGaze.asStateFlow()
    private val _wink = MutableStateFlow(false)
    val wink: StateFlow<Boolean> = _wink.asStateFlow()
    private val _winkLeft = MutableStateFlow(false)
    val winkLeft: StateFlow<Boolean> = _winkLeft.asStateFlow()
    private val _winkRight = MutableStateFlow(false)
    val winkRight: StateFlow<Boolean> = _winkRight.asStateFlow()
    private val _dizzy = MutableStateFlow(false)
    val dizzy: StateFlow<Boolean> = _dizzy.asStateFlow()
    private val _photoCountdown = MutableStateFlow<Int?>(null)
    val photoCountdown: StateFlow<Int?> = _photoCountdown.asStateFlow()
    private val _wakeConversationStage = MutableStateFlow(WakeConversationStage.IDLE)
    val wakeConversationStage: StateFlow<WakeConversationStage> = _wakeConversationStage.asStateFlow()
    private val _wakeConversationPartial = MutableStateFlow("")
    val wakeConversationPartial: StateFlow<String> = _wakeConversationPartial.asStateFlow()
    private val _chatListening = MutableStateFlow(false)
    val chatListening: StateFlow<Boolean> = _chatListening.asStateFlow()
    private val _chatActive = MutableStateFlow(false)
    val chatActive: StateFlow<Boolean> = _chatActive.asStateFlow()
    private val _ttsGenerating = MutableStateFlow(false)
    val ttsGenerating: StateFlow<Boolean> = _ttsGenerating.asStateFlow()

    private val live = LiveSessionManager(
        context = app,
        scope = viewModelScope,
        onExecuteTool = { name, args -> executeTool(name, args) },
        onUsage = { calls, seconds -> recordLiveUsage(calls, seconds) },
        onUserActivity = { touch() },
        onStateChanged = { syncMicState() }
    )
    val liveActive: StateFlow<Boolean> = live.active
    val liveStatus: StateFlow<String> = live.status
    val liveError: StateFlow<String?> = live.error
    val liveAmplitude: StateFlow<Float> = live.amplitude
    val liveUserText: StateFlow<String> = live.userText
    val liveAiText: StateFlow<String> = live.aiText
    val liveElapsed: StateFlow<Int> = live.elapsed

    private val _alarmStatus = MutableStateFlow("")
    val alarmStatus: StateFlow<String> = _alarmStatus.asStateFlow()
    private val _remoteSkills = MutableStateFlow<RemoteSkills?>(skillsLoader.loadCached())
    val remoteSkills: StateFlow<RemoteSkills?> = _remoteSkills.asStateFlow()
    private val _skillsNotice = MutableStateFlow<String?>(null)
    val skillsNotice: StateFlow<String?> = _skillsNotice.asStateFlow()
    private val _wakeNotice = MutableStateFlow<String?>(null)
    val wakeNotice: StateFlow<String?> = _wakeNotice.asStateFlow()

    val music = MusicController(application)
    val pcBridge = PcBridgeClient(application)
    private val _pcPairing = MutableStateFlow(pcStore.load())
    val pcPairing: StateFlow<PcPairing?> = _pcPairing.asStateFlow()
    private val _pcFlags = MutableStateFlow(pcStore.loadFlags())
    val pcFlags: StateFlow<PcLocalFlags> = _pcFlags.asStateFlow()
    private val _pcReading = MutableStateFlow(false)
    val pcReading: StateFlow<Boolean> = _pcReading.asStateFlow()

    private val _pendingUnknown = MutableStateFlow<List<Float>?>(null)
    val pendingUnknown: StateFlow<List<Float>?> = _pendingUnknown.asStateFlow()
    private val _activeChallenge = MutableStateFlow<String?>(null)
    val activeChallenge: StateFlow<String?> = _activeChallenge.asStateFlow()
    private val _standbyClock = MutableStateFlow<String?>(null)
    val standbyClock: StateFlow<String?> = _standbyClock.asStateFlow()
    private val _standbyNote = MutableStateFlow<String?>(null)
    val standbyNote: StateFlow<String?> = _standbyNote.asStateFlow()

    val cameraController = CameraController(
        appContext = application,
        onFace = { signal -> handleFace(signal) },
        onIdentity = { person, embedding -> handleIdentity(person, embedding) },
        onObject = { label -> handleObject(label) },
        onGesture = { gesture -> handleGesture(gesture) }
    )

    private var pcReceiverRegistered = false
    private var companionReceiver: BroadcastReceiver? = null
    private var lastIdentityPersonId = -1L
    private var lastIdentityAt = 0L
    private var lastSmileReactionAt = 0L
    private var eyeContactAccum = 0f
    private var lastFaceGazeAt = 0L
    private val objectCooldowns = HashMap<String, Long>()
    private val gestureCooldowns = HashMap<String, Long>()
    private var challengeEndsAt = 0L
    private var nextPiscaBlinkAt = 0L
    private var lastWatchNarrationAt = 0L
    private var lastUnknownAt = 0L
    private var lastStandbyMinute = -1
    private var lastSeasonalCheckDay = ""
    private var lastBatteryWarnAt = 0L
    private var lastHealthyPauseAt = 0L
    private var lastCinemaAt = 0L
    private var lastIdleMsgAt = 0L
    private var focusStartedAt = 0L
    private var lastFocusKey = ""
    private var notesAnnounced = false
    private var lowBatteryWarned = false
    private var tickCount = 0
    private var lastLiveResumeTry = 0L
    private var chatListeningFlag = false
    private var chatActiveFlag = false
    private var appForeground = true
    private var lastFaceSeenAt = 0L
    private var moodBeforeAutoNight: LooiMood? = null
    private var photoJob: Job? = null

    init {
        loadThoughtState()
        val greeting = Brain.greeting(_settings.value.userName)
        _phrase.value = greeting
        if (_messages.value.isEmpty()) {
            appendMessage(newMessage(false, greeting))
        }
        lastInteraction = SystemClock.elapsedRealtime()
        LooiLog.i("ViewModel", "Estado carregado: ${_facts.value.size} memórias, ${_messages.value.size} mensagens, ${_agenda.value.size} agenda")
        startAutonomousLoop()
        initCompanion()
        observeMicState()
        syncMicState()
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
        val updated = (_messages.value + msg).takeLast(BrainCodec.MAX_STORED_MESSAGES)
        _messages.value = updated
        db.saveConversation(updated)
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
        _speakingAmplitude.value = 0f
        abandonAudioFocus()
    }

    private fun stopSpeech() {
        charonJob?.cancel()
        charonJob = null
        _ttsGenerating.value = false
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
                            val center = (head * 2).coerceIn(0, (pcm.size - 1).coerceAtLeast(0))
                            val start = (center - 1024).coerceAtLeast(0)
                            val end = (center + 1024).coerceAtMost(pcm.size)
                            var sum = 0.0
                            var cnt = 0
                            var idx = start - (start % 2)
                            while (idx + 1 < end) {
                                val sample = (((pcm[idx].toInt() and 0xFF) or (pcm[idx + 1].toInt() shl 8)).toShort()).toInt()
                                sum += sample.toDouble() * sample.toDouble()
                                cnt++
                                idx += 2
                            }
                            val rms = if (cnt > 0) sqrt(sum / cnt) / 32768.0 else 0.0
                            _speakingAmplitude.value = (rms * 4.5).toFloat().coerceIn(0f, 1f)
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
                            _speakingAmplitude.value = 0f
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
        _ttsGenerating.value = false
        val settings = _settings.value
        val moodAtStart = _mood.value
        val style = Personality.ttsStyle(moodAtStart, _behavior.value)
        val charonAvailable = settings.charonVoice && settings.aiReady
        if (charonAvailable) {
            val voice = GeminiVoices.normalize(settings.voiceName)
        val cached = ttsCache.get(clean, style, voice)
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
                _voiceNotice.value = "Voz $voice pausada por 30s depois de falhas seguidas. Use \"Reativar\" para liberar."
                speakFallback(clean)
                return
            }
            if (!canReserveTtsCall()) {
                val u = settingsStore.loadUsageToday()
                _usage.value = u
                _voiceNotice.value = "Limite diário de voz Gemini atingido (${u.ttsCalls}/${settings.economy.ttsDailyLimit})."
                speakFallback(clean)
                return
            }
            val apiKey = settings.apiKey
            _ttsGenerating.value = true
            charonJob = viewModelScope.launch {
                try {
                    val audio = withContext(Dispatchers.IO) {
                        GeminiClient.speak(apiKey, clean, style, voice)
                    }
                    _ttsGenerating.value = false
                    if (_muted.value || !_settings.value.charonVoice) return@launch
                    recordTtsUsage(clean, audio)
                    resetCharonCooldown()
                    _voiceNotice.value = null
                    _aiError.value = null
                    if (audio.sampleRate == 24_000) {
                        ttsCache.put(clean, audio.pcm, style, voice)
                    }
                    if (!playPcm(audio.pcm, audio.sampleRate)) {
                        speakFallback(clean)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _ttsGenerating.value = false
                    if (_muted.value) return@launch
                    charonConsecutiveFails++
                    val cooldownActivated = charonConsecutiveFails >= CHARON_FAIL_THRESHOLD
                    if (cooldownActivated) {
                        charonCooldownUntil = SystemClock.elapsedRealtime() + CHARON_COOLDOWN_MS
                    }
                    _voiceNotice.value = "Voz $voice: ${e.message ?: "falha"}" +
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
        db.saveFacts(updated)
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
        updateEmotion(EmotionEngine.onChat(_emotion.value, EmotionEngine.sentimentOf(text), 0.02f))
        runCatching { pcBridge.sendReply(text) }
        if (speak) speakOut(text, allowApi = true)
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
                companionTick(tick)
                if (tick % 30 == 0) {
                    _usage.value = settingsStore.loadUsageToday()
                }
                if (_behavior.value != null || _thinking.value || aiJob?.isActive == true) continue
                val now = SystemClock.elapsedRealtime()
                val idle = now - lastInteraction
                val current = _mood.value
                val quiet = isQuietMode()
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
                val canProactive = !quiet && faceRecentlyPresent() && !live.active.value && !_chatListening.value &&
                    !_muted.value && !_speaking.value && !_ttsGenerating.value &&
                    _wakeConversationStage.value == WakeConversationStage.IDLE
                if (canProactive && s.proactivity && s.aiReady && idle >= 30_000 && idle < IDLE_SLEEP_MS && canThoughtNow(now)) {
                    requestThought()
                    continue
                }
                if (now >= nextIdleBehaviorAt && idle >= 12_000) {
                    nextIdleBehaviorAt = now + Random.nextLong(22_000, 55_000)
                    val moodNow = _mood.value
                    if (canProactive && idle < IDLE_SLEEP_MS && moodNow != LooiMood.DORMINDO && moodNow != LooiMood.SONOLENTO) {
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
        if (!s.aiReady || isQuietMode() || !faceRecentlyPresent()) return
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
            history.add(AiTurn(true, "…"))
        }
        val systemPrompt = buildCompanionSystemPrompt(s, mode) + "\n\n" + instruction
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
        val systemPrompt = buildCompanionSystemPrompt(settings, mode)
        val apiKey = settings.apiKey
        val model = settings.textModel
        aiJob = viewModelScope.launch {
            try {
                if (wait > 0) delay(wait)
                lastAiCallAt = SystemClock.elapsedRealtime()
                var result = withContext(Dispatchers.IO) {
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
                if (result.actions.isNotEmpty()) {
                    val outcomes = ArrayList<String>()
                    for (action in result.actions) {
                        val toolResult = executeTool(action.name, action.args)
                        outcomes.add("${action.name}: $toolResult")
                    }
                    if (outcomes.isNotEmpty()) {
                        val toolTurn = "Resultados das ferramentas (use para responder de forma natural em pt-BR, sem citar JSON):\n" + outcomes.joinToString("\n")
                        val followHistory = history.toMutableList().also { h ->
                            if (h.lastOrNull()?.fromUser == true) h[h.size - 1] = AiTurn(true, h.last().text + "\n\n" + toolTurn)
                            else h.add(AiTurn(true, toolTurn))
                        }
                        val second = withContext(Dispatchers.IO) {
                            GeminiClient.chat(apiKey, followHistory, systemPrompt, mode.maxOutputTokens, preferredModel = model)
                        }
                        if (second.facts.isNotEmpty()) applyFacts(second.facts)
                        recordTextUsage(1, second.tokensIn, second.tokensOut)
                        result = second
                    }
                }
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
        runCatching { db.addMood(mood.name, "selecionado no app") }
        _moodLogs.value = db.loadMoods()
        if (mood == LooiMood.DORMINDO) {
            stopSpeech()
        } else {
            playSfx(when (mood) { LooiMood.EMPOLGADO -> Sfx.HAPPY; LooiMood.TRISTE, LooiMood.SOLITARIO -> Sfx.SAD; LooiMood.SURPRESO, LooiMood.ASSUSTADO -> Sfx.SURPRISE; LooiMood.SONOLENTO -> Sfx.YAWN; else -> Sfx.CLICK })
            speakOut(mood.phrase)
        }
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
        _friendship.value = db.bumpFriendship(jokes = 1)
        if (_friendship.value.jokesShared == 3) _friendship.value = db.addInsideJoke("piadas do LOOI são as melhores")
        playSfx(Sfx.HAPPY)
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
                val info = withContext(Dispatchers.IO) { weatherRepo.get(city) }
                deliverBotReply(info.detailedSpoken(), LooiMood.FELIZ, null)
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

    fun wakeFromStandby() {
        touch()
        if (_mood.value == LooiMood.DORMINDO || _mood.value == LooiMood.SONOLENTO) {
            _mood.value = LooiMood.FELIZ
            _phrase.value = "Ooi! Acordei! Que bom te ver!"
        }
    }

    fun onRobotTap() {
        cancelAi()
        touch()
        val appCtx = getApplication<Application>()
        if (ContextCompat.checkSelfPermission(appCtx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            // o cafuné usa apenas sensores e interface; sem permissões extras
        }
        updateEmotion(EmotionEngine.onPet(_emotion.value))
        _friendship.value = db.bumpFriendship(pets = 1, affection = 2)
        if (_friendship.value.petsReceived == 3) _friendship.value = db.addTrait("adora um cafuné")
        playSfx(Sfx.PET)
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
        playSfx(Sfx.SURPRISE)
        flashDizzy(1200L)
        speakOut(_phrase.value)
    }

    fun onRobotPet() {
        onRobotTap()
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
        db.saveFacts(updated)
    }

    private fun addAgendaInternal(text: String): AgendaItem? {
        val clean = text.trim()
        if (clean.isEmpty()) return null
        val item = AgendaItem(nextAgendaId++, clean.take(160))
        val updated = _agenda.value + item
        _agenda.value = updated
        db.saveAgenda(updated)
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
        db.saveAgenda(updated)
    }

    fun toggleMute() {
        _muted.value = !_muted.value
        if (_muted.value) {
            stopSpeech()
            if (wakeState.active) finishWakeConversation()
        }
    }

    fun interruptSpeaking() {
        stopSpeech()
        cancelAi()
    }

    fun clearLiveError() {
        live.clearError()
    }

    fun sendMessage(raw: String) {
        val text = raw.trim()
        if (text.isEmpty()) return
        touch()
        cancelAi()
        wakeIfSleeping()

        appendMessage(newMessage(true, text))
        _friendship.value = db.bumpFriendship(chats = 1)
        if (_friendship.value.totalChats == 5) _friendship.value = db.addTrait("gosta de conversar")
        updateEmotion(EmotionEngine.onChat(_emotion.value, EmotionEngine.sentimentOf(text)))

        val localReminder = ReminderParser.parseNatural(text)
        if (localReminder != null && !Brain.normalizeText(text).contains("agenda")) {
            val saved = addReminder(localReminder.title, localReminder.triggerAtMillis, localReminder.repeatDaily, notes = text)
            if (saved != null) {
                deliverBotReply(
                    "Combinado! Vou te lembrar: ${saved.title}, às ${ReminderParser.formatDate(saved.triggerAtMillis)}.",
                    LooiMood.FELIZ,
                    LooiBehavior.ATENTO
                )
                return
            }
        }
        val normText = text.lowercase(Locale.ROOT)
        if (normText.contains("noticia") || normText.contains("notícia") || normText.contains("manchete")) {
            checkNews()
            return
        }

        Regex("""(?i)^(?:seu nome (?:e|eh|sera)|mude seu nome para|mudar seu nome para|te chamo de|vou te chamar de|quero te chamar de)\s+(.+?)[.!?]*$""").find(text.trim())?.let { m ->
            val newName = m.groups[1]?.value?.trim()?.take(24).orEmpty()
            if (newName.isNotBlank()) {
                setLooiName(newName)
                return
            }
        }

        val extraction = Brain.extract(text)
        extraction.userName?.let { name ->
            val current = _settings.value.userName
            if (extraction.explicitName || current.isBlank()) {
                if (name != current) {
                    updateSettings(_settings.value.copy(userName = name))
                }
            }
        }
        val learning = Brain.learnFromUser(text, _settings.value)
        if (learning.facts.isNotEmpty()) applyFacts(learning.facts)
        if (learning.settingsChanged) {
            var s = _settings.value
            learning.talkativeness?.let { s = s.copy(talkativeness = it) }
            learning.sarcasm?.let { s = s.copy(sarcasm = it) }
            learning.affection?.let { s = s.copy(affection = it) }
            learning.energy?.let { s = s.copy(energy = it) }
            if (s != _settings.value) updateSettings(s)
        }
        if (extraction.drafts.isNotEmpty()) applyFacts(extraction.drafts)

        if (learning.settingsChanged && !learning.acknowledgement.isNullOrBlank() && !text.contains("?") && text.length <= 90) {
            deliverBotReply(learning.acknowledgement, LooiMood.FELIZ, LooiBehavior.CARINHOSO)
            return
        }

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
        db.clearConversation()
        _messages.value = emptyList()
    }

    fun updateSettings(newSettings: LooiSettings) {
        val old = _settings.value
        _settings.value = newSettings
        settingsStore.save(newSettings)
        applySettingsSideEffects(old, newSettings)
    }

    fun setUserName(name: String) {
        updateSettings(_settings.value.copy(userName = name))
    }

    fun setLooiName(name: String) {
        val clean = name.trim().take(24).ifBlank { "LOOI" }
        if (clean == _settings.value.looiName) return
        updateSettings(_settings.value.copy(looiName = clean))
        val msg = if (clean.equals("LOOI", ignoreCase = true)) {
            "Pronto! Voltei a me chamar LOOI."
        } else {
            "Pronto! Agora meu nome é $clean. Gostei bastante, combinou comigo!"
        }
        _mood.value = LooiMood.FELIZ
        _phrase.value = msg
        behaviorJob?.cancel()
        _behavior.value = LooiBehavior.CARINHOSO
        behaviorJob = viewModelScope.launch {
            delay(9_000)
            if (_behavior.value == LooiBehavior.CARINHOSO) _behavior.value = null
        }
        speakOut(msg, allowApi = true)
    }

    fun setAiEnabled(enabled: Boolean) {
        updateSettings(_settings.value.copy(aiEnabled = enabled))
        if (!enabled) cancelAi()
    }

    fun setVoiceName(name: String) {
        val clean = GeminiVoices.normalize(name)
        if (clean == _settings.value.voiceName) return
        updateSettings(_settings.value.copy(voiceName = clean))
        resetCharonCooldown()
        _voiceNotice.value = null
        _voiceTestResult.value = null
        val msg = "Oi! Agora estou falando com a voz $clean. Ficou boa em mim?"
        _phrase.value = msg
        speakOut(msg, allowApi = true)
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

    fun setFullscreen(enabled: Boolean) {
        updateSettings(_settings.value.copy(fullscreen = enabled))
    }

    fun setFloatingButton(enabled: Boolean) {
        if (enabled && !AndroidSettings.canDrawOverlays(app)) {
            _voiceNotice.value = "Permita \"Sobrepor outros apps\" para usar o botão flutuante."
            updateSettings(_settings.value.copy(floatingButton = false))
            return
        }
        updateSettings(_settings.value.copy(floatingButton = enabled))
        runCatching {
            if (enabled) FloatingBubbleService.start(app) else FloatingBubbleService.stop(app)
        }
    }

    fun ensureFloatingBubble() {
        if (_settings.value.floatingButton && AndroidSettings.canDrawOverlays(app)) {
            runCatching { FloatingBubbleService.start(app) }
        }
    }

    fun setMusicUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        music.setUris(uris)
    }

    fun toggleMusic() = music.toggle()
    fun nextMusic() = music.next()
    fun previousMusic() = music.previous()
    fun stopMusic() = music.stop()

    fun setWellnessReminders(enabled: Boolean) {
        updateSettings(_settings.value.copy(wellnessReminders = enabled))
        WellnessScheduler.schedule(app)
    }

    fun detectCityFromLocation(result: (String) -> Unit) {
        viewModelScope.launch {
            val (city, msg) = weatherService.cityFromLocation()
            if (city != null) updateSettings(_settings.value.copy(city = city))
            result(msg)
        }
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
        val voice = GeminiVoices.normalize(_settings.value.voiceName)
        val looiName = _settings.value.looiName.ifBlank { "LOOI" }
        val text = "Oi! Eu sou $voice, a voz do seu $looiName. Teste concluído com sucesso!"
        viewModelScope.launch {
            try {
                val mood = _mood.value
                val audio = withContext(Dispatchers.IO) {
                    GeminiClient.speak(clean, text, Personality.ttsStyle(mood), voice)
                }
                recordTtsUsage(text, audio)
                resetCharonCooldown()
                _voiceNotice.value = null
                if (_muted.value) {
                    _voiceTestResult.value = KeyTestResult(true, "Voz $voice funcionando! O áudio está silenciado no momento.")
                } else if (playPcm(audio.pcm, audio.sampleRate)) {
                    _voiceTestResult.value = KeyTestResult(true, "Voz $voice funcionando! Reproduzi uma amostra em pt-BR.")
                } else {
                    _voiceTestResult.value = KeyTestResult(false, "A voz $voice respondeu, mas não consegui reproduzir o áudio.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _voiceTestResult.value = KeyTestResult(false, "Voz $voice falhou: ${e.message ?: "erro desconhecido"}")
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

    // ---------------- Companheiro v3 ----------------

    private fun isQuietMode(): Boolean = _settings.value.discreetMode || effectiveNight()

    private fun effectiveNight(): Boolean = _settings.value.nightMode || _autoNight.value

    private fun faceRecentlyPresent(): Boolean {
        val camOn = _settings.value.cameraEnabled && cameraController.cameraActive.value
        if (!camOn) return false
        return System.currentTimeMillis() - lastFaceSeenAt < 15_000L
    }

    private fun initCompanion() {
        RobotSoundSynth.enabled = _settings.value.soundEffects
        runCatching { NotificationHelper.ensureChannels(app) }
        _alarmStatus.value = ReminderScheduler.formatStatus(app)
        if (_settings.value.briefingEnabled) ReminderScheduler.scheduleBriefing(app, _settings.value.briefingTime)
        else ReminderScheduler.cancelBriefing(app)
        ReminderScheduler.rescheduleAll(app, _reminders.value)
        cameraController.setPaused(!_settings.value.cameraEnabled)
        cameraController.setPeopleProvider { _people.value }
        if (_settings.value.wakeWordEnabled) startWakeIfPermitted()
        if (_settings.value.floatingButton && AndroidSettings.canDrawOverlays(app)) {
            runCatching { FloatingBubbleService.start(app) }
        }
        WellnessScheduler.schedule(app)
        registerCompanionReceiver()
        viewModelScope.launch {
            pcBridge.state.collect { st ->
                if (st == PcConnectionState.CONNECTED && _pcPairing.value != null) {
                    pcBridge.applyWatchMode(_pcFlags.value, paused = false, enabled = _pcFlags.value.mode == PcMode.WATCH)
                }
                if (st != PcConnectionState.CONNECTED && st != PcConnectionState.PAUSED) {
                    focusStartedAt = 0L
                    lastFocusKey = ""
                }
            }
        }
        viewModelScope.launch {
            pcBridge.status.collect { status -> handlePcStatus(status) }
        }
        viewModelScope.launch {
            pcBridge.watchFrame.filterNotNull().collect { frame -> maybeNarrateWatchFrame(frame) }
        }
        viewModelScope.launch {
            pcBridge.incomingChat.collect { text -> sendMessage(text) }
        }
        _pcPairing.value?.let { p -> pcBridge.connect(p) }
        if (_settings.value.remoteSkillsEnabled && _settings.value.skillsUrl.isNotBlank()) refreshRemoteSkills()
        viewModelScope.launch {
            delay(2500)
            maybeSeasonalGreeting()
            maybeAnnounceNotes()
        }
        viewModelScope.launch {
            delay(4500)
            maybeAutoMorningDream()
        }
    }

    private fun registerCompanionReceiver() {
        if (pcReceiverRegistered) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                when (intent?.action) {
                    WakeWordService.ACTION_WAKE -> handleWakeWord(intent.getStringExtra(WakeWordService.EXTRA_WAKE_TEXT))
                    LooiNotificationListener.ACTION_NOTIFICATION_ALERT ->
                        handleNotificationAlert(intent.getStringExtra(LooiNotificationListener.EXTRA_APP_LABEL) ?: "app")
                    ReminderScheduler.ACTION_REMINDER_FIRED ->
                        handleReminderFired(intent.getLongExtra("id", -1L), intent.getStringExtra("text") ?: "")
                    ReminderScheduler.ACTION_REMINDER_STATE -> refreshReminders()
                    ReminderScheduler.ACTION_BRIEFING_FIRED -> {
                        val briefingText = intent.getStringExtra("briefing_text").orEmpty()
                        if (briefingText.isNotBlank()) {
                            _mood.value = LooiMood.EMPOLGADO
                            _phrase.value = briefingText.take(240)
                        }
                    }
                }
            }
        }
        companionReceiver = receiver
        val filter = IntentFilter().apply {
            addAction(WakeWordService.ACTION_WAKE)
            addAction(LooiNotificationListener.ACTION_NOTIFICATION_ALERT)
            addAction(ReminderScheduler.ACTION_REMINDER_FIRED)
            addAction(ReminderScheduler.ACTION_REMINDER_STATE)
            addAction(ReminderScheduler.ACTION_BRIEFING_FIRED)
        }
        try {
            ContextCompat.registerReceiver(app, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            pcReceiverRegistered = true
        } catch (_: Exception) {
        }
    }

    private fun handleWakeWord(text: String?) {
        if (effectiveNight() || live.active.value) return
        if (chatActiveFlag || wakeState.active) return
        if (_muted.value) {
            touch()
            _wakeNotice.value = "Estou no mudo. Desative o mudo para eu responder por voz."
            return
        }
        cancelAi()
        touch()
        stopSpeech()
        playSfx(Sfx.WAKE)
        beginWakeConversation(WakePhraseMatcher.extractCommand(text.orEmpty()))
    }

    private fun beginWakeConversation(initialCommand: String) {
        wakeConversationId++
        wakeListenGeneration++
        wakeReplyJob?.cancel()
        wakeReplyJob = null
        wakeTimeoutJob?.cancel()
        wakeTimeoutJob = null
        wakeRecognizerJob?.cancel()
        wakeRecognizerJob = null
        stopWakeRecognizer()
        _wakeConversationPartial.value = ""
        if (initialCommand.isNotBlank()) {
            sendWakeCommand(initialCommand)
            return
        }
        wakeState = WakeConversationState().start(SystemClock.uptimeMillis())
        publishWakeConversation()
        startWakeTimeoutWatcher()
        startWakeRecognizerSoon()
    }

    private fun sendWakeCommand(raw: String) {
        val command = raw.trim()
        if (command.isEmpty()) return
        val conversationId = wakeConversationId
        wakeListenGeneration++
        wakeTimeoutJob?.cancel()
        wakeTimeoutJob = null
        wakeRecognizerJob?.cancel()
        wakeRecognizerJob = null
        stopWakeRecognizer()
        _wakeConversationPartial.value = ""
        wakeState = WakeConversationState().commandCaptured()
        publishWakeConversation()
        val startedAt = SystemClock.uptimeMillis()
        wakeReplyJob?.cancel()
        wakeReplyJob = viewModelScope.launch {
            sendMessage(command)
            var quietSince = 0L
            while (conversationId == wakeConversationId && wakeState.stage == WakeConversationStage.BUSY) {
                val now = SystemClock.uptimeMillis()
                val busy = _thinking.value || _ttsGenerating.value || _speaking.value
                if (busy) {
                    quietSince = 0L
                } else {
                    if (quietSince == 0L) quietSince = now
                    if (now - startedAt >= REPLY_MIN_SETTLE_MS && now - quietSince >= REPLY_QUIET_MS) break
                }
                if (now - startedAt > WAKE_REPLY_TIMEOUT_MS) break
                delay(50L)
            }
            if (conversationId != wakeConversationId || wakeState.stage != WakeConversationStage.BUSY) return@launch
            wakeReplyJob = null
            if (_muted.value || effectiveNight()) {
                finishWakeConversation()
                return@launch
            }
            val now = SystemClock.uptimeMillis()
            val next = wakeState.replyFinished(
                continuous = _settings.value.continuousConversation,
                now = now,
                windowMs = WakeConversationState.FOLLOW_UP_WINDOW_MS
            )
            if (next.followUp) {
                wakeState = next
                publishWakeConversation()
                startWakeTimeoutWatcher()
                startWakeRecognizerSoon(WAKE_FOLLOW_UP_DELAY_MS)
            } else {
                finishWakeConversation()
            }
        }
    }

    private fun publishWakeConversation() {
        _wakeConversationStage.value = wakeState.stage
        syncMicState()
    }

    private fun finishWakeConversation() {
        wakeConversationId++
        wakeListenGeneration++
        wakeReplyJob?.cancel()
        wakeReplyJob = null
        wakeTimeoutJob?.cancel()
        wakeTimeoutJob = null
        wakeRecognizerJob?.cancel()
        wakeRecognizerJob = null
        releaseWakeRecognizer()
        wakeState = WakeConversationState()
        _wakeConversationStage.value = WakeConversationStage.IDLE
        _wakeConversationPartial.value = ""
        syncMicState()
    }

    private fun failWakeConversation(message: String) {
        _wakeNotice.value = message
        finishWakeConversation()
    }

    fun cancelWakeConversation() {
        if (!wakeState.active) return
        val wasBusy = wakeState.stage == WakeConversationStage.BUSY
        finishWakeConversation()
        if (wasBusy) {
            stopSpeech()
            cancelAi()
        }
    }

    fun interruptWakeSpeaking() {
        if (wakeState.stage != WakeConversationStage.BUSY || !_settings.value.bargeIn) return
        wakeReplyJob?.cancel()
        wakeReplyJob = null
        wakeListenGeneration++
        wakeRecognizerJob?.cancel()
        wakeRecognizerJob = null
        wakeTimeoutJob?.cancel()
        wakeTimeoutJob = null
        releaseWakeRecognizer()
        interruptSpeaking()
        _wakeConversationPartial.value = ""
        wakeState = wakeState.bargeIn(SystemClock.uptimeMillis(), WakeConversationState.LISTEN_WINDOW_MS)
        if (!wakeState.listening) return
        publishWakeConversation()
        startWakeTimeoutWatcher()
        startWakeRecognizerSoon(80L)
    }

    private fun startWakeTimeoutWatcher() {
        wakeTimeoutJob?.cancel()
        wakeTimeoutJob = viewModelScope.launch {
            while (wakeState.listening) {
                if (wakeState.isExpired(SystemClock.uptimeMillis())) {
                    wakeTimeoutJob = null
                    finishWakeConversation()
                    return@launch
                }
                delay(80L)
            }
        }
    }

    private fun startWakeRecognizerSoon(delayMs: Long = 0L) {
        wakeRecognizerJob?.cancel()
        val generation = ++wakeListenGeneration
        wakeRecognizerJob = viewModelScope.launch {
            if (delayMs > 0L) delay(delayMs)
            startWakeRecognizerNow(generation)
        }
    }

    private fun scheduleWakeRestart(delayMs: Long) {
        val generation = wakeListenGeneration
        wakeRecognizerJob?.cancel()
        wakeRecognizerJob = viewModelScope.launch {
            delay(delayMs)
            if (generation != wakeListenGeneration || !wakeState.listening) return@launch
            if (wakeState.isExpired(SystemClock.uptimeMillis())) {
                finishWakeConversation()
                return@launch
            }
            startWakeRecognizerNow(generation)
        }
    }

    private suspend fun startWakeRecognizerNow(generation: Int) {
        if (generation != wakeListenGeneration || !wakeState.listening) return
        if (ContextCompat.checkSelfPermission(app, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            failWakeConversation("Permita o microfone para eu te ouvir.")
            return
        }
        val releaseDeadline = SystemClock.uptimeMillis() + 900L
        while (MicCoordinator.wakeMicHeld && SystemClock.uptimeMillis() < releaseDeadline) delay(20L)
        if (generation != wakeListenGeneration || !wakeState.listening) return
        if (MicCoordinator.wakeMicHeld) {
            failWakeConversation("Microfone ainda ocupado. Chame o LOOI de novo em instantes.")
            return
        }
        val recognizer = ensureWakeRecognizer()
        if (recognizer == null) {
            failWakeConversation("Reconhecimento de voz indisponível neste aparelho.")
            return
        }
        try {
            recognizer.cancel()
        } catch (_: Exception) {
        }
        if (generation != wakeListenGeneration || !wakeState.listening) return
        try {
            recognizer.startListening(wakeListenIntent())
        } catch (_: Exception) {
            _wakeConversationPartial.value = ""
            if (wakeState.isExpired(SystemClock.uptimeMillis())) finishWakeConversation()
            else scheduleWakeRestart(350L)
        }
    }

    private fun ensureWakeRecognizer(): SpeechRecognizer? {
        wakeRecognizer?.let { return it }
        if (!SpeechRecognizer.isRecognitionAvailable(app)) return null
        val created = runCatching { SpeechRecognizer.createSpeechRecognizer(app) }.getOrNull() ?: return null
        created.setRecognitionListener(wakeRecognitionListener)
        wakeRecognizer = created
        return created
    }

    private fun stopWakeRecognizer() {
        try {
            wakeRecognizer?.cancel()
        } catch (_: Exception) {
        }
    }

    private fun releaseWakeRecognizer() {
        val recognizer = wakeRecognizer
        wakeRecognizer = null
        if (recognizer != null) {
            try {
                recognizer.cancel()
            } catch (_: Exception) {
            }
            try {
                recognizer.destroy()
            } catch (_: Exception) {
            }
        }
    }

    private fun wakeListenIntent(): Intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR")
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "pt-BR")
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, app.packageName)
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1300L)
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 900L)
    }

    private fun handleWakeHeard(raw: String) {
        if (!wakeState.listening) return
        _wakeConversationPartial.value = ""
        val extracted = WakePhraseMatcher.extractCommand(raw)
        val command = when {
            extracted.isNotBlank() -> extracted
            WakePhraseMatcher.matches(raw) -> ""
            else -> raw.trim()
        }
        if (command.isBlank()) {
            val stage = if (wakeState.followUp) WakeConversationStage.FOLLOW_UP else WakeConversationStage.LISTENING
            wakeState = wakeState.resetDeadline(stage, SystemClock.uptimeMillis(), WakeConversationState.LISTEN_WINDOW_MS)
            publishWakeConversation()
            startWakeTimeoutWatcher()
            startWakeRecognizerSoon(180L)
            return
        }
        sendWakeCommand(command)
    }

    private fun handleWakeNoMatch() {
        if (!wakeState.listening) return
        if (wakeState.isExpired(SystemClock.uptimeMillis())) {
            finishWakeConversation()
            return
        }
        scheduleWakeRestart(220L)
    }

    private val wakeRecognitionListener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {}
        override fun onBeginningOfSpeech() {
            if (wakeState.listening) wakeState = wakeState.speechDetected(SystemClock.uptimeMillis())
        }
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onEvent(eventType: Int, params: Bundle?) {}

        override fun onPartialResults(partialResults: Bundle?) {
            if (!wakeState.listening) return
            val text = partialResults
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                .orEmpty()
                .trim()
            if (text.isEmpty()) return
            wakeState = wakeState.speechDetected(SystemClock.uptimeMillis())
            _wakeConversationPartial.value = text
        }

        override fun onResults(results: Bundle?) {
            if (!wakeState.listening) return
            val text = results
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                .orEmpty()
                .trim()
            _wakeConversationPartial.value = ""
            if (text.isEmpty()) {
                handleWakeNoMatch()
                return
            }
            handleWakeHeard(text)
        }

        override fun onError(error: Int) {
            if (error == SpeechRecognizer.ERROR_CLIENT) return
            if (!wakeState.listening) return
            _wakeConversationPartial.value = ""
            val now = SystemClock.uptimeMillis()
            when (error) {
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                    failWakeConversation("Permita o microfone para eu te ouvir.")
                SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                    failWakeConversation("Sem conexão para reconhecer a voz. Tente de novo ou use o chat.")
                SpeechRecognizer.ERROR_AUDIO -> failWakeConversation("Deu um probleminha no microfone.")
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> {
                    releaseWakeRecognizer()
                    if (wakeState.isExpired(now)) finishWakeConversation() else scheduleWakeRestart(350L)
                }
                SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> handleWakeNoMatch()
                else -> if (wakeState.isExpired(now)) finishWakeConversation() else scheduleWakeRestart(350L)
            }
        }
    }

    private fun startWakeIfPermitted() {
        if (_settings.value.wakeWordEnabled.not()) {
            WakeWordService.stop(app)
            _wakeNotice.value = null
            return
        }
        val granted = ContextCompat.checkSelfPermission(app, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            _wakeNotice.value = "Permita o microfone para ativar a palavra-chave LOOI."
            WakeWordService.stop(app)
            return
        }
        _wakeNotice.value = null
        WakeWordService.start(app)
    }

    fun setChatListening(active: Boolean) {
        chatListeningFlag = active
        _chatListening.value = active
        syncMicState()
    }

    fun setChatActive(active: Boolean) {
        chatActiveFlag = active
        if (!active) {
            chatListeningFlag = false
            _chatListening.value = false
        }
        recomputeChatActive()
    }

    private fun recomputeChatActive() {
        _chatActive.value = chatActiveFlag && appForeground
        syncMicState()
    }

    private fun observeMicState() {
        viewModelScope.launch { _settings.collect { syncMicState() } }
        viewModelScope.launch { live.active.collect { syncMicState() } }
        viewModelScope.launch { _ttsGenerating.collect { syncMicState() } }
        viewModelScope.launch { _speaking.collect { syncMicState() } }
        viewModelScope.launch { _chatActive.collect { syncMicState() } }
        viewModelScope.launch { _chatListening.collect { syncMicState() } }
        viewModelScope.launch { _testingVoice.collect { syncMicState() } }
        viewModelScope.launch { _thinking.collect { syncMicState() } }
        viewModelScope.launch { _wakeConversationStage.collect { syncMicState() } }
    }

    private fun syncMicState() {
        val granted = ContextCompat.checkSelfPermission(app, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        val s = _settings.value
        MicCoordinator.setState(
            MicCoordinator.resolve(
                wakeEnabled = s.wakeWordEnabled,
                hasMicPermission = granted,
                liveActive = live.active.value,
                ttsGenerating = _ttsGenerating.value,
                speaking = _speaking.value,
                chatActive = _chatActive.value || _testingVoice.value,
                chatListening = _chatListening.value,
                thinking = _thinking.value,
                wakeConversation = _wakeConversationStage.value != WakeConversationStage.IDLE
            )
        )
    }

    private fun applySettingsSideEffects(old: LooiSettings, new: LooiSettings) {
        RobotSoundSynth.enabled = new.soundEffects
        cameraController.setPaused(!new.cameraEnabled)
        if (new.wakeWordEnabled != old.wakeWordEnabled) {
            if (!new.wakeWordEnabled && wakeState.active) finishWakeConversation()
            startWakeIfPermitted()
        }
        if (old.briefingEnabled != new.briefingEnabled || old.briefingTime != new.briefingTime) {
            if (new.briefingEnabled) ReminderScheduler.scheduleBriefing(app, new.briefingTime)
            else ReminderScheduler.cancelBriefing(app)
        }
        if (old.birthday != new.birthday) {
            _seasonal.value = SeasonalEvents.themeFor(Calendar.getInstance(), new.birthday)
        }
        if (old.affection != new.affection) {
            updateEmotion(_emotion.value.copy(affection = new.affection))
        }
        if (new.remoteSkillsEnabled && (new.skillsUrl != old.skillsUrl || !old.remoteSkillsEnabled)) {
            refreshRemoteSkills()
        }
        if (new.nightMode && !old.nightMode) {
            stopSpeech()
            if (wakeState.active) finishWakeConversation()
            behaviorJob?.cancel()
            _behavior.value = null
            if (_mood.value != LooiMood.DORMINDO && _mood.value != LooiMood.SONOLENTO) {
                _mood.value = LooiMood.DORMINDO
                _phrase.value = LooiMood.DORMINDO.phrase
            }
        } else if (!new.nightMode && old.nightMode && !_autoNight.value && _mood.value == LooiMood.DORMINDO) {
            _mood.value = LooiMood.FELIZ
            _phrase.value = LooiMood.FELIZ.phrase
        }
        if (new.discreetMode && !old.discreetMode) {
            behaviorJob?.cancel()
            _behavior.value = null
            stopSpeech()
        }
        if (!new.cameraEnabled) {
            _visionGaze.value = null
        }
        _alarmStatus.value = ReminderScheduler.formatStatus(app)
    }

    private fun maybeSeasonalGreeting() {
        val theme = SeasonalEvents.themeFor(Calendar.getInstance(), _settings.value.birthday)
        _seasonal.value = theme
        if (theme == SeasonalTheme.NONE) return
        val today = settingsStore.todayKey()
        lastSeasonalCheckDay = today
        val key = "seasonal_greet_${theme.name}_$today"
        if (db.kvGet(key) != null || isQuietMode() || !canNarrateProactive()) return
        val g = SeasonalEvents.greeting(theme, _settings.value.userName) ?: return
        db.kvPut(key, "1")
        val extra = _remoteSkills.value?.seasonalPhrases?.randomOrNull()?.takeIf { it.isNotBlank() }
        deliverBotReply(
            if (extra != null) "$g $extra" else g,
            LooiMood.EMPOLGADO,
            LooiBehavior.CARINHOSO,
            appendToHistory = false,
            allowApiSpeech = false
        )
    }

    private fun maybeAnnounceNotes() {
        if (notesAnnounced) return
        val unread = _familyNotes.value.filter { !it.read }
        if (unread.isEmpty()) return
        notesAnnounced = true
        if (isQuietMode() || !canNarrateProactive()) return
        val first = unread.first()
        unread.forEach { runCatching { db.markFamilyNoteRead(it.id) } }
        _familyNotes.value = db.loadFamilyNotes()
        deliverBotReply(
            "Recebi um recado de ${first.sender} para você: ${first.text}",
            LooiMood.FELIZ,
            LooiBehavior.CARINHOSO,
            appendToHistory = false,
            allowApiSpeech = false
        )
    }

    private fun canNarrateProactive(): Boolean =
        !isQuietMode() && !_muted.value && !_thinking.value && !_speaking.value && !live.active.value &&
            !_chatListening.value && !_ttsGenerating.value && _wakeConversationStage.value == WakeConversationStage.IDLE

    private fun companionTick(tick: Int) {
        val nowWall = System.currentTimeMillis()
        val now = SystemClock.elapsedRealtime()
        if (live.active.value) {
            live.updateElapsed()
            if (!live.stopIfIdle(90_000L, "Encerrei o modo ao vivo após 90 segundos de silêncio.") &&
                _settings.value.liveVideo && cameraController.cameraActive.value && tick % 2 == 0
            ) {
                sendLiveSnapshot()
            }
        }
        val sleeping = _mood.value == LooiMood.DORMINDO || _mood.value == LooiMood.SONOLENTO
        if (sleeping || effectiveNight()) {
            val cal = Calendar.getInstance()
            val minuteKey = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
            if (minuteKey != lastStandbyMinute) {
                lastStandbyMinute = minuteKey
                _standbyClock.value = String.format(Locale.US, "%02d:%02d", cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
                _standbyNote.value = when {
                    effectiveNight() && !sleeping -> "Modo noturno silencioso"
                    _settings.value.discreetMode -> "Modo discreto"
                    else -> nextReminderLabel()
                }
            }
        } else if (_standbyClock.value != null) {
            _standbyClock.value = null
            _standbyNote.value = null
            lastStandbyMinute = -1
        }
        if (tick % 60 == 0) {
            val idleMin = ((now - lastInteraction) / 60_000f).coerceAtLeast(0f)
            val next = when {
                sleeping -> EmotionEngine.onRest(_emotion.value, 1f)
                idleMin > 3f -> EmotionEngine.onIgnore(_emotion.value, 1f)
                else -> _emotion.value
            }
            updateEmotion(next)
            if (idleMin > 5f && !isQuietMode() && _behavior.value == null && !_thinking.value && !_speaking.value && !live.active.value && _mood.value != LooiMood.DORMINDO && _mood.value != LooiMood.SONOLENTO) {
                val suggested = EmotionEngine.suggestMood(next)
                if (suggested != _mood.value && (suggested == LooiMood.SOLITARIO || suggested == LooiMood.TRISTE)) {
                    _mood.value = suggested
                    _phrase.value = suggested.phrase
                }
            }
        }
        if (tick % 10 == 0) {
            val today = settingsStore.todayKey()
            if (lastSeasonalCheckDay != today) {
                lastSeasonalCheckDay = today
                _seasonal.value = SeasonalEvents.themeFor(Calendar.getInstance(), _settings.value.birthday)
                maybeSeasonalGreeting()
            }
        }
        if (_activeChallenge.value != null) {
            if (nowWall > challengeEndsAt) finishChallenge(false)
            else if (_activeChallenge.value == "PISCA" && nowWall >= nextPiscaBlinkAt) {
                robotPiscaLoses()
            }
        }
        if (_alarmStatus.value.isBlank() && tick % 60 == 0) {
            _alarmStatus.value = ReminderScheduler.formatStatus(app)
        }
    }

    private fun nextReminderLabel(): String? {
        val next = _reminders.value.filter { !it.completed }.minByOrNull { it.triggerAtMillis } ?: return null
        return "Próximo: ${next.title.take(28)} • ${ReminderParser.formatDate(next.triggerAtMillis)}"
    }

    private fun sendLiveSnapshot() {
        if (live.active.value.not() || _settings.value.liveVideo.not()) return
        val bmp = cameraController.snapshotPreview() ?: return
        try {
            val jpeg = bitmapToJpeg(bmp, 384, 60)
            live.sendVideoFrame(jpeg)
        } catch (_: Exception) {
        }
    }

    private fun buildCompanionSystemPrompt(s: LooiSettings, mode: EconomyMode): String =
        CompanionPrompt.build(
            settings = s,
            mode = mode,
            facts = _facts.value,
            agenda = _agenda.value,
            reminders = _reminders.value,
            friendshipSummary = _friendship.value.summaryLine(),
            seasonal = _seasonal.value,
            emotion = _emotion.value,
            mood = _mood.value,
            familyNotes = _familyNotes.value,
            remoteSkillsLoaded = _remoteSkills.value != null
        )

    private fun updateEmotion(state: EmotionState) {
        val clamped = state.clamped()
        _emotion.value = clamped
        runCatching { db.kvPut("emotion_state", clamped.toJson()) }
    }

    private fun playSfx(sfx: Sfx) {
        if (isQuietMode() || _muted.value || !_settings.value.soundEffects) return
        RobotSoundSynth.enabled = true
        RobotSoundSynth.play(sfx)
    }

    private fun flashDizzy(ms: Long = 1200L) {
        _dizzy.value = true
        viewModelScope.launch {
            delay(ms)
            _dizzy.value = false
        }
    }

    private fun flashWink(side: Int = 0) {
        _wink.value = true
        if (side <= 0) _winkLeft.value = true
        if (side >= 0) _winkRight.value = true
        viewModelScope.launch {
            delay(450)
            _wink.value = false
            if (side <= 0) _winkLeft.value = false
            if (side >= 0) _winkRight.value = false
        }
    }

    private fun robotPiscaLoses() {
        if (_activeChallenge.value != "PISCA") return
        flashWink()
        finishChallenge(true)
    }

    // ---------------- Sensores / câmera ----------------

    fun onTapEye(side: Int = 0) {
        cancelAi()
        touch()
        behaviorJob?.cancel()
        _behavior.value = null
        flashWink(side)
        playSfx(Sfx.CLICK)
        triggerBehavior(LooiBehavior.TRAVESSO, phrase = "Hehe, ai meu olhinho! Cuidado com o dedo!")
    }

    fun onSensorDark(dark: Boolean) {
        if (_autoNight.value == dark) return
        _autoNight.value = dark
        if (dark) {
            if (!_settings.value.nightMode) {
                moodBeforeAutoNight = _mood.value.takeIf { it != LooiMood.DORMINDO }
                _mood.value = LooiMood.DORMINDO
                _phrase.value = LooiMood.DORMINDO.phrase
            }
            stopSpeech()
            if (wakeState.active) finishWakeConversation()
            behaviorJob?.cancel()
            _behavior.value = null
        } else if (!_settings.value.nightMode) {
            val restored = moodBeforeAutoNight ?: LooiMood.CURIOSO
            _mood.value = restored
            _phrase.value = restored.phrase
            moodBeforeAutoNight = null
        }
    }

    fun onSensorProximityNear() {
        if (isQuietMode()) return
        onRobotTap()
    }

    fun onSensorShake() {
        if (isQuietMode()) return
        cancelAi()
        touch()
        flashDizzy(1800L)
        playSfx(Sfx.SURPRISE)
        deliverBotReply(
            "Uau, tô tonto! Para de sacudir que meus parafusos vão sair!",
            LooiMood.ASSUSTADO,
            null,
            appendToHistory = false,
            allowApiSpeech = false
        )
    }

    fun onSensorTilt(offset: Offset) {
        _sensorGaze.value = Offset(offset.x.coerceIn(-1f, 1f), offset.y.coerceIn(-1f, 1f))
    }

    fun onPowerConnected(connected: Boolean) {
        if (!connected) return
        cameraController.setPowerSave(false)
        updateEmotion(EmotionEngine.onCharging(_emotion.value))
        if (isQuietMode()) return
        touch()
        playSfx(Sfx.CHARGER)
        deliverBotReply(
            "Oba, comidinha! Obrigado pela carga!",
            LooiMood.FELIZ,
            LooiBehavior.CARINHOSO,
            appendToHistory = false,
            allowApiSpeech = false
        )
    }

    fun onBatteryLevel(percent: Int, charging: Boolean) {
        val pct = percent.coerceIn(0, 100)
        _batteryPercent.value = pct
        cameraController.setPowerSave(pct <= 15 && !charging)
        _batteryLow.value = pct <= 15 && !charging
        if (charging || pct > 25) lowBatteryWarned = false
        if (pct <= 15 && !charging && !lowBatteryWarned && !isQuietMode()) {
            val now = System.currentTimeMillis()
            if (now - lastBatteryWarnAt > 30 * 60_000L) {
                lastBatteryWarnAt = now
                lowBatteryWarned = true
                playSfx(Sfx.SAD)
                deliverBotReply(
                    "Tô com pouca bateria, $pct por cento. Me coloca no carregador?",
                    LooiMood.SONOLENTO,
                    null,
                    appendToHistory = false,
                    allowApiSpeech = false
                )
            }
        }
    }

    fun shutdown() {
        runCatching { finishWakeConversation() }
        runCatching { behaviorJob?.cancel() }
        runCatching { photoJob?.cancel() }
        runCatching { if (live.active.value) stopLive(null) }
        runCatching { stopSpeech() }
        runCatching { cancelAi() }
        runCatching { music.stop() }
        runCatching { PhoneScreenService.stop(app) }
        runCatching { FloatingBubbleService.stop(app) }
        runCatching { WakeWordService.stop(app) }
        MicCoordinator.reset()
        runCatching { pcBridge.disconnect() }
        runCatching { cameraController.setCaptureAllowed(false) }
    }

    fun onAppForeground(foreground: Boolean) {
        appForeground = foreground
        cameraController.setCaptureAllowed(foreground && _settings.value.cameraEnabled)
        if (foreground) {
            refreshUsage()
            _reminders.value = db.loadReminders()
            ensureFloatingBubble()
            if (_settings.value.wakeWordEnabled) startWakeIfPermitted()
        } else {
            chatListeningFlag = false
            _chatListening.value = false
        }
        recomputeChatActive()
    }

    private fun handleFace(signal: FaceSignal) {
        if (!_settings.value.cameraEnabled) return
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            if (signal.present) {
                lastFaceSeenAt = now
                if (now - lastFaceGazeAt > 90L) {
                    lastFaceGazeAt = now
                    _visionGaze.value = Offset(signal.lookX.coerceIn(-1f, 1f), signal.lookY.coerceIn(-1f, 1f))
                }
                eyeContactAccum += 0.25f
                if (eyeContactAccum >= 5f) {
                    eyeContactAccum -= 5f
                    _friendship.value = db.bumpFriendship(eyeSec = 5, affection = 1)
                }
                val challenge = _activeChallenge.value
                if (challenge == "SORRISO" && signal.smiling) {
                    finishChallenge(true)
                } else if (challenge == "SORRISO" && signal.faceCount == 0) {
                    finishChallenge(false)
                } else if (challenge == "PISCA" && signal.eyesClosed) {
                    finishChallenge(false)
                }
                if (signal.smiling && challenge == null && now - lastSmileReactionAt > 120_000L &&
                    canNarrateProactive() && _behavior.value == null && SystemClock.elapsedRealtime() - lastInteraction > 8_000L
                ) {
                    lastSmileReactionAt = now
                    triggerBehavior(LooiBehavior.CARINHOSO, phrase = "Own, você sorriu! Ficou lindo demais!")
                }
            } else {
                _visionGaze.value = null
            }
        }
    }

    private fun handleIdentity(person: PersonProfile?, embedding: List<Float> = emptyList()) {
        if (!_settings.value.cameraEnabled) return
        if (person == null) {
            if (embedding.isEmpty() || _pendingUnknown.value != null) return
            val nowMs = System.currentTimeMillis()
            if (nowMs - lastUnknownAt < 60_000L) return
            lastUnknownAt = nowMs
            _pendingUnknown.value = embedding
            viewModelScope.launch {
                if (canNarrateProactive() && SystemClock.elapsedRealtime() - lastInteraction > 2_500L) {
                    deliverBotReply(
                        "Vi um rosto que ainda não conheço! Quer me dizer quem é?",
                        LooiMood.CURIOSO, LooiBehavior.ATENTO, appendToHistory = false, allowApiSpeech = false
                    )
                }
            }
            return
        }
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            if (person.id == lastIdentityPersonId && now - lastIdentityAt < 120_000L) return@launch
            lastIdentityPersonId = person.id
            lastIdentityAt = now
            runCatching {
                db.upsertPerson(person.copy(lastSeenAt = now))
                _people.value = db.loadPeople()
            }
            if (canNarrateProactive() && SystemClock.elapsedRealtime() - lastInteraction > 2_500L) {
                playSfx(Sfx.HAPPY)
                deliverBotReply(
                    "Oi, ${person.displayName}! Que bom te ver!",
                    LooiMood.FELIZ,
                    LooiBehavior.CARINHOSO,
                    appendToHistory = false,
                    allowApiSpeech = false
                )
            }
        }
    }

    private fun handleObject(label: String) {
        val key = label.lowercase(Locale.ROOT).trim()
        if (key.isBlank() || !_settings.value.cameraEnabled || isQuietMode()) return
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            if (!ObjectPerceptionEngine.shouldAnnounce(key, now, objectCooldowns)) return@launch
            if (!canNarrateProactive() || _behavior.value != null || SystemClock.elapsedRealtime() - lastInteraction < 4_000L) return@launch
            val remote = _remoteSkills.value?.objectReactions?.get(key)?.randomOrNull()
            val phrase = remote ?: ObjectPerceptionEngine.reactionFor(key, label)
            deliverBotReply(phrase, LooiMood.CURIOSO, LooiBehavior.EXPLORADOR, appendToHistory = false, allowApiSpeech = false)
        }
    }

    private fun handleGesture(gesture: String) {
        val key = gesture.uppercase(Locale.ROOT).trim()
        if (key.isBlank() || !_settings.value.cameraEnabled || isQuietMode()) return
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            gestureCooldowns.entries.removeAll { now - it.value > 30 * 60_000L }
            if (now - (gestureCooldowns[key] ?: 0L) < 20 * 60_000L) return@launch
            gestureCooldowns[key] = now
            when (key) {
                "VICTORY" -> {
                    takePhoto()
                    return@launch
                }
                "OPEN_PALM" -> {
                    if (!_muted.value) toggleMute()
                    deliverBotReply(
                        "Tô de mãos abertas: pausei minha voz e minhas falas! Para voltar, toque no botão de som.",
                        LooiMood.CURIOSO, LooiBehavior.ATENTO, appendToHistory = false, allowApiSpeech = false
                    )
                    return@launch
                }
            }
            if (!canNarrateProactive() || _behavior.value != null || SystemClock.elapsedRealtime() - lastInteraction < 4_000L) return@launch
            val phrase = when (key) {
                "THUMB_UP" -> "Joinha! Tô vendo que você aprova. Combinado!"
                "WAVE" -> "Oi! Tchau! Acenei de volta com os olhos, viu?"
                else -> "Uau, que gesto é esse? Me ensina depois!"
            }
            deliverBotReply(phrase, LooiMood.FELIZ, LooiBehavior.CARINHOSO, appendToHistory = false, allowApiSpeech = false)
        }
    }

    // ---------------- Câmera: fotos, OCR, visão, cadastro ----------------

    private suspend fun captureBitmapNow(): Bitmap? = withTimeoutOrNull(9_000L) {
        suspendCancellableCoroutine<Bitmap?> { cont ->
            cameraController.capturePhoto { bmp -> if (cont.isActive) cont.resume(bmp) }
        }
    }

    private suspend fun ocrFromCamera(): String = withTimeoutOrNull(7_000L) {
        suspendCancellableCoroutine<String> { cont ->
            cameraController.requestOcr { text -> if (cont.isActive) cont.resume(text) }
        }
    } ?: ""

    private fun bitmapToJpeg(src: Bitmap, maxSide: Int = 1024, quality: Int = 82): ByteArray {
        val maxDim = maxOf(src.width, src.height).coerceAtLeast(1)
        val scale = minOf(1f, maxSide.toFloat() / maxDim)
        val bmp = if (scale < 1f) Bitmap.createScaledBitmap(
            src,
            (src.width * scale).toInt().coerceAtLeast(1),
            (src.height * scale).toInt().coerceAtLeast(1),
            true
        ) else src
        return ByteArrayOutputStream().use { out ->
            bmp.compress(Bitmap.CompressFormat.JPEG, quality, out)
            if (bmp !== src) bmp.recycle()
            out.toByteArray()
        }
    }

    private suspend fun visionDescribe(question: String): String {
        val s = _settings.value
        if (!cameraController.cameraActive.value) return "A câmera está desligada ou sem permissão."
        if (!s.aiReady) return "Preciso da IA ligada e da chave Gemini para olhar de verdade."
        val bmp = captureBitmapNow() ?: return "Não consegui capturar a imagem da câmera agora."
        val jpeg = try {
            bitmapToJpeg(bmp, 448, 60)
        } finally {
            bmp.recycle()
        }
        val sys = buildCompanionSystemPrompt(s, s.economy) +
            "\nVocê está vendo uma foto tirada agora pela câmera do LOOI. Descreva apenas o que é visível, sem inventar. Se estiver escuro ou embaçado, diga que não deu para ver direito."
        val prompt = question.trim().ifBlank { "Descreva em até duas frases o que você está vendo agora." }
        return try {
            val result = withContext(Dispatchers.IO) {
                GeminiClient.vision(s.apiKey, prompt, jpeg, sys, 220, s.textModel)
            }
            recordVisionUsage(1, result.tokensIn + result.tokensOut)
            result.reply
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            "Não consegui olhar agora: ${e.message ?: "falha na visão"}"
        }
    }

    private suspend fun phoneScreenDescribe(question: String): String {
        val s = _settings.value
        if (!s.aiReady) return "Preciso da IA ligada e da chave Gemini para olhar sua tela."
        if (!PhoneScreenCapture.isActive()) return "A visualização da tela do celular está desligada. Toque em \"Olhar tela do celular\" e autorize."
        val jpeg = PhoneScreenCapture.capture(1024, 68) ?: return "Não consegui capturar sua tela agora."
        val sys = buildCompanionSystemPrompt(s, s.economy) +
            "\nVocê está vendo uma captura da tela do celular do usuário feita agora. Descreva apenas o que está visível, sem inventar. Se houver dados sensíveis (senhas, códigos, conversas privadas), não repita detalhes desnecessários; apenas comente de forma útil e respeitosa."
        val prompt = question.trim().ifBlank { "Descreva em até duas frases o que está na tela do celular agora." }
        return try {
            val result = withContext(Dispatchers.IO) {
                GeminiClient.vision(s.apiKey, prompt, jpeg, sys, 220, s.textModel)
            }
            recordVisionUsage(1, result.tokensIn + result.tokensOut)
            result.reply
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            "Não consegui olhar sua tela agora: ${e.message ?: "falha na visão"}"
        }
    }

    fun lookAtPhoneScreen(question: String = "") {
        touch()
        cancelAi()
        behaviorJob?.cancel()
        _behavior.value = null
        val s = _settings.value
        if (!s.aiReady) {
            deliverBotReply("Ative a IA e salve sua chave Gemini para eu olhar sua tela.", LooiMood.CURIOSO, null, appendToHistory = false)
            return
        }
        if (!PhoneScreenCapture.isActive()) {
            deliverBotReply("A captura da tela está desligada. Toque em \"Olhar tela do celular\" e autorize o compartilhamento.", LooiMood.CURIOSO, null, appendToHistory = false)
            return
        }
        _thinking.value = true
        _phrase.value = "Deixa eu olhar sua tela..."
        aiJob = viewModelScope.launch {
            val desc = phoneScreenDescribe(question.ifBlank { "Descreva em até duas frases o que está na tela do celular para ${s.userName.ifBlank { "seu humano" }}." })
            _thinking.value = false
            deliverBotReply(desc, LooiMood.CURIOSO, null, appendToHistory = false, allowApiSpeech = true)
        }
    }

    fun startPhoneScreenObservation(resultCode: Int, data: Intent) {
        touch()
        cancelAi()
        behaviorJob?.cancel()
        _behavior.value = null
        val s = _settings.value
        if (!s.aiReady) {
            deliverBotReply("Ative a IA e salve sua chave Gemini para eu olhar sua tela.", LooiMood.CURIOSO, null, appendToHistory = false)
            return
        }
        val started = runCatching { PhoneScreenService.start(app, resultCode, data) }.isSuccess
        if (!started) {
            deliverBotReply("Não consegui iniciar a captura da tela agora.", LooiMood.CURIOSO, null, appendToHistory = false)
            return
        }
        _thinking.value = true
        _phrase.value = "Deixa eu olhar sua tela..."
        aiJob = viewModelScope.launch {
            val active = PhoneScreenCapture.awaitActive(3500L)
            if (!active) {
                _thinking.value = false
                deliverBotReply("Não consegui iniciar a captura da tela. Verifique se autorizou o compartilhamento.", LooiMood.CURIOSO, null, appendToHistory = false)
                return@launch
            }
            delay(350L)
            val desc = phoneScreenDescribe("Descreva em até duas frases o que está na tela do celular para ${s.userName.ifBlank { "seu humano" }}.")
            _thinking.value = false
            deliverBotReply(desc, LooiMood.CURIOSO, null, appendToHistory = false, allowApiSpeech = true)
        }
    }

    fun lookAtCamera() {
        touch()
        cancelAi()
        behaviorJob?.cancel()
        _behavior.value = null
        val s = _settings.value
        if (!s.aiReady) {
            deliverBotReply("Ative a IA e salve sua chave Gemini para eu olhar de verdade.", LooiMood.CURIOSO, null, appendToHistory = false)
            return
        }
        if (!cameraController.cameraActive.value) {
            deliverBotReply("Ligue a câmera e permita o acesso para eu conseguir olhar.", LooiMood.CURIOSO, null, appendToHistory = false)
            return
        }
        _thinking.value = true
        _phrase.value = "Deixa eu olhar..."
        aiJob = viewModelScope.launch {
            val desc = visionDescribe("Descreva em até duas frases o que você está vendo agora para ${s.userName.ifBlank { "seu humano" }}.")
            _thinking.value = false
            deliverBotReply(desc, LooiMood.CURIOSO, null, appendToHistory = false, allowApiSpeech = true)
        }
    }

    fun readTextFromCamera() {
        touch()
        cancelAi()
        if (!cameraController.cameraActive.value) {
            deliverBotReply("Ligue a câmera e permita o acesso para eu tentar ler algum texto.", LooiMood.CURIOSO, null, appendToHistory = false)
            return
        }
        playSfx(Sfx.CLICK)
        _thinking.value = true
        _phrase.value = "Deixa eu tentar ler..."
        aiJob = viewModelScope.launch {
            val text = ocrFromCamera()
            _thinking.value = false
            if (text.isBlank()) {
                deliverBotReply(
                    "Não consegui enxergar nenhum texto legível agora. Aponte para algo com letras maiores e tente de novo.",
                    LooiMood.CURIOSO,
                    null,
                    appendToHistory = false
                )
            } else {
                val clean = text.replace(Regex("\\s+"), " ").trim().take(420)
                deliverBotReply("Li isso aqui: $clean", LooiMood.CURIOSO, null, appendToHistory = false)
            }
        }
    }

    private fun recordVisionUsage(calls: Int, tokens: Int) {
        val base = settingsStore.loadUsageToday()
        val updated = base.copy(visionCalls = base.visionCalls + calls, visionTokens = base.visionTokens + tokens)
        _usage.value = updated
        settingsStore.saveUsage(updated)
    }

    private fun recordPcScreenUsage(calls: Int, tokens: Int) {
        val base = settingsStore.loadUsageToday()
        val updated = base.copy(pcScreenCalls = base.pcScreenCalls + calls, pcScreenTokens = base.pcScreenTokens + tokens)
        _usage.value = updated
        settingsStore.saveUsage(updated)
    }

    private fun recordLiveUsage(calls: Int, seconds: Int) {
        val base = settingsStore.loadUsageToday()
        val updated = base.copy(liveCalls = base.liveCalls + calls, liveSeconds = base.liveSeconds + seconds)
        _usage.value = updated
        settingsStore.saveUsage(updated)
    }

    private suspend fun captureAndSavePhoto(filter: PhotoFilter, caption: String): Pair<Boolean, String> {
        if (!cameraController.cameraActive.value) return false to "Ligue a câmera e permita o acesso para tirar uma foto."
        val bmp = captureBitmapNow() ?: return false to "Não consegui capturar a foto. Verifique a câmera e tente de novo."
        val captionClean = caption.trim().ifBlank { "Férias com LOOI" }.take(46)
        val dateText = SimpleDateFormat("dd/MM/yyyy", Locale("pt", "BR")).format(Date())
        val weatherText = _settings.value.city.trim().takeIf { it.isNotBlank() }?.let { city ->
            weatherService.cached(city)?.let { "${it.tempC}°C · ${it.city.substringBefore(",")}" }
        }
        val footer = listOfNotNull(dateText, weatherText).joinToString(" · ")
        return try {
            val (file, applied) = withContext(Dispatchers.IO) {
                PhotoDecorator.savePhoto(
                    app, bmp, filter, captionClean, footer,
                    frame = true, looiEyes = true, hearts = true
                )
            }
            db.addPhoto(file.absolutePath, applied.name, captionClean)
            _photos.value = db.loadPhotos()
            true to "Clique! Foto salva no álbum com a legenda $captionClean."
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            false to "Não consegui salvar a foto: ${e.message ?: "erro"}"
        } finally {
            if (!bmp.isRecycled) bmp.recycle()
        }
    }

    fun takePhoto(filter: PhotoFilter = PhotoFilter.NATURAL, caption: String = "") {
        touch()
        cancelAi()
        photoJob?.cancel()
        behaviorJob?.cancel()
        _behavior.value = null
        if (!cameraController.cameraActive.value) {
            deliverBotReply("Ligue a câmera e permita o acesso para eu tirar uma foto.", LooiMood.CURIOSO, null, appendToHistory = false)
            return
        }
        photoJob = viewModelScope.launch {
            try {
                for (n in listOf(3, 2, 1)) {
                    _photoCountdown.value = n
                    playSfx(Sfx.TICK)
                    delay(800)
                }
                _photoCountdown.value = null
                playSfx(Sfx.SHUTTER)
                val (ok, msg) = captureAndSavePhoto(filter, caption)
                deliverBotReply(
                    msg,
                    if (ok) LooiMood.EMPOLGADO else LooiMood.CURIOSO,
                    null,
                    appendToHistory = false,
                    allowApiSpeech = false
                )
            } finally {
                _photoCountdown.value = null
            }
        }
    }

    fun deletePhoto(record: PhotoRecord) {
        runCatching { File(record.path).delete() }
        db.deletePhoto(record.id)
        _photos.value = db.loadPhotos()
    }

    fun photoUri(path: String): Uri? = try {
        FileProvider.getUriForFile(app, app.packageName + ".files", File(path))
    } catch (_: Exception) {
        null
    }

    fun enrollPerson(name: String, primary: Boolean, result: (String) -> Unit) {
        touch()
        val clean = name.trim().take(40)
        if (clean.isBlank()) {
            result("Digite o nome da pessoa primeiro.")
            return
        }
        if (!cameraController.cameraActive.value) {
            result("Ligue a câmera e permita o acesso para cadastrar um rosto.")
            return
        }
        if (!cameraController.faceModelLoaded.value) {
            result("O modelo MobileFaceNet não está em assets/mobilefacenet.tflite. Sem ele o cadastro por rosto fica desativado — o reconhecimento não será simulado.")
            return
        }
        viewModelScope.launch {
            val bmp = captureBitmapNow()
            if (bmp == null) {
                result("Não consegui capturar a câmera agora.")
                return@launch
            }
            val emb = try {
                withContext(Dispatchers.Default) { cameraController.enrollmentEmbedding(bmp) }
            } finally {
                bmp.recycle()
            }
            if (emb == null || emb.isEmpty()) {
                result("Não consegui detectar um rosto nítido. Posicione o rosto preenchendo bem o quadro e tente de novo.")
                return@launch
            }
            runCatching {
                db.upsertPerson(PersonProfile(name = clean, isPrimaryUser = primary || _people.value.isEmpty(), embedding = emb))
                _people.value = db.loadPeople()
            }.onSuccess {
                result("Rosto de $clean cadastrado! Para melhor precisão, mantenha o rosto centralizado e bem iluminado.")
            }.onFailure {
                result("Não consegui salvar o cadastro: ${it.message ?: "erro"}")
            }
        }
    }

    fun saveUnknownPerson(name: String, relationship: String = "", primary: Boolean = false) {
        val clean = name.trim().take(40)
        if (clean.isBlank()) return
        val emb = _pendingUnknown.value
        if (emb.isNullOrEmpty()) return
        runCatching {
            db.upsertPerson(PersonProfile(name = clean, relationship = relationship.trim().take(40), isPrimaryUser = primary, embedding = emb))
            _people.value = db.loadPeople()
        }
        _pendingUnknown.value = null
        deliverBotReply("Prazer, $clean! Agora eu já sei quem você é.", LooiMood.FELIZ, LooiBehavior.CARINHOSO, appendToHistory = false, allowApiSpeech = false)
    }

    fun dismissUnknownPerson() {
        _pendingUnknown.value = null
    }

    fun addPersonManual(name: String, relationship: String = "", primary: Boolean = false) {
        val clean = name.trim().take(40)
        if (clean.isBlank()) return
        runCatching {
            db.upsertPerson(PersonProfile(name = clean, relationship = relationship.trim().take(40), isPrimaryUser = primary || _people.value.isEmpty()))
            _people.value = db.loadPeople()
        }
    }

    fun removePerson(id: Long) {
        db.deletePerson(id)
        _people.value = db.loadPeople()
    }

    fun setPrimaryPerson(id: Long) {
        db.setPrimaryPerson(id)
        _people.value = db.loadPeople()
    }

    // ---------------- Companheiro: lembretes, notícias, briefing, jogos ----------------

    private fun refreshReminders() {
        _reminders.value = db.loadReminders()
    }

    fun addReminder(
        title: String,
        triggerAtMillis: Long,
        repeatDaily: Boolean = false,
        notes: String = "",
        category: String = "geral"
    ): Reminder? {
        val clean = title.trim().take(140)
        if (clean.isBlank()) return null
        if (!repeatDaily && triggerAtMillis <= System.currentTimeMillis() - 60_000L) return null
        val draft = Reminder(title = clean, notes = notes.take(300), triggerAtMillis = triggerAtMillis, repeatDaily = repeatDaily, category = category)
        val id = db.insertReminder(draft)
        if (id <= 0L) return null
        val saved = draft.copy(id = id)
        ReminderScheduler.schedule(app, saved)
        _alarmStatus.value = ReminderScheduler.formatStatus(app)
        refreshReminders()
        return saved
    }

    fun addReminderFromTime(title: String, timeHHmm: String, repeatDaily: Boolean): Boolean {
        val clean = title.trim()
        if (clean.isBlank()) return false
        val t = timeHHmm.trim()
        if (!Regex("^([01]?\\d|2[0-3]):[0-5]\\d$").matches(t)) return false
        val ts = ReminderParser.parseWhen("hoje ${normalizeTime(t) ?: t}") ?: return false
        return addReminder(clean, ts, repeatDaily) != null
    }

    fun addReminderNatural(title: String, whenText: String, repeatDaily: Boolean): Boolean {
        val clean = title.trim()
        if (clean.isBlank()) return false
        val ts = ReminderParser.parseWhen(whenText) ?: return false
        return addReminder(clean, ts, repeatDaily, notes = whenText.trim()) != null
    }

    fun completeReminder(id: Long) {
        val r = db.loadReminder(id) ?: return
        db.updateReminder(r.copy(completed = true, spoken = true))
        ReminderScheduler.cancel(app, id)
        refreshReminders()
    }

    fun deleteReminder(id: Long) {
        db.deleteReminder(id)
        ReminderScheduler.cancel(app, id)
        refreshReminders()
    }

    fun snoozeReminder(id: Long, minutes: Int = 10) {
        val r = db.loadReminder(id) ?: return
        val next = System.currentTimeMillis() + minutes.coerceIn(1, 240) * 60_000L
        if (r.repeatDaily) {
            ReminderScheduler.scheduleSnooze(app, id, r.title, next)
        } else {
            val updated = r.copy(
                triggerAtMillis = next,
                repeatDaily = false,
                completed = false,
                spoken = false
            )
            db.updateReminder(updated)
            ReminderScheduler.schedule(app, updated)
        }
        refreshReminders()
    }

    private fun handleReminderFired(id: Long, text: String) {
        refreshReminders()
        val title = _reminders.value.firstOrNull { it.id == id }?.title ?: text
        if (title.isNotBlank() && !effectiveNight() && !_settings.value.discreetMode) {
            _mood.value = LooiMood.FELIZ
            _phrase.value = "Lembrete: $title"
            behaviorJob?.cancel()
            _behavior.value = LooiBehavior.ATENTO
            behaviorJob = viewModelScope.launch {
                delay(7_000)
                if (_behavior.value == LooiBehavior.ATENTO) _behavior.value = null
            }
        }
    }

    private fun handleNotificationAlert(label: String) {
        if (!_settings.value.notificationAlerts) return
        if (effectiveNight()) return
        if (_settings.value.discreetMode) {
            NotificationHelper.notifyGeneric(app, 3100, NotificationHelper.CHANNEL_ALERTS, "LOOI discreto", "Chegou uma notificação no $label.")
            return
        }
        playSfx(Sfx.NOTIFICATION)
        deliverBotReply("Chegou uma mensagem no $label.", LooiMood.CURIOSO, null, appendToHistory = false, allowApiSpeech = false)
    }

    private fun handlePcStatus(status: PcStatus) {
        val st = pcBridge.state.value
        val flags = _pcFlags.value
        val now = System.currentTimeMillis()
        if (st != PcConnectionState.CONNECTED || status.blocked || status.paused || PcRules.isSensitive(status.app, status.title)) {
            focusStartedAt = 0L
            lastFocusKey = ""
            return
        }
        if (flags.healthyPause && PcRules.isFocusApp(status.app, status.title)) {
            if (lastFocusKey != status.app) {
                lastFocusKey = status.app
                focusStartedAt = now
            }
            val mins = ((now - focusStartedAt) / 60_000L).toInt()
            if (mins >= 120 && now - lastHealthyPauseAt > 45 * 60_000L && canSpeakProactivePc()) {
                PcRules.healthyPauseMessage(status.app, status.title, mins)?.let { msg ->
                    lastHealthyPauseAt = now
                    deliverBotReply(msg, LooiMood.CURIOSO, LooiBehavior.CARINHOSO, appendToHistory = false, allowApiSpeech = false)
                }
            }
        } else {
            focusStartedAt = 0L
            lastFocusKey = ""
        }
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        if (now - lastCinemaAt > 3 * 60 * 60_000L && canSpeakProactivePc()) {
            PcRules.cinemaSuggestion(status.app, status.title, hour)?.let { msg ->
                lastCinemaAt = now
                deliverBotReply(msg, LooiMood.FELIZ, null, appendToHistory = false, allowApiSpeech = false)
            }
        }
        if (status.idleSec >= 900 && now - lastIdleMsgAt > 20 * 60_000L && canSpeakProactivePc()) {
            PcRules.idleMessage(status.idleSec)?.let { msg ->
                lastIdleMsgAt = now
                deliverBotReply(msg, LooiMood.CURIOSO, LooiBehavior.CARENTE, appendToHistory = false, allowApiSpeech = false)
            }
        }
    }

    private fun canSpeakProactivePc(): Boolean =
        !isQuietMode() && !_muted.value && !_thinking.value && !_speaking.value && !live.active.value &&
            !_chatListening.value && _behavior.value == null && !_testingVoice.value &&
            !_ttsGenerating.value && _wakeConversationStage.value == WakeConversationStage.IDLE &&
            !_pcReading.value && faceRecentlyPresent() && SystemClock.elapsedRealtime() - lastInteraction > 8_000L

    fun checkNews() {
        touch()
        cancelAi()
        behaviorJob?.cancel()
        _behavior.value = null
        val s = _settings.value
        _thinking.value = true
        _phrase.value = "Vou dar uma olhada nas notícias..."
        aiJob = viewModelScope.launch {
            try {
                val city = s.city.trim()
                val local = if (city.isNotBlank()) {
                    runCatching { withContext(Dispatchers.IO) { newsRepo.headlines(NewsScope.CIDADE, city = city, lightOnly = s.lightNews) } }.getOrDefault(emptyList())
                } else emptyList()
                val brasil = withContext(Dispatchers.IO) { newsRepo.headlines(NewsScope.BRASIL, lightOnly = s.lightNews) }
                val items = (local.take(1) + brasil.take(3)).distinctBy { it.title }.take(4)
                if (items.isEmpty()) {
                    deliverBotReply("Não consegui carregar as notícias agora. Tenta de novo daqui a pouco.", LooiMood.CURIOSO, null)
                } else {
                    val body = "Nas notícias de agora: " + items.joinToString("; ") { item ->
                        item.title + if (item.source.isNotBlank()) " (${item.source})" else ""
                    } + "."
                    deliverBotReply(body, LooiMood.CURIOSO, LooiBehavior.ATENTO)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _thinking.value = false
                deliverBotReply("Não consegui buscar as notícias agora: ${e.message ?: "sem internet"}", LooiMood.CURIOSO, null)
            }
        }
    }

    private fun deliverBriefing() {
        val s = _settings.value
        if (effectiveNight() || s.discreetMode) return
        touch()
        viewModelScope.launch {
            val parts = ArrayList<String>()
            val name = s.userName.trim()
            parts.add(if (name.isBlank()) "Bom dia!" else "Bom dia, $name!")
            val seasonal = SeasonalEvents.greeting(_seasonal.value, name).orEmpty()
            if (seasonal.isNotBlank()) parts.add(seasonal)
            val city = s.city.trim()
            if (city.isNotBlank()) {
                runCatching { withContext(Dispatchers.IO) { weatherRepo.get(city) } }.onSuccess { parts.add(it.detailedSpoken()) }
                    .onFailure { parts.add("Não consegui consultar o clima agora.") }
            }
            runCatching {
                val items = withContext(Dispatchers.IO) { newsRepo.headlines(NewsScope.BRASIL, lightOnly = s.lightNews).take(2) }
                if (items.isNotEmpty()) parts.add("Nas notícias: " + items.joinToString("; ") { it.title } + ".")
            }.onFailure { }
            val rems = _reminders.value.filter { !it.completed }.sortedBy { it.triggerAtMillis }.take(4)
            if (rems.isNotEmpty()) {
                parts.add("Seus lembretes: " + rems.joinToString("; ") { "${it.title} em ${ReminderParser.formatDate(it.triggerAtMillis)}" } + ".")
            } else {
                parts.add("Você não tem lembretes pendentes.")
            }
            deliverBotReply(parts.joinToString(" "), LooiMood.EMPOLGADO, LooiBehavior.ATENTO, appendToHistory = false, allowApiSpeech = true)
        }
    }

    private fun jokenpoPhrase(moveRaw: String): String {
        val n = Brain.normalizeText(moveRaw)
        val user = when {
            n.contains("pedra") || n.contains("rock") || n.contains("stone") -> "PEDRA"
            n.contains("papel") || n.contains("paper") -> "PAPEL"
            n.contains("tesoura") || n.contains("scissor") -> "TESOURA"
            else -> return "Escolha pedra, papel ou tesoura!"
        }
        val robot = listOf("PEDRA", "PAPEL", "TESOURA").random()
        val win = (user == "PEDRA" && robot == "TESOURA") || (user == "PAPEL" && robot == "PEDRA") || (user == "TESOURA" && robot == "PAPEL")
        val draw = user == robot
        _friendship.value = db.bumpFriendship(jokes = 1)
        val result = when {
            draw -> "Empatou! Jogamos igual. Vamos de novo?"
            win -> "Você ganhou! Essa foi sorte, hein?"
            else -> "Eu ganhei! Haha, treina mais!"
        }
        return "Você escolheu ${user.lowercase(Locale.forLanguageTag("pt-BR"))} e eu escolhi ${robot.lowercase(Locale.forLanguageTag("pt-BR"))}. $result"
    }

    fun playJokenpo(move: String) {
        touch()
        cancelAi()
        val phrase = jokenpoPhrase(move)
        val userWon = phrase.contains("Você ganhou")
        val draw = phrase.contains("Empatou")
        if (phrase.startsWith("Escolha")) {
            deliverBotReply(phrase, LooiMood.CURIOSO, null, appendToHistory = false)
            return
        }
        playSfx(if (userWon) Sfx.GAME_WIN else if (draw) Sfx.CLICK else Sfx.GAME_LOSE)
        deliverBotReply(
            phrase,
            if (userWon) LooiMood.EMPOLGADO else if (draw) LooiMood.BRINCALHAO else LooiMood.BRINCALHAO,
            if (userWon) LooiBehavior.COMPETITIVO else LooiBehavior.TRAVESSO,
            appendToHistory = false
        )
    }

    fun startGame(kind: String) {
        touch()
        cancelAi()
        if (!cameraController.cameraActive.value) {
            deliverBotReply("Ligue a câmera e permita o acesso para jogarmos olhando um para o outro.", LooiMood.CURIOSO, null, appendToHistory = false)
            return
        }
        val k = when {
            kind.uppercase(Locale.ROOT).contains("PISCA") || kind.uppercase(Locale.ROOT).contains("WINK") -> "PISCA"
            else -> "SORRISO"
        }
        _activeChallenge.value = k
        challengeEndsAt = System.currentTimeMillis() + 25_000L
        nextPiscaBlinkAt = System.currentTimeMillis() + Random.nextLong(4_500L, 9_500L)
        val msg = if (k == "SORRISO") {
            "Desafio do sorriso! Quem sorrir primeiro ganha! Mostra esse sorrisão pra mim!"
        } else {
            "Quem pisca primeiro perde! Encara eu! Não vale piscar... já!"
        }
        playSfx(Sfx.WAKE)
        deliverBotReply(msg, LooiMood.BRINCALHAO, LooiBehavior.COMPETITIVO, appendToHistory = false)
    }

    private fun finishChallenge(userWon: Boolean) {
        val kind = _activeChallenge.value ?: return
        _activeChallenge.value = null
        touch()
        val msg = when (kind) {
            "SORRISO" -> if (userWon) "Aí sim! Sorrisão lindo! Você ganhou o desafio do sorriso!" else "Poxa, ninguém sorriu a tempo. Vamos tentar de novo?"
            else -> if (userWon) "Você ganhou! Eu pisco primeiro... ops!" else "Você piscou primeiro! Eu ganhei! Hehe!"
        }
        playSfx(if (userWon) Sfx.GAME_WIN else Sfx.GAME_LOSE)
        _friendship.value = db.bumpFriendship(jokes = 1)
        deliverBotReply(
            msg,
            if (userWon) LooiMood.EMPOLGADO else LooiMood.BRINCALHAO,
            if (userWon) LooiBehavior.TRAVESSO else LooiBehavior.COMPETITIVO,
            appendToHistory = false
        )
    }

    // ---------------- PC Agent ----------------

    fun pcPairFromQr(raw: String): String? {
        val parsed = PcPairingStore.parseQr(raw)
        parsed.onSuccess { pairing ->
            pcConnect(pairing)
        }
        return parsed.exceptionOrNull()?.message
    }

    fun pcConnect(pairing: PcPairing) {
        pcStore.save(pairing)
        _pcPairing.value = pairing
        pcBridge.connect(pairing)
    }

    fun pcPairManual(name: String, host: String, portText: String, token: String, fingerprint: String): String? {
        val port = portText.trim().toIntOrNull()
            ?: return "Informe uma porta válida (padrão 8765)."
        val parsed = PcPairingStore.manual(name, host, port, token, fingerprint)
        parsed.onSuccess { pcConnect(it) }
        return parsed.exceptionOrNull()?.message
    }

    private fun maybeNarrateWatchFrame(frame: PcWatchFrame) {
        val s = _settings.value
        if (!s.aiReady || !_pcFlags.value.healthyPause || isQuietMode()) return
        if (!canNarrateProactive() || _behavior.value != null || _thinking.value || _pcReading.value) return
        val now = System.currentTimeMillis()
        if (now - lastWatchNarrationAt < 90_000L) return
        lastWatchNarrationAt = now
        _pcReading.value = true
        aiJob = viewModelScope.launch {
            try {
                val sys = buildCompanionSystemPrompt(s, s.economy) +
                    "\nVocê está acompanhando a tela do PC do usuário em segundo plano. Faça no máximo um comentário curto, útil e amigável em pt-BR sobre o que mudou, sem inventar."
                val vision = withContext(Dispatchers.IO) {
                    GeminiClient.vision(s.apiKey, "O que mudou na tela do meu PC? Comente em uma frase curta.", frame.jpeg, sys, 120, s.textModel)
                }
                recordPcScreenUsage(1, vision.tokensIn + vision.tokensOut)
                deliverBotReply(vision.reply, LooiMood.CURIOSO, null, appendToHistory = false, allowApiSpeech = false)
            } catch (_: CancellationException) {
            } catch (_: Exception) {
            } finally {
                _pcReading.value = false
            }
        }
    }

    fun pcDisconnect() {
        pcBridge.disconnect()
    }

    fun pcUnpair() {
        pcBridge.disconnect()
        pcStore.clear()
        _pcPairing.value = null
        _pcFlags.value = pcStore.loadFlags()
    }

    fun pcUpdateFlags(flags: PcLocalFlags) {
        val clean = flags.copy(watchIntervalSec = flags.watchIntervalSec.coerceIn(30, 300))
        pcStore.saveFlags(clean)
        _pcFlags.value = clean
        if (pcBridge.state.value == PcConnectionState.CONNECTED || pcBridge.state.value == PcConnectionState.PAUSED) {
            pcBridge.applyWatchMode(clean, paused = false, enabled = clean.mode == PcMode.WATCH)
        }
    }

    fun pcSetMode(mode: PcMode) {
        pcUpdateFlags(_pcFlags.value.copy(mode = mode))
    }

    fun pcSetPaused(paused: Boolean) {
        pcBridge.setPaused(paused)
    }

    fun pcSelectMonitor(id: Int) {
        pcBridge.selectMonitor(id)
    }

    fun pcReconnect() {
        _pcPairing.value?.let { pcBridge.connect(it) }
    }

    private fun pcConnected(): Boolean {
        val st = pcBridge.state.value
        return st == PcConnectionState.CONNECTED || st == PcConnectionState.PAUSED || st == PcConnectionState.BLOCKED
    }

    private fun pcStatusText(): String {
        val st = pcBridge.state.value
        if (!pcConnected()) return "O PC não está conectado (${st.label})."
        val status = pcBridge.status.value
        val app = status.app.trim().ifBlank { "área de trabalho" }
        if (status.blocked) return "PC conectado, mas a tela atual está protegida pela privacidade. Não vou detalhar nem capturar."
        if (status.paused || st == PcConnectionState.PAUSED) return "PC conectado, mas a leitura de tela está pausada."
        if (PcRules.isSensitive(status.app, status.title)) return "PC conectado. Você está usando $app, que é um app sensível; não vou olhar a tela."
        val titlePart = if (status.title.isBlank() || PcRules.isSensitive(status.app, status.title)) "" else " — ${status.title.take(80)}"
        val idlePart = if (status.idleSec >= 60) " Ocioso há ${status.idleSec / 60} min." else ""
        return "PC conectado em $app$titlePart.$idlePart"
    }

    private suspend fun pcDescribe(question: String, focusActiveWindow: Boolean = false): String {
        val s = _settings.value
        val st = pcBridge.state.value
        val statusNow = pcBridge.status.value
        if (statusNow.blocked || st == PcConnectionState.BLOCKED) return "PC conectado, mas a tela atual está protegida pela privacidade. Não vou detalhar nem capturar."
        if (statusNow.paused || st == PcConnectionState.PAUSED) return "A leitura de tela do PC está pausada. Despausa antes de pedir para eu olhar."
        if (st != PcConnectionState.CONNECTED) return "O PC não está conectado. Confira o agente no computador e o pareamento."
        if (!s.aiReady) return "O PC está conectado, mas preciso da IA ligada com chave para analisar a imagem."
        _pcReading.value = true
        return try {
            val result = pcBridge.requestScreen(1024, 65, focusActiveWindow)
            when (result) {
                is ScreenResult.Frame -> {
                    val sys = buildCompanionSystemPrompt(s, s.economy) +
                        "\nVocê está vendo uma captura da tela do PC do usuário. Responda em pt-BR, em 1 a 3 frases. Não invente o que não está visível; se estiver ilegível, diga."
                    val prompt = question.trim().ifBlank { "O que está acontecendo na minha tela? Dê uma observação ou sugestão útil e amigável em uma ou duas frases." }
                    val vision = withContext(Dispatchers.IO) {
                        GeminiClient.vision(s.apiKey, prompt, result.jpeg, sys, 220, s.textModel)
                    }
                    recordPcScreenUsage(1, vision.tokensIn + vision.tokensOut)
                    vision.reply
                }
                is ScreenResult.Blocked -> "Essa tela está protegida pela privacidade do PC (${result.reason}), então não vou olhar nem descrever."
                is ScreenResult.Error -> "Não consegui ver a tela do PC: ${result.message}"
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            "Não consegui analisar a tela do PC agora: ${e.message ?: "erro"}"
        } finally {
            _pcReading.value = false
        }
    }

    fun pcInspectNow() {
        touch()
        cancelAi()
        _thinking.value = true
        _phrase.value = "Deixa eu espiar sua tela..."
        aiJob = viewModelScope.launch {
            val text = pcDescribe("")
            _thinking.value = false
            deliverBotReply(text, LooiMood.CURIOSO, null, appendToHistory = false)
        }
    }

    // ---------------- Skills remotas ----------------

    fun refreshRemoteSkills() {
        val s = _settings.value
        if (!s.remoteSkillsEnabled) {
            _skillsNotice.value = "Skills remotas desativadas."
            return
        }
        if (s.skillsUrl.isBlank()) {
            _skillsNotice.value = "Informe uma URL HTTPS de skills.json."
            return
        }
        viewModelScope.launch {
            _skillsNotice.value = "Buscando skills remotas..."
            skillsLoader.fetch(s.skillsUrl)
                .onSuccess { skills ->
                    _remoteSkills.value = skills
                    _skillsNotice.value = "Skills atualizadas: ${skills.jokes.size} piadas, ${skills.seasonalPhrases.size} frases, ${skills.objectReactions.size} reações."
                }
                .onFailure { e ->
                    _skillsNotice.value = e.message ?: "Falha ao buscar skills remotas."
                }
        }
    }

    fun setRemoteSkills(enabled: Boolean, url: String) {
        val clean = url.trim()
        if (enabled && clean.isNotBlank() && !clean.startsWith("https://")) {
            _skillsNotice.value = "Use uma URL HTTPS para skills remotas."
            return
        }
        updateSettings(_settings.value.copy(remoteSkillsEnabled = enabled, skillsUrl = clean))
        if (enabled) refreshRemoteSkills() else _skillsNotice.value = "Skills remotas desativadas. O cache local foi mantido."
    }

    fun clearSkillsNotice() {
        _skillsNotice.value = null
    }

    fun clearWakeNotice() {
        _wakeNotice.value = null
    }

    // ---------------- Diário / pessoas / família / amizade ----------------

    private fun maybeAutoMorningDream() {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        if (hour !in 4..12) return
        val today = settingsStore.todayKey()
        if (db.kvGet(KEY_AUTO_DREAM_DAY) == today) return
        val dayFmt = SimpleDateFormat("yyyyMMdd", Locale("pt", "BR"))
        if (_dreams.value.any { dayFmt.format(Date(it.date)) == dayFmt.format(Date()) }) {
            db.kvPut(KEY_AUTO_DREAM_DAY, today)
            return
        }
        val s = _settings.value
        val recentMoods = _moodLogs.value.takeLast(5).joinToString("; ") { "${it.mood}${if (it.note.isNotBlank()) " (${it.note.take(60)})" else ""}" }
        val memories = _facts.value.takeLast(8).joinToString("; ") { it.text.take(80) }
        val moodNow = _mood.value.label
        viewModelScope.launch {
            var generated: String? = null
            if (s.aiReady) {
                val sys = buildCompanionSystemPrompt(s, s.economy) +
                    "\nGere o sonho curto e bonito que o LOOI teve esta noite, inspirado nas memórias e no humor do usuário. 1 a 3 frases em pt-BR, sem inventar fatos novos sobre a vida real. O campo reply deve conter apenas o sonho."
                val prompt = "Minhas memórias: ${memories.ifBlank { "nenhuma ainda" }}. Humor recente: ${recentMoods.ifBlank { "tranquilo" }}. Humor agora: $moodNow. Conte o sonho de hoje."
                runCatching {
                    withContext(Dispatchers.IO) {
                        GeminiClient.chat(s.apiKey, listOf(AiTurn(true, prompt)), sys, 180, 0.95f, s.textModel)
                    }
                }.onSuccess { result ->
                    result.reply.trim().takeIf { it.isNotBlank() }?.let { generated = it }
                }
            }
            val dream = generated ?: run {
                val clue = _facts.value.lastOrNull()?.text?.take(60)?.ifBlank { null } ?: "um céu cheio de estrelas"
                "Sonhei com $clue. O humor estava $moodNow, e tudo parecia leve e quentinho como um abraço."
            }
            runCatching {
                db.addDream(dream.take(1200), moodNow)
                db.kvPut(KEY_AUTO_DREAM_DAY, today)
                _dreams.value = db.loadDreams()
            }
        }
    }

    fun addDream(text: String, mood: String = "") {
        val clean = text.trim().take(1200)
        if (clean.isBlank()) return
        runCatching {
            db.addDream(clean, mood.trim().take(40))
            _dreams.value = db.loadDreams()
        }
    }

    fun deleteDream(id: Long) {
        db.deleteDream(id)
        _dreams.value = db.loadDreams()
    }

    fun logMoodCheckin(mood: String, note: String = "") {
        val clean = mood.trim().take(40)
        if (clean.isBlank()) return
        runCatching {
            db.addMood(clean, note.trim().take(300))
            _moodLogs.value = db.loadMoods()
        }
    }

    fun addFamilyNote(sender: String, text: String) {
        val clean = text.trim().take(600)
        if (clean.isBlank()) return
        runCatching {
            db.addFamilyNote(sender, clean)
            _familyNotes.value = db.loadFamilyNotes()
            notesAnnounced = false
        }
    }

    fun markFamilyNoteRead(id: Long, read: Boolean = true) {
        if (read) db.markFamilyNoteRead(id)
        _familyNotes.value = db.loadFamilyNotes()
    }

    fun deleteFamilyNote(id: Long) {
        db.deleteFamilyNote(id)
        _familyNotes.value = db.loadFamilyNotes()
    }

    fun setFriendshipNickname(nick: String) {
        runCatching { _friendship.value = db.setNickname(nick) }
    }

    // ---------------- Personalidade / configurações extras ----------------

    fun updatePersona(
        backstory: String? = null,
        affection: Float? = null,
        sarcasm: Float? = null,
        talkativeness: Float? = null,
        energy: Float? = null
    ) {
        val s = _settings.value
        updateSettings(
            s.copy(
                backstory = (backstory ?: s.backstory).trim().take(600),
                affection = (affection ?: s.affection).coerceIn(0f, 1f),
                sarcasm = (sarcasm ?: s.sarcasm).coerceIn(0f, 1f),
                talkativeness = (talkativeness ?: s.talkativeness).coerceIn(0f, 1f),
                energy = (energy ?: s.energy).coerceIn(0f, 1f)
            )
        )
    }

    fun setContinuousConversation(enabled: Boolean) = updateSettings(_settings.value.copy(continuousConversation = enabled))

    fun setBargeIn(enabled: Boolean) = updateSettings(_settings.value.copy(bargeIn = enabled))

    fun setNightMode(enabled: Boolean) = updateSettings(_settings.value.copy(nightMode = enabled))

    fun setDiscreetMode(enabled: Boolean) = updateSettings(_settings.value.copy(discreetMode = enabled))

    fun setSoundEffects(enabled: Boolean) = updateSettings(_settings.value.copy(soundEffects = enabled))

    fun setWakeWordEnabled(enabled: Boolean) = updateSettings(_settings.value.copy(wakeWordEnabled = enabled))

    fun setCameraEnabled(enabled: Boolean) = updateSettings(_settings.value.copy(cameraEnabled = enabled))

    fun setNotificationAlerts(enabled: Boolean) = updateSettings(_settings.value.copy(notificationAlerts = enabled))

    fun setLightNews(enabled: Boolean) = updateSettings(_settings.value.copy(lightNews = enabled))

    fun setLiveModel(modelId: String) {
        updateSettings(_settings.value.copy(liveModel = LiveModel.fromId(modelId).id))
    }

    fun setLiveVideo(enabled: Boolean) = updateSettings(_settings.value.copy(liveVideo = enabled))

    private fun normalizeTime(raw: String): String? {
        val m = Regex("^\\s*([01]?\\d|2[0-3])\\s*[:hH]\\s*([0-5]\\d)?\\s*$").find(raw) ?: return null
        val h = m.groupValues[1].toIntOrNull() ?: return null
        val min = m.groupValues[2].toIntOrNull() ?: 0
        return String.format(Locale.US, "%02d:%02d", h, min)
    }

    private fun normalizeBirthday(raw: String): String {
        val m = Regex("^\\s*(\\d{1,2})\\s*[-/]\\s*(\\d{1,2})\\s*$").find(raw) ?: return ""
        val a = m.groupValues[1].toIntOrNull() ?: return ""
        val b = m.groupValues[2].toIntOrNull() ?: return ""
        val day: Int
        val month: Int
        if (a in 1..31 && b in 1..12) { day = a; month = b }
        else if (a in 1..12 && b in 1..31) { month = a; day = b }
        else return ""
        return String.format(Locale.US, "%02d/%02d", day, month)
    }

    fun setBirthday(raw: String): Boolean {
        val clean = raw.trim()
        val normalized = if (clean.isBlank()) "" else normalizeBirthday(clean)
        if (clean.isNotBlank() && normalized.isBlank()) return false
        updateSettings(_settings.value.copy(birthday = normalized))
        return true
    }

    fun setBedtime(raw: String): Boolean {
        val normalized = normalizeTime(raw) ?: return false
        updateSettings(_settings.value.copy(bedtime = normalized))
        return true
    }

    fun setBriefing(enabled: Boolean, timeHHmm: String): Boolean {
        val normalized = normalizeTime(timeHHmm) ?: return false
        updateSettings(_settings.value.copy(briefingEnabled = enabled, briefingTime = normalized))
        return true
    }

    fun completeOnboarding() {
        updateSettings(_settings.value.copy(onboardingDone = true))
    }

    // ---------------- Backup JSON (sem chaves secretas) ----------------

    fun exportBackupJson(): String {
        val s = _settings.value
        val root = JSONObject()
        root.put("version", 1)
        root.put("exportedAt", System.currentTimeMillis())
        root.put("note", "Backup do LOOI sem chave de API nem token de pareamento.")
        root.put("settings", JSONObject().apply {
            put("userName", s.userName); put("looiName", s.looiName); put("voiceName", s.voiceName); put("city", s.city); put("backstory", s.backstory)
            put("affection", s.affection.toDouble()); put("sarcasm", s.sarcasm.toDouble())
            put("talkativeness", s.talkativeness.toDouble()); put("energy", s.energy.toDouble())
            put("continuousConversation", s.continuousConversation); put("bargeIn", s.bargeIn)
            put("nightMode", s.nightMode); put("discreetMode", s.discreetMode)
            put("soundEffects", s.soundEffects); put("cameraEnabled", s.cameraEnabled)
            put("notificationAlerts", s.notificationAlerts)
            put("remoteSkillsEnabled", s.remoteSkillsEnabled); put("skillsUrl", s.skillsUrl)
            put("lightNews", s.lightNews); put("briefingEnabled", s.briefingEnabled)
            put("briefingTime", s.briefingTime); put("bedtime", s.bedtime); put("birthday", s.birthday)
            put("liveModel", s.liveModel); put("liveVideo", s.liveVideo)
        })
        root.put("facts", JSONArray().apply {
            _facts.value.forEach { f -> put(JSONObject().put("text", f.text).put("category", f.category)) }
        })
        root.put("agenda", JSONArray().apply { _agenda.value.forEach { put(it.text) } })
        root.put("reminders", JSONArray().apply {
            _reminders.value.filter { !it.completed }.forEach { r ->
                put(JSONObject().put("title", r.title).put("notes", r.notes).put("triggerAtMillis", r.triggerAtMillis)
                    .put("repeatDaily", r.repeatDaily).put("category", r.category))
            }
        })
        root.put("dreams", JSONArray().apply {
            _dreams.value.forEach { d -> put(JSONObject().put("text", d.text).put("mood", d.mood).put("date", d.date)) }
        })
        root.put("people", JSONArray().apply {
            _people.value.forEach { p ->
                put(JSONObject().put("name", p.name).put("nickname", p.nickname).put("relationship", p.relationship)
                    .put("isPrimaryUser", p.isPrimaryUser).put("note", p.note).put("lastSeenAt", p.lastSeenAt))
            }
        })
        root.put("familyNotes", JSONArray().apply {
            _familyNotes.value.forEach { n -> put(JSONObject().put("sender", n.sender).put("text", n.text).put("ts", n.ts)) }
        })
        root.put("moodLogs", JSONArray().apply {
            _moodLogs.value.forEach { m -> put(JSONObject().put("mood", m.mood).put("note", m.note).put("ts", m.ts)) }
        })
        root.put("friendship", JSONObject().apply {
            put("affection", _friendship.value.affection); put("nickname", _friendship.value.nickname)
        })
        return root.toString(2)
    }

    fun importBackupJson(raw: String): String {
        return try {
            val root = JSONObject(raw)
            if (root.optInt("version", 0) != 1) return "Backup inválido: versão não reconhecida."
            val s = _settings.value
            root.optJSONObject("settings")?.let { so ->
                val timeBrief = normalizeTime(so.optString("briefingTime", s.briefingTime)) ?: s.briefingTime
                val timeBed = normalizeTime(so.optString("bedtime", s.bedtime)) ?: s.bedtime
                val birthRaw = so.optString("birthday", s.birthday)
                val birth = if (birthRaw.isBlank()) "" else normalizeBirthday(birthRaw).ifBlank { s.birthday }
                updateSettings(
                    s.copy(
                        userName = so.optString("userName", s.userName).trim().take(40),
                        looiName = so.optString("looiName", s.looiName).trim().take(24).ifBlank { "LOOI" },
                        voiceName = GeminiVoices.normalize(so.optString("voiceName", s.voiceName)),
                        city = so.optString("city", s.city).trim().take(60),
                        backstory = so.optString("backstory", s.backstory).trim().take(600),
                        affection = so.optDouble("affection", s.affection.toDouble()).toFloat().coerceIn(0f, 1f),
                        sarcasm = so.optDouble("sarcasm", s.sarcasm.toDouble()).toFloat().coerceIn(0f, 1f),
                        talkativeness = so.optDouble("talkativeness", s.talkativeness.toDouble()).toFloat().coerceIn(0f, 1f),
                        energy = so.optDouble("energy", s.energy.toDouble()).toFloat().coerceIn(0f, 1f),
                        continuousConversation = so.optBoolean("continuousConversation", s.continuousConversation),
                        bargeIn = so.optBoolean("bargeIn", s.bargeIn),
                        nightMode = so.optBoolean("nightMode", s.nightMode),
                        discreetMode = so.optBoolean("discreetMode", s.discreetMode),
                        soundEffects = so.optBoolean("soundEffects", s.soundEffects),
                        cameraEnabled = so.optBoolean("cameraEnabled", s.cameraEnabled),
                        notificationAlerts = so.optBoolean("notificationAlerts", s.notificationAlerts),
                        remoteSkillsEnabled = so.optBoolean("remoteSkillsEnabled", s.remoteSkillsEnabled),
                        skillsUrl = so.optString("skillsUrl", s.skillsUrl).trim(),
                        lightNews = so.optBoolean("lightNews", s.lightNews),
                        briefingEnabled = so.optBoolean("briefingEnabled", s.briefingEnabled),
                        briefingTime = timeBrief,
                        bedtime = timeBed,
                        birthday = birth,
                        liveModel = LiveModel.fromId(so.optString("liveModel", s.liveModel)).id,
                        liveVideo = so.optBoolean("liveVideo", s.liveVideo)
                    )
                )
            }
            var count = 0
            root.optJSONArray("facts")?.let { arr ->
                val drafts = ArrayList<FactDraft>()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val text = o.optString("text", "").trim()
                    if (text.length in 2..160) drafts.add(FactDraft(text, o.optString("category", FactCategory.OUTRO).ifBlank { FactCategory.OUTRO }, "backup"))
                }
                if (applyFacts(drafts)) count += drafts.size
            }
            root.optJSONArray("agenda")?.let { arr ->
                val existing = _agenda.value.map { Brain.normalizeText(it.text) }.toMutableSet()
                val merged = _agenda.value.toMutableList()
                var id = (merged.maxOfOrNull { it.id } ?: 0L) + 1
                for (i in 0 until arr.length()) {
                    val text = arr.optString(i, "").trim()
                    if (text.length in 2..160 && existing.add(Brain.normalizeText(text))) {
                        merged.add(AgendaItem(id++, text)); count++
                    }
                }
                _agenda.value = merged
                db.saveAgenda(merged)
            }
            root.optJSONArray("reminders")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val title = o.optString("title", "").trim()
                    val ts = o.optLong("triggerAtMillis", 0L)
                    val repeat = o.optBoolean("repeatDaily", false)
                    if (title.isNotBlank() && (repeat || ts > System.currentTimeMillis())) {
                        if (addReminder(title, if (ts > 0) ts else System.currentTimeMillis() + 60_000L, repeat, o.optString("notes", ""), o.optString("category", "geral")) != null) count++
                    }
                }
            }
            root.optJSONArray("dreams")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val text = o.optString("text", "").trim()
                    if (text.isNotBlank()) { db.addDream(text.take(1200), o.optString("mood", "").take(40)); count++ }
                }
                _dreams.value = db.loadDreams()
            }
            root.optJSONArray("people")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val name = o.optString("name", "").trim().take(40)
                    if (name.isNotBlank()) {
                        db.upsertPerson(PersonProfile(
                            name = name, nickname = o.optString("nickname", "").take(40),
                            relationship = o.optString("relationship", "").take(40),
                            isPrimaryUser = o.optBoolean("isPrimaryUser", false),
                            note = o.optString("note", "").take(300),
                            lastSeenAt = o.optLong("lastSeenAt", 0L)
                        ))
                        count++
                    }
                }
                _people.value = db.loadPeople()
            }
            root.optJSONArray("familyNotes")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val text = o.optString("text", "").trim()
                    if (text.isNotBlank()) { db.addFamilyNote(o.optString("sender", "Família"), text.take(600)); count++ }
                }
                _familyNotes.value = db.loadFamilyNotes()
                notesAnnounced = false
            }
            root.optJSONArray("moodLogs")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val mood = o.optString("mood", "").trim()
                    if (mood.isNotBlank()) { db.addMood(mood.take(40), o.optString("note", "").take(300)); count++ }
                }
                _moodLogs.value = db.loadMoods()
            }
            root.optJSONObject("friendship")?.let { fo ->
                fo.optString("nickname", "").takeIf { it.isNotBlank() }?.let { setFriendshipNickname(it) }
            }
            "Backup importado! $count itens restaurados (chaves e pareamento PC não são alterados)."
        } catch (e: Exception) {
            LooiLog.e("Backup", "Falha ao importar JSON de backup", e)
            "Não consegui importar o backup: ${e.message ?: "JSON inválido"}"
        }
    }

    // ---------------- Live API ----------------

    fun startLive() {
        if (live.active.value) return
        val s = _settings.value
        live.clearError()
        if (!s.aiReady) {
            live.reportError("Ative a IA e salve sua chave Gemini para usar o Modo Ao Vivo.")
            return
        }
        if (ContextCompat.checkSelfPermission(app, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            live.reportError("Permita o microfone para conversar ao vivo.")
            return
        }
        touch()
        if (wakeState.active) finishWakeConversation()
        cancelAi()
        stopSpeech()
        if (_autoNight.value && !s.nightMode) {
            _autoNight.value = false
            val restored = moodBeforeAutoNight ?: LooiMood.CURIOSO
            _mood.value = restored
            _phrase.value = restored.phrase
            moodBeforeAutoNight = null
        }
        val models = listOf(s.liveModel, LooiSettings.MODEL_LIVE, "gemini-3.1-flash-live-preview", "gemini-2.5-flash-native-audio-preview-12-2025").distinct()
        val prompt = buildCompanionSystemPrompt(s, s.economy) +
            "\nModo ao vivo por voz: responda curto, em 1 ou 2 frases, de forma natural e falada, em pt-BR, sem JSON ou markdown. Use as ferramentas quando precisar."
        live.start(s.apiKey, models, prompt, s.voiceName)
    }

    fun stopLive(message: String? = null) {
        live.stop(message)
    }

    // ---------------- Ferramentas da IA ----------------

    private fun jOk(vararg pairs: Pair<String, Any?>): String {
        val o = JSONObject()
        o.put("ok", true)
        pairs.forEach { (k, v) -> o.put(k, v ?: JSONObject.NULL) }
        return o.toString()
    }

    private fun jErr(msg: String): String = JSONObject().put("ok", false).put("error", msg).toString()

    private fun findReminderForTool(id: Long, titleQuery: String): Reminder? {
        if (id > 0) return db.loadReminder(id)
        val q = Brain.normalizeText(titleQuery)
        if (q.isBlank()) return null
        return _reminders.value.filter { !it.completed }.firstOrNull {
            val t = Brain.normalizeText(it.title)
            t.contains(q) || q.contains(t)
        }
    }

    private suspend fun executeTool(name: String, argsJson: String): String {
        val a = try { JSONObject(argsJson.ifBlank { "{}" }) } catch (_: Exception) { JSONObject() }
        return try {
            when (name) {
                "create_reminder" -> {
                    val title = a.optString("title").ifBlank { a.optString("text") }.trim()
                    val whenRaw = listOf("when", "time", "datetime", "date").map { a.optString(it) }.firstOrNull { it.isNotBlank() }.orEmpty()
                    val natural = ReminderParser.parseNatural((title + " " + whenRaw).trim())
                    val ts = when {
                        a.has("triggerAtMillis") && a.optLong("triggerAtMillis") > 0L -> a.optLong("triggerAtMillis")
                        whenRaw.isNotBlank() -> ReminderParser.parseWhen(whenRaw)
                        else -> null
                    } ?: natural?.triggerAtMillis
                    val repeat = a.optBoolean("repeatDaily", false) || natural?.repeatDaily == true ||
                        Regex("(?i)(todo dia|todos os dias|diariamente|toda manha|todas as manhas)").containsMatchIn(title + " " + whenRaw)
                    if (title.isBlank() || ts == null) jErr("Título ou horário inválido.")
                    else {
                        val saved = addReminder(title, ts, repeat, notes = whenRaw)
                        if (saved == null) jErr("Não consegui criar o lembrete (horário no passado?).")
                        else jOk("id" to saved.id, "title" to saved.title, "when" to ReminderParser.formatDate(saved.triggerAtMillis), "repeatDaily" to repeat)
                    }
                }
                "list_reminders" -> {
                    val items = _reminders.value.filter { !it.completed }.sortedBy { it.triggerAtMillis }.take(12).map {
                        JSONObject().put("id", it.id).put("title", it.title).put("when", ReminderParser.formatDate(it.triggerAtMillis)).put("repeatDaily", it.repeatDaily)
                    }
                    JSONObject().put("ok", true).put("reminders", JSONArray(items)).toString()
                }
                "complete_reminder" -> {
                    val r = findReminderForTool(a.optLong("id", -1L), a.optString("title"))
                    if (r == null) jErr("Lembrete não encontrado.") else { completeReminder(r.id); jOk("title" to r.title) }
                }
                "delete_reminder" -> {
                    val r = findReminderForTool(a.optLong("id", -1L), a.optString("title"))
                    if (r == null) jErr("Lembrete não encontrado.") else { deleteReminder(r.id); jOk("title" to r.title) }
                }
                "save_memory" -> {
                    val text = a.optString("text").ifBlank { a.optString("memory") }.trim()
                    if (text.isBlank()) jErr("Texto da memória vazio.") else {
                        val changed = applyFacts(listOf(FactDraft(text.take(160), a.optString("category", FactCategory.OUTRO).ifBlank { FactCategory.OUTRO }, "ia")))
                        jOk("saved" to changed)
                    }
                }
                "forget_memory" -> {
                    val q = Brain.normalizeText(a.optString("query").ifBlank { a.optString("text") })
                    if (q.isBlank()) jErr("Diga qual memória esquecer.")
                    else {
                        val current = _facts.value
                        val kept = current.filterNot { f ->
                            val t = Brain.normalizeText(f.text)
                            t.contains(q) || q.contains(t)
                        }
                        if (kept.size == current.size) jErr("Não encontrei essa memória.") else {
                            _facts.value = kept
                            db.saveFacts(kept)
                            jOk("removed" to (current.size - kept.size))
                        }
                    }
                }
                "get_weather" -> {
                    val city = a.optString("city").trim().ifBlank { _settings.value.city.trim() }
                    if (city.isBlank()) jErr("Cidade não configurada.")
                    else {
                        val info = withContext(Dispatchers.IO) { weatherRepo.get(city) }
                        jOk("city" to info.city, "temperatureC" to info.tempC, "description" to info.description, "spoken" to info.detailedSpoken())
                    }
                }
                "get_news" -> {
                    val scope = when (a.optString("scope").uppercase(Locale.ROOT)) {
                        "CIDADE", "LOCAL" -> NewsScope.CIDADE
                        "TEMA", "TOPICO", "TÓPICO" -> NewsScope.TEMA
                        else -> NewsScope.BRASIL
                    }
                    val topic = a.optString("topic").ifBlank { a.optString("query") }
                    val city = _settings.value.city.trim()
                    if (scope == NewsScope.CIDADE && city.isBlank()) jErr("Cidade não configurada.")
                    else {
                        val items = withContext(Dispatchers.IO) {
                            newsRepo.headlines(scope, city = city, topic = topic, lightOnly = _settings.value.lightNews)
                        }
                        val arr = JSONArray()
                        items.take(5).forEach { it -> arr.put(JSONObject().put("title", it.title).put("source", it.source)) }
                        JSONObject().put("ok", true).put("items", arr).toString()
                    }
                }
                "set_mood" -> {
                    val raw = a.optString("mood").trim()
                    val target = LooiMood.entries.firstOrNull { it.name.equals(raw, true) || it.label.equals(raw, true) }
                    if (target == null) jErr("Humor desconhecido.")
                    else {
                        if (target == LooiMood.DORMINDO) stopSpeech()
                        _mood.value = target
                        _phrase.value = target.phrase
                        jOk("mood" to target.label)
                    }
                }
                "look_at_camera" -> {
                    val desc = visionDescribe(a.optString("question"))
                    jOk("description" to desc)
                }
                "take_photo" -> {
                    val filterRaw = a.optString("filter")
                    val filter = PhotoFilter.entries.firstOrNull { it.name.equals(filterRaw, true) || it.label.equals(filterRaw, true) } ?: PhotoFilter.NATURAL
                    val (ok, msg) = captureAndSavePhoto(filter, a.optString("caption"))
                    if (ok) jOk("message" to msg) else jErr(msg)
                }
                "read_text_from_camera" -> {
                    if (!cameraController.cameraActive.value) jErr("Câmera desligada.")
                    else {
                        val text = ocrFromCamera()
                        if (text.isBlank()) jErr("Nenhum texto legível encontrado.") else jOk("text" to text.replace(Regex("\\s+"), " ").trim().take(600))
                    }
                }
                "play_game" -> {
                    val move = a.optString("move").ifBlank { a.optString("choice") }
                    if (move.isNotBlank()) jOk("result" to jokenpoPhrase(move))
                    else jErr("Informe a jogada: pedra, papel ou tesoura.")
                }
                "look_at_phone_screen" -> {
                    if (!_settings.value.aiReady) jErr("Ative a IA e salve a chave Gemini para eu olhar a tela do celular.")
                    else if (!PhoneScreenCapture.isActive()) jErr("A captura da tela está desligada. Toque em Olhar tela do celular e autorize.")
                    else jOk("description" to phoneScreenDescribe(a.optString("question")))
                }
                "music_control" -> {
                    val action = a.optString("action", "play_pause").trim().lowercase(Locale.ROOT)
                    when (action) {
                        "play_pause" -> {
                            if (music.tracks.value.isEmpty()) jErr("Nenhuma música escolhida. Use Escolher no painel Música.")
                            else {
                                music.toggle()
                                jOk("playing" to music.playing.value, "title" to music.title.value)
                            }
                        }
                        "play" -> {
                            if (music.tracks.value.isEmpty()) jErr("Nenhuma música escolhida. Use Escolher no painel Música.")
                            else {
                                music.play()
                                jOk("playing" to music.playing.value, "title" to music.title.value)
                            }
                        }
                        "pause" -> {
                            music.pause()
                            jOk("playing" to false)
                        }
                        "next" -> {
                            if (music.tracks.value.isEmpty()) jErr("Nenhuma música escolhida.")
                            else {
                                music.next()
                                jOk("title" to music.title.value)
                            }
                        }
                        "prev", "previous" -> {
                            if (music.tracks.value.isEmpty()) jErr("Nenhuma música escolhida.")
                            else {
                                music.previous()
                                jOk("title" to music.title.value)
                            }
                        }
                        "stop" -> {
                            music.stop()
                            jOk("stopped" to true)
                        }
                        else -> jErr("Ação de música inválida. Use play_pause, play, pause, next, prev ou stop.")
                    }
                }
                "inspect_pc_screen" -> jOk("description" to pcDescribe(a.optString("question"), a.optBoolean("focusActiveWindow", false)))
                "get_pc_status" -> jOk("status" to pcStatusText())
                "send_to_pc_clipboard" -> {
                    if (!_pcFlags.value.clipboard) jErr("Controle de área de transferência desativado nas permissões do PC.")
                    else if (!pcConnected()) jErr("PC não conectado.")
                    else {
                        val text = a.optString("text").trim()
                        if (text.isBlank()) jErr("Texto vazio.")
                        else if (pcBridge.clipboardSet(text)) jOk("sent" to text.length) else jErr("Falha ao enviar para o PC.")
                    }
                }
                "pc_media_control" -> {
                    val action = a.optString("action").trim()
                    if (!_pcFlags.value.mediaControl) jErr("Controle de mídia desativado nas permissões do PC.")
                    else if (!pcConnected()) jErr("PC não conectado.")
                    else if (action !in setOf("play_pause", "next", "prev", "vol_up", "vol_down", "mute")) jErr("Ação de mídia inválida.")
                    else if (pcBridge.mediaControl(action)) jOk("action" to action) else jErr("Falha ao controlar mídia no PC.")
                }
                "open_url_on_pc" -> {
                    val url = a.optString("url").trim()
                    if (!_pcFlags.value.openUrl) jErr("Abrir URLs no PC está desativado nas permissões.")
                    else if (!pcConnected()) jErr("PC não conectado.")
                    else if (!url.startsWith("https://")) jErr("Só posso abrir URLs https.")
                    else if (pcBridge.openUrl(url)) jOk("url" to url) else jErr("Falha ao abrir URL no PC.")
                }
                else -> jErr("Ferramenta desconhecida: $name")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            jErr(e.message ?: "erro na ferramenta")
        }
    }

    override fun onCleared() {
        runCatching { finishWakeConversation() }
        behaviorJob?.cancel()
        aiJob?.cancel()
        weatherJob?.cancel()
        charonJob?.cancel()
        try { stopLive(null) } catch (_: Exception) {}
        try { companionReceiver?.let { app.unregisterReceiver(it) } } catch (_: Exception) {}
        try { pcBridge.disconnect() } catch (_: Exception) {}
        try { music.stop() } catch (_: Exception) {}
        try { PhoneScreenService.stop(app) } catch (_: Exception) {}
        try { FloatingBubbleService.stop(app) } catch (_: Exception) {}
        try { WakeWordService.stop(app) } catch (_: Exception) {}
        try { cameraController.close() } catch (_: Exception) {}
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
        private const val KEY_AUTO_DREAM_DAY = "auto_dream_day"
        private const val CHARON_FAIL_THRESHOLD = 3
        private const val CHARON_COOLDOWN_MS = 30_000L
        private const val WAKE_REPLY_TIMEOUT_MS = 180_000L
        private const val REPLY_MIN_SETTLE_MS = 450L
        private const val REPLY_QUIET_MS = 400L
        private const val WAKE_FOLLOW_UP_DELAY_MS = 180L
    }
}
