package com.manga.translate.settings

import com.manga.translate.model.AppLanguage
import com.manga.translate.model.ReadingDisplayMode
import com.manga.translate.model.ReadingPageAnimationMode
import com.manga.translate.model.ThemeMode
import com.manga.translate.model.TranslationLanguage
import com.manga.translate.platform.PromptAssetResolver

internal class AppSettingsStore(
    private val storage: SettingsStoreStorage
) {
    fun loadFloatingOnlyRecognizeBubbles(): Boolean =
        storage.prefs.getBoolean(SettingsStore.KEY_FLOATING_ONLY_RECOGNIZE_BUBBLES, false)

    fun saveFloatingOnlyRecognizeBubbles(enabled: Boolean) {
        storage.editSettings(setOf(SettingsStore.KEY_FLOATING_ONLY_RECOGNIZE_BUBBLES)) {
            putBoolean(SettingsStore.KEY_FLOATING_ONLY_RECOGNIZE_BUBBLES, enabled)
        }
    }

    fun loadThemeMode(): ThemeMode {
        val saved = storage.prefs.getString(
            SettingsStore.KEY_THEME_MODE,
            ThemeMode.FOLLOW_SYSTEM.prefValue
        )
        return ThemeMode.fromPref(saved)
    }

    fun loadTranslationTargetLanguage(): String? = storage.prefs
        .getString(SettingsStore.KEY_TRANSLATION_TARGET_LANGUAGE, null)?.trim()?.takeIf { it.isNotEmpty() }

    fun saveTranslationTargetLanguage(language: String) {
        storage.editSettings(setOf(SettingsStore.KEY_TRANSLATION_TARGET_LANGUAGE)) {
            putString(SettingsStore.KEY_TRANSLATION_TARGET_LANGUAGE, language.trim())
        }
    }

    fun loadAppLanguage(): AppLanguage {
        val saved = storage.prefs.getString(
            SettingsStore.KEY_APP_LANGUAGE,
            AppLanguage.FOLLOW_SYSTEM.prefValue
        )
        return AppLanguage.fromPref(saved)
    }

    fun saveAppLanguage(language: AppLanguage) {
        storage.editSettings(setOf(SettingsStore.KEY_APP_LANGUAGE)) {
            putString(SettingsStore.KEY_APP_LANGUAGE, language.prefValue)
        }
    }

    fun saveThemeMode(mode: ThemeMode) {
        storage.editSettings(setOf(SettingsStore.KEY_THEME_MODE)) {
            putString(SettingsStore.KEY_THEME_MODE, mode.prefValue)
        }
    }

    fun loadReadingDisplayMode(): ReadingDisplayMode {
        val saved = storage.prefs.getString(
            SettingsStore.KEY_READING_DISPLAY_MODE,
            ReadingDisplayMode.FIT_WIDTH.prefValue
        )
        return ReadingDisplayMode.fromPref(saved)
    }

    fun saveReadingDisplayMode(mode: ReadingDisplayMode) {
        storage.editSettings(setOf(SettingsStore.KEY_READING_DISPLAY_MODE)) {
            putString(SettingsStore.KEY_READING_DISPLAY_MODE, mode.prefValue)
        }
    }

    fun loadReadingPageAnimationMode(): ReadingPageAnimationMode {
        val saved = storage.prefs.getString(
            SettingsStore.KEY_READING_PAGE_ANIMATION_MODE,
            ReadingPageAnimationMode.HORIZONTAL_SLIDE.prefValue
        )
        return ReadingPageAnimationMode.fromPref(saved)
    }

    fun saveReadingPageAnimationMode(mode: ReadingPageAnimationMode) {
        storage.editSettings(setOf(SettingsStore.KEY_READING_PAGE_ANIMATION_MODE)) {
            putString(SettingsStore.KEY_READING_PAGE_ANIMATION_MODE, mode.prefValue)
        }
    }

    fun loadTranslationStyle(): String {
        val saved = storage.prefs.getString(SettingsStore.KEY_TRANSLATION_STYLE, null)
        if (!saved.isNullOrBlank()) return saved
        return if (PromptAssetResolver.isTraditionalChinese(storage.appContext)) {
            SettingsStore.DEFAULT_TRANSLATION_STYLE_HANT
        } else {
            SettingsStore.DEFAULT_TRANSLATION_STYLE
        }
    }

    fun saveTranslationStyle(style: String) {
        storage.editSettings(setOf(SettingsStore.KEY_TRANSLATION_STYLE)) {
            putString(SettingsStore.KEY_TRANSLATION_STYLE, style.trim())
        }
    }

    fun loadFloatingBallPosition(): Pair<Int, Int>? {
        if (!storage.prefs.contains(SettingsStore.KEY_FLOATING_BALL_X) ||
            !storage.prefs.contains(SettingsStore.KEY_FLOATING_BALL_Y)
        ) return null
        val x = storage.prefs.getInt(SettingsStore.KEY_FLOATING_BALL_X, Int.MIN_VALUE)
        val y = storage.prefs.getInt(SettingsStore.KEY_FLOATING_BALL_Y, Int.MIN_VALUE)
        if (x == Int.MIN_VALUE || y == Int.MIN_VALUE) return null
        return x to y
    }

    fun saveFloatingBallPosition(x: Int, y: Int) {
        storage.editSettings(setOf(SettingsStore.KEY_FLOATING_BALL_X, SettingsStore.KEY_FLOATING_BALL_Y)) {
            putInt(SettingsStore.KEY_FLOATING_BALL_X, x)
            putInt(SettingsStore.KEY_FLOATING_BALL_Y, y)
        }
    }

    fun loadFloatingTranslationPosition(): Pair<Int, Int>? {
        if (!storage.prefs.contains(SettingsStore.KEY_FLOATING_TRANSLATION_X) ||
            !storage.prefs.contains(SettingsStore.KEY_FLOATING_TRANSLATION_Y)
        ) return null
        val x = storage.prefs.getInt(SettingsStore.KEY_FLOATING_TRANSLATION_X, Int.MIN_VALUE)
        val y = storage.prefs.getInt(SettingsStore.KEY_FLOATING_TRANSLATION_Y, Int.MIN_VALUE)
        if (x == Int.MIN_VALUE || y == Int.MIN_VALUE) return null
        return x to y
    }

    fun saveFloatingTranslationPosition(x: Int, y: Int) {
        storage.editSettings(setOf(SettingsStore.KEY_FLOATING_TRANSLATION_X, SettingsStore.KEY_FLOATING_TRANSLATION_Y)) {
            putInt(SettingsStore.KEY_FLOATING_TRANSLATION_X, x)
            putInt(SettingsStore.KEY_FLOATING_TRANSLATION_Y, y)
        }
    }

    fun loadFloatingTranslationVisible(): Boolean {
        return storage.prefs.getBoolean(SettingsStore.KEY_FLOATING_TRANSLATION_VISIBLE, true)
    }

    fun saveFloatingTranslationVisible(visible: Boolean) {
        storage.editSettings(setOf(SettingsStore.KEY_FLOATING_TRANSLATION_VISIBLE)) {
            putBoolean(SettingsStore.KEY_FLOATING_TRANSLATION_VISIBLE, visible)
        }
    }

    fun loadFloatingTranslateLanguage(): TranslationLanguage? {
        val saved = storage.prefs.getString(
            SettingsStore.KEY_FLOATING_TRANSLATE_LANGUAGE,
            null
        ) ?: return null
        return TranslationLanguage.entries.firstOrNull { it.prefValue == saved }
    }

    fun saveFloatingTranslateLanguage(language: TranslationLanguage) {
        storage.editSettings(setOf(SettingsStore.KEY_FLOATING_TRANSLATE_LANGUAGE)) {
            putString(SettingsStore.KEY_FLOATING_TRANSLATE_LANGUAGE, language.prefValue)
        }
    }
}
