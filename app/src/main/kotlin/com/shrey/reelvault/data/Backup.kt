package com.shrey.reelvault.data

import android.content.ContentResolver
import android.net.Uri
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Export, backup and restore through files the user picks (Storage Access
 * Framework). Nothing leaves the phone unless the user moves the file.
 */
class Backup(private val db: ReelDatabase, private val repo: ReelRepository, private val storage: MediaStorage) {
    private val dao = db.dao()

    data class Report(val reels: Int, val files: Int)

    suspend fun exportJson(cr: ContentResolver, uri: Uri): Report = withContext(Dispatchers.IO) {
        val json = libraryJson()
        cr.openOutputStream(uri)!!.use { it.write(json.toString(2).toByteArray()) }
        Report(json.getJSONArray("reels").length(), 0)
    }

    suspend fun exportCsv(cr: ContentResolver, uri: Uri): Report = withContext(Dispatchers.IO) {
        val creators = dao.allCreators().associateBy { it.id }
        val tags = dao.allTags().associateBy { it.id }
        val tagsByReel = dao.allReelTags().groupBy({ it.reelId }, { tags[it.tagId]?.name })
        val reels = dao.allReels().sortedByDescending { it.savedAt }
        val cols = listOf("saved_at", "creator", "url", "caption", "hashtags_and_tags", "category", "audio",
            "favorite", "notes", "video_downloaded")
        cr.openOutputStream(uri)!!.bufferedWriter().use { w ->
            w.write(cols.joinToString(",")); w.write("\n")
            reels.forEach { r ->
                val row = listOf(
                    java.time.Instant.ofEpochMilli(r.savedAt).toString(),
                    r.creatorId?.let { creators[it]?.username }.orEmpty(),
                    r.normalizedUrl, r.caption.orEmpty(),
                    tagsByReel[r.id].orEmpty().filterNotNull().joinToString(" "),
                    r.category, listOfNotNull(r.audioTitle, r.audioArtist).joinToString(" - "),
                    r.isFavorite.toString(), r.notes.orEmpty(),
                    (r.videoStatus == VideoStatus.AVAILABLE).toString(),
                )
                w.write(row.joinToString(",") { csv(it) }); w.write("\n")
            }
        }
        Report(reels.size, 0)
    }

    private fun csv(v: String) = "\"" + v.replace("\"", "\"\"") + "\""

    /** Zip of library.json plus thumbnails and creator pictures, and videos if asked. */
    suspend fun backup(cr: ContentResolver, uri: Uri, includeVideos: Boolean): Report = withContext(Dispatchers.IO) {
        val json = libraryJson()
        var files = 0
        cr.openOutputStream(uri)!!.use { out ->
            ZipOutputStream(out.buffered()).use { zip ->
                zip.putNextEntry(ZipEntry("library.json"))
                zip.write(json.toString().toByteArray()); zip.closeEntry()
                val paths = buildList {
                    dao.allReels().forEach { r ->
                        r.thumbnailPath?.let(::add)
                        if (includeVideos) r.videoPath?.let(::add)
                    }
                    dao.allCreators().forEach { c -> c.profileImagePath?.let(::add) }
                }
                paths.distinct().forEach { rel ->
                    val f = storage.file(rel)
                    if (f != null && f.isFile) {
                        zip.putNextEntry(ZipEntry("media/$rel"))
                        f.inputStream().use { it.copyTo(zip) }
                        zip.closeEntry(); files++
                    }
                }
            }
        }
        Report(json.getJSONArray("reels").length(), files)
    }

    /** Merges a backup (.zip) or metadata export (.json) into the library. Existing reels win on conflicts of identity. */
    suspend fun restore(cr: ContentResolver, uri: Uri): Report = withContext(Dispatchers.IO) {
        var json: JSONObject? = null
        var files = 0
        val head = cr.openInputStream(uri)!!.use { s -> ByteArray(2).also { s.read(it) } }
        if (head[0] == 'P'.code.toByte() && head[1] == 'K'.code.toByte()) {
            cr.openInputStream(uri)!!.use { input ->
                ZipInputStream(input.buffered()).use { zip ->
                    while (true) {
                        val e = zip.nextEntry ?: break
                        when {
                            e.name == "library.json" -> json = JSONObject(zip.readBytes().decodeToString())
                            e.name.startsWith("media/") && !e.isDirectory -> {
                                val rel = e.name.removePrefix("media/")
                                val dest = File(storage.root, rel).canonicalFile
                                // Refuse entries that would escape the media folder.
                                if (dest.path.startsWith(storage.root.canonicalPath + File.separator)) {
                                    dest.parentFile?.mkdirs()
                                    dest.outputStream().use { zip.copyTo(it) }
                                    files++
                                }
                            }
                        }
                    }
                }
            }
        } else {
            json = cr.openInputStream(uri)!!.use { JSONObject(it.readBytes().decodeToString()) }
        }
        val count = importJson(json ?: error("No library.json in that file"))
        Report(count, files)
    }

    private suspend fun importJson(root: JSONObject): Int {
        if (root.optString("app") != "ReelVault") error("Not a ReelVault backup")
        var imported = 0
        db.withTransaction {
            val creatorIdMap = HashMap<String, String>()
            root.optJSONArray("creators")?.objects()?.forEach { o ->
                val c = Creator(
                    id = o.getString("id"), username = o.str("username"),
                    normalizedUsername = o.getString("normalizedUsername"), fullName = o.str("fullName"),
                    profileImagePath = o.str("profileImagePath"),
                    firstSavedAt = o.getLong("firstSavedAt"), lastSavedAt = o.getLong("lastSavedAt"),
                )
                val existing = dao.creatorByKey(c.normalizedUsername)
                if (existing == null) dao.upsertCreator(c) else if (existing.profileImagePath == null && c.profileImagePath != null) {
                    dao.upsertCreator(existing.copy(profileImagePath = c.profileImagePath))
                }
                creatorIdMap[c.id] = existing?.id ?: c.id
            }
            val reelIdMap = HashMap<String, String>()
            root.getJSONArray("reels").objects().forEach { o ->
                val existing = dao.findExisting(o.getString("normalizedUrl"), o.getString("shortcode"))
                if (existing != null) { reelIdMap[o.getString("id")] = existing.id; return@forEach }
                val videoPath = o.str("videoPath")
                val hasVideo = storage.exists(videoPath)
                val r = Reel(
                    id = o.getString("id"), shortcode = o.getString("shortcode"),
                    originalUrl = o.getString("originalUrl"), normalizedUrl = o.getString("normalizedUrl"),
                    creatorId = o.str("creatorId")?.let { creatorIdMap[it] },
                    caption = o.str("caption"), audioTitle = o.str("audioTitle"), audioArtist = o.str("audioArtist"),
                    audioId = o.str("audioId"), thumbnailPath = o.str("thumbnailPath")?.takeIf { storage.exists(it) },
                    videoPath = if (hasVideo) videoPath else null,
                    videoBytes = if (hasVideo) storage.file(videoPath)!!.length() else 0,
                    durationMs = o.optLongOrNull("durationMs"), width = o.optIntOrNull("width"), height = o.optIntOrNull("height"),
                    postedAt = o.optLongOrNull("postedAt"),
                    metaStatus = runCatching { MetaStatus.valueOf(o.getString("metaStatus")) }.getOrDefault(MetaStatus.PARTIAL),
                    videoStatus = if (hasVideo) VideoStatus.AVAILABLE else VideoStatus.UNAVAILABLE,
                    category = o.optString("category", "Other"), categoryManual = o.optBoolean("categoryManual"),
                    isFavorite = o.optBoolean("isFavorite"), viewCount = o.optInt("viewCount"),
                    lastViewedAt = o.optLongOrNull("lastViewedAt"), notes = o.str("notes"),
                    savedAt = o.getLong("savedAt"), updatedAt = o.getLong("updatedAt"),
                )
                dao.insertReel(r)
                reelIdMap[r.id] = r.id
                imported++
            }
            val tagIdMap = HashMap<String, String>()
            root.optJSONArray("tags")?.objects()?.forEach { o ->
                val type = TagType.valueOf(o.getString("type"))
                val name = o.getString("normalizedName")
                val t = dao.tag(name, type) ?: Tag(o.getString("id"), o.getString("name"), name, type, o.getLong("createdAt")).also { dao.insertTag(it) }
                tagIdMap[o.getString("id")] = t.id
            }
            root.optJSONArray("reelTags")?.objects()?.forEach { o ->
                val r = reelIdMap[o.getString("reelId")]; val t = tagIdMap[o.getString("tagId")]
                if (r != null && t != null) dao.insertReelTag(ReelTag(r, t, o.getLong("createdAt")))
            }
            val existingCollections = dao.allCollections().associateBy { it.name.lowercase() }
            val colIdMap = HashMap<String, String>()
            root.optJSONArray("collections")?.objects()?.forEach { o ->
                val name = o.getString("name")
                val c = existingCollections[name.lowercase()] ?: Collection(o.getString("id"), name, o.str("description"),
                    o.getLong("createdAt"), o.getLong("updatedAt")).also { dao.upsertCollection(it) }
                colIdMap[o.getString("id")] = c.id
            }
            root.optJSONArray("collectionReels")?.objects()?.forEach { o ->
                val c = colIdMap[o.getString("collectionId")]; val r = reelIdMap[o.getString("reelId")]
                if (c != null && r != null) dao.addToCollection(CollectionReel(c, r, o.getLong("addedAt")))
            }
            reelIdMap.values.distinct().forEach { repo.reindex(it) }
        }
        return imported
    }

    private suspend fun libraryJson(): JSONObject = JSONObject().apply {
        put("app", "ReelVault")
        put("format", 1)
        put("exportedAt", System.currentTimeMillis())
        put("reels", JSONArray(dao.allReels().map { r ->
            JSONObject().apply {
                put("id", r.id); put("shortcode", r.shortcode); put("originalUrl", r.originalUrl)
                put("normalizedUrl", r.normalizedUrl); putOpt("creatorId", r.creatorId); putOpt("caption", r.caption)
                putOpt("audioTitle", r.audioTitle); putOpt("audioArtist", r.audioArtist); putOpt("audioId", r.audioId)
                putOpt("thumbnailPath", r.thumbnailPath); putOpt("videoPath", r.videoPath)
                putOpt("durationMs", r.durationMs); putOpt("width", r.width); putOpt("height", r.height)
                putOpt("postedAt", r.postedAt); put("metaStatus", r.metaStatus.name); put("category", r.category)
                put("categoryManual", r.categoryManual); put("isFavorite", r.isFavorite); put("viewCount", r.viewCount)
                putOpt("lastViewedAt", r.lastViewedAt); putOpt("notes", r.notes)
                put("savedAt", r.savedAt); put("updatedAt", r.updatedAt)
            }
        }))
        put("creators", JSONArray(dao.allCreators().map { c ->
            JSONObject().apply {
                put("id", c.id); putOpt("username", c.username); put("normalizedUsername", c.normalizedUsername)
                putOpt("fullName", c.fullName); putOpt("profileImagePath", c.profileImagePath)
                put("firstSavedAt", c.firstSavedAt); put("lastSavedAt", c.lastSavedAt)
            }
        }))
        put("tags", JSONArray(dao.allTags().map { t ->
            JSONObject().apply {
                put("id", t.id); put("name", t.name); put("normalizedName", t.normalizedName)
                put("type", t.type.name); put("createdAt", t.createdAt)
            }
        }))
        put("reelTags", JSONArray(dao.allReelTags().map { JSONObject().put("reelId", it.reelId).put("tagId", it.tagId).put("createdAt", it.createdAt) }))
        put("collections", JSONArray(dao.allCollections().map { c ->
            JSONObject().apply {
                put("id", c.id); put("name", c.name); putOpt("description", c.description)
                put("createdAt", c.createdAt); put("updatedAt", c.updatedAt)
            }
        }))
        put("collectionReels", JSONArray(dao.allCollectionReels().map {
            JSONObject().put("collectionId", it.collectionId).put("reelId", it.reelId).put("addedAt", it.addedAt)
        }))
    }
}

private fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }
private fun JSONObject.str(k: String): String? = if (has(k) && !isNull(k)) getString(k) else null
private fun JSONObject.optLongOrNull(k: String): Long? = if (has(k) && !isNull(k)) getLong(k) else null
private fun JSONObject.optIntOrNull(k: String): Int? = if (has(k) && !isNull(k)) getInt(k) else null
