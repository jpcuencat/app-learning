package com.example

import com.example.data.LessonCatalog
import com.example.domain.DailyActivity
import com.example.domain.HintLadder
import com.example.domain.MistakeEntry
import com.example.domain.ReviewQueue
import com.example.domain.ReviewSource
import com.example.domain.WeeklyStats
import com.example.domain.WordDiff
import com.example.domain.WordStatus
import com.example.model.LessonProgressSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LearningFeaturesTest {

    // --- WordDiff
    @Test
    fun `exact phrase is all matches ignoring case and punctuation`() {
        val diff = WordDiff.align("excuse me where is the pharmacy", "Excuse me, where is the pharmacy?")
        assertTrue(diff.all { it.status == WordStatus.MATCH })
        assertEquals(1f, WordDiff.coverage("excuse me where is the pharmacy", "Excuse me, where is the pharmacy?"))
    }

    @Test
    fun `missing and extra words are detected in order`() {
        val diff = WordDiff.align("where is a pharmacy", "Excuse me, where is the pharmacy?")
        assertEquals(
            listOf(
                "Excuse" to WordStatus.MISSING, "me," to WordStatus.MISSING,
                "where" to WordStatus.MATCH, "is" to WordStatus.MATCH,
                "a" to WordStatus.EXTRA, "the" to WordStatus.MISSING,
                "pharmacy?" to WordStatus.MATCH
            ),
            diff.map { it.text to it.status }
        )
        assertEquals(listOf("Excuse me,", "the"), WordDiff.missingChunks("where is a pharmacy", "Excuse me, where is the pharmacy?"))
    }

    @Test
    fun `coverage counts only reference words`() {
        assertEquals(0.5f, WordDiff.coverage("could I", "Could I have tea"), 0.001f)
        assertEquals(0f, WordDiff.coverage("", "Could I have tea"), 0.001f)
    }

    // --- HintLadder
    private val turn = LessonCatalog.findLesson("ask_directions")!!.practice.turns.first()

    @Test
    fun `opening hint reveals about half the model phrase`() {
        // "Excuse me, where is the pharmacy?" -> 6 words -> first 3
        assertEquals("Excuse me, where …", HintLadder.openingHint(turn))
    }

    @Test
    fun `stars reflect mistakes and deepest hint used`() {
        assertEquals(3, HintLadder.stars(mistakes = 0, maxHintLevel = 1))
        assertEquals(2, HintLadder.stars(mistakes = 0, maxHintLevel = 2))
        assertEquals(2, HintLadder.stars(mistakes = 1, maxHintLevel = 0))
        assertEquals(1, HintLadder.stars(mistakes = 0, maxHintLevel = 3))
        assertEquals(1, HintLadder.stars(mistakes = 2, maxHintLevel = 0))
        assertEquals(listOf(0, 0, 5, 10), (0..3).map { HintLadder.xpPenalty(it) })
    }

    // --- ReviewQueue
    private val today = 20_500L
    private val lessons = LessonCatalog.initialLessons

    @Test
    fun `queue puts mistakes first then due lessons then cards`() {
        val lesson = lessons.first()
        val progress = mapOf(
            lesson.id to LessonProgressSummary(
                lessonId = lesson.id, practiceTurnIndex = 0, practiceCompletedCount = 1,
                reviewTurnIndex = 0, reviewCompletedCount = 0, starsEarned = 2, bestXp = 50,
                nextReviewEpochDay = today, lastUpdatedMillis = 0
            )
        )
        val mistake = MistakeEntry(
            turnId = "x1", lessonId = "l", taskEs = "Pide agua", partnerLineEn = "Hi!",
            userAnswerEn = "water", correctEn = "Could I have some water, please?",
            updatedAtMillis = 1, timesCorrect = 0
        )
        val queue = ReviewQueue.build(
            lessons = lessons, progress = progress,
            cards = LessonCatalog.initialPocketPhraseCards,
            unlockedCardIds = LessonCatalog.initialPocketPhraseCards.map { it.id }.toSet(),
            mistakes = listOf(mistake), todayEpochDay = today
        )
        assertEquals(ReviewQueue.DEFAULT_SIZE, queue.size)
        assertEquals(ReviewSource.MISTAKE, queue.first().source)
        val firstNonDue = queue.indexOfFirst { it.source == ReviewSource.POCKET_CARD }
        assertTrue(queue.take(firstNonDue).drop(1).all { it.source == ReviewSource.DUE_LESSON })
        assertEquals(queue.size, queue.map { it.targetEn.lowercase() }.toSet().size)
    }

    @Test
    fun `queue is empty with nothing due, no cards and no mistakes`() {
        val queue = ReviewQueue.build(lessons, emptyMap(), LessonCatalog.initialPocketPhraseCards, emptySet(), emptyList(), today)
        assertTrue(queue.isEmpty())
    }

    // --- WeeklyStats
    @Test
    fun `weekly summary only counts the last seven days`() {
        val days = listOf(
            DailyActivity(today, 10, 6, 125_000, 80),
            DailyActivity(today - 3, 4, 4, 60_000, 30),
            DailyActivity(today - 9, 99, 99, 9_999_999, 999)
        )
        val s = WeeklyStats.summarize(days, today)
        assertEquals(14, s.phrasesSaid)
        assertEquals(10, s.spokenPhrases)
        assertEquals(3, s.speakingMinutes)
        assertEquals(110, s.xp)
        assertEquals(2, s.activeDays)
        assertEquals(listOf(0, 0, 0, 30, 0, 0, 80), s.xpByDay)
    }
}
