package com.manga.translate.offline

import com.manga.translate.model.TranslationLanguage
import org.junit.Assert.assertEquals
import org.junit.Test

class VoxLanguageMapperTest {
    @Test
    fun `japanese to simplified chinese maps to voxnexus codes`() {
        assertEquals(
            VoxLanguagePair("ja", "zh-CN"),
            VoxLanguageMapper.resolve(TranslationLanguage.JA_TO_ZH, "zh_hans")
        )
    }

    @Test
    fun `traditional chinese target maps to zh-TW`() {
        assertEquals(
            VoxLanguagePair("ja", "zh-TW"),
            VoxLanguageMapper.resolve(TranslationLanguage.JA_TO_ZH, "zh_hant")
        )
    }

    @Test
    fun `english korean and european sources map to their codes`() {
        assertEquals(VoxLanguagePair("en", "zh-CN"), VoxLanguageMapper.resolve(TranslationLanguage.EN_TO_ZH, "zh_hans"))
        assertEquals(VoxLanguagePair("ko", "zh-CN"), VoxLanguageMapper.resolve(TranslationLanguage.KO_TO_ZH, "zh_hans"))
        assertEquals(VoxLanguagePair("fr", "zh-CN"), VoxLanguageMapper.resolve(TranslationLanguage.FR_TO_ZH, "zh_hans"))
        assertEquals(VoxLanguagePair("ru", "en"), VoxLanguageMapper.resolve(TranslationLanguage.RU_TO_ZH, "en"))
    }

    @Test
    fun `chinese source to same target stays on same language`() {
        val pair = VoxLanguageMapper.resolve(TranslationLanguage.ZH_HANS_TO_TARGET, "zh_hans")
        assertEquals(VoxLanguagePair("zh-CN", "zh-CN"), pair)
    }

    @Test
    fun `unknown target falls back to simplified chinese`() {
        assertEquals("zh-CN", VoxLanguageMapper.targetCode("custom_language"))
        assertEquals("pt", VoxLanguageMapper.targetCode("pt_br"))
    }
}