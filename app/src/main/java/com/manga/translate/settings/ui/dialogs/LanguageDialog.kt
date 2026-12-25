package com.manga.translate.settings.ui.dialogs

import androidx.appcompat.app.AppCompatDelegate
import com.manga.translate.R
import com.manga.translate.model.AppLanguage
import com.manga.translate.platform.AppLogger
import com.manga.translate.settings.SettingsStore
import com.manga.translate.settings.ui.SettingsFragment

/**
 * App language selection dialog.
 */
internal class LanguageDialog(
    private val fragment: SettingsFragment,
    private val settingsStore: SettingsStore
) {
    fun show() {
        showSingleChoiceSettingDialog(
            context = fragment.requireContext(),
            titleRes = R.string.language_setting_title,
            options = AppLanguage.entries,
            current = settingsStore.loadAppLanguage(),
            labelRes = { it.labelRes }
        ) { dialog, selected ->
            settingsStore.saveAppLanguage(selected)
            fragment.updateLanguageButton(selected)
            AppCompatDelegate.setApplicationLocales(
                selected.resolveApplicationLocales(fragment.requireContext())
            )
            AppLogger.log("Settings", "App language set to ${selected.prefValue}")
            dialog.dismiss()
        }
    }
}
