package com.shrey.reelvault.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shrey.reelvault.data.Backup
import com.shrey.reelvault.data.Sort
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsTab(nav: Nav) {
    val app = appContext()
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val s by app.prefs.settings.collectAsState(null)
    var busy by remember { mutableStateOf<String?>(null) }
    var videoBytes by remember { mutableLongStateOf(0) }
    var otherBytes by remember { mutableLongStateOf(0) }
    var refresh by remember { mutableStateOf(0) }
    var confirmClear by remember { mutableStateOf(false) }
    var backupWithVideos by remember { mutableStateOf(false) }

    LaunchedEffect(refresh) {
        withContext(Dispatchers.IO) {
            videoBytes = app.storage.sizeOf("videos")
            otherBytes = app.storage.sizeOf("thumbnails") + app.storage.sizeOf("creators")
        }
    }

    fun run(label: String, block: suspend () -> Backup.Report) {
        busy = label
        scope.launch {
            val msg = runCatching { block() }.fold(
                { r -> "$label done: ${reelCount(r.reels)}" + if (r.files > 0) ", ${r.files} files" else "" },
                { e -> "$label failed: ${e.message}" })
            busy = null; refresh++
            ctx.toast(msg)
        }
    }

    val stamp = LocalDate.now().toString()
    val exportJson = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        uri?.let { run("Export") { app.backup.exportJson(ctx.contentResolver, it) } }
    }
    val exportCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri: Uri? ->
        uri?.let { run("Export") { app.backup.exportCsv(ctx.contentResolver, it) } }
    }
    val backup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri: Uri? ->
        uri?.let { run("Backup") { app.backup.backup(ctx.contentResolver, it, backupWithVideos) } }
    }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri?.let { run("Restore") { app.backup.restore(ctx.contentResolver, it) } }
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Settings", fontWeight = FontWeight.Bold) }, colors = TopAppBarDefaults.topAppBarColors(containerColor = Palette.bg)) },
        containerColor = Palette.bg,
    ) { pad ->
        val st = s ?: return@Scaffold
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(bottom = 96.dp)) {
            Header("Playback")
            Toggle("Autoplay", "Play reels as they come on screen", st.autoplay) { v -> scope.launch { app.prefs.setAutoplay(v) } }
            Toggle("Start muted", "Feed opens with the sound off", st.startMuted) { v -> scope.launch { app.prefs.setMuted(v) } }
            var sortOpen by remember { mutableStateOf(false) }
            Item("Feed order", st.feedSort.label) { sortOpen = true }
            if (sortOpen) AlertDialog(
                onDismissRequest = { sortOpen = false },
                title = { Text("Feed order") },
                text = {
                    Column {
                        Sort.entries.filter { it != Sort.SHUFFLE }.forEach { o ->
                            Text(o.label, Modifier.fillMaxWidth().clickable { scope.launch { app.prefs.setFeedSort(o) }; sortOpen = false }.padding(vertical = 12.dp),
                                fontWeight = if (o == st.feedSort) FontWeight.Bold else FontWeight.Normal)
                        }
                    }
                },
                confirmButton = {},
            )

            Header("Downloads")
            Toggle("Wi-Fi only", "Wait for Wi-Fi before fetching new reels", st.wifiOnly) { v -> scope.launch { app.prefs.setWifiOnly(v) } }
            Item("Retry failed downloads", "Fetch every reel that's missing its video or details") {
                scope.launch {
                    val ids = app.repository.dao.retryableIds()
                    ids.forEach { app.fetch(it, replace = true) }
                    ctx.toast(if (ids.isEmpty()) "Nothing to retry" else "Retrying ${ids.size} reels")
                }
            }

            Header("Storage")
            Item("Videos", formatBytes(videoBytes)) {}
            Item("Thumbnails & creator pictures", formatBytes(otherBytes)) {}
            Item("Free space on phone", formatBytes(app.storage.freeBytes())) {}
            Item("Clean up", "Remove files no reel uses any more") {
                scope.launch {
                    val n = withContext(Dispatchers.IO) {
                        val refs = buildSet {
                            app.repository.dao.allReels().forEach { r -> r.videoPath?.let(::add); r.thumbnailPath?.let(::add) }
                            app.repository.dao.allCreators().forEach { c -> c.profileImagePath?.let(::add) }
                        }
                        app.storage.deleteOrphans(refs)
                    }
                    refresh++; ctx.toast("Removed $n files")
                }
            }
            Item("Remove all videos", "Free space; keeps every reel's details and link", danger = true) { confirmClear = true }

            Header("Backup & export")
            Toggle("Include videos in backup", "Bigger file, but restores fully offline", backupWithVideos) { backupWithVideos = it }
            Item("Back up library", "Zip of everything, saved where you choose") { backup.launch("reelvault-backup-$stamp.zip") }
            Item("Restore from backup", "Merges a .zip or .json backup into this library") { restore.launch(arrayOf("application/zip", "application/json", "application/octet-stream")) }
            Item("Export as JSON", "All metadata, readable by other tools") { exportJson.launch("reelvault-$stamp.json") }
            Item("Export as CSV", "Open in a spreadsheet") { exportCsv.launch("reelvault-$stamp.csv") }

            Header("About")
            Item("ReelVault 0.1.0", "Your reels, saved on your phone. No account, no server, no tracking. " +
                "Reels are fetched the way a logged-out browser sees them; private reels keep their link and whatever details are public.") {}
        }
    }

    busy?.let {
        AlertDialog(onDismissRequest = {}, confirmButton = {}, title = { Text(it) }, text = {
            Row(verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(); Spacer(Modifier.width(16.dp)); Text("Working…") }
        })
    }
    if (confirmClear) AlertDialog(
        onDismissRequest = { confirmClear = false },
        title = { Text("Remove all videos?") },
        text = { Text("Every reel keeps its link, caption, tags and notes. You can fetch videos again later while they're still public.") },
        confirmButton = {
            TextButton({
                confirmClear = false
                scope.launch {
                    app.repository.dao.allReels().filter { it.videoPath != null }.forEach { app.repository.deleteVideo(it.id) }
                    refresh++; ctx.toast("Videos removed")
                }
            }) { Text("Remove", color = Palette.error) }
        },
        dismissButton = { TextButton({ confirmClear = false }) { Text("Cancel") } },
    )
}

@Composable
private fun Header(text: String) {
    HorizontalDivider(color = Palette.border, modifier = Modifier.padding(top = 8.dp))
    Text(text, color = Palette.accent, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, modifier = Modifier.padding(16.dp, 14.dp, 16.dp, 4.dp))
}

@Composable
private fun Item(title: String, subtitle: String, danger: Boolean = false, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(title, color = if (danger) Palette.error else Palette.text)
        Text(subtitle, color = Palette.textDim, fontSize = 13.sp)
    }
}

@Composable
private fun Toggle(title: String, subtitle: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!value) }.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title); Text(subtitle, color = Palette.textDim, fontSize = 13.sp)
        }
        Switch(value, onChange)
    }
}
