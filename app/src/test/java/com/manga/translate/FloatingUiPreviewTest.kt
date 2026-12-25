package com.manga.translate

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import com.manga.translate.floating.FloatingBallOverlayService
import com.manga.translate.floating.FloatingBallView
import com.manga.translate.floating.FloatingRegionSelectionView
import com.manga.translate.floating.createFloatingControllerContext
import com.manga.translate.model.BubbleTranslation
import com.manga.translate.model.ThemeMode
import com.manga.translate.model.TranslationResult
import com.manga.translate.settings.SettingsStore
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import java.io.File
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FloatingUiPreviewTest {
    @Test
    @Config(qualifiers = "zh-rCN-w360dp-h800dp-notnight-xxhdpi")
    fun renderLightPreviews() = renderPreviews(ThemeMode.LIGHT, "light")

    @Test
    @Config(qualifiers = "zh-rCN-w360dp-h800dp-night-xxhdpi")
    fun renderDarkPreviews() = renderPreviews(ThemeMode.DARK, "dark")

    private fun renderPreviews(mode: ThemeMode, suffix: String) {
        val controller = Robolectric.buildService(FloatingBallOverlayService::class.java).create()
        val service = controller.get()
        try {
            val settings = SettingsStore(service)
            settings.saveThemeMode(mode)
            settings.saveFloatingTranslateApiSettings(
                settings.loadFloatingTranslateApiSettings().copy(
                    detectionTopInsetPercent = 10,
                    detectionBottomInsetPercent = 24
                )
            )
            settings.saveFloatingDetectionHorizontalInsets(8, 8)
            val density = service.resources.displayMetrics.density
            val context = createFloatingControllerContext(service, settings)

            // Floating ball state strip
            val cell = (FloatingBallView.VIEW_SIZE_DP * density).toInt()
            val ballBitmap = Bitmap.createBitmap(cell * 5 + (24 * density).toInt() * 2, cell + (40 * density).toInt(), Bitmap.Config.ARGB_8888)
            val ballCanvas = Canvas(ballBitmap)
            ballCanvas.drawColor(if (mode == ThemeMode.DARK) 0xFF10131A.toInt() else 0xFFE9ECF5.toInt())
            FloatingBallView.State.values().forEachIndexed { index, state ->
                val ball = FloatingBallView(context).apply {
                    this.state = state
                    measure(
                        View.MeasureSpec.makeMeasureSpec(cell, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(cell, View.MeasureSpec.EXACTLY)
                    )
                    layout(0, 0, cell, cell)
                }
                ballCanvas.save()
                ballCanvas.translate((20 * density) + index * (cell + 14 * density), 18 * density)
                ball.draw(ballCanvas)
                ballCanvas.restore()
            }
            saveBitmap(ballBitmap, "${suffix}_ball_states.png")

            // Session display badges: none / translation shown / original shown
            val sessionModes = listOf(
                FloatingBallView.SessionDisplay.NONE,
                FloatingBallView.SessionDisplay.TRANSLATION,
                FloatingBallView.SessionDisplay.ORIGINAL
            )
            val badgeBitmap = Bitmap.createBitmap(
                cell * sessionModes.size + (24 * density).toInt() * 2,
                cell + (40 * density).toInt(),
                Bitmap.Config.ARGB_8888
            )
            val badgeCanvas = Canvas(badgeBitmap)
            badgeCanvas.drawColor(if (mode == ThemeMode.DARK) 0xFF10131A.toInt() else 0xFFE9ECF5.toInt())
            sessionModes.forEachIndexed { index, display ->
                val ball = FloatingBallView(context).apply {
                    sessionDisplay = display
                    measure(
                        View.MeasureSpec.makeMeasureSpec(cell, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(cell, View.MeasureSpec.EXACTLY)
                    )
                    layout(0, 0, cell, cell)
                }
                badgeCanvas.save()
                badgeCanvas.translate((20 * density) + index * (cell + 14 * density), 18 * density)
                ball.draw(badgeCanvas)
                badgeCanvas.restore()
            }
            saveBitmap(badgeBitmap, "${suffix}_ball_session.png")

            // Controller menu
            invoke(service, "showControllerOverlay")
            shadowOf(Looper.getMainLooper()).idle()
            val menu = field<ViewGroup>(service, "controllerMenuPanel")
            FloatingBallOverlayService::class.java.getDeclaredMethod(
                "setMenuVisibility", View::class.java, Boolean::class.javaPrimitiveType
            ).apply { isAccessible = true }.invoke(service, menu, true)
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(250))
            val menuWidth = (236 * density).toInt()
            menu.measure(
                View.MeasureSpec.makeMeasureSpec(menuWidth, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
            )
            val menuHeight = menu.measuredHeight.coerceAtMost((720 * density).toInt())
            menu.layout(0, 0, menuWidth, menuHeight)
            val menuBitmap = Bitmap.createBitmap(menuWidth + (48 * density).toInt(), menuHeight + (40 * density).toInt(), Bitmap.Config.ARGB_8888)
            val menuCanvas = Canvas(menuBitmap)
            menuCanvas.drawColor(if (mode == ThemeMode.DARK) 0xFF0B0E16.toInt() else 0xFFE9ECF5.toInt())
            menuCanvas.save()
            menuCanvas.translate(24 * density, 20 * density)
            menu.draw(menuCanvas)
            menuCanvas.restore()
            saveBitmap(menuBitmap, "${suffix}_menu.png")

            // Controller menu with an active translation session
            FloatingBallOverlayService::class.java.getDeclaredMethod(
                "setCurrentSession",
                TranslationResult::class.java
            ).apply { isAccessible = true }.invoke(
                service,
                TranslationResult(
                    imageName = "",
                    width = 100,
                    height = 100,
                    bubbles = listOf(
                        BubbleTranslation(
                            id = 1,
                            rect = RectF(10f, 10f, 90f, 60f),
                            originalText = "こんにちは",
                            translatedText = "你好",
                            source = com.manga.translate.model.BubbleSource.BUBBLE_DETECTOR
                        )
                    )
                )
            )
            invoke(service, "syncOverlaySession")
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(200))
            menu.measure(
                View.MeasureSpec.makeMeasureSpec(menuWidth, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
            )
            val sessionMenuHeight = menu.measuredHeight.coerceAtMost((720 * density).toInt())
            menu.layout(0, 0, menuWidth, sessionMenuHeight)
            val sessionMenuBitmap = Bitmap.createBitmap(
                menuWidth + (48 * density).toInt(),
                sessionMenuHeight + (40 * density).toInt(),
                Bitmap.Config.ARGB_8888
            )
            val sessionMenuCanvas = Canvas(sessionMenuBitmap)
            sessionMenuCanvas.drawColor(if (mode == ThemeMode.DARK) 0xFF0B0E16.toInt() else 0xFFE9ECF5.toInt())
            sessionMenuCanvas.save()
            sessionMenuCanvas.translate(24 * density, 20 * density)
            menu.draw(sessionMenuCanvas)
            sessionMenuCanvas.restore()
            saveBitmap(sessionMenuBitmap, "${suffix}_menu_session.png")

            // Region picker
            invoke(service, "showTranslationRegionDialog")
            shadowOf(Looper.getMainLooper()).idle()
            val dialog = ShadowDialog.getLatestDialog()
            val root = dialog.findViewById<ViewGroup>(android.R.id.content).getChildAt(0) as ViewGroup
            val selector = root.getChildAt(0) as FloatingRegionSelectionView
            val screenW = service.resources.displayMetrics.widthPixels
            val screenH = service.resources.displayMetrics.heightPixels.coerceAtMost((720 * density).toInt())
            root.measure(
                View.MeasureSpec.makeMeasureSpec(screenW, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(screenH, View.MeasureSpec.EXACTLY)
            )
            root.layout(0, 0, screenW, screenH)
            val regionBitmap = Bitmap.createBitmap(screenW, screenH, Bitmap.Config.ARGB_8888)
            val regionCanvas = Canvas(regionBitmap)
            // Simulate a comic page underneath.
            regionCanvas.drawColor(0xFFF7F4EC.toInt())
            val pagePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFCFD6E6.toInt() }
            regionCanvas.drawRoundRect(RectF(screenW * 0.12f, screenH * 0.2f, screenW * 0.88f, screenH * 0.42f), 24f, 24f, pagePaint)
            regionCanvas.drawRoundRect(RectF(screenW * 0.12f, screenH * 0.5f, screenW * 0.88f, screenH * 0.78f), 24f, 24f, pagePaint)
            root.draw(regionCanvas)
            saveBitmap(regionBitmap, "${suffix}_region.png")
            dialog.dismiss()
            shadowOf(Looper.getMainLooper()).idle()
        } finally {
            controller.destroy()
        }
    }

    private fun saveBitmap(bitmap: Bitmap, name: String) {
        val output = File("build/reports/floating-ui/$name")
        output.parentFile?.mkdirs()
        output.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
    }

    private fun invoke(service: FloatingBallOverlayService, name: String) =
        FloatingBallOverlayService::class.java.getDeclaredMethod(name)
            .apply { isAccessible = true }.invoke(service)

    @Suppress("UNCHECKED_CAST")
    private fun <T> field(service: FloatingBallOverlayService, name: String): T =
        FloatingBallOverlayService::class.java.getDeclaredField(name)
            .apply { isAccessible = true }.get(service) as T
}