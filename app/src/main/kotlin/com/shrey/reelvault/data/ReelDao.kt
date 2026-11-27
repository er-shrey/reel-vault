package com.shrey.reelvault.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RawQuery
import androidx.room.Update
import androidx.room.Upsert
import androidx.sqlite.db.SupportSQLiteQuery
import kotlinx.coroutines.flow.Flow

@Dao
interface ReelDao {
    // ---- reels ----
    @RawQuery(observedEntities = [Reel::class, Creator::class, ReelTag::class, Tag::class, CollectionReel::class, ReelSearch::class])
    fun observe(query: SupportSQLiteQuery): Flow<List<ReelItem>>

    @RawQuery
    suspend fun list(query: SupportSQLiteQuery): List<ReelItem>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertReel(reel: Reel)

    @Update
    suspend fun updateReel(reel: Reel)

    @Upsert
    suspend fun upsertReel(reel: Reel)

    @Query("SELECT * FROM reels WHERE id = :id")
    suspend fun reel(id: String): Reel?

    @Query("SELECT * FROM reels WHERE normalizedUrl = :url OR shortcode = :shortcode LIMIT 1")
    suspend fun findExisting(url: String, shortcode: String): Reel?

    @Query("SELECT r.*, c.username AS c_username, c.profileImagePath AS c_avatar FROM reels r LEFT JOIN creators c ON c.id = r.creatorId WHERE r.id = :id")
    fun observeItem(id: String): Flow<ReelItem?>

    @Query("SELECT * FROM reels")
    suspend fun allReels(): List<Reel>

    @Query("DELETE FROM reels WHERE id = :id")
    suspend fun deleteReel(id: String)

    @Query("UPDATE reels SET isFavorite = :fav, updatedAt = :now WHERE id = :id")
    suspend fun setFavorite(id: String, fav: Boolean, now: Long)

    @Query("UPDATE reels SET viewCount = viewCount + 1, lastViewedAt = :now WHERE id = :id")
    suspend fun markViewed(id: String, now: Long)

    @Query("SELECT id FROM reels WHERE videoStatus IN ('FAILED','UNAVAILABLE','PENDING') OR metaStatus IN ('FAILED','PENDING')")
    suspend fun retryableIds(): List<String>

    @Query("SELECT id FROM reels WHERE videoStatus = 'PROCESSING' OR metaStatus = 'PROCESSING'")
    suspend fun stuckIds(): List<String>

    // ---- creators ----
    @Query("SELECT * FROM creators WHERE normalizedUsername = :key")
    suspend fun creatorByKey(key: String): Creator?

    @Query("SELECT * FROM creators WHERE id = :id")
    fun observeCreator(id: String): Flow<Creator?>

    @Query("SELECT * FROM creators")
    suspend fun allCreators(): List<Creator>

    @Upsert
    suspend fun upsertCreator(creator: Creator)

    @Query("""
        SELECT c.*, COUNT(r.id) AS reelCount, MAX(r.savedAt) AS latestSavedAt,
          (SELECT r2.thumbnailPath FROM reels r2 WHERE r2.creatorId = c.id ORDER BY r2.savedAt DESC LIMIT 1) AS latestThumb
        FROM creators c JOIN reels r ON r.creatorId = c.id
        WHERE (:q = '' OR c.normalizedUsername LIKE '%' || :q || '%' OR LOWER(c.fullName) LIKE '%' || :q || '%')
        GROUP BY c.id ORDER BY reelCount DESC, latestSavedAt DESC
    """)
    fun observeCreatorStats(q: String): Flow<List<CreatorStat>>

    @Query("DELETE FROM creators WHERE id NOT IN (SELECT DISTINCT creatorId FROM reels WHERE creatorId IS NOT NULL)")
    suspend fun deleteOrphanCreators()

    // ---- tags ----
    @Query("SELECT * FROM tags WHERE normalizedName = :name AND type = :type")
    suspend fun tag(name: String, type: TagType): Tag?

    @Query("SELECT * FROM tags")
    suspend fun allTags(): List<Tag>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTag(tag: Tag)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertReelTag(rt: ReelTag)

    @Query("SELECT * FROM reel_tags")
    suspend fun allReelTags(): List<ReelTag>

    @Query("DELETE FROM reel_tags WHERE reelId = :reelId AND tagId IN (SELECT id FROM tags WHERE type = :type)")
    suspend fun clearReelTags(reelId: String, type: TagType)

    @Query("DELETE FROM reel_tags WHERE reelId = :reelId AND tagId = :tagId")
    suspend fun removeReelTag(reelId: String, tagId: String)

    @Query("SELECT t.* FROM tags t JOIN reel_tags rt ON rt.tagId = t.id WHERE rt.reelId = :reelId ORDER BY t.type, t.name")
    fun observeReelTags(reelId: String): Flow<List<Tag>>

    @Query("SELECT t.* FROM tags t JOIN reel_tags rt ON rt.tagId = t.id WHERE rt.reelId = :reelId")
    suspend fun reelTags(reelId: String): List<Tag>

    @Query("""
        SELECT t.name AS name, COUNT(*) AS count FROM tags t JOIN reel_tags rt ON rt.tagId = t.id
        WHERE t.type = :type GROUP BY t.id ORDER BY count DESC, t.name LIMIT :limit
    """)
    fun observeTopTags(type: TagType, limit: Int): Flow<List<NameCount>>

    @Query("""
        SELECT t.name AS name, COUNT(*) AS count FROM tags t JOIN reel_tags rt ON rt.tagId = t.id
        JOIN reels r ON r.id = rt.reelId WHERE r.creatorId = :creatorId AND t.type = 'HASHTAG'
        GROUP BY t.id ORDER BY count DESC LIMIT 12
    """)
    fun observeCreatorTags(creatorId: String): Flow<List<NameCount>>

    @Query("DELETE FROM tags WHERE id NOT IN (SELECT DISTINCT tagId FROM reel_tags)")
    suspend fun deleteOrphanTags()

    // ---- collections ----
    @Upsert
    suspend fun upsertCollection(c: Collection)

    @Query("DELETE FROM collections WHERE id = :id")
    suspend fun deleteCollection(id: String)

    @Query("SELECT * FROM collections WHERE id = :id")
    fun observeCollection(id: String): Flow<Collection?>

    @Query("SELECT * FROM collections ORDER BY name COLLATE NOCASE")
    fun observeCollections(): Flow<List<Collection>>

    @Query("SELECT * FROM collections")
    suspend fun allCollections(): List<Collection>

    @Query("""
        SELECT col.*, COUNT(cr.reelId) AS reelCount,
          (SELECT r.thumbnailPath FROM collection_reels cr2 JOIN reels r ON r.id = cr2.reelId
            WHERE cr2.collectionId = col.id ORDER BY cr2.addedAt DESC LIMIT 1) AS coverThumb
        FROM collections col LEFT JOIN collection_reels cr ON cr.collectionId = col.id
        GROUP BY col.id ORDER BY col.name COLLATE NOCASE
    """)
    fun observeCollectionStats(): Flow<List<CollectionStat>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addToCollection(cr: CollectionReel)

    @Query("DELETE FROM collection_reels WHERE collectionId = :collectionId AND reelId = :reelId")
    suspend fun removeFromCollection(collectionId: String, reelId: String)

    @Query("SELECT collectionId FROM collection_reels WHERE reelId = :reelId")
    fun observeReelCollectionIds(reelId: String): Flow<List<String>>

    @Query("SELECT * FROM collection_reels")
    suspend fun allCollectionReels(): List<CollectionReel>

    // ---- search index ----
    @Query("DELETE FROM reel_search WHERE reelId = :reelId")
    suspend fun deleteSearch(reelId: String)

    @Insert
    suspend fun insertSearch(row: ReelSearch)

    // ---- insights ----
    @Query("SELECT COUNT(*) FROM reels")
    fun observeReelCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM reels WHERE videoStatus = 'AVAILABLE'")
    fun observeDownloadedCount(): Flow<Int>

    @Query("SELECT COUNT(DISTINCT creatorId) FROM reels WHERE creatorId IS NOT NULL")
    fun observeCreatorCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM tags WHERE type = 'HASHTAG'")
    fun observeHashtagCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM collections")
    fun observeCollectionCount(): Flow<Int>

    @Query("SELECT COALESCE(SUM(videoBytes), 0) FROM reels")
    fun observeVideoBytes(): Flow<Long>

    @Query("SELECT category AS name, COUNT(*) AS count FROM reels GROUP BY category ORDER BY count DESC")
    fun observeCategoryCounts(): Flow<List<NameCount>>

    @Query("""
        SELECT r.category AS name, COUNT(*) AS count,
          (SELECT r2.thumbnailPath FROM reels r2 WHERE r2.category = r.category AND r2.thumbnailPath IS NOT NULL
            ORDER BY r2.savedAt DESC LIMIT 1) AS coverThumb
        FROM reels r GROUP BY r.category ORDER BY count DESC
    """)
    fun observeCategoryStats(): Flow<List<CategoryStat>>

    @Query("""
        SELECT audioId, MAX(audioTitle) AS title, MAX(audioArtist) AS artist, COUNT(*) AS count
        FROM reels WHERE audioId IS NOT NULL GROUP BY audioId HAVING count > 1 ORDER BY count DESC LIMIT 10
    """)
    fun observeSharedAudio(): Flow<List<AudioStat>>
}
