package com.shrey.reelvault.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shrey.reelvault.ReelVaultApp
import com.shrey.reelvault.core.LinkParse
import com.shrey.reelvault.core.ReelLinkParser
import com.shrey.reelvault.data.MetaStatus
import com.shrey.reelvault.data.Reel
import com.shrey.reelvault.data.SaveResult
import com.shrey.reelvault.data.VideoStatus
import kotlinx.coroutines.launch

/** Parse → dedupe → create record → queue the fetch. Shared by the share sheet and "Add link". */
object ShareSaver {
    sealed interface Outcome {
        data class Saved(val reelId: String) : Outcome
        data class Duplicate(val reel: Reel) : Outcome
        data class Rejected(val message: String) : Outcome
    }

    suspend fun save(app: ReelVaultApp, sharedText: String?, note: String?): Outcome =
        when (val p = ReelLinkParser.parse(sharedText)) {
            LinkParse.NoLink -> Outcome.Rejected("No link found in what was shared.")
            is LinkParse.Unsupported -> Outcome.Rejected(p.reason)
            is LinkParse.Ok -> {
                val original = Regex("""https?://\S+""").find(sharedText.orEmpty())?.value ?: p.link.normalizedUrl
                when (val r = app.repository.saveShared(p.link, original, note)) {
                    is SaveResult.Saved -> { app.fetch(r.reelId); Outcome.Saved(r.reelId) }
                    is SaveResult.Duplicate -> {
                        // Re-try a reel that never finished, instead of leaving it half-saved.
                        if (r.reel.videoStatus != VideoStatus.AVAILABLE || r.reel.metaStatus != MetaStatus.COMPLETED) {
                            app.fetch(r.reel.id, replace = true)
                        }
                        Outcome.Duplicate(r.reel)
                    }
                }
            }
        }
}

/**
 * Target of Instagram's Share → ReelVault. Saves immediately, then shows a small
 * card over Instagram with live progress, an optional "why" note and collections.
 */
class ShareActivity : ComponentActivity() {
    // A second share while the card is still up arrives here, not in onCreate.
    private var shared by mutableStateOf<Pair<Int, String?>>(0 to null)

    private fun textOf(i: Intent?) = i?.takeIf { it.action == Intent.ACTION_SEND }?.let {
        it.getStringExtra(Intent.EXTRA_TEXT) ?: it.getStringExtra(Intent.EXTRA_SUBJECT)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Dark-first app: light bar icons even when the phone is in light mode.
        enableEdgeToEdge(
            statusBarStyle = androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        shared = 1 to textOf(intent)
        setContent {
            ReelVaultTheme {
                val (n, text) = shared
                androidx.compose.runtime.key(n) { ShareCard(text, onClose = { finish() }, onOpen = ::openInApp) }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        shared = (shared.first + 1) to textOf(intent)
    }

    private fun openInApp(reelId: String) {
        startActivity(Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(MainActivity.EXTRA_REEL_ID, reelId))
        finish()
    }
}

@Composable
private fun ShareCard(sharedText: String?, onClose: () -> Unit, onOpen: (String) -> Unit) {
    val app = appContext()
    var outcome by remember { mutableStateOf<ShareSaver.Outcome?>(null) }
    LaunchedEffect(Unit) { outcome = ShareSaver.save(app, sharedText, null) }

    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f))
            .clickable(remember { MutableInteractionSource() }, null, onClick = onClose),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(Palette.surface)
                .clickable(remember { MutableInteractionSource() }, null) {}
                .navigationBarsPadding().imePadding().padding(20.dp),
        ) { CompositionLocalProvider(LocalContentColor provides Palette.text) {
            when (val o = outcome) {
                null -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(22.dp)); Spacer(Modifier.width(12.dp)); Text("Saving…")
                }
                is ShareSaver.Outcome.Rejected -> {
                    Headline(Icons.Filled.ErrorOutline, Palette.error, "Can't save this")
                    Text(o.message, color = Palette.textDim, modifier = Modifier.padding(top = 6.dp))
                    Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.End) { Button(onClose) { Text("OK") } }
                }
                is ShareSaver.Outcome.Duplicate -> {
                    Headline(Icons.Filled.Info, Palette.accent, "Already in your vault")
                    Text("You saved this reel ${relativeTime(o.reel.savedAt)}." +
                        if (o.reel.videoStatus != VideoStatus.AVAILABLE) " Trying the download again." else "",
                        color = Palette.textDim, modifier = Modifier.padding(top = 6.dp))
                    Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                        TextButton(onClose) { Text("Close") }
                        Button({ onOpen(o.reel.id) }) { Text("Open it") }
                    }
                }
                is ShareSaver.Outcome.Saved -> SavedBody(o.reelId, onClose, onOpen) { note ->
                    // App scope: the card's own scope dies when the activity finishes.
                    if (note.isNotBlank()) app.appScope.launch { app.repository.setNotes(o.reelId, note) }
                }
            }
        } }
    }
}

@Composable
private fun SavedBody(reelId: String, onClose: () -> Unit, onOpen: (String) -> Unit, saveNote: (String) -> Unit) {
    val app = appContext()
    val scope = rememberCoroutineScope()
    val item by remember { app.repository.observeItem(reelId) }.collectAsState(null)
    val collections by app.repository.dao.observeCollections().collectAsState(emptyList())
    val memberOf by remember { app.repository.dao.observeReelCollectionIds(reelId) }.collectAsState(emptyList())
    var note by remember { mutableStateOf("") }
    val r = item?.reel

    Headline(Icons.Filled.CheckCircle, Palette.success, "Saved to ReelVault")
    Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        LocalImage(r?.thumbnailPath, Modifier.size(width = 44.dp, height = 66.dp).clip(RoundedCornerShape(6.dp)))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(if (item?.username != null) handle(item?.username) else "Reading reel details…", fontWeight = FontWeight.SemiBold)
            Text(r?.caption ?: r?.normalizedUrl.orEmpty(), color = Palette.textDim, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(2.dp))
            val busy = r == null || r.videoStatus == VideoStatus.PENDING || r.videoStatus == VideoStatus.PROCESSING
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (busy) { CircularProgressIndicator(Modifier.size(12.dp), strokeWidth = 2.dp); Spacer(Modifier.width(6.dp)) }
                Text(r?.let { statusText(it.videoStatus) } ?: "", fontSize = 12.sp,
                    color = if (r?.videoStatus == VideoStatus.AVAILABLE) Palette.success else Palette.textDim)
            }
        }
    }
    OutlinedTextField(note, { note = it }, Modifier.fillMaxWidth().padding(top = 14.dp),
        placeholder = { Text("Why did you save this? (optional)") }, maxLines = 3)
    if (collections.isNotEmpty()) {
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            collections.forEach { c ->
                val on = c.id in memberOf
                FilterChip(on, { scope.launch { app.repository.setInCollection(c.id, reelId, !on) } }, label = { Text(c.name) })
            }
        }
    }
    Text("Downloads keep going after you close this.", color = Palette.textDim, fontSize = 11.sp, modifier = Modifier.padding(top = 10.dp))
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
        TextButton({ saveNote(note); onOpen(reelId) }) { Text("Open in app") }
        Button({ saveNote(note); onClose() }) { Text("Done") }
    }
}

@Composable
private fun Headline(icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(26.dp))
        Spacer(Modifier.width(10.dp))
        Text(text, fontWeight = FontWeight.Bold, fontSize = 18.sp)
    }
}
