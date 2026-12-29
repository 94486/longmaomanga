package com.manga.translate.model

import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatDelegate
import com.manga.translate.R

enum class ThemeMode(
    val prefValue: String,
    val nightMode: Int,
    @param:StringRes val labelRes: Int
) {
    FOLLOW_SYSTEM("system", AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM, R.string.theme_follow_system),
    DARK("dark", AppCompatDelegate.MODE_NIGHT_YES, R.string.theme_dark),
    LIGHT("light", AppCompatDelegate.MODE_NIGHT_NO, R.string.theme_light);

    companion object {
        /** 已下线的旧主题偏好值（pastel / deep_sea / retro / custom）统一回落到跟随系统。 */
        fun fromPref(value: String?): ThemeMode {
            return entries.firstOrNull { it.prefValue == value } ?: FOLLOW_SYSTEM
        }
    }
}
