package com.manga.translate.translation

import com.manga.translate.library.LibraryPreferencesGateway
import com.manga.translate.library.LibraryRepository
import com.manga.translate.model.TranslationLanguage
import com.manga.translate.settings.SettingsStore
import com.manga.translate.storage.TranslationTaskDescriptor
import com.manga.translate.storage.TranslationTaskPersistence
import java.io.File

/**
 * 从漫画库文件夹构造 [FolderTranslationTask] 及用于持久化的
 * [TranslationTaskDescriptor]。
 *
 * 文件夹级翻译偏好在 [buildFolderTask] 内统一读取：全文速译、译名处理、
 * 仅翻译气泡、VL 直译与原文语言。
 *
 * 调用约定：
 *  - [buildFolderTask] 为指定 [folder] 和 [images] 生成单个任务，待处理页由调用方决定；
 *  - [buildTasksForFolder] 展开普通文件夹（一个任务）或合集（每个章节一个任务，
 *    各自读取章节偏好）；
 *  - [buildFolderDescriptor]、[buildCollectionDescriptor] 与 [buildBatchDescriptor]
 *    通过 [TranslationTaskPersistence] 记录对应任务描述。
 */
internal class FolderTranslationTaskFactory(
    private val repository: LibraryRepository,
    private val preferencesGateway: LibraryPreferencesGateway,
    private val settingsStore: SettingsStore,
    private val onVlDisabled: () -> Unit = {}
) {

    fun buildFolderTask(folder: File, images: List<File>, force: Boolean): FolderTranslationTask {
        val ocrSettings = settingsStore.loadOcrApiSettings()
        val useLocalOcr = ocrSettings.useLocalOcr
        val language = TranslationLanguage.resolveForOcr(
            preferencesGateway.getTranslationLanguage(folder),
            useLocalOcr
        )
        val requestedVl = preferencesGateway.isVlDirectTranslateEnabled(folder)
        val useVl = requestedVl && settingsStore.visualTranslationModel() != null
        if (requestedVl && !useVl) {
            preferencesGateway.setVlDirectTranslateEnabled(folder, false)
            onVlDisabled()
        }
        return FolderTranslationTask(
            folder = folder,
            images = images,
            force = force,
            fullTranslate = preferencesGateway.isFullTranslateEnabled(folder),
            glossaryProcessingEnabled = preferencesGateway.isGlossaryProcessingEnabled(folder),
            useVlDirectTranslate = useVl,
            onlyTranslateBubbles = !useVl &&
                ocrSettings.useLocalOcr &&
                preferencesGateway.isOnlyTranslateBubblesEnabled(folder),
            language = language
        )
    }

    fun buildTasksForFolder(folder: File, force: Boolean): List<FolderTranslationTask> {
        if (!repository.isCollectionFolder(folder)) {
            return listOf(buildFolderTask(folder, repository.listImages(folder), force))
        }
        return repository.listChildFolders(folder).map { chapter ->
            buildFolderTask(chapter, repository.listImages(chapter), force)
        }
    }

    fun buildFolderDescriptor(
        folder: File,
        images: List<File>,
        force: Boolean
    ): TranslationTaskDescriptor {
        return TranslationTaskPersistence.fromFolder(buildFolderTask(folder, images, force))
    }

    fun buildCollectionDescriptor(
        collectionFolder: File,
        force: Boolean
    ): TranslationTaskDescriptor {
        val tasks = buildTasksForFolder(collectionFolder, force)
        return TranslationTaskPersistence.fromCollection(collectionFolder, tasks)
    }

    fun buildBatchDescriptor(tasks: List<FolderTranslationTask>): TranslationTaskDescriptor {
        return TranslationTaskPersistence.fromBatch(tasks)
    }
}
