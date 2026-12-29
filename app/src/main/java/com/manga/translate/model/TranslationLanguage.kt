package com.manga.translate.model

import android.content.Context
import androidx.annotation.StringRes
import com.manga.translate.R
import com.manga.translate.offline.LocalOcrAvailability
import com.manga.translate.platform.PromptAssetResolver

enum class TranslationLanguage(
    val prefValue: String,
    @param:StringRes val sourceNameResId: Int
) {
    JA_TO_ZH("ja_to_zh", R.string.translation_source_japanese),
    EN_TO_ZH("en_to_zh", R.string.translation_source_english),
    KO_TO_ZH("ko_to_zh", R.string.translation_source_korean),
    ZH_HANS_TO_TARGET("zh_hans_to_target", R.string.translation_source_simplified_chinese),
    ZH_HANT_TO_TARGET("zh_hant_to_target", R.string.translation_source_traditional_chinese),
    CHN_ENG_TO_ZH("chn_eng_to_zh", R.string.translation_source_mixed_chinese_english),
    FR_TO_ZH("fr_to_zh", R.string.translation_source_french),
    ES_TO_ZH("es_to_zh", R.string.translation_source_spanish),
    PT_TO_ZH("pt_to_zh", R.string.translation_source_portuguese),
    DE_TO_ZH("de_to_zh", R.string.translation_source_german),
    IT_TO_ZH("it_to_zh", R.string.translation_source_italian),
    RU_TO_ZH("ru_to_zh", R.string.translation_source_russian);

    fun displayName(context: Context): String {
        return context.getString(
            R.string.translation_language_pair_format,
            context.getString(sourceNameResId),
            PromptAssetResolver.translationTargetDisplayName(context)
        )
    }

    /**
     * Whether the bundled offline OCR pipeline can read this source language.
     * Korean needs the optional Korean PP-OCRv5 model assets; Russian has no
     * local OCR engine at all and must stay hidden from offline pickers.
     */
    fun supportsLocalOcr(): Boolean {
        return when (this) {
            JA_TO_ZH, EN_TO_ZH, ZH_HANS_TO_TARGET, ZH_HANT_TO_TARGET, CHN_ENG_TO_ZH,
            FR_TO_ZH, ES_TO_ZH, PT_TO_ZH, DE_TO_ZH, IT_TO_ZH -> true
            KO_TO_ZH -> LocalOcrAvailability.koreanOcrAvailable
            RU_TO_ZH -> false
        }
    }

    fun usesLatinOcr(): Boolean {
        return this in setOf(EN_TO_ZH, FR_TO_ZH, ES_TO_ZH, PT_TO_ZH, DE_TO_ZH, IT_TO_ZH)
    }

    companion object {
        fun fromPref(value: String?): TranslationLanguage {
            return entries.firstOrNull { it.prefValue == value || it.name == value } ?: JA_TO_ZH
        }

        fun fromString(value: String?): TranslationLanguage = fromPref(value)

        fun supportedForOcr(useLocalOcr: Boolean): List<TranslationLanguage> {
            return if (useLocalOcr) {
                entries.filter { it.supportsLocalOcr() }
            } else {
                entries
            }
        }

        /**
         * Floating translation shares the same offline OCR/model capabilities
         * as library translation, so every language offered on pages is also
         * selectable for overlay translation.
         */
        fun supportedForFloating(useLocalOcr: Boolean): List<TranslationLanguage> {
            return supportedForOcr(useLocalOcr)
        }

        fun resolveForOcr(language: TranslationLanguage, useLocalOcr: Boolean): TranslationLanguage {
            return if (!useLocalOcr || language.supportsLocalOcr()) {
                language
            } else {
                JA_TO_ZH
            }
        }
    }
}
