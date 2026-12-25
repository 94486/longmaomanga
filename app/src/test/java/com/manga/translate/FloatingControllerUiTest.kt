package com.manga.translate

import android.content.res.Configuration
import android.graphics.Rect
import android.graphics.RectF
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.ScrollView
import android.widget.TextView
import com.manga.translate.floating.FloatingBallOverlayService
import com.manga.translate.floating.FloatingBallView
import com.manga.translate.floating.FloatingWindowController
import com.manga.translate.floating.createFloatingControllerContext
import com.manga.translate.floating.floatingControllerButtonTextColor
import com.manga.translate.model.BubbleSource
import com.manga.translate.model.BubbleTranslation
import com.manga.translate.model.FloatingBallGestureAction
import com.manga.translate.model.ThemeMode
import com.manga.translate.model.TranslationResult
import com.manga.translate.settings.SettingsStore
import com.manga.translate.theming.ThemePaletteRuntime
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
class FloatingControllerUiTest {
    @Test @Config(qualifiers = "en-w320dp-h480dp-notnight")
    fun narrowLightMenuKeepsBallStill() = checkMenu()

    @Test @Config(qualifiers = "ru-w320dp-h480dp-night")
    fun narrowDarkMenuWrapsAndScrolls() = checkMenu(leftBottom = true)

    @Test @Config(qualifiers = "pt-rBR-w480dp-h320dp-notnight")
    fun landscapeMenuStaysWithinScreen() = checkMenu()

    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    @Test fun opacityChangesReachExistingOverlay() {
        val controller = Robolectric.buildService(FloatingBallOverlayService::class.java).create()
        val service = controller.get()
        val store = SettingsStore(service)
        val original = store.loadFloatingBubbleRenderSettings()
        try {
            store.saveFloatingBubbleRenderSettings(original.copy(opacityPercent = 40))
            invoke(service, "showDetectionOverlay")
            shadowOf(Looper.getMainLooper()).idle()
            val overlay = field<com.manga.translate.floating.FloatingDetectionOverlayView>(service, "detectionOverlayView")
            val paint = com.manga.translate.floating.FloatingDetectionOverlayView::class.java
                .getDeclaredField("boxPaint").apply { isAccessible = true }.get(overlay) as android.graphics.Paint
            assertEquals(102, paint.alpha)
            store.saveFloatingBubbleRenderSettings(original.copy(opacityPercent = 100))
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(255, paint.alpha)
        } finally {
            store.saveFloatingBubbleRenderSettings(original)
            controller.destroy()
        }
    }

    private fun checkMenu(leftBottom: Boolean = false) {
        val controller = Robolectric.buildService(FloatingBallOverlayService::class.java).create()
        val service = controller.get()
        try {
            invoke(service, "showControllerOverlay")
            shadowOf(Looper.getMainLooper()).idle()
            val ball = field<View>(service, "controllerBallView")
            val root = field<ViewGroup>(service, "controllerRoot")
            val menu = field<ViewGroup>(service, "controllerMenuPanel")
            val params = field<WindowManager.LayoutParams>(service, "controllerLayoutParams")
            if (leftBottom) {
                val frame = Rect().also(root::getWindowVisibleDisplayFrame)
                params.x = 0
                params.y = (frame.height() - ball.height).coerceAtLeast(0)
                field<FloatingWindowController>(service, "windowManager").updateViewLayout(root, params)
                shadowOf(Looper.getMainLooper()).idle()
            }
            val originalX = params.x
            val originalY = params.y
            val originalLocation = IntArray(2).also(ball::getLocationOnScreen)
            assertEquals(1, root.childCount)
            assertTrue(ball is FloatingBallView)
            assertNotNull(ball.contentDescription)
            assertEquals(FloatingBallView.State.IDLE, (ball as FloatingBallView).state)
            assertFalse(menu.isShown)
            val labels = descendantTextViews(menu).map { it.text.toString() }
            assertTrue(labels.contains(service.getString(R.string.overlay_translate_screen_button)))
            assertTrue(labels.contains(service.getString(R.string.floating_menu_open_settings)))
            assertTrue(labels.contains(service.getString(R.string.overlay_swipe_translate_button)))
            assertTrue(labels.contains(service.getString(R.string.floating_detection_region_title)))
            assertTrue(labels.contains(service.getString(R.string.floating_menu_idle_hint)))
            assertEquals(
                View.GONE,
                field<View>(service, "resultActionsGroup").visibility
            )
            assertFalse(labels.contains(service.getString(R.string.overlay_retranslate_screen_button)))
            assertFalse(labels.contains(service.getString(R.string.floating_only_bubbles_on)))
            assertFalse(labels.contains(service.getString(R.string.floating_only_bubbles_off)))

            // Exercise the real long-press handler, including release and reopening.
            repeat(2) {
                val down = MotionEvent.obtain(0, 0, MotionEvent.ACTION_DOWN, 24f, 24f, 0)
                ball.dispatchTouchEvent(down)
                down.recycle()
                shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(
                    ViewConfiguration.getLongPressTimeout().toLong() + 1))
                assertTrue(menu.isShown)
                val after = IntArray(2).also(ball::getLocationOnScreen)
                assertArrayEquals(originalLocation, after)
                assertEquals(originalX, params.x)
                assertEquals(originalY, params.y)
                val up = MotionEvent.obtain(0, 600, MotionEvent.ACTION_UP, 24f, 24f, 0)
                ball.dispatchTouchEvent(up)
                up.recycle()
                shadowOf(Looper.getMainLooper()).idle()
                assertTrue(menu.isShown)

                val panel = (menu.parent as View).parent as View
                val panelLocation = IntArray(2).also(panel::getLocationOnScreen)
                val frame = Rect().also(root::getWindowVisibleDisplayFrame)
                val panelRect = Rect(panelLocation[0], panelLocation[1],
                    panelLocation[0] + panel.width, panelLocation[1] + panel.height)
                assertTrue("panel=$panelRect frame=$frame", frame.contains(panelRect))
                val ballRect = Rect(after[0], after[1], after[0] + ball.width, after[1] + ball.height)
                assertFalse(Rect.intersects(ballRect, panelRect))
                val density = service.resources.displayMetrics.density
                assertTrue(panel.width <= (236 * density).toInt())

                // Long localized labels remain readable and are never truncated.
                val visibleLabels = descendantTextViews(menu).filter {
                    it.isShown && it.text.isNotEmpty()
                }
                assertTrue(visibleLabels.isNotEmpty())
                for (label in visibleLabels) {
                    assertTrue(label.width <= panel.width)
                    assertTrue(label.textSize / service.resources.displayMetrics.scaledDensity <= 14.1f)
                    assertNull(label.ellipsize)
                    val layout = label.layout
                    assertNotNull(layout)
                    assertEquals(label.text.length, layout.getLineEnd(layout.lineCount - 1))
                }
                val scroll = menu.parent as ScrollView
                scroll.measure(View.MeasureSpec.makeMeasureSpec(panel.width, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec((80 * density).toInt(), View.MeasureSpec.AT_MOST))
                scroll.layout(0, 0, scroll.measuredWidth, scroll.measuredHeight)
                assertTrue(menu.height > scroll.height)
                scroll.scrollTo(0, menu.height)
                assertTrue(scroll.scrollY > 0)

                FloatingBallOverlayService::class.java.getDeclaredMethod(
                    "setMenuVisibility", View::class.java, Boolean::class.javaPrimitiveType
                ).apply { isAccessible = true }.invoke(service, menu, false)
                shadowOf(Looper.getMainLooper()).idle()
                assertFalse(panel.isAttachedToWindow)
                assertArrayEquals(originalLocation, IntArray(2).also(ball::getLocationOnScreen))
            }
            FloatingBallOverlayService::class.java.getDeclaredMethod(
                "showProgressStatus", String::class.java, Boolean::class.javaPrimitiveType
            ).apply { isAccessible = true }.invoke(service, "A long progress message that wraps across lines", true)
            shadowOf(Looper.getMainLooper()).idle()
            assertArrayEquals(originalLocation, IntArray(2).also(ball::getLocationOnScreen))
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(3))
            assertFalse(field<View>(service, "progressStatusView").isShown)
        } finally {
            controller.destroy()
        }
    }

    @Test fun ballGestureTogglesDisplayClearsSessionAndSettingsRowOpensSettingsTab() {
        val controller = Robolectric.buildService(FloatingBallOverlayService::class.java).create()
        val service = controller.get()
        try {
            invoke(service, "showControllerOverlay")
            invoke(service, "showDetectionOverlay")
            shadowOf(Looper.getMainLooper()).idle()
            val settings = SettingsStore(service)
            settings.saveFloatingTranslationVisible(true)
            val menu = field<ViewGroup>(service, "controllerMenuPanel")
            val ball = field<FloatingBallView>(service, "controllerBallView")
            val overlay = field<View>(service, "detectionOverlayView")
            assertEquals(FloatingBallView.SessionDisplay.NONE, ball.sessionDisplay)
            assertEquals(View.GONE, field<View>(service, "resultActionsGroup").visibility)

            setSession(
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
                            source = BubbleSource.BUBBLE_DETECTOR
                        )
                    )
                )
            )
            invoke(service, "syncOverlaySession")
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(FloatingBallView.SessionDisplay.TRANSLATION, ball.sessionDisplay)
            assertEquals(View.VISIBLE, overlay.visibility)
            assertEquals(View.VISIBLE, field<View>(service, "resultActionsGroup").visibility)
            val sessionLabels = descendantTextViews(menu).map { it.text.toString() }
            assertTrue(sessionLabels.contains(service.getString(R.string.overlay_retranslate_screen_button)))
            assertTrue(sessionLabels.contains(service.getString(R.string.floating_action_show_original)))
            assertTrue(sessionLabels.contains(service.getString(R.string.floating_action_edit)))
            assertTrue(sessionLabels.contains(service.getString(R.string.floating_action_clear)))
            assertTrue(sessionLabels.contains(service.getString(R.string.floating_menu_session_hint)))

            invokeGesture(service, FloatingBallGestureAction.TOGGLE_DISPLAY, menu)
            shadowOf(Looper.getMainLooper()).idle()
            assertFalse(settings.loadFloatingTranslationVisible())
            assertEquals(FloatingBallView.SessionDisplay.ORIGINAL, ball.sessionDisplay)
            assertEquals(View.INVISIBLE, overlay.visibility)
            assertTrue(field<TextView>(service, "progressStatusView").text.toString()
                .contains(service.getString(R.string.floating_show_original_feedback)))
            val originalLabels = descendantTextViews(menu).map { it.text.toString() }
            assertTrue(originalLabels.contains(service.getString(R.string.floating_action_show_translation)))

            invokeGesture(service, FloatingBallGestureAction.TOGGLE_DISPLAY, menu)
            shadowOf(Looper.getMainLooper()).idle()
            assertTrue(settings.loadFloatingTranslationVisible())
            assertEquals(FloatingBallView.SessionDisplay.TRANSLATION, ball.sessionDisplay)
            assertEquals(View.VISIBLE, overlay.visibility)

            invokeGesture(service, FloatingBallGestureAction.CLEAR_SCREEN, menu)
            shadowOf(Looper.getMainLooper()).idle()
            assertNull(currentSession(service))
            assertEquals(FloatingBallView.SessionDisplay.NONE, ball.sessionDisplay)
            assertEquals(View.INVISIBLE, overlay.visibility)
            assertEquals(View.GONE, field<View>(service, "resultActionsGroup").visibility)
            assertTrue(field<TextView>(service, "progressStatusView").text.toString()
                .contains(service.getString(R.string.floating_session_cleared_feedback)))
            val idleLabels = descendantTextViews(menu).map { it.text.toString() }
            assertTrue(idleLabels.contains(service.getString(R.string.overlay_translate_screen_button)))
            assertTrue(idleLabels.contains(service.getString(R.string.floating_menu_idle_hint)))

            invokeGesture(service, FloatingBallGestureAction.TOGGLE_DISPLAY, menu)
            shadowOf(Looper.getMainLooper()).idle()
            assertTrue(field<TextView>(service, "progressStatusView").text.toString()
                .contains(service.getString(R.string.floating_toggle_unavailable_feedback)))

            FloatingBallOverlayService::class.java.getDeclaredMethod(
                "setMenuVisibility", View::class.java, Boolean::class.javaPrimitiveType
            ).apply { isAccessible = true }.invoke(service, menu, true)
            shadowOf(Looper.getMainLooper()).idle()
            val settingsLabel = descendantTextViews(menu).first {
                it.text.toString() == service.getString(R.string.floating_menu_open_settings)
            }
            (settingsLabel.parent as View).performClick()
            val started = shadowOf(service).nextStartedActivity
            assertNotNull(started)
            assertEquals(com.manga.translate.app.MainActivity::class.java.name, started.component?.className)
            assertTrue(started.getBooleanExtra(com.manga.translate.app.MainActivity.EXTRA_OPEN_SETTINGS_TAB, false))
        } finally {
            controller.destroy()
        }
    }

    @Test fun busyPrimaryActionCancelsAndEditModeIgnoresSingleTap() {
        val controller = Robolectric.buildService(FloatingBallOverlayService::class.java).create()
        val service = controller.get()
        try {
            invoke(service, "showControllerOverlay")
            invoke(service, "showDetectionOverlay")
            shadowOf(Looper.getMainLooper()).idle()
            val menu = field<ViewGroup>(service, "controllerMenuPanel")
            val ball = field<FloatingBallView>(service, "controllerBallView")
            val labels = descendantTextViews(menu)
            setSession(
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
                            source = BubbleSource.BUBBLE_DETECTOR
                        )
                    )
                )
            )
            invoke(service, "syncOverlaySession")
            shadowOf(Looper.getMainLooper()).idle()

            FloatingBallOverlayService::class.java.getDeclaredMethod(
                "enterEditMode",
                Boolean::class.javaPrimitiveType
            ).apply { isAccessible = true }.invoke(service, false)
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(View.VISIBLE, field<View>(service, "editMenuGroup").visibility)
            assertEquals(View.GONE, field<View>(service, "resultActionsGroup").visibility)

            invokeGesture(service, FloatingBallGestureAction.START_TRANSLATE, menu)
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(FloatingBallView.State.IDLE, ball.state)
            assertEquals(View.VISIBLE, field<View>(service, "editMenuGroup").visibility)
            assertNotNull(currentSession(service))
            assertTrue(field<TextView>(service, "progressStatusView").text.toString()
                .contains(service.getString(R.string.floating_edit_mode_active_hint)))

            FloatingBallOverlayService::class.java.getDeclaredMethod("cancelEditSession")
                .apply { isAccessible = true }.invoke(service)
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(View.GONE, field<View>(service, "editMenuGroup").visibility)
            assertEquals(View.VISIBLE, field<View>(service, "resultActionsGroup").visibility)

            FloatingBallOverlayService::class.java.getDeclaredMethod(
                "updateBallState",
                FloatingBallView.State::class.java
            ).apply { isAccessible = true }.invoke(service, FloatingBallView.State.BUSY)
            shadowOf(Looper.getMainLooper()).idle()
            assertTrue(labels.any {
                it.text.toString() == service.getString(R.string.floating_cancel_translation_button)
            })
            assertTrue(labels.any {
                it.text.toString() == service.getString(R.string.floating_menu_busy_hint)
            })
            assertEquals(View.GONE, field<View>(service, "resultActionsGroup").visibility)
            assertEquals(
                service.getString(R.string.floating_ball_desc_busy),
                ball.contentDescription.toString()
            )

            invokeGesture(service, FloatingBallGestureAction.START_TRANSLATE, menu)
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(FloatingBallView.State.IDLE, ball.state)
            assertNotNull(currentSession(service))
            assertTrue(field<TextView>(service, "progressStatusView").text.toString()
                .contains(service.getString(R.string.floating_translation_cancelled_feedback)))
            assertTrue(labels.any {
                it.text.toString() == service.getString(R.string.overlay_retranslate_screen_button)
            })
        } finally {
            controller.destroy()
        }
    }

    @Test fun singleTapRetranslatesEvenWhenSessionExists() {
        val controller = Robolectric.buildService(FloatingBallOverlayService::class.java).create()
        val service = controller.get()
        try {
            invoke(service, "showControllerOverlay")
            invoke(service, "showDetectionOverlay")
            shadowOf(Looper.getMainLooper()).idle()
            val settings = SettingsStore(service)
            settings.saveFloatingTranslationVisible(true)
            val menu = field<ViewGroup>(service, "controllerMenuPanel")
            val ball = field<FloatingBallView>(service, "controllerBallView")
            setSession(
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
                            source = BubbleSource.BUBBLE_DETECTOR
                        )
                    )
                )
            )
            invoke(service, "syncOverlaySession")
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(FloatingBallView.SessionDisplay.TRANSLATION, ball.sessionDisplay)

            invokeGesture(service, FloatingBallGestureAction.START_TRANSLATE, menu)
            shadowOf(Looper.getMainLooper()).idle()
            assertTrue(settings.loadFloatingTranslationVisible())
            assertEquals(FloatingBallView.SessionDisplay.TRANSLATION, ball.sessionDisplay)
            assertEquals(FloatingBallView.State.ERROR, ball.state)
            assertTrue(field<TextView>(service, "progressStatusView").text.toString()
                .contains(service.getString(R.string.floating_capture_not_ready)))
        } finally {
            controller.destroy()
        }
    }

    @Test fun overlayHonorsExplicitThemeAndCustomTextColor() {
        val controller = Robolectric.buildService(FloatingBallOverlayService::class.java).create()
        try {
            val service = controller.get()
            val settings = SettingsStore(service)
            for (mode in listOf(ThemeMode.LIGHT, ThemeMode.DARK, ThemeMode.FOLLOW_SYSTEM)) {
                settings.saveThemeMode(mode)
                val context = createFloatingControllerContext(service, settings)
                if (mode != ThemeMode.FOLLOW_SYSTEM) {
                    assertEquals(
                        if (mode == ThemeMode.DARK) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO,
                        context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
                    )
                }
                val color = floatingControllerButtonTextColor(context, settings)
                assertNotEquals(0, color)
            }
        } finally {
            ThemePaletteRuntime.clear()
            controller.destroy()
        }
    }

    private fun invoke(service: FloatingBallOverlayService, name: String) =
        FloatingBallOverlayService::class.java.getDeclaredMethod(name)
            .apply { isAccessible = true }.invoke(service)

    private fun invokeGesture(
        service: FloatingBallOverlayService,
        action: FloatingBallGestureAction,
        menu: View
    ) {
        FloatingBallOverlayService::class.java.getDeclaredMethod(
            "performFloatingBallGestureAction",
            FloatingBallGestureAction::class.java,
            View::class.java
        ).apply { isAccessible = true }.invoke(service, action, menu)
    }

    private fun setSession(service: FloatingBallOverlayService, value: TranslationResult?) {
        FloatingBallOverlayService::class.java.getDeclaredMethod(
            "setCurrentSession",
            TranslationResult::class.java
        ).apply { isAccessible = true }.invoke(service, value)
    }

    private fun currentSession(service: FloatingBallOverlayService): TranslationResult? {
        return FloatingBallOverlayService::class.java.getDeclaredMethod("getCurrentSession")
            .apply { isAccessible = true }.invoke(service) as TranslationResult?
    }

    private fun descendantTextViews(view: ViewGroup): List<TextView> {
        val result = mutableListOf<TextView>()
        for (index in 0 until view.childCount) {
            when (val child = view.getChildAt(index)) {
                is TextView -> result += child
                is ViewGroup -> result += descendantTextViews(child)
            }
        }
        return result
    }

    @Suppress("UNCHECKED_CAST")
    private fun <T> field(service: FloatingBallOverlayService, name: String): T =
        FloatingBallOverlayService::class.java.getDeclaredField(name)
            .apply { isAccessible = true }.get(service) as T
}
