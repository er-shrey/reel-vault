package com.shrey.reelvault.data

import androidx.room.withTransaction
import com.shrey.reelvault.core.Classifier
import com.shrey.reelvault.core.Hashtags
import com.shrey.reelvault.core.ReelLink
import com.shrey.reelvault.fetch.ReelMeta
import kotlinx.coroutines.flow.Flow
import java.util.UUID

sealed interface SaveResult {
    data class Saved(val reelId: String) : SaveResult
    data class Duplicate(val reel: Reel) : SaveResult
}

class ReelRepository(
    private val db: ReelDatabase,
    val storage: MediaStorage,
    private val classifier: Classifier,
) {
    val dao = db.dao()

    private fun now() = System.currentTimeMillis()
    private fun uuid() = UUID.randomUUID().toString()

    // ---------- saving ----------

    /** Creates the record straight away so the share returns in well under a second (PRD 12). */
    suspend fun saveShared(link: ReelLink, originalUrl: String, note: String?): SaveResult = db.withTransaction {
        dao.findExisting(link.normalizedUrl, link.shortcode)?.let { return@withTransaction SaveResult.Duplicate(it) }
        val t = now()
        val reel = Reel(
            id = uuid(), shortcode = link.shortcode, originalUrl = originalUrl,
            normalizedUrl = link.normalizedUrl, notes = note?.takeIf { it.isNotBlank() },
            savedAt = t, updatedAt = t,
        )
        dao.insertReel(reel)
        reindex(reel.id)
        SaveResult.Saved(reel.id)
    }

    suspend fun setStatus(id: String, meta: MetaStatus? = null, video: VideoStatus? = null, error: String? = null) {
        val r = dao.reel(id) ?: return
        dao.updateReel(r.copy(
            metaStatus = meta ?: r.metaStatus, videoStatus = video ?: r.videoStatus,
            lastError = error, updatedAt = now(),
        ))
    }

    /** Merges fetched metadata. Never overwrites a known value with a missing one. */
    suspend fun applyMeta(id: String, m: ReelMeta): Reel? = db.withTransaction {
        val r = dao.reel(id) ?: return@withTransaction null
        val creatorId = m.username?.let { upsertCreator(it, m.fullName, r.savedAt) } ?: r.creatorId
        val caption = m.caption ?: r.caption
        val tags = Hashtags.extract(caption)
        val audioTitle = m.audioTitle ?: r.audioTitle
        val category = if (r.categoryManual) r.category else classifier.classify(caption, tags, audioTitle)
        val complete = m.fromPageData && m.username != null
        val updated = r.copy(
            creatorId = creatorId,
            caption = caption,
            audioTitle = audioTitle,
            audioArtist = m.audioArtist ?: r.audioArtist,
            audioId = m.audioId ?: r.audioId,
            width = m.width ?: r.width,
            height = m.height ?: r.height,
            durationMs = m.durationSec?.let { (it * 1000).toLong() } ?: r.durationMs,
            postedAt = m.postedAtSec?.let { it * 1000 } ?: r.postedAt,
            category = category,
            metaStatus = if (complete) MetaStatus.COMPLETED else MetaStatus.PARTIAL,
            updatedAt = now(),
        )
        dao.updateReel(updated)
        setHashtags(id, tags)
        reindex(id)
        updated
    }

    private suspend fun upsertCreator(username: String, fullName: String?, savedAt: Long): String {
        val key = username.trim().lowercase()
        val existing = dao.creatorByKey(key)
        val c = existing?.copy(
            username = username,
            fullName = fullName ?: existing.fullName,
            firstSavedAt = minOf(existing.firstSavedAt, savedAt),
            lastSavedAt = maxOf(existing.lastSavedAt, savedAt),
        ) ?: Creator(uuid(), username, key, fullName, null, savedAt, savedAt)
        dao.upsertCreator(c)
        return c.id
    }

    suspend fun setCreatorAvatar(creatorId: String, path: String) {
        dao.allCreators().firstOrNull { it.id == creatorId }?.let { dao.upsertCreator(it.copy(profileImagePath = path)) }
    }

    suspend fun updateReel(id: String, block: (Reel) -> Reel) {
        val r = dao.reel(id) ?: return
        dao.updateReel(block(r).copy(updatedAt = now()))
    }

    private suspend fun setHashtags(reelId: String, tags: List<String>) {
        dao.clearReelTags(reelId, TagType.HASHTAG)
        tags.forEach { attachTag(reelId, it, TagType.HASHTAG) }
        dao.deleteOrphanTags()
    }

    private suspend fun attachTag(reelId: String, raw: String, type: TagType) {
        val name = Hashtags.normalize(raw)
        if (name.isBlank()) return
        val tag = dao.tag(name, type) ?: Tag(uuid(), name, name, type, now()).also { dao.insertTag(it) }
        dao.insertReelTag(ReelTag(reelId, (dao.tag(name, type) ?: tag).id, now()))
    }

    /** Rebuilds the reel's full-text row (PRD 6.8). */
    suspend fun reindex(reelId: String) {
        val r = dao.reel(reelId) ?: return
        val creator = r.creatorId?.let { id -> dao.allCreators().firstOrNull { it.id == id } }
        val tags = dao.reelTags(reelId)
        dao.deleteSearch(reelId)
        dao.insertSearch(ReelSearch(
            reelId = reelId,
            username = listOfNotNull(creator?.username, creator?.fullName).joinToString(" "),
            caption = r.caption.orEmpty(),
            tags = tags.joinToString(" ") { it.name },
            audio = listOfNotNull(r.audioTitle, r.audioArtist).joinToString(" "),
            category = r.category,
            notes = r.notes.orEmpty(),
        ))
    }

    // ---------- user edits ----------

    suspend fun setFavorite(id: String, fav: Boolean) = dao.setFavorite(id, fav, now())

    suspend fun markViewed(id: String) = dao.markViewed(id, now())

    suspend fun setNotes(id: String, notes: String) {
        updateReel(id) { it.copy(notes = notes.trim().ifBlank { null }) }
        reindex(id)
    }

    suspend fun setCategory(id: String, category: String) {
        updateReel(id) { it.copy(category = category, categoryManual = true) }
        reindex(id)
    }

    suspend fun resetCategory(id: String) {
        val r = dao.reel(id) ?: return
        val tags = Hashtags.extract(r.caption)
        updateReel(id) { it.copy(category = classifier.classify(r.caption, tags, r.audioTitle), categoryManual = false) }
        reindex(id)
    }

    /** Re-applies the current rules to every auto-categorised reel; returns how many changed. */
    suspend fun recategorizeAll(): Int {
        var changed = 0
        dao.allReels().filter { !it.categoryManual }.forEach { r ->
            val c = classifier.classify(r.caption, Hashtags.extract(r.caption), r.audioTitle)
            if (c != r.category) { dao.updateReel(r.copy(category = c)); reindex(r.id); changed++ }
        }
        return changed
    }

    suspend fun addCustomTag(id: String, tag: String) = db.withTransaction {
        attachTag(id, tag, TagType.CUSTOM); reindex(id)
    }

    suspend fun removeTag(reelId: String, tag: Tag) = db.withTransaction {
        dao.removeReelTag(reelId, tag.id); dao.deleteOrphanTags(); reindex(reelId)
    }

    suspend fun createCollection(name: String, description: String?): String {
        val t = now()
        val c = Collection(uuid(), name.trim(), description?.trim()?.ifBlank { null }, t, t)
        dao.upsertCollection(c)
        return c.id
    }

    suspend fun renameCollection(c: Collection, name: String, description: String?) =
        dao.upsertCollection(c.copy(name = name.trim(), description = description?.trim()?.ifBlank { null }, updatedAt = now()))

    suspend fun deleteCollection(id: String) = dao.deleteCollection(id)

    suspend fun setInCollection(collectionId: String, reelId: String, member: Boolean) {
        if (member) dao.addToCollection(CollectionReel(collectionId, reelId, now()))
        else dao.removeFromCollection(collectionId, reelId)
    }

    /** Frees space but keeps the record, its link and metadata (PRD 8). */
    suspend fun deleteVideo(id: String) {
        val r = dao.reel(id) ?: return
        storage.delete(r.videoPath)
        dao.updateReel(r.copy(videoPath = null, videoBytes = 0, videoStatus = VideoStatus.UNAVAILABLE,
            lastError = "Video removed to save space", updatedAt = now()))
    }

    suspend fun deleteReel(id: String) {
        val r = dao.reel(id) ?: return
        db.withTransaction {
            dao.deleteSearch(id)
            dao.deleteReel(id)
            dao.deleteOrphanTags()
            dao.deleteOrphanCreators()
        }
        storage.delete(r.videoPath)
        storage.delete(r.thumbnailPath)
    }

    fun observe(q: ReelQuery): Flow<List<ReelItem>> = dao.observe(q.toSql())

    suspend fun list(q: ReelQuery): List<ReelItem> = dao.list(q.toSql())

    fun observeItem(id: String) = dao.observeItem(id)
}
