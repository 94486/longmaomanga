package com.manga.translate.settings.ui

import android.os.Bundle
import android.text.method.LinkMovementMethod
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.text.HtmlCompat
import com.manga.translate.R
import com.manga.translate.app.VersionInfo
import com.manga.translate.databinding.ActivityAboutBinding
import com.manga.translate.di.appContainer
import com.manga.translate.model.ThemeMode
import com.manga.translate.theming.CustomThemeUiApplier
import com.manga.translate.theming.ThemePaletteRuntime

/**
 * 关于与鸣谢页：展示软件名称、作者、开源地址、开源协议与第三方开源模块鸣谢。
 */
class AboutActivity : AppCompatActivity() {
    private lateinit var binding: ActivityAboutBinding
    private val settingsStore by lazy(LazyThreadSafetyMode.NONE) {
        applicationContext.appContainer.settingsStore
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        applySelectedTheme()
        super.onCreate(savedInstanceState)
        binding = ActivityAboutBinding.inflate(layoutInflater)
        setContentView(binding.root)
        CustomThemeUiApplier.applyToActivity(this)
        binding.aboutBackButton.setOnClickListener { finish() }
        bindAboutContent(binding, this)
    }

    private fun applySelectedTheme() {
        val themeMode = settingsStore.loadThemeMode()
        when (themeMode) {
            ThemeMode.PASTEL -> {
                ThemePaletteRuntime.clear()
                setTheme(R.style.Theme_MangaTranslator_Pastel)
            }
            ThemeMode.DEEP_SEA -> {
                ThemePaletteRuntime.clear()
                setTheme(R.style.Theme_MangaTranslator_DeepSea)
            }
            ThemeMode.RETRO -> {
                ThemePaletteRuntime.clear()
                setTheme(R.style.Theme_MangaTranslator_Retro)
            }
            ThemeMode.CUSTOM -> {
                val palette = ThemePaletteRuntime.activate(settingsStore.loadCustomThemeColors())
                setTheme(
                    if (palette.isDark) R.style.Theme_MangaTranslator_Custom_Dark
                    else R.style.Theme_MangaTranslator_Custom_Light
                )
            }
            else -> ThemePaletteRuntime.clear()
        }
        AppCompatDelegate.setDefaultNightMode(themeMode.nightMode)
    }
}

internal fun bindAboutContent(binding: ActivityAboutBinding, activity: AppCompatActivity) {
    binding.aboutVersion.text = activity.getString(
        R.string.about_version_format,
        VersionInfo.versionName(activity)
    )
    binding.aboutInfo.text = HtmlCompat.fromHtml(
        activity.getString(R.string.about_info),
        HtmlCompat.FROM_HTML_MODE_LEGACY
    )
    binding.aboutInfo.movementMethod = LinkMovementMethod.getInstance()
    ThemePaletteRuntime.customPalette?.let { binding.aboutInfo.setLinkTextColor(it.accentContent) }
    binding.aboutAckModels.text = activity.getString(R.string.about_ack_models)
    binding.aboutAckDetection.text = activity.getString(R.string.about_ack_detection)
    binding.aboutAckComponents.text = activity.getString(R.string.about_ack_components)
}