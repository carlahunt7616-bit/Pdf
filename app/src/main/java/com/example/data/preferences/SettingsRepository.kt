package com.example.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "pdf_editor_settings")

enum class ThemeMode(val label: String) {
    LIGHT("Light"),
    DARK("Dark"),
    SYSTEM("System Default")
}

enum class CompressionPreset(val label: String, val jpegQuality: Int, val maxImageDim: Int, val description: String) {
    HIGH_QUALITY("High Quality", 82, 2000, "Minimal quality loss, moderate reduction"),
    BALANCED("Balanced", 62, 1400, "Best mix of clarity and smaller size"),
    MAXIMUM("Maximum", 40, 1000, "Smallest file size for sharing")
}

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.LIGHT,
    val autoSaveEnabled: Boolean = true,
    val defaultFontKey: String = "NOTO_SANS_BENGALI",
    val defaultOcrLanguage: String = "ben+eng",
    val defaultCompression: CompressionPreset = CompressionPreset.BALANCED,
    val confirmBeforeOverwrite: Boolean = true
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val AUTO_SAVE = booleanPreferencesKey("auto_save_enabled")
        val DEFAULT_FONT = stringPreferencesKey("default_font_key")
        val OCR_LANG = stringPreferencesKey("default_ocr_language")
        val COMPRESSION = stringPreferencesKey("default_compression")
        val CONFIRM_OVERWRITE = booleanPreferencesKey("confirm_before_overwrite")
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        AppSettings(
            themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: ThemeMode.LIGHT,
            autoSaveEnabled = prefs[Keys.AUTO_SAVE] ?: true,
            defaultFontKey = prefs[Keys.DEFAULT_FONT] ?: "NOTO_SANS_BENGALI",
            defaultOcrLanguage = prefs[Keys.OCR_LANG] ?: "ben+eng",
            defaultCompression = prefs[Keys.COMPRESSION]?.let { runCatching { CompressionPreset.valueOf(it) }.getOrNull() }
                ?: CompressionPreset.BALANCED,
            confirmBeforeOverwrite = prefs[Keys.CONFIRM_OVERWRITE] ?: true
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setAutoSaveEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_SAVE] = enabled }
    }

    suspend fun setDefaultFontKey(fontKey: String) {
        context.dataStore.edit { it[Keys.DEFAULT_FONT] = fontKey }
    }

    suspend fun setDefaultOcrLanguage(lang: String) {
        context.dataStore.edit { it[Keys.OCR_LANG] = lang }
    }

    suspend fun setDefaultCompression(preset: CompressionPreset) {
        context.dataStore.edit { it[Keys.COMPRESSION] = preset.name }
    }

    suspend fun setConfirmBeforeOverwrite(confirm: Boolean) {
        context.dataStore.edit { it[Keys.CONFIRM_OVERWRITE] = confirm }
    }
}
