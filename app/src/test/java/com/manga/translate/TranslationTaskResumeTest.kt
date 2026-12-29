package com.manga.translate

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.manga.translate.model.TranslationLanguage
import com.manga.translate.storage.FolderTranslationTaskDescriptor
import com.manga.translate.storage.TranslationTaskDescriptor
import com.manga.translate.storage.TranslationTaskPersistence
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TranslationTaskResumeTest {
    private lateinit var context: Context
    private lateinit var persistence: TranslationTaskPersistence

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        persistence = TranslationTaskPersistence(context)
        persistence.clear()
        persistence.clearResumable()
    }

    @After
    fun tearDown() {
        persistence.clear()
        persistence.clearResumable()
    }

    private fun folderDescriptor(folder: File, imagePaths: List<String>, force: Boolean = true) =
        TranslationTaskDescriptor(
            mode = "single",
            tasks = listOf(
                FolderTranslationTaskDescriptor(
                    folderPath = folder.absolutePath,
                    imagePaths = imagePaths,
                    force = force,
                    fullTranslate = true,
                    glossaryProcessingEnabled = true,
                    useVlDirectTranslate = false,
                    language = TranslationLanguage.EN_TO_ZH,
                    onlyTranslateBubbles = true
                )
            )
        )

    @Test
    fun `resumable record survives active clear and only keeps existing pages without force`() {
        val folder = File(context.cacheDir, "resume-series").apply { mkdirs() }
        val page1 = File(folder, "p1.jpg").apply { writeText("1") }
        val page2 = File(folder, "p2.jpg").apply { writeText("2") }
        val missing = File(folder, "missing.jpg").absolutePath
        persistence.save(folderDescriptor(folder, listOf(page1.absolutePath, missing, page2.absolutePath)))

        persistence.clear()

        assertNull(persistence.load())
        val saved = persistence.loadResumable()!!
        assertEquals(3, saved.tasks.single().imagePaths.size)

        val resume = persistence.resumableDescriptor()!!
        val task = resume.tasks.single()
        assertEquals(listOf(page1.absolutePath, page2.absolutePath), task.imagePaths)
        assertFalse(task.force)
        assertTrue(task.fullTranslate)
        assertTrue(task.glossaryProcessingEnabled)
        assertTrue(task.onlyTranslateBubbles)
        assertEquals(TranslationLanguage.EN_TO_ZH, task.language)

        persistence.clearResumable()
        assertNull(persistence.loadResumable())
        assertNull(persistence.resumableDescriptor())
    }

    @Test
    fun `typesetting descriptor never overwrites resumable translation task`() {
        val folder = File(context.cacheDir, "resume-keep").apply { mkdirs() }
        val page = File(folder, "p1.jpg").apply { writeText("1") }
        persistence.save(folderDescriptor(folder, listOf(page.absolutePath)))

        persistence.save(TranslationTaskPersistence.forTypesetting(folder))

        assertEquals("typeset", persistence.load()!!.mode)
        assertEquals(folder.absolutePath, persistence.loadResumable()!!.tasks.single().folderPath)
    }

    @Test
    fun `resumable descriptor is null when all content is gone`() {
        val missingFolder = File(context.cacheDir, "resume-gone-${System.nanoTime()}")
        persistence.save(
            folderDescriptor(
                missingFolder,
                listOf(File(missingFolder, "p1.jpg").absolutePath)
            )
        )
        assertNull(persistence.resumableDescriptor())
    }
}