package com.manga.translate.network

/**
 * LlmClient 与翻译协调器共享的异常、请求条目和结果类型。
 */

class LlmRequestException(
    val errorCode: LlmErrorCode,
    val responseBody: String? = null
) : Exception("LLM request failed: ${errorCode.value}") {
    constructor(errorCode: String, responseBody: String? = null) : this(
        LlmErrorCode.from(errorCode),
        responseBody
    )
}

class LlmResponseException(
    val errorCode: LlmErrorCode,
    val responseContent: String,
    cause: Throwable? = null,
    val retryable: Boolean = true
) : Exception("LLM response invalid: ${errorCode.value}", cause) {
    constructor(errorCode: String, responseContent: String, cause: Throwable? = null) : this(
        LlmErrorCode.from(errorCode),
        responseContent,
        cause
    )
}

data class LlmTranslationResult(
    val translation: String,
    val glossaryUsed: Map<String, String>
)

data class LlmBubbleTranslationRequestItem(
    val id: Int,
    val text: String,
    /** All items sharing a source are indivisible; absent means the whole request is one page. */
    val sourceId: String = "page"
)

data class LlmBubbleTranslationResult(
    val items: List<LlmBubbleTranslationItem>,
    val glossaryUsed: Map<String, String>
)

data class LlmBubbleTranslationItem(
    val id: Int,
    val translation: String
)
