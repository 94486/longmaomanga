package com.manga.translate.settings.ui.dialogs

import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatDelegate
import com.manga.translate.R
import com.manga.translate.databinding.DialogThemeSettingsBinding
import com.manga.translate.model.ThemeMode
import com.manga.translate.platform.AppLogger
import com.manga.translate.settings.SettingsStore
import com.manga.translate.settings.ui.SettingsFragment

/**
 * 主题选择弹窗：只提供跟随系统、深色、浅色三种外观。
 */
internal class ThemeDialog(
    private val fragment: SettingsFragment,
    private val settingsStore: SettingsStore
) {
    fun show() {
        val dialogBinding = DialogThemeSettingsBinding.inflate(fragment.layoutInflater)
        val modeButtons = linkedMapOf(
            ThemeMode.FOLLOW_SYSTEM to dialogBinding.themeFollowSystemRadio,
            ThemeMode.DARK to dialogBinding.themeDarkRadio,
            ThemeMode.LIGHT to dialogBinding.themeLightRadio
        )
        modeButtons[settingsStore.loadThemeMode()]?.isChecked = true
        val dialog = AlertDialog.Builder(fragment.requireContext())
            .setTitle(R.string.theme_setting_title)
            .setView(dialogBinding.root)
            .setNegativeButton(android.R.string.cancel, null)
            .create()

        modeButtons.forEach { (mode, button) ->
            button.setOnClickListener {
                modeButtons.values.forEach { it.isChecked = it === button }
                selectThemeMode(mode)
                dialog.dismiss()
            }
        }

        dialog.show()
    }

    private fun selectThemeMode(selected: ThemeMode) {
        settingsStore.saveThemeMode(selected)
        fragment.updateThemeButton(selected)
        applyThemeSelection(selected)
        AppLogger.log("Settings", "Theme set to ${selected.prefValue}")
    }

    private fun applyThemeSelection(mode: ThemeMode) {
        AppCompatDelegate.setDefaultNightMode(mode.nightMode)
        fragment.activity?.recreate()
    }
}