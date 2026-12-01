package com.example.data.repository

import com.example.data.LessonCatalog
import com.example.data.local.LessonProgressDao
import com.example.data.local.LessonProgressEntity
import com.example.data.local.UserPreferences
import com.example.data.local.UserPreferencesStore
import com.example.domain.SpacedRepetitionScheduler
import com.example.model.Lesson
import com.example.model.LessonProgressSummary
import com.example.model.PocketPhraseCard
import com.example.model.SessionMode
import com.example.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

interface RemoteSyncPort {
    val isRemoteConnected: Boolean

    /** Sends a progress snapshot. Returns true only when the server acknowledged it. */
    suspend fun pushProgress(progress: LessonProgressSummary): Boolean
    suspend fun getCatalog(): com.example.data.remote.CatalogResponse?
}

class LocalFirstSyncPort : RemoteSyncPort {
    override val isRemoteConnected: Boolean = false
    // Nothing to sync against: report failure so rows stay pending until a real port exists.
    override suspend fun pushProgress(progress: LessonProgressSummary): Boolean = false
    override suspend fun getCatalog(): com.example.data.remote.CatalogResponse? = null
}

data class CompletionResult(
    val lesson: Lesson,
    val mode: SessionMode,
    val skillPracticedEs: String,
    val nextReviewEpochDay: Long,
    val nextReviewLabelEs: String,
    val totalCompletions: Int,
    val starsEarned: Int,
    val xpEarned: Int,
    val maxCombo: Int,
    val unlockedPhraseCard: PocketPhraseCard?
)

class HablaYaRepository(
    private val progressDao: LessonProgressDao,
    private val preferencesStore: UserPreferencesStore,
    private val remoteSyncPort: RemoteSyncPort = LocalFirstSyncPort(),
    private val mistakeDao: com.example.data.local.MistakeDao,
    private val activityDao: com.example.data.local.ActivityDao
) {
    /** Serializes read-modify-write cycles on lesson progress (e.g. rapid double taps). */
    private val progressMutex = Mutex()

    /** Prevents overlapping flushes from sending the same pending rows twice. */
    private val syncMutex = Mutex()

    val catalogFlow = kotlinx.coroutines.flow.MutableStateFlow<com.example.data.remote.CatalogResponse?>(
        com.example.data.remote.CatalogResponse(
            lessons = com.example.data.LessonCatalog.initialLessons,
            voices = com.example.data.LessonCatalog.initialVoiceProfiles,
            phrases = com.example.data.LessonCatalog.initialPocketPhraseCards
        )
    )

    /**
     * Uses the server catalog when available; otherwise keeps the bundled one. The app never
     * writes the catalog: the backend seeds itself from backend/seed/catalog.json.
     */
    suspend fun refreshCatalog() {
        val remoteCatalog = remoteSyncPort.getCatalog()
        if (remoteCatalog != null && remoteCatalog.lessons.isNotEmpty()) {
            catalogFlow.value = remoteCatalog
        }
    }

    val preferencesFlow: Flow<UserPreferences> = preferencesStore.preferencesFlow

    /** Voice for [voiceId] from the active catalog, falling back to the first available one. */
    fun voiceProfile(voiceId: String): com.example.model.VoiceProfile {
        val profiles = catalogFlow.value?.voices.orEmpty()
        return profiles.find { it.id == voiceId }
            ?: profiles.firstOrNull()
            ?: LessonCatalog.initialVoiceProfiles.first()
    }

    val progressMapFlow: Flow<Map<String, LessonProgressSummary>> =
        progressDao.observeAllProgress().map { entities ->
            entities.associate { it.lessonId to it.toDomain() }
        }

    val pendingSyncCountFlow: Flow<Int> = progressDao.observePendingSyncCount()

    // --- Mistakes notebook -------------------------------------------------------------

    val mistakesFlow: Flow<List<com.example.domain.MistakeEntry>> =
        mistakeDao.observeAll().map { rows -> rows.map { it.toDomain() } }

    /** Saves (or refreshes) a phrase the learner missed, with the corrected version. */
    suspend fun recordMistake(
        turn: com.example.model.ConversationTurn,
        lessonId: String,
        userAnswerEn: String,
        correctEn: String
    ) {
        val now = System.currentTimeMillis()
        val existing = mistakeDao.get(turn.id)
        mistakeDao.upsert(
            com.example.data.local.MistakeEntity(
                turnId = turn.id,
                lessonId = lessonId,
                taskEs = turn.taskInstructionEs,
                partnerLineEn = turn.partnerLineEn,
                userAnswerEn = userAnswerEn,
                correctEn = correctEn,
                createdAtMillis = existing?.createdAtMillis ?: now,
                updatedAtMillis = now,
                timesWrong = (existing?.timesWrong ?: 0) + 1,
                timesCorrect = 0
            )
        )
    }

    /** A mistake leaves the notebook after being answered correctly twice in a row. */
    suspend fun recordMistakePractice(turnId: String, correct: Boolean) {
        val existing = mistakeDao.get(turnId) ?: return
        if (correct) {
            val streak = existing.timesCorrect + 1
            if (streak >= MISTAKE_MASTERY_STREAK) mistakeDao.delete(turnId)
            else mistakeDao.upsert(existing.copy(timesCorrect = streak, updatedAtMillis = System.currentTimeMillis()))
        } else {
            mistakeDao.upsert(
                existing.copy(
                    timesWrong = existing.timesWrong + 1,
                    timesCorrect = 0,
                    updatedAtMillis = System.currentTimeMillis()
                )
            )
        }
    }

    suspend fun deleteMistake(turnId: String) = mistakeDao.delete(turnId)

    // --- Daily activity (weekly summary) ----------------------------------------------

    fun activitySinceFlow(fromEpochDay: Long): Flow<List<com.example.domain.DailyActivity>> =
        activityDao.observeSince(fromEpochDay).map { rows -> rows.map { it.toDomain() } }

    suspend fun recordPhraseAttempt(spoken: Boolean, todayEpochDay: Long = SpacedRepetitionScheduler.currentEpochDay()) =
        activityDao.add(todayEpochDay, phrases = 1, spoken = if (spoken) 1 else 0, speakingMillis = 0, xp = 0)

    suspend fun recordSpeakingTime(millis: Long, todayEpochDay: Long = SpacedRepetitionScheduler.currentEpochDay()) {
        if (millis > 0) activityDao.add(todayEpochDay, phrases = 0, spoken = 0, speakingMillis = millis, xp = 0)
    }

    /** XP from the daily review counts for the daily goal and streak like any other session. */
    suspend fun recordReviewCompletion(xpEarned: Int, todayEpochDay: Long = SpacedRepetitionScheduler.currentEpochDay()) {
        preferencesStore.recordGameRewards(xpEarned = xpEarned, todayEpochDay = todayEpochDay)
        activityDao.add(todayEpochDay, phrases = 0, spoken = 0, speakingMillis = 0, xp = xpEarned)
    }

    suspend fun saveTurnProgress(
        lessonId: String,
        mode: SessionMode,
        nextTurnIndex: Int
    ) = progressMutex.withLock {
        val current = progressDao.getProgressById(lessonId) ?: LessonProgressEntity(lessonId = lessonId)
        val updated = when (mode) {
            SessionMode.PRACTICE -> current.copy(
                practiceTurnIndex = nextTurnIndex,
                lastUpdatedMillis = System.currentTimeMillis(),
                pendingRemoteSync = true
            )
            SessionMode.REVIEW -> current.copy(
                reviewTurnIndex = nextTurnIndex,
                lastUpdatedMillis = System.currentTimeMillis(),
                pendingRemoteSync = true
            )
        }
        progressDao.upsertProgress(updated)
    }

    /**
     * Pushes every row still marked as pending to the remote port. Rows are only marked as
     * synced after the server acknowledges them, so failed attempts are retried on the next
     * flush (app start, network regained, or after the next local change).
     *
     * @return number of rows confirmed by the server in this flush.
     */
    suspend fun flushPendingSync(): Int = syncMutex.withLock {
        var confirmed = 0
        for (entity in progressDao.getPendingProgress()) {
            if (remoteSyncPort.pushProgress(entity.toDomain())) {
                progressDao.markSynced(entity.lessonId, entity.lastUpdatedMillis)
                confirmed++
            } else {
                // Server unreachable or rejecting: stop early and retry later.
                break
            }
        }
        confirmed
    }

    suspend fun completeSession(
        lessonId: String,
        mode: SessionMode,
        xpEarned: Int,
        starsEarned: Int,
        maxCombo: Int,
        todayEpochDay: Long = SpacedRepetitionScheduler.currentEpochDay(),
        fallbackLesson: Lesson? = null
    ): CompletionResult = progressMutex.withLock {
        // The catalog may have been replaced by a remote one mid-session; fall back to the
        // lesson the session started with instead of crashing.
        val lesson = catalogFlow.value?.lessons?.find { it.id == lessonId }
            ?: fallbackLesson
            ?: error("Lesson not found: $lessonId")
        val current = progressDao.getProgressById(lessonId) ?: LessonProgressEntity(lessonId = lessonId)

        val clampedStars = starsEarned.coerceIn(1, 3)
        val updated = when (mode) {
            SessionMode.PRACTICE -> {
                val nextReview = SpacedRepetitionScheduler.computeNextReviewEpochDay(
                    completedReviewsCount = current.reviewCompletedCount,
                    todayEpochDay = todayEpochDay
                )
                current.copy(
                    practiceTurnIndex = 0,
                    practiceCompletedCount = current.practiceCompletedCount + 1,
                    starsEarned = maxOf(current.starsEarned, clampedStars),
                    bestXp = maxOf(current.bestXp, xpEarned),
                    nextReviewEpochDay = nextReview,
                    lastUpdatedMillis = System.currentTimeMillis(),
                    pendingRemoteSync = true
                )
            }
            SessionMode.REVIEW -> {
                val newReviewCount = current.reviewCompletedCount + 1
                val nextReview = SpacedRepetitionScheduler.computeNextReviewEpochDay(
                    completedReviewsCount = newReviewCount,
                    todayEpochDay = todayEpochDay
                )
                current.copy(
                    reviewTurnIndex = 0,
                    reviewCompletedCount = newReviewCount,
                    starsEarned = maxOf(current.starsEarned, clampedStars),
                    bestXp = maxOf(current.bestXp, xpEarned),
                    nextReviewEpochDay = nextReview,
                    lastUpdatedMillis = System.currentTimeMillis(),
                    pendingRemoteSync = true
                )
            }
        }

        progressDao.upsertProgress(updated)

        val card = catalogFlow.value?.phrases?.firstOrNull { it.lessonId == lessonId }
        preferencesStore.recordGameRewards(
            xpEarned = xpEarned,
            todayEpochDay = todayEpochDay,
            unlockedCardId = card?.id
        )
        activityDao.add(todayEpochDay, phrases = 0, spoken = 0, speakingMillis = 0, xp = xpEarned)

        val variant = if (mode == SessionMode.PRACTICE) lesson.practice else lesson.review
        val nextDay = updated.nextReviewEpochDay ?: (todayEpochDay + 1L)
        CompletionResult(
            lesson = lesson,
            mode = mode,
            skillPracticedEs = variant.skillSummaryEs,
            nextReviewEpochDay = nextDay,
            nextReviewLabelEs = SpacedRepetitionScheduler.formatSuggestedReviewLabelEs(
                nextReviewEpochDay = nextDay,
                todayEpochDay = todayEpochDay
            ),
            totalCompletions = updated.practiceCompletedCount + updated.reviewCompletedCount,
            starsEarned = clampedStars,
            xpEarned = xpEarned,
            maxCombo = maxCombo,
            unlockedPhraseCard = card
        )
    }

    suspend fun recordBlitzCompletion(
        score: Int,
        xpEarned: Int,
        todayEpochDay: Long = SpacedRepetitionScheduler.currentEpochDay()
    ) {
        preferencesStore.recordGameRewards(
            xpEarned = xpEarned,
            todayEpochDay = todayEpochDay,
            blitzScore = score
        )
        activityDao.add(todayEpochDay, phrases = 0, spoken = 0, speakingMillis = 0, xp = xpEarned)
    }

    suspend fun clearAllProgress() {
        progressDao.clearAll()
        mistakeDao.clearAll()
        activityDao.clearAll()
        preferencesStore.resetGameStats()
    }

    private companion object {
        const val MISTAKE_MASTERY_STREAK = 2
    }

    suspend fun setThemeMode(mode: ThemeMode) = preferencesStore.setThemeMode(mode)

    suspend fun setSelectedVoice(voiceId: String, fromComparison: Boolean = false) =
        preferencesStore.setSelectedVoice(voiceId, fromComparison)

    suspend fun setBiometricLockEnabled(enabled: Boolean) =
        preferencesStore.setBiometricLockEnabled(enabled)

    suspend fun setRemindersEnabled(enabled: Boolean) =
        preferencesStore.setRemindersEnabled(enabled)

    suspend fun setReminderHour(hour: Int) =
        preferencesStore.setReminderHour(hour)

    suspend fun completeOnboarding(dailyGoalXp: Int) =
        preferencesStore.completeOnboarding(dailyGoalXp)

    suspend fun setDailyGoalXp(goalXp: Int) =
        preferencesStore.setDailyGoalXp(goalXp)
}
