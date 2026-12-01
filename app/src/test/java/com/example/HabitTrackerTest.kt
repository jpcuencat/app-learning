package com.example

import com.example.domain.HabitTracker
import com.example.domain.StreakState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HabitTrackerTest {

    private val today = 20_500L

    @Test
    fun `streak is secured when played today`() {
        val s = HabitTracker.streakStatus(storedStreak = 4, lastPlayEpochDay = today, todayEpochDay = today)
        assertEquals(StreakState.SECURED_TODAY, s.state)
        assertEquals(4, s.days)
        assertEquals("4 días", s.labelEs)
    }

    @Test
    fun `streak is at risk when last played yesterday`() {
        val s = HabitTracker.streakStatus(storedStreak = 1, lastPlayEpochDay = today - 1, todayEpochDay = today)
        assertEquals(StreakState.AT_RISK, s.state)
        assertEquals("1 día · ¡juega hoy!", s.labelEs)
    }

    @Test
    fun `stale stored streak is shown as broken after a missed day`() {
        val s = HabitTracker.streakStatus(storedStreak = 9, lastPlayEpochDay = today - 2, todayEpochDay = today)
        assertEquals(StreakState.NONE, s.state)
        assertEquals(0, s.days)
        assertEquals("Empieza hoy", s.labelEs)
    }

    @Test
    fun `never played has no streak`() {
        assertEquals(StreakState.NONE, HabitTracker.streakStatus(0, -1L, today).state)
    }

    @Test
    fun `daily goal ignores xp recorded on a previous day`() {
        val g = HabitTracker.dailyGoal(dailyXp = 80, dailyXpEpochDay = today - 1, todayEpochDay = today, goalXp = 50)
        assertEquals(0, g.earnedXp)
        assertFalse(g.isMet)
        assertEquals(50, g.remainingXp)
    }

    @Test
    fun `daily goal fraction is clamped and met`() {
        val g = HabitTracker.dailyGoal(dailyXp = 75, dailyXpEpochDay = today, todayEpochDay = today, goalXp = 50)
        assertTrue(g.isMet)
        assertEquals(1f, g.fraction)
    }

    @Test
    fun `daily xp accumulates within a day and resets on a new day`() {
        assertEquals(70, HabitTracker.accumulateDailyXp(40, today, today, 30))
        assertEquals(30, HabitTracker.accumulateDailyXp(40, today - 1, today, 30))
    }

    @Test
    fun `path unlocks sequentially`() {
        assertEquals(setOf(0), HabitTracker.unlockedIndices(listOf(false, false, false)))
        assertEquals(setOf(0, 1, 2), HabitTracker.unlockedIndices(listOf(true, true, false, false)))
        // A later completion does not open stops past the first gap.
        assertEquals(setOf(0, 1), HabitTracker.unlockedIndices(listOf(true, false, true, false)))
    }
}
