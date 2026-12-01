package com.example

import androidx.test.core.app.ApplicationProvider
import com.example.data.local.LessonProgressDao
import com.example.data.local.UserPreferencesStore
import com.example.data.remote.CatalogResponse
import com.example.data.repository.HablaYaRepository
import com.example.data.repository.RemoteSyncPort
import com.example.model.LessonProgressSummary
import com.example.data.local.LessonProgressEntity
import com.example.model.SessionMode
import com.example.domain.SpacedRepetitionScheduler
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private class InMemoryLessonProgressDao : LessonProgressDao {
    private val store = MutableStateFlow<Map<String, LessonProgressEntity>>(emptyMap())

    override fun observeAllProgress(): Flow<List<LessonProgressEntity>> =
        store.map { it.values.toList() }

    override suspend fun getProgressById(lessonId: String): LessonProgressEntity? =
        store.value[lessonId]

    override suspend fun upsertProgress(entity: LessonProgressEntity) {
        store.value = store.value + (entity.lessonId to entity)
    }

    override suspend fun clearAll() {
        store.value = emptyMap()
    }

    override fun observePendingSyncCount(): Flow<Int> =
        store.map { map -> map.values.count { it.pendingRemoteSync } }

    override suspend fun getPendingProgress(): List<LessonProgressEntity> =
        store.value.values.filter { it.pendingRemoteSync }

    override suspend fun markSynced(lessonId: String, syncedVersion: Long) {
        val current = store.value[lessonId] ?: return
        if (current.lastUpdatedMillis == syncedVersion) {
            store.value = store.value + (lessonId to current.copy(pendingRemoteSync = false))
        }
    }
}

private class InMemoryMistakeDao : com.example.data.local.MistakeDao {
    private val store = MutableStateFlow<Map<String, com.example.data.local.MistakeEntity>>(emptyMap())
    override fun observeAll() = store.map { it.values.sortedByDescending { m -> m.updatedAtMillis } }
    override suspend fun get(turnId: String) = store.value[turnId]
    override suspend fun upsert(entity: com.example.data.local.MistakeEntity) { store.value = store.value + (entity.turnId to entity) }
    override suspend fun delete(turnId: String) { store.value = store.value - turnId }
    override suspend fun clearAll() { store.value = emptyMap() }
}

private class InMemoryActivityDao : com.example.data.local.ActivityDao {
    private val store = MutableStateFlow<Map<Long, com.example.data.local.DailyActivityEntity>>(emptyMap())
    override fun observeSince(fromEpochDay: Long) = store.map { m -> m.values.filter { it.epochDay >= fromEpochDay }.sortedBy { it.epochDay } }
    override suspend fun get(epochDay: Long) = store.value[epochDay]
    override suspend fun upsert(entity: com.example.data.local.DailyActivityEntity) { store.value = store.value + (entity.epochDay to entity) }
    override suspend fun clearAll() { store.value = emptyMap() }
}

/** Remote port whose availability can be toggled; records every snapshot it accepts. */
private class FakeSyncPort(var online: Boolean) : RemoteSyncPort {
    val accepted = mutableListOf<LessonProgressSummary>()
    var beforeRespond: suspend () -> Unit = {}
    override val isRemoteConnected: Boolean get() = online
    override suspend fun pushProgress(progress: LessonProgressSummary): Boolean {
        beforeRespond()
        if (online) accepted += progress
        return online
    }
    override suspend fun getCatalog(): CatalogResponse? = null
}

@RunWith(RobolectricTestRunner::class)
class ExampleRobolectricTest {

    private fun repository(dao: LessonProgressDao, port: RemoteSyncPort) = HablaYaRepository(
        progressDao = dao,
        preferencesStore = UserPreferencesStore(ApplicationProvider.getApplicationContext()),
        remoteSyncPort = port,
        mistakeDao = InMemoryMistakeDao(),
        activityDao = InMemoryActivityDao()
    )

    @Test
    fun `mistake leaves the notebook after two correct answers in a row`() = runTest {
        val mistakes = InMemoryMistakeDao()
        val repo = HablaYaRepository(
            progressDao = InMemoryLessonProgressDao(),
            preferencesStore = UserPreferencesStore(ApplicationProvider.getApplicationContext()),
            remoteSyncPort = FakeSyncPort(online = false),
            mistakeDao = mistakes,
            activityDao = InMemoryActivityDao()
        )
        val turn = com.example.data.LessonCatalog.initialLessons.first().practice.turns.first()
        repo.recordMistake(turn, "l1", userAnswerEn = "tea", correctEn = turn.modelExampleEn)
        repo.recordMistakePractice(turn.id, correct = true)
        assertEquals(1, repo.mistakesFlow.first().single().timesCorrect)
        repo.recordMistakePractice(turn.id, correct = false)
        assertEquals(0, repo.mistakesFlow.first().single().timesCorrect)
        repo.recordMistakePractice(turn.id, correct = true)
        repo.recordMistakePractice(turn.id, correct = true)
        assertTrue(repo.mistakesFlow.first().isEmpty())
    }

    @Test
    fun `failed sync keeps progress pending and retries once backend is back`() = runTest {
        val dao = InMemoryLessonProgressDao()
        val port = FakeSyncPort(online = false)
        val repo = repository(dao, port)

        repo.saveTurnProgress("cafe_order", SessionMode.PRACTICE, nextTurnIndex = 2)
        assertEquals(0, repo.flushPendingSync())
        assertEquals(1, dao.observePendingSyncCount().first())

        port.online = true
        assertEquals(1, repo.flushPendingSync())
        assertEquals(0, dao.observePendingSyncCount().first())
        assertEquals(2, port.accepted.single().practiceTurnIndex)
    }

    @Test
    fun `change made while a sync is in flight stays pending`() = runTest {
        val dao = InMemoryLessonProgressDao()
        val port = FakeSyncPort(online = true)
        val repo = repository(dao, port)

        repo.saveTurnProgress("cafe_order", SessionMode.PRACTICE, nextTurnIndex = 1)
        val sent = dao.getProgressById("cafe_order")!!
        // Simulate a newer local write landing before the server acknowledges the old one.
        port.beforeRespond = {
            dao.upsertProgress(sent.copy(practiceTurnIndex = 2, lastUpdatedMillis = sent.lastUpdatedMillis + 1))
        }

        repo.flushPendingSync()

        val stored = dao.getProgressById("cafe_order")!!
        assertEquals(2, stored.practiceTurnIndex)
        assertTrue(stored.pendingRemoteSync)
    }

    @Test
    fun `completeSession falls back to session lesson when catalog no longer has it`() = runTest {
        val dao = InMemoryLessonProgressDao()
        val repo = repository(dao, FakeSyncPort(online = false))
        val lesson = repo.catalogFlow.value!!.lessons.first()
        repo.catalogFlow.value = repo.catalogFlow.value!!.copy(lessons = emptyList())

        val result = repo.completeSession(
            lessonId = lesson.id,
            mode = SessionMode.PRACTICE,
            xpEarned = 40,
            starsEarned = 2,
            maxCombo = 3,
            fallbackLesson = lesson
        )

        assertEquals(lesson.id, result.lesson.id)
        assertFalse(dao.getProgressById(lesson.id) == null)
    }

    @Test
    fun `progress dao stores per-lesson practice and review turns independently`() = runTest {
        val dao = InMemoryLessonProgressDao()

        dao.upsertProgress(
            LessonProgressEntity(
                lessonId = "cafe_order",
                practiceTurnIndex = 2,
                practiceCompletedCount = 1,
                reviewTurnIndex = 1,
                reviewCompletedCount = 0,
                nextReviewEpochDay = 20_501L
            )
        )
        dao.upsertProgress(
            LessonProgressEntity(
                lessonId = "ask_directions",
                practiceTurnIndex = 1,
                practiceCompletedCount = 0,
                reviewTurnIndex = 0,
                reviewCompletedCount = 0,
                nextReviewEpochDay = null
            )
        )

        val cafe = dao.getProgressById("cafe_order")
        val directions = dao.getProgressById("ask_directions")
        assertNotNull(cafe)
        assertNotNull(directions)
        assertEquals(2, cafe?.practiceTurnIndex)
        assertEquals(1, cafe?.reviewTurnIndex)
        assertEquals(1, directions?.practiceTurnIndex)
        assertEquals(2, dao.observePendingSyncCount().first())
    }

    @Test
    fun `review due check identifies today and overdue dates`() {
        val today = 20_500L
        assertTrue(SpacedRepetitionScheduler.isReviewDue(20_500L, today))
        assertTrue(SpacedRepetitionScheduler.isReviewDue(20_499L, today))
        assertEquals("Hoy", SpacedRepetitionScheduler.formatSuggestedReviewLabelEs(20_500L, today))
        assertEquals("Repaso pendiente", SpacedRepetitionScheduler.formatSuggestedReviewLabelEs(20_498L, today))
        assertEquals(SessionMode.PRACTICE, SessionMode.valueOf("PRACTICE"))
    }
}
