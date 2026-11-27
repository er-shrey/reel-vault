package com.shrey.reelvault.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shrey.reelvault.core.Categories
import com.shrey.reelvault.data.ReelQuery
import com.shrey.reelvault.data.TagType
import com.shrey.reelvault.data.VideoStatus
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ReelDetailScreen(nav: Nav, id: String) {
    val app = appContext()
    val repo = app.repository
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val item by remember(id) { repo.observeItem(id) }.collectAsState(null)
    val tags by remember(id) { repo.dao.observeReelTags(id) }.collectAsState(emptyList())
    val collectionIds by remember(id) { repo.dao.observeReelCollectionIds(id) }.collectAsState(emptyList())
    val collections by repo.dao.observeCollections().collectAsState(emptyList())
    var editingNotes by remember { mutableStateOf(false) }
    var addingTag by remember { mutableStateOf(false) }
    var pickingCollections by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var categoryOpen by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }

    val it = item ?: return
    val r = it.reel
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Reel details") },
                navigationIcon = { IconButton({ nav.controller.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = {
                    IconButton({ scope.launch { repo.setFavorite(id, !r.isFavorite) } }) {
                        Icon(if (r.isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, "Favorite",
                            tint = if (r.isFavorite) Palette.favorite else Palette.text)
                    }
                    Box {
                        IconButton({ menuOpen = true }) { Icon(Icons.Filled.MoreVert, "More") }
                        DropdownMenu(menuOpen, { menuOpen = false }) {
                            DropdownMenuItem(text = { Text("Fetch again") }, leadingIcon = { Icon(Icons.Filled.Refresh, null) },
                                onClick = { menuOpen = false; app.fetch(id, replace = true); ctx.toast("Fetching again…") })
                            if (r.videoStatus == VideoStatus.AVAILABLE) DropdownMenuItem(text = { Text("Remove video, keep details") },
                                leadingIcon = { Icon(Icons.Filled.Delete, null) },
                                onClick = { menuOpen = false; scope.launch { repo.deleteVideo(id) } })
                            DropdownMenuItem(text = { Text("Delete reel") }, leadingIcon = { Icon(Icons.Filled.Delete, null, tint = Palette.error) },
                                onClick = { menuOpen = false; confirmDelete = true })
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Palette.bg),
            )
        },
        containerColor = Palette.bg,
    ) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp)) {
            Row {
                Box(Modifier.width(120.dp).height(200.dp).clip(RoundedCornerShape(10.dp)).clickable {
                    nav.controller.openPlayer(ReelQuery(), id)
                }) {
                    LocalImage(r.thumbnailPath, Modifier.fillMaxWidth().height(200.dp))
                    Icon(Icons.Filled.PlayArrow, "Play", tint = androidx.compose.ui.graphics.Color.White,
                        modifier = Modifier.align(Alignment.Center).size(44.dp))
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Row(Modifier.clickable { r.creatorId?.let { nav.controller.openCreator(it) } }, verticalAlignment = Alignment.CenterVertically) {
                        Avatar(it.avatarPath, 36); Spacer(Modifier.width(8.dp))
                        Text(handle(it.username), fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(10.dp))
                    Meta("Saved", DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(r.savedAt)))
                    r.postedAt?.let { p -> Meta("Posted", DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(p))) }
                    formatDuration(r.durationMs)?.let { d -> Meta("Length", d) }
                    Meta("Video", statusText(r.videoStatus) + if (r.videoBytes > 0) " · ${formatBytes(r.videoBytes)}" else "")
                    Meta("Views", "${r.viewCount} here · last ${relativeTime(r.lastViewedAt)}")
                }
            }
            if (r.videoStatus != VideoStatus.AVAILABLE && r.lastError != null) {
                Spacer(Modifier.height(10.dp))
                Text(r.lastError, color = Palette.warning, fontSize = 13.sp)
            }
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton({ ctx.openUrl(r.normalizedUrl) }) { Icon(Icons.AutoMirrored.Filled.OpenInNew, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Instagram") }
                OutlinedButton({ ctx.shareText(r.normalizedUrl) }) { Icon(Icons.Filled.Share, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Share link") }
                IconButton({ clipboard.setText(AnnotatedString(r.normalizedUrl)); ctx.toast("Link copied") }) { Icon(Icons.Filled.ContentCopy, "Copy link") }
            }

            Section("Caption")
            SelectionContainer { Text(r.caption ?: "No caption", color = if (r.caption == null) Palette.textDim else Palette.text, fontSize = 14.sp) }

            if (r.audioTitle != null) {
                Section("Audio")
                Row(Modifier.clickable(enabled = r.audioId != null) { nav.controller.openList(r.audioTitle, ReelQuery(audioId = r.audioId)) },
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.MusicNote, null, tint = Palette.accent, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(listOfNotNull(r.audioTitle, r.audioArtist).joinToString(" · "))
                }
            }

            Section("Category")
            Box {
                AssistChip({ categoryOpen = true }, label = { Text(r.category + if (r.categoryManual) " (set by you)" else " (auto)") })
                DropdownMenu(categoryOpen, { categoryOpen = false }) {
                    if (r.categoryManual) DropdownMenuItem(text = { Text("Back to automatic") },
                        onClick = { categoryOpen = false; scope.launch { repo.resetCategory(id) } })
                    Categories.all.forEach { c ->
                        DropdownMenuItem(text = { Text(c) }, onClick = { categoryOpen = false; scope.launch { repo.setCategory(id, c) } })
                    }
                }
            }

            Section("Tags")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                tags.forEach { t ->
                    val label = if (t.type == TagType.HASHTAG) "#${t.name}" else t.name
                    if (t.type == TagType.CUSTOM) {
                        InputChip(selected = true, onClick = { nav.controller.openList(label, ReelQuery(tag = t.name)) }, label = { Text(label) },
                            trailingIcon = { Icon(Icons.Filled.Close, "Remove", Modifier.size(16.dp).clickable { scope.launch { repo.removeTag(id, t) } }) })
                    } else {
                        AssistChip({ nav.controller.openList(label, ReelQuery(tag = t.name)) }, label = { Text(label) })
                    }
                }
                AssistChip({ addingTag = true }, label = { Text("Add tag") }, leadingIcon = { Icon(Icons.Filled.Add, null, Modifier.size(16.dp)) })
            }

            Section("Collections")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                collections.filter { c -> c.id in collectionIds }.forEach { c ->
                    AssistChip({ nav.controller.openCollection(c.id) }, label = { Text(c.name) })
                }
                AssistChip({ pickingCollections = true }, label = { Text("Edit") }, leadingIcon = { Icon(Icons.Filled.Bookmarks, null, Modifier.size(16.dp)) })
            }

            Section("My notes")
            Text(r.notes ?: "Add why you saved it. Notes are searchable.", color = if (r.notes == null) Palette.textDim else Palette.text,
                modifier = Modifier.fillMaxWidth().clickable { editingNotes = true }.padding(vertical = 4.dp))
            TextButton({ editingNotes = true }) { Icon(Icons.Filled.EditNote, null); Spacer(Modifier.width(4.dp)); Text(if (r.notes == null) "Add note" else "Edit note") }

            Section("Link")
            SelectionContainer { Text(r.normalizedUrl, color = Palette.textDim, fontSize = 13.sp) }
            Spacer(Modifier.height(40.dp))
        }
    }

    if (editingNotes) NotesDialog(r.notes, { editingNotes = false }) { n -> scope.launch { repo.setNotes(id, n) } }
    if (addingTag) TextInputDialog("Add tag", "Tag", confirm = "Add", onDismiss = { addingTag = false }) { t -> scope.launch { repo.addCustomTag(id, t) } }
    if (pickingCollections) CollectionsSheet(id) { pickingCollections = false }
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Delete this reel?") },
        text = { Text("Removes the video, details, notes and tags from ReelVault. The reel on Instagram isn't affected.") },
        confirmButton = { TextButton({ confirmDelete = false; nav.controller.popBackStack(); scope.launch { repo.deleteReel(id) } }) { Text("Delete", color = Palette.error) } },
        dismissButton = { TextButton({ confirmDelete = false }) { Text("Cancel") } },
    )
}

@Composable
private fun Meta(label: String, value: String) {
    Row(Modifier.padding(vertical = 2.dp)) {
        Text(label, color = Palette.textDim, fontSize = 12.sp, modifier = Modifier.width(56.dp))
        Text(value, fontSize = 12.sp)
    }
}

@Composable
private fun Section(title: String) {
    Spacer(Modifier.height(18.dp))
    HorizontalDivider(color = Palette.border)
    Spacer(Modifier.height(12.dp))
    Text(title, fontWeight = FontWeight.SemiBold, color = Palette.textDim, fontSize = 13.sp)
    Spacer(Modifier.height(6.dp))
}
