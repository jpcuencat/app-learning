package com.example.di

import android.content.Context
import com.example.BuildConfig
import com.example.ai.GeminiTutorService
import com.example.ai.OnlineTutorService
import com.example.data.local.AppDatabase
import com.example.data.local.LessonProgressDao
import com.example.data.local.UserPreferencesStore
import com.example.data.remote.PostgresSyncPort
import com.example.data.repository.HablaYaRepository
import com.example.data.repository.RemoteSyncPort
import com.example.speech.DictationController
import com.example.speech.VoiceCoachController
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.ActivityRetainedLifecycle
import dagger.hilt.android.components.ActivityRetainedComponent
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.android.scopes.ActivityRetainedScoped
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AppDatabase = AppDatabase.getInstance(context)

    @Provides
    fun provideLessonProgressDao(db: AppDatabase): LessonProgressDao = db.lessonProgressDao()

    @Provides
    fun provideMistakeDao(db: AppDatabase): com.example.data.local.MistakeDao = db.mistakeDao()

    @Provides
    fun provideActivityDao(db: AppDatabase): com.example.data.local.ActivityDao = db.activityDao()

    @Provides
    @Singleton
    fun providePreferencesStore(@ApplicationContext context: Context): UserPreferencesStore =
        UserPreferencesStore(context)

    @Provides
    @Singleton
    fun provideRemoteSyncPort(preferencesStore: UserPreferencesStore): RemoteSyncPort =
        PostgresSyncPort(
            baseUrl = BuildConfig.SYNC_BASE_URL,
            apiKey = BuildConfig.SYNC_API_KEY,
            credentialsProvider = { preferencesStore.getOrCreateInstallCredentials() }
        )

    /** Singleton: it holds the in-memory catalog shared by every screen's ViewModel. */
    @Provides
    @Singleton
    fun provideRepository(
        dao: LessonProgressDao,
        preferencesStore: UserPreferencesStore,
        remoteSyncPort: RemoteSyncPort,
        mistakeDao: com.example.data.local.MistakeDao,
        activityDao: com.example.data.local.ActivityDao
    ): HablaYaRepository = HablaYaRepository(dao, preferencesStore, remoteSyncPort, mistakeDao, activityDao)

    @Provides
    @Singleton
    fun provideTutor(@ApplicationContext context: Context): OnlineTutorService =
        GeminiTutorService(isAvailable = com.google.firebase.FirebaseApp.getApps(context).isNotEmpty())
}

/**
 * Speech engines are shared by the practice, blitz and voice-comparison ViewModels of one
 * activity, and released when that activity is finished for good (not on rotation).
 */
@Module
@InstallIn(ActivityRetainedComponent::class)
object SpeechModule {

    @Provides
    @ActivityRetainedScoped
    fun provideVoiceCoach(
        @ApplicationContext context: Context,
        lifecycle: ActivityRetainedLifecycle
    ): VoiceCoachController = VoiceCoachController(context).also { coach ->
        lifecycle.addOnClearedListener { coach.shutdown() }
    }

    @Provides
    @ActivityRetainedScoped
    fun provideDictation(
        @ApplicationContext context: Context,
        lifecycle: ActivityRetainedLifecycle
    ): DictationController = DictationController(context).also { dictation ->
        lifecycle.addOnClearedListener { dictation.destroyRecognizer() }
    }
}
