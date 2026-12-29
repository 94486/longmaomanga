package com.manga.translate

import com.manga.translate.library.ArchiveFormat
import com.manga.translate.library.ArchiveInvalidException
import com.manga.translate.library.ArchivePasswordRequiredException
import com.manga.translate.library.ArchiveReaders
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry
import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ArchiveReadersTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun zipEntriesAreReadInNaturalPathOrder() {
        val archive = tempFolder.newFile("sample.cbz")
        ZipOutputStream(archive.outputStream()).use { zip ->
            listOf("chapter/page10.jpg", "chapter/page2.png", "notes.txt").forEach { name ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(name.toByteArray())
                zip.closeEntry()
            }
        }

        ArchiveReaders.open(archive, "sample.cbz").use { reader ->
            assertEquals(ArchiveFormat.ZIP, reader.format)
            val entries = reader.entries()
            assertEquals(listOf("chapter/page2.png", "chapter/page10.jpg", "notes.txt"), entries.map { it.name })
            val names = entries.map { it.name }
            assertTrue(entries.none { it.isDirectory })
            val bytes = reader.openEntry(entries[names.indexOf("chapter/page2.png")])!!.use { it.readBytes() }
            assertEquals("chapter/page2.png", String(bytes))
        }
    }

    @Test
    fun sevenZipEntriesAreReadAndOrdered() {
        val archive = tempFolder.newFile("sample.cb7")
        SevenZOutputFile(archive).use { sevenZ ->
            listOf("pages/page10.jpg" to "ten", "pages/page2.jpg" to "two", "readme.txt" to "note").forEach { (name, body) ->
                val entry = SevenZArchiveEntry().apply {
                    this.name = name
                    size = body.toByteArray().size.toLong()
                }
                sevenZ.putArchiveEntry(entry)
                sevenZ.write(body.toByteArray())
                sevenZ.closeArchiveEntry()
            }
        }

        ArchiveReaders.open(archive, "sample.cb7").use { reader ->
            assertEquals(ArchiveFormat.SEVEN_ZIP, reader.format)
            val entries = reader.entries()
            assertEquals(listOf("pages/page2.jpg", "pages/page10.jpg", "readme.txt"), entries.map { it.name })
            val bytes = reader.openEntry(entries.first())!!.use { it.readBytes() }
            assertEquals("two", String(bytes))
        }
    }

    @Test
    fun rar4AndRar5EntriesAreRead() {
        assertRarFixture(RAR4_FIXTURE, expectedFirstBody = "file1")
        assertRarFixture(RAR5_FIXTURE, expectedFirstBody = "file1")
    }

    @Test
    fun encryptedRarIsRejectedWithPasswordError() {
        val archive = tempFolder.newFile("encrypted.cbr")
        archive.writeBytes(decodeBase64(RAR5_ENCRYPTED_FIXTURE))
        try {
            ArchiveReaders.open(archive, "encrypted.cbr").use { reader ->
                reader.entries()
                fail("Expected password-protected archive to be rejected")
            }
        } catch (_: ArchivePasswordRequiredException) {
            // Expected
        }
    }

    @Test
    fun unknownOrCorruptArchiveIsRejected() {
        val text = tempFolder.newFile("not-an-archive.cbz")
        text.writeText("plain text")
        try {
            ArchiveReaders.open(text, "not-an-archive.cbz").use { reader -> reader.entries() }
            fail("Expected invalid archive to be rejected")
        } catch (_: ArchiveInvalidException) {
            // Expected
        }
        assertNull(ArchiveReaders.detectFormat(text, "not-an-archive.bin"))
    }

    private fun assertRarFixture(base64: String, expectedFirstBody: String) {
        val archive = tempFolder.newFile("fixture-${System.nanoTime()}.cbr")
        archive.writeBytes(decodeBase64(base64))
        ArchiveReaders.open(archive, archive.name).use { reader ->
            assertEquals(ArchiveFormat.RAR, reader.format)
            val entries = reader.entries()
            assertTrue(entries.size >= 2)
            assertTrue(entries.any { it.name.contains("FILE1.TXT") })
            val first = entries.first { it.name.contains("FILE1.TXT") }
            val body = reader.openEntry(first)!!.use { it.readBytes() }
            assertTrue(String(body).contains(expectedFirstBody))
        }
    }

    private fun decodeBase64(value: String): ByteArray =
        java.util.Base64.getMimeDecoder().decode(value)

    private companion object {
        // Tiny RAR fixtures from junrar's test resources (rar4.rar / rar5.rar / password/rar5-encrypted-junrar.rar).
        const val RAR4_FIXTURE =
            "UmFyIRoHAM+QcwAADQAAAAAAAAAJl3QggCkABwAAAAcAAAACun0Zem4DYz0dMAkAIAAAAEZJTEUxLlRYVGZpbGUxDQo8d3QggCkABwAAAAcAAAAC48NfeHEDYz0dMAkAIAAAAEZJTEUyLlRYVGZpbGUyDQrEPXsAQAcA"
        const val RAR5_FIXTURE =
            "UmFyIRoHAQDz4YLrCwEFBwAGAQGAgIAATS800SUCAwuHAASHACC6fRl6gAAACUZJTEUxLlRYVAoDAgDwWYPlessBZmlsZTENCqOo3u8lAgMLhwAEhwAg48NfeIAAAAlGSUxFMi5UWFQKAwIAd+2G5XrLAWZpbGUyDQodd1ZRAwUEAA=="
        const val RAR5_ENCRYPTED_FIXTURE =
            "UmFyIRoHAQAYOJrPIQQAAAEPprqRs1Vs70VeAnJr65GiUWzJnBs88EB6pEDZCDMNebpM1FRWRidOoP8NEKunwvQXSE6qyWZSmFdTmJz5B4PRrGmc/9wgf07nAr0VnT/SUD7KGRm04mC2+uJap3bok3fPNwjtWnVbqxga+30ke8uVJYZkiuuGhz7dmPmsjcbbifv8JRtif4lMcFsoiFclxaKGgHWEAQ5iUr3A418NqLr87fq2lB4LpFyCVjVgrfNS3Ou5IdI1MBz0SPemsbqYy9mjOR0uTISWgDqgl9qBApSZxzov0pm4HbMDGpR2jEAzLnvZFtWMyUYPoVpguDM="
    }
}