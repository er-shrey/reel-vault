package com.shrey.reelvault.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shrey.reelvault.data.Availability
import com.shrey.reelvault.data.ReelItem
import com.shrey.reelvault.data.ReelQuery
import com.shrey.reelvault.data.Sort
import com.shrey.reelvault.data.TagType

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun InsightsTab(nav: Nav) {
    val app = appContext()
    val dao = app.repository.dao
    val total by dao.observeReelCount().collectAsState(0)
    val downloaded by dao.observeDownloadedCount().collectAsState(0)
    val creators by dao.observeCreatorCount().collectAsState(0)
    val hashtags by dao.observeHashtagCount().collectAsState(0)
    val collections by dao.observeCollectionCount().collectAsState(0)
    val bytes by dao.observeVideoBytes().collectAsState(0L)
    val categories by dao.observeCategoryCounts().collectAsState(emptyList())
    val topTags by remember { dao.observeTopTags(TagType.HASHTAG, 24) }.collectAsState(emptyList())
    val myTags by remember { dao.observeTopTags(TagType.CUSTOM, 24) }.collectAsState(emptyList())
    val topCreators by remember { dao.observeCreatorStats("") }.collectAsState(emptyList())
    val audio by dao.observeSharedAudio().collectAsState(emptyList())
    val recent by remember { app.repository.observe(ReelQuery(sort = Sort.NEWEST)) }.collectAsState(emptyList())
    val watched by remember { app.repository.observe(ReelQuery(sort = Sort.MOST_VIEWED)) }.collectAsState(emptyList())
    val forgotten by remember { app.repository.observe(ReelQuery(forgotten = true, sort = Sort.OLDEST)) }.collectAsState(emptyList())

    Scaffold(
        topBar = { TopAppBar(title = { Text("Insights", fontWeight = FontWeight.Bold) }, colors = TopAppBarDefaults.topAppBarColors(containerColor = Palette.bg)) },
        containerColor = Palette.bg,
    ) { pad ->
        if (total == 0) {
            EmptyState(Icons.Filled.Insights, "No insights yet", "Save a few reels and this fills up with your top creators, hashtags and topics.",
                Modifier.padding(pad))
            return@Scaffold
        }
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(bottom = 96.dp)) {
            item {
                FlowRow(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp), maxItemsInEachRow = 3) {
                    Stat("Reels", "$total", Modifier.weight(1f)) { nav.controller.openList("All reels", ReelQuery()) }
                    Stat("Creators", "$creators", Modifier.weight(1f)) { nav.controller.navigate(Routes.CREATORS) }
                    Stat("On phone", "$downloaded", Modifier.weight(1f)) { nav.controller.openList("Saved on phone", ReelQuery(availability = Availability.DOWNLOADED)) }
                    Stat("Link only", "${total - downloaded}", Modifier.weight(1f)) { nav.controller.openList("Link only", ReelQuery(availability = Availability.NOT_DOWNLOADED)) }
                    Stat("Hashtags", "$hashtags", Modifier.weight(1f)) {}
                    Stat("Storage", formatBytes(bytes), Modifier.weight(1f)) { nav.controller.navigate(Routes.SETTINGS) }
                }
            }
            item {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton({
                        nav.controller.openPlayer(ReelQuery(sort = Sort.SHUFFLE, shuffleSeed = System.currentTimeMillis()), null)
                    }, Modifier.weight(1f)) { Icon(Icons.Filled.Shuffle, null); Spacer(Modifier.width(6.dp)); Text("Surprise me") }
                    FilledTonalButton({ nav.controller.openPlayer(ReelQuery(forgotten = true, sort = Sort.OLDEST), null) },
                        Modifier.weight(1f), enabled = forgotten.isNotEmpty()) {
                        Icon(Icons.Filled.AutoAwesome, null); Spacer(Modifier.width(6.dp)); Text("Forgotten gems")
                    }
                }
            }
            item {
                SectionTitle("Top categories")
                val max = categories.maxOfOrNull { it.count } ?: 1
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    categories.take(8).forEach { c ->
                        Row(Modifier.fillMaxWidth().clickable { nav.controller.openList(c.name, ReelQuery(category = c.name)) }
                            .padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(c.name, fontSize = 13.sp, modifier = Modifier.width(130.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Box(Modifier.weight(1f).height(10.dp).clip(RoundedCornerShape(5.dp)).background(Palette.card)) {
                                Box(Modifier.fillMaxWidth(c.count / max.toFloat()).fillMaxHeight().clip(RoundedCornerShape(5.dp)).background(Palette.accent))
                            }
                            Text("${c.count}", fontSize = 13.sp, color = Palette.textDim, modifier = Modifier.padding(start = 8.dp).width(28.dp))
                        }
                    }
                }
            }
            if (topCreators.isNotEmpty()) item {
                SectionTitle("Top creators")
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    topCreators.take(12).forEach { s ->
                        Column(Modifier.width(72.dp).clickable { nav.controller.openCreator(s.creator.id) }, horizontalAlignment = Alignment.CenterHorizontally) {
                            Avatar(s.creator.profileImagePath, 60)
                            Text(s.creator.username ?: "?", fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${s.reelCount}", fontSize = 11.sp, color = Palette.accent, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            if (topTags.isNotEmpty()) item {
                SectionTitle("Top hashtags")
                FlowRow(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    topTags.forEach { t -> AssistChip({ nav.controller.openList("#${t.name}", ReelQuery(tag = t.name)) }, label = { Text("#${t.name}  ${t.count}") }) }
                }
            }
            if (myTags.isNotEmpty()) item {
                SectionTitle("My tags")
                FlowRow(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    myTags.forEach { t -> AssistChip({ nav.controller.openList(t.name, ReelQuery(tag = t.name)) }, label = { Text("${t.name}  ${t.count}") }) }
                }
            }
            if (audio.isNotEmpty()) item {
                SectionTitle("Same audio, many reels")
                Column(Modifier.padding(horizontal = 16.dp)) {
                    audio.forEach { a ->
                        val title = a.title ?: "Audio"
                        Row(Modifier.fillMaxWidth().clickable { nav.controller.openList(title, ReelQuery(audioId = a.audioId)) }.padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.MusicNote, null, tint = Palette.accent, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(10.dp))
                            Text(listOfNotNull(title, a.artist).joinToString(" · "), Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(reelCount(a.count), color = Palette.textDim, fontSize = 12.sp)
                        }
                    }
                }
            }
            item { ReelStrip("Recently saved", recent.take(15), nav, ReelQuery(sort = Sort.NEWEST)) }
            val seen = watched.filter { it.reel.viewCount > 0 }
            if (seen.isNotEmpty()) item { ReelStrip("Most watched", seen.take(15), nav, ReelQuery(sort = Sort.MOST_VIEWED)) }
            if (forgotten.isNotEmpty()) item { ReelStrip("Forgotten gems", forgotten.take(15), nav, ReelQuery(forgotten = true, sort = Sort.OLDEST)) }
            item {
                Text("$collections collections · everything is stored only on this phone",
                    color = Palette.textDim, fontSize = 12.sp, modifier = Modifier.padding(16.dp))
            }
        }
    }
}

@Composable
private fun Stat(label: String, value: String, modifier: Modifier, onClick: () -> Unit) {
    CardBox(modifier.clickable(onClick = onClick)) {
        Column(Modifier.padding(12.dp)) {
            Text(value, fontWeight = FontWeight.Bold, fontSize = 20.sp, maxLines = 1)
            Text(label, color = Palette.textDim, fontSize = 12.sp)
        }
    }
}

@Composable
private fun ReelStrip(title: String, items: List<ReelItem>, nav: Nav, query: ReelQuery) {
    if (items.isEmpty()) return
    SectionTitle(title)
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items.forEach { item ->
            Box(Modifier.width(96.dp)) {
                ReelTile(item, { nav.controller.openPlayer(query, item.reel.id) }, { nav.controller.openReel(item.reel.id) })
            }
        }
    }
}
