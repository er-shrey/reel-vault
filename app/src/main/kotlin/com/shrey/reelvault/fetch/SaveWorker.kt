package com.shrey.reelvault.fetch

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.shrey.reelvault.ReelVaultApp
import com.shrey.reelvault.data.MetaStatus
import com.shrey.reelvault.data.VideoStatus
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Fetches metadata, thumbnail, creator picture and video for one reel. Runs in
 * WorkManager so it survives the share sheet closing or the app being killed
 * (PRD 7.4). The record already exists before this starts.
 */
class SaveWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as ReelVaultApp
        val repo = app.repository
        val storage = repo.storage
        val id = inputData.getString(KEY_ID) ?: return Result.failure()
        val reel = repo.dao.reel(id) ?: return Result.success()

        repo.setStatus(id, meta = MetaStatus.PROCESSING,
            video = if (storage.exists(reel.videoPath)) VideoStatus.AVAILABLE else VideoStatus.PROCESSING)

        val meta = when (val out = app.extractor.extract(reel.shortcode)) {
            is ExtractOutcome.Found -> out.meta
            is ExtractOutcome.NotPublic -> {
                repo.setStatus(id, meta = MetaStatus.FAILED,
                    video = if (storage.exists(reel.videoPath)) VideoStatus.AVAILABLE else VideoStatus.UNAVAILABLE,
                    error = out.why)
                return Result.success()
            }
            is ExtractOutcome.Transient -> {
                if (runAttemptCount < MAX_ATTEMPTS) {
                    repo.setStatus(id, meta = MetaStatus.PENDING, video = VideoStatus.PENDING, error = out.why)
                    return Result.retry()
                }
                repo.setStatus(id, meta = MetaStatus.FAILED,
                    video = if (storage.exists(reel.videoPath)) VideoStatus.AVAILABLE else VideoStatus.FAILED,
                    error = out.why)
                return Result.success()
            }
        }

        val updated = repo.applyMeta(id, meta) ?: return Result.success()
        // Only the link-preview tags came through: the page didn't finish loading its
        // data (slow network, busy phone). Keep what we have and try again shortly.
        if (!meta.fromPageData && !storage.exists(updated.videoPath) && runAttemptCount < MAX_ATTEMPTS - 1) {
            repo.setStatus(id, video = VideoStatus.PENDING, error = "Page didn't finish loading; trying again")
            return Result.retry()
        }
        val downloader = app.downloader

        // Thumbnail and creator picture are best-effort.
        meta.thumbnailUrl?.takeIf { !storage.exists(updated.thumbnailPath) }?.let { url ->
            val rel = storage.thumbPath(id)
            runCatching { downloader.download(url, storage.file(rel)!!, 10_000_000, storage.freeBytes()) }
                .onSuccess { repo.updateReel(id) { it.copy(thumbnailPath = rel) } }
        }
        val creatorId = updated.creatorId
        if (creatorId != null && meta.profilePicUrl != null) {
            val rel = storage.avatarPath(creatorId)
            runCatching { downloader.download(meta.profilePicUrl, storage.file(rel)!!, 5_000_000, storage.freeBytes()) }
                .onSuccess { repo.setCreatorAvatar(creatorId, rel) }
        }

        if (storage.exists(updated.videoPath)) {
            repo.setStatus(id, video = VideoStatus.AVAILABLE)
            return Result.success()
        }
        val videoUrl = meta.videoUrl
        if (videoUrl == null) {
            repo.setStatus(id, video = VideoStatus.UNAVAILABLE,
                error = "Instagram didn't offer this video to logged-out viewers. Details and link are saved.")
            return Result.success()
        }
        val rel = storage.newVideoPath(id)
        val file = storage.file(rel)!!
        return try {
            val bytes = downloader.download(videoUrl, file, MAX_VIDEO_BYTES, storage.freeBytes())
            val probe = probe(file)
            repo.updateReel(id) {
                it.copy(
                    videoPath = rel, videoBytes = bytes, videoStatus = VideoStatus.AVAILABLE, lastError = null,
                    durationMs = probe.durationMs ?: it.durationMs,
                    width = probe.width ?: it.width, height = probe.height ?: it.height,
                )
            }
            if (!storage.exists(repo.dao.reel(id)?.thumbnailPath)) {
                probe.frame?.let { bmp ->
                    val t = storage.thumbPath(id)
                    storage.file(t)!!.apply { parentFile?.mkdirs() }.outputStream().use {
                        bmp.compress(Bitmap.CompressFormat.JPEG, 85, it)
                    }
                    repo.updateReel(id) { r -> r.copy(thumbnailPath = t) }
                }
            }
            Result.success()
        } catch (e: Downloader.TooLarge) {
            repo.setStatus(id, video = VideoStatus.UNAVAILABLE, error = "Video too large: ${e.message}")
            Result.success()
        } catch (e: Exception) {
            if (runAttemptCount < MAX_ATTEMPTS) {
                repo.setStatus(id, video = VideoStatus.PENDING, error = e.message)
                Result.retry()
            } else {
                repo.setStatus(id, video = VideoStatus.FAILED, error = "Download failed: ${e.message}")
                Result.success()
            }
        }
    }

    private data class Probe(val durationMs: Long?, val width: Int?, val height: Int?, val frame: Bitmap?)

    private fun probe(file: File): Probe = runCatching {
        MediaMetadataRetriever().use { m ->
            m.setDataSource(file.absolutePath)
            Probe(
                m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull(),
                m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull(),
                m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull(),
                m.getFrameAtTime(500_000),
            )
        }
    }.getOrDefault(Probe(null, null, null, null))

    companion object {
        private const val KEY_ID = "reel_id"
        private const val MAX_ATTEMPTS = 3
        private const val MAX_VIDEO_BYTES = 400L * 1024 * 1024

        fun enqueue(context: Context, reelId: String, wifiOnly: Boolean, replace: Boolean = false) {
            val req = OneTimeWorkRequestBuilder<SaveWorker>()
                .setInputData(workDataOf(KEY_ID to reelId))
                .setConstraints(Constraints.Builder()
                    .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                    .build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 20, TimeUnit.SECONDS)
                .addTag(TAG)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                "save-$reelId", if (replace) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP, req,
            )
        }

        const val TAG = "reel-save"
    }
}
