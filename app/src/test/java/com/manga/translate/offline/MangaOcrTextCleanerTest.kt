package com.manga.translate.offline

import com.manga.translate.model.TranslationLanguage
import org.junit.Assert.assertEquals
import org.junit.Test

class MangaOcrTextCleanerTest {
    @Test
    fun `japanese bubble drops short pure kana ruby and joins into one sentence`() {
        val raw = "ひさま\n姫様\n失礼\nいたします!"
        assertEquals("姫様失礼いたします!", MangaOcrTextCleaner.prepare(raw, TranslationLanguage.JA_TO_ZH))
    }

    @Test
    fun `japanese bubble keeps kanji mixed and punctuated kana lines`() {
        val raw = "わかった、\nそんぶん\n存分に使え!"
        assertEquals("わかった、存分に使え!", MangaOcrTextCleaner.prepare(raw, TranslationLanguage.JA_TO_ZH))
    }

    @Test
    fun `all kana bubble is not stripped because there is no kanji anchor`() {
        val raw = "そうか\nわかった"
        assertEquals("そうかわかった", MangaOcrTextCleaner.prepare(raw, TranslationLanguage.JA_TO_ZH))
    }

    @Test
    fun `english fragments are joined with spaces`() {
        val raw = "I will protect\n the island!"
        assertEquals("I will protect the island!", MangaOcrTextCleaner.prepare(raw, TranslationLanguage.EN_TO_ZH))
    }
}