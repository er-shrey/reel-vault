package com.shrey.reelvault.ui

import android.net.Uri
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.shrey.reelvault.ReelVaultApp
import com.shrey.reelvault.core.Hashtags
import com.shrey.reelvault.data.ReelItem
import com.shrey.reelvault.data.ReelQuery
import com.shrey.reelvault.data.Sort
import com.shrey.reelvault.data.VideoStatus
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Keeps the feed order fixed once it's on screen: watching a reel bumps its
 * view count, and that must not reshuffle the pages under your thumb.
 */
class FeedViewModel(private val app: ReelVaultApp, query: ReelQuery) : ViewModel() {
    private var order: List<String>? = null
    val items: StateFlow<List<ReelItem>?> = app.repository.observe(query).map { fresh ->
        val byId = fresh.associateBy { it.reel.id }
        val current = order
        val next = if (current == null || current.isEmpty()) fresh.map { it.reel.id }
        else current.filter { it in byId } + fresh.map { it.reel.id }.filter { it !in current }
        order = next
        next.mapNotNull(byId::get)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun favorite(item: ReelItem) = viewModelScope.launch { app.repository.setFavorite(item.reel.id, !item.reel.isFavorite) }
    fun notes(id: String, text: String) = viewModelScope.launch { app.repository.setNotes(id, text) }
    fun viewed(id: String) = viewModelScope.launch { app.repository.markViewed(id) }
    fun retry(id: String) = app.fetch(id, replace = true)
}

enum class FeedMode(val label: String) { LATEST("Latest"), SHUFFLE("Shuffle"), FAVORITES("Favorites"), FORGOTTEN("Forgotten gems") }

/** The Feed tab: the whole vault, with quick modes. */
@Composable
fun FeedTab(nav: Nav) {
    val app = appContext()
    val settings by app.prefs.settings.collectAsState(null)
    var mode by remember { mutableStateOf(FeedMode.LATEST) }
    var seed by remember { mutableStateOf(System.currentTimeMillis()) }
    val s = settings ?: return
    val query = when (mode) {
        FeedMode.LATEST -> ReelQuery(sort = s.feedSort.takeIf { it != Sort.SHUFFLE } ?: Sort.NEWEST)
        FeedMode.SHUFFLE -> ReelQuery(sort = Sort.SHUFFLE, shuffleSeed = seed)
        FeedMode.FAVORITES -> ReelQuery(favoritesOnly = true)
        FeedMode.FORGOTTEN -> ReelQuery(forgotten = true, sort = Sort.OLDEST)
    }
    FeedPager(nav, query, startId = null, key = "tab-$mode-$seed", topBar = {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FeedMode.entries.forEach { m ->
                FilterChip(
                    selected = mode == m,
                    onClick = { if (m == FeedMode.SHUFFLE && mode == m) seed = System.currentTimeMillis(); mode = m },
                    label = { Text(m.label) },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = Color.Black.copy(alpha = 0.35f), labelColor = Color.White,
                        selectedContainerColor = Color.White, selectedLabelColor = Color.Black,
                    ),
                    border = null,
                )
            }
        }
    }, emptyText = when (mode) {
        FeedMode.FAVORITES -> "No favorites yet. Tap the heart on a reel you love."
        FeedMode.FORGOTTEN -> "No forgotten gems. Reels saved over 30 days ago that you haven't watched since show up here."
        else -> "Your vault is empty. In Instagram, tap Share on a reel and pick ReelVault."
    })
}

/** A pushed feed for any list: a creator, tag, collection, search… */
@Composable
fun PlayerScreen(nav: Nav, query: ReelQuery, startId: String?) {
    FeedPager(nav, query, startId, key = "player", topBar = {
        IconButton({ nav.controller.popBackStack() }, Modifier.padding(start = 4.dp)) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White)
        }
    }, emptyText = "No reels match.")
}

@OptIn(UnstableApi::class)
@Composable
private fun FeedPager(
    nav: Nav, query: ReelQuery, startId: String?, key: String,
    topBar: @Composable () -> Unit, emptyText: String,
) {
    val app = appContext()
    val context = LocalContext.current
    val vm: FeedViewModel = viewModel(key = key + QueryCodec.encode(query)) { FeedViewModel(app, query) }
    val items = vm.items.collectAsState().value
    val settings by app.prefs.settings.collectAsState(null)

    if (items == null) { Box(Modifier.fillMaxSize().background(Color.Black)); return }
    if (items.isEmpty()) {
        Box(Modifier.fillMaxSize().background(Palette.bg)) {
            EmptyState(Icons.Filled.VideoLibrary, "Nothing to play", emptyText, Modifier.align(Alignment.Center))
            Box(Modifier.statusBarsPadding().padding(top = 8.dp)) { topBar() }
        }
        return
    }

    val initial = remember(key) { startId?.let { id -> items.indexOfFirst { it.reel.id == id } }?.coerceAtLeast(0) ?: 0 }
    val pager = rememberPagerState(initialPage = initial) { items.size }
    val player = remember {
        ExoPlayer.Builder(context).build().apply { repeatMode = Player.REPEAT_MODE_ONE }
    }
    var muted by remember { mutableStateOf<Boolean?>(null) }
    var paused by remember { mutableStateOf(false) }
    LaunchedEffect(settings) { if (muted == null && settings != null) muted = settings!!.startMuted }
    LaunchedEffect(muted) { player.volume = if (muted == true) 0f else 1f }

    // Pause when the app goes to the background; release when the feed leaves.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_PAUSE) player.pause()
            if (e == Lifecycle.Event.ON_RESUME && !paused && settings?.autoplay != false) player.play()
        }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs); player.release() }
    }

    val current = items.getOrNull(pager.currentPage)
    val currentPath = current?.reel?.takeIf { it.videoStatus == VideoStatus.AVAILABLE }?.videoPath
    LaunchedEffect(current?.reel?.id, currentPath) {
        paused = false
        val file = app.storage.file(currentPath)
        if (file != null && file.exists()) {
            player.setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
            player.prepare()
            // A download finishing while the app is in the background changes the
            // current reel's file; that must not start sound behind another app.
            player.playWhenReady = settings?.autoplay != false && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        } else {
            player.stop(); player.clearMediaItems()
        }
        // Count a view once the reel has had the screen for two seconds.
        current?.reel?.id?.let { id -> delay(2_000); vm.viewed(id) }
    }

    var notesFor by remember { mutableStateOf<ReelItem?>(null) }
    var collectionsFor by remember { mutableStateOf<String?>(null) }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        VerticalPager(pager, Modifier.fillMaxSize(), key = { items[it].reel.id }, beyondViewportPageCount = 1) { page ->
            val item = items[page]
            ReelPage(
                item = item,
                player = if (page == pager.currentPage) player else null,
                paused = paused && page == pager.currentPage,
                muted = muted == true,
                onTogglePause = {
                    if (player.isPlaying) { player.pause(); paused = true } else { player.play(); paused = false }
                },
                onDoubleTap = { if (!item.reel.isFavorite) vm.favorite(item) },
                onFavorite = { vm.favorite(item) },
                onMute = { muted = muted != true },
                onNotes = { notesFor = item },
                onCollections = { collectionsFor = item.reel.id },
                onShare = { context.shareText(item.reel.normalizedUrl) },
                onOpenOriginal = { context.openUrl(item.reel.normalizedUrl) },
                onDetails = { nav.controller.openReel(item.reel.id) },
                onCreator = { item.reel.creatorId?.let { nav.controller.openCreator(it) } },
                onTag = { nav.controller.openList("#$it", ReelQuery(tag = it)) },
                onAudio = { id, title -> nav.controller.openList(title, ReelQuery(audioId = id)) },
                onRetry = { vm.retry(item.reel.id) },
            )
        }
        Box(Modifier.statusBarsPadding().padding(top = 8.dp)) { topBar() }
    }

    notesFor?.let { n -> NotesDialog(n.reel.notes, { notesFor = null }) { vm.notes(n.reel.id, it) } }
    collectionsFor?.let { CollectionsSheet(it) { collectionsFor = null } }
}

@OptIn(UnstableApi::class)
@Composable
private fun ReelPage(
    item: ReelItem, player: ExoPlayer?, paused: Boolean, muted: Boolean,
    onTogglePause: () -> Unit, onDoubleTap: () -> Unit, onFavorite: () -> Unit, onMute: () -> Unit,
    onNotes: () -> Unit, onCollections: () -> Unit, onShare: () -> Unit, onOpenOriginal: () -> Unit,
    onDetails: () -> Unit, onCreator: () -> Unit, onTag: (String) -> Unit,
    onAudio: (String, String) -> Unit, onRetry: () -> Unit,
) {
    val r = item.reel
    val available = r.videoStatus == VideoStatus.AVAILABLE
    var heartBurst by remember { mutableStateOf(0) }
    Box(
        Modifier.fillMaxSize().pointerInput(r.id, available) {
            detectTapGestures(
                onTap = { if (available) onTogglePause() },
                onDoubleTap = { onDoubleTap(); heartBurst++ },
            )
        }
    ) {
        // Thumbnail first, so a page never flashes black before the video's first frame.
        LocalImage(r.thumbnailPath, Modifier.fillMaxSize().then(if (available) Modifier else Modifier.blur(18.dp)))
        if (available && player != null) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                        setKeepContentOnPlayerReset(true)
                    }
                },
                update = { it.player = player },
                onRelease = { it.player = null },
                modifier = Modifier.fillMaxSize(),
            )
        }
        if (!available) UnavailableCard(r.videoStatus, r.lastError, onOpenOriginal, onRetry, Modifier.align(Alignment.Center))

        AnimatedVisibility(paused, Modifier.align(Alignment.Center), enter = fadeIn(), exit = fadeOut()) {
            Icon(Icons.Filled.PlayArrow, "Paused", tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(84.dp))
        }
        HeartBurst(heartBurst, Modifier.align(Alignment.Center))

        // Bottom scrim + text.
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(300.dp).background(
            Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.8f)))))
        Column(Modifier.align(Alignment.BottomStart).padding(start = 14.dp, end = 76.dp, bottom = 18.dp)) {
            Row(Modifier.clickable(onClick = onCreator), verticalAlignment = Alignment.CenterVertically) {
                Avatar(item.avatarPath, 32)
                Spacer(Modifier.width(8.dp))
                Text(handle(item.username), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Spacer(Modifier.width(8.dp))
                Text("· ${r.category}", color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp)
            }
            Spacer(Modifier.height(8.dp))
            CaptionText(r.caption, onTag)
            r.notes?.let {
                Spacer(Modifier.height(6.dp))
                Text("📝 $it", color = Palette.warning, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (r.audioTitle != null) {
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.12f))
                        .clickable(enabled = r.audioId != null) { onAudio(r.audioId!!, r.audioTitle) }
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.MusicNote, null, tint = Color.White, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(listOfNotNull(r.audioTitle, r.audioArtist).joinToString(" · "), color = Color.White,
                        fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 240.dp))
                }
            }
        }

        // Right-hand actions.
        Column(
            Modifier.align(Alignment.BottomEnd).padding(end = 8.dp, bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            ActionButton(if (r.isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, "Favorite",
                tint = if (r.isFavorite) Palette.favorite else Color.White, onClick = onFavorite)
            ActionButton(Icons.Filled.EditNote, "Note", onClick = onNotes)
            ActionButton(Icons.Filled.Bookmarks, "Collect", onClick = onCollections)
            ActionButton(Icons.Filled.Share, "Share", onClick = onShare)
            ActionButton(Icons.AutoMirrored.Filled.OpenInNew, "Instagram", onClick = onOpenOriginal)
            ActionButton(Icons.Filled.Info, "Details", onClick = onDetails)
            if (available) ActionButton(if (muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                if (muted) "Muted" else "Sound", onClick = onMute)
        }

        if (player != null && available) PlaybackProgress(player, Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
private fun CaptionText(caption: String?, onTag: (String) -> Unit) {
    if (caption.isNullOrBlank()) return
    var expanded by remember { mutableStateOf(false) }
    val tags = remember(caption) { Hashtags.extract(caption) }
    val plain = remember(caption) { caption.replace(Regex("""#[\p{L}\p{M}\p{N}_]+"""), "").replace(Regex("""\s+"""), " ").trim() }
    Text(
        plain, color = Color.White, fontSize = 14.sp,
        maxLines = if (expanded) 12 else 2, overflow = TextOverflow.Ellipsis,
        modifier = Modifier.clickable { expanded = !expanded },
    )
    if (tags.isNotEmpty()) {
        Spacer(Modifier.height(6.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            tags.take(15).forEach { t ->
                Text("#$t", color = Color(0xFFC8C0FF), fontSize = 13.sp, fontWeight = FontWeight.Medium,
                    modifier = Modifier.clickable { onTag(t) })
            }
        }
    }
}

@Composable
private fun ActionButton(icon: ImageVector, label: String, tint: Color = Color.White, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable(onClick = onClick)) {
        Icon(icon, label, tint = tint, modifier = Modifier.size(30.dp))
        Text(label, color = Color.White, fontSize = 10.sp)
    }
}

@Composable
private fun HeartBurst(trigger: Int, modifier: Modifier) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(trigger) { if (trigger > 0) { visible = true; delay(650); visible = false } }
    AnimatedVisibility(visible, modifier, enter = scaleIn() + fadeIn(), exit = fadeOut() + scaleOut()) {
        Icon(Icons.Filled.Favorite, null, tint = Palette.favorite, modifier = Modifier.size(110.dp))
    }
}

@Composable
private fun PlaybackProgress(player: ExoPlayer, modifier: Modifier) {
    var progress by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(player) {
        while (true) {
            val d = player.duration
            progress = if (d > 0) (player.currentPosition.toFloat() / d).coerceIn(0f, 1f) else 0f
            delay(150)
        }
    }
    LinearProgressIndicator(
        progress = { progress }, modifier = modifier.fillMaxWidth().height(2.dp),
        color = Color.White, trackColor = Color.White.copy(alpha = 0.2f), drawStopIndicator = {},
    )
}

@Composable
private fun UnavailableCard(status: VideoStatus, error: String?, onOpen: () -> Unit, onRetry: () -> Unit, modifier: Modifier) {
    Column(
        modifier.padding(32.dp).clip(RoundedCornerShape(16.dp)).background(Color.Black.copy(alpha = 0.6f)).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(statusText(status), color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
        if (status == VideoStatus.UNAVAILABLE || status == VideoStatus.FAILED) {
            error?.let {
                Spacer(Modifier.height(6.dp))
                Text(it, color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onOpen, colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black)) {
                Text("Open in Instagram")
            }
            if (status == VideoStatus.UNAVAILABLE || status == VideoStatus.FAILED) {
                OutlinedButton(onRetry) {
                    Icon(Icons.Filled.Refresh, null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp)); Text("Retry", color = Color.White)
                }
            }
        }
    }
}
