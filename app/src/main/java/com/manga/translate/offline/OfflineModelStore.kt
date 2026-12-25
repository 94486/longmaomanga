package com.manga.translate.offline

import android.content.Context
import com.manga.translate.platform.AppLogger
import java.io.File
import java.io.FileOutputStream

/**
 * Copies the bundled VoxNexus GGUF model out of assets once so the CLI worker can mmap it.
 * The model is packaged uncompressed, but AssetManager still exposes it as a stream, so a
 * single extracted copy under filesDir is the most reliable path on all Android versions.
 */
internal object OfflineModelStore {
    const val MODEL_FILE_NAME = "VoxNexus-MT-0.6B-Q4_0.gguf"
    const val MODEL_ASSET = "models/voxnexus/$MODEL_FILE_NAME"
    const val MODEL_SIZE_BYTES = 362_850_848L

    private val lock = Any()

    fun modelFile(context: Context): File =
        File(File(context.filesDir, "models/voxnexus"), MODEL_FILE_NAME)

    fun isReady(context: Context): Boolean {
        val file = modelFile(context)
        return file.isFile && file.length() == MODEL_SIZE_BYTES && hasGgufMagic(file)
    }

    fun ensureExtracted(context: Context): File = synchronized(lock) {
        val target = modelFile(context)
        if (isReady(context)) return target
        val parent = target.parentFile ?: error("Invalid offline model directory")
        if (!parent.exists() && !parent.mkdirs()) error("无法创建离线模型目录")
        val part = File(parent, "$MODEL_FILE_NAME.part")
        if (part.exists()) part.delete()
        AppLogger.log("OfflineModel", "Extracting bundled VoxNexus model to ${target.absolutePath}")
        val started = System.currentTimeMillis()
        try {
            context.assets.open(MODEL_ASSET).use { input ->
                FileOutputStream(part).use { output ->
                    val buffer = ByteArray(1024 * 1024)
                    var copied = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        copied += read
                    }
                    output.flush()
                    output.fd.sync()
                    if (copied != MODEL_SIZE_BYTES) {
                        error("离线翻译模型不完整: $copied/$MODEL_SIZE_BYTES")
                    }
                }
            }
            if (target.exists() && !target.delete()) error("无法替换旧离线模型")
            if (!part.renameTo(target)) error("无法写入离线模型")
            AppLogger.log(
                "OfflineModel",
                "VoxNexus model ready in ${System.currentTimeMillis() - started}ms (${target.length()} bytes)"
            )
            target
        } catch (e: Throwable) {
            part.delete()
            AppLogger.log("OfflineModel", "Failed to extract VoxNexus model", e)
            throw e
        }
    }

    private fun hasGgufMagic(file: File): Boolean = try {
        file.inputStream().use { input ->
            val magic = ByteArray(4)
            input.read(magic) == 4 &&
                magic[0] == 'G'.code.toByte() &&
                magic[1] == 'G'.code.toByte() &&
                magic[2] == 'U'.code.toByte() &&
                magic[3] == 'F'.code.toByte()
        }
    } catch (_: Throwable) {
        false
    }
}