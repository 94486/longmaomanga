package com.manga.translate.offline

import android.app.ActivityManager
import android.content.Context
import androidx.annotation.StringRes
import com.manga.translate.R
import com.manga.translate.model.TranslationLanguage
import com.manga.translate.platform.AppLogger
import com.manga.translate.platform.PromptAssetResolver
import com.manga.translate.settings.SettingsStore
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class EngineCheckItem(
    @param:StringRes val titleRes: Int,
    val ready: Boolean,
    val required: Boolean
)

data class EngineCheckReport(val items: List<EngineCheckItem>) {
    val allReady: Boolean get() = items.filter { it.required }.all { it.ready }
    val readyRequiredCount: Int get() = items.count { it.required && it.ready }
    val requiredCount: Int get() = items.count { it.required }
}

/**
 * 离线引擎自检与预热。
 *
 * - 自检只检查 APK 内置模型资产、原生组件和可选韩语 OCR 是否齐全，不加载大模型；
 * - 预热会把 VoxNexus 模型解包到私有目录，并按当前悬浮翻译语言对预启动翻译 worker，
 *   空闲后由 [VoxEngine] 自身回收；低内存设备只做解包，不预启动 worker。
 */
object OfflineEngineSelfCheck {
    private const val TAG = "OfflineEngine"
    private val warmUpMutex = Mutex()

    private const val DETECTION_MODEL = "models/detection/mixed-dual-s-e5_float16.tflite"
    private const val OCR_DET_MODEL = "models/detection/ppocrv6_small_det_640_fp32.tflite"
    private const val OCR_CHARS = "models/ocr/characters.json"
    private const val TYPESETTING_MODEL = "models/typesetting/comic-text-mask.tflite"
    private val OCR_REC_MODELS = listOf(320, 640, 960).map { "models/ocr/ppocrv6_small_rec_${it}_fp32.tflite" }

    private val REQUIRED_NATIVE_LIBS = listOf(
        "libvoxnexus_cli.so",
        "libllama.so",
        "libggml.so",
        "libggml-base.so",
        "libc++_shared.so",
        "libopencv_java4.so",
        "libtypeset_fsr.so"
    )
    private const val GGML_CPU_PREFIX = "libggml-cpu-android"

    suspend fun check(context: Context): EngineCheckReport = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        LocalOcrAvailability.refresh(app)
        val assets = app.assets
        fun hasAsset(path: String): Boolean = runCatching {
            assets.open(path).use { it.read() != -1 }
        }.getOrDefault(false)

        val detectionReady = hasAsset(DETECTION_MODEL) && hasAsset(OCR_DET_MODEL)
        val ocrReady = hasAsset(OCR_CHARS) && OCR_REC_MODELS.all(::hasAsset)
        val modelReady = OfflineModelStore.isReady(app) || hasAsset(OfflineModelStore.MODEL_ASSET)
        val nativeReady = runCatching {
            val libDir = File(app.applicationInfo.nativeLibraryDir ?: "")
            libDir.isDirectory &&
                REQUIRED_NATIVE_LIBS.all { File(libDir, it).isFile } &&
                libDir.listFiles()?.any { it.isFile && it.name.startsWith(GGML_CPU_PREFIX) } == true &&
                hasAsset(TYPESETTING_MODEL)
        }.getOrDefault(false)

        val report = EngineCheckReport(
            listOf(
                EngineCheckItem(R.string.engine_component_detection, detectionReady, required = true),
                EngineCheckItem(R.string.engine_component_ocr, ocrReady, required = true),
                EngineCheckItem(R.string.engine_component_korean, LocalOcrAvailability.koreanOcrAvailable, required = false),
                EngineCheckItem(R.string.engine_component_translation, modelReady, required = true),
                EngineCheckItem(R.string.engine_component_native, nativeReady, required = true)
            )
        )
        AppLogger.log(
            TAG,
            "self-check ${if (report.allReady) "ready" else "incomplete"} " +
                report.items.joinToString(prefix = "[", postfix = "]") { item ->
                    "${item.titleRes}:${if (item.ready) "ok" else if (item.required) "missing" else "optional-missing"}"
                }
        )
        report
    }

    /**
     * 解包翻译模型并按当前悬浮翻译语种预热 VoxNexus worker；重复调用串行执行。
     * 返回 true 表示模型已就绪（低内存设备或源/目标语言一致时无需启动 worker，也视为就绪）。
     */
    suspend fun warmUp(context: Context): Boolean = withContext(Dispatchers.IO) {
        warmUpMutex.withLock {
            val app = context.applicationContext
            val started = System.currentTimeMillis()
            try {
                val model = OfflineModelStore.ensureExtracted(app)
                val am = app.getSystemService(ActivityManager::class.java)
                if (am?.isLowRamDevice == true) {
                    AppLogger.log(TAG, "warm-up skipped worker on low-RAM device")
                    return@withLock true
                }
                VoxEngine.configure(app, model)
                val supported = TranslationLanguage.supportedForFloating(true)
                val settings = SettingsStore(app, offlineOnly = true)
                val language = settings.loadFloatingTranslateLanguage()?.takeIf { it in supported }
                    ?: supported.firstOrNull()
                    ?: TranslationLanguage.JA_TO_ZH
                val pair = VoxLanguageMapper.resolve(language, PromptAssetResolver.translationTargetKey(app))
                val ready = if (pair.source == pair.target) {
                    true
                } else {
                    VoxEngine.prewarm(pair.source, pair.target)
                    VoxEngine.isRunning()
                }
                AppLogger.log(
                    TAG,
                    "warm-up ${if (ready) "ok" else "failed"} pair=${pair.source}->${pair.target} " +
                        "cost=${System.currentTimeMillis() - started}ms"
                )
                ready
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                AppLogger.log(TAG, "warm-up failed", e)
                false
            }
        }
    }
}