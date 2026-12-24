package app.amessage.android.core.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import app.amessage.android.AppConfig
import app.amessage.android.core.localization.SupportedLanguage
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "amessage_prefs")

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

data class UserPreferencesState(
    val onboardingCompleted: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val language: SupportedLanguage = SupportedLanguage.ENGLISH,
    val hideNotificationPreviews: Boolean = false,
    val appLockEnabled: Boolean = false,
    val defaultSimSubscriptionId: Int = -1,
    val trashRetentionDays: Int = AppConfig.DEFAULT_TRASH_RETENTION_DAYS,
    val activeNotificationProfileId: String = "sleep",
    val localAiEnabled: Boolean = true,
    val whitelistOnlyNotifications: Boolean = true,
    val allowOtpNotifications: Boolean = true,
    val autoMoveLowAttention: Boolean = true,
    val attentionThreshold: Int = 35,
    val encryptionStatus: String = "SQLCipher + Android Keystore"
)

@Singleton
class UserPreferencesRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private object Keys {
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val LANGUAGE_TAG = stringPreferencesKey("language_tag")
        val HIDE_NOTIFICATION_PREVIEWS = booleanPreferencesKey("hide_notification_previews")
        val APP_LOCK_ENABLED = booleanPreferencesKey("app_lock_enabled")
        val DEFAULT_SIM_SUB_ID = intPreferencesKey("default_sim_sub_id")
        val TRASH_RETENTION_DAYS = intPreferencesKey("trash_retention_days")
        val ACTIVE_PROFILE_ID = stringPreferencesKey("active_notification_profile_id")
        val LOCAL_AI_ENABLED = booleanPreferencesKey("local_ai_enabled")
        val WHITELIST_ONLY = booleanPreferencesKey("whitelist_only_notifications")
        val ALLOW_OTP_NOTIFS = booleanPreferencesKey("allow_otp_notifications")
        val AUTO_MOVE_LOW_ATTENTION = booleanPreferencesKey("auto_move_low_attention")
        val ATTENTION_THRESHOLD = intPreferencesKey("attention_threshold")
    }

    val preferences: Flow<UserPreferencesState> = context.dataStore.data.map { prefs ->
        UserPreferencesState(
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            themeMode = prefs[Keys.THEME_MODE]?.let {
                runCatching { ThemeMode.valueOf(it) }.getOrDefault(ThemeMode.SYSTEM)
            } ?: ThemeMode.SYSTEM,
            language = SupportedLanguage.fromTag(prefs[Keys.LANGUAGE_TAG]),
            hideNotificationPreviews = prefs[Keys.HIDE_NOTIFICATION_PREVIEWS] ?: false,
            appLockEnabled = prefs[Keys.APP_LOCK_ENABLED] ?: false,
            defaultSimSubscriptionId = prefs[Keys.DEFAULT_SIM_SUB_ID] ?: -1,
            trashRetentionDays = prefs[Keys.TRASH_RETENTION_DAYS] ?: AppConfig.DEFAULT_TRASH_RETENTION_DAYS,
            activeNotificationProfileId = prefs[Keys.ACTIVE_PROFILE_ID] ?: "sleep",
            localAiEnabled = prefs[Keys.LOCAL_AI_ENABLED] ?: true,
            whitelistOnlyNotifications = prefs[Keys.WHITELIST_ONLY] ?: true,
            allowOtpNotifications = prefs[Keys.ALLOW_OTP_NOTIFS] ?: true,
            autoMoveLowAttention = prefs[Keys.AUTO_MOVE_LOW_ATTENTION] ?: true,
            attentionThreshold = prefs[Keys.ATTENTION_THRESHOLD] ?: 35
        )
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.dataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setLanguage(language: SupportedLanguage) {
        context.dataStore.edit { it[Keys.LANGUAGE_TAG] = language.tag }
    }

    suspend fun setHideNotificationPreviews(hide: Boolean) {
        context.dataStore.edit { it[Keys.HIDE_NOTIFICATION_PREVIEWS] = hide }
    }

    suspend fun setAppLockEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.APP_LOCK_ENABLED] = enabled }
    }

    suspend fun setDefaultSimSubscriptionId(subId: Int) {
        context.dataStore.edit { it[Keys.DEFAULT_SIM_SUB_ID] = subId }
    }

    suspend fun setTrashRetentionDays(days: Int) {
        context.dataStore.edit { it[Keys.TRASH_RETENTION_DAYS] = days.coerceIn(1, 90) }
    }

    suspend fun setLocalAiEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.LOCAL_AI_ENABLED] = enabled }
    }

    suspend fun setWhitelistOnlyNotifications(enabled: Boolean) {
        context.dataStore.edit { it[Keys.WHITELIST_ONLY] = enabled }
    }

    suspend fun setAllowOtpNotifications(enabled: Boolean) {
        context.dataStore.edit { it[Keys.ALLOW_OTP_NOTIFS] = enabled }
    }

    suspend fun setAutoMoveLowAttention(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_MOVE_LOW_ATTENTION] = enabled }
    }

    suspend fun setAttentionThreshold(threshold: Int) {
        context.dataStore.edit { it[Keys.ATTENTION_THRESHOLD] = threshold.coerceIn(10, 80) }
    }
}
