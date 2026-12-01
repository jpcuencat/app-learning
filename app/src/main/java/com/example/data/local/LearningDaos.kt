package com.example.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import com.example.domain.DailyActivity
import com.example.domain.MistakeEntry
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "mistakes")
data class MistakeEntity(
    @PrimaryKey val turnId: String,
    val lessonId: String,
    val taskEs: String,
    val partnerLineEn: String,
    val userAnswerEn: String,
    val correctEn: String,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val timesWrong: Int = 1,
    val timesCorrect: Int = 0
) {
    fun toDomain() = MistakeEntry(
        turnId = turnId,
        lessonId = lessonId,
        taskEs = taskEs,
        partnerLineEn = partnerLineEn,
        userAnswerEn = userAnswerEn,
        correctEn = correctEn,
        updatedAtMillis = updatedAtMillis,
        timesCorrect = timesCorrect
    )
}

@Dao
interface MistakeDao {
    @Query("SELECT * FROM mistakes ORDER BY updatedAtMillis DESC")
    fun observeAll(): Flow<List<MistakeEntity>>

    @Query("SELECT * FROM mistakes WHERE turnId = :turnId LIMIT 1")
    suspend fun get(turnId: String): MistakeEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: MistakeEntity)

    @Query("DELETE FROM mistakes WHERE turnId = :turnId")
    suspend fun delete(turnId: String)

    @Query("DELETE FROM mistakes")
    suspend fun clearAll()
}

@Entity(tableName = "daily_activity")
data class DailyActivityEntity(
    @PrimaryKey val epochDay: Long,
    val phrasesSaid: Int = 0,
    val spokenPhrases: Int = 0,
    val speakingMillis: Long = 0,
    val xp: Int = 0
) {
    fun toDomain() = DailyActivity(epochDay, phrasesSaid, spokenPhrases, speakingMillis, xp)
}

@Dao
interface ActivityDao {
    @Query("SELECT * FROM daily_activity WHERE epochDay >= :fromEpochDay ORDER BY epochDay")
    fun observeSince(fromEpochDay: Long): Flow<List<DailyActivityEntity>>

    @Query("SELECT * FROM daily_activity WHERE epochDay = :epochDay LIMIT 1")
    suspend fun get(epochDay: Long): DailyActivityEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: DailyActivityEntity)

    /** Adds deltas to today's row (creating it if needed) atomically. */
    @Transaction
    suspend fun add(epochDay: Long, phrases: Int, spoken: Int, speakingMillis: Long, xp: Int) {
        val current = get(epochDay) ?: DailyActivityEntity(epochDay)
        upsert(
            current.copy(
                phrasesSaid = current.phrasesSaid + phrases,
                spokenPhrases = current.spokenPhrases + spoken,
                speakingMillis = current.speakingMillis + speakingMillis,
                xp = current.xp + xp
            )
        )
    }

    @Query("DELETE FROM daily_activity")
    suspend fun clearAll()
}
