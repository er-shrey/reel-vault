package com.shrey.reelvault.data

import android.content.Context
import java.io.File
import java.time.LocalDate

/**
 * App-specific storage (no storage permission). The database keeps paths
 * relative to [root] so backups restore onto another phone unchanged.
 */
class MediaStorage(context: Context) {
    val root: File = (context.getExternalFilesDir(null) ?: context.filesDir).also { it.mkdirs() }

    fun file(relative: String?): File? = relative?.let { File(root, it) }

    fun exists(relative: String?): Boolean = file(relative)?.let { it.isFile && it.length() > 0 } == true

    fun newVideoPath(reelId: String, date: LocalDate = LocalDate.now()): String =
        "videos/%d/%02d/%s.mp4".format(date.year, date.monthValue, reelId)

    fun thumbPath(reelId: String) = "thumbnails/$reelId.jpg"

    fun avatarPath(creatorId: String) = "creators/$creatorId.jpg"

    fun delete(relative: String?) {
        file(relative)?.delete()
    }

    fun sizeOf(dir: String): Long =
        File(root, dir).walkTopDown().filter { it.isFile }.sumOf { it.length() }

    fun freeBytes(): Long = root.usableSpace

    /** Removes media files no reel or creator points at (PRD 8). */
    fun deleteOrphans(referenced: Set<String>): Int {
        var n = 0
        listOf("videos", "thumbnails", "creators").forEach { dir ->
            File(root, dir).walkTopDown().filter { it.isFile }.forEach { f ->
                val rel = f.relativeTo(root).invariantSeparatorsPath
                if (rel !in referenced && f.delete()) n++
            }
        }
        return n
    }
}
