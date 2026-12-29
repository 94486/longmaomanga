package com.manga.translate.settings.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.DocumentsContract
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.lifecycleScope
import com.manga.translate.R
import com.manga.translate.background.TranslationKeepAliveService
import com.manga.translate.databinding.FragmentSettingsBinding
import com.manga.translate.di.appContainer
import com.manga.translate.model.AppLanguage
import com.manga.translate.model.ReadingDisplayMode
import com.manga.translate.model.ReadingPageAnimationMode
import com.manga.translate.model.ThemeMode
import com.manga.translate.model.TranslationLanguage
import com.manga.translate.model.TranslationTarget
import com.manga.translate.app.VersionInfo
import com.manga.translate.offline.EngineCheckReport
import com.manga.translate.offline.OfflineEngineSelfCheck
import com.manga.translate.platform.AppLogger
import com.manga.translate.platform.PromptAssetResolver
import com.manga.translate.rendering.BubbleFont
import com.manga.translate.settings.SettingsStore
import com.manga.translate.settings.ui.dialogs.BackupOperationCancelHost
import com.manga.translate.settings.ui.dialogs.BackupProgressDialog
import com.manga.translate.settings.ui.dialogs.BackupExportOptionsDialog
import com.manga.translate.settings.ui.dialogs.BackupExportOptionsHost
import com.manga.translate.storage.AppBackupManager
import com.manga.translate.settings.ui.dialogs.BubbleFontSettingsDialog
import com.manga.translate.settings.ui.dialogs.FloatingBubbleRenderSettingsDialog
import com.manga.translate.settings.ui.dialogs.FloatingTranslateSettingsDialog
import com.manga.translate.settings.ui.dialogs.LanguageDialog
import com.manga.translate.settings.ui.dialogs.LogsDialog
import com.manga.translate.settings.ui.dialogs.NormalBubbleRenderSettingsDialog
import com.manga.translate.settings.ui.dialogs.ReadingDisplayDialog
import com.manga.translate.settings.ui.dialogs.ReadingPageAnimationDialog
import com.manga.translate.settings.ui.dialogs.ThemeDialog
import com.manga.translate.settings.ui.dialogs.showSingleChoiceSettingDialog
import java.text.NumberFormat
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 设置页：负责视图绑定、按钮摘要刷新、弹窗入口与事件绑定。
 *
 * 各设置弹窗位于 [com.manga.translate.settings.ui.dialogs]；文件与 Store 读写
 * 委托给 [SettingsDataController]。
 */
class SettingsFragment : Fragment(), BackupOperationCancelHost, BackupExportOptionsHost {
    private var _binding: FragmentSettingsBinding? = null
    private val binding get() = _binding!!
    internal val fragmentBinding: FragmentSettingsBinding get() = binding

    /** Runs the current locked backup export/import; canceled by the lock dialog. */
    private var backupOperationJob: Job? = null
    private var pendingBackupOptions = AppBackupManager.ExportOptions()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pendingBackupOptions = AppBackupManager.ExportOptions(
            savedInstanceState?.getBoolean("backup_include_manga", true) ?: true,
            savedInstanceState?.getBoolean("backup_include_settings", true) ?: true
        )
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean("backup_include_manga", pendingBackupOptions.includeManga)
        outState.putBoolean("backup_include_settings", pendingBackupOptions.includeSettings)
    }

    override fun onBackupExportOptionsSelected(options: AppBackupManager.ExportOptions) {
        if (!options.hasSelection) return
        pendingBackupOptions = options
        createBackupLauncher.launch("longmaomanga-backup.zip")
    }

    private val appContainer by lazy(LazyThreadSafetyMode.NONE) { requireContext().appContainer }
    private val settingsStore by lazy(LazyThreadSafetyMode.NONE) { appContainer.settingsStore }
    private val dataController by lazy(LazyThreadSafetyMode.NONE) {
        SettingsDataController({ requireContext() }, settingsStore)
    }

    private val numberFormatter by lazy {
        NumberFormat.getNumberInstance(Locale.getDefault()).apply {
            isGroupingUsed = false
        }
    }

    /**
     * The currently shown bubble font dialog. Held here because the document
     * picker launcher must be registered on the Fragment (only Fragment /
     * Activity can register activity results); the launcher callback forwards
     * imported font names to the dialog through
     * [BubbleFontSettingsDialog.onUploadedFontImported].
     */
    internal var activeBubbleFontDialog: BubbleFontSettingsDialog? = null

    private val uploadBubbleFontLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        val dialog = activeBubbleFontDialog ?: return@registerForActivityResult
        if (uri == null) return@registerForActivityResult
        viewLifecycleOwner.lifecycleScope.launch {
            val importedFileName = try {
                dataController.importUploadedFont(uri)
            } catch (e: Exception) {
                AppLogger.log("Settings", "Failed to import uploaded font", e)
                Toast.makeText(
                    requireContext(),
                    R.string.bubble_font_upload_failed,
                    Toast.LENGTH_SHORT
                ).show()
                return@launch
            }
            dialog.onUploadedFontImported(importedFileName)
            Toast.makeText(
                requireContext(),
                getString(R.string.bubble_font_upload_success, importedFileName),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private val createBackupLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        val appContext = requireContext().applicationContext
        val options = pendingBackupOptions
        runLockedBackupOperation(getString(R.string.backup_export_running)) {
            try {
                dataController.exportBackup(uri, options)
                Toast.makeText(appContext, R.string.backup_export_success, Toast.LENGTH_SHORT).show()
            } catch (e: CancellationException) {
                // User aborted mid-export: drop the partially written archive.
                runCatching { DocumentsContract.deleteDocument(appContext.contentResolver, uri) }
                throw e
            } catch (e: Exception) {
                runCatching { DocumentsContract.deleteDocument(appContext.contentResolver, uri) }
                AppLogger.log("Settings", "Failed to export app backup", e)
                Toast.makeText(appContext, R.string.backup_export_failed, Toast.LENGTH_LONG).show()
            }
        }
    }

    private val openBackupLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        val appContext = requireContext().applicationContext
        runLockedBackupOperation(getString(R.string.backup_import_running)) {
            try {
                val result = dataController.importBackup(uri)
                if (_binding != null) {
                    reloadSettingsUiFromStore()
                }
                Toast.makeText(
                    appContext,
                    appContext.getString(R.string.backup_import_success, result.mangaFiles),
                    Toast.LENGTH_LONG
                ).show()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLogger.log("Settings", "Failed to import app backup", e)
                Toast.makeText(appContext, R.string.backup_import_failed, Toast.LENGTH_LONG).show()
            }
        }
    }

    override fun onBackupOperationCancelRequested() {
        backupOperationJob?.cancel()
        context?.applicationContext?.let {
            Toast.makeText(it, R.string.backup_operation_canceled, Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * Runs a backup export/import behind a modal lock dialog so the library
     * and preferences cannot be touched while files are being zipped or
     * restored. Any active background translation task is canceled first —
     * it would otherwise write into the library concurrently.
     */
    private fun runLockedBackupOperation(message: CharSequence, operation: suspend () -> Unit) {
        if (backupOperationJob?.isActive == true ||
            childFragmentManager.findFragmentByTag(BACKUP_LOCK_DIALOG_TAG) != null
        ) {
            return
        }
        val appContext = requireContext().applicationContext
        backupOperationJob = lifecycleScope.launch {
            BackupProgressDialog.newInstance(message)
                .showAllowingStateLoss(childFragmentManager, BACKUP_LOCK_DIALOG_TAG)
            try {
                if (!TranslationKeepAliveService.awaitTranslationStopped(appContext)) {
                    AppLogger.log(
                        "Settings",
                        "Background translation still running after cancel timeout — continuing with backup"
                    )
                }
                operation()
            } finally {
                backupOperationJob = null
                (childFragmentManager.findFragmentByTag(BACKUP_LOCK_DIALOG_TAG) as? BackupProgressDialog)
                    ?.dismissAllowingStateLoss()
            }
        }
    }

    internal fun launchBubbleFontUpload() {
        uploadBubbleFontLauncher.launch(
            arrayOf(
                "font/*",
                "application/x-font-ttf",
                "application/x-font-otf",
                "application/font-sfnt",
                "application/octet-stream",
                "*/*"
            )
        )
    }

    // Number formatting helpers shared with the dialog classes.

    internal fun formatNumber(value: Number): String = numberFormatter.format(value)

    internal fun formatNumberOrEmpty(value: Number?): String = value?.let(::formatNumber).orEmpty()

    internal fun parseIntInput(text: String?): Int? = runCatching {
        numberFormatter.parse(text?.trim().orEmpty())?.toInt()
    }.getOrNull()

    internal fun parseDoubleInput(text: String?): Double? = runCatching {
        numberFormatter.parse(text?.trim().orEmpty())?.toDouble()
    }.getOrNull()

    internal fun resolveColorAttr(attrRes: Int): Int {
        val typedValue = android.util.TypedValue()
        requireContext().theme.resolveAttribute(attrRes, typedValue, true)
        return if (typedValue.resourceId != 0) {
            ContextCompat.getColor(requireContext(), typedValue.resourceId)
        } else {
            typedValue.data
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentSettingsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        reloadSettingsUiFromStore()
        binding.modelIoLoggingRow.setOnClickListener {
            binding.modelIoLoggingSwitch.toggle()
        }
        binding.modelIoLoggingSwitch.setOnCheckedChangeListener { _, isChecked ->
            settingsStore.saveModelIoLogging(isChecked)
            AppLogger.log(
                "Settings",
                "Model I/O logging ${if (isChecked) "enabled" else "disabled"}"
            )
        }
        binding.themeRow.setOnClickListener {
            showThemeDialog()
        }
        binding.settingsBrandHeader.setOnClickListener {
            startActivity(Intent(requireContext(), AboutActivity::class.java))
        }
        binding.settingsBrandVersion.text = getString(
            R.string.about_version_format,
            VersionInfo.versionName(requireContext())
        )
        binding.languageRow.setOnClickListener {
            showLanguageDialog()
        }
        binding.readingDisplayRow.setOnClickListener {
            showReadingDisplayDialog()
        }
        binding.readingPageAnimationRow.setOnClickListener {
            showReadingPageAnimationDialog()
        }
        binding.translationTargetLanguageRow.setOnClickListener {
            showTranslationTargetLanguageDialog()
        }

        binding.floatingTranslateSettingsRow.setOnClickListener {
            showFloatingTranslateSettingsDialog()
        }

        binding.engineSelfCheckRow.setOnClickListener {
            showEngineSelfCheckDialog()
        }

        binding.bubbleFontSettingsRow.setOnClickListener {
            showBubbleFontSettingsDialog()
        }

        binding.normalBubbleRenderSettingsRow.setOnClickListener {
            showNormalBubbleRenderSettingsDialog()
        }

        binding.floatingBubbleRenderSettingsRow.setOnClickListener {
            showFloatingBubbleRenderSettingsDialog()
        }

        binding.viewLogsRow.setOnClickListener {
            AppLogger.log("Settings", "View current log")
            showLogsDialog()
        }

        binding.openLogsFolderRow.setOnClickListener {
            AppLogger.log("Settings", "Share log file")
            showLogFilesDialog()
        }

        binding.exportBackupRow.setOnClickListener {
            if (childFragmentManager.findFragmentByTag(BackupExportOptionsDialog.TAG) == null) {
                BackupExportOptionsDialog().show(childFragmentManager, BackupExportOptionsDialog.TAG)
            }
        }

        binding.importBackupRow.setOnClickListener {
            openBackupLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*"))
        }

    }

    override fun onResume() {
        super.onResume()
        if (_binding != null) {
            reloadSettingsUiFromStore()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        activeBubbleFontDialog = null
        _binding = null
    }

    private companion object {
        private const val BACKUP_LOCK_DIALOG_TAG = "backup_lock_dialog"
    }

    internal fun updateThemeButton(mode: ThemeMode) {
        binding.themeValue.text = getString(mode.labelRes)
    }

    internal fun updateLanguageButton(language: AppLanguage) {
        binding.languageValue.text = getString(language.labelRes)
    }

    internal fun updateReadingDisplayButton(mode: ReadingDisplayMode) {
        binding.readingDisplayValue.text = getString(mode.labelRes)
    }

    internal fun updateReadingPageAnimationButton(mode: ReadingPageAnimationMode) {
        binding.readingPageAnimationValue.text = getString(mode.labelRes)
    }

    internal fun reloadSettingsUiFromStore() {
        binding.modelIoLoggingSwitch.isChecked = settingsStore.loadModelIoLogging()
        updateLanguageButton(settingsStore.loadAppLanguage())
        updateTranslationTargetLanguageButton()
        updateThemeButton(settingsStore.loadThemeMode())
        updateReadingDisplayButton(settingsStore.loadReadingDisplayMode())
        updateReadingPageAnimationButton(settingsStore.loadReadingPageAnimationMode())
        updateFloatingTranslateSettingsButton()
        updateBubbleFontSettingsButton()
        updateNormalBubbleRenderSettingsButton()
        updateFloatingBubbleRenderSettingsButton()
    }

    internal fun selectedFloatingLanguage(): TranslationLanguage {
        val supported = TranslationLanguage.supportedForFloating(
            settingsStore.loadOcrApiSettings().useLocalOcr
        )
        return settingsStore.loadFloatingTranslateLanguage()?.takeIf { it in supported }
            ?: supported.firstOrNull()
            ?: TranslationLanguage.JA_TO_ZH
    }

    internal fun updateFloatingTranslateSettingsButton() {
        val language = selectedFloatingLanguage()
        val mode = settingsStore.loadFloatingTranslateApiSettings().effectiveOverlayMode()
        binding.floatingTranslateSettingsValue.text = getString(
            R.string.settings_summary_floating,
            getString(language.sourceNameResId),
            getString(mode.shortLabelRes)
        )
    }

    private fun updateTranslationTargetLanguageButton() {
        binding.translationTargetLanguageValue.text =
            PromptAssetResolver.translationTargetDisplayName(requireContext())
    }

    private fun showTranslationTargetLanguageDialog() {
        val context = requireContext()
        val options = TranslationTarget.entries
        val currentKey = PromptAssetResolver.translationTargetKey(context)
        val checkedIndex = options.indexOfFirst { it.prefValue == currentKey }.coerceAtLeast(0)
        val labels = options.map { getString(it.labelRes) }.toTypedArray()
        AlertDialog.Builder(context)
            .setTitle(R.string.translation_target_language_dialog_title)
            .setSingleChoiceItems(labels, checkedIndex) { dialog, which ->
                val selected = options[which]
                PromptAssetResolver.saveTranslationTargetLanguage(context, selected.prefValue)
                updateTranslationTargetLanguageButton()
                updateFloatingTranslateSettingsButton()
                Toast.makeText(
                    context,
                    getString(
                        R.string.translation_target_language_saved,
                        getString(selected.labelRes)
                    ),
                    Toast.LENGTH_SHORT
                ).show()
                dialog.dismiss()
            }
            .setNegativeButton(R.string.resource_cancel, null)
            .show()
    }

    internal fun updateNormalBubbleRenderSettingsButton() {
        val settings = settingsStore.loadNormalBubbleRenderSettings()
        binding.normalBubbleRenderSettingsValue.text = getString(
            R.string.normal_bubble_render_summary,
            settings.opacityPercent,
            settings.shrinkPercent
        )
    }

    internal fun updateBubbleFontSettingsButton() {
        val fontSettings = settingsStore.loadBubbleFontSettings()
        binding.bubbleFontSettingsValue.text = if (
            fontSettings.font == BubbleFont.CUSTOM_FILE &&
            fontSettings.customFontFileName.isNotBlank()
        ) {
            fontSettings.customFontFileName
        } else {
            getString(R.string.bubble_font_system_default)
        }
    }

    internal fun updateFloatingBubbleRenderSettingsButton() {
        val settings = settingsStore.loadFloatingBubbleRenderSettings()
        binding.floatingBubbleRenderSettingsValue.text = getString(
            R.string.floating_bubble_render_summary,
            settings.opacityPercent,
            getString(settings.shape.labelRes)
        )
    }

    private fun showEngineSelfCheckDialog() {
        val appContext = requireContext().applicationContext
        binding.engineSelfCheckValue.text = getString(R.string.engine_self_check_checking)
        viewLifecycleOwner.lifecycleScope.launch {
            val report = OfflineEngineSelfCheck.check(appContext)
            if (!isAdded) return@launch
            binding.engineSelfCheckValue.text = getString(
                if (report.allReady) R.string.engine_self_check_status_ready
                else R.string.engine_self_check_status_incomplete
            )
            showEngineSelfCheckReportDialog(report)
        }
    }

    private fun showEngineSelfCheckReportDialog(report: EngineCheckReport) {
        val appContext = requireContext().applicationContext
        val lines = report.items.map { item ->
            getString(
                when {
                    item.ready -> R.string.engine_self_check_component_ready
                    item.required -> R.string.engine_self_check_component_missing
                    else -> R.string.engine_self_check_component_optional
                },
                getString(item.titleRes)
            )
        }.joinToString("\n")
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.settings_engine_self_check_title)
            .setMessage(lines)
            .setPositiveButton(R.string.engine_self_check_warmup) { _, _ ->
                Toast.makeText(requireContext(), R.string.engine_self_check_warming, Toast.LENGTH_SHORT).show()
                viewLifecycleOwner.lifecycleScope.launch {
                    val warmed = OfflineEngineSelfCheck.warmUp(appContext)
                    if (!isAdded) return@launch
                    Toast.makeText(
                        requireContext(),
                        if (warmed) R.string.engine_self_check_warm_done else R.string.engine_self_check_warm_failed,
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
            .setNeutralButton(R.string.engine_self_check_redetect) { _, _ -> showEngineSelfCheckDialog() }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    // Entry methods: each dialog lives in its own class under dialogs/.

    private fun showLogsDialog() = LogsDialog(this, dataController).showLogs()

    private fun showLogFilesDialog() = LogsDialog(this, dataController).showLogFiles()

    private fun showThemeDialog() = ThemeDialog(this, settingsStore).show()

    private fun showLanguageDialog() = LanguageDialog(this, settingsStore).show()


    private fun showReadingDisplayDialog() = ReadingDisplayDialog(this, settingsStore).show()

    private fun showReadingPageAnimationDialog() = ReadingPageAnimationDialog(this, settingsStore).show()

    private fun showBubbleFontSettingsDialog() =
        BubbleFontSettingsDialog(this, settingsStore, dataController).show()

    private fun showNormalBubbleRenderSettingsDialog() =
        NormalBubbleRenderSettingsDialog(this, settingsStore).show()

    private fun showFloatingBubbleRenderSettingsDialog() =
        FloatingBubbleRenderSettingsDialog(this, settingsStore).show()

    private fun showFloatingTranslateSettingsDialog() =
        FloatingTranslateSettingsDialog(this, settingsStore).show()

}
