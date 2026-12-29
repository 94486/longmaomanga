package com.manga.translate.floating

import android.content.Context
import android.content.res.Configuration
import android.util.TypedValue
import androidx.appcompat.view.ContextThemeWrapper
import com.manga.translate.R
import com.manga.translate.model.ThemeMode
import com.manga.translate.settings.SettingsStore

internal fun createFloatingControllerContext(context: Context, settings: SettingsStore): Context {
    val mode = settings.loadThemeMode()
    val configuration = Configuration(context.resources.configuration)
    val night = when (mode) {
        ThemeMode.FOLLOW_SYSTEM -> configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        ThemeMode.DARK -> Configuration.UI_MODE_NIGHT_YES
        ThemeMode.LIGHT -> Configuration.UI_MODE_NIGHT_NO
    }
    configuration.uiMode = (configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or night
    return ContextThemeWrapper(context.createConfigurationContext(configuration), R.style.Theme_MangaTranslator)
}

internal fun resolveFloatingControllerColor(context: Context, attr: Int): Int {
    val value = TypedValue()
    context.theme.resolveAttribute(attr, value, true)
    return if (value.resourceId != 0) context.getColor(value.resourceId) else value.data
}

internal fun floatingControllerButtonTextColor(context: Context, settings: SettingsStore): Int {
    return resolveFloatingControllerColor(context, R.attr.buttonTextColor)
}