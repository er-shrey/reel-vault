package com.shrey.reelvault.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.format.DateUtils
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Downloading
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.SmartDisplay
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.shrey.reelvault.ReelVaultApp
import com.shrey.reelvault.data.ReelItem
import com.shrey.reelvault.data.VideoStatus

val Context.app: ReelVaultApp get() = applicationContext as ReelVaultApp

@Composable
fun appContext(): ReelVaultApp = LocalContext.current.app

/** Image from the app's media folder by relative path, with a fallback. */
@Composable
fun LocalImage(path: String?, modifier: Modifier = Modifier, fallback: ImageVector = Icons.Filled.SmartDisplay) {
    val file = appContext().storage.file(path)
    Box(modifier.background(Palette.card), contentAlignment = Alignment.Center) {
        if (file != null && file.exists()) {
            AsyncImage(model = file, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Icon(fallback, null, tint = Palette.textDim.copy(alpha = 0.5f), modifier = Modifier.size(28.dp))
        }
    }
}

@Composable
fun Avatar(path: String?, size: Int = 44) {
    LocalImage(path, Modifier.size(size.dp).clip(CircleShape), fallback = Icons.Filled.Person)
}

fun reelCount(n: Int) = if (n == 1) "1 reel" else "$n reels"

fun handle(username: String?) = username?.let { "@$it" } ?: "Unknown creator"

fun formatDuration(ms: Long?): String? = ms?.let {
    val s = (it / 1000).toInt(); "%d:%02d".format(s / 60, s % 60)
}

fun formatBytes(b: Long): String = when {
    b >= 1L shl 30 -> "%.1f GB".format(b / (1L shl 30).toDouble())
    b >= 1L shl 20 -> "%.0f MB".format(b / (1L shl 20).toDouble())
    b >= 1L shl 10 -> "%.0f KB".format(b / 1024.0)
    else -> "$b B"
}

fun relativeTime(ms: Long?): String = ms?.let {
    DateUtils.getRelativeTimeSpanString(it, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString()
} ?: "never"

fun Context.openUrl(url: String) {
    try {
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: Exception) {
        toast("No app can open that link")
    }
}

fun Context.shareText(text: String) {
    startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

fun Context.toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

@Composable
fun StatusIcon(status: VideoStatus, modifier: Modifier = Modifier) {
    val (icon, tint) = when (status) {
        VideoStatus.AVAILABLE -> return
        VideoStatus.PENDING, VideoStatus.PROCESSING -> Icons.Filled.Downloading to Palette.warning
        VideoStatus.UNAVAILABLE, VideoStatus.FAILED -> Icons.Filled.CloudOff to Palette.textDim
    }
    Icon(icon, null, tint = tint, modifier = modifier.size(16.dp))
}

fun statusText(s: VideoStatus) = when (s) {
    VideoStatus.AVAILABLE -> "Saved on phone"
    VideoStatus.PENDING -> "Waiting to download"
    VideoStatus.PROCESSING -> "Downloading…"
    VideoStatus.UNAVAILABLE -> "Video not available"
    VideoStatus.FAILED -> "Download failed"
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ReelTile(item: ReelItem, onClick: () -> Unit, onLongClick: () -> Unit) {
    val r = item.reel
    Box(
        Modifier.aspectRatio(9f / 16f).clip(RoundedCornerShape(6.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        LocalImage(r.thumbnailPath, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(
            Brush.verticalGradient(0.55f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.75f))))
        Row(Modifier.align(Alignment.TopEnd).padding(5.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            StatusIcon(r.videoStatus)
            if (r.isFavorite) Icon(Icons.Filled.Favorite, null, tint = Palette.favorite, modifier = Modifier.size(16.dp))
        }
        Column(Modifier.align(Alignment.BottomStart).padding(6.dp)) {
            Text(handle(item.username), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color.White,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            formatDuration(r.durationMs)?.let { Text(it, fontSize = 10.sp, color = Color.White.copy(alpha = 0.8f)) }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ReelRow(item: ReelItem, onClick: () -> Unit, onLongClick: () -> Unit) {
    val r = item.reel
    Row(
        Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LocalImage(r.thumbnailPath, Modifier.width(56.dp).height(84.dp).clip(RoundedCornerShape(6.dp)))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(handle(item.username), fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (r.isFavorite) {
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.Filled.Favorite, null, tint = Palette.favorite, modifier = Modifier.size(14.dp))
                }
            }
            Text(r.caption ?: "No caption", fontSize = 13.sp, color = Palette.textDim, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${r.category} · ${relativeTime(r.savedAt)}", fontSize = 11.sp, color = Palette.textDim)
                Spacer(Modifier.width(6.dp))
                StatusIcon(r.videoStatus, Modifier.size(13.dp))
            }
        }
    }
}

/** Grid or list of reels; [onOpen] gets the tapped index into [items]. */
@Composable
fun ReelCollectionView(
    items: List<ReelItem>,
    grid: Boolean,
    onOpen: (Int) -> Unit,
    onDetails: (ReelItem) -> Unit,
    modifier: Modifier = Modifier,
    header: (LazyGridScope.() -> Unit)? = null,
    empty: @Composable () -> Unit = { EmptyState(Icons.Filled.VideoLibrary, "Nothing here yet", "Share a reel from Instagram to ReelVault.") },
) {
    if (grid || header != null) {
        LazyVerticalGrid(
            columns = if (grid) GridCells.Fixed(3) else GridCells.Fixed(1),
            modifier = modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = if (grid) 8.dp else 0.dp, end = if (grid) 8.dp else 0.dp, bottom = 96.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            header?.invoke(this)
            if (items.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { empty() }
            itemsIndexed(items, key = { _, it -> it.reel.id }) { i, it ->
                if (grid) ReelTile(it, { onOpen(i) }, { onDetails(it) }) else ReelRow(it, { onOpen(i) }, { onDetails(it) })
            }
        }
    } else {
        if (items.isEmpty()) { empty(); return }
        LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
            itemsIndexed(items, key = { _, it -> it.reel.id }) { i, it -> ReelRow(it, { onOpen(i) }, { onDetails(it) }) }
        }
    }
}

@Composable
fun EmptyState(icon: ImageVector, title: String, body: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null, tint = Palette.accent, modifier = Modifier.size(48.dp))
        Spacer(Modifier.height(12.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(body, color = Palette.textDim, textAlign = TextAlign.Center, fontSize = 14.sp)
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        action?.invoke()
    }
}

@Composable
fun CardBox(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Surface(modifier, shape = RoundedCornerShape(14.dp), color = Palette.card, content = content)
}
