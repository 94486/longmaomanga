package com.manga.translate.offline

import android.content.Context
import com.manga.translate.model.TranslationLanguage
import com.manga.translate.network.LlmErrorCode
import com.manga.translate.network.LlmResponseException
import com.manga.translate.platform.AppLogger
import com.manga.translate.platform.PromptAssetResolver
import com.manga.translate.translation.LocalBubbleTranslator
import com.manga.translate.translation.LocalTranslationItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 基于内置 VoxNexus-MT worker 的离线文本气泡翻译器。
 *
 * 逐个翻译气泡并返回 `id -> 译文`；失败统一抛出不可重试的 [LlmResponseException]。
 */
internal class VoxNexusBubbleTranslator(context: Context) : LocalBubbleTranslator {
    private val appContext = context.applicationContext
    private val configureLock = Any()

    @Volatile
    private var configured = false

    private fun ensureConfigured() {
        if (configured) return
        synchronized(configureLock) {
            if (configured) return
            val model = OfflineModelStore.ensureExtracted(appContext)
            VoxEngine.configure(appContext, model)
            configured = true
        }
    }

    override suspend fun translate(
        items: List<LocalTranslationItem>,
        language: TranslationLanguage,
        glossary: Map<String, String>,
        logTag: String
    ): Map<Int, String> = withContext(Dispatchers.IO) {
        if (items.isEmpty()) return@withContext emptyMap()
        try {
            ensureConfigured()
            val pair = VoxLanguageMapper.resolve(language, PromptAssetResolver.translationTargetKey(appContext))
            if (pair.source == pair.target) {
                return@withContext items.associate { it.id to it.text }
            }
            val started = System.currentTimeMillis()
            val result = LinkedHashMap<Int, String>(items.size)
            for (item in items) {
                val source = MangaOcrTextCleaner.prepare(item.text, language)
                if (source.isEmpty()) continue
                val translated = VoxEngine.translateText(source, pair.source, pair.target).trim()
                if (translated.isNotEmpty()) result[item.id] = translated
            }
            AppLogger.log(
                logTag,
                "VoxNexus local translate ${pair.source}->${pair.target} segments=${result.size}/${items.size} " +
                    "cost=${System.currentTimeMillis() - started}ms"
            )
            result
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            AppLogger.log(logTag, "VoxNexus local translate failed", e)
            throw LlmResponseException(
                errorCode = LlmErrorCode.Custom("LOCAL_TRANSLATION_FAILED"),
                responseContent = e.message ?: "本地翻译失败",
                cause = e,
                retryable = false
            )
        }
    }
}