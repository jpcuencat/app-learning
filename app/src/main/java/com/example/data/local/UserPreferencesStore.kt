package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.LessonCatalog
import com.example.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.security.SecureRandom
import android.util.Base64
import java.util.UUID

private val Context.userPrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "hablaya_preferences"
)

data class UserPreferences(
    val themeMode: ThemeMode = ThemeMode.AUTO,
    val selectedVoiceId: String = com.example.data.LessonCatalog.initialVoiceProfiles.first().id,
    val hasCompletedVoiceComparison: Boolean = false,
    val biometricLockEnabled: Boolean = false,
    val remindersEnabled: Boolean = true,
    val reminderHour: Int = 19,
    val remoteSyncConfigured: Boolean = false,
    val totalXp: Int = 0,
    val currentStreakDays: Int = 0,
    val lastPlayEpochDay: Long = -1L,
    val blitzBestScore: Int = 0,
    val unlockedPhraseIds: Set<String> = emptySet(),
    val dailyXp: Int = 0,
    val dailyXpEpochDay: Long = -1L,
    val dailyGoalXp: Int = com.example.domain.HabitTracker.DEFAULT_DAILY_GOAL_XP,
    /** Defaults to true so the in-memory default never flashes onboarding before DataStore loads. */
    val onboardingCompleted: Boolean = true
)

class UserPreferencesStore(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val SELECTED_VOICE_ID = stringPreferencesKey("selected_voice_id")
        val VOICE_COMPARED = booleanPreferencesKey("voice_compared")
        val BIOMETRIC_LOCK = booleanPreferencesKey("biometric_lock")
        val REMINDERS_ENABLED = booleanPreferencesKey("reminders_enabled")
        val REMINDER_HOUR = intPreferencesKey("reminder_hour")
        val REMOTE_SYNC_CONFIGURED = booleanPreferencesKey("remote_sync_configured")
        val TOTAL_XP = intPreferencesKey("total_xp")
        val STREAK_DAYS = intPreferencesKey("streak_days")
        val LAST_PLAY_EPOCH_DAY = longPreferencesKey("last_play_epoch_day")
        val BLITZ_BEST_SCORE = intPreferencesKey("blitz_best_score")
        val UNLOCKED_PHRASE_IDS = stringSetPreferencesKey("unlocked_phrase_ids")
        val INSTALL_ID = stringPreferencesKey("install_id")
        val DAILY_XP = intPreferencesKey("daily_xp")
        val DAILY_XP_DAY = longPreferencesKey("daily_xp_epoch_day")
        val DAILY_GOAL_XP = intPreferencesKey("daily_goal_xp")
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        val INSTALL_TOKEN = stringPreferencesKey("install_token")
    }

    /** Anonymous credentials for the sync backend: a public id plus a secret token. */
    data class InstallCredentials(val userId: String, val token: String)

    /**
     * Generated once and persisted together, in a single edit, so the id and token can never
     * get out of step. The backend registers the token hash on first contact (trust on first
     * use). Replace with the Firebase Auth uid/ID token once sign-in exists.
     */
    suspend fun getOrCreateInstallCredentials(): InstallCredentials {
        context.userPrefsDataStore.data.first().let { prefs ->
            val id = prefs[Keys.INSTALL_ID]
            val token = prefs[Keys.INSTALL_TOKEN]
            if (id != null && token != null) return InstallCredentials(id, token)
        }
        var result: InstallCredentials? = null
        context.userPrefsDataStore.edit { prefs ->
            val id = prefs[Keys.INSTALL_ID] ?: UUID.randomUUID().toString()
            val token = prefs[Keys.INSTALL_TOKEN] ?: newToken()
            prefs[Keys.INSTALL_ID] = id
            prefs[Keys.INSTALL_TOKEN] = token
            result = InstallCredentials(id, token)
        }
        return result!!
    }

    private fun newToken(): String {
        val bytes = ByteArray(32).also { SecureRandom().nextBytes(it) }
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
    }

    val preferencesFlow: Flow<UserPreferences> = context.userPrefsDataStore.data.map { prefs ->
        UserPreferences(
            themeMode = ThemeMode.fromKey(prefs[Keys.THEME_MODE]),
            selectedVoiceId = prefs[Keys.SELECTED_VOICE_ID] ?: LessonCatalog.initialVoiceProfiles.first().id,
            hasCompletedVoiceComparison = prefs[Keys.VOICE_COMPARED] ?: false,
            biometricLockEnabled = prefs[Keys.BIOMETRIC_LOCK] ?: false,
            remindersEnabled = prefs[Keys.REMINDERS_ENABLED] ?: true,
            reminderHour = prefs[Keys.REMINDER_HOUR] ?: 19,
            remoteSyncConfigured = prefs[Keys.REMOTE_SYNC_CONFIGURED] ?: false,
            totalXp = prefs[Keys.TOTAL_XP] ?: 0,
            currentStreakDays = prefs[Keys.STREAK_DAYS] ?: 0,
            lastPlayEpochDay = prefs[Keys.LAST_PLAY_EPOCH_DAY] ?: -1L,
            blitzBestScore = prefs[Keys.BLITZ_BEST_SCORE] ?: 0,
            unlockedPhraseIds = prefs[Keys.UNLOCKED_PHRASE_IDS] ?: emptySet(),
            dailyXp = prefs[Keys.DAILY_XP] ?: 0,
            dailyXpEpochDay = prefs[Keys.DAILY_XP_DAY] ?: -1L,
            dailyGoalXp = prefs[Keys.DAILY_GOAL_XP] ?: com.example.domain.HabitTracker.DEFAULT_DAILY_GOAL_XP,
            // Existing installs that already earned XP skip onboarding.
            onboardingCompleted = prefs[Keys.ONBOARDING_DONE] ?: ((prefs[Keys.TOTAL_XP] ?: 0) > 0)
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.userPrefsDataStore.edit { it[Keys.THEME_MODE] = mode.storageKey }
    }

    suspend fun setSelectedVoice(voiceId: String, fromComparison: Boolean = false) {
        context.userPrefsDataStore.edit { prefs ->
            prefs[Keys.SELECTED_VOICE_ID] = voiceId
            if (fromComparison) {
                prefs[Keys.VOICE_COMPARED] = true
            }
        }
    }

    suspend fun setBiometricLockEnabled(enabled: Boolean) {
        context.userPrefsDataStore.edit { it[Keys.BIOMETRIC_LOCK] = enabled }
    }

    suspend fun setRemindersEnabled(enabled: Boolean) {
        context.userPrefsDataStore.edit { it[Keys.REMINDERS_ENABLED] = enabled }
    }

    suspend fun setReminderHour(hour: Int) {
        context.userPrefsDataStore.edit { it[Keys.REMINDER_HOUR] = hour.coerceIn(7, 22) }
    }

    suspend fun recordGameRewards(
        xpEarned: Int,
        todayEpochDay: Long,
        unlockedCardId: String? = null,
        blitzScore: Int? = null
    ) {
        context.userPrefsDataStore.edit { prefs ->
            val prevXp = prefs[Keys.TOTAL_XP] ?: 0
            prefs[Keys.TOTAL_XP] = prevXp + xpEarned.coerceAtLeast(0)

            val prevDay = prefs[Keys.LAST_PLAY_EPOCH_DAY] ?: -1L
            val prevStreak = prefs[Keys.STREAK_DAYS] ?: 0
            val newStreak = when {
                prevDay == todayEpochDay -> prevStreak.coerceAtLeast(1)
                prevDay == todayEpochDay - 1L -> prevStreak + 1
                else -> 1
            }
            prefs[Keys.STREAK_DAYS] = newStreak
            prefs[Keys.LAST_PLAY_EPOCH_DAY] = todayEpochDay

            prefs[Keys.DAILY_XP] = com.example.domain.HabitTracker.accumulateDailyXp(
                previousXp = prefs[Keys.DAILY_XP] ?: 0,
                previousDay = prefs[Keys.DAILY_XP_DAY] ?: -1L,
                todayEpochDay = todayEpochDay,
                xpEarned = xpEarned
            )
            prefs[Keys.DAILY_XP_DAY] = todayEpochDay

            if (unlockedCardId != null) {
                val currentCards = prefs[Keys.UNLOCKED_PHRASE_IDS] ?: emptySet()
                prefs[Keys.UNLOCKED_PHRASE_IDS] = currentCards + unlockedCardId
            }

            if (blitzScore != null) {
                val prevBest = prefs[Keys.BLITZ_BEST_SCORE] ?: 0
                if (blitzScore > prevBest) {
                    prefs[Keys.BLITZ_BEST_SCORE] = blitzScore
                }
            }
        }
    }

    suspend fun resetGameStats() {
        context.userPrefsDataStore.edit { prefs ->
            prefs[Keys.TOTAL_XP] = 0
            prefs[Keys.STREAK_DAYS] = 0
            prefs[Keys.LAST_PLAY_EPOCH_DAY] = -1L
            prefs[Keys.BLITZ_BEST_SCORE] = 0
            prefs[Keys.UNLOCKED_PHRASE_IDS] = emptySet()
            prefs[Keys.DAILY_XP] = 0
            prefs[Keys.DAILY_XP_DAY] = -1L
        }
    }

    suspend fun completeOnboarding(dailyGoalXp: Int) {
        context.userPrefsDataStore.edit { prefs ->
            prefs[Keys.DAILY_GOAL_XP] = dailyGoalXp
            prefs[Keys.ONBOARDING_DONE] = true
        }
    }

    suspend fun setDailyGoalXp(goalXp: Int) {
        context.userPrefsDataStore.edit { it[Keys.DAILY_GOAL_XP] = goalXp }
    }
}
