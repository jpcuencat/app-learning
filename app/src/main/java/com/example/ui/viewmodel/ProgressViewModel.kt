package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.repository.HablaYaRepository
import com.example.domain.SpacedRepetitionScheduler
import com.example.domain.WeeklyStats
import com.example.domain.WeeklySummary
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** A concrete "can do" statement tied to a lesson (from its skill summary). */
data class CanDoItem(
    val lessonId: String,
    val levelBadge: String,
    val stopLabelEs: String,
    val skillEs: String,
    val achieved: Boolean
)

data class ProgressUiState(
    val weekly: WeeklySummary = WeeklySummary(0, 0, 0, 0, 0, List(7) { 0 }),
    val todayEpochDay: Long = SpacedRepetitionScheduler.currentEpochDay(),
    val achieved: List<CanDoItem> = emptyList(),
    val upcoming: List<CanDoItem> = emptyList(),
    val totalLessons: Int = 0
)

@HiltViewModel
class ProgressViewModel @Inject constructor(
    repository: HablaYaRepository
) : ViewModel() {

    private val today = SpacedRepetitionScheduler.currentEpochDay()

    val state: StateFlow<ProgressUiState> = combine(
        repository.activitySinceFlow(today - 6),
        repository.progressMapFlow,
        repository.catalogFlow
    ) { activity, progress, catalog ->
        val lessons = catalog?.lessons.orEmpty()
            .sortedWith(compareBy({ it.level.ordinal }, { it.isBossMission }))
        val items = lessons.map { lesson ->
            CanDoItem(
                lessonId = lesson.id,
                levelBadge = lesson.level.fullBadge,
                stopLabelEs = lesson.mapStopLabelEs,
                skillEs = lesson.practice.skillSummaryEs,
                achieved = (progress[lesson.id]?.practiceCompletedCount ?: 0) > 0
            )
        }
        ProgressUiState(
            weekly = WeeklyStats.summarize(activity, today),
            todayEpochDay = today,
            achieved = items.filter { it.achieved },
            upcoming = items.filterNot { it.achieved }.take(UPCOMING_COUNT),
            totalLessons = items.size
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProgressUiState())

    private companion object {
        const val UPCOMING_COUNT = 3
    }
}
