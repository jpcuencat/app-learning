package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.FreeTalkMessage
import com.example.ai.OnlineTutorService
import com.example.data.ConnectivityMonitor
import com.example.data.local.UserPreferences
import com.example.data.repository.HablaYaRepository
import com.example.model.InputMode
import com.example.model.Lesson
import com.example.model.SessionMode
import com.example.speech.DictationController
import com.example.speech.VoiceCoachController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class FreeTalkBubble(
    val fromLearner: Boolean,
    val textEn: String,
    val tipEs: String = "",
    val betterPhrasingEn: String? = null
)

data class FreeTalkState(
    val partnerRoleEs: String,
    val sceneGoalEs: String,
    val bubbles: List<FreeTalkBubble> = emptyList(),
    val input: String = "",
    val inputMode: InputMode = InputMode.WRITE,
    val isWaiting: Boolean = false,
    val errorEs: String? = null,
    val finished: Boolean = false,
    val xpEarned: Int = 0
) {
    val learnerTurns: Int get() = bubbles.count { it.fromLearner }
}

/**
 * Optional free role-play with the online tutor after a lesson. Never affects stars; a small
 * XP bonus rewards finishing it. Requires connectivity and a configured Firebase AI backend.
 */
@HiltViewModel
class FreeTalkViewModel @Inject constructor(
    private val repository: HablaYaRepository,
    private val tutor: OnlineTutorService,
    private val voiceCoach: VoiceCoachController,
    private val dictationController: DictationController,
    private val connectivity: ConnectivityMonitor
) : ViewModel() {

    private val preferences: StateFlow<UserPreferences> = repository.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, UserPreferences())

    private val _state = MutableStateFlow<FreeTalkState?>(null)
    val state: StateFlow<FreeTalkState?> = _state.asStateFlow()

    private var requestJob: Job? = null

    /** The entry point is hidden when the AI backend isn't configured. */
    val isTutorAvailable: Boolean get() = tutor.isAvailable

    init {
        viewModelScope.launch {
            dictationController.state.collectLatest { d ->
                if (d.finalTranscript.isNotBlank()) {
                    _state.update { s -> if (s != null && s.inputMode == InputMode.SPEAK && !s.isWaiting) s.copy(input = d.finalTranscript) else s }
                }
            }
        }
    }

    fun start(lesson: Lesson, mode: SessionMode) {
        val variant = if (mode == SessionMode.PRACTICE) lesson.practice else lesson.review
        val partner = variant.turns.lastOrNull()?.partnerRoleEs ?: "Tu compañero en NYC"
        _state.value = FreeTalkState(partnerRoleEs = partner, sceneGoalEs = variant.sceneGoalEs)
        requestReply()
    }

    fun updateInput(text: String) = _state.update { it?.copy(input = text) }

    fun switchInputMode(mode: InputMode) {
        dictationController.stopListening()
        _state.update { it?.copy(inputMode = mode) }
    }

    fun startDictation() {
        voiceCoach.stop()
        dictationController.clearTranscript()
        dictationController.startListening(preferOffline = !connectivity.isOnlineNow())
    }

    fun stopDictation() = dictationController.stopListening()

    fun isInlineSpeechSupported(): Boolean = dictationController.isInlineRecognitionSupported()

    fun send() {
        val s = _state.value ?: return
        val text = s.input.trim()
        if (text.isBlank() || s.isWaiting || s.finished) return
        dictationController.stopListening()
        _state.value = s.copy(bubbles = s.bubbles + FreeTalkBubble(fromLearner = true, textEn = text), input = "")
        viewModelScope.launch { repository.recordPhraseAttempt(spoken = s.inputMode == InputMode.SPEAK) }
        requestReply()
    }

    fun retry() = requestReply()

    fun playLine(text: String) =
        voiceCoach.speak(text, repository.voiceProfile(preferences.value.selectedVoiceId), slow = false, tag = "free_talk")

    private fun requestReply() {
        val s = _state.value ?: return
        if (requestJob?.isActive == true) return
        if (!connectivity.isOnlineNow()) {
            _state.value = s.copy(errorEs = "La conversación libre necesita conexión a internet.", isWaiting = false)
            return
        }
        _state.value = s.copy(isWaiting = true, errorEs = null)
        requestJob = viewModelScope.launch {
            val history = s.bubbles.map { FreeTalkMessage(it.fromLearner, it.textEn) }
            tutor.continueConversation(s.sceneGoalEs, s.partnerRoleEs, history).fold(
                onSuccess = { reply ->
                    _state.update { cur ->
                        cur ?: return@update null
                        // Attach the coaching to the learner's last bubble, then add the reply.
                        val updated = cur.bubbles.toMutableList()
                        val lastLearner = updated.indexOfLast { it.fromLearner }
                        if (lastLearner >= 0) {
                            updated[lastLearner] = updated[lastLearner].copy(tipEs = reply.tipEs, betterPhrasingEn = reply.betterPhrasingEn)
                        }
                        updated += FreeTalkBubble(fromLearner = false, textEn = reply.replyEn)
                        val done = cur.learnerTurns >= MAX_LEARNER_TURNS
                        cur.copy(bubbles = updated, isWaiting = false, finished = done, xpEarned = if (done) COMPLETION_XP else 0)
                    }
                    playLine(reply.replyEn)
                    if (_state.value?.finished == true) repository.recordReviewCompletion(COMPLETION_XP)
                },
                onFailure = {
                    _state.update {
                        it?.copy(
                            isWaiting = false,
                            errorEs = "El tutor en línea no está disponible ahora. Inténtalo de nuevo en un momento."
                        )
                    }
                }
            )
        }
    }

    fun close() {
        requestJob?.cancel()
        voiceCoach.stop()
        dictationController.stopListening()
        _state.value = null
    }

    companion object {
        const val MAX_LEARNER_TURNS = 3
        private const val COMPLETION_XP = 10
    }
}
