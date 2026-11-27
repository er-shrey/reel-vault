package com.shrey.reelvault.data

import androidx.sqlite.db.SimpleSQLiteQuery
import androidx.sqlite.db.SupportSQLiteQuery

enum class Sort(val label: String) {
    NEWEST("Recently saved"), OLDEST("Oldest saved"), CREATOR("Creator name"),
    MOST_VIEWED("Most viewed"), FAVORITES_FIRST("Favorites first"), SHUFFLE("Shuffle"),
}

enum class Availability { ANY, DOWNLOADED, NOT_DOWNLOADED }

/**
 * Every list, grid and feed in the app is a ReelQuery, so "open these reels in
 * the feed" just hands the same query to the feed.
 */
data class ReelQuery(
    val creatorId: String? = null,
    val category: String? = null,
    val tag: String? = null,
    val collectionId: String? = null,
    val audioId: String? = null,
    val favoritesOnly: Boolean = false,
    val search: String? = null,
    val availability: Availability = Availability.ANY,
    /** Saved more than 30 days ago and not watched in the last 30 days. */
    val forgotten: Boolean = false,
    val sort: Sort = Sort.NEWEST,
    val shuffleSeed: Long = 0,
) {
    fun toSql(now: Long = System.currentTimeMillis()): SupportSQLiteQuery {
        val where = mutableListOf<String>()
        val args = mutableListOf<Any>()
        creatorId?.let { where += "r.creatorId = ?"; args += it }
        category?.let { where += "r.category = ?"; args += it }
        tag?.let {
            where += "r.id IN (SELECT rt.reelId FROM reel_tags rt JOIN tags t ON t.id = rt.tagId WHERE t.normalizedName = ?)"
            args += it.lowercase()
        }
        collectionId?.let {
            where += "r.id IN (SELECT reelId FROM collection_reels WHERE collectionId = ?)"; args += it
        }
        audioId?.let { where += "r.audioId = ?"; args += it }
        if (favoritesOnly) where += "r.isFavorite = 1"
        when (availability) {
            Availability.DOWNLOADED -> where += "r.videoStatus = 'AVAILABLE'"
            Availability.NOT_DOWNLOADED -> where += "r.videoStatus != 'AVAILABLE'"
            Availability.ANY -> Unit
        }
        if (forgotten) {
            val cutoff = now - 30L * 24 * 3600 * 1000
            where += "r.savedAt < ? AND (r.lastViewedAt IS NULL OR r.lastViewedAt < ?)"
            args += cutoff; args += cutoff
        }
        ftsMatch(search)?.let {
            where += "r.id IN (SELECT reelId FROM reel_search WHERE reel_search MATCH ?)"; args += it
        }
        val order = when (sort) {
            Sort.NEWEST -> "r.savedAt DESC"
            Sort.OLDEST -> "r.savedAt ASC"
            Sort.CREATOR -> "c.normalizedUsername IS NULL, c.normalizedUsername ASC, r.savedAt DESC"
            Sort.MOST_VIEWED -> "r.viewCount DESC, r.savedAt DESC"
            Sort.FAVORITES_FIRST -> "r.isFavorite DESC, r.savedAt DESC"
            // Stable pseudo-random order for a given seed, so the feed doesn't reshuffle on every DB change.
            Sort.SHUFFLE -> "((r.rowid * ${shuffleSeed % 100_003 + 7919}) % 100003) ASC"
        }
        val sql = buildString {
            append("SELECT r.*, c.username AS c_username, c.profileImagePath AS c_avatar FROM reels r ")
            append("LEFT JOIN creators c ON c.id = r.creatorId ")
            if (where.isNotEmpty()) append("WHERE ").append(where.joinToString(" AND ")).append(' ')
            append("ORDER BY ").append(order)
        }
        return SimpleSQLiteQuery(sql, args.toTypedArray())
    }

    companion object {
        /** Turns free text into a safe FTS4 prefix query: `home kitch` -> `home* kitch*`. */
        fun ftsMatch(text: String?): String? {
            val words = text.orEmpty().lowercase().split(Regex("""[^\p{L}\p{M}\p{N}_]+""")).filter { it.isNotBlank() }
            return if (words.isEmpty()) null else words.joinToString(" ") { "$it*" }
        }
    }
}
