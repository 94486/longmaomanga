package com.manga.translate.offline

import com.manga.translate.model.TranslationLanguage

internal data class VoxLanguagePair(val source: String, val target: String)

/** Maps the app's translation-language preferences to the codes understood by VoxNexus. */
internal object VoxLanguageMapper {

    fun resolve(language: TranslationLanguage, targetKey: String): VoxLanguagePair {
        val target = targetCode(targetKey)
        val source = when (language) {
            TranslationLanguage.JA_TO_ZH -> "ja"
            TranslationLanguage.EN_TO_ZH -> "en"
            TranslationLanguage.KO_TO_ZH -> "ko"
            TranslationLanguage.ZH_HANS_TO_TARGET -> "zh-CN"
            TranslationLanguage.ZH_HANT_TO_TARGET -> "zh-TW"
            TranslationLanguage.CHN_ENG_TO_ZH -> "zh-CN"
            TranslationLanguage.FR_TO_ZH -> "fr"
            TranslationLanguage.ES_TO_ZH -> "es"
            TranslationLanguage.PT_TO_ZH -> "pt"
            TranslationLanguage.DE_TO_ZH -> "de"
            TranslationLanguage.IT_TO_ZH -> "it"
            TranslationLanguage.RU_TO_ZH -> "ru"
        }
        return VoxLanguagePair(source, target)
    }

    fun targetCode(targetKey: String): String {
        val key = targetKey.trim().lowercase()
        return when {
            key == "zh_hans" || key == "zh-cn" || key == "zh" -> "zh-CN"
            key == "zh_hant" || key == "zh-tw" || key == "zh-hant" -> "zh-TW"
            key == "pt_br" || key == "pt-br" || key == "pt" -> "pt"
            key == "en" || key == "ja" || key == "ko" || key == "fr" ||
                key == "de" || key == "es" || key == "it" || key == "ru" -> key
            key == "zh_hans" -> "zh-CN"
            else -> "zh-CN"
        }
    }
}