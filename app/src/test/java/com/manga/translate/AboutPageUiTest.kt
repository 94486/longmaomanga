package com.manga.translate

import android.graphics.Bitmap
import android.graphics.Canvas
import android.text.Spanned
import android.text.method.LinkMovementMethod
import android.text.style.URLSpan
import android.view.View
import android.widget.TextView
import androidx.core.text.HtmlCompat
import com.manga.translate.app.VersionInfo
import com.manga.translate.platform.SafeNestedScrollView
import com.manga.translate.settings.ui.AboutActivity
import com.manga.translate.theming.ThemePaletteRuntime
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AboutPageUiTest {
    @After
    fun clearPalette() = ThemePaletteRuntime.clear()

    @Test
    @Config(qualifiers = "zh-rCN-w320dp-h640dp-notnight-mdpi")
    fun `Chinese about page fits narrow light screen`() =
        verifyAboutPage("zh-light", "关于与鸣谢", "开源鸣谢", "作者", "开源地址", "开源协议", "返回")

    @Test
    @Config(qualifiers = "zh-rCN-w360dp-h780dp-night-mdpi")
    fun `Chinese about page renders dark preview`() =
        verifyAboutPage("zh-dark", "关于与鸣谢", "开源鸣谢", "作者", "开源地址", "开源协议", "返回")

    @Test
    @Config(qualifiers = "b+zh+Hant-w320dp-h640dp-night-mdpi")
    fun `Traditional Chinese about page fits narrow dark screen`() =
        verifyAboutPage("hant-dark", "關於與鳴謝", "開源鳴謝", "作者", "開源地址", "開源協議", "返回")

    @Test
    @Config(qualifiers = "en-w320dp-h640dp-notnight-mdpi")
    fun `English about page fits narrow light screen`() =
        verifyAboutPage(
            "en-light",
            "About & acknowledgments",
            "Open-source acknowledgments",
            "Author",
            "Open-source address",
            "License",
            "Back"
        )

    @Test
    @Config(qualifiers = "pt-rBR-w320dp-h640dp-notnight-mdpi")
    fun `Portuguese about page fits narrow light screen`() =
        verifyAboutPage(
            "pt-light",
            "Sobre e créditos",
            "Créditos de código aberto",
            "Autor",
            "Endereço do código-fonte",
            "Licença",
            "Voltar"
        )

    @Test
    @Config(qualifiers = "ru-w320dp-h640dp-night-mdpi")
    fun `Russian about page fits narrow dark screen`() =
        verifyAboutPage(
            "ru-dark",
            "О программе и благодарности",
            "Благодарности open source",
            "Автор",
            "Исходный код",
            "Лицензия",
            "Назад"
        )

    private fun verifyAboutPage(
        previewName: String,
        expectedTitle: String,
        expectedAckTitle: String,
        expectedAuthorLabel: String,
        expectedSourceLabel: String,
        expectedLicenseLabel: String,
        expectedBackLabel: String
    ) {
        val controller = Robolectric.buildActivity(AboutActivity::class.java).setup()
        val activity = controller.get()
        val config = activity.resources.configuration
        val density = config.densityDpi / 160f
        val width = (config.screenWidthDp * density).toInt()
        val height = (config.screenHeightDp * density).toInt()
        val decor = activity.window.decorView
        decor.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY)
        )
        decor.layout(0, 0, width, height)

        val title = activity.findViewById<TextView>(R.id.about_title)
        val back = activity.findViewById<View>(R.id.about_back_button)
        val appName = activity.findViewById<TextView>(R.id.about_app_name)
        val version = activity.findViewById<TextView>(R.id.about_version)
        val engine = activity.findViewById<TextView>(R.id.about_engine)
        val info = activity.findViewById<TextView>(R.id.about_info)
        val ackTitle = activity.findViewById<TextView>(R.id.about_ack_title)
        val ackSubtitle = activity.findViewById<TextView>(R.id.about_ack_subtitle)
        val ackModels = activity.findViewById<TextView>(R.id.about_ack_models)
        val ackDetection = activity.findViewById<TextView>(R.id.about_ack_detection)
        val ackComponents = activity.findViewById<TextView>(R.id.about_ack_components)
        val scroll = activity.findViewById<SafeNestedScrollView>(R.id.about_scroll)

        assertEquals(expectedTitle, title.text.toString())
        assertEquals(expectedBackLabel, back.contentDescription.toString())
        assertEquals(activity.getString(R.string.app_name), appName.text.toString())
        assertEquals(
            activity.getString(R.string.about_version_format, VersionInfo.versionName(activity)),
            version.text.toString()
        )
        assertTrue(engine.text.toString().contains("VoxNexus-MT-0.6B"))

        val infoText = info.text
        assertTrue(infoText is Spanned)
        val spanned = infoText as Spanned
        val infoString = spanned.toString()
        assertTrue(infoString.contains(expectedAuthorLabel))
        assertTrue(infoString.contains("略懂的大"))
        assertTrue(infoString.contains("https://github.com/94486/longmaomanga"))
        assertTrue(infoString.contains(expectedSourceLabel))
        assertTrue(infoString.contains(expectedLicenseLabel))
        assertTrue(infoString.contains("MITNC-1.0"))
        val links = spanned.getSpans(0, spanned.length, URLSpan::class.java)
        assertEquals(1, links.size)
        assertEquals("https://github.com/94486/longmaomanga", links[0].url)
        assertTrue(info.movementMethod is LinkMovementMethod)
        assertTrue(
            spanned.getSpans(0, spanned.length, android.text.style.StyleSpan::class.java).isNotEmpty()
        )

        assertEquals(expectedAckTitle, ackTitle.text.toString())
        assertTrue(ackSubtitle.text.toString().isNotBlank())
        listOf(
            "VoxNexus-MT-0.6B",
            "VoxNexus MT Community License 1.0",
            "Gemma Terms of Use",
            "llama.cpp",
            "MIT License",
            "LLVM libc++",
            "Apache-2.0 with LLVM Exceptions"
        ).forEach { assertTrue("Missing model acknowledgement: $it", ackModels.text.toString().contains(it)) }
        listOf(
            "Ultralytics YOLO26s-seg",
            "AGPL-3.0",
            "PP-OCRv6 Small",
            "OpenCV 4.12.0",
            "OpenCV FSR",
            "avif-coder",
            "libx265"
        ).forEach { assertTrue("Missing OCR/image acknowledgement: $it", ackDetection.text.toString().contains(it)) }
        listOf(
            "AndroidX / Jetpack",
            "Material Components for Android",
            "Kotlin / kotlinx.coroutines",
            "OkHttp / Okio",
            "Google LiteRT",
            "ONNX Runtime",
            "Zip4j",
            "PDFBox-Android",
            "Bouncy Castle",
            "Guava",
            "Google Play Core / Play Services"
        ).forEach { assertTrue("Missing runtime acknowledgement: $it", ackComponents.text.toString().contains(it)) }

        listOf(
            title, appName, version, engine, info,
            ackTitle, ackSubtitle, ackModels, ackDetection, ackComponents
        ).forEach(::assertTextFits)

        assertTrue("Narrow screen should scroll to the full acknowledgement list", scroll.canScrollVertically(1))
        savePreview(decor, previewName)
        scroll.fullScroll(View.FOCUS_DOWN)
        assertTrue("About page should scroll to the bottom", scroll.scrollY > 0)
        savePreview(decor, "$previewName-bottom")

        back.performClick()
        assertTrue("Back button should close the about page", activity.isFinishing)
    }

    private fun assertTextFits(view: TextView) {
        assertTrue("${view.text} has a layout", view.lineCount > 0)
        assertTrue(
            "${view.text} fits vertically",
            view.height >= view.layout.height + view.compoundPaddingTop + view.compoundPaddingBottom
        )
        repeat(view.lineCount) {
            assertEquals("${view.text} is not ellipsized", 0, view.layout.getEllipsisCount(it))
        }
    }

    private fun savePreview(view: View, name: String) {
        val output = File("build/reports/about-ui/$name.png")
        output.parentFile?.mkdirs()
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        output.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
    }
}