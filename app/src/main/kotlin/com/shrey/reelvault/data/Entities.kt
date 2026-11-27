package com.shrey.reelvault.data

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.ForeignKey
import androidx.room.FtsOptions
import androidx.room.Index
import androidx.room.PrimaryKey

enum class MetaStatus { PENDING, PROCESSING, COMPLETED, PARTIAL, FAILED }

enum class VideoStatus { PENDING, PROCESSING, AVAILABLE, UNAVAILABLE, FAILED }

enum class TagType { HASHTAG, CUSTOM }

@Entity(
    tableName = "reels",
    indices = [
        Index(value = ["normalizedUrl"], unique = true),
        Index("shortcode"), Index("creatorId"), Index("category"), Index("audioId"), Index("savedAt"),
    ],
    foreignKeys = [ForeignKey(
        entity = Creator::class, parentColumns = ["id"], childColumns = ["creatorId"],
        onDelete = ForeignKey.SET_NULL,
    )],
)
data class Reel(
    @PrimaryKey val id: String,
    val shortcode: String,
    val originalUrl: String,
    val normalizedUrl: String,
    val creatorId: String? = null,
    val caption: String? = null,
    val audioTitle: String? = null,
    val audioArtist: String? = null,
    val audioId: String? = null,
    val thumbnailPath: String? = null,
    val videoPath: String? = null,
    val videoBytes: Long = 0,
    val durationMs: Long? = null,
    val width: Int? = null,
    val height: Int? = null,
    val postedAt: Long? = null,
    val metaStatus: MetaStatus = MetaStatus.PENDING,
    val videoStatus: VideoStatus = VideoStatus.PENDING,
    val lastError: String? = null,
    val category: String = "Other",
    val categoryManual: Boolean = false,
    val isFavorite: Boolean = false,
    val viewCount: Int = 0,
    val lastViewedAt: Long? = null,
    val notes: String? = null,
    val savedAt: Long,
    val updatedAt: Long,
)

@Entity(
    tableName = "creators",
    indices = [Index(value = ["normalizedUsername"], unique = true)],
)
data class Creator(
    @PrimaryKey val id: String,
    /** Null only for the single "unknown creator" record. */
    val username: String?,
    val normalizedUsername: String,
    val fullName: String? = null,
    val profileImagePath: String? = null,
    val firstSavedAt: Long,
    val lastSavedAt: Long,
) {
    val profileUrl: String? get() = username?.let { "https://www.instagram.com/$it/" }
}

@Entity(
    tableName = "tags",
    indices = [Index(value = ["normalizedName", "type"], unique = true)],
)
data class Tag(
    @PrimaryKey val id: String,
    val name: String,
    val normalizedName: String,
    val type: TagType,
    val createdAt: Long,
)

@Entity(
    tableName = "reel_tags",
    primaryKeys = ["reelId", "tagId"],
    indices = [Index("tagId")],
    foreignKeys = [
        ForeignKey(entity = Reel::class, parentColumns = ["id"], childColumns = ["reelId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = Tag::class, parentColumns = ["id"], childColumns = ["tagId"], onDelete = ForeignKey.CASCADE),
    ],
)
data class ReelTag(val reelId: String, val tagId: String, val createdAt: Long)

@Entity(tableName = "collections")
data class Collection(
    @PrimaryKey val id: String,
    val name: String,
    val description: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(
    tableName = "collection_reels",
    primaryKeys = ["collectionId", "reelId"],
    indices = [Index("reelId")],
    foreignKeys = [
        // Deleting a collection removes memberships only, never reels (PRD 3.9).
        ForeignKey(entity = Collection::class, parentColumns = ["id"], childColumns = ["collectionId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = Reel::class, parentColumns = ["id"], childColumns = ["reelId"], onDelete = ForeignKey.CASCADE),
    ],
)
data class CollectionReel(val collectionId: String, val reelId: String, val addedAt: Long)

/** Full-text index, rebuilt per reel whenever its searchable data changes. */
@Fts4(tokenizer = FtsOptions.TOKENIZER_UNICODE61)
@Entity(tableName = "reel_search")
data class ReelSearch(
    val reelId: String,
    val username: String,
    val caption: String,
    val tags: String,
    val audio: String,
    val category: String,
    val notes: String,
)

/** A reel joined with its creator, which is what every list and feed shows. */
data class ReelItem(
    @Embedded val reel: Reel,
    @ColumnInfo(name = "c_username") val username: String?,
    @ColumnInfo(name = "c_avatar") val avatarPath: String?,
)

data class CreatorStat(
    @Embedded val creator: Creator,
    val reelCount: Int,
    val latestSavedAt: Long?,
    val latestThumb: String?,
)

data class NameCount(val name: String, val count: Int)

data class CategoryStat(val name: String, val count: Int, val coverThumb: String?)

data class AudioStat(val audioId: String, val title: String?, val artist: String?, val count: Int)

data class CollectionStat(
    @Embedded val collection: Collection,
    val reelCount: Int,
    val coverThumb: String?,
)
