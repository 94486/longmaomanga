package com.manga.translate

import android.app.Dialog
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import com.manga.translate.floating.FloatingBallOverlayService
import com.manga.translate.floating.FloatingRegionSelectionView
import com.manga.translate.settings.SettingsStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

@RunWith(RobolectricTestRunner::class)
class FloatingTranslationRegionDialogTest {
    @Test @Config(qualifiers = "en-w320dp-h480dp-notnight")
    fun narrowLightDialogSavesAndResetsRegion() = checkDialog()

    @Test @Config(qualifiers = "ru-w320dp-h480dp-night")
    fun narrowDarkDialogSupportsMoveResetAndCancel() = checkDialog()

    private fun checkDialog() {
        val controller = Robolectric.buildService(FloatingBallOverlayService::class.java).create()
        val service = controller.get()
        val settings = SettingsStore(service)
        settings.saveFloatingTranslateApiSettings(settings.loadFloatingTranslateApiSettings().copy(
            detectionTopInsetPercent = 10, detectionBottomInsetPercent = 20))
        val show = FloatingBallOverlayService::class.java.getDeclaredMethod("showTranslationRegionDialog")
            .apply { isAccessible = true }
        try {
            show.invoke(service)
            var dialog = ShadowDialog.getLatestDialog()
            fun selector(dialog: Dialog): FloatingRegionSelectionView =
                (dialog.findViewById<ViewGroup>(android.R.id.content).getChildAt(0) as ViewGroup)
                    .getChildAt(0) as FloatingRegionSelectionView
            val selection = selector(dialog)
            assertEquals(0.1f, selection.selectedRegion().top, 0.001f)
            assertEquals(0.8f, selection.selectedRegion().bottom, 0.001f)
            val confirm = dialog.findViewById<View>(R.id.region_confirm)!!
            val reset = dialog.findViewById<View>(R.id.region_reset)!!
            val hint = dialog.findViewById<TextView>(R.id.region_hint)!!
            assertTrue("enabled=${confirm.isEnabled} region=${selection.selectedRegion()} hint=${hint.text}", confirm.isEnabled)
            assertTrue(hint.text.contains("×"))
            val density = service.resources.displayMetrics.density
            val actionBar = confirm.parent as View
            val controls = actionBar.parent as View
            controls.measure(
                View.MeasureSpec.makeMeasureSpec((280 * density).toInt(), View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec((140 * density).toInt(), View.MeasureSpec.EXACTLY))
            controls.layout(0, 0, controls.measuredWidth, controls.measuredHeight)
            assertTrue(actionBar.height > 0)

            val metrics = android.util.DisplayMetrics()
            @Suppress("DEPRECATION")
            service.getSystemService(android.hardware.display.DisplayManager::class.java)
                .getDisplay(android.view.Display.DEFAULT_DISPLAY).getRealMetrics(metrics)
            fun touch(action: Int, x: Float, y: Float) {
                val event = MotionEvent.obtain(0, 1, action,
                    x * metrics.widthPixels, y * metrics.heightPixels, 0)
                selection.onTouchEvent(event)
                event.recycle()
            }

            // Reset clears the region; confirm is disabled until a valid selection is drawn.
            reset.performClick()
            assertFalse(confirm.isEnabled)
            assertEquals(service.getString(R.string.floating_region_hint_drag), hint.text.toString())
            assertTrue(selection.selectedRegion().isEmpty)

            // Reverse dragging works, and lifting the finger does not save the region.
            touch(MotionEvent.ACTION_DOWN, 0.8f, 0.7f)
            assertFalse(confirm.isEnabled)
            touch(MotionEvent.ACTION_UP, 0.2f, 0.3f)
            assertTrue("enabled=${confirm.isEnabled} region=${selection.selectedRegion()} hint=${hint.text} metrics=${metrics.widthPixels}x${metrics.heightPixels}", confirm.isEnabled)
            assertTrue(hint.text.contains("×"))
            assertEquals(10, settings.loadFloatingTranslateApiSettings().detectionTopInsetPercent)
            val selected = selection.selectedRegion()
            assertEquals(0.2f, selected.left, 0.001f)
            assertEquals(0.3f, selected.top, 0.001f)
            assertEquals(0.8f, selected.right, 0.001f)
            assertEquals(0.7f, selected.bottom, 0.001f)

            // Tapping inside keeps the selection.
            touch(MotionEvent.ACTION_DOWN, 0.4f, 0.4f)
            touch(MotionEvent.ACTION_UP, 0.4f, 0.4f)
            assertEquals(selected, selection.selectedRegion())
            // Starting outside and cancelling restores the previous region.
            touch(MotionEvent.ACTION_DOWN, 0.05f, 0.95f)
            touch(MotionEvent.ACTION_CANCEL, 0.9f, 0.9f)
            assertEquals(selected, selection.selectedRegion())
            assertTrue("enabled=${confirm.isEnabled} region=${selection.selectedRegion()} hint=${hint.text}", confirm.isEnabled)

            // Dragging inside the selection moves it without changing confirm state.
            touch(MotionEvent.ACTION_DOWN, 0.4f, 0.4f)
            touch(MotionEvent.ACTION_MOVE, 0.45f, 0.45f)
            touch(MotionEvent.ACTION_UP, 0.45f, 0.45f)
            assertTrue("enabled=${confirm.isEnabled} region=${selection.selectedRegion()} hint=${hint.text}", confirm.isEnabled)
            assertEquals(0.25f, selection.selectedRegion().left, 0.001f)
            assertEquals(0.35f, selection.selectedRegion().top, 0.001f)
            assertEquals(0.85f, selection.selectedRegion().right, 0.001f)
            assertEquals(0.75f, selection.selectedRegion().bottom, 0.001f)

            // Redraw the expected region and save.
            reset.performClick()
            touch(MotionEvent.ACTION_DOWN, 0.8f, 0.7f)
            touch(MotionEvent.ACTION_UP, 0.2f, 0.3f)
            confirm.performClick()
            shadowOf(android.os.Looper.getMainLooper()).idle()
            assertEquals(30, settings.loadFloatingTranslateApiSettings().detectionTopInsetPercent)
            assertEquals(30, settings.loadFloatingTranslateApiSettings().detectionBottomInsetPercent)
            assertEquals(20 to 20, SettingsStore(service).loadFloatingDetectionHorizontalInsets())

            show.invoke(service)
            dialog = ShadowDialog.getLatestDialog()
            dialog.findViewById<View>(R.id.region_full_screen).performClick()
            assertEquals(0f, selector(dialog).selectedRegion().top, 0.001f)
            dialog.findViewById<View>(R.id.region_cancel).performClick()
            shadowOf(android.os.Looper.getMainLooper()).idle()
            assertEquals(30, settings.loadFloatingTranslateApiSettings().detectionTopInsetPercent)
            assertEquals(20 to 20, SettingsStore(service).loadFloatingDetectionHorizontalInsets())

            show.invoke(service)
            dialog = ShadowDialog.getLatestDialog()
            dialog.findViewById<View>(R.id.region_full_screen).performClick()
            dialog.findViewById<View>(R.id.region_confirm).performClick()
            shadowOf(android.os.Looper.getMainLooper()).idle()
            assertEquals(0, settings.loadFloatingTranslateApiSettings().detectionTopInsetPercent)
            assertEquals(0, settings.loadFloatingTranslateApiSettings().detectionBottomInsetPercent)
            assertEquals(0 to 0, SettingsStore(service).loadFloatingDetectionHorizontalInsets())
        } finally {
            controller.destroy()
        }
    }
}