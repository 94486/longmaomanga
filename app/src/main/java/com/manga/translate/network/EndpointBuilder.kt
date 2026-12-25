package com.manga.translate.network

import com.manga.translate.model.ApiFormat
import com.manga.translate.settings.ApiSettings
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl

/**
 * 解析各接口格式对应的请求 URL。
 *
 * - OpenAI 兼容 Chat：以 `/chat/completions` 结尾则原样使用，否则追加该路径；
 *   不自动插入 `/v1`。模型列表地址追加 `/models`。
 * - OpenAI Responses：以 `/responses` 结尾则原样使用，否则追加 `/responses`。
 * - Gemini：模型端点复用 `/v1` 或 `/v1beta` 路径（缺失时默认 `/v1beta`），在其后
 *   拼接 `/models`；生成请求再追加 `/{model}:generateContent`，`apiKey` 作为查询参数。
 *
 * [LlmClient] 的 companion 函数转调本对象，提供门面层调用方式。
 */
internal object EndpointBuilder {
    fun buildOpenAiCompatibleChatEndpoint(baseUrl: String): String {
        val trimmed = normalizeOpenAiCompatibleBaseUrl(baseUrl)
        return if (trimmed.endsWith("/chat/completions", ignoreCase = true)) {
            trimmed
        } else {
            "$trimmed/chat/completions"
        }
    }

    fun buildOpenAiResponsesApiEndpoint(baseUrl: String): String {
        val trimmed = normalizeOpenAiCompatibleBaseUrl(baseUrl)
        return if (trimmed.endsWith("/responses", ignoreCase = true)) {
            trimmed
        } else {
            "$trimmed/responses"
        }
    }

    fun buildOpenAiCompatibleModelsEndpoint(baseUrl: String): String {
        val trimmed = normalizeOpenAiCompatibleBaseUrl(baseUrl)
        return if (trimmed.endsWith("/models", ignoreCase = true)) {
            trimmed
        } else {
            "$trimmed/models"
        }
    }

    fun buildEndpoint(settings: ApiSettings, modelName: String): String {
        return when (settings.apiFormat) {
            ApiFormat.OPENAI_COMPATIBLE -> buildOpenAiCompatibleChatEndpoint(settings.apiUrl)
            ApiFormat.OPENAI_RESPONSES -> buildOpenAiResponsesApiEndpoint(settings.apiUrl)
            ApiFormat.GEMINI -> buildGeminiGenerateEndpoint(settings.apiUrl, modelName, settings.apiKey)
        }
    }

    fun buildGeminiGenerateEndpoint(baseUrl: String, modelName: String, apiKey: String): String {
        val model = modelName.trim().removePrefix("/").removePrefix("models/")
        return geminiModelsUrl(baseUrl, apiKey).addPathSegment("$model:generateContent").build().toString()
    }

    fun buildGeminiModelsEndpoint(baseUrl: String, apiKey: String): String =
        geminiModelsUrl(baseUrl, apiKey).build().toString()

    private fun geminiModelsUrl(baseUrl: String, apiKey: String): HttpUrl.Builder {
        val url = baseUrl.trim().toHttpUrl()
        val path = url.encodedPath.trimEnd('/')
        val modelsPath = when {
            path.endsWith(":generateContent") && "/models/" in path -> path.substringBeforeLast("/models/") + "/models"
            path.endsWith("/models") -> path
            path.endsWith("/v1") || path.endsWith("/v1beta") -> "$path/models"
            else -> "$path/v1beta/models"
        }
        return url.newBuilder().encodedPath(modelsPath).apply {
            if (apiKey.isNotBlank()) setQueryParameter("key", apiKey)
        }
    }

    fun redactEndpoint(endpoint: String): String =
        endpoint.replace(Regex("(\\?|&)key=[^&]*"), "$1key=***")

    private fun normalizeOpenAiCompatibleBaseUrl(baseUrl: String): String {
        return baseUrl.trim().trimEnd('/')
    }
}
