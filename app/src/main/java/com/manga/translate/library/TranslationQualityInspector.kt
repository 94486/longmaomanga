package com.manga.translate.library

import com.manga.translate.model.PageTranslationStatus
import com.manga.translate.model.deriveStatus
import com.manga.translate.storage.OcrStore
import com.manga.translate.storage.TranslationStore
import java.io.File

/** 译后质检的问题类别，按关注优先级从高到低排列。 */
enum class TranslationQualityIssueType(val ordinalPriority: Int) {
    FAILED(0),
    PARTIAL(1),
    EMPTY_TRANSLATION(2),
    UNTRANSLATED(3),
    STALE_SOURCE(4)
}

data class TranslationQualityIssue(
    val type: TranslationQualityIssueType,
    /** 从 0 开始的页索引（合集为按章节顺序展平后的页索引）。 */
    val pageIndex: Int,
    val imageFile: File,
    /** 合集里的章节文件夹名；非合集为 null。 */
    val chapterName: String? = null
)

data class TranslationQualityReport(
    val totalPages: Int,
    val issues: List<TranslationQualityIssue>
) {
    val passedPages: Int get() = (totalPages - issues.size).coerceAtLeast(0)
    val isClean: Boolean get() = issues.isEmpty()
}

/**
 * 只读的译后质检：逐页读取已落盘的译文 sidecar，按用户可处理的维度归类问题，
 * 不修改任何译文、OCR 缓存或进度文件。手动编辑过的 `manual` 页和用户主动跳过的页视为已确认。
 */
class TranslationQualityInspector(
    private val translationStore: TranslationStore,
    private val ocrStore: OcrStore = OcrStore()
) {
    fun inspect(folder: File, images: List<File>): TranslationQualityReport {
        val issues = ArrayList<TranslationQualityIssue>()
        images.forEachIndexed { index, image ->
            val type = classify(folder, image) ?: return@forEachIndexed
            issues += TranslationQualityIssue(
                type = type,
                pageIndex = index,
                imageFile = image,
                chapterName = chapterNameOf(folder, image)
            )
        }
        return TranslationQualityReport(totalPages = images.size, issues = issues)
    }

    private fun classify(folder: File, image: File): TranslationQualityIssueType? {
        val result = translationStore.load(image) ?: return TranslationQualityIssueType.UNTRANSLATED
        if (result.metadata.isManual()) return null
        val declared = result.metadata.status
        if (declared == PageTranslationStatus.FAILED) return TranslationQualityIssueType.FAILED
        if (declared == PageTranslationStatus.SKIPPED) return null
        val derived = result.deriveStatus()
        if (declared == PageTranslationStatus.PARTIAL || derived == PageTranslationStatus.PARTIAL) {
            return TranslationQualityIssueType.PARTIAL
        }
        if (hasSourceTextWithoutTranslation(image, result)) {
            return TranslationQualityIssueType.EMPTY_TRANSLATION
        }
        if (result.metadata.sourceFileSize > 0L && !result.metadata.matchesSource(image)) {
            return TranslationQualityIssueType.STALE_SOURCE
        }
        return null
    }

    private fun hasSourceTextWithoutTranslation(
        image: File,
        result: com.manga.translate.model.TranslationResult
    ): Boolean {
        if (result.bubbles.any { it.hasDisplayText() }) return false
        if (result.bubbles.any { it.originalText.isNotBlank() }) return true
        val ocrHasText = runCatching {
            ocrStore.load(image)?.bubbles?.any { it.text.isNotBlank() } == true
        }.getOrDefault(false)
        return ocrHasText
    }

    private fun chapterNameOf(folder: File, image: File): String? {
        val parent = image.parentFile ?: return null
        return if (parent.absolutePath != folder.absolutePath) parent.name else null
    }
}