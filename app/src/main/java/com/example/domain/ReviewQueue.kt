package com.example.domain

import com.example.model.ConversationTurn
import com.example.model.Lesson
import com.example.model.LessonProgressSummary
import com.example.model.PocketPhraseCard

/** A phrase the learner got wrong in a lesson, kept for targeted practice. */
data class MistakeEntry(
    val turnId: String,
    val lessonId: String,
    val taskEs: String,
    val partnerLineEn: String,
    val userAnswerEn: String,
    val correctEn: String,
    val updatedAtMillis: Long,
    val timesCorrect: Int
)

enum class ReviewSource(val labelEs: String) {
    MISTAKE("Tu error reciente"),
    DUE_LESSON("Repaso programado"),
    POCKET_CARD("Frase de bolsillo")
}

data class ReviewItem(
    val id: String,
    val source: ReviewSource,
    /** What to say, in Spanish. */
    val promptEs: String,
    /** Optional English line the learner is answering to. */
    val contextEn: String?,
    val targetEn: String,
    /** When present, evaluation uses the lesson's flexible criteria instead of word coverage. */
    val turn: ConversationTurn? = null,
    val mistakeTurnId: String? = null
)

object ReviewQueue {
    const val DEFAULT_SIZE = 6
    const val MAX_MISTAKES = 3

    /**
     * Daily mix, in priority order: recent mistakes, turns from lessons whose spaced-review
     * date has arrived, then unlocked pocket phrases. Deduplicated by target phrase and
     * shuffled deterministically per day so the queue is stable within a day.
     */
    fun build(
        lessons: List<Lesson>,
        progress: Map<String, LessonProgressSummary>,
        cards: List<PocketPhraseCard>,
        unlockedCardIds: Set<String>,
        mistakes: List<MistakeEntry>,
        todayEpochDay: Long,
        size: Int = DEFAULT_SIZE,
        onlyMistakes: Boolean = false
    ): List<ReviewItem> {
        val rnd = kotlin.random.Random(todayEpochDay)
        val seen = mutableSetOf<String>()
        val out = mutableListOf<ReviewItem>()
        fun add(item: ReviewItem) {
            val key = WordDiff.normalize(item.targetEn.replace(" ", "_"))
            if (out.size < size && seen.add(key)) out += item
        }

        val turnsById = lessons.flatMap { l -> (l.practice.turns + l.review.turns) }.associateBy { it.id }
        mistakes
            .sortedWith(compareBy<MistakeEntry> { it.timesCorrect }.thenByDescending { it.updatedAtMillis })
            .take(if (onlyMistakes) size else MAX_MISTAKES)
            .forEach { m ->
                add(
                    ReviewItem(
                        id = "mistake_${m.turnId}",
                        source = ReviewSource.MISTAKE,
                        promptEs = m.taskEs,
                        contextEn = m.partnerLineEn,
                        targetEn = m.correctEn,
                        turn = turnsById[m.turnId],
                        mistakeTurnId = m.turnId
                    )
                )
            }
        if (onlyMistakes) return out

        lessons
            .filter { lesson ->
                val p = progress[lesson.id]
                p != null && (p.practiceCompletedCount + p.reviewCompletedCount) > 0 &&
                    SpacedRepetitionScheduler.isReviewDue(p.nextReviewEpochDay, todayEpochDay)
            }
            .flatMap { it.practice.turns }
            .shuffled(rnd)
            .forEach { turn ->
                add(
                    ReviewItem(
                        id = "turn_${turn.id}",
                        source = ReviewSource.DUE_LESSON,
                        promptEs = turn.taskInstructionEs,
                        contextEn = turn.partnerLineEn,
                        targetEn = turn.modelExampleEn,
                        turn = turn
                    )
                )
            }

        cards.filter { it.id in unlockedCardIds }
            .shuffled(rnd)
            .forEach { card ->
                add(
                    ReviewItem(
                        id = "card_${card.id}",
                        source = ReviewSource.POCKET_CARD,
                        promptEs = "Di en inglés: «${card.meaningEs}»",
                        contextEn = null,
                        targetEn = card.phraseEn
                    )
                )
            }
        return out
    }

    /** Minimum share of the reference words for a phrase without lesson criteria to count. */
    const val COVERAGE_TO_PASS = 0.75f
}

/** One day of learning activity (persisted per epoch day). */
data class DailyActivity(
    val epochDay: Long,
    val phrasesSaid: Int,
    val spokenPhrases: Int,
    val speakingMillis: Long,
    val xp: Int
)

data class WeeklySummary(
    val phrasesSaid: Int,
    val spokenPhrases: Int,
    val speakingMinutes: Int,
    val xp: Int,
    val activeDays: Int,
    /** Last 7 days, oldest first, XP per day (for a mini bar chart). */
    val xpByDay: List<Int>
)

object WeeklyStats {
    fun summarize(days: List<DailyActivity>, todayEpochDay: Long): WeeklySummary {
        val window = (todayEpochDay - 6)..todayEpochDay
        val inWindow = days.filter { it.epochDay in window }
        val byDay = inWindow.associateBy { it.epochDay }
        return WeeklySummary(
            phrasesSaid = inWindow.sumOf { it.phrasesSaid },
            spokenPhrases = inWindow.sumOf { it.spokenPhrases },
            speakingMinutes = ((inWindow.sumOf { it.speakingMillis } + 30_000) / 60_000).toInt(),
            xp = inWindow.sumOf { it.xp },
            activeDays = inWindow.count { it.phrasesSaid > 0 || it.xp > 0 },
            xpByDay = window.map { byDay[it]?.xp ?: 0 }
        )
    }
}
