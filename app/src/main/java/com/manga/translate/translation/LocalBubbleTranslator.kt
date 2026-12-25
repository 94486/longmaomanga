package com.manga.translate.translation

import com.manga.translate.model.TranslationLanguage

internal data class LocalTranslationItem(val id: Int, val text: String)

/**
 * 文本气泡的翻译接口。
 *
 * 实现按输入顺序翻译气泡并返回 `id -> 译文`；空白或无意义气泡可以不出现在结果中。
 */
internal interface LocalBubbleTranslator {
    suspend fun translate(
        items: List<LocalTranslationItem>,
        language: TranslationLanguage,
        glossary: Map<String, String>,
        logTag: String
    ): Map<Int, String>
}