package com.example.data.remote

import android.util.Log
import com.example.data.repository.RemoteSyncPort
import com.example.model.LessonProgressSummary
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory

class PostgresSyncPort : RemoteSyncPort {

    override val isRemoteConnected: Boolean = true

    // Short timeouts: sync is best-effort and retried, it must never stall the UI flow.
    private val httpClient = okhttp3.OkHttpClient.Builder()
        .connectTimeout(5, java.util.concurrent.TimeUnit.SECONDS)
        .readTimeout(10, java.util.concurrent.TimeUnit.SECONDS)
        .writeTimeout(10, java.util.concurrent.TimeUnit.SECONDS)
        .build()

    // Note: 10.0.2.2 is the default alias for the host loopback interface in the Android emulator
    private val retrofit = Retrofit.Builder()
        .baseUrl("http://10.0.2.2:8050/")
        .client(httpClient)
        .addConverterFactory(
            MoshiConverterFactory.create(
                Moshi.Builder()
                    .add(com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory())
                    .add(java.util.Locale::class.java, object : com.squareup.moshi.JsonAdapter<java.util.Locale>() {
                        @com.squareup.moshi.FromJson
                        override fun fromJson(reader: com.squareup.moshi.JsonReader): java.util.Locale? {
                            if (reader.peek() == com.squareup.moshi.JsonReader.Token.NULL) return reader.nextNull()
                            return java.util.Locale.forLanguageTag(reader.nextString())
                        }
                        @com.squareup.moshi.ToJson
                        override fun toJson(writer: com.squareup.moshi.JsonWriter, value: java.util.Locale?) {
                            if (value == null) writer.nullValue()
                            else writer.value(value.toLanguageTag())
                        }
                    })
                    .build()
            )
        )
        .build()

    private val api = retrofit.create(SyncApiService::class.java)

    override suspend fun pushProgress(progress: LessonProgressSummary): Boolean {
        return withContext(Dispatchers.IO) {
            try {
                val response = api.syncProgress(progress.toSyncRequest())
                if (!response.isSuccessful) {
                    Log.e("PostgresSyncPort", "Failed to sync: ${response.code()}")
                }
                response.isSuccessful
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("PostgresSyncPort", "Sync deferred, backend unreachable: ${e.message}")
                false
            }
        }
    }

    override suspend fun getCatalog(): CatalogResponse? {
        return withContext(Dispatchers.IO) {
            try {
                val response = api.getCatalog()
                if (response.isSuccessful) response.body() else null
            } catch (e: Exception) {
                Log.e("PostgresSyncPort", "Error fetching catalog from Postgres", e)
                null
            }
        }
    }

    override suspend fun seedCatalog(catalog: CatalogResponse) {
        withContext(Dispatchers.IO) {
            try {
                val response = api.seedCatalog(catalog)
                if (!response.isSuccessful) {
                    Log.e("PostgresSyncPort", "Failed to seed catalog: ${response.code()}")
                }
            } catch (e: Exception) {
                Log.e("PostgresSyncPort", "Error seeding catalog to Postgres", e)
            }
        }
    }
}
