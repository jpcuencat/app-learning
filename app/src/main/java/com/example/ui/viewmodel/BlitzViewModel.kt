package com.example.ui.viewmodel

import android.content.Context
import android.os.SystemClock
import androidx.lifecycle.ViewModel
import com.example.data.ConnectivityMonitor
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import androidx.lifecycle.viewModelScope
import com.example.ai.OnlineTutorService
import com.example.data.LessonCatalog
import com.example.data.local.UserPreferences
import com.example.data.repository.CompletionResult
import com.example.data.repository.HablaYaRepository
import com.example.domain.LocalTurnEvaluator
import com.example.model.BlindVoiceSample
import com.example.model.BlitzRoundItem
import com.example.model.CefrLevel
import com.example.model.CharacterMood
import com.example.model.ConversationTurn
import com.example.model.ConversationVariant
import com.example.model.EvaluationOutcome
import com.example.model.EvaluationSource
import com.example.model.InputMode
import com.example.model.Lesson
import com.example.model.LessonProgressSummary
import com.example.model.SessionMode
import com.example.model.ThemeMode
import com.example.model.TurnFeedback
import com.example.model.VoiceProfile
import com.example.notifications.ReviewReminderScheduler
import com.example.speech.DictationController
import com.example.speech.DictationState
import com.example.speech.SpeechPlaybackState
import com.example.speech.VoiceCoachController
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch


data class BlitzGameState(
    val deck: List<BlitzRoundItem> = emptyList(),
    val currentIndex: Int = 0,
    val secondsLeft: Int = 60,
    val heartsLeft: Int = 3,
    val score: Int = 0,
    val combo: Int = 0,
    val maxCombo: Int = 0,
    val answeredCorrectly: Int = 0,
    val isFreeInputMode: Boolean = false,
    val freeInputText: String = "",
    val lastOutcomeCorrect: Boolean? = null,
    val lastFeedbackEs: String? = null,
    val timeBonusAwarded: Boolean = false,
    val isFinished: Boolean = false,
    val isNewRecord: Boolean = false,
    val xpRewarded: Int = 0
) {
    val currentItem: BlitzRoundItem?
        get() = if (deck.isEmpty()) null else deck[currentIndex % deck.size]
}

/** 60-second arcade quiz ("Reto Relámpago"). */
@HiltViewModel
class BlitzViewModel @Inject constructor(
    private val repository: HablaYaRepository,
    private val voiceCoach: VoiceCoachController,
    private val dictationController: DictationController,
    private val connectivity: ConnectivityMonitor
) : ViewModel() {

    private val preferences: StateFlow<UserPreferences> = repository.preferencesFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = UserPreferences()
    )

    private val _blitzState = MutableStateFlow<BlitzGameState?>(null)
    val blitzState: StateFlow<BlitzGameState?> = _blitzState.asStateFlow()

    private var blitzTimerJob: Job? = null

    init {
        viewModelScope.launch {
            dictationController.state.collectLatest { dState ->
                if (dState.finalTranscript.isNotBlank()) {
                    _blitzState.update { blitz ->
                        if (blitz != null && blitz.isFreeInputMode && !blitz.isFinished) {
                            blitz.copy(freeInputText = dState.finalTranscript)
                        } else {
                            blitz
                        }
                    }
                }
            }
        }
    }

    private fun currentVoiceProfile(): VoiceProfile = repository.voiceProfile(preferences.value.selectedVoiceId)

    private fun isDeviceOnline(): Boolean = connectivity.isOnlineNow()

    // --- Mini-Game: Reto Relámpago (60s Arcade Blitz) ---

    fun startBlitzGame() {
        blitzTimerJob?.cancel()
        
        val lessons = repository.catalogFlow.value?.lessons ?: emptyList()
        val deck = buildBlitzDeckFromLessons(lessons)
        
        _blitzState.value = BlitzGameState(
            deck = deck,
            currentIndex = 0,
            secondsLeft = 60,
            heartsLeft = 3,
            score = 0,
            combo = 0,
            maxCombo = 0
        )

        deck.firstOrNull()?.let { first ->
            voiceCoach.speak(
                textEn = first.partnerLineEn,
                voiceProfile = currentVoiceProfile(),
                slow = false,
                tag = "blitz_prompt"
            )
        }

        blitzTimerJob = viewModelScope.launch {
            while (true) {
                delay(1_000L)
                val current = _blitzState.value ?: break
                if (current.isFinished) break
                val nextSec = (current.secondsLeft - 1).coerceAtLeast(0)
                if (nextSec == 0) {
                    finishBlitz(current.copy(secondsLeft = 0))
                    break
                } else {
                    _blitzState.value = current.copy(secondsLeft = nextSec, timeBonusAwarded = false)
                }
            }
        }
    }

    fun playCurrentBlitzAudio() {
        val item = _blitzState.value?.currentItem ?: return
        voiceCoach.speak(
            textEn = item.partnerLineEn,
            voiceProfile = currentVoiceProfile(),
            slow = false,
            tag = "blitz_prompt"
        )
    }

    fun toggleBlitzFreeInput(enabled: Boolean) {
        dictationController.stopListening()
        _blitzState.update { it?.copy(isFreeInputMode = enabled, freeInputText = "") }
    }

    fun updateBlitzFreeText(text: String) {
        _blitzState.update { it?.copy(freeInputText = text) }
    }

    fun startBlitzDictation() {
        voiceCoach.stop()
        dictationController.startListening(preferOffline = !isDeviceOnline())
    }

    fun answerBlitzOption(selectedOptionEn: String) {
        val state = _blitzState.value ?: return
        if (state.isFinished) return
        val item = state.currentItem ?: return
        val isCorrect = selectedOptionEn == item.correctOptionEn
        processBlitzAnswer(state, isCorrect, isFreeBonus = false, explanation = item.explanationEs)
    }

    fun submitBlitzFreeAnswer() {
        val state = _blitzState.value ?: return
        if (state.isFinished) return
        val item = state.currentItem ?: return
        val text = state.freeInputText.trim()
        if (text.isBlank()) return
        dictationController.stopListening()
        val eval = LocalTurnEvaluator.evaluate(item.turnForFreeEvaluation, text)
        val isCorrect = eval.outcome == EvaluationOutcome.PASSED
        processBlitzAnswer(state, isCorrect, isFreeBonus = true, explanation = eval.explanationEs)
    }

    private fun processBlitzAnswer(
        state: BlitzGameState,
        isCorrect: Boolean,
        isFreeBonus: Boolean,
        explanation: String
    ) {
        if (isCorrect) {
            val nextCombo = state.combo + 1
            val mult = nextCombo.coerceAtMost(4)
            val basePts = if (isFreeBonus) 100 else 50
            val gained = basePts * mult
            val getsTimeBonus = nextCombo % 3 == 0
            val nextTime = if (getsTimeBonus) (state.secondsLeft + 3).coerceAtMost(60) else state.secondsLeft
            val nextIdx = state.currentIndex + 1

            val updated = state.copy(
                currentIndex = nextIdx,
                secondsLeft = nextTime,
                score = state.score + gained,
                combo = nextCombo,
                maxCombo = maxOf(state.maxCombo, nextCombo),
                answeredCorrectly = state.answeredCorrectly + 1,
                freeInputText = "",
                lastOutcomeCorrect = true,
                lastFeedbackEs = if (getsTimeBonus) "+$gained pts · ¡+3 s por racha x$nextCombo!" else "+$gained pts · ¡Acertaste!",
                timeBonusAwarded = getsTimeBonus
            )
            _blitzState.value = updated
            updated.currentItem?.let { nextItem ->
                voiceCoach.speak(nextItem.partnerLineEn, currentVoiceProfile(), false, "blitz_prompt")
            }
        } else {
            val nextHearts = (state.heartsLeft - 1).coerceAtLeast(0)
            val nextState = state.copy(
                currentIndex = state.currentIndex + 1,
                heartsLeft = nextHearts,
                combo = 0,
                freeInputText = "",
                lastOutcomeCorrect = false,
                lastFeedbackEs = "Ups · Era: \"${state.currentItem?.correctOptionEn.orEmpty()}\"",
                timeBonusAwarded = false
            )
            if (nextHearts == 0) {
                finishBlitz(nextState)
            } else {
                _blitzState.value = nextState
                nextState.currentItem?.let { nextItem ->
                    voiceCoach.speak(nextItem.partnerLineEn, currentVoiceProfile(), false, "blitz_prompt")
                }
            }
        }
    }

    private fun finishBlitz(finalState: BlitzGameState) {
        blitzTimerJob?.cancel()
        voiceCoach.stop()
        dictationController.stopListening()
        val prevBest = preferences.value.blitzBestScore
        val isNewRecord = finalState.score > prevBest && finalState.score > 0
        val xpReward = (finalState.score / 10).coerceAtLeast(15)
        _blitzState.value = finalState.copy(
            isFinished = true,
            isNewRecord = isNewRecord,
            xpRewarded = xpReward
        )
        viewModelScope.launch {
            repository.recordBlitzCompletion(score = finalState.score, xpEarned = xpReward)
        }
    }

    fun closeBlitz() {
        blitzTimerJob?.cancel()
        voiceCoach.stop()
        dictationController.destroyRecognizer()
        _blitzState.value = null
    }

    override fun onCleared() {
        super.onCleared()
        blitzTimerJob?.cancel()
    }

    companion object {
        fun buildBlitzDeckFromLessons(lessons: List<Lesson>): List<BlitzRoundItem> {
            val raw = lessons.flatMap { it.practice.turns + it.review.turns }
            
            return raw.map { turn ->
                // Generate some distractors based on other turns if possible
                val distractors = raw.filter { it.id != turn.id }
                    .shuffled()
                    .take(2)
                    .map { it.modelExampleEn }
                
                // Fallback distractors if catalog is too small
                val finalDistractors = if (distractors.size < 2) {
                    listOf("I am not sure.", "Could you repeat that?")
                } else {
                    distractors
                }

                BlitzRoundItem(
                    id = "blitz_${turn.id}",
                    partnerRoleEs = turn.partnerRoleEs,
                    partnerLineEn = turn.partnerLineEn,
                    taskInstructionEs = turn.taskInstructionEs,
                    correctOptionEn = turn.modelExampleEn,
                    optionsEn = (listOf(turn.modelExampleEn) + finalDistractors).shuffled(),
                    turnForFreeEvaluation = turn,
                    explanationEs = turn.defaultSuccessExplanationEs
                )
            }.shuffled()
        }
    }
}
