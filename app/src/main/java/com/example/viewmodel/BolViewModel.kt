package com.example.viewmodel

import android.app.Application
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.AudioCaptureManager
import com.example.audio.SpeechAndVisemeEngine
import com.example.data.AuthRequiredException
import com.example.data.BolRepository
import com.example.data.GeminiTranslationService
import com.example.model.AvatarStyle
import com.example.model.CallPhase
import com.example.model.CallRoom
import com.example.model.LanguageOption
import com.example.model.RoomMode
import com.example.model.RoomStatus
import com.example.model.SupportedLanguages
import com.example.model.Utterance
import com.example.model.VisemeState
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

data class BolUiState(
    val displayName: String = "",
    val spokenLang: LanguageOption = SupportedLanguages.byCode("ur"),
    val targetLang: LanguageOption = SupportedLanguages.byCode("en"),
    val avatarStyle: AvatarStyle = AvatarStyle.FEMALE,
    val recentRooms: List<CallRoom> = emptyList(),
    val activeRoom: CallRoom? = null,
    val utterances: List<Utterance> = emptyList(),
    val callPhase: CallPhase = CallPhase.READY,
    val streamingOriginal: String = "",
    val streamingTranslated: String = "",
    val showCaptions: Boolean = true,
    val isMuted: Boolean = false,
    val isBusy: Boolean = false,
    val errorMessage: String? = null,
    val infoMessage: String? = null,
    val pendingJoinCode: String = "",
    val userEmail: String = "",
)

class BolViewModel(
    app: Application,
    private val repository: BolRepository,
    private val currentUserId: String,
    initialDisplayName: String,
    initialEmail: String = "",
    private val onRequireAuth: (String) -> Unit = {},
    private val translator: GeminiTranslationService = GeminiTranslationService(),
) : ViewModel() {

    private val audioCapture = AudioCaptureManager()
    private val speechEngine = SpeechAndVisemeEngine(app, viewModelScope)

    private val _uiState = MutableStateFlow(
        BolUiState(
            displayName = initialDisplayName.ifBlank { "Speaker" },
            userEmail = initialEmail,
        )
    )
    val uiState: StateFlow<BolUiState> = _uiState.asStateFlow()

    val visemeState: StateFlow<VisemeState> = speechEngine.visemeState
    val micTelemetry = audioCapture.telemetry

    private var recordJob: Job? = null
    private var roomObserverJob: Job? = null
    private var utteranceObserverJob: Job? = null
    private val spokenUtteranceIds = mutableSetOf<String>()
    private val isProcessingAudio = AtomicBoolean(false)
    private var hasLoadedInitialUtterances = false

    init {
        observeProfile()
        observeRecentRooms()
        observeTtsNotices()
    }

    private fun observeTtsNotices() {
        viewModelScope.launch {
            speechEngine.ttsNotice.collect { notice ->
                if (notice != null) {
                    _uiState.update { it.copy(infoMessage = notice) }
                    speechEngine.clearNotice()
                }
            }
        }
    }

    private fun observeProfile() {
        viewModelScope.launch {
            repository.observeUserProfile(currentUserId)
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    Log.w(TAG, "Profile observe error", fsError ?: error)
                }
                .collect { profile ->
                    if (profile != null) {
                        _uiState.update { state ->
                            state.copy(
                                displayName = profile.displayName.ifBlank { state.displayName },
                                spokenLang = SupportedLanguages.byCode(profile.spokenLanguage),
                                targetLang = SupportedLanguages.byCode(profile.targetLanguage),
                                avatarStyle = AvatarStyle.fromRaw(profile.avatarStyle),
                            )
                        }
                    }
                }
        }
    }

    private fun observeRecentRooms() {
        viewModelScope.launch {
            repository.observeRecentRooms(currentUserId)
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    val resolved = fsError ?: error
                    Log.w(TAG, "Recent rooms observe error", resolved)
                    handleFailure(resolved, "Failed to load rooms.")
                }
                .collect { rooms ->
                    _uiState.update { it.copy(recentRooms = rooms) }
                }
        }
    }

    private fun handleFailure(error: Throwable, fallbackMessage: String) {
        val fsError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        val isAuthLost = error is AuthRequiredException ||
            fsError?.code == FirebaseFirestoreException.Code.UNAUTHENTICATED
        if (isAuthLost) {
            _uiState.update { it.copy(isBusy = false) }
            onRequireAuth(error.message ?: "Your session expired. Please sign in with Google to continue.")
        } else {
            _uiState.update {
                it.copy(
                    isBusy = false,
                    errorMessage = error.message ?: fallbackMessage,
                )
            }
        }
    }

    fun updateDisplayName(name: String) {
        _uiState.update { it.copy(displayName = name.take(50)) }
    }

    fun updatePendingJoinCode(code: String) {
        _uiState.update { it.copy(pendingJoinCode = code.uppercase().filter { c -> c.isLetterOrDigit() }.take(6)) }
    }

    fun selectSpokenLang(lang: LanguageOption) {
        _uiState.update { it.copy(spokenLang = lang) }
        persistProfileAndActiveRoom()
    }

    fun selectTargetLang(lang: LanguageOption) {
        _uiState.update { it.copy(targetLang = lang) }
        persistProfileAndActiveRoom()
    }

    fun swapLanguages() {
        _uiState.update { it.copy(spokenLang = it.targetLang, targetLang = it.spokenLang) }
        persistProfileAndActiveRoom()
    }

    fun selectAvatar(style: AvatarStyle) {
        _uiState.update { it.copy(avatarStyle = style) }
        persistProfileAndActiveRoom()
    }

    fun toggleCaptions() {
        _uiState.update { it.copy(showCaptions = !it.showCaptions) }
    }

    fun toggleMute() {
        val nextMuted = !_uiState.value.isMuted
        if (nextMuted && recordJob?.isActive == true) {
            audioCapture.cancelRecording(recordJob)
            recordJob = null
        }
        _uiState.update {
            it.copy(
                isMuted = nextMuted,
                callPhase = when {
                    nextMuted -> CallPhase.MUTED
                    it.callPhase == CallPhase.MUTED -> CallPhase.READY
                    else -> it.callPhase
                },
            )
        }
    }

    fun clearMessages() {
        _uiState.update { it.copy(errorMessage = null, infoMessage = null) }
    }

    private fun persistProfileAndActiveRoom() {
        val s = _uiState.value
        viewModelScope.launch {
            repository.saveUserProfile(
                displayName = s.displayName,
                spokenLanguage = s.spokenLang.code,
                targetLanguage = s.targetLang.code,
                avatarStyle = s.avatarStyle,
            )
            val room = s.activeRoom
            if (room != null && room.status != RoomStatus.ENDED.name) {
                repository.updateParticipantSettings(
                    room = room,
                    spokenLang = s.spokenLang.code,
                    targetLang = s.targetLang.code,
                    avatarStyle = s.avatarStyle,
                ).onFailure { err ->
                    handleFailure(err, "Could not sync call settings.")
                }
            }
        }
    }

    fun startRoom(mode: RoomMode) {
        val s = _uiState.value
        val name = s.displayName.trim().ifBlank { "Speaker" }
        _uiState.update { it.copy(isBusy = true, errorMessage = null) }
        viewModelScope.launch {
            repository.saveUserProfile(name, s.spokenLang.code, s.targetLang.code, s.avatarStyle)
        }
        viewModelScope.launch {
            try {
                val result = repository.createRoom(
                    hostName = name,
                    spokenLang = s.spokenLang.code,
                    targetLang = s.targetLang.code,
                    avatarStyle = s.avatarStyle,
                    mode = mode,
                )
                result.fold(
                    onSuccess = { room ->
                        enterRoom(room)
                    },
                    onFailure = { e ->
                        handleFailure(e, "Could not create room.")
                    },
                )
            } catch (e: CancellationException) {
                _uiState.update { it.copy(isBusy = false) }
                throw e
            } catch (e: Exception) {
                handleFailure(e, "Could not create room.")
            }
        }
    }

    fun joinRoomByCode(rawCode: String) {
        val code = rawCode.trim().uppercase()
        if (code.length != 6) {
            _uiState.update { it.copy(errorMessage = "Enter a valid 6-character room code.") }
            return
        }
        val s = _uiState.value
        val name = s.displayName.trim().ifBlank { "Guest" }
        _uiState.update { it.copy(isBusy = true, errorMessage = null) }
        viewModelScope.launch {
            repository.saveUserProfile(name, s.spokenLang.code, s.targetLang.code, s.avatarStyle)
        }
        viewModelScope.launch {
            try {
                val result = repository.joinRoom(
                    rawCode = code,
                    guestName = name,
                    spokenLang = s.spokenLang.code,
                    targetLang = s.targetLang.code,
                    avatarStyle = s.avatarStyle,
                )
                result.fold(
                    onSuccess = { room ->
                        _uiState.update { it.copy(pendingJoinCode = "") }
                        enterRoom(room)
                    },
                    onFailure = { e ->
                        handleFailure(e, "Could not join room $code.")
                    },
                )
            } catch (e: CancellationException) {
                _uiState.update { it.copy(isBusy = false) }
                throw e
            } catch (e: Exception) {
                handleFailure(e, "Could not join room $code.")
            }
        }
    }

    private fun enterRoom(room: CallRoom) {
        spokenUtteranceIds.clear()
        hasLoadedInitialUtterances = false
        isProcessingAudio.set(false)
        roomObserverJob?.cancel()
        utteranceObserverJob?.cancel()

        val initialPhase = if (room.mode == RoomMode.LIVE_ROOM.name && room.status == RoomStatus.WAITING.name) {
            CallPhase.WAITING_PARTNER
        } else {
            CallPhase.READY
        }
        _uiState.update {
            it.copy(
                activeRoom = room,
                utterances = emptyList(),
                streamingOriginal = "",
                streamingTranslated = "",
                callPhase = initialPhase,
                isBusy = false,
                isMuted = false,
            )
        }

        roomObserverJob = viewModelScope.launch {
            repository.observeRoom(room.roomCode)
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    Log.w(TAG, "Room observe error", fsError ?: error)
                }
                .collect { updated ->
                    if (updated != null) {
                        val prev = _uiState.value.activeRoom
                        val justEnded = updated.status == RoomStatus.ENDED.name && prev?.status != RoomStatus.ENDED.name
                        if (justEnded) {
                            audioCapture.cancelRecording(recordJob)
                            recordJob = null
                            speechEngine.stop()
                        }
                        _uiState.update { st ->
                            val phase = when {
                                updated.status == RoomStatus.ENDED.name -> CallPhase.READY
                                updated.mode == RoomMode.LIVE_ROOM.name && updated.status == RoomStatus.WAITING.name &&
                                    st.callPhase == CallPhase.READY -> CallPhase.WAITING_PARTNER
                                updated.status == RoomStatus.ACTIVE.name && st.callPhase == CallPhase.WAITING_PARTNER ->
                                    CallPhase.READY
                                else -> st.callPhase
                            }
                            st.copy(
                                activeRoom = updated,
                                callPhase = phase,
                                infoMessage = when {
                                    justEnded -> "Call ended by partner."
                                    prev?.guestId == null && updated.guestId != null ->
                                        "${updated.guestName ?: "Partner"} joined the room!"
                                    else -> st.infoMessage
                                },
                            )
                        }
                    }
                }
        }

        utteranceObserverJob = viewModelScope.launch {
            repository.observeUtterances(room.roomCode, currentUserId)
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    val resolved = fsError ?: error
                    Log.w(TAG, "Utterances observe error", resolved)
                    handleFailure(resolved, "Failed to sync live captions.")
                }
                .collect { list ->
                    val prevCount = _uiState.value.utterances.size
                    val isInitialLoad = !hasLoadedInitialUtterances
                    hasLoadedInitialUtterances = true
                    if (isInitialLoad) {
                        list.forEach { if (it.id.isNotBlank()) spokenUtteranceIds.add(it.id) }
                    }
                    _uiState.update { it.copy(utterances = list) }
                    // Auto-speak only new incoming partner utterances after initial join snapshot
                    if (!isInitialLoad && list.size > prevCount) {
                        val latest = list.last()
                        if (latest.senderId != currentUserId && latest.id.isNotBlank() && spokenUtteranceIds.add(latest.id)) {
                            val activeLang = _uiState.value.targetLang
                            val avatar = AvatarStyle.fromRaw(latest.senderAvatar)
                            speakText(latest.translatedText, activeLang, avatar)
                        }
                    }
                }
        }
    }

    fun startOrStopVoiceCapture() {
        val state = _uiState.value
        if (state.activeRoom?.status == RoomStatus.ENDED.name) {
            _uiState.update { it.copy(infoMessage = "This call has ended. Return to the lobby to start a new call.") }
            return
        }
        if (state.isMuted) {
            _uiState.update { it.copy(infoMessage = "Unmute your mic to start speaking.") }
            return
        }
        if (state.callPhase == CallPhase.TRANSLATING || isProcessingAudio.get()) {
            return
        }
        if (recordJob?.isActive == true) {
            stopAndTranslateVoice()
            return
        }
        speechEngine.stop()
        _uiState.update {
            it.copy(
                callPhase = CallPhase.LISTENING,
                streamingOriginal = "Listening in ${it.spokenLang.name}…",
                streamingTranslated = "",
                errorMessage = null,
            )
        }
        recordJob = viewModelScope.launch {
            val res = audioCapture.captureLoop(
                maxDurationMs = 12_000L,
                autoStopOnSilence = true,
                onAutoSilenceStop = {
                    viewModelScope.launch { stopAndTranslateVoice() }
                },
            )
            res.onFailure { e ->
                _uiState.update {
                    it.copy(
                        callPhase = CallPhase.READY,
                        streamingOriginal = "",
                        errorMessage = e.message ?: "Microphone capture failed.",
                    )
                }
            }
        }
    }

    private fun stopAndTranslateVoice() {
        if (!isProcessingAudio.compareAndSet(false, true)) return
        val wav = audioCapture.stopAndBuildWav()
        recordJob?.cancel()
        recordJob = null
        if (wav.isEmpty()) {
            isProcessingAudio.set(false)
            _uiState.update {
                it.copy(
                    callPhase = CallPhase.READY,
                    streamingOriginal = "",
                    infoMessage = "Hold longer or speak closer to the mic.",
                )
            }
            return
        }

        val state = _uiState.value
        val room = state.activeRoom ?: run {
            isProcessingAudio.set(false)
            return
        }
        if (room.status == RoomStatus.ENDED.name) {
            isProcessingAudio.set(false)
            return
        }
        _uiState.update {
            it.copy(
                callPhase = CallPhase.TRANSLATING,
                streamingOriginal = "Transcribing ${it.spokenLang.name}…",
                streamingTranslated = "Translating to ${it.targetLang.name}…",
            )
        }

        viewModelScope.launch {
            try {
                val result = translator.translateAudioWav(
                    wavBytes = wav,
                    sourceLang = state.spokenLang,
                    targetLang = state.targetLang,
                )
                _uiState.update {
                    it.copy(
                        streamingOriginal = result.originalText,
                        streamingTranslated = result.translatedText,
                    )
                }
                repository.postUtterance(
                    room = room,
                    senderName = state.displayName,
                    senderAvatar = state.avatarStyle,
                    sourceLang = state.spokenLang.code,
                    targetLang = state.targetLang.code,
                    originalText = result.originalText,
                    translatedText = result.translatedText,
                ).onFailure { err ->
                    handleFailure(err, "Translated locally, but could not sync caption.")
                }
                speakText(result.translatedText, state.targetLang, state.avatarStyle)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Audio translation timed out", e)
                _uiState.update {
                    it.copy(
                        callPhase = CallPhase.READY,
                        errorMessage = "Translation timed out. Please try again.",
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Audio translation failed", e)
                _uiState.update {
                    it.copy(
                        callPhase = CallPhase.READY,
                        errorMessage = e.localizedMessage ?: "Audio translation failed.",
                    )
                }
            } finally {
                isProcessingAudio.set(false)
            }
        }
    }

    fun translateTypedPhrase(inputText: String) {
        val clean = inputText.trim()
        if (clean.isEmpty()) return
        val state = _uiState.value
        val room = state.activeRoom ?: return
        if (room.status == RoomStatus.ENDED.name) {
            _uiState.update { it.copy(infoMessage = "This call has ended. Return to the lobby to start a new call.") }
            return
        }
        if (state.callPhase == CallPhase.TRANSLATING) return
        speechEngine.stop()
        _uiState.update {
            it.copy(
                callPhase = CallPhase.TRANSLATING,
                streamingOriginal = clean,
                streamingTranslated = "",
                errorMessage = null,
            )
        }
        viewModelScope.launch {
            try {
                var finalTranslation = ""
                translator.streamTextTranslation(clean, state.spokenLang, state.targetLang)
                    .collect { partial ->
                        finalTranslation = partial
                        _uiState.update { it.copy(streamingTranslated = partial) }
                    }
                if (finalTranslation.isNotBlank()) {
                    repository.postUtterance(
                        room = room,
                        senderName = state.displayName,
                        senderAvatar = state.avatarStyle,
                        sourceLang = state.spokenLang.code,
                        targetLang = state.targetLang.code,
                        originalText = clean,
                        translatedText = finalTranslation,
                    ).onFailure { err ->
                        handleFailure(err, "Translated locally, but could not sync caption.")
                    }
                    speakText(finalTranslation, state.targetLang, state.avatarStyle)
                } else {
                    _uiState.update {
                        it.copy(
                            callPhase = CallPhase.READY,
                            errorMessage = "Translation returned empty text.",
                        )
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Streaming translation timed out", e)
                _uiState.update {
                    it.copy(
                        callPhase = CallPhase.READY,
                        errorMessage = "Translation timed out. Please try again.",
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Streaming translation failed", e)
                _uiState.update {
                    it.copy(
                        callPhase = CallPhase.READY,
                        errorMessage = e.localizedMessage ?: "Translation failed.",
                    )
                }
            }
        }
    }

    fun replayUtterance(utterance: Utterance) {
        val target = SupportedLanguages.byCode(utterance.targetLang)
        val style = AvatarStyle.fromRaw(utterance.senderAvatar)
        speakText(utterance.translatedText, target, style)
    }

    private fun speakText(text: String, language: LanguageOption, avatarStyle: AvatarStyle) {
        _uiState.update { it.copy(callPhase = CallPhase.SPEAKING) }
        speechEngine.speakAndAnimate(
            text = text,
            language = language,
            avatarStyle = avatarStyle,
            onFinished = {
                _uiState.update { current ->
                    current.copy(
                        callPhase = if (current.isMuted) CallPhase.MUTED else CallPhase.READY
                    )
                }
            },
        )
    }

    fun leaveOrEndCall() {
        audioCapture.cancelRecording(recordJob)
        recordJob = null
        speechEngine.stop()
        roomObserverJob?.cancel()
        utteranceObserverJob?.cancel()

        val room = _uiState.value.activeRoom
        _uiState.update {
            it.copy(
                activeRoom = null,
                utterances = emptyList(),
                streamingOriginal = "",
                streamingTranslated = "",
                callPhase = CallPhase.READY,
            )
        }
        if (room != null && room.status != RoomStatus.ENDED.name) {
            viewModelScope.launch {
                repository.endRoom(room.roomCode)
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        audioCapture.cancelRecording(recordJob)
        speechEngine.shutdown()
    }

    private companion object {
        const val TAG = "BolViewModel"
    }
}
