package com.manga.translate.floating

import com.manga.translate.platform.setScrollableMessage
import com.manga.translate.network.executeWithModelResponseRetries

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.hardware.display.DisplayManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.util.DisplayMetrics
import android.util.TypedValue
import android.view.ContextThemeWrapper
import android.view.Display
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.widget.AppCompatButton
import androidx.appcompat.widget.AppCompatImageView
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.content.getSystemService
import androidx.core.view.isVisible
import com.manga.translate.R
import com.manga.translate.app.MainActivity
import com.manga.translate.detection.PageRegion
import com.manga.translate.detection.detectWithinInsets
import com.manga.translate.detection.PageRegionDetector
import com.manga.translate.detection.mapPageLineRectsToCrop
import com.manga.translate.di.appContainer
import com.manga.translate.model.BubbleSource
import com.manga.translate.model.BubbleTranslation
import com.manga.translate.model.FloatingBallGestureAction
import com.manga.translate.model.TranslationLanguage
import com.manga.translate.model.TranslationResult
import com.manga.translate.model.textOrThrow
import com.manga.translate.network.LlmErrorCode
import com.manga.translate.network.LlmRequestException
import com.manga.translate.network.LlmResponseException
import com.manga.translate.platform.AppLogger
import com.manga.translate.platform.ErrorDialogFormatter
import com.manga.translate.platform.createAlertDialogBuilder
import com.manga.translate.platform.createWithScrollableMessage
import com.manga.translate.platform.showModelErrorDialog
import com.manga.translate.translation.detectVlWithinInsets
import kotlin.math.roundToInt
import kotlin.math.abs
import kotlin.math.ceil
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

class FloatingBallOverlayService : Service() {
    private class ControllerBallView(context: android.content.Context) : FloatingBallView(context) {
        var onPerformClick: (() -> Unit)? = null

        override fun performClick(): Boolean {
            onPerformClick?.invoke()
            return super.performClick()
        }
    }

    private val scope = CoroutineScope(Dispatchers.Main + Job())
    private val appContainer by lazy(LazyThreadSafetyMode.NONE) { applicationContext.appContainer }
    private val settingsStore by lazy(LazyThreadSafetyMode.NONE) { appContainer.settingsStore }
    private val floatingTranslationCacheStore by lazy(LazyThreadSafetyMode.NONE) {
        appContainer.floatingTranslationCacheStore
    }
    private val emptyBubbleCoordinator by lazy(LazyThreadSafetyMode.NONE) {
        appContainer.createFloatingEmptyBubbleCoordinator()
    }
    private val floatingBubbleTranslationCoordinator by lazy(LazyThreadSafetyMode.NONE) {
        appContainer.createFloatingBubbleTranslationCoordinator()
    }
    private val bubbleTextRecognizer by lazy(LazyThreadSafetyMode.NONE) {
        appContainer.bubbleTextRecognizer
    }
    private val llmClient by lazy(LazyThreadSafetyMode.NONE) { appContainer.llmClient }
    private val mainHandler = Handler(Looper.getMainLooper())
    private lateinit var windowManager: FloatingWindowController
    private val captureTranslationSession = FloatingCaptureTranslationSession()
    private var destroyed = false
    private var controllerRoot: LinearLayout? = null
    private var controllerLayoutParams: WindowManager.LayoutParams? = null
    private var controllerPanelWindow: FloatingControllerPanel? = null
    private val controllerThemeContext by lazy { createFloatingControllerContext(this, settingsStore) }
    private var controllerMenuPanel: LinearLayout? = null
    private var controllerBallView: View? = null
    private var detectionOverlayView: FloatingDetectionOverlayView? = null
    private var detectionLayoutParams: WindowManager.LayoutParams? = null
    private val screenTapDetector: FloatingScreenTapDetector by lazy {
        FloatingScreenTapDetector(
            handler = mainHandler,
            touchSlopPx = 3f * resources.displayMetrics.density,
            doubleTapTimeoutMs = ViewConfiguration.getDoubleTapTimeout().toLong(),
            longPressTimeoutMs = ViewConfiguration.getLongPressTimeout().toLong(),
            actions = {
                val settings = settingsStore.loadFloatingTranslateApiSettings()
                FloatingTapActions(
                    single = settings.singleTapAction,
                    double = settings.doubleTapAction,
                    longPress = settings.longPressAction
                )
            },
            onAction = { action ->
                val menuPanel = controllerMenuPanel
                if (action == FloatingBallGestureAction.CLEAR_SCREEN && menuPanel != null) {
                    performFloatingBallGestureAction(action, menuPanel)
                }
            }
        )
    }
    private val recognitionCaptureMutex = Mutex()
    private val screenCaptureSession by lazy {
        ProjectionCaptureSession(applicationContext) {
            if (!destroyed) {
                clearCurrentSession()
                releaseProjection()
                Toast.makeText(
                    this@FloatingBallOverlayService,
                    R.string.floating_capture_not_ready,
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }
    private var pageRegionDetector: PageRegionDetector? = null
    private val displayManager by lazy(LazyThreadSafetyMode.NONE) {
        getSystemService(DisplayManager::class.java)
    }
    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = Unit

        override fun onDisplayRemoved(displayId: Int) = Unit

        override fun onDisplayChanged(displayId: Int) {
            if (displayId == Display.DEFAULT_DISPLAY) {
                handleDisplayMetricsChange()
            }
        }
    }
    @Volatile
    private var lastKnownDisplayMetrics: DisplayMetrics? = null
    private var detectJob: Job?
        get() = captureTranslationSession.job
        set(value) { captureTranslationSession.job = value }
    private var editMenuGroup: View? = null
    private var swipeTranslateButton: View? = null
    private var addBubbleButton: TextView? = null
    private var confirmEditButton: View? = null
    private var cancelEditButton: View? = null
    private var primaryMenuGroup: View? = null
    private var normalMenuGroup: View? = null
    private var resultActionsGroup: View? = null
    private var displayToggleTileLabel: TextView? = null
    private var progressStatusView: TextView? = null
    private var menuHeaderSubtitle: TextView? = null
    private var translateNowLabel: TextView? = null
    private var ballSnapAnimator: android.animation.ValueAnimator? = null
    private var currentSession: TranslationResult?
        get() = captureTranslationSession.result
        set(value) { captureTranslationSession.result = value }
    private val bitmapController get() = captureTranslationSession.bitmaps
    private val editConfirmCoordinator by lazy(LazyThreadSafetyMode.NONE) {
        EditConfirmCoordinator(
            emptyBubbleCoordinator = emptyBubbleCoordinator,
            settingsStore = settingsStore,
            localModelMemoryManager = appContainer.localModelMemoryManager,
            retryCount = FLOATING_TRANSLATE_RETRY_COUNT,
            floatPromptAsset = FLOAT_PROMPT_ASSET,
            floatVlPromptAsset = FLOAT_VL_PROMPT_ASSET,
            maxVlConcurrency = MAX_FLOATING_TASK_CONCURRENCY
        )
    }
    private var autoCloseCheckJob: Job? = null
    private var blankBubbleErrorDialog: AlertDialog? = null
    private var translationRegionDialog: android.app.Dialog? = null
    private var localModelReleaseCallback: AutoCloseable? = null
    private var activeTranslationLanguage: TranslationLanguage? = null
    private val hideProgressStatusRunnable = Runnable {
        progressStatusView?.visibility = View.GONE
        updateControllerPanel()
    }
    private val autoCloseCheckRunnable = object : Runnable {
        override fun run() {
            if (!shouldRunAutoCloseDetection()) return
            if (autoCloseCheckJob?.isActive == true) {
                mainHandler.postDelayed(this, AUTO_CLOSE_SCREEN_CHECK_INTERVAL_MS)
                return
            }
            autoCloseCheckJob = scope.launch(Dispatchers.Default) {
                try {
                    val changed = detectScreenChangeAgainstReference()
                    withContext(Dispatchers.Main) {
                        if (changed) {
                            AppLogger.log("FloatingOCR", "Auto close triggered by screen change")
                            clearCurrentSession()
                        } else {
                            scheduleNextAutoCloseCheck()
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    AppLogger.log("FloatingOCR", "Auto close screen check failed", e)
                    withContext(Dispatchers.Main) {
                        scheduleNextAutoCloseCheck()
                    }
                }
            }
        }
    }
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        scope.launch {
            settingsStore.settingsVersion.collect {
                detectionOverlayView?.setFloatingBubbleRenderSettings(settingsStore.loadFloatingBubbleRenderSettings())
                refreshDetectionOverlayTouchability()
            }
        }
        displayManager.registerDisplayListener(displayListener, mainHandler)
        localModelReleaseCallback = appContainer.localModelMemoryManager.registerReleaseCallback {
            pageRegionDetector?.releaseLoadedDetectors()
            pageRegionDetector = null
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        AppLogger.log("FloatingOCR", "Service onStartCommand action=${intent?.action ?: "null"}")
        if (intent?.action == ACTION_STOP) {
            AppLogger.log("FloatingOCR", "Received stop action")
            stopSelf()
            return START_NOT_STICKY
        }
        if (!canDrawOverlays()) {
            AppLogger.log("FloatingOCR", "Overlay permission missing, stop service")
            stopSelf()
            return START_NOT_STICKY
        }
        val action = intent?.action
        if (action != ACTION_START && !screenCaptureSession.isReady()) {
            AppLogger.log("FloatingOCR", "Reject sticky restart without projection state")
            stopSelf()
            return START_NOT_STICKY
        }
        ensureForeground()
        ensureWindowManager()
        if (detectionOverlayView == null) {
            showDetectionOverlay()
        }
        if (controllerRoot == null) {
            showControllerOverlay()
        }
        if (action == ACTION_START) {
            val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Int.MIN_VALUE)
            val data = intent.getParcelableIntentExtraCompat(EXTRA_RESULT_DATA)
            activeTranslationLanguage = (intent.getStringExtra(EXTRA_LANGUAGE)?.let {
                TranslationLanguage.fromPref(it)
            } ?: defaultFloatingTranslationLanguage()).let { requested ->
                val supported = TranslationLanguage.supportedForFloating(
                    settingsStore.loadOcrApiSettings().useLocalOcr
                )
                (requested.takeIf { it in supported } ?: defaultFloatingTranslationLanguage())
                    .also { settingsStore.saveFloatingTranslateLanguage(it) }
            }
            if (resultCode != Int.MIN_VALUE && data != null) {
                AppLogger.log("FloatingOCR", "Prepare projection from start intent")
                prepareProjection(resultCode, data)
            } else {
                AppLogger.log("FloatingOCR", "Start intent missing projection extras")
                stopSelf()
                return START_NOT_STICKY
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        destroyed = true
        captureTranslationSession.close()
        if (this::windowManager.isInitialized) windowManager.close()
        translationRegionDialog?.dismiss()
        translationRegionDialog = null
        displayManager.unregisterDisplayListener(displayListener)
        detectJob?.cancel()
        autoCloseCheckJob?.cancel()
        mainHandler.removeCallbacks(autoCloseCheckRunnable)
        mainHandler.removeCallbacks(hideProgressStatusRunnable)
        blankBubbleErrorDialog?.dismiss()
        blankBubbleErrorDialog = null
        localModelReleaseCallback?.close()
        localModelReleaseCallback = null
        clearCurrentSession()
        releaseProjection()
        removeOverlay()
        scope.cancel()
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    private suspend fun recognizeFloatingBubbleText(
        crop: Bitmap,
        language: TranslationLanguage,
        bubbleSource: BubbleSource,
        detectedLineRects: List<RectF>? = null
    ): String = withContext(Dispatchers.Default) {
        val ocrSettings = settingsStore.loadOcrApiSettings()
        val resolvedLanguage = TranslationLanguage.resolveForOcr(language, ocrSettings.useLocalOcr)
        bubbleTextRecognizer.recognizeCrop(
            crop = crop,
            language = resolvedLanguage,
            useLocalOcr = ocrSettings.useLocalOcr && resolvedLanguage.supportsLocalOcr(),
            logTag = "FloatingOCR",
            bubbleSource = bubbleSource,
            detectedLineRects = detectedLineRects
        ).textOrThrow()
    }

    private fun currentTranslationLanguage(): TranslationLanguage {
        return activeTranslationLanguage ?: defaultFloatingTranslationLanguage()
    }

    private fun defaultFloatingTranslationLanguage(): TranslationLanguage {
        val useLocalOcr = settingsStore.loadOcrApiSettings().useLocalOcr
        val supported = TranslationLanguage.supportedForFloating(useLocalOcr)
        return settingsStore.loadFloatingTranslateLanguage()
            ?.takeIf { it in supported }
            ?: TranslationLanguage.resolveForOcr(TranslationLanguage.JA_TO_ZH, useLocalOcr)
                .takeIf { it in supported }
            ?: supported.first()
    }

    private fun advanceDetectionGeneration(): Long {
        editConfirmCoordinator.acknowledgeConfirmEnded()
        return captureTranslationSession.advance()
    }

    private fun isDetectionGenerationCurrent(generation: Long): Boolean {
        return captureTranslationSession.isCurrent(generation)
    }

    private suspend fun runOnMainForDetectionGeneration(
        generation: Long,
        block: () -> Unit
    ) {
        withContext(Dispatchers.Main) {
            if (isDetectionGenerationCurrent(generation)) {
                block()
            }
        }
    }

    private fun canDrawOverlays(): Boolean {
        return Settings.canDrawOverlays(this)
    }

    private fun ensureForeground() {
        val manager = getSystemService<NotificationManager>() ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.floating_service_channel),
                NotificationManager.IMPORTANCE_LOW
            )
            manager.createNotificationChannel(channel)
        }
        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_translate)
            .setContentTitle(getString(R.string.floating_service_title))
            .setContentText(getString(R.string.floating_service_message))
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun showControllerOverlay() {
        ensureWindowManager()
        val density = resources.displayMetrics.density
        val ballSize = (FloatingBallView.VIEW_SIZE_DP * density).toInt()
        val margin = (8f * density).toInt()
        val screenWidth = resources.displayMetrics.widthPixels
        val screenHeight = resources.displayMetrics.heightPixels
        val menuWidth = minOf(
            (236f * density).toInt(),
            (screenWidth - ballSize - margin * 3).coerceAtLeast((176f * density).toInt())
        )
        val menuButtonWidth = menuWidth
        val savedBallPosition = settingsStore.loadFloatingBallPosition()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
        val panelRoot = LinearLayout(controllerThemeContext).apply {
            orientation = LinearLayout.VERTICAL
        }
        val progressView = TextView(this).apply {
            textSize = 12f
            gravity = Gravity.CENTER
            setTextColor(0xFFFFFFFF.toInt())
            setLineSpacing(2f * density, 1f)
            setPadding(
                (12f * density).toInt(),
                (7f * density).toInt(),
                (12f * density).toInt(),
                (7f * density).toInt()
            )
            background = GradientDrawable().apply {
                cornerRadius = 20f * density
                setColor(0xF21A1512.toInt())
                setStroke((1f * density).toInt().coerceAtLeast(1), 0x33FFF6EC)
            }
            visibility = View.GONE
        }
        val floatingBall = ControllerBallView(controllerThemeContext).apply {
            isClickable = true
            isFocusable = true
            elevation = 10f * density
            contentDescription = getString(R.string.quick_floating)
        }

        panelRoot.addView(
            progressView,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = (4f * density).toInt()
            }
        )
        val menuPanel = LinearLayout(controllerThemeContext).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_menu_card)
            setPadding(
                (6f * density).toInt(),
                (6f * density).toInt(),
                (6f * density).toInt(),
                (6f * density).toInt()
            )
            elevation = 8f * density
            visibility = View.GONE
        }
        menuPanel.addView(createMenuHeader())

        val primaryGroup = LinearLayout(controllerThemeContext).apply {
            orientation = LinearLayout.VERTICAL
        }
        val translateNowRow = createMenuRow(
            iconRes = R.drawable.ic_translate_rounded,
            label = getString(R.string.overlay_translate_screen_button),
            primary = true
        ) {
            handlePrimaryMenuAction()
        }
        translateNowLabel = translateNowRow.label
        primaryGroup.addView(translateNowRow.root)

        val resultActions = createResultActionsGroup()
        resultActionsGroup = resultActions.root
        displayToggleTileLabel = resultActions.toggleLabel

        val normalGroup = LinearLayout(controllerThemeContext).apply {
            orientation = LinearLayout.VERTICAL
        }
        val swipeTranslateMenuButton = createMenuRow(
            iconRes = R.drawable.ic_gesture,
            label = getString(R.string.overlay_swipe_translate_button)
        ) {
            controllerMenuPanel?.let { setMenuVisibility(it, false) }
            startSwipeTranslateMode()
        }
        swipeTranslateButton = swipeTranslateMenuButton.root
        val regionRow = createMenuRow(
            iconRes = R.drawable.ic_region,
            label = getString(R.string.floating_detection_region_title)
        ) {
            controllerMenuPanel?.let { setMenuVisibility(it, false) }
            showTranslationRegionDialog()
        }
        val settingsRow = createMenuRow(
            iconRes = R.drawable.ic_tab_settings,
            label = getString(R.string.floating_menu_open_settings)
        ) {
            controllerMenuPanel?.let { setMenuVisibility(it, false) }
            openAppSettingsTab()
        }
        val exitRow = createMenuRow(
            iconRes = R.drawable.ic_close,
            label = getString(R.string.overlay_exit_button),
            destructive = true
        ) { stopSelf() }
        normalGroup.addView(swipeTranslateMenuButton.root)
        normalGroup.addView(regionRow.root)
        normalGroup.addView(settingsRow.root)
        normalGroup.addView(createMenuDivider())
        normalGroup.addView(exitRow.root)

        val editGroup = LinearLayout(controllerThemeContext).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
        }
        val addRow = createMenuRow(
            iconRes = R.drawable.ic_add,
            label = getString(R.string.overlay_add_bubble_button)
        ) {
            controllerMenuPanel?.let { setMenuVisibility(it, false) }
            toggleCreateBubbleMode()
        }
        addBubbleButton = addRow.label
        val confirmRow = createMenuRow(
            iconRes = R.drawable.ic_check,
            label = getString(R.string.overlay_confirm_button),
            primary = true
        ) {
            controllerMenuPanel?.let { setMenuVisibility(it, false) }
            confirmEditSession()
        }
        confirmEditButton = confirmRow.root
        val cancelRow = createMenuRow(
            iconRes = R.drawable.ic_close,
            label = getString(R.string.overlay_cancel_button)
        ) {
            controllerMenuPanel?.let { setMenuVisibility(it, false) }
            cancelEditSession()
        }
        cancelEditButton = cancelRow.root
        editGroup.addView(addRow.root)
        editGroup.addView(confirmRow.root)
        editGroup.addView(cancelRow.root)

        primaryMenuGroup = primaryGroup
        normalMenuGroup = normalGroup
        editMenuGroup = editGroup

        menuPanel.addView(primaryGroup)
        menuPanel.addView(resultActions.root)
        menuPanel.addView(normalGroup)
        menuPanel.addView(editGroup)

        val menuScroll = object : android.widget.ScrollView(this) {
            override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
                val limit = (resources.displayMetrics.heightPixels * 0.6f).toInt()
                val available = if (View.MeasureSpec.getMode(heightMeasureSpec) == View.MeasureSpec.UNSPECIFIED) {
                    limit
                } else {
                    minOf(limit, View.MeasureSpec.getSize(heightMeasureSpec))
                }
                super.onMeasure(widthMeasureSpec,
                    View.MeasureSpec.makeMeasureSpec(available, View.MeasureSpec.AT_MOST))
            }
        }.apply {
            isVerticalScrollBarEnabled = false
            clipToPadding = false
            addView(menuPanel, android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                android.widget.FrameLayout.LayoutParams.WRAP_CONTENT))
        }
        panelRoot.addView(
            menuScroll,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = (4f * density).toInt()
            }
        )
        root.addView(
            floatingBall,
            LinearLayout.LayoutParams(ballSize, ballSize)
        )

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.LEFT
            val maxBallX = (screenWidth - ballSize - margin).coerceAtLeast(0)
            val maxBallY = (screenHeight - ballSize - margin).coerceAtLeast(0)
            x = savedBallPosition?.first?.coerceIn(0, maxBallX) ?: maxBallX
            y = savedBallPosition?.second?.coerceIn(0, maxBallY) ?: (180f * density).toInt().coerceIn(0, maxBallY)
        }

        attachBallGesture(floatingBall, menuPanel, params)
        windowManager.addView(root, params)
        AppLogger.log("FloatingOCR", "Controller overlay added")
        controllerRoot = root
        controllerLayoutParams = params
        controllerMenuPanel = menuPanel
        controllerBallView = floatingBall
        progressStatusView = progressView
        controllerPanelWindow = FloatingControllerPanel(
            windowManager, root, panelRoot, params, menuButtonWidth
        )
        updateEditButtons()
        root.viewTreeObserver.addOnGlobalLayoutListener { updateControllerPanel() }
    }

    private fun updateControllerPanel() {
        controllerPanelWindow?.update(
            controllerMenuPanel?.isVisible == true || progressStatusView?.isVisible == true
        )
    }

    private fun showDetectionOverlay() {
        ensureWindowManager()
        val overlay = FloatingDetectionOverlayView(this)
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
        val policy = resolveDetectionWindowPolicy()
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            type,
            buildDetectionFlags(policy),
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 0
            y = 0
            alpha = policy.alpha
        }
        overlay.setFloatingBubbleRenderSettings(settingsStore.loadFloatingBubbleRenderSettings())
        overlay.setEditMode(editConfirmCoordinator.isEditing)
        overlay.setCreateBubbleMode(editConfirmCoordinator.createBubbleModeEnabled)
        overlay.onBubblesChanged = { bubbles ->
            val session = currentSession
            if (session != null) {
                currentSession = session.copy(bubbles = bubbles)
            }
        }
        overlay.onBubbleDelete = { bubbleId ->
            val session = currentSession
            if (session != null) {
                currentSession = session.copy(bubbles = session.bubbles.filterNot { it.id == bubbleId })
                syncOverlaySession()
            }
        }
        overlay.onManualBubbleCreated = { rect ->
            appendManualBubble(rect)
        }
        overlay.onEditDirtyChanged = { dirty ->
            editConfirmCoordinator.setDirty(dirty)
            updateEditButtons()
        }
        overlay.onCreateBubbleTouchActiveChanged = { active ->
            setFloatingBallHidden(active)
        }
        windowManager.addView(overlay, params)
        AppLogger.log("FloatingOCR", "Detection overlay added")
        detectionOverlayView = overlay
        detectionLayoutParams = params
        syncOverlaySession()
    }

    private fun ensureWindowManager() {
        if (!this::windowManager.isInitialized) {
            windowManager = FloatingWindowController(getSystemService(WINDOW_SERVICE) as WindowManager)
        }
    }

    private fun resolveDetectionWindowPolicy(): DetectionOverlayWindowPolicy {
        val hasVisibleBubbles = currentSession?.bubbles?.isNotEmpty() == true &&
            (settingsStore.loadFloatingTranslationVisible() || editConfirmCoordinator.isEditing)
        return DetectionOverlayWindowPolicy.resolve(
            mode = settingsStore.loadFloatingTranslateApiSettings().effectiveOverlayMode(),
            isEditing = editConfirmCoordinator.isEditing,
            hasBubbles = hasVisibleBubbles
        )
    }

    private fun buildDetectionFlags(policy: DetectionOverlayWindowPolicy): Int {
        var flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
        if (!policy.touchable) {
            flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        }
        return flags
    }

    private fun showProgressStatus(messageResId: Int, autoHide: Boolean = false) {
        showProgressStatus(getString(messageResId), autoHide)
    }

    private fun showProgressStatus(message: String, autoHide: Boolean = false) {
        val statusView = progressStatusView ?: return
        mainHandler.removeCallbacks(hideProgressStatusRunnable)
        statusView.text = message
        statusView.visibility = View.VISIBLE
        updateControllerPanel()
        if (autoHide) {
            mainHandler.postDelayed(hideProgressStatusRunnable, FLOATING_PROGRESS_HIDE_DELAY_MS)
        }
    }

    private fun setFloatingBallHidden(hidden: Boolean) {
        controllerBallView?.visibility = if (hidden) View.INVISIBLE else View.VISIBLE
        if (hidden) {
            controllerMenuPanel?.visibility = View.GONE
        }
        updateControllerPanel()
    }

    private fun ensureControllerOnTop() {
        val root = controllerRoot ?: return
        val params = controllerLayoutParams ?: return
        try {
            controllerPanelWindow?.detach()
            windowManager.removeView(root)
            windowManager.addView(root, params)
            // Re-adding the anchor window invalidates its measured screen location until the
            // next traversal; reposition the detached panel once the new bounds are available.
            root.postDelayed({
                if (controllerRoot === root) updateControllerPanel()
            }, 48L)
        } catch (e: Exception) {
            AppLogger.log("FloatingOCR", "ensureControllerOnTop failed", e)
        }
    }

    private fun updateEditButtons() {
        val isEditing = editConfirmCoordinator.isEditing
        primaryMenuGroup?.visibility = if (isEditing) View.GONE else View.VISIBLE
        normalMenuGroup?.visibility = if (isEditing) View.GONE else View.VISIBLE
        editMenuGroup?.visibility = if (isEditing) View.VISIBLE else View.GONE
        swipeTranslateButton?.visibility = if (isEditing) View.GONE else View.VISIBLE
        addBubbleButton?.visibility = if (isEditing) View.VISIBLE else View.GONE
        confirmEditButton?.visibility = if (isEditing) View.VISIBLE else View.GONE
        cancelEditButton?.visibility = if (isEditing) View.VISIBLE else View.GONE
        addBubbleButton?.isEnabled = isEditing && currentSession != null
        confirmEditButton?.isEnabled = isEditing && currentSession != null
        cancelEditButton?.isEnabled = isEditing
        addBubbleButton?.alpha = if (addBubbleButton?.isEnabled == true) 1f else 0.5f
        confirmEditButton?.alpha = if (confirmEditButton?.isEnabled == true) 1f else 0.5f
        cancelEditButton?.alpha = if (cancelEditButton?.isEnabled == true) 1f else 0.5f
        addBubbleButton?.text = if (editConfirmCoordinator.createBubbleModeEnabled) {
            getString(R.string.overlay_add_bubble_mode_active)
        } else {
            getString(R.string.overlay_add_bubble_button)
        }
        updateSessionUi()
        updateControllerPanel()
    }

    private fun hasDisplayableSession(): Boolean =
        currentSession?.bubbles?.any {
            it.translatedText.isNotBlank() || it.originalText.isNotBlank()
        } == true

    private fun isTranslationBusy(): Boolean =
        detectJob?.isActive == true ||
            (controllerBallView as? FloatingBallView)?.state == FloatingBallView.State.BUSY

    private fun finishDetectionJob(runningJob: Job?) {
        if (detectJob !== runningJob) return
        detectJob = null
        val ballState = (controllerBallView as? FloatingBallView)?.state
        if (ballState == FloatingBallView.State.BUSY) {
            updateBallState(FloatingBallView.State.IDLE)
        } else {
            updateSessionUi()
        }
    }

    private fun updateSessionUi() {
        val hasResult = hasDisplayableSession()
        val busy = isTranslationBusy()
        val showTranslation = settingsStore.loadFloatingTranslationVisible()
        val ball = controllerBallView as? FloatingBallView
        val display = when {
            !hasResult -> FloatingBallView.SessionDisplay.NONE
            showTranslation -> FloatingBallView.SessionDisplay.TRANSLATION
            else -> FloatingBallView.SessionDisplay.ORIGINAL
        }
        ball?.sessionDisplay = display
        ball?.contentDescription = getString(
            when {
                busy -> R.string.floating_ball_desc_busy
                editConfirmCoordinator.isEditing -> R.string.floating_ball_desc_editing
                display == FloatingBallView.SessionDisplay.TRANSLATION ->
                    R.string.floating_ball_desc_translation
                display == FloatingBallView.SessionDisplay.ORIGINAL ->
                    R.string.floating_ball_desc_original
                else -> R.string.floating_ball_desc_idle
            }
        )
        menuHeaderSubtitle?.text = getString(
            when {
                editConfirmCoordinator.isEditing -> R.string.floating_menu_edit_hint
                busy -> R.string.floating_menu_busy_hint
                hasResult -> R.string.floating_menu_session_hint
                else -> R.string.floating_menu_idle_hint
            }
        )
        translateNowLabel?.text = getString(
            when {
                busy -> R.string.floating_cancel_translation_button
                hasResult -> R.string.overlay_retranslate_screen_button
                else -> R.string.overlay_translate_screen_button
            }
        )
        resultActionsGroup?.visibility =
            if (hasResult && !editConfirmCoordinator.isEditing && !busy) View.VISIBLE else View.GONE
        displayToggleTileLabel?.text = getString(
            if (showTranslation) R.string.floating_action_show_original
            else R.string.floating_action_show_translation
        )
    }

    private fun updateFloatingBallPressedState(
        target: ControllerBallView,
        pressed: Boolean
    ) {
        target.setPressScale(if (pressed) 0.9f else 1f)
    }

    private fun updateBallState(state: FloatingBallView.State) {
        (controllerBallView as? FloatingBallView)?.state = state
        updateSessionUi()
    }

    private fun openAppSettingsTab() {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(MainActivity.EXTRA_OPEN_SETTINGS_TAB, true)
        }
        try {
            startActivity(intent)
        } catch (e: Exception) {
            AppLogger.log("FloatingOCR", "Open settings tab failed", e)
        }
    }

    private fun createMenuHeader(): View {
        val density = resources.displayMetrics.density
        val textColor = resolveFloatingMenuColor(R.attr.dialogTextColor, 0xFF26221E.toInt())
        val muted = resolveFloatingMenuColor(R.attr.mutedTextColor, 0xFF6E675F.toInt())
        val primaryAction = ContextCompat.getColor(controllerThemeContext, R.color.primary_action)
        val primaryActionEnd = ContextCompat.getColor(controllerThemeContext, R.color.primary_action_end)
        val header = LinearLayout(controllerThemeContext).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(
                (8f * density).toInt(),
                (8f * density).toInt(),
                (8f * density).toInt(),
                (10f * density).toInt()
            )
        }
        val badge = TextView(controllerThemeContext).apply {
            text = getString(R.string.floating_menu_badge)
            textSize = 14f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(0xFFFFFFFF.toInt())
            gravity = Gravity.CENTER
            includeFontPadding = false
            background = GradientDrawable().apply {
                cornerRadius = 10f * density
                colors = intArrayOf(primaryAction, primaryActionEnd)
            }
            layoutParams = LinearLayout.LayoutParams((32f * density).toInt(), (32f * density).toInt())
        }
        val column = LinearLayout(controllerThemeContext).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            ).apply {
                marginStart = (10f * density).toInt()
            }
        }
        column.addView(TextView(controllerThemeContext).apply {
            text = getString(R.string.app_name)
            textSize = 14f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(textColor)
            includeFontPadding = false
        })
        val subtitle = TextView(controllerThemeContext).apply {
            text = getString(R.string.floating_menu_idle_hint)
            textSize = 11f
            setTextColor(muted)
            includeFontPadding = false
            maxLines = 3
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = (2f * density).toInt()
            }
        }
        menuHeaderSubtitle = subtitle
        column.addView(subtitle)
        header.addView(badge)
        header.addView(column)
        return header
    }

    private fun roundedMenuBackground(color: Int, radiusDp: Float): GradientDrawable =
        GradientDrawable().apply {
            cornerRadius = radiusDp * resources.displayMetrics.density
            setColor(color)
        }

    private fun withMenuAlpha(color: Int, alpha: Int): Int =
        (color and 0x00FFFFFF) or ((alpha and 0xFF) shl 24)

    private class MenuRow(
        val root: LinearLayout,
        val label: TextView,
        val state: TextView
    )

    private fun createMenuRow(
        @DrawableRes iconRes: Int,
        label: CharSequence,
        primary: Boolean = false,
        destructive: Boolean = false,
        showState: Boolean = false,
        onClick: () -> Unit
    ): MenuRow {
        val density = resources.displayMetrics.density
        val menuContext = controllerThemeContext
        val accent = resolveFloatingMenuColor(android.R.attr.colorAccent, 0xFFA24C3B.toInt())
        val error = resolveFloatingMenuColor(android.R.attr.colorError, 0xFFC24136.toInt())
        val textColor = resolveFloatingMenuColor(R.attr.dialogTextColor, 0xFF26221E.toInt())
        val iconColor = when {
            primary -> 0xFFFFFFFF.toInt()
            destructive -> error
            else -> accent
        }
        val root = LinearLayout(menuContext).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = (46f * density).toInt()
            setPadding(
                (8f * density).toInt(),
                (6f * density).toInt(),
                (8f * density).toInt(),
                (6f * density).toInt()
            )
            isClickable = true
            isFocusable = true
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            if (primary) {
                background = ContextCompat.getDrawable(menuContext, R.drawable.bg_menu_primary)
                (layoutParams as LinearLayout.LayoutParams).bottomMargin = (4f * density).toInt()
            } else {
                val mask = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 12f * density
                    setColor(0xFFFFFFFF.toInt())
                }
                background = RippleDrawable(
                    ColorStateList.valueOf(withMenuAlpha(accent, 38)),
                    null,
                    mask
                )
            }
            setOnClickListener { onClick() }
        }
        val iconTileColor = when {
            primary -> withMenuAlpha(0xFFFFFFFF.toInt(), 40)
            destructive -> withMenuAlpha(error, 30)
            else -> withMenuAlpha(accent, 28)
        }
        val tileSize = (30f * density).toInt()
        val icon = AppCompatImageView(menuContext).apply {
            layoutParams = LinearLayout.LayoutParams(tileSize, tileSize)
            setPadding(
                (6f * density).toInt(),
                (6f * density).toInt(),
                (6f * density).toInt(),
                (6f * density).toInt()
            )
            setImageResource(iconRes)
            imageTintList = ColorStateList.valueOf(iconColor)
            scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
            background = roundedMenuBackground(iconTileColor, 10f)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        val labelView = TextView(menuContext).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = (10f * density).toInt()
            }
            text = label
            textSize = 14f
            setTextColor(if (primary) 0xFFFFFFFF.toInt() else if (destructive) error else textColor)
            if (primary) setTypeface(typeface, android.graphics.Typeface.BOLD)
            includeFontPadding = false
            maxLines = 2
        }
        val stateView = TextView(menuContext).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginStart = (6f * density).toInt()
            }
            textSize = 11f
            gravity = Gravity.CENTER
            includeFontPadding = false
            visibility = if (showState) View.VISIBLE else View.GONE
        }
        root.addView(icon)
        root.addView(labelView)
        root.addView(stateView)
        return MenuRow(root, labelView, stateView)
    }

    private class ActionTile(val root: View, val label: TextView)

    private class ResultActionsGroup(val root: LinearLayout, val toggleLabel: TextView)

    private fun createResultActionsGroup(): ResultActionsGroup {
        val density = resources.displayMetrics.density
        val container = LinearLayout(controllerThemeContext).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(
                (8f * density).toInt(),
                (2f * density).toInt(),
                (8f * density).toInt(),
                (8f * density).toInt()
            )
            visibility = View.GONE
        }
        val toggle = createResultActionTile(
            iconRes = R.drawable.ic_eye,
            label = getString(R.string.floating_action_show_original)
        ) {
            controllerMenuPanel?.let { setMenuVisibility(it, false) }
            setTranslationDisplay(!settingsStore.loadFloatingTranslationVisible())
        }
        val edit = createResultActionTile(
            iconRes = R.drawable.ic_edit,
            label = getString(R.string.floating_action_edit)
        ) {
            controllerMenuPanel?.let { setMenuVisibility(it, false) }
            toggleEditMode()
        }
        val clear = createResultActionTile(
            iconRes = R.drawable.ic_close,
            label = getString(R.string.floating_action_clear)
        ) {
            controllerMenuPanel?.let { setMenuVisibility(it, false) }
            clearSessionWithFeedback()
        }
        val gap = (6f * density).toInt()
        container.addView(toggle.root, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = gap
        })
        container.addView(edit.root, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = gap
        })
        container.addView(clear.root, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        return ResultActionsGroup(container, toggle.label)
    }

    private fun createResultActionTile(
        @DrawableRes iconRes: Int,
        label: CharSequence,
        onClick: () -> Unit
    ): ActionTile {
        val density = resources.displayMetrics.density
        val menuContext = controllerThemeContext
        val accent = resolveFloatingMenuColor(android.R.attr.colorAccent, 0xFFA24C3B.toInt())
        val textColor = resolveFloatingMenuColor(R.attr.dialogTextColor, 0xFF26221E.toInt())
        val tileColor = resolveFloatingMenuColor(R.attr.surfaceAltColor, 0xFFEEE8DC.toInt())
        val root = LinearLayout(menuContext).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            minimumHeight = (58f * density).toInt()
            setPadding(
                (3f * density).toInt(),
                (8f * density).toInt(),
                (3f * density).toInt(),
                (6f * density).toInt()
            )
            isClickable = true
            isFocusable = true
            contentDescription = label
            background = RippleDrawable(
                ColorStateList.valueOf(withMenuAlpha(accent, 34)),
                roundedMenuBackground(tileColor, 12f),
                roundedMenuBackground(0xFFFFFFFF.toInt(), 12f)
            )
            setOnClickListener { onClick() }
        }
        val icon = AppCompatImageView(menuContext).apply {
            layoutParams = LinearLayout.LayoutParams(
                (19f * density).toInt(),
                (19f * density).toInt()
            )
            setImageResource(iconRes)
            imageTintList = ColorStateList.valueOf(accent)
            scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        val labelView = TextView(menuContext).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = (4f * density).toInt()
            }
            text = label
            textSize = 11f
            gravity = Gravity.CENTER
            maxLines = 2
            includeFontPadding = false
            setTextColor(textColor)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        root.addView(icon)
        root.addView(labelView)
        return ActionTile(root, labelView)
    }

    private fun createMenuDivider(): View {
        val density = resources.displayMetrics.density
        val outline = resolveFloatingMenuColor(R.attr.outlineColor, 0xFFDED6C8.toInt())
        return View(controllerThemeContext).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (1f * density).toInt().coerceAtLeast(1)
            ).apply {
                marginStart = (12f * density).toInt()
                marginEnd = (12f * density).toInt()
                topMargin = (4f * density).toInt()
                bottomMargin = (4f * density).toInt()
            }
            setBackgroundColor(outline)
            alpha = 0.65f
        }
    }

    private fun resolveFloatingMenuColor(attrRes: Int, fallback: Int): Int {
        val typedValue = TypedValue()
        return if (controllerThemeContext.theme.resolveAttribute(attrRes, typedValue, true)) {
            if (typedValue.resourceId != 0) {
                ContextCompat.getColor(this, typedValue.resourceId)
            } else {
                typedValue.data
            }
        } else {
            fallback
        }
    }

    private fun handlePrimaryMenuAction() {
        controllerMenuPanel?.let { setMenuVisibility(it, false) }
        if (isTranslationBusy()) {
            cancelActiveTranslation()
        } else {
            runTextDetection()
        }
    }

    private fun cancelActiveTranslation() {
        advanceDetectionGeneration()
        val runningJob = detectJob
        detectJob = null
        runningJob?.cancel()
        mainHandler.removeCallbacks(hideProgressStatusRunnable)
        progressStatusView?.visibility = View.GONE
        updateBallState(FloatingBallView.State.IDLE)
        updateEditButtons()
        updateAutoCloseDetectionState()
        showProgressStatus(R.string.floating_translation_cancelled_feedback, autoHide = true)
    }

    private fun clearSessionWithFeedback() {
        val hadSession = currentSession != null || isTranslationBusy()
        clearCurrentSession()
        if (hadSession) {
            showProgressStatus(R.string.floating_session_cleared_feedback, autoHide = true)
        }
    }

    private fun toggleEditMode() {
        if (editConfirmCoordinator.isEditing) {
            cancelEditSession()
            controllerMenuPanel?.let { setMenuVisibility(it, false) }
            return
        }
        if (!enterEditMode()) {
            Toast.makeText(this, R.string.overlay_edit_requires_detection, Toast.LENGTH_SHORT).show()
        }
    }

    private fun enterEditMode(showToast: Boolean = true): Boolean {
        val session = currentSession ?: return false
        editConfirmCoordinator.beginEdit(session)
        // Keep the page unobstructed while boxes are dragged or removed.
        setFloatingBallHidden(false)
        detectionOverlayView?.setEditMode(true)
        detectionOverlayView?.setCreateBubbleMode(false)
        applyTranslationVisibility()
        refreshDetectionOverlayTouchability()
        updateAutoCloseDetectionState()
        updateEditButtons()
        if (showToast) {
            Toast.makeText(this, R.string.overlay_edit_mode_enabled, Toast.LENGTH_SHORT).show()
        }
        return true
    }

    /** Hide all of our content, including old translations, before requesting a fresh frame. */
    private suspend fun captureRecognitionScreen(): Bitmap? =
        recognitionCaptureMutex.withLock {
            withContext(Dispatchers.Main) {
                var restoreVisibility: (() -> Unit)? = null
                try {
                    val bitmap = screenCaptureSession.captureCurrentScreen(
                        timeoutMs = 1500L,
                        requireFreshFrame = true,
                        prepareFreshFrame = {
                            restoreVisibility = windowManager.hideForCapture()
                            // Let the compositor replace the frame containing our overlays.
                            delay(150)
                        }
                    ) ?: return@withContext null
                    if (CaptureContentGuard.isProbablyProtected(bitmap)) {
                        bitmapController.releaseBitmap(bitmap)
                        throw ProtectedScreenCaptureException()
                    }
                    bitmap
                } finally {
                    withContext(NonCancellable + Dispatchers.Main) {
                        restoreVisibility?.invoke()
                    }
                }
            }
        }

    /** Keep system status/navigation bars out of full-screen floating OCR by default. */
    private fun systemBarInsetPercents(bitmap: Bitmap): Pair<Int, Int> {
        if (bitmap.height <= 0) return 0 to 0
        val density = resources.displayMetrics.density
        val statusResId = resources.getIdentifier("status_bar_height", "dimen", "android")
        val statusPx = if (statusResId > 0) {
            resources.getDimensionPixelSize(statusResId)
        } else {
            (24f * density).roundToInt()
        }
        val navPx = (24f * density).roundToInt()
        val top = ceil(statusPx * 100f / bitmap.height).toInt().coerceIn(0, 12)
        val bottom = ceil(navPx * 100f / bitmap.height).toInt().coerceIn(0, 12)
        return top to bottom
    }

    private class ProtectedScreenCaptureException : Exception()

    private suspend fun showProtectedCaptureMessage(generation: Long) {
        runOnMainForDetectionGeneration(generation) {
            showProgressStatus(R.string.floating_capture_protected, autoHide = true)
            Toast.makeText(this, R.string.floating_capture_protected, Toast.LENGTH_LONG).show()
            updateBallState(FloatingBallView.State.ERROR)
        }
    }

    private fun startSwipeTranslateMode() {
        if (!screenCaptureSession.isReady()) {
            AppLogger.log("FloatingOCR", "Swipe translate blocked: projection not ready")
            showProgressStatus(R.string.floating_capture_not_ready, autoHide = true)
            Toast.makeText(this, R.string.floating_capture_not_ready, Toast.LENGTH_SHORT).show()
            return
        }
        val generation = advanceDetectionGeneration()
        detectJob?.cancel()
        showProgressStatus(R.string.floating_progress_capturing)
        updateBallState(FloatingBallView.State.BUSY)
        detectJob = scope.launch(Dispatchers.Default) {
            val runningJob = currentCoroutineContext()[Job]
            var bitmap: Bitmap? = null
            try {
                bitmap = captureRecognitionScreen()
                if (bitmap == null) {
                    runOnMainForDetectionGeneration(generation) {
                        showProgressStatus(R.string.floating_capture_not_ready, autoHide = true)
                        Toast.makeText(
                            this@FloatingBallOverlayService,
                            R.string.floating_capture_not_ready,
                            Toast.LENGTH_SHORT
                        ).show()
                        updateBallState(FloatingBallView.State.ERROR)
                    }
                    return@launch
                }
                val capturedBitmap = requireNotNull(bitmap)
                runOnMainForDetectionGeneration(generation) {
                    currentSession = TranslationResult(
                        imageName = "",
                        width = capturedBitmap.width,
                        height = capturedBitmap.height,
                        bubbles = emptyList()
                    )
                    syncOverlaySession()
                    replaceCurrentSessionBitmap(capturedBitmap)
                    rebuildAutoCloseReferenceFromCurrentSession()
                    bitmap = null
                    enterEditMode(showToast = false)
                    toggleCreateBubbleMode()
                    updateBallState(FloatingBallView.State.DONE)
                    showProgressStatus(R.string.overlay_swipe_translate_ready, autoHide = true)
                    Toast.makeText(
                        this@FloatingBallOverlayService,
                        R.string.overlay_swipe_translate_ready,
                        Toast.LENGTH_SHORT
                    ).show()
                }
                AppLogger.log("FloatingOCR", "Swipe translate mode ready")
            } catch (_: ProtectedScreenCaptureException) {
                showProtectedCaptureMessage(generation)
            } catch (e: CancellationException) {
                AppLogger.log("FloatingOCR", "Swipe translate mode cancelled")
                throw e
            } catch (e: Exception) {
                AppLogger.log("FloatingOCR", "Swipe translate mode failed", e)
                runOnMainForDetectionGeneration(generation) {
                    showProgressStatus(R.string.floating_detect_failed, autoHide = true)
                    Toast.makeText(
                        this@FloatingBallOverlayService,
                        R.string.floating_detect_failed,
                        Toast.LENGTH_SHORT
                    ).show()
                    updateBallState(FloatingBallView.State.ERROR)
                }
            } finally {
                bitmapController.discardTransientCapture(bitmap)
                withContext(Dispatchers.Main + NonCancellable) {
                    finishDetectionJob(runningJob)
                    if (isDetectionGenerationCurrent(generation)) {
                        updateAutoCloseDetectionState()
                    }
                }
            }
        }
    }

    private fun toggleCreateBubbleMode() {
        if (!editConfirmCoordinator.isEditing) return
        editConfirmCoordinator.toggleCreateBubbleMode()
        val createBubbleEnabled = editConfirmCoordinator.createBubbleModeEnabled
        detectionOverlayView?.setCreateBubbleMode(createBubbleEnabled)
        if (!createBubbleEnabled) {
            setFloatingBallHidden(false)
        }
        updateAutoCloseDetectionState()
        updateEditButtons()
        if (createBubbleEnabled) {
            Toast.makeText(this, R.string.overlay_create_bubble_hint, Toast.LENGTH_SHORT).show()
        }
    }

    private fun cancelEditSession() {
        if (!editConfirmCoordinator.isEditing) return
        val restored = editConfirmCoordinator.cancelEdit()
        currentSession = restored ?: currentSession
        setFloatingBallHidden(false)
        detectionOverlayView?.setEditMode(false)
        detectionOverlayView?.setCreateBubbleMode(false)
        syncOverlaySession()
        refreshDetectionOverlayTouchability()
        updateAutoCloseDetectionState()
        updateEditButtons()
        Toast.makeText(this, R.string.overlay_edit_canceled, Toast.LENGTH_SHORT).show()
    }

    private fun finishEditSession(showToast: Boolean) {
        setFloatingBallHidden(false)
        detectionOverlayView?.setEditMode(false)
        detectionOverlayView?.setCreateBubbleMode(false)
        refreshDetectionOverlayTouchability()
        updateAutoCloseDetectionState()
        updateEditButtons()
        if (showToast) {
            Toast.makeText(this, R.string.overlay_edit_applied, Toast.LENGTH_SHORT).show()
        }
    }

    private fun confirmEditSession() {
        if (!editConfirmCoordinator.isEditing) return
        if (editConfirmCoordinator.confirmInFlight) return
        val session = currentSession ?: run {
            editConfirmCoordinator.reset()
            finishEditSession(showToast = false)
            return
        }
        val bitmapSnapshot = bitmapController.createEditSnapshot() ?: run {
            showProgressStatus(R.string.floating_capture_not_ready, autoHide = true)
            Toast.makeText(this, R.string.floating_capture_not_ready, Toast.LENGTH_SHORT).show()
            return
        }
        val generation = advanceDetectionGeneration()
        showProgressStatus(R.string.overlay_empty_bubble_translating)
        updateBallState(FloatingBallView.State.BUSY)
        if (!editConfirmCoordinator.startConfirm()) {
            bitmapController.releaseBitmap(bitmapSnapshot)
            updateBallState(FloatingBallView.State.IDLE)
            return
        }
        detectJob = scope.launch(Dispatchers.Default) {
            val runningJob = currentCoroutineContext()[Job]
            var committed = false
            try {
                editConfirmCoordinator.confirm(
                    bitmapSnapshot = bitmapSnapshot,
                    session = session,
                    language = currentTranslationLanguage(),
                    effects = object : EditConfirmCoordinator.ConfirmEffects {
                        override suspend fun awaitModelErrorRetry(responseContent: String): Boolean {
                            return this@FloatingBallOverlayService.awaitModelErrorRetry(
                                generation,
                                responseContent
                            )
                        }

                        override fun onApiError(errorCode: LlmErrorCode, detail: String?) {
                            if (isDetectionGenerationCurrent(generation)) {
                                updateBallState(FloatingBallView.State.ERROR)
                                showApiErrorDialog(errorCode, detail)
                            }
                        }

                        override fun onRequiresVlModel() {
                            if (isDetectionGenerationCurrent(generation)) {
                                updateBallState(FloatingBallView.State.ERROR)
                                showProgressStatus(R.string.floating_vl_model_required, autoHide = true)
                                Toast.makeText(
                                    this@FloatingBallOverlayService,
                                    R.string.floating_vl_model_required,
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }

                        override fun onTimedOut() {
                            if (isDetectionGenerationCurrent(generation)) {
                                updateBallState(FloatingBallView.State.ERROR)
                                showProgressStatus(R.string.floating_translate_timeout, autoHide = true)
                                Toast.makeText(
                                    this@FloatingBallOverlayService,
                                    R.string.floating_translate_timeout,
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }

                        override fun onCommitted(translation: TranslationResult) {
                            if (!isDetectionGenerationCurrent(generation) ||
                                !editConfirmCoordinator.isConfirmPending()
                            ) {
                                return
                            }
                            committed = true
                            settingsStore.saveFloatingTranslationVisible(true)
                            currentSession = translation
                            editConfirmCoordinator.completeConfirm()
                            syncOverlaySession()
                            finishEditSession(showToast = false)
                            rebuildAutoCloseReferenceFromCurrentSession()
                            updateBallState(
                                if (translation.bubbles.isEmpty()) FloatingBallView.State.EMPTY
                                else FloatingBallView.State.DONE
                            )
                            showProgressStatus(R.string.overlay_empty_bubble_translated, autoHide = true)
                            Toast.makeText(
                                this@FloatingBallOverlayService,
                                R.string.overlay_empty_bubble_translated,
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                )
            } finally {
                bitmapController.releaseBitmap(bitmapSnapshot)
                withContext(Dispatchers.Main + NonCancellable) {
                    if (isDetectionGenerationCurrent(generation)) {
                        if (!committed) {
                            updateBallState(FloatingBallView.State.ERROR)
                        }
                        editConfirmCoordinator.acknowledgeConfirmEnded()
                        updateAutoCloseDetectionState()
                    }
                    finishDetectionJob(runningJob)
                }
            }
        }
    }

    private fun appendManualBubble(rect: RectF) {
        val session = currentSession ?: return
        val nextId = (session.bubbles.maxOfOrNull { it.id } ?: -1) + 1
        val bubble = BubbleTranslation.pending(nextId, RectF(rect), "", BubbleSource.MANUAL)
        currentSession = session.copy(bubbles = session.bubbles + bubble)
        editConfirmCoordinator.setCreateBubbleMode(false)
        setFloatingBallHidden(false)
        syncOverlaySession()
        detectionOverlayView?.setCreateBubbleMode(false)
        updateAutoCloseDetectionState()
        updateEditButtons()
    }

    private fun syncOverlaySession() {
        val session = currentSession
        if (session == null) {
            detectionOverlayView?.clearDetections()
            detectionOverlayView?.setSourceBitmap(null)
            detectionOverlayView?.visibility = View.INVISIBLE
            refreshDetectionOverlayTouchability()
            updateEditButtons()
            return
        }
        detectionOverlayView?.setTranslationSession(
            session.width,
            session.height,
            session.bubbles
        )
        detectionOverlayView?.setSourceBitmap(bitmapController.sessionBitmap)
        refreshDetectionOverlayTouchability()
        updateEditButtons()
        applyTranslationVisibility()
    }

    private fun toggleTranslationDisplay() {
        setTranslationDisplay(!settingsStore.loadFloatingTranslationVisible())
    }

    private fun setTranslationDisplay(showTranslation: Boolean) {
        if (settingsStore.loadFloatingTranslationVisible() == showTranslation) return
        settingsStore.saveFloatingTranslationVisible(showTranslation)
        applyTranslationVisibility()
        showProgressStatus(
            getString(
                if (showTranslation) R.string.floating_show_translation_feedback
                else R.string.floating_show_original_feedback
            ),
            autoHide = true
        )
    }

    private fun applyTranslationVisibility() {
        val showBubbles = editConfirmCoordinator.isEditing ||
            (hasDisplayableSession() && settingsStore.loadFloatingTranslationVisible())
        refreshDetectionOverlayTouchability()
        detectionOverlayView?.let { overlay ->
            overlay.visibility = if (currentSession != null && showBubbles) {
                View.VISIBLE
            } else {
                View.INVISIBLE
            }
            if (overlay.visibility == View.VISIBLE) overlay.invalidate()
        }
        updateSessionUi()
    }

    private fun refreshDetectionOverlayTouchability() {
        val params = detectionLayoutParams ?: return
        val policy = resolveDetectionWindowPolicy()
        // Edit mode handles its own touches; the tap detector only serves the frozen opaque overlay.
        detectionOverlayView?.setScreenTapDetector(
            if (policy.touchable && !editConfirmCoordinator.isEditing) screenTapDetector else null
        )
        val newFlags = buildDetectionFlags(policy)
        if (params.flags == newFlags && params.alpha == policy.alpha) return
        params.flags = newFlags
        params.alpha = policy.alpha
        try {
            windowManager.updateViewLayout(detectionOverlayView, params)
        } catch (_: Exception) {
        }
        ensureControllerOnTop()
    }

    private fun replaceCurrentSessionBitmap(bitmap: Bitmap?) {
        if (bitmap != null) {
            bitmapController.adoptSessionFrame(bitmap)
        } else {
            bitmapController.clearSessionBitmap()
        }
        detectionOverlayView?.setSourceBitmap(bitmapController.sessionBitmap)
    }

    private fun clearCurrentSession() {
        advanceDetectionGeneration()
        val runningJob = detectJob
        detectJob = null
        runningJob?.cancel()
        mainHandler.removeCallbacks(hideProgressStatusRunnable)
        progressStatusView?.visibility = View.GONE
        blankBubbleErrorDialog?.dismiss()
        blankBubbleErrorDialog = null
        currentSession = null
        editConfirmCoordinator.reset()
        detectionOverlayView?.setEditMode(false)
        detectionOverlayView?.setCreateBubbleMode(false)
        detectionOverlayView?.clearDetections()
        detectionOverlayView?.visibility = View.INVISIBLE
        setFloatingBallHidden(false)
        replaceCurrentSessionBitmap(null)
        clearAutoCloseReference()
        refreshDetectionOverlayTouchability()
        updateEditButtons()
        updateBallState(FloatingBallView.State.IDLE)
    }

    private fun toggleMenuVisibility(menuPanel: View) {
        setMenuVisibility(menuPanel, !menuPanel.isVisible)
    }

    private fun setMenuVisibility(menuPanel: View, visible: Boolean) {
        menuPanel.isVisible = visible
        // Menu actions may be invoked while the ball is hidden by an edit gesture.
        // Restore it whenever the menu state changes so it remains the menu toggle target.
        setFloatingBallHidden(false)
        menuPanel.animate().cancel()
        if (visible) {
            updateEditButtons()
            menuPanel.alpha = 0f
            menuPanel.scaleX = 0.94f
            menuPanel.scaleY = 0.94f
            menuPanel.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(160L)
                .setInterpolator(android.view.animation.DecelerateInterpolator())
                .start()
        } else {
            menuPanel.alpha = 1f
            menuPanel.scaleX = 1f
            menuPanel.scaleY = 1f
        }
    }

    private fun showTranslationRegionDialog() {
        translationRegionDialog?.dismiss()
        // Stop any capture/retry before showing controls over the reader.
        clearCurrentSession()
        stopAutoCloseDetection()
        val metrics = currentDisplayMetrics() ?: return
        val themedContext = createAlertDialogBuilder(this).context
        val settings = settingsStore.loadFloatingTranslateApiSettings()
        val (left, right) = settingsStore.loadFloatingDetectionHorizontalInsets()
        val selector = FloatingRegionSelectionView(
            themedContext, metrics.widthPixels, metrics.heightPixels,
            RectF(left / 100f, settings.detectionTopInsetPercent / 100f,
                1f - right / 100f, 1f - settings.detectionBottomInsetPercent / 100f)
        )
        val root = android.widget.FrameLayout(themedContext)
        root.addView(selector, android.widget.FrameLayout.LayoutParams(-1, -1))
        val controls = android.view.LayoutInflater.from(themedContext)
            .inflate(R.layout.dialog_floating_translation_region, root, false)
        root.addView(controls, android.widget.FrameLayout.LayoutParams(-1, -1))
        val dialog = android.app.Dialog(themedContext)
        dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
        dialog.setContentView(root)
        val hintView = controls.findViewById<TextView>(R.id.region_hint)
        val confirm = controls.findViewById<View>(R.id.region_confirm)
        val onlyBubbles = controls.findViewById<androidx.appcompat.widget.SwitchCompat>(R.id.region_only_bubbles)
        onlyBubbles.isChecked = settingsStore.loadFloatingOnlyRecognizeBubbles()
        fun updateRegionUi(ready: Boolean) {
            confirm.isEnabled = ready
            confirm.alpha = if (ready) 1f else 0.4f
            if (ready) {
                val region = selector.selectedRegion()
                hintView.text = getString(
                    R.string.floating_region_hint_selected,
                    (region.width() * metrics.widthPixels).roundToInt(),
                    (region.height() * metrics.heightPixels).roundToInt()
                )
            } else {
                hintView.setText(R.string.floating_region_hint_drag)
            }
        }
        selector.onSelectionChanged = { ready -> updateRegionUi(ready) }
        updateRegionUi(true)
        confirm.setOnClickListener {
            if (!confirm.isEnabled) return@setOnClickListener
            val region = selector.selectedRegion()
            if (region.width() <= 0f || region.height() <= 0f) return@setOnClickListener
            settingsStore.saveFloatingTranslateApiSettings(
                settingsStore.loadFloatingTranslateApiSettings().copy(
                    detectionTopInsetPercent = (region.top * 100).roundToInt(),
                    detectionBottomInsetPercent = ((1f - region.bottom) * 100).roundToInt()
                )
            )
            settingsStore.saveFloatingDetectionHorizontalInsets(
                (region.left * 100).roundToInt(), ((1f - region.right) * 100).roundToInt()
            )
            settingsStore.saveFloatingOnlyRecognizeBubbles(onlyBubbles.isChecked)
            dialog.dismiss()
        }
        controls.findViewById<View>(R.id.region_cancel).setOnClickListener { dialog.dismiss() }
        controls.findViewById<View>(R.id.region_reset).setOnClickListener { selector.clearSelection() }
        controls.findViewById<View>(R.id.region_full_screen).setOnClickListener { selector.selectFullScreen() }
        dialog.window?.apply {
            setType(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            })
            setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT))
            clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN)
        }
        dialog.setOnDismissListener {
            translationRegionDialog = null
            setFloatingBallHidden(false)
        }
        translationRegionDialog = dialog
        setFloatingBallHidden(true)
        dialog.show()
        dialog.window?.setLayout(-1, -1)
    }

    private fun performFloatingBallGestureAction(
        action: FloatingBallGestureAction,
        menuPanel: View
    ) {
        when (action) {
            FloatingBallGestureAction.START_TRANSLATE -> {
                setMenuVisibility(menuPanel, false)
                when {
                    isTranslationBusy() -> cancelActiveTranslation()
                    editConfirmCoordinator.isEditing -> {
                        showProgressStatus(R.string.floating_edit_mode_active_hint, autoHide = true)
                    }
                    else -> runTextDetection()
                }
            }

            FloatingBallGestureAction.TOGGLE_DISPLAY -> {
                setMenuVisibility(menuPanel, false)
                when {
                    editConfirmCoordinator.isEditing -> {
                        showProgressStatus(R.string.floating_edit_mode_active_hint, autoHide = true)
                    }
                    hasDisplayableSession() -> toggleTranslationDisplay()
                    isTranslationBusy() -> {
                        showProgressStatus(R.string.floating_menu_busy_hint, autoHide = true)
                    }
                    else -> {
                        showProgressStatus(
                            R.string.floating_toggle_unavailable_feedback,
                            autoHide = true
                        )
                    }
                }
            }

            FloatingBallGestureAction.OPEN_MENU -> {
                toggleMenuVisibility(menuPanel)
            }

            FloatingBallGestureAction.CLEAR_SCREEN -> {
                setMenuVisibility(menuPanel, false)
                clearSessionWithFeedback()
            }

            FloatingBallGestureAction.NONE -> Unit

            FloatingBallGestureAction.SWIPE_TRANSLATE -> {
                setMenuVisibility(menuPanel, false)
                startSwipeTranslateMode()
            }
        }
    }

    private fun prepareProjection(resultCode: Int, data: Intent) {
        AppLogger.log("FloatingOCR", "Preparing projection")
        releaseProjection()
        val metrics = currentDisplayMetrics() ?: return
        lastKnownDisplayMetrics = metrics
        val manager = getSystemService(MediaProjectionManager::class.java) ?: return
        if (!screenCaptureSession.prepare(manager, resultCode, data, metrics, PixelFormat.RGBA_8888)) {
            AppLogger.log("FloatingOCR", "Projection preparation failed")
            stopSelf()
        }
    }

    @Suppress("DEPRECATION")
    private fun currentDisplayMetrics(): DisplayMetrics? {
        val display = displayManager.getDisplay(Display.DEFAULT_DISPLAY) ?: return null
        return DisplayMetrics().also { display.getRealMetrics(it) }
    }

    private fun handleDisplayMetricsChange() {
        val metrics = currentDisplayMetrics() ?: return
        val last = lastKnownDisplayMetrics
        if (last != null &&
            last.widthPixels == metrics.widthPixels &&
            last.heightPixels == metrics.heightPixels &&
            last.densityDpi == metrics.densityDpi
        ) {
            return
        }
        translationRegionDialog?.dismiss()
        lastKnownDisplayMetrics = metrics
        if (!screenCaptureSession.isReady()) {
            return
        }
        AppLogger.log(
            "FloatingOCR",
            "Display metrics changed to ${metrics.widthPixels}x${metrics.heightPixels}; rebuilding capture"
        )
        // Captured frames, detection coordinates and the overlay session were all
        // produced for the previous display size: drop them and rebuild the capture
        // pipeline with the new metrics. The projection authorization stays valid,
        // so no new consent flow is required.
        scope.launch(Dispatchers.Main) {
            clearCurrentSession()
            if (!screenCaptureSession.reconfigure(metrics)) {
                AppLogger.log("FloatingOCR", "Projection reconfigure failed after display change")
            }
        }
    }

    private fun runTextDetection() {
        blankBubbleErrorDialog?.dismiss()
        blankBubbleErrorDialog = null
        if (editConfirmCoordinator.isEditing) {
            editConfirmCoordinator.reset()
            finishEditSession(showToast = false)
        }
        if (!screenCaptureSession.isReady()) {
            AppLogger.log("FloatingOCR", "Run detection blocked: projection not ready")
            showProgressStatus(R.string.floating_capture_not_ready, autoHide = true)
            Toast.makeText(this, R.string.floating_capture_not_ready, Toast.LENGTH_SHORT).show()
            updateBallState(FloatingBallView.State.ERROR)
            return
        }
        val generation = advanceDetectionGeneration()
        stopAutoCloseDetection()
        detectJob?.cancel()
        AppLogger.log("FloatingOCR", "Run detection started")
        showProgressStatus(R.string.floating_progress_capturing)
        updateBallState(FloatingBallView.State.BUSY)
        detectJob = scope.launch(Dispatchers.Default) {
            val runningJob = currentCoroutineContext()[Job]
            val localModelLease = appContainer.localModelMemoryManager.acquire("FloatingOCR")
            try {
                while (true) {
                    var bitmap: Bitmap? = null
                    try {
                        bitmap = captureRecognitionScreen()
                        if (bitmap == null) {
                            AppLogger.log("FloatingOCR", "Capture screen returned null")
                            runOnMainForDetectionGeneration(generation) {
                                showProgressStatus(R.string.floating_capture_not_ready, autoHide = true)
                                Toast.makeText(
                                    this@FloatingBallOverlayService,
                                    R.string.floating_capture_not_ready,
                                    Toast.LENGTH_SHORT
                                ).show()
                                updateBallState(FloatingBallView.State.ERROR)
                            }
                            return@launch
                        }
                        val capturedBitmap = requireNotNull(bitmap)
                        if (!isDetectionGenerationCurrent(generation)) return@launch
                        runOnMainForDetectionGeneration(generation) {
                            showProgressStatus(R.string.floating_progress_detecting)
                        }
                        val detector = pageRegionDetector ?: PageRegionDetector(
                            applicationContext,
                            settingsStore = settingsStore
                        ).also { pageRegionDetector = it }
                        val floatingSettings = settingsStore.loadFloatingTranslateApiSettings()
                        val (leftInset, rightInset) = settingsStore.loadFloatingDetectionHorizontalInsets()
                        val (systemTopInset, systemBottomInset) = systemBarInsetPercents(capturedBitmap)
                        val topInset = maxOf(floatingSettings.detectionTopInsetPercent, systemTopInset)
                        val bottomInset = minOf(90 - topInset, maxOf(floatingSettings.detectionBottomInsetPercent, systemBottomInset))
                        val floatingApiSettings = settingsStore.loadResolvedFloatingTranslateApiSettings()
                        val visualApi = if (floatingSettings.useVlDirectTranslate) settingsStore.visualTranslationModel() else null
                        if (floatingSettings.useVlDirectTranslate && visualApi == null) {
                            settingsStore.saveFloatingTranslateApiSettings(floatingSettings.copy(useVlDirectTranslate = false))
                            runOnMainForDetectionGeneration(generation) {
                                Toast.makeText(this@FloatingBallOverlayService, R.string.ai_vl_disabled, Toast.LENGTH_LONG).show()
                                updateBallState(FloatingBallView.State.ERROR)
                            }
                            return@launch
                        }
                        val useVlDirectTranslate = visualApi != null
                        val onlyBubbles = settingsStore.loadFloatingOnlyRecognizeBubbles()
                        val vlLayout = if (useVlDirectTranslate) detectVlWithinInsets(capturedBitmap,
                            topInset, bottomInset,
                            leftInset, rightInset, detector)?.let { layout ->
                                if (onlyBubbles) layout.copy(targets = layout.targets.filter {
                                    it.source == BubbleSource.BUBBLE_DETECTOR
                                }) else layout
                            } else null
                        val detectedRegions = if (useVlDirectTranslate) vlLayout?.targets?.map {
                            com.manga.translate.detection.PageRegion(it.id, it.rect, it.source, it.maskContour)
                        } else detectWithinInsets(
                            capturedBitmap,
                            topInset,
                            bottomInset,
                            leftInset, rightInset
                        ) { input -> detector.detect(input, logTag = "FloatingOCR")?.regions }
                        if (!isDetectionGenerationCurrent(generation)) return@launch
                        val regions = detectedRegions?.filter { !onlyBubbles || it.source == BubbleSource.BUBBLE_DETECTOR }
                        if (regions == null) {
                            AppLogger.log("FloatingOCR", "Page region detection returned null")
                            runOnMainForDetectionGeneration(generation) {
                                showProgressStatus(R.string.floating_detect_failed, autoHide = true)
                                Toast.makeText(
                                    this@FloatingBallOverlayService,
                                    R.string.floating_detect_failed,
                                    Toast.LENGTH_SHORT
                                ).show()
                                updateBallState(FloatingBallView.State.ERROR)
                            }
                            return@launch
                        }
                        val balloonCount = regions.count { it.source == BubbleSource.BUBBLE_DETECTOR }
                        val freeTextCount = regions.count { it.source == BubbleSource.TEXT_DETECTOR }
                        AppLogger.log(
                            "FloatingOCR",
                            "Detected regions=${regions.size} balloons=$balloonCount freeText=$freeTextCount"
                        )
                        val floatingTimeoutMs = floatingSettings.timeoutSeconds * 1000
                        val regionBubbles = regions.map { region ->
                            BubbleTranslation.pending(
                                id = region.id,
                                rect = region.rect,
                                originalText = "",
                                source = region.source,
                                maskContour = region.maskContour
                            )
                        }
                        val vlOutcome = if (visualApi != null) {
                            runOnMainForDetectionGeneration(generation) {
                                showProgressStatus(
                                    getString(R.string.floating_progress_vl_translating, regionBubbles.size)
                                )
                            }
                            com.manga.translate.platform.PipelineBitmapDecoder.openCropSource(capturedBitmap).use { source ->
                                appContainer.vlPageTranslationCoordinator.translate(source, requireNotNull(vlLayout),
                                    visualApi, currentTranslationLanguage(), settingsStore.timeoutMs(visualApi),
                                    settingsStore.retries(visualApi), useCache = true)
                            }
                        } else {
                            null
                        }
                        if (!isDetectionGenerationCurrent(generation)) return@launch
                        if (vlOutcome?.requiresVlModel == true) {
                            runOnMainForDetectionGeneration(generation) {
                                showProgressStatus(R.string.floating_vl_model_required, autoHide = true)
                                Toast.makeText(
                                    this@FloatingBallOverlayService,
                                    R.string.floating_vl_model_required,
                                    Toast.LENGTH_LONG
                                ).show()
                                updateBallState(FloatingBallView.State.ERROR)
                            }
                            return@launch
                        }
                        val floatingLanguage = currentTranslationLanguage()
                        val translatedBubbles = if (useVlDirectTranslate) {
                            if (vlOutcome?.timedOut == true) {
                                null
                            } else {
                                vlOutcome?.bubbles ?: emptyList()
                            }
                        } else {
                            runOnMainForDetectionGeneration(generation) {
                                showProgressStatus(
                                    getString(R.string.floating_progress_recognizing, regionBubbles.size)
                                )
                            }
                            val bubbles = recognizeFloatingTextBubbles(
                                bitmap = capturedBitmap,
                                regions = regions,
                                language = floatingLanguage,
                                concurrency = floatingSettings.ocrConcurrencyLimit
                            )
                            if (!isDetectionGenerationCurrent(generation)) return@launch
                            runOnMainForDetectionGeneration(generation) {
                                showProgressStatus(R.string.floating_progress_translating)
                            }
                            floatingBubbleTranslationCoordinator.translateTextBubbles(
                                bubbles = bubbles,
                                timeoutMs = floatingTimeoutMs,
                                retryCount = FLOATING_TRANSLATE_RETRY_COUNT,
                                promptAsset = FLOAT_PROMPT_ASSET,
                                apiSettings = floatingApiSettings,
                                language = floatingLanguage
                            )
                        }
                        if (!isDetectionGenerationCurrent(generation)) return@launch
                        if (translatedBubbles == null) {
                            AppLogger.log("FloatingOCR", "Translate timeout")
                            runOnMainForDetectionGeneration(generation) {
                                showProgressStatus(R.string.floating_translate_timeout, autoHide = true)
                                Toast.makeText(
                                    this@FloatingBallOverlayService,
                                    R.string.floating_translate_timeout,
                                    Toast.LENGTH_SHORT
                                ).show()
                                updateBallState(FloatingBallView.State.ERROR)
                            }
                            return@launch
                        }
                        if (!isDetectionGenerationCurrent(generation)) return@launch
                        val resolvedTranslation = executeWithModelResponseRetries("FloatingOCR") {
                            val firstPass = TranslationResult(
                                imageName = "",
                                width = capturedBitmap.width,
                                height = capturedBitmap.height,
                                bubbles = translatedBubbles
                            )
                            if (firstPass.bubbles.any { it.needsTranslationRetry() }) {
                                emptyBubbleCoordinator.process(
                                    bitmap = capturedBitmap,
                                    baseTranslation = firstPass,
                                    timeoutMs = floatingTimeoutMs,
                                    retryCount = FLOATING_TRANSLATE_RETRY_COUNT,
                                    floatPromptAsset = FLOAT_PROMPT_ASSET,
                                    floatVlPromptAsset = FLOAT_VL_PROMPT_ASSET,
                                    maxVlConcurrency = MAX_FLOATING_TASK_CONCURRENCY,
                                    language = floatingLanguage
                                ).let { outcome ->
                                    if (outcome.requiresVlModel || outcome.timedOut) {
                                        return@let firstPass
                                    }
                                    outcome.translation
                                }
                            } else {
                                firstPass
                            }
                        }
                        runOnMainForDetectionGeneration(generation) {
                            val proofreadingModeEnabled = settingsStore
                                .loadFloatingTranslateApiSettings()
                                .proofreadingModeEnabled
                            settingsStore.saveFloatingTranslationVisible(true)
                            currentSession = TranslationResult(
                                imageName = "",
                                width = resolvedTranslation.width,
                                height = resolvedTranslation.height,
                                bubbles = resolvedTranslation.bubbles
                            )
                            syncOverlaySession()
                            replaceCurrentSessionBitmap(capturedBitmap)
                            rebuildAutoCloseReferenceFromCurrentSession()
                            bitmap = null
                            updateBallState(
                                if (resolvedTranslation.bubbles.isEmpty()) FloatingBallView.State.EMPTY
                                else FloatingBallView.State.DONE
                            )
                            val hasContent = resolvedTranslation.bubbles.any {
                                it.translatedText.isNotBlank() || it.originalText.isNotBlank()
                            }
                            val doneMessage = if (hasContent) {
                                getString(
                                    R.string.floating_progress_done,
                                    resolvedTranslation.bubbles.size
                                )
                            } else {
                                getString(R.string.floating_detected_empty)
                            }
                            if (proofreadingModeEnabled) {
                                enterEditMode(showToast = true)
                                controllerMenuPanel?.let { setMenuVisibility(it, true) }
                                updateEditButtons()
                                showProgressStatus(doneMessage, autoHide = false)
                            } else {
                                showProgressStatus(doneMessage, autoHide = true)
                                Toast.makeText(
                                    this@FloatingBallOverlayService,
                                    if (hasContent) {
                                        getString(
                                            R.string.floating_detected_count,
                                            resolvedTranslation.bubbles.size
                                        )
                                    } else {
                                        getString(R.string.floating_detected_empty)
                                    },
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                        AppLogger.log(
                            "FloatingOCR",
                            "Run detection finished bubbles=${resolvedTranslation.bubbles.size}"
                        )
                        break
                    } catch (_: ProtectedScreenCaptureException) {
                        showProtectedCaptureMessage(generation)
                        return@launch
                    } catch (e: LlmResponseException) {
                        AppLogger.log("FloatingOCR", "Floating detection model response invalid", e)
                        if (!awaitModelErrorRetry(generation, e.responseContent)) {
                            break
                        }
                    } catch (e: LlmRequestException) {
                        AppLogger.log("FloatingOCR", "Floating detection request failed", e)
                        runOnMainForDetectionGeneration(generation) {
                            updateBallState(FloatingBallView.State.ERROR)
                            showApiErrorDialog(e.errorCode, e.responseBody)
                        }
                        break
                    } catch (e: CancellationException) {
                        AppLogger.log("FloatingOCR", "Floating detection cancelled")
                        throw e
                    } catch (e: Exception) {
                        AppLogger.log("FloatingOCR", "Floating detection failed", e)
                        runOnMainForDetectionGeneration(generation) {
                            showProgressStatus(R.string.floating_detect_failed, autoHide = true)
                            Toast.makeText(
                                this@FloatingBallOverlayService,
                                R.string.floating_detect_failed,
                                Toast.LENGTH_SHORT
                            ).show()
                            updateBallState(FloatingBallView.State.ERROR)
                        }
                        break
                    } finally {
                        bitmapController.discardTransientCapture(bitmap)
                    }
                }
            } finally {
                localModelLease.close()
                withContext(Dispatchers.Main + NonCancellable) {
                    finishDetectionJob(runningJob)
                    if (isDetectionGenerationCurrent(generation)) {
                        updateAutoCloseDetectionState()
                    }
                }
            }
        }
    }

    private suspend fun recognizeFloatingTextBubbles(
        bitmap: Bitmap,
        regions: List<PageRegion>,
        language: TranslationLanguage,
        concurrency: Int
    ): List<BubbleTranslation> = coroutineScope {
        val semaphore = Semaphore(concurrency.coerceIn(1, MAX_FLOATING_TASK_CONCURRENCY))
        regions.map { region ->
            async(Dispatchers.Default) {
                semaphore.withPermit {
                    val bubble = BubbleTranslation.pending(
                        id = region.id,
                        rect = region.rect,
                        originalText = "",
                        source = region.source,
                        maskContour = region.maskContour
                    )
                    val crop = bitmapController.cropRegion(bitmap, region.rect)
                    if (crop == null) {
                        throw IllegalStateException("Unable to crop OCR region")
                    }
                    val text = try {
                        recognizeFloatingBubbleText(
                            crop = crop,
                            language = language,
                            bubbleSource = region.source,
                            detectedLineRects = mapPageLineRectsToCrop(
                                region.textLineRects,
                                region.rect,
                                crop.width,
                                crop.height
                            )
                        )
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        AppLogger.log(
                            "FloatingOCR",
                            "Floating OCR recognize failed language=${language.name}",
                            e
                        )
                        throw e
                    } finally {
                        bitmapController.releaseBitmap(crop)
                    }
                    if (text.isBlank() && region.source == BubbleSource.TEXT_DETECTOR) {
                        null
                    } else {
                        bubble.withRecognizedOriginalText(text)
                    }
                }
            }
        }.awaitAll().filterNotNull()
    }

    private fun showModelErrorDialog(
        responseContent: String,
        onContinue: (() -> Unit)? = null,
        onCancel: (() -> Unit)? = null
    ) {
        blankBubbleErrorDialog?.dismiss()
        var resolved = false
        val dialog = com.manga.translate.platform.showModelErrorDialog(
            context = this,
            responseContent = responseContent,
            onRetry = {
                resolved = true
                onContinue?.invoke()
            },
            onSkip = {
                resolved = true
                onCancel?.invoke()
            },
            windowType =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            }
        )
        dialog.setOnDismissListener {
            if (blankBubbleErrorDialog === dialog) {
                blankBubbleErrorDialog = null
            }
            if (!resolved) {
                onCancel?.invoke()
            }
        }
        blankBubbleErrorDialog = dialog
    }

    private suspend fun awaitModelErrorRetry(generation: Long, responseContent: String): Boolean {
        return withContext(Dispatchers.Main) {
            if (!isDetectionGenerationCurrent(generation)) {
                return@withContext false
            }
            val decision = CompletableDeferred<Boolean>()
            showModelErrorDialog(
                responseContent = responseContent,
                onContinue = { decision.complete(true) },
                onCancel = { decision.complete(false) }
            )
            decision.await()
        }
    }

    private fun showApiErrorDialog(errorCode: LlmErrorCode, detail: String?) {
        showApiErrorDialog(errorCode.value, detail)
    }

    private fun showApiErrorDialog(
        errorCode: String,
        detail: String?
    ) {
        blankBubbleErrorDialog?.dismiss()
        val message = getString(
            R.string.api_request_failed_message,
            ErrorDialogFormatter.formatApiErrorMessage(this, errorCode, detail)
        )
        val dialog = createAlertDialogBuilder(this)
            .setTitle(R.string.api_request_failed_title)
            .setScrollableMessage(message)
            .setPositiveButton(android.R.string.ok, null)
            .createWithScrollableMessage()
        dialog.setCanceledOnTouchOutside(false)
        dialog.window?.setType(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            }
        )
        dialog.setOnDismissListener {
            if (blankBubbleErrorDialog === dialog) {
                blankBubbleErrorDialog = null
            }
        }
        blankBubbleErrorDialog = dialog
        dialog.show()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachBallGesture(
        target: ControllerBallView,
        menuPanel: View,
        params: WindowManager.LayoutParams
    ) {
        val density = resources.displayMetrics.density
        val touchSlop = (3f * density)
        val doubleTapTimeout = ViewConfiguration.getDoubleTapTimeout().toLong()
        val longPressTimeout = ViewConfiguration.getLongPressTimeout().toLong()
        var downRawX = 0f
        var downRawY = 0f
        var downX = 0
        var downY = 0
        var dragging = false
        var isPointerDown = false
        var longPressTriggered = false
        var tapCount = 0
        val commitTapRunnable = Runnable {
            if (isPointerDown) {
                return@Runnable
            }
            if (tapCount == 1) {
                target.performClick()
            }
            tapCount = 0
        }
        val longPressRunnable = Runnable {
            if (!isPointerDown || dragging || tapCount != 0) {
                return@Runnable
            }
            longPressTriggered = true
            performFloatingBallGestureAction(
                settingsStore.loadFloatingTranslateApiSettings().longPressAction,
                menuPanel
            )
        }
        target.onPerformClick = {
            performFloatingBallGestureAction(
                settingsStore.loadFloatingTranslateApiSettings().singleTapAction,
                menuPanel
            )
        }
        target.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    ballSnapAnimator?.cancel()
                    ballSnapAnimator = null
                    downRawX = event.rawX
                    downRawY = event.rawY
                    downX = params.x
                    downY = params.y
                    dragging = false
                    isPointerDown = true
                    longPressTriggered = false
                    updateFloatingBallPressedState(target, pressed = true)
                    mainHandler.removeCallbacks(longPressRunnable)
                    if (tapCount == 0) {
                        mainHandler.postDelayed(longPressRunnable, longPressTimeout)
                    }
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downRawX
                    val dy = event.rawY - downRawY
                    val shouldStartDragging = abs(dx) > touchSlop || abs(dy) > touchSlop
                    if (menuPanel.isVisible && shouldStartDragging) {
                        setMenuVisibility(menuPanel, false)
                    }
                    if (!dragging && shouldStartDragging) {
                        mainHandler.removeCallbacks(longPressRunnable)
                        mainHandler.removeCallbacks(commitTapRunnable)
                        tapCount = 0
                        dragging = true
                        updateFloatingBallPressedState(target, pressed = false)
                    }
                    if (!dragging) {
                        return@setOnTouchListener true
                    }
                    val metrics = resources.displayMetrics
                    val ballSize = (FloatingBallView.VIEW_SIZE_DP * metrics.density).toInt()
                    val maxX = (metrics.widthPixels - ballSize).coerceAtLeast(0)
                    val maxY = (metrics.heightPixels - ballSize).coerceAtLeast(0)
                    params.x = (downX + dx).toInt().coerceIn(0, maxX)
                    params.y = (downY + dy).toInt().coerceIn(0, maxY)
                    windowManager.updateViewLayout(controllerRoot, params)
                    controllerRoot?.post { updateControllerPanel() }
                    true
                }

                MotionEvent.ACTION_UP -> {
                    isPointerDown = false
                    updateFloatingBallPressedState(target, pressed = false)
                    mainHandler.removeCallbacks(longPressRunnable)
                    if (dragging) {
                        dragging = false
                        val metrics = resources.displayMetrics
                        val ballSize = (FloatingBallView.VIEW_SIZE_DP * metrics.density).toInt()
                        val margin = (8f * metrics.density).toInt()
                        val maxX = (metrics.widthPixels - ballSize - margin).coerceAtLeast(0)
                        val maxY = (metrics.heightPixels - ballSize - margin).coerceAtLeast(0)
                        val targetX = if (params.x + ballSize / 2 < metrics.widthPixels / 2) {
                            margin.coerceAtMost(maxX)
                        } else {
                            maxX
                        }
                        val targetY = params.y.coerceIn(margin.coerceAtMost(maxY), maxY)
                        snapBallTo(targetX, targetY, params)
                        return@setOnTouchListener true
                    }
                    if (longPressTriggered) {
                        longPressTriggered = false
                        return@setOnTouchListener true
                    }
                    tapCount = (tapCount + 1).coerceAtMost(2)
                    mainHandler.removeCallbacks(commitTapRunnable)
                    if (tapCount >= 2) {
                        performFloatingBallGestureAction(
                            settingsStore.loadFloatingTranslateApiSettings().doubleTapAction,
                            menuPanel
                        )
                        tapCount = 0
                    } else {
                        mainHandler.postDelayed(commitTapRunnable, doubleTapTimeout)
                    }
                    true
                }

                MotionEvent.ACTION_CANCEL -> {
                    isPointerDown = false
                    tapCount = 0
                    longPressTriggered = false
                    mainHandler.removeCallbacks(longPressRunnable)
                    mainHandler.removeCallbacks(commitTapRunnable)
                    dragging = false
                    updateFloatingBallPressedState(target, pressed = false)
                    false
                }

                else -> true
            }
        }
    }

    private fun snapBallTo(targetX: Int, targetY: Int, params: WindowManager.LayoutParams) {
        val root = controllerRoot ?: return
        ballSnapAnimator?.cancel()
        val startX = params.x
        val startY = params.y
        if (startX == targetX && startY == targetY) {
            settingsStore.saveFloatingBallPosition(targetX, targetY)
            return
        }
        ballSnapAnimator = android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 180L
            interpolator = android.view.animation.DecelerateInterpolator()
            addUpdateListener { anim ->
                val fraction = anim.animatedValue as Float
                params.x = (startX + (targetX - startX) * fraction).roundToInt()
                params.y = (startY + (targetY - startY) * fraction).roundToInt()
                if (root.isAttachedToWindow) {
                    try {
                        windowManager.updateViewLayout(root, params)
                    } catch (_: Exception) {
                    }
                }
                controllerRoot?.post { updateControllerPanel() }
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    if (ballSnapAnimator === animation) {
                        ballSnapAnimator = null
                        settingsStore.saveFloatingBallPosition(params.x, params.y)
                    }
                }
            })
            start()
        }
    }

    private fun removeOverlay() {
        stopAutoCloseDetection()
        ballSnapAnimator?.cancel()
        ballSnapAnimator = null
        controllerPanelWindow?.detach()
        controllerPanelWindow = null
        val root = controllerRoot
        if (root != null) {
            try {
                windowManager.removeView(root)
            } catch (_: Exception) {
            }
        }
        val detection = detectionOverlayView
        if (detection != null) {
            try {
                windowManager.removeView(detection)
            } catch (_: Exception) {
            }
        }
        controllerRoot = null
        controllerLayoutParams = null
        controllerMenuPanel = null
        controllerBallView = null
        detectionOverlayView = null
        detectionLayoutParams = null
        editMenuGroup = null
        primaryMenuGroup = null
        normalMenuGroup = null
        resultActionsGroup = null
        displayToggleTileLabel = null
        swipeTranslateButton = null
        addBubbleButton = null
        confirmEditButton = null
        cancelEditButton = null
        progressStatusView = null
        menuHeaderSubtitle = null
        translateNowLabel = null
    }

    private fun releaseProjection() {
        advanceDetectionGeneration()
        screenCaptureSession.release()
    }

    private fun shouldRunAutoCloseDetection(): Boolean {
        val settings = settingsStore.loadFloatingTranslateApiSettings()
        return settings.autoCloseOnScreenChangeEnabled &&
            currentSession != null &&
            !editConfirmCoordinator.isEditing &&
            !editConfirmCoordinator.createBubbleModeEnabled &&
            detectJob?.isActive != true &&
            screenCaptureSession.isReady() &&
            bitmapController.autoCloseReferenceFrame != null
    }

    private fun updateAutoCloseDetectionState() {
        if (shouldRunAutoCloseDetection()) {
            startAutoCloseDetection()
        } else {
            stopAutoCloseDetection()
        }
    }

    private fun startAutoCloseDetection() {
        if (!shouldRunAutoCloseDetection()) return
        mainHandler.removeCallbacks(autoCloseCheckRunnable)
        scheduleNextAutoCloseCheck()
    }

    private fun stopAutoCloseDetection() {
        mainHandler.removeCallbacks(autoCloseCheckRunnable)
        autoCloseCheckJob?.cancel()
        autoCloseCheckJob = null
    }

    private fun scheduleNextAutoCloseCheck() {
        if (!shouldRunAutoCloseDetection()) return
        mainHandler.removeCallbacks(autoCloseCheckRunnable)
        mainHandler.postDelayed(autoCloseCheckRunnable, AUTO_CLOSE_SCREEN_CHECK_INTERVAL_MS)
    }

    private fun rebuildAutoCloseReferenceFromCurrentSession() {
        bitmapController.rebuildAutoCloseReference(bitmapController.sessionBitmap)
        updateAutoCloseDetectionState()
    }

    private fun clearAutoCloseReference() {
        bitmapController.clearAutoCloseReference()
        stopAutoCloseDetection()
    }

    private suspend fun detectScreenChangeAgainstReference(): Boolean {
        val reference = bitmapController.autoCloseReferenceFrame ?: return false
        val currentScreen = screenCaptureSession.captureCurrentScreen(
            timeoutMs = AUTO_CLOSE_CAPTURE_TIMEOUT_MS,
            requireFreshFrame = true
        ) ?: return false
        try {
            val current = bitmapController.createScreenChangeReferenceFrame(currentScreen) ?: return false
            try {
                return bitmapController.hasMeaningfulScreenChange(reference, current)
            } finally {
                bitmapController.releaseBitmap(current.bitmap)
            }
        } finally {
            bitmapController.releaseBitmap(currentScreen)
        }
    }

    private object ServiceInfoForegroundTypes {
        const val MEDIA_PROJECTION = 0x00000020
    }

    companion object {
        const val ACTION_START = "com.manga.translate.action.FLOATING_START"
        const val ACTION_STOP = "com.manga.translate.action.FLOATING_STOP"
        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_RESULT_DATA = "extra_result_data"
        const val EXTRA_LANGUAGE = "extra_language"
        private const val FLOATING_PROGRESS_HIDE_DELAY_MS = 2_000L
        private const val CHANNEL_ID = "floating_detect_channel"
        private const val NOTIFICATION_ID = 2002
        private const val FLOAT_PROMPT_ASSET = "prompts/float_llm_prompts.json"
        private const val FLOAT_VL_PROMPT_ASSET = "prompts/vl_page_prompts.json"
        private const val FLOATING_TRANSLATE_RETRY_COUNT = 1
        private const val MAX_FLOATING_TASK_CONCURRENCY = 50
        private const val AUTO_CLOSE_SCREEN_CHECK_INTERVAL_MS = 900L
        private const val AUTO_CLOSE_CAPTURE_TIMEOUT_MS = 1200L
    }
}

private fun Intent.getParcelableIntentExtraCompat(key: String): Intent? {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        getParcelableExtra(key, Intent::class.java)
    } else {
        @Suppress("DEPRECATION")
        getParcelableExtra(key)
    }
}
