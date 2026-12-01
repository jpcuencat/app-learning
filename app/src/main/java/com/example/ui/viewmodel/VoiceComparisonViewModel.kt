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


data class VoiceComparisonState(
    val samples: List<BlindVoiceSample> = emptyList(),
    val playedVoiceIds: Set<String> = emptySet(),
    val selectedVoiceId: String? = null,
    val isRevealed: Boolean = false
)

/** Blind A/B/C voice comparison to pick the default lesson voice. */
@HiltViewModel
class VoiceComparisonViewModel @Inject constructor(
    private val repository: HablaYaRepository,
    private val voiceCoach: VoiceCoachController
) : ViewModel() {

    private val _voiceComparisonState = MutableStateFlow(createShuffledVoiceComparison(emptyList()))
    val voiceComparisonState: StateFlow<VoiceComparisonState> = _voiceComparisonState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.catalogFlow.collectLatest { catalog ->
                if (catalog != null && _voiceComparisonState.value.samples.isEmpty()) {
                    _voiceComparisonState.value = createShuffledVoiceComparison(catalog.voices)
                }
            }
        }
    }

    // --- Voice Comparison (Blind A / B / C) ---

    fun resetVoiceComparison() {
        voiceCoach.stop()
        val voices = repository.catalogFlow.value?.voices ?: emptyList()
        _voiceComparisonState.value = createShuffledVoiceComparison(voices)
    }

    fun playBlindVoiceSample(sample: BlindVoiceSample) {
        voiceCoach.speak(
            textEn = LessonCatalog.VOICE_COMPARISON_SAMPLE_EN,
            voiceProfile = sample.profile,
            slow = false,
            tag = "voice_${sample.profile.id}"
        )
        _voiceComparisonState.update { state ->
            state.copy(playedVoiceIds = state.playedVoiceIds + sample.profile.id)
        }
    }

    fun chooseFavoriteVoice(sample: BlindVoiceSample) {
        voiceCoach.stop()
        _voiceComparisonState.update { state ->
            state.copy(
                selectedVoiceId = sample.profile.id,
                isRevealed = true
            )
        }
        viewModelScope.launch {
            repository.setSelectedVoice(sample.profile.id, fromComparison = true)
        }
    }

    companion object {
        fun createShuffledVoiceComparison(
            profiles: List<VoiceProfile>
        ): VoiceComparisonState {
            val labels = listOf("Voz A", "Voz B", "Voz C")
            val shuffled = profiles.shuffled()
            val samples = shuffled.mapIndexed { idx, profile ->
                BlindVoiceSample(
                    blindLabel = labels.getOrElse(idx) { "Voz ${idx + 1}" },
                    profile = profile
                )
            }
            return VoiceComparisonState(samples = samples)
        }
    }
}
