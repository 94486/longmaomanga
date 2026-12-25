package com.manga.translate.model

import androidx.annotation.StringRes
import com.manga.translate.R
import java.util.Locale

/** Target languages supported by the bundled offline VoxNexus translator. */
enum class TranslationTarget(
    val prefValue: String,
    @param:StringRes val labelRes: Int
) {
    ZH_HANS("zh_hans", R.string.language_simplified_chinese),
    ZH_HANT("zh_hant", R.string.language_traditional_chinese),
    EN("en", R.string.language_english),
    JA("ja", R.string.language_japanese),
    KO("ko", R.string.language_korean),
    FR("fr", R.string.language_french),
    DE("de", R.string.language_german),
    ES("es", R.string.language_spanish),
    IT("it", R.string.language_italian),
    RU("ru", R.string.language_russian),
    PT_BR("pt_br", R.string.language_portuguese_brazil);

    companion object {
        fun fromPref(value: String?): TranslationTarget? {
            val raw = value?.trim().orEmpty()
            if (raw.isEmpty()) return null
            val normalized = raw.lowercase(Locale.ROOT)
            entries.firstOrNull { it.prefValue == normalized || it.name.equals(raw, ignoreCase = true) }
                ?.let { return it }
            return when (normalized.replace('_', ' ')) {
                "简体中文", "简体中文（中国大陆）", "simplified chinese", "chinês simplificado",
                "упрощенный китайский", "упрощённый китайский" -> ZH_HANS
                "繁体中文", "繁體中文", "繁體中文（台灣）", "traditional chinese",
                "chinês tradicional", "традиционный китайский" -> ZH_HANT
                "英语", "英語", "english", "inglês", "английский" -> EN
                "日语", "日語", "japanese", "japonês", "японский" -> JA
                "韩语", "韓語", "korean", "coreano", "корейский" -> KO
                "法语", "法語", "french", "francês", "французский" -> FR
                "德语", "德語", "german", "alemão", "немецкий" -> DE
                "西班牙语", "西班牙語", "spanish", "espanhol", "испанский" -> ES
                "意大利语", "義大利語", "italian", "italiano", "итальянский" -> IT
                "俄语", "俄語", "russian", "russo", "русский" -> RU
                "巴西葡萄牙语", "巴西葡萄牙語", "brazilian portuguese", "português (brasil)",
                "português (br)", "portuguese" -> PT_BR
                else -> null
            }
        }
    }
}