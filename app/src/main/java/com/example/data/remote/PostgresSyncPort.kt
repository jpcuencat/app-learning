package com.example.data.remote

import android.util.Log
import com.example.data.local.UserPreferencesStore.InstallCredentials
import com.example.data.repository.RemoteSyncPort
import com.example.model.LessonProgressSummary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit

/**
 * Talks to the local FastAPI backend (backend/).
 *
 * @param baseUrl from BuildConfig.SYNC_BASE_URL (root .env); 10.0.2.2 is the emulator's host alias.
 * @param apiKey shared secret from BuildConfig.SYNC_API_KEY; must match backend API_KEY.
 * @param credentialsProvider per-install id + secret token that scope progress on the server.
 */
class PostgresSyncPort(
    baseUrl: String,
    private val apiKey: String,
    private val credentialsProvider: suspend () -> InstallCredentials
) : RemoteSyncPort {

    override val isRemoteConnected: Boolean = apiKey.isNotBlank()

    // Short timeouts: sync is best-effort and retried, it must never stall the UI flow.
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .build()

    private val api: SyncApiService = Retrofit.Builder()
        .baseUrl(baseUrl)
        .client(httpClient)
        .addConverterFactory(MoshiConverterFactory.create(CatalogJson.moshi))
        .build()
        .create(SyncApiService::class.java)

    override suspend fun pushProgress(progress: LessonProgressSummary): Boolean {
        if (!isRemoteConnected) return false
        return withContext(Dispatchers.IO) {
            try {
                val creds = credentialsProvider()
                val response = api.syncProgress(apiKey, creds.userId, creds.token, progress.toSyncRequest())
                if (!response.isSuccessful) {
                    Log.e(TAG, "Failed to sync: ${response.code()}")
                }
                response.isSuccessful
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Sync deferred, backend unreachable: ${e.message}")
                false
            }
        }
    }

    override suspend fun getCatalog(): CatalogResponse? {
        if (!isRemoteConnected) return null
        return withContext(Dispatchers.IO) {
            try {
                val creds = credentialsProvider()
                val response = api.getCatalog(apiKey, creds.userId, creds.token)
                if (!response.isSuccessful) {
                    Log.e(TAG, "Catalog request failed: ${response.code()}")
                }
                if (response.isSuccessful) response.body() else null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Includes JSON shape mismatches (e.g. outdated catalog); the bundled one is used.
                Log.w(TAG, "Using bundled catalog, remote unavailable: ${e.message}")
                null
            }
        }
    }

    private companion object {
        const val TAG = "PostgresSyncPort"
    }
}
