package com.example.domain

/** What the streak means *today*, independent of when it was last written to storage. */
enum class StreakState {
    /** Never played, or the streak was broken (missed a full day). */
    NONE,
    /** Played yesterday but not yet today: the streak survives only if the user plays today. */
    AT_RISK,
    /** Already played today. */
    SECURED_TODAY
}

data class StreakStatus(val days: Int, val state: StreakState) {
    /** Short, explicit label for the HUD (replaces the cryptic "0d"). */
    val labelEs: String
        get() = when (state) {
            StreakState.NONE -> "Empieza hoy"
            StreakState.AT_RISK -> "$days ${dayWord(days)} · ¡juega hoy!"
            StreakState.SECURED_TODAY -> "$days ${dayWord(days)}"
        }

    val accessibilityEs: String
        get() = when (state) {
            StreakState.NONE -> "Sin racha activa. Practica hoy para empezar una."
            StreakState.AT_RISK -> "Racha de $days ${dayWord(days)} en riesgo. Practica hoy para mantenerla."
            StreakState.SECURED_TODAY -> "Racha de $days ${dayWord(days)}. Hoy ya practicaste."
        }

    private fun dayWord(n: Int) = if (n == 1) "día" else "días"
}

data class DailyGoalProgress(val earnedXp: Int, val goalXp: Int) {
    val fraction: Float get() = if (goalXp <= 0) 1f else (earnedXp.toFloat() / goalXp).coerceIn(0f, 1f)
    val isMet: Boolean get() = earnedXp >= goalXp
    val remainingXp: Int get() = (goalXp - earnedXp).coerceAtLeast(0)
}

object HabitTracker {
    val DAILY_GOAL_OPTIONS = listOf(30, 50, 100)
    const val DEFAULT_DAILY_GOAL_XP = 50

    /**
     * The stored streak is only updated when the user plays, so after skipped days it is stale.
     * Derive the effective value from the last play day instead of trusting the stored number.
     */
    fun streakStatus(storedStreak: Int, lastPlayEpochDay: Long, todayEpochDay: Long): StreakStatus =
        when {
            lastPlayEpochDay < 0 || storedStreak <= 0 -> StreakStatus(0, StreakState.NONE)
            lastPlayEpochDay == todayEpochDay -> StreakStatus(storedStreak, StreakState.SECURED_TODAY)
            lastPlayEpochDay == todayEpochDay - 1 -> StreakStatus(storedStreak, StreakState.AT_RISK)
            else -> StreakStatus(0, StreakState.NONE)
        }

    /** XP earned today; a value recorded on an earlier day counts as zero. */
    fun dailyGoal(dailyXp: Int, dailyXpEpochDay: Long, todayEpochDay: Long, goalXp: Int): DailyGoalProgress =
        DailyGoalProgress(
            earnedXp = if (dailyXpEpochDay == todayEpochDay) dailyXp.coerceAtLeast(0) else 0,
            goalXp = goalXp.coerceAtLeast(1)
        )

    /** New stored daily XP after earning [xpEarned] on [todayEpochDay]. */
    fun accumulateDailyXp(previousXp: Int, previousDay: Long, todayEpochDay: Long, xpEarned: Int): Int =
        (if (previousDay == todayEpochDay) previousXp else 0) + xpEarned.coerceAtLeast(0)

    /**
     * Learning-path gating: the first stop of a level is open; each next stop opens once the
     * previous one has been completed at least once.
     */
    fun unlockedIndices(completedFlags: List<Boolean>): Set<Int> {
        val open = mutableSetOf<Int>()
        for (i in completedFlags.indices) {
            if (i == 0 || completedFlags[i - 1]) open += i else break
        }
        return open
    }
}
