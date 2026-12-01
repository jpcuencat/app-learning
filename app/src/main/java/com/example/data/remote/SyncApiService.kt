package com.example.data.remote

import com.example.model.Lesson
import com.example.model.LessonProgressSummary
import com.example.model.PocketPhraseCard
import com.example.model.VoiceProfile
import com.squareup.moshi.JsonClass
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST

@JsonClass(generateAdapter = true)
data class ProgressSyncRequest(
    val lessonId: String,
    val practiceTurnIndex: Int,
    val reviewTurnIndex: Int,
    val practiceCompletedCount: Int,
    val reviewCompletedCount: Int,
    val starsEarned: Int,
    val bestXp: Int,
    val nextReviewEpochDay: Long?,
    /** Client-side modification time; the server uses it for last-write-wins on positional fields. */
    val lastUpdatedMillis: Long
)

@JsonClass(generateAdapter = true)
data class CatalogResponse(
    val lessons: List<Lesson>,
    val voices: List<VoiceProfile>,
    val phrases: List<PocketPhraseCard>
)

fun LessonProgressSummary.toSyncRequest() = ProgressSyncRequest(
    lessonId = lessonId,
    practiceTurnIndex = practiceTurnIndex,
    reviewTurnIndex = reviewTurnIndex,
    practiceCompletedCount = practiceCompletedCount,
    reviewCompletedCount = reviewCompletedCount,
    starsEarned = starsEarned,
    bestXp = bestXp,
    nextReviewEpochDay = nextReviewEpochDay,
    lastUpdatedMillis = lastUpdatedMillis
)

interface SyncApiService {
    @POST("sync/progress")
    suspend fun syncProgress(
        @Header("X-Api-Key") apiKey: String,
        @Header("X-User-Id") userId: String,
        @Header("X-User-Token") userToken: String,
        @Body request: ProgressSyncRequest
    ): retrofit2.Response<Unit>

    @GET("catalog")
    suspend fun getCatalog(
        @Header("X-Api-Key") apiKey: String,
        @Header("X-User-Id") userId: String,
        @Header("X-User-Token") userToken: String
    ): retrofit2.Response<CatalogResponse>
}
