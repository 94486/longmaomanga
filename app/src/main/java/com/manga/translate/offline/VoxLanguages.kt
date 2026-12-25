package com.manga.translate.offline

/** VoxNexus CLI language code helpers (ported from the local VoxNexus engine). */
internal object VoxLanguages {
    fun voxCode(code: String): String = when (code) {
        "zh-CN" -> "zh-Hans"
        "zh-TW" -> "zh-Hant"
        "tl" -> "fil"
        else -> code
    }

    fun joinWithoutSpace(code: String): Boolean =
        code == "zh-CN" || code == "zh-TW" || code == "ja"
}