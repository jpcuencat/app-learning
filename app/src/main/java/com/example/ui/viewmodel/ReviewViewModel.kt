package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ConnectivityMonitor
import com.example.data.LessonCatalog
import com.example.data.local.UserPreferences
import com.example.data.repository.HablaYaRepository
import com.example.domain.LocalTurnEvaluator
import com.example.domain.MistakeEntry
import com.example.domain.ReviewItem
import com.example.domain.ReviewQueue
import com.example.domain.SpacedRepetitionScheduler
import com.example.domain.WordDiff
import com.example.model.EvaluationOutcome
import com.example.model.InputMode
import com.example.speech.DictationController
import com.example.speech.VoiceCoachController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ReviewAnswerResult(val correct: Boolean, val saidEn: String, val targetEn: String)

data class ReviewSessionState(
    val items: List<ReviewItem>,
    val onlyMistakes: Boolean,
    val index: Int = 0,
    val input: String = "",
    val inputMode: InputMode = InputMode.SPEAK,
    val result: ReviewAnswerResult? = null,
    val correctCount: Int = 0,
    val finished: Boolean = false,
    val xpEarned: Int = 0
) {
    val current: ReviewItem? get() = items.getOrNull(index)
    val isLast: Boolean get() = index >= items.lastIndex
}

/** "Repaso de hoy" (daily mixed review) and practice from the mistakes notebook. */
@HiltViewModel
class ReviewViewModel @Inject constructor(
    private val repository: HablaYaRepository,
    private val voiceCoach: VoiceCoachController,
    private val dictationController: DictationController,
    private val connectivity: ConnectivityMonitor
) : ViewModel() {

    private val preferences: StateFlow<UserPreferences> = repository.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, UserPreferences())

    val mistakes: StateFlow<List<MistakeEntry>> = repository.mistakesFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Today's queue, rebuilt whenever progress, unlocked cards or mistakes change. */
    val dailyQueue: StateFlow<List<ReviewItem>> = combine(
        repository.catalogFlow,
        repository.progressMapFlow,
        repository.preferencesFlow,
        repository.mistakesFlow
    ) { catalog, progress, prefs, mistakes ->
        ReviewQueue.build(
            lessons = catalog?.lessons.orEmpty(),
            progress = progress,
            cards = catalog?.phrases ?: LessonCatalog.initialPocketPhraseCards,
            unlockedCardIds = prefs.unlockedPhraseIds,
            mistakes = mistakes,
            todayEpochDay = SpacedRepetitionScheduler.currentEpochDay()
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _session = MutableStateFlow<ReviewSessionState?>(null)
    val session: StateFlow<ReviewSessionState?> = _session.asStateFlow()

    init {
        viewModelScope.launch {
            dictationController.state.collectLatest { d ->
                if (d.finalTranscript.isNotBlank()) {
                    _session.update { s ->
                        if (s != null && s.inputMode == InputMode.SPEAK && s.result == null) s.copy(input = d.finalTranscript) else s
                    }
                }
            }
        }
    }

    fun start(onlyMistakes: Boolean) {
        val items = if (onlyMistakes) {
            val catalog = repository.catalogFlow.value
            ReviewQueue.build(
                lessons = catalog?.lessons.orEmpty(),
                progress = emptyMap(),
                cards = emptyList(),
                unlockedCardIds = emptySet(),
                mistakes = mistakes.value,
                todayEpochDay = SpacedRepetitionScheduler.currentEpochDay(),
                size = mistakes.value.size.coerceAtMost(10),
                onlyMistakes = true
            )
        } else {
            dailyQueue.value
        }
        if (items.isEmpty()) return
        _session.value = ReviewSessionState(items = items, onlyMistakes = onlyMistakes)
        playContext()
    }

    fun switchInputMode(mode: InputMode) {
        dictationController.stopListening()
        _session.update { it?.copy(inputMode = mode) }
    }

    fun updateInput(text: String) = _session.update { it?.copy(input = text) }

    fun startDictation() {
        voiceCoach.stop()
        dictationController.clearTranscript()
        dictationController.startListening(preferOffline = !connectivity.isOnlineNow())
    }

    fun stopDictation() = dictationController.stopListening()

    fun isInlineSpeechSupported(): Boolean = dictationController.isInlineRecognitionSupported()

    fun playContext() {
        val line = _session.value?.current?.contextEn ?: return
        voiceCoach.speak(line, repository.voiceProfile(preferences.value.selectedVoiceId), slow = false, tag = "review_context")
    }

    fun playTarget(slow: Boolean = false) {
        val target = _session.value?.current?.targetEn ?: return
        voiceCoach.speak(target, repository.voiceProfile(preferences.value.selectedVoiceId), slow = slow, tag = "review_target")
    }

    fun playChunk(chunk: String) =
        voiceCoach.speak(chunk, repository.voiceProfile(preferences.value.selectedVoiceId), slow = true, tag = "review_chunk")

    fun check() {
        val s = _session.value ?: return
        val item = s.current ?: return
        val said = s.input.trim()
        if (said.isBlank() || s.result != null) return
        dictationController.stopListening()
        // Lesson phrases accept natural variations via their criteria; plain phrases need
        // most of the reference words.
        val passedByCriteria = item.turn?.let { LocalTurnEvaluator.evaluate(it, said).outcome == EvaluationOutcome.PASSED } == true
        val correct = passedByCriteria || WordDiff.coverage(said, item.targetEn) >= ReviewQueue.COVERAGE_TO_PASS
        _session.value = s.copy(
            result = ReviewAnswerResult(correct, said, item.targetEn),
            correctCount = s.correctCount + if (correct) 1 else 0
        )
        viewModelScope.launch {
            repository.recordPhraseAttempt(spoken = s.inputMode == InputMode.SPEAK)
            item.mistakeTurnId?.let { repository.recordMistakePractice(it, correct) }
        }
    }

    fun next() {
        val s = _session.value ?: return
        dictationController.clearTranscript()
        if (s.isLast) {
            val xp = (s.correctCount * XP_PER_CORRECT).coerceAtLeast(if (s.correctCount > 0) XP_PER_CORRECT else 0)
            _session.value = s.copy(finished = true, xpEarned = xp)
            if (xp > 0) viewModelScope.launch { repository.recordReviewCompletion(xp) }
        } else {
            _session.value = s.copy(index = s.index + 1, input = "", result = null)
            playContext()
        }
    }

    fun close() {
        voiceCoach.stop()
        dictationController.stopListening()
        _session.value = null
    }

    fun deleteMistake(turnId: String) {
        viewModelScope.launch { repository.deleteMistake(turnId) }
    }

    fun playPhrase(phraseEn: String) =
        voiceCoach.speak(phraseEn, repository.voiceProfile(preferences.value.selectedVoiceId), slow = false, tag = "notebook_phrase")

    private companion object {
        const val XP_PER_CORRECT = 5
    }
}
