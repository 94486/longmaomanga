package com.manga.translate.app

import com.manga.translate.platform.setScrollableMessage
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.tabs.TabLayoutMediator
import com.manga.translate.R
import com.manga.translate.background.TranslationKeepAliveService
import com.manga.translate.databinding.ActivityMainBinding
import com.manga.translate.di.appContainer
import com.manga.translate.model.ThemeMode
import com.manga.translate.platform.AppLogger
import com.manga.translate.platform.GlobalTaskProgressState
import com.manga.translate.platform.GlobalTaskProgressStage
import com.manga.translate.platform.GlobalTaskProgressStore
import com.manga.translate.platform.showWithScrollableMessage
import com.manga.translate.reader.ReadingFragment
import com.manga.translate.theming.CustomThemeUiApplier
import com.manga.translate.theming.ThemePaletteRuntime
import java.util.Locale
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMainBinding
    private lateinit var pagerAdapter: MainPagerAdapter
    private var readerOpen = false
    private val appContainer by lazy(LazyThreadSafetyMode.NONE) { applicationContext.appContainer }
    private val settingsStore by lazy(LazyThreadSafetyMode.NONE) { appContainer.settingsStore }
    private val crashStateStore by lazy(LazyThreadSafetyMode.NONE) { appContainer.crashStateStore }
    private val mainHandler = Handler(Looper.getMainLooper())
    private var progressHideJob: Job? = null
    private val hideGlobalProgressRunnable = Runnable {
        if (!::binding.isInitialized) return@Runnable
        val snapshot = GlobalTaskProgressStore.state.value
        if (snapshot.visible && !snapshot.terminal) return@Runnable
        binding.globalProgressCard.animate()
            .alpha(0f)
            .setDuration(180L)
            .withEndAction {
                val current = GlobalTaskProgressStore.state.value
                if (current.taskId == snapshot.taskId && (!current.visible || current.terminal)) {
                    binding.globalProgressCard.visibility = android.view.View.GONE
                }
            }
            .start()
    }
    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (!granted) {
                Toast.makeText(this, R.string.notification_permission_denied, Toast.LENGTH_SHORT)
                    .show()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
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
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        supportFragmentManager.registerFragmentLifecycleCallbacks(
            object : FragmentManager.FragmentLifecycleCallbacks() {
                override fun onFragmentViewCreated(
                    fm: FragmentManager,
                    fragment: Fragment,
                    view: View,
                    savedInstanceState: Bundle?
                ) {
                    CustomThemeUiApplier.apply(view)
                }
            },
            true
        )
        CustomThemeUiApplier.applyToActivity(this)

        pagerAdapter = MainPagerAdapter(this)
        binding.mainPager.adapter = pagerAdapter
        if (savedInstanceState == null) {
            binding.mainPager.setCurrentItem(MainPagerAdapter.LIBRARY_INDEX, false)
        }
        binding.mainPager.isUserInputEnabled = true
        TabLayoutMediator(binding.mainTabs, binding.mainPager) { tab, position ->
            tab.setText(pagerAdapter.getTitleRes(position))
            tab.setIcon(pagerAdapter.getIconRes(position))
        }.attach()
        setupReaderHost(savedInstanceState)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (readerOpen) {
                    closeReader()
                } else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        })
        observeGlobalProgress()
        requestNotificationPermissionIfNeeded()
        maybeShowCrashDialog()
        handleLaunchIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleLaunchIntent(intent)
    }

    fun switchToTab(index: Int) {
        binding.mainPager.setCurrentItem(index, true)
    }

    fun setPagerSwipeEnabled(enabled: Boolean) {
        binding.mainPager.isUserInputEnabled = enabled && !readerOpen
    }

    fun openReader() {
        if (readerOpen) return
        setReaderVisible(true)
        if (supportFragmentManager.findFragmentById(R.id.reading_container) == null) {
            supportFragmentManager.beginTransaction()
                .replace(R.id.reading_container, ReadingFragment(), READER_FRAGMENT_TAG)
                .commit()
        }
    }

    fun closeReader() {
        if (!readerOpen) return
        setReaderVisible(false)
        supportFragmentManager.findFragmentById(R.id.reading_container)?.let { fragment ->
            supportFragmentManager.beginTransaction().remove(fragment).commit()
        }
    }

    private fun setupReaderHost(savedInstanceState: Bundle?) {
        val restoreReader = savedInstanceState?.getBoolean(KEY_READER_OPEN, false) == true
        setReaderVisible(restoreReader)
    }

    private fun setReaderVisible(visible: Boolean) {
        readerOpen = visible
        binding.readingContainer.isVisible = visible
        binding.mainTabsContainer.isVisible = !visible
        binding.mainPager.isUserInputEnabled = !visible
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (::binding.isInitialized) {
            outState.putBoolean(KEY_READER_OPEN, readerOpen)
        }
    }

    private fun handleLaunchIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(TranslationKeepAliveService.EXTRA_OPEN_LIBRARY_TAB, false) == true) {
            switchToTab(MainPagerAdapter.LIBRARY_INDEX)
            intent.removeExtra(TranslationKeepAliveService.EXTRA_OPEN_LIBRARY_TAB)
        }
        if (intent?.getBooleanExtra(EXTRA_OPEN_SETTINGS_TAB, false) == true) {
            switchToTab(MainPagerAdapter.SETTINGS_INDEX)
            intent.removeExtra(EXTRA_OPEN_SETTINGS_TAB)
        }
    }

    private fun maybeShowCrashDialog() {
        if (!crashStateStore.wasCrashedLastRun()) return
        crashStateStore.clearCrashFlag()
        AlertDialog.Builder(this)
            .setTitle(R.string.crash_dialog_title)
            .setScrollableMessage(R.string.crash_dialog_message)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.crash_dialog_share) { _, _ ->
                shareLatestLog()
            }
            .showWithScrollableMessage()
    }

    override fun onDestroy() {
        super.onDestroy()
        mainHandler.removeCallbacks(hideGlobalProgressRunnable)
        progressHideJob?.cancel()
    }

    private fun shareLatestLog() {
        val latest = AppLogger.listLogFiles().firstOrNull()
        if (latest == null || !latest.exists()) {
            AppLogger.log("MainActivity", "No crash logs available to share")
            Toast.makeText(this, R.string.logs_empty, Toast.LENGTH_SHORT).show()
            return
        }
        val uri = androidx.core.content.FileProvider.getUriForFile(
            this,
            "$packageName.fileprovider",
            latest
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, getString(R.string.crash_dialog_share))
        val manager = packageManager
        if (chooser.resolveActivity(manager) != null) {
            startActivity(chooser)
        } else {
            AppLogger.log("MainActivity", "No activity to share crash logs")
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val permission = android.Manifest.permission.POST_NOTIFICATIONS
        val granted = ContextCompat.checkSelfPermission(this, permission) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        if (granted) return
        if (shouldShowRequestPermissionRationale(permission)) {
            AlertDialog.Builder(this)
                .setTitle(R.string.notification_permission_title)
                .setScrollableMessage(R.string.notification_permission_message)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok) { _, _ ->
                    notificationPermissionLauncher.launch(permission)
                }
                .showWithScrollableMessage()
        } else {
            notificationPermissionLauncher.launch(permission)
        }
    }

    private fun observeGlobalProgress() {
        progressHideJob?.cancel()
        progressHideJob = lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                try {
                    GlobalTaskProgressStore.state.collect(::renderGlobalProgress)
                } finally {
                    mainHandler.removeCallbacks(hideGlobalProgressRunnable)
                    binding.globalProgressCard.animate().cancel()
                }
            }
        }
    }

    private fun renderGlobalProgress(state: GlobalTaskProgressState) {
        mainHandler.removeCallbacks(hideGlobalProgressRunnable)
        binding.globalProgressCard.animate().cancel()
        if (!state.visible) {
            hideGlobalProgressRunnable.run()
            return
        }

        binding.globalProgressText.text = buildCompactProgressText(state)
        val textColor = if (state.error) {
            ContextCompat.getColor(this, android.R.color.holo_red_dark)
        } else {
            resolveColorAttr(R.attr.buttonTextColor)
        }
        binding.globalProgressText.setTextColor(textColor)

        if (binding.globalProgressCard.visibility != android.view.View.VISIBLE) {
            binding.globalProgressCard.alpha = 0f
            binding.globalProgressCard.visibility = android.view.View.VISIBLE
            binding.globalProgressCard.animate().alpha(1f).setDuration(180L).start()
        } else {
            binding.globalProgressCard.alpha = 1f
        }

        if (state.terminal) {
            mainHandler.postDelayed(hideGlobalProgressRunnable, 2200L)
        }
    }

    private fun buildCompactProgressText(state: GlobalTaskProgressState): String {
        val label = when {
            state.title.contains(getString(R.string.global_progress_export)) ->
                getString(R.string.global_progress_export)
            else -> getString(R.string.global_progress_translate)
        }
        if (state.terminal) {
            if (state.detail == getString(R.string.translation_canceled)) {
                return state.detail
            }
            return if (state.error) {
                getString(R.string.global_progress_failed, label)
            } else {
                getString(R.string.global_progress_done, label)
            }
        }

        // Prefer detailed progress whenever the task layer publishes it. The
        // stage shortcuts below were hiding counts for OCR/glossary/preparing.
        val progress = extractProgress(state)
        if (progress != null) {
            val compactDetail = state.detail.substringBefore("  ").trim()
            if (compactDetail.isNotBlank()) {
                return compactDetail
            }
            state.failedCount?.let { failedCount ->
                return getString(
                    R.string.folder_translation_processed,
                    progress.first,
                    progress.second,
                    failedCount
                )
            }
            return getString(R.string.global_progress_count, label, progress.first, progress.second)
        }

        // Status-only updates (for example "正在取消翻译…", a raw OCR
        // stage string, or "准备翻译 · 共 N 页") are already compact; show
        // them instead of replacing them with a generic stage label.
        val compactDetail = state.detail.substringBefore("  ").trim()
        if (compactDetail.isNotBlank()) {
            return compactDetail
        }

        when (state.stage) {
            GlobalTaskProgressStage.PREPARING_TRANSLATION ->
                return getString(R.string.global_progress_preparing_translation)
            GlobalTaskProgressStage.DETECTING_REGIONS ->
                return getString(R.string.detecting_bubbles)
            GlobalTaskProgressStage.OCR ->
                return getString(R.string.global_progress_in_progress, "OCR")
            GlobalTaskProgressStage.GLOSSARY ->
                return getString(
                    R.string.global_progress_in_progress,
                    getString(R.string.global_progress_glossary)
                )
            GlobalTaskProgressStage.TRANSLATING, null -> Unit
        }
        return getString(R.string.global_progress_in_progress, label)
    }

    private fun extractProgress(state: GlobalTaskProgressState): Pair<Int, Int>? {
        val progress = state.progress
        val total = state.total
        if (progress != null && total != null && total > 0) {
            return progress.coerceIn(0, total) to total
        }
        val match = Regex("(\\d+)\\s*/\\s*(\\d+)").find(state.detail) ?: return null
        val parsedProgress = match.groupValues[1].toIntOrNull() ?: return null
        val parsedTotal = match.groupValues[2].toIntOrNull() ?: return null
        if (parsedTotal <= 0) return null
        return parsedProgress.coerceIn(0, parsedTotal) to parsedTotal
    }

    private fun resolveColorAttr(attrRes: Int): Int {
        val typedValue = android.util.TypedValue()
        theme.resolveAttribute(attrRes, typedValue, true)
        return if (typedValue.resourceId != 0) {
            ContextCompat.getColor(this, typedValue.resourceId)
        } else {
            typedValue.data
        }
    }

    companion object {
        const val EXTRA_OPEN_SETTINGS_TAB = "open_settings_tab"
        private const val KEY_READER_OPEN = "reader_open"
        private const val READER_FRAGMENT_TAG = "reading_overlay"
    }
}
