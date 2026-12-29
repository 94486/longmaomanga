package com.manga.translate.offline

import android.content.Context
import com.manga.translate.platform.AppLogger

/**
 * Tracks which optional OCR models are actually bundled so the language pickers
 * only offer source languages the offline engine can really recognize.
 */
internal object LocalOcrAvailability {
    const val KOREAN_MODEL_ASSET = "models/ocr/korean_PP-OCRv5_mobile_rec.onnx"
    const val KOREAN_DICT_ASSET = "models/ocr/korean_PP-OCRv5_mobile_rec_dict.txt"

    @Volatile
    var koreanOcrAvailable: Boolean = false
        private set

    fun refresh(context: Context) {
        koreanOcrAvailable = assetExists(context, KOREAN_MODEL_ASSET) &&
            assetExists(context, KOREAN_DICT_ASSET)
        AppLogger.log("LocalOcr", "Korean OCR assets available=$koreanOcrAvailable")
    }

    private fun assetExists(context: Context, assetPath: String): Boolean {
        return runCatching {
            context.assets.open(assetPath).use { true }
        }.getOrDefault(false)
    }
}