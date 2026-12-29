package com.manga.translate

import android.graphics.RectF
import com.manga.translate.library.TranslationQualityInspector
import com.manga.translate.library.TranslationQualityIssueType
import com.manga.translate.model.BubbleTranslation
import com.manga.translate.model.PageTranslationStatus
import com.manga.translate.model.TranslationMetadata
import com.manga.translate.model.TranslationResult
import com.manga.translate.storage.OcrStore
import com.manga.translate.storage.TranslationStore
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TranslationQualityInspectorTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun page(folder: File, name: String, content: String = "image-bytes"): File =
        File(folder, name).apply { writeText(content) }

    private fun fingerprint(image: File): TranslationMetadata =
        TranslationMetadata(mode = TranslationMetadata.MODE_STANDARD)
            .copy(
                sourceLastModified = image.lastModified(),
                sourceFileSize = image.length()
            )

    private fun translatedBubble(original: String = "原文", translated: String = "译文") =
        BubbleTranslation(
            id = 1,
            rect = RectF(0f, 0f, 40f, 40f),
            originalText = original,
            translatedText = translated
        )

    @Test
    fun `inspect classifies pages without modifying stored results`() {
        val folder = tempFolder.newFolder("manga")
        val store = TranslationStore()
        val ocrStore = OcrStore()

        val ok = page(folder, "01.jpg")
        store.save(
            ok,
            TranslationResult(
                "01.jpg", 100, 100, listOf(translatedBubble()),
                fingerprint(ok).copy(status = PageTranslationStatus.SUCCESS)
            )
        )
        val untranslated = page(folder, "02.jpg")
        val failed = page(folder, "03.jpg")
        store.save(
            failed,
            TranslationResult(
                "03.jpg", 100, 100, listOf(translatedBubble()),
                fingerprint(failed).copy(status = PageTranslationStatus.FAILED)
            )
        )
        val partial = page(folder, "04.jpg")
        val pendingBubble = BubbleTranslation(
            id = 1, rect = RectF(0f, 0f, 40f, 40f),
            originalText = "原文", translatedText = "",
            translationState = com.manga.translate.model.BubbleTranslationState.PENDING
        )
        store.save(
            partial,
            TranslationResult(
                "04.jpg", 100, 100, listOf(pendingBubble),
                fingerprint(partial).copy(status = PageTranslationStatus.PARTIAL)
            )
        )
        val emptied = page(folder, "05.jpg")
        store.save(
            emptied,
            TranslationResult(
                "05.jpg", 100, 100, emptyList(),
                fingerprint(emptied).copy(status = PageTranslationStatus.SUCCESS)
            )
        )
        ocrStore.ocrFileFor(emptied).writeText(
            """{"width":100,"height":100,"bubbles":[{"id":1,"left":0,"top":0,"right":20,"bottom":20,"text":"原文"}]}"""
        )
        val stale = page(folder, "06.jpg")
        // 直接写盘模拟旧版本/原图被替换后的过期译文：源文件指纹与当前图片不一致。
        store.translationFileFor(stale).writeText(
            """{"image":"06.jpg","width":100,"height":100,"metadata":{"sourceLastModified":1,"sourceFileSize":1,"mode":"standard","status":"success"},"bubbles":[{"id":1,"left":0,"top":0,"right":40,"bottom":40,"text":"译文","originalText":"原文","translatedText":"译文","translationState":"translated","source":"bubble_detector"}]}"""
        )
        val manual = page(folder, "07.jpg")
        store.save(
            manual,
            TranslationResult(
                "07.jpg", 100, 100, listOf(translatedBubble()),
                TranslationMetadata(
                    mode = TranslationMetadata.MODE_MANUAL,
                    status = PageTranslationStatus.PARTIAL,
                    sourceLastModified = 1L,
                    sourceFileSize = 1L
                )
            )
        )
        val skipped = page(folder, "08.jpg")
        store.save(
            skipped,
            TranslationResult(
                "08.jpg", 100, 100, emptyList(),
                fingerprint(skipped).copy(status = PageTranslationStatus.SKIPPED)
            )
        )
        val before = store.translationFileFor(ok).readText()

        val images = listOf(ok, untranslated, failed, partial, emptied, stale, manual, skipped)
        val report = TranslationQualityInspector(store, ocrStore).inspect(folder, images)

        assertEquals(8, report.totalPages)
        // 通过页：01 正常译文、07 手动编辑、08 主动跳过；其余 5 页对应下方问题列表。
        assertEquals(3, report.passedPages)
        assertFalse(report.isClean)
        assertEquals(
            listOf(
                TranslationQualityIssueType.UNTRANSLATED,
                TranslationQualityIssueType.FAILED,
                TranslationQualityIssueType.PARTIAL,
                TranslationQualityIssueType.EMPTY_TRANSLATION,
                TranslationQualityIssueType.STALE_SOURCE
            ),
            report.issues.map { it.type }
        )
        assertEquals(listOf(1, 2, 3, 4, 5), report.issues.map { it.pageIndex })
        assertEquals(before, store.translationFileFor(ok).readText())
    }

    @Test
    fun `collection chapters are reported with their chapter folder name`() {
        val folder = tempFolder.newFolder("collection")
        val chapter = File(folder, "ch01").apply { mkdirs() }
        val image = page(chapter, "01.jpg")
        val report = TranslationQualityInspector(TranslationStore(), OcrStore())
            .inspect(folder, listOf(image))
        assertEquals(1, report.issues.size)
        assertEquals("ch01", report.issues.single().chapterName)
        assertEquals(TranslationQualityIssueType.UNTRANSLATED, report.issues.single().type)
    }

    @Test
    fun `all translated folder is reported clean`() {
        val folder = tempFolder.newFolder("clean")
        val store = TranslationStore()
        val image = page(folder, "01.jpg")
        store.save(
            image,
            TranslationResult(
                "01.jpg", 100, 100, listOf(translatedBubble()),
                fingerprint(image).copy(status = PageTranslationStatus.SUCCESS)
            )
        )
        val report = TranslationQualityInspector(store, OcrStore()).inspect(folder, listOf(image))
        assertTrue(report.isClean)
        assertEquals(1, report.passedPages)
    }
}