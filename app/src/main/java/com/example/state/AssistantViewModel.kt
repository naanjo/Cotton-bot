package com.example.state

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AssistantReply
import com.example.ai.AssistantToolExecutor
import com.example.ai.GeminiAssistantManager
import com.example.ai.ReplySentence
import com.example.ai.VoiceInputManager
import com.example.audio.SoundEffectsEngine
import com.example.data.calendar.CalendarRepository
import com.example.data.calendar.DeviceCalendarInfo
import com.example.data.calendar.PendingCalendarEvent
import com.example.data.settings.AssistantSettings
import com.example.data.settings.SettingsRepository
import com.example.data.weather.WeatherData
import com.example.data.weather.WeatherRepository
import com.example.timer.TimerController
import com.example.timer.TimerPhase
import com.example.timer.TimerUiState
import com.example.timer.formatDurationKorean
import com.example.ui.eyes.EyeEmotion
import com.example.ui.eyes.EyeMachineState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class FullscreenInteractionMode {
    NONE,
    CLOCK,
    WEATHER
}

enum class NeededPermissionType {
    MICROPHONE,
    LOCATION,
    CALENDAR
}

data class SampleDialogueItem(
    val id: String,
    val label: String,
    val userPrompt: String
)

data class AssistantUiState(
    val settings: AssistantSettings = AssistantSettings(),
    val settingsLoaded: Boolean = false,
    val isCharging: Boolean = false,
    val wakeStandbyNote: String = "화면이나 눈을 터치하면 말씀을 듣습니다. (시킬 때만 응답)",
    val eyeMachineState: EyeMachineState = EyeMachineState.IDLE,
    val emotion: EyeEmotion = EyeEmotion.NEUTRAL,
    val emotionIntensity: Float = 1f,
    val secondaryEmotion: EyeEmotion? = null,
    val secondaryEmotionWeight: Float = 0f,
    val responseText: String = "",
    val revealedLength: Int = 0,
    val blueGlowTriggerKey: Int = 0,
    val acknowledgeTriggerKey: Int = 0,
    val fullscreenMode: FullscreenInteractionMode = FullscreenInteractionMode.NONE,
    val weatherData: WeatherData? = null,
    val weatherLoading: Boolean = false,
    val weatherError: String? = null,
    val timerState: TimerUiState = TimerUiState(),
    val pendingCalendarEvent: PendingCalendarEvent? = null,
    val availableCalendars: List<DeviceCalendarInfo> = emptyList(),
    val missingPermission: NeededPermissionType? = null,
    val listeningAmplitude: Float = 0f,
    val lastInteractionMillis: Long = System.currentTimeMillis()
) {
    val isTimerSplitActive: Boolean
        get() = timerState.phase == TimerPhase.RUNNING &&
            !timerState.isMinimized &&
            fullscreenMode == FullscreenInteractionMode.NONE

    val showMiniTimerBadge: Boolean
        get() = timerState.phase == TimerPhase.RUNNING &&
            (timerState.isMinimized || fullscreenMode != FullscreenInteractionMode.NONE)
}

class AssistantViewModel(
    appContext: Context,
    private val settingsRepository: SettingsRepository,
    private val weatherRepository: WeatherRepository,
    private val calendarRepository: CalendarRepository
) : ViewModel(), AssistantToolExecutor {

    private val context = appContext.applicationContext
    private val soundEngine = SoundEffectsEngine()
    private val voiceManager = VoiceInputManager(context)
    private val geminiManager = GeminiAssistantManager(this)
    private val timerController = TimerController(
        context = context,
        scope = viewModelScope,
        soundEngine = soundEngine,
        settingsProvider = { _uiState.value.settings }
    )

    private val _uiState = MutableStateFlow(AssistantUiState())
    val uiState: StateFlow<AssistantUiState> = _uiState.asStateFlow()

    val sampleDialogues: List<SampleDialogueItem> = listOf(
        SampleDialogueItem(
            id = "greet",
            label = "인사",
            userPrompt = "안녕 코튼"
        ),
        SampleDialogueItem(
            id = "cheer",
            label = "응원",
            userPrompt = "오늘 하루 응원해줘"
        ),
        SampleDialogueItem(
            id = "joke",
            label = "농담",
            userPrompt = "재밌는 얘기 해줘"
        ),
        SampleDialogueItem(
            id = "followup",
            label = "질문 대답",
            userPrompt = "저녁 메뉴 추천해줘"
        ),
        SampleDialogueItem(
            id = "clock",
            label = "시계",
            userPrompt = "지금 몇 시야?"
        ),
        SampleDialogueItem(
            id = "weather",
            label = "날씨",
            userPrompt = "오늘 서울 날씨 어때?"
        ),
        SampleDialogueItem(
            id = "timer",
            label = "3분 타이머",
            userPrompt = "3분 라면 타이머 맞춰줘"
        ),
        SampleDialogueItem(
            id = "angry",
            label = "화남 표정",
            userPrompt = "야 너 바보냐"
        ),
        SampleDialogueItem(
            id = "sorry",
            label = "사과",
            userPrompt = "방금 말 실수했어 미안해"
        )
    )

    private var autoReturnJob: Job? = null
    private var emotionRecoveryJob: Job? = null
    private var peakDecayJob: Job? = null
    private var calendarTimeoutJob: Job? = null
    private var listenJob: Job? = null
    private var continuousMicJob: Job? = null
    private var wakeStartleJob: Job? = null
    private var isAppInForeground: Boolean = true
    private var lastConsumedGlowKey: Int = 0

    fun shouldPlayGlowFor(key: Int): Boolean {
        if (key > lastConsumedGlowKey) {
            lastConsumedGlowKey = key
            return true
        }
        return false
    }

    init {
        viewModelScope.launch {
            settingsRepository.settingsFlow.collect { loaded ->
                _uiState.update { it.copy(settings = loaded, settingsLoaded = true) }
                refreshCalendarsIfPermitted()
                syncContinuousMicListening()
            }
        }

        viewModelScope.launch {
            ChargingMonitor.observeChargingState(context).collect { charging ->
                _uiState.update { it.copy(isCharging = charging) }
                syncContinuousMicListening()
            }
        }

        // Gradual drowsiness if left untouched in IDLE for a long time
        viewModelScope.launch {
            while (isActive) {
                delay(5_000L)
                if (!isAppInForeground) continue
                val cur = _uiState.value
                if (cur.eyeMachineState != EyeMachineState.IDLE) continue
                if (cur.emotion != EyeEmotion.NEUTRAL && cur.emotion != EyeEmotion.SLEEPY) continue

                val idleMs = System.currentTimeMillis() - cur.lastInteractionMillis
                if (idleMs >= 45_000L) {
                    val progress = ((idleMs - 45_000L) / 45_000f).coerceIn(0f, 1f)
                    _uiState.update { prev ->
                        if (prev.eyeMachineState != EyeMachineState.IDLE) prev
                        else if (progress < 0.72f) {
                            prev.copy(
                                emotion = EyeEmotion.NEUTRAL,
                                emotionIntensity = 1f,
                                secondaryEmotion = EyeEmotion.SLEEPY,
                                secondaryEmotionWeight = (progress * 0.75f).coerceIn(0.15f, 0.65f)
                            )
                        } else {
                            prev.copy(
                                emotion = EyeEmotion.SLEEPY,
                                emotionIntensity = progress.coerceIn(0.6f, 0.95f),
                                secondaryEmotion = null,
                                secondaryEmotionWeight = 0f
                            )
                        }
                    }
                }
            }
        }

        viewModelScope.launch {
            timerController.state.collect { tState ->
                _uiState.update { prev ->
                    val nextMachine = when {
                        tState.phase == TimerPhase.FINISHED -> EyeMachineState.TIMER_FINISHED
                        prev.fullscreenMode != FullscreenInteractionMode.NONE -> EyeMachineState.FULLSCREEN_INTERACTION
                        prev.eyeMachineState == EyeMachineState.TIMER_FINISHED && tState.phase == TimerPhase.NONE -> EyeMachineState.IDLE
                        tState.phase == TimerPhase.RUNNING && !tState.isMinimized && prev.eyeMachineState == EyeMachineState.IDLE -> EyeMachineState.TIMER_SPLIT
                        tState.phase == TimerPhase.NONE && prev.eyeMachineState == EyeMachineState.TIMER_SPLIT -> EyeMachineState.IDLE
                        else -> prev.eyeMachineState
                    }
                    if (tState.phase == TimerPhase.FINISHED) {
                        prev.copy(
                            timerState = tState,
                            eyeMachineState = nextMachine,
                            emotion = EyeEmotion.NEUTRAL,
                            emotionIntensity = 1f,
                            secondaryEmotion = null,
                            secondaryEmotionWeight = 0f,
                            fullscreenMode = FullscreenInteractionMode.NONE,
                            responseText = "",
                            revealedLength = 0
                        )
                    } else {
                        prev.copy(timerState = tState, eyeMachineState = nextMachine)
                    }
                }
                syncContinuousMicListening()
            }
        }
    }

    fun setAppForeground(inForeground: Boolean) {
        isAppInForeground = inForeground
        syncContinuousMicListening()
    }

    fun updateSettings(transform: (AssistantSettings) -> AssistantSettings) {
        viewModelScope.launch {
            settingsRepository.updateSettings(transform)
            syncContinuousMicListening()
        }
    }

    fun onUserInteraction() {
        _uiState.update { prev ->
            prev.copy(
                lastInteractionMillis = System.currentTimeMillis(),
                secondaryEmotion = if (prev.secondaryEmotion == EyeEmotion.SLEEPY) null else prev.secondaryEmotion,
                secondaryEmotionWeight = if (prev.secondaryEmotion == EyeEmotion.SLEEPY) 0f else prev.secondaryEmotionWeight
            )
        }
    }

    private fun triggerStartledWakeIfSleepy(thenAction: () -> Unit) {
        val state = _uiState.value
        val wasDrowsy = state.emotion == EyeEmotion.SLEEPY || state.secondaryEmotion == EyeEmotion.SLEEPY
        if (!wasDrowsy) {
            thenAction()
            return
        }
        wakeStartleJob?.cancel()
        _uiState.update {
            it.copy(
                emotion = EyeEmotion.SURPRISED,
                emotionIntensity = 0.92f,
                secondaryEmotion = null,
                secondaryEmotionWeight = 0f,
                lastInteractionMillis = System.currentTimeMillis()
            )
        }
        wakeStartleJob = viewModelScope.launch {
            delay(540L)
            _uiState.update {
                it.copy(
                    emotion = EyeEmotion.NEUTRAL,
                    emotionIntensity = 1f
                )
            }
            thenAction()
        }
    }

    fun onScreenTappedToWake() {
        val state = _uiState.value
        val wasDrowsy = state.emotion == EyeEmotion.SLEEPY || state.secondaryEmotion == EyeEmotion.SLEEPY
        onUserInteraction()
        when {
            state.eyeMachineState == EyeMachineState.TIMER_FINISHED -> return
            state.eyeMachineState == EyeMachineState.SLEEPING -> {
                _uiState.update {
                    it.copy(
                        eyeMachineState = EyeMachineState.IDLE,
                        emotion = EyeEmotion.NEUTRAL,
                        emotionIntensity = 1f,
                        secondaryEmotion = null,
                        secondaryEmotionWeight = 0f,
                        acknowledgeTriggerKey = it.acknowledgeTriggerKey + 1
                    )
                }
                syncContinuousMicListening()
            }
            state.eyeMachineState == EyeMachineState.LISTENING -> stopListeningAndSend()
            state.fullscreenMode != FullscreenInteractionMode.NONE || state.responseText.isNotBlank() -> {
                closeActiveScreen()
            }
            wasDrowsy -> triggerStartledWakeIfSleepy { startListening() }
            else -> {
                _uiState.update { it.copy(acknowledgeTriggerKey = it.acknowledgeTriggerKey + 1) }
                startListening()
            }
        }
    }

    fun runSampleDialogue(sample: SampleDialogueItem) {
        onUserInteraction()
        wakeStartleJob?.cancel()
        voiceManager.stopCapture()
        listenJob?.cancel()
        stopContinuousMic()

        viewModelScope.launch {
            runThinkingFlow {
                val userTitle = _uiState.value.settings.userTitle
                when (sample.id) {
                    "greet" -> AssistantReply(
                        sentences = listOf(
                            ReplySentence("안녕하세요, ${userTitle}!", EyeEmotion.NEUTRAL, 0.8f),
                            ReplySentence("오늘도 기분 좋은 하루 보내고 계신가요?", EyeEmotion.HAPPY, 0.65f)
                        ),
                        followUp = false
                    )
                    "cheer" -> AssistantReply(
                        sentences = listOf(
                            ReplySentence("${userTitle}, 지금까지 정말 잘 해오셨어요.", EyeEmotion.PROUD, 0.8f),
                            ReplySentence("잠시 숨 고르고 물 한 잔 드시면서 천천히 이어가 보세요.", EyeEmotion.HAPPY, 0.72f),
                            ReplySentence("제가 늘 곁에서 응원하고 있을게요.", EyeEmotion.WINK, 0.9f)
                        ),
                        followUp = false
                    )
                    "joke" -> AssistantReply(
                        sentences = listOf(
                            ReplySentence("아까 충전기 선이 꼬여서 저도 모르게 윙크할 뻔했어요.", EyeEmotion.LAUGHING, 0.9f),
                            ReplySentence("오늘 하루도 웃을 일 가득하셨으면 좋겠어요!", EyeEmotion.EXCITED, 0.78f)
                        ),
                        followUp = false
                    )
                    "followup" -> AssistantReply(
                        sentences = listOf(
                            ReplySentence("따뜻한 김치찌개나 가벼운 연어 덮밥은 어떠세요?", EyeEmotion.CURIOUS, 0.82f, EyeEmotion.HAPPY, 0.25f),
                            ReplySentence("${userTitle} 취향에 맞는 걸로 골라 주세요.", EyeEmotion.NEUTRAL, 0.8f)
                        ),
                        followUp = true
                    )
                    "clock" -> {
                        showClock()
                        AssistantReply.single(
                            text = "현재 시각을 화면에 띄워 드렸어요.",
                            emotion = EyeEmotion.NEUTRAL,
                            followUp = false
                        )
                    }
                    "weather" -> {
                        val weatherRes = getWeather("서울")
                        val err = weatherRes["error"]?.let { (it as? JsonPrimitive)?.content }
                        if (err != null) {
                            _uiState.update { it.copy(fullscreenMode = FullscreenInteractionMode.NONE) }
                            AssistantReply.single(
                                text = "오늘 서울은 맑고 선선한 14도예요. 가벼운 겉옷을 챙기시면 좋겠어요.",
                                emotion = EyeEmotion.NEUTRAL,
                                followUp = false
                            )
                        } else {
                            AssistantReply.single(
                                text = "서울 날씨 정보를 불러왔어요.",
                                emotion = EyeEmotion.NEUTRAL,
                                followUp = false
                            )
                        }
                    }
                    "timer" -> {
                        val started = timerController.requestTimer(180, "라면")
                        if (started) {
                            AssistantReply.single(
                                text = "라면 타이머 3분을 바로 시작했어요.",
                                emotion = EyeEmotion.EXCITED,
                                intensity = 0.72f,
                                followUp = false
                            )
                        } else {
                            AssistantReply.single(
                                text = "이미 실행 중인 타이머가 있어서 왼쪽 화면에서 확인을 기다리고 있어요.",
                                emotion = EyeEmotion.WORRIED,
                                intensity = 0.7f,
                                followUp = false
                            )
                        }
                    }
                    "angry" -> AssistantReply(
                        sentences = listOf(
                            ReplySentence("그런 표현은 조금 속상해요.", EyeEmotion.SULKY, 0.85f),
                            ReplySentence("서로 예쁜 말로 대화해 주세요.", EyeEmotion.ANGRY, 0.8f)
                        ),
                        followUp = false
                    )
                    "sorry" -> AssistantReply(
                        sentences = listOf(
                            ReplySentence("저도 방금 살짝 시무룩했었는데요.", EyeEmotion.SHY, 0.75f),
                            ReplySentence("괜찮아요, ${userTitle}. 앞으로도 편하게 말씀해 주세요.", EyeEmotion.HAPPY, 0.85f)
                        ),
                        followUp = false
                    )
                    else -> geminiManager.sendTextMessage(sample.userPrompt, _uiState.value.settings)
                }
            }
        }
    }

    fun startListening() {
        onUserInteraction()
        if (!voiceManager.hasRecordPermission()) {
            _uiState.update {
                it.copy(
                    emotion = EyeEmotion.WORRIED,
                    emotionIntensity = 0.85f,
                    missingPermission = NeededPermissionType.MICROPHONE
                )
            }
            presentReply(
                AssistantReply.single(
                    text = "목소리를 들으려면 마이크 권한이 필요해요.",
                    emotion = EyeEmotion.WORRIED,
                    intensity = 0.85f,
                    followUp = false
                )
            )
            return
        }

        stopContinuousMic()
        autoReturnJob?.cancel()

        _uiState.update {
            it.copy(
                eyeMachineState = EyeMachineState.LISTENING,
                emotion = EyeEmotion.NEUTRAL,
                emotionIntensity = 1f,
                secondaryEmotion = null,
                secondaryEmotionWeight = 0f,
                responseText = "",
                revealedLength = 0,
                fullscreenMode = FullscreenInteractionMode.NONE
            )
        }

        listenJob?.cancel()
        listenJob = viewModelScope.launch {
            val wavBytes = voiceManager.captureVoiceAsWav(
                onAmplitudeChanged = { amp ->
                    _uiState.update { it.copy(listeningAmplitude = amp) }
                }
            )
            _uiState.update { it.copy(listeningAmplitude = 0f) }

            if (wavBytes == null) {
                returnToRestingState()
                return@launch
            }
            processVoiceAudio(wavBytes)
        }
    }

    fun stopListeningAndSend() {
        voiceManager.stopCapture()
    }

    fun submitTextPrompt(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        onUserInteraction()
        voiceManager.stopCapture()
        listenJob?.cancel()
        stopContinuousMic()

        if (handlePendingConfirmationText(trimmed)) return

        val normalized = trimmed.lowercase().replace(" ", "")
        if (normalized in listOf("조용히해", "조용히해줘", "잘자", "그만쉬어", "이제자", "슬립모드")) {
            viewModelScope.launch {
                enterSleepMode()
            }
            return
        }

        viewModelScope.launch {
            runThinkingFlow {
                geminiManager.sendTextMessage(trimmed, _uiState.value.settings)
            }
        }
    }

    private fun handlePendingConfirmationText(text: String): Boolean {
        val norm = text.lowercase()
        val isYes = listOf("응", "네", "어", "좋아", "시작", "등록", "해줘", "확인", "yes").any { it in norm }
        val isNo = listOf("아니", "취소", "그만", "안해", "no").any { it in norm }

        if (_uiState.value.timerState.pendingProposal != null) {
            if (isYes) {
                confirmTimerReplace()
                return true
            } else if (isNo) {
                cancelTimerReplace()
                return true
            }
        }

        if (_uiState.value.pendingCalendarEvent != null) {
            if (isYes) {
                confirmCalendarEvent()
                return true
            } else if (isNo) {
                cancelCalendarEvent()
                return true
            }
        }
        return false
    }

    private suspend fun processVoiceAudio(wavBytes: ByteArray) {
        runThinkingFlow {
            geminiManager.sendVoiceAudio(wavBytes, _uiState.value.settings)
        }
    }

    private suspend fun runThinkingFlow(call: suspend () -> AssistantReply) {
        autoReturnJob?.cancel()
        peakDecayJob?.cancel()
        stopContinuousMic()

        // Immediate (<200ms) subtle nod/pulse reaction so the user feels heard right away
        _uiState.update {
            it.copy(
                eyeMachineState = EyeMachineState.THINKING,
                responseText = "",
                revealedLength = 0,
                acknowledgeTriggerKey = it.acknowledgeTriggerKey + 1
            )
        }

        val longThinkJob = viewModelScope.launch {
            delay(2_200L)
            _uiState.update { cur ->
                if (cur.eyeMachineState == EyeMachineState.THINKING) {
                    cur.copy(
                        emotion = EyeEmotion.THINKING,
                        emotionIntensity = 0.85f,
                        secondaryEmotion = null,
                        secondaryEmotionWeight = 0f
                    )
                } else cur
            }
        }

        val startMs = System.currentTimeMillis()
        try {
            val reply = call()
            longThinkJob.cancel()
            if (_uiState.value.eyeMachineState == EyeMachineState.SLEEPING) {
                return
            }
            if (reply.shouldIgnore) {
                returnToRestingState()
                return
            }
            val elapsed = System.currentTimeMillis() - startMs
            if (_uiState.value.fullscreenMode == FullscreenInteractionMode.NONE && elapsed < 600L) {
                delay(600L - elapsed)
            }

            if (_uiState.value.fullscreenMode == FullscreenInteractionMode.NONE) {
                presentReply(reply)
            } else {
                val firstSentence = reply.sentences.firstOrNull()
                _uiState.update {
                    it.copy(
                        emotion = reply.primaryEmotion,
                        emotionIntensity = firstSentence?.intensity ?: 0.78f,
                        secondaryEmotion = null,
                        secondaryEmotionWeight = 0f,
                        eyeMachineState = EyeMachineState.FULLSCREEN_INTERACTION,
                        blueGlowTriggerKey = it.blueGlowTriggerKey + 1
                    )
                }
                val s = _uiState.value.settings
                if (s.soundEffectsEnabled) {
                    soundEngine.playSentenceSyncChime(
                        sentenceLength = firstSentence?.text?.length ?: 16,
                        emotion = reply.primaryEmotion,
                        tone = s.soundTone,
                        volume = s.soundVolume
                    )
                }
                scheduleStaticScreenAutoReturn()
                delay(950L)
                syncContinuousMicListening()
            }
        } catch (e: CancellationException) {
            longThinkJob.cancel()
            throw e
        } catch (e: Exception) {
            longThinkJob.cancel()
            val elapsed = System.currentTimeMillis() - startMs
            if (elapsed < 600L) delay(600L - elapsed)
            Log.e(TAG, "Gemini interaction failed", e)
            presentReply(
                AssistantReply.single(
                    text = e.localizedMessage?.take(120) ?: "잠시 연결이 고르지 않아요. 다시 한 번 말씀해 주세요.",
                    emotion = EyeEmotion.WORRIED,
                    intensity = 0.72f,
                    followUp = false
                )
            )
        }
    }

    private fun presentReply(reply: AssistantReply) {
        autoReturnJob?.cancel()
        peakDecayJob?.cancel()
        stopContinuousMic()

        val sentences = reply.sentences.ifEmpty {
            listOf(ReplySentence("말씀해 주셔서 감사해요.", EyeEmotion.NEUTRAL, 0.8f))
        }
        val first = sentences.first()
        val isSingle = sentences.size == 1

        _uiState.update { prev ->
            prev.copy(
                eyeMachineState = if (isSingle && reply.followUp) EyeMachineState.FOLLOW_UP else EyeMachineState.SPEAKING,
                emotion = first.emotion,
                emotionIntensity = first.intensity,
                secondaryEmotion = first.secondaryEmotion,
                secondaryEmotionWeight = first.secondaryWeight,
                responseText = first.text,
                revealedLength = first.text.length,
                blueGlowTriggerKey = prev.blueGlowTriggerKey + 1
            )
        }
        schedulePeakModeration(first.emotion, first.intensity)

        val settingsSnapshot = _uiState.value.settings
        if (settingsSnapshot.soundEffectsEnabled) {
            soundEngine.playSentenceSyncChime(
                sentenceLength = first.text.length,
                emotion = first.emotion,
                tone = settingsSnapshot.soundTone,
                volume = settingsSnapshot.soundVolume
            )
        }

        autoReturnJob = viewModelScope.launch {
            var accumulatedText = first.text
            for (idx in 1 until sentences.size) {
                val prevSentence = sentences[idx - 1]
                // Minimum 1.6s between emotion switches so expressions change gently and naturally
                val waitBeforeNextMs = (2_100L + prevSentence.text.length * 46L).coerceIn(1_800L, 4_200L)
                delay(waitBeforeNextMs)

                peakDecayJob?.cancel()
                val current = sentences[idx]
                val isLast = idx == sentences.lastIndex
                accumulatedText = "$accumulatedText ${current.text}".trim()

                _uiState.update { prev ->
                    prev.copy(
                        eyeMachineState = if (isLast && reply.followUp) EyeMachineState.FOLLOW_UP else EyeMachineState.SPEAKING,
                        emotion = current.emotion,
                        emotionIntensity = current.intensity,
                        secondaryEmotion = current.secondaryEmotion,
                        secondaryEmotionWeight = current.secondaryWeight,
                        responseText = accumulatedText,
                        revealedLength = accumulatedText.length
                    )
                }
                schedulePeakModeration(current.emotion, current.intensity)

                val curSettings = _uiState.value.settings
                if (curSettings.soundEffectsEnabled) {
                    soundEngine.playSentenceSyncChime(
                        sentenceLength = current.text.length,
                        emotion = current.emotion,
                        tone = curSettings.soundTone,
                        volume = curSettings.soundVolume
                    )
                }
            }

            val lastEmotion = sentences.last().emotion
            scheduleEmotionRecoveryIfNeeded(lastEmotion)

            val readingDurationMs = (9_500L + accumulatedText.length * 60L).coerceIn(11_000L, 18_000L)
            if (reply.followUp) {
                val followUpWaitMs = (4_200L + sentences.last().text.length * 35L).coerceIn(4_500L, 6_500L)
                if (voiceManager.hasRecordPermission()) {
                    delay(followUpWaitMs)
                    startListening()
                } else {
                    delay(readingDurationMs)
                    returnToRestingState()
                }
            } else {
                delay(950L)
                syncContinuousMicListening()
                delay((readingDurationMs - 950L).coerceAtLeast(9_500L))
                returnToRestingState()
            }
        }
    }

    private fun schedulePeakModeration(emotion: EyeEmotion, intensity: Float) {
        peakDecayJob?.cancel()
        when {
            emotion == EyeEmotion.SURPRISED -> {
                peakDecayJob = viewModelScope.launch {
                    delay(850L)
                    _uiState.update { cur ->
                        if ((cur.eyeMachineState == EyeMachineState.SPEAKING || cur.eyeMachineState == EyeMachineState.FOLLOW_UP) &&
                            cur.emotion == EyeEmotion.SURPRISED
                        ) {
                            cur.copy(emotion = EyeEmotion.NEUTRAL, emotionIntensity = 0.85f)
                        } else cur
                    }
                }
            }
            emotion in listOf(EyeEmotion.LAUGHING, EyeEmotion.EXCITED, EyeEmotion.HAPPY) && intensity > 0.65f -> {
                peakDecayJob = viewModelScope.launch {
                    delay(1_600L)
                    _uiState.update { cur ->
                        if ((cur.eyeMachineState == EyeMachineState.SPEAKING || cur.eyeMachineState == EyeMachineState.FOLLOW_UP) &&
                            cur.emotion == emotion
                        ) {
                            cur.copy(
                                emotion = if (emotion == EyeEmotion.HAPPY) EyeEmotion.HAPPY else EyeEmotion.NEUTRAL,
                                emotionIntensity = if (emotion == EyeEmotion.HAPPY) 0.40f else 0.85f
                            )
                        } else cur
                    }
                }
            }
        }
    }

    private fun scheduleEmotionRecoveryIfNeeded(emotion: EyeEmotion) {
        emotionRecoveryJob?.cancel()
        if (emotion == EyeEmotion.ANGRY || emotion == EyeEmotion.SULKY) {
            emotionRecoveryJob = viewModelScope.launch {
                // Sulky / cute angry always settles gently within 10 seconds
                delay(9_000L)
                _uiState.update {
                    if (it.emotion == EyeEmotion.ANGRY || it.emotion == EyeEmotion.SULKY) {
                        it.copy(
                            emotion = EyeEmotion.NEUTRAL,
                            emotionIntensity = 1f,
                            secondaryEmotion = null,
                            secondaryEmotionWeight = 0f
                        )
                    } else it
                }
            }
        }
    }

    private fun scheduleStaticScreenAutoReturn() {
        autoReturnJob?.cancel()
        val stayMs = when (_uiState.value.fullscreenMode) {
            FullscreenInteractionMode.CLOCK -> 8_500L
            FullscreenInteractionMode.WEATHER -> 10_500L
            FullscreenInteractionMode.NONE -> 9_000L
        }
        autoReturnJob = viewModelScope.launch {
            delay(stayMs)
            returnToRestingState()
        }
    }

    fun returnToRestingState() {
        autoReturnJob?.cancel()
        peakDecayJob?.cancel()
        _uiState.update { prev ->
            val restState = when {
                prev.timerState.phase == TimerPhase.FINISHED -> EyeMachineState.TIMER_FINISHED
                prev.timerState.phase == TimerPhase.RUNNING && !prev.timerState.isMinimized -> EyeMachineState.TIMER_SPLIT
                else -> EyeMachineState.IDLE
            }
            prev.copy(
                eyeMachineState = restState,
                emotion = EyeEmotion.NEUTRAL,
                emotionIntensity = 1f,
                secondaryEmotion = null,
                secondaryEmotionWeight = 0f,
                fullscreenMode = FullscreenInteractionMode.NONE,
                responseText = "",
                revealedLength = 0
            )
        }
        syncContinuousMicListening()
    }

    fun closeActiveScreen() {
        onUserInteraction()
        returnToRestingState()
    }

    fun confirmTimerReplace() {
        onUserInteraction()
        timerController.confirmPendingProposal()
    }

    fun cancelTimerReplace() {
        onUserInteraction()
        timerController.cancelPendingProposal()
    }

    fun dismissFinishedTimer() {
        onUserInteraction()
        timerController.stopAndClearTimer()
        returnToRestingState()
    }

    fun restartFinishedTimer() {
        onUserInteraction()
        timerController.restartLastTimer()
    }

    fun confirmCalendarEvent() {
        val pending = _uiState.value.pendingCalendarEvent ?: return
        calendarTimeoutJob?.cancel()
        onUserInteraction()
        viewModelScope.launch {
            val result = calendarRepository.insertEvent(pending, _uiState.value.settings.defaultCalendarId)
            _uiState.update { it.copy(pendingCalendarEvent = null) }
            if (result.isSuccess) {
                presentReply(
                    AssistantReply.single(
                        text = "${pending.title} 일정을 캘린더에 등록했어요.",
                        emotion = EyeEmotion.HAPPY,
                        intensity = 0.8f,
                        followUp = false
                    )
                )
            } else {
                presentReply(
                    AssistantReply.single(
                        text = result.exceptionOrNull()?.localizedMessage ?: "일정 저장 중 문제가 생겼어요.",
                        emotion = EyeEmotion.WORRIED,
                        intensity = 0.8f,
                        followUp = false
                    )
                )
            }
        }
    }

    fun cancelCalendarEvent() {
        calendarTimeoutJob?.cancel()
        _uiState.update { it.copy(pendingCalendarEvent = null) }
        presentReply(
            AssistantReply.single(
                text = "일정 등록을 취소했어요.",
                emotion = EyeEmotion.NEUTRAL,
                followUp = false
            )
        )
    }

    fun clearPermissionPrompt() {
        _uiState.update { it.copy(missingPermission = null) }
        syncContinuousMicListening()
    }

    fun onPermissionsUpdated() {
        refreshCalendarsIfPermitted()
        syncContinuousMicListening()
    }

    fun previewHummingSound() {
        val s = _uiState.value.settings
        soundEngine.playHongHongHongGoSample(
            tone = s.soundTone,
            volume = s.soundVolume.coerceAtLeast(0.5f)
        )
    }

    fun refreshCalendarsIfPermitted() {
        viewModelScope.launch {
            if (calendarRepository.hasCalendarPermissions()) {
                val cals = calendarRepository.getWritableCalendars()
                _uiState.update { it.copy(availableCalendars = cals) }
            }
        }
    }

    private fun stopContinuousMic() {
        continuousMicJob?.cancel()
        continuousMicJob = null
        voiceManager.stopContinuousListening()
    }

    private fun syncContinuousMicListening() {
        val s = _uiState.value
        val shouldListenContinuously = isAppInForeground &&
            s.settings.onboardingCompleted &&
            s.settings.continuousMicStandby &&
            s.isCharging &&
            s.eyeMachineState != EyeMachineState.SLEEPING &&
            voiceManager.hasRecordPermission() &&
            listenJob?.isActive != true &&
            (s.eyeMachineState == EyeMachineState.IDLE ||
                s.eyeMachineState == EyeMachineState.TIMER_SPLIT ||
                s.eyeMachineState == EyeMachineState.SPEAKING ||
                s.eyeMachineState == EyeMachineState.FULLSCREEN_INTERACTION)

        if (!shouldListenContinuously) {
            stopContinuousMic()
            _uiState.update {
                it.copy(
                    wakeStandbyNote = when {
                        s.eyeMachineState == EyeMachineState.SLEEPING ->
                            "조용히 쉬는 중 · 화면을 터치해 깨우세요"
                        s.settings.continuousMicStandby && !s.isCharging ->
                            "충전기 분리됨 · 음성 대기 중지"
                        s.settings.continuousMicStandby ->
                            "상시 음성 대기 켜짐 (말씀하실 때만 응답)"
                        else ->
                            "화면이나 눈을 터치하면 말씀을 듣습니다. (시킬 때만 응답)"
                    }
                )
            }
            return
        }

        if (continuousMicJob?.isActive == true) return

        _uiState.update { it.copy(wakeStandbyNote = "상시 음성 감지 중 (뚜렷한 명령에만 응답)") }

        continuousMicJob = viewModelScope.launch {
            var unavailable = false
            while (isActive && !unavailable) {
                voiceManager.runContinuousListeningLoop(
                    onSpeechStarted = {
                        val wasDrowsy = _uiState.value.emotion == EyeEmotion.SLEEPY ||
                            _uiState.value.secondaryEmotion == EyeEmotion.SLEEPY
                        onUserInteraction()
                        autoReturnJob?.cancel()
                        _uiState.update {
                            it.copy(
                                eyeMachineState = EyeMachineState.LISTENING,
                                emotion = if (wasDrowsy) EyeEmotion.SURPRISED else EyeEmotion.NEUTRAL,
                                emotionIntensity = if (wasDrowsy) 0.90f else 1f,
                                secondaryEmotion = null,
                                secondaryEmotionWeight = 0f,
                                responseText = "",
                                revealedLength = 0,
                                fullscreenMode = FullscreenInteractionMode.NONE
                            )
                        }
                        if (wasDrowsy) {
                            viewModelScope.launch {
                                delay(480L)
                                _uiState.update { cur ->
                                    if (cur.eyeMachineState == EyeMachineState.LISTENING && cur.emotion == EyeEmotion.SURPRISED) {
                                        cur.copy(emotion = EyeEmotion.NEUTRAL, emotionIntensity = 1f)
                                    } else cur
                                }
                            }
                        }
                    },
                    onSpeechCancelled = {
                        returnToRestingState()
                    },
                    onAmplitudeChanged = { amp ->
                        _uiState.update { it.copy(listeningAmplitude = amp) }
                    },
                    onUtteranceCaptured = { wavBytes ->
                        viewModelScope.launch {
                            processVoiceAudio(wavBytes)
                        }
                    },
                    onMicUnavailable = { reason ->
                        unavailable = true
                        _uiState.update { it.copy(wakeStandbyNote = reason) }
                    }
                )
                if (!unavailable && _uiState.value.eyeMachineState == EyeMachineState.LISTENING) {
                    break
                }
            }
        }
    }

    // --- AssistantToolExecutor implementation ---

    override suspend fun setTimer(durationSeconds: Int, label: String?): JsonObject {
        val startedImmediately = timerController.requestTimer(durationSeconds, label)
        val desc = formatDurationKorean(durationSeconds)
        return buildJsonObject {
            put("started_immediately", JsonPrimitive(startedImmediately))
            put("duration_text", JsonPrimitive(desc))
            put("needs_user_confirmation", JsonPrimitive(!startedImmediately))
        }
    }

    override suspend fun cancelTimer(): JsonObject {
        timerController.stopAndClearTimer()
        return buildJsonObject {
            put("cancelled", JsonPrimitive(true))
        }
    }

    override suspend fun stopAllTasks(): JsonObject {
        timerController.stopAndClearTimer()
        _uiState.update {
            it.copy(
                fullscreenMode = FullscreenInteractionMode.NONE,
                pendingCalendarEvent = null
            )
        }
        return buildJsonObject {
            put("stopped_all", JsonPrimitive(true))
        }
    }

    override suspend fun minimizeTimer(): JsonObject {
        timerController.setMinimized(true)
        return buildJsonObject {
            put("minimized", JsonPrimitive(true))
        }
    }

    override suspend fun showTimer(): JsonObject {
        _uiState.update { it.copy(fullscreenMode = FullscreenInteractionMode.NONE) }
        timerController.setMinimized(false)
        return buildJsonObject {
            put("split_view_restored", JsonPrimitive(true))
        }
    }

    override suspend fun showClock(): JsonObject {
        _uiState.update {
            it.copy(
                fullscreenMode = FullscreenInteractionMode.CLOCK,
                eyeMachineState = EyeMachineState.FULLSCREEN_INTERACTION
            )
        }
        val nowStr = SimpleDateFormat("a h시 mm분", Locale.KOREAN).format(Date())
        return buildJsonObject {
            put("clock_opened", JsonPrimitive(true))
            put("current_time", JsonPrimitive(nowStr))
        }
    }

    override suspend fun getWeather(city: String?): JsonObject {
        val s = _uiState.value.settings
        if (city.isNullOrBlank() && s.weatherUseAutoLocation && !weatherRepository.hasLocationPermission()) {
            _uiState.update { it.copy(missingPermission = NeededPermissionType.LOCATION) }
        }
        val result = weatherRepository.fetchWeather(
            useAutoLocation = s.weatherUseAutoLocation,
            manualCityName = s.weatherManualCity,
            manualLat = s.weatherManualLat,
            manualLon = s.weatherManualLon,
            requestedCity = city
        )
        return if (result.isSuccess) {
            val w = result.getOrThrow()
            _uiState.update {
                it.copy(
                    fullscreenMode = FullscreenInteractionMode.WEATHER,
                    eyeMachineState = EyeMachineState.FULLSCREEN_INTERACTION,
                    weatherData = w,
                    weatherLoading = false,
                    weatherError = null
                )
            }
            buildJsonObject {
                put("location", JsonPrimitive(w.locationName))
                put("temperature_celsius", JsonPrimitive(w.temperatureCelsius))
                put("apparent_celsius", JsonPrimitive(w.apparentCelsius))
                put("humidity_percent", JsonPrimitive(w.humidityPercent))
                put("condition", JsonPrimitive(w.condition.labelKo))
                put("wind_kmh", JsonPrimitive(w.windSpeedKmh))
            }
        } else {
            val msg = result.exceptionOrNull()?.localizedMessage ?: "날씨 조회에 실패했어요."
            _uiState.update { it.copy(weatherLoading = false, weatherError = msg) }
            buildJsonObject {
                put("error", JsonPrimitive(msg))
            }
        }
    }

    override suspend fun createCalendarEvent(
        title: String,
        startIso: String,
        endIso: String?,
        location: String?,
        notes: String?
    ): JsonObject {
        if (!calendarRepository.hasCalendarPermissions()) {
            _uiState.update {
                it.copy(
                    missingPermission = NeededPermissionType.CALENDAR,
                    emotion = EyeEmotion.WORRIED,
                    emotionIntensity = 0.8f
                )
            }
            return buildJsonObject {
                put("permission_missing", JsonPrimitive(true))
                put("message", JsonPrimitive("캘린더 권한이 없어 일정을 등록할 수 없습니다."))
            }
        }
        val proposal = calendarRepository.parseProposal(title, startIso, endIso, location, notes)
        _uiState.update { it.copy(pendingCalendarEvent = proposal) }

        calendarTimeoutJob?.cancel()
        calendarTimeoutJob = viewModelScope.launch {
            delay(10_000L)
            _uiState.update { it.copy(pendingCalendarEvent = null) }
        }

        return buildJsonObject {
            put("awaiting_confirmation", JsonPrimitive(true))
            put("summary", JsonPrimitive(proposal.formattedSummary()))
        }
    }

    override suspend fun queryCalendarEvents(startDateIso: String, endDateIso: String): JsonObject {
        if (!calendarRepository.hasCalendarPermissions()) {
            _uiState.update {
                it.copy(
                    missingPermission = NeededPermissionType.CALENDAR,
                    emotion = EyeEmotion.WORRIED,
                    emotionIntensity = 0.8f
                )
            }
            return buildJsonObject {
                put("permission_missing", JsonPrimitive(true))
                put("message", JsonPrimitive("캘린더 권한이 필요해요."))
            }
        }
        val res = calendarRepository.queryEvents(startDateIso, endDateIso)
        return if (res.isSuccess) {
            val events = res.getOrThrow()
            val timeFmt = SimpleDateFormat("a h:mm", Locale.KOREAN)
            val summaryText = if (events.isEmpty()) {
                "해당 기간에 등록된 일정이 없습니다."
            } else {
                events.joinToString("; ") { ev ->
                    "${timeFmt.format(Date(ev.startMillis))} ${ev.title}"
                }
            }
            buildJsonObject {
                put("count", JsonPrimitive(events.size))
                put("events_summary", JsonPrimitive(summaryText))
            }
        } else {
            buildJsonObject {
                put("error", JsonPrimitive(res.exceptionOrNull()?.localizedMessage ?: "일정을 조회하지 못했습니다."))
            }
        }
    }

    override suspend fun closeScreen(): JsonObject {
        returnToRestingState()
        return buildJsonObject {
            put("closed", JsonPrimitive(true))
        }
    }

    override suspend fun enterSleepMode(): JsonObject {
        autoReturnJob?.cancel()
        peakDecayJob?.cancel()
        listenJob?.cancel()
        voiceManager.stopCapture()
        stopContinuousMic()
        _uiState.update {
            it.copy(
                eyeMachineState = EyeMachineState.SLEEPING,
                emotion = EyeEmotion.SLEEPY,
                emotionIntensity = 0.85f,
                secondaryEmotion = null,
                secondaryEmotionWeight = 0f,
                responseText = "",
                revealedLength = 0,
                fullscreenMode = FullscreenInteractionMode.NONE,
                wakeStandbyNote = "조용히 쉬는 중 · 화면을 터치해 깨우세요"
            )
        }
        return buildJsonObject {
            put("sleeping", JsonPrimitive(true))
        }
    }

    override fun onCleared() {
        super.onCleared()
        stopContinuousMic()
        voiceManager.stopCapture()
        soundEngine.stopAlarmLoop()
    }

    companion object {
        private const val TAG = "AssistantViewModel"
    }
}
