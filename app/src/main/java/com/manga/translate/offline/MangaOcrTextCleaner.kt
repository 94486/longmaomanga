package com.manga.translate.offline

import com.manga.translate.model.TranslationLanguage

/**
 * Prepares OCR line fragments of one manga bubble for VoxNexus.
 *
 * Japanese vertical OCR often emits small ruby/furigana lines (e.g. ひさま above 姫様) as separate
 * lines. Sending those to a sentence translator pollutes the result, so short pure-kana lines are
 * dropped when the bubble also contains kanji. The remaining fragments are joined into one sentence
 * so the model translates the whole bubble instead of isolated words.
 */
internal object MangaOcrTextCleaner {
    private val pureKana = Regex("^[ぁ-ゖァ-ヺー・]+$")

    fun prepare(text: String, language: TranslationLanguage): String {
        val lines = text.replace("\r\n", "\n").replace('\r', '\n')
            .split('\n')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        if (lines.isEmpty()) return ""
        val kept = if (language == TranslationLanguage.JA_TO_ZH) filterRubyLines(lines) else lines
        val separator = if (usesWordSpaces(language)) " " else ""
        return kept.joinToString(separator)
    }

    private fun filterRubyLines(lines: List<String>): List<String> {
        val hasKanji = lines.any { line -> line.any { it in '\u4e00'..'\u9fff' } }
        if (!hasKanji) return lines
        return lines.filterNot { line -> line.length <= 5 && pureKana.matches(line) }
    }

    private fun usesWordSpaces(language: TranslationLanguage): Boolean = when (language) {
        TranslationLanguage.JA_TO_ZH,
        TranslationLanguage.ZH_HANS_TO_TARGET,
        TranslationLanguage.ZH_HANT_TO_TARGET -> false
        TranslationLanguage.KO_TO_ZH -> false
        else -> true
    }
}