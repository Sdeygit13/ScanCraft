package com.suvam.scancraft.data.local.prefs

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.suvam.scancraft.data.local.db.ImageQualityPreset
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore by preferencesDataStore(name = "scancraft_settings")

data class AppSettingsState(
    val imageQuality: ImageQualityPreset = ImageQualityPreset.STANDARD,
    val outputFolderUri: String? = null,
    val outputFolderLabel: String = "Documents/ScanCraft/",
    val darkThemeEnabled: Boolean? = null, // null = follow system
    val appLockEnabled: Boolean = false,
    val useBiometricLock: Boolean = true,
    val pinHash: String? = null,
    val pinSalt: String? = null
)

@Singleton
class SettingsDataStore @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private object Keys {
        val IMAGE_QUALITY = stringPreferencesKey("image_quality")
        val OUTPUT_FOLDER_URI = stringPreferencesKey("output_folder_uri")
        val OUTPUT_FOLDER_LABEL = stringPreferencesKey("output_folder_label")
        val DARK_THEME = stringPreferencesKey("dark_theme")
        val APP_LOCK_ENABLED = booleanPreferencesKey("app_lock_enabled")
        val USE_BIOMETRIC = booleanPreferencesKey("use_biometric")
        val PIN_HASH = stringPreferencesKey("pin_hash")
        val PIN_SALT = stringPreferencesKey("pin_salt")
    }

    val settings: Flow<AppSettingsState> = context.dataStore.data.map { prefs ->
        val quality = prefs[Keys.IMAGE_QUALITY]
            ?.let { runCatching { ImageQualityPreset.valueOf(it) }.getOrNull() }
            ?: ImageQualityPreset.STANDARD
        val darkTheme = when (prefs[Keys.DARK_THEME]) {
            "DARK" -> true
            "LIGHT" -> false
            else -> null
        }
        AppSettingsState(
            imageQuality = quality,
            outputFolderUri = prefs[Keys.OUTPUT_FOLDER_URI],
            outputFolderLabel = prefs[Keys.OUTPUT_FOLDER_LABEL] ?: "Documents/ScanCraft/",
            darkThemeEnabled = darkTheme,
            appLockEnabled = prefs[Keys.APP_LOCK_ENABLED] ?: false,
            useBiometricLock = prefs[Keys.USE_BIOMETRIC] ?: true,
            pinHash = prefs[Keys.PIN_HASH],
            pinSalt = prefs[Keys.PIN_SALT]
        )
    }

    suspend fun setImageQuality(preset: ImageQualityPreset) {
        context.dataStore.edit { it[Keys.IMAGE_QUALITY] = preset.name }
    }

    suspend fun setOutputFolder(uri: String?, label: String) {
        context.dataStore.edit { prefs ->
            if (uri != null) {
                prefs[Keys.OUTPUT_FOLDER_URI] = uri
            } else {
                prefs.remove(Keys.OUTPUT_FOLDER_URI)
            }
            prefs[Keys.OUTPUT_FOLDER_LABEL] = label
        }
    }

    suspend fun setDarkThemeMode(dark: Boolean?) {
        context.dataStore.edit { prefs ->
            when (dark) {
                true -> prefs[Keys.DARK_THEME] = "DARK"
                false -> prefs[Keys.DARK_THEME] = "LIGHT"
                null -> prefs.remove(Keys.DARK_THEME)
            }
        }
    }

    suspend fun setAppLock(enabled: Boolean, useBiometric: Boolean, pinHash: String? = null, pinSalt: String? = null) {
        context.dataStore.edit { prefs ->
            prefs[Keys.APP_LOCK_ENABLED] = enabled
            prefs[Keys.USE_BIOMETRIC] = useBiometric
            if (pinHash != null && pinSalt != null) {
                prefs[Keys.PIN_HASH] = pinHash
                prefs[Keys.PIN_SALT] = pinSalt
            } else if (!enabled) {
                prefs.remove(Keys.PIN_HASH)
                prefs.remove(Keys.PIN_SALT)
            }
        }
    }
}
