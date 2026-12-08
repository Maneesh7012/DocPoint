package com.example.data.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "docpoint_settings")

data class UserSettings(
    val onboardingCompleted: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val amoledBlack: Boolean = false,
    val dynamicColor: Boolean = false,
    val defaultScanFormat: String = "PDF",
    val defaultQuality: Int = 85,
    val autoCapture: Boolean = true,
    val defaultPageSize: String = "A4",
    val saveLocationLabel: String = "Pictures/DocPoint",
    val ocrLanguage: String = "AUTO",
    val appLockEnabled: Boolean = false,
    val hideThumbnailsInRecents: Boolean = false
)

class SettingsDataStore(private val context: Context) {

    private object Keys {
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val AMOLED_BLACK = booleanPreferencesKey("amoled_black")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val DEFAULT_SCAN_FORMAT = stringPreferencesKey("default_scan_format")
        val DEFAULT_QUALITY = intPreferencesKey("default_quality")
        val AUTO_CAPTURE = booleanPreferencesKey("auto_capture")
        val DEFAULT_PAGE_SIZE = stringPreferencesKey("default_page_size")
        val SAVE_LOCATION_LABEL = stringPreferencesKey("save_location_label")
        val OCR_LANGUAGE = stringPreferencesKey("ocr_language")
        val APP_LOCK_ENABLED = booleanPreferencesKey("app_lock_enabled")
        val HIDE_THUMBNAILS_IN_RECENTS = booleanPreferencesKey("hide_thumbnails_in_recents")
    }

    val settingsFlow: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        UserSettings(
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            themeMode = runCatching {
                ThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name)
            }.getOrDefault(ThemeMode.SYSTEM),
            amoledBlack = prefs[Keys.AMOLED_BLACK] ?: false,
            dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: false,
            defaultScanFormat = prefs[Keys.DEFAULT_SCAN_FORMAT] ?: "PDF",
            defaultQuality = prefs[Keys.DEFAULT_QUALITY] ?: 85,
            autoCapture = prefs[Keys.AUTO_CAPTURE] ?: true,
            defaultPageSize = prefs[Keys.DEFAULT_PAGE_SIZE] ?: "A4",
            saveLocationLabel = prefs[Keys.SAVE_LOCATION_LABEL] ?: "Pictures/DocPoint",
            ocrLanguage = prefs[Keys.OCR_LANGUAGE] ?: "AUTO",
            appLockEnabled = prefs[Keys.APP_LOCK_ENABLED] ?: false,
            hideThumbnailsInRecents = prefs[Keys.HIDE_THUMBNAILS_IN_RECENTS] ?: false
        )
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.dataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setAmoledBlack(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AMOLED_BLACK] = enabled }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
    }

    suspend fun setDefaultScanFormat(format: String) {
        context.dataStore.edit { it[Keys.DEFAULT_SCAN_FORMAT] = format }
    }

    suspend fun setDefaultQuality(quality: Int) {
        context.dataStore.edit { it[Keys.DEFAULT_QUALITY] = quality.coerceIn(20, 100) }
    }

    suspend fun setAutoCapture(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_CAPTURE] = enabled }
    }

    suspend fun setDefaultPageSize(size: String) {
        context.dataStore.edit { it[Keys.DEFAULT_PAGE_SIZE] = size }
    }

    suspend fun setSaveLocationLabel(label: String) {
        context.dataStore.edit { it[Keys.SAVE_LOCATION_LABEL] = label }
    }

    suspend fun setOcrLanguage(language: String) {
        context.dataStore.edit { it[Keys.OCR_LANGUAGE] = language }
    }

    suspend fun setAppLockEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.APP_LOCK_ENABLED] = enabled }
    }

    suspend fun setHideThumbnailsInRecents(enabled: Boolean) {
        context.dataStore.edit { it[Keys.HIDE_THUMBNAILS_IN_RECENTS] = enabled }
    }
}
