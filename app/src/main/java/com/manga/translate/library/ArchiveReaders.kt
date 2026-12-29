package com.manga.translate.library

import com.github.junrar.Archive
import com.github.junrar.exception.RarException
import com.github.junrar.exception.UnsupportedRarEncryptedException
import com.github.junrar.exception.WrongPasswordException
import com.github.junrar.rarfile.FileHeader
import java.io.File
import java.io.IOException
import java.io.InputStream
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.exception.ZipException
import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry
import org.apache.commons.compress.archivers.sevenz.SevenZFile

/** Archive containers supported by library import. */
internal enum class ArchiveFormat(val label: String) {
    ZIP("zip"),
    RAR("rar"),
    SEVEN_ZIP("7z")
}

/**
 * Format-neutral view over an archive entry.
 *
 * [uncompressedSize] / [compressedSize] are -1 when the container does not
 * expose a reliable per-entry value (for example solid 7z blocks). Copy-time
 * byte limits and periodic free-space checks still protect extraction.
 */
internal data class ArchiveEntry(
    val name: String,
    val isDirectory: Boolean,
    val uncompressedSize: Long,
    val compressedSize: Long
)

internal class ArchiveInvalidException(message: String, cause: Throwable? = null) : Exception(message, cause)

internal class ArchivePasswordRequiredException : Exception("Archive is password protected")

internal interface ArchiveReader : AutoCloseable {
    val format: ArchiveFormat
    fun entries(): List<ArchiveEntry>
    fun openEntry(entry: ArchiveEntry): InputStream?
}

/**
 * Opens ZIP/CBZ, RAR/CBR (RAR4 and RAR5) and 7z/CB7 archives.
 *
 * Format is detected from file magic first so misnamed downloads still import,
 * with the display-name suffix as fallback. Entries are sorted naturally by
 * full path before extraction so page order stays stable across container types.
 */
internal object ArchiveReaders {
    fun detectFormat(file: File, displayName: String): ArchiveFormat? {
        val magic = ByteArray(8)
        val read = runCatching { file.inputStream().use { it.read(magic) } }.getOrDefault(0)
        if (read >= 4 && magic[0] == 0x50.toByte() && magic[1] == 0x4B.toByte()) {
            return ArchiveFormat.ZIP
        }
        if (read >= 7 && magic[0] == 0x52.toByte() && magic[1] == 0x61.toByte() &&
            magic[2] == 0x72.toByte() && magic[3] == 0x21.toByte() && magic[4] == 0x1A.toByte()
        ) {
            return ArchiveFormat.RAR
        }
        if (read >= 6 && magic[0] == 0x37.toByte() && magic[1] == 0x7A.toByte() &&
            magic[2] == 0xBC.toByte() && magic[3] == 0xAF.toByte() &&
            magic[4] == 0x27.toByte() && magic[5] == 0x1C.toByte()
        ) {
            return ArchiveFormat.SEVEN_ZIP
        }
        return when (displayName.substringAfterLast('.', "").lowercase()) {
            "zip", "cbz" -> ArchiveFormat.ZIP
            "rar", "cbr" -> ArchiveFormat.RAR
            "7z", "cb7" -> ArchiveFormat.SEVEN_ZIP
            else -> null
        }
    }

    fun open(file: File, displayName: String): ArchiveReader {
        val format = detectFormat(file, displayName)
            ?: throw ArchiveInvalidException("Unsupported archive format: $displayName")
        return try {
            when (format) {
                ArchiveFormat.ZIP -> ZipArchiveReader(ZipFile(file))
                ArchiveFormat.RAR -> RarArchiveReader(file)
                ArchiveFormat.SEVEN_ZIP -> SevenZipArchiveReader(file)
            }
        } catch (e: ArchivePasswordRequiredException) {
            throw e
        } catch (e: WrongPasswordException) {
            throw ArchivePasswordRequiredException()
        } catch (e: UnsupportedRarEncryptedException) {
            throw ArchivePasswordRequiredException()
        } catch (e: ZipException) {
            throw ArchiveInvalidException("Invalid ZIP archive", e)
        } catch (e: RarException) {
            if (looksPasswordProtected(e)) throw ArchivePasswordRequiredException()
            throw ArchiveInvalidException("Invalid RAR archive", e)
        } catch (e: IOException) {
            if (looksPasswordProtected(e)) throw ArchivePasswordRequiredException()
            throw ArchiveInvalidException("Invalid archive", e)
        } catch (e: RuntimeException) {
            if (looksPasswordProtected(e)) throw ArchivePasswordRequiredException()
            throw ArchiveInvalidException("Invalid archive", e)
        } catch (e: LinkageError) {
            // Old Android releases without java.nio.file can reject RAR5/7z metadata classes.
            throw ArchiveInvalidException("Archive reader unavailable on this device", e)
        }
    }

    private fun looksPasswordProtected(error: Throwable): Boolean {
        val text = generateSequence(error) { it.cause }
            .mapNotNull { it.message }
            .joinToString(" ")
            .lowercase()
        return "password" in text || "encrypted" in text
    }
}

private class ZipArchiveReader(private val zipFile: ZipFile) : ArchiveReader {
    override val format: ArchiveFormat = ArchiveFormat.ZIP
    private val headers = zipFile.fileHeaders.orEmpty()
    private val entryMap = HashMap<ArchiveEntry, net.lingala.zip4j.model.FileHeader>()

    override fun entries(): List<ArchiveEntry> {
        val result = ArrayList<ArchiveEntry>(headers.size)
        for (header in headers) {
            val entry = ArchiveEntry(
                name = header.fileName.orEmpty(),
                isDirectory = header.isDirectory,
                uncompressedSize = header.uncompressedSize,
                compressedSize = header.compressedSize
            )
            if (!entry.isDirectory) entryMap[entry] = header
            result += entry
        }
        return result.sortedWith { a, b -> LibraryRepository.compareFileNamesNaturally(a.name, b.name) }
    }

    override fun openEntry(entry: ArchiveEntry): InputStream? {
        val header = entryMap[entry] ?: return null
        return zipFile.getInputStream(header)
    }

    override fun close() {
        zipFile.close()
    }
}

private class RarArchiveReader(file: File) : ArchiveReader {
    override val format: ArchiveFormat = ArchiveFormat.RAR
    private val archive = Archive(file)
    private val entryMap = HashMap<ArchiveEntry, FileHeader>()

    init {
        val passwordProtected = try {
            archive.isPasswordProtected || archive.isEncrypted
        } catch (e: RarException) {
            archive.close()
            throw ArchiveInvalidException("Invalid RAR archive", e)
        }
        if (passwordProtected) {
            archive.close()
            throw ArchivePasswordRequiredException()
        }
    }

    override fun entries(): List<ArchiveEntry> {
        val headers = archive.fileHeaders.orEmpty()
        if (headers.any { !it.isDirectory && it.isEncrypted }) {
            throw ArchivePasswordRequiredException()
        }
        val result = ArrayList<ArchiveEntry>(headers.size)
        for (header in headers) {
            val unknownSize = header.isUnpSizeUnknown
            val uncompressed = if (unknownSize) -1L else header.fullUnpackSize
            val compressed = if (unknownSize) -1L else header.fullPackSize
            val entry = ArchiveEntry(
                name = header.fileName.orEmpty(),
                isDirectory = header.isDirectory,
                uncompressedSize = uncompressed.takeIf { it >= 0L } ?: -1L,
                compressedSize = compressed.takeIf { it > 0L } ?: -1L
            )
            if (!entry.isDirectory) entryMap[entry] = header
            result += entry
        }
        return result.sortedWith { a, b -> LibraryRepository.compareFileNamesNaturally(a.name, b.name) }
    }

    override fun openEntry(entry: ArchiveEntry): InputStream? {
        val header = entryMap[entry] ?: return null
        return try {
            archive.getInputStream(header)
        } catch (e: RarException) {
            throw ArchiveInvalidException("Failed to open RAR entry ${entry.name}", e)
        }
    }

    override fun close() {
        archive.close()
    }
}

private class SevenZipArchiveReader(file: File) : ArchiveReader {
    override val format: ArchiveFormat = ArchiveFormat.SEVEN_ZIP
    private val sevenZFile = SevenZFile.builder().setFile(file).get()
    private val entryMap = HashMap<ArchiveEntry, SevenZArchiveEntry>()

    override fun entries(): List<ArchiveEntry> {
        val result = ArrayList<ArchiveEntry>()
        for (entry in sevenZFile.entries) {
            val archiveEntry = ArchiveEntry(
                name = entry.name.orEmpty(),
                isDirectory = entry.isDirectory,
                uncompressedSize = if (entry.hasStream()) entry.size.takeIf { it >= 0L } ?: -1L else -1L,
                compressedSize = -1L
            )
            if (!archiveEntry.isDirectory && entry.hasStream()) {
                entryMap[archiveEntry] = entry
            }
            result += archiveEntry
        }
        return result.sortedWith { a, b -> LibraryRepository.compareFileNamesNaturally(a.name, b.name) }
    }

    override fun openEntry(entry: ArchiveEntry): InputStream? {
        val archiveEntry = entryMap[entry] ?: return null
        return try {
            sevenZFile.getInputStream(archiveEntry)
        } catch (e: IOException) {
            val message = e.message.orEmpty().lowercase()
            if ("password" in message || "encrypt" in message) {
                throw ArchivePasswordRequiredException()
            }
            throw e
        }
    }

    override fun close() {
        sevenZFile.close()
    }
}