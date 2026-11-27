package com.shrey.reelvault.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddLink
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shrey.reelvault.core.Categories
import com.shrey.reelvault.data.Availability
import com.shrey.reelvault.data.ReelQuery
import com.shrey.reelvault.data.Sort
import kotlinx.coroutines.launch

@Composable
fun SearchField(value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value, onChange, modifier.fillMaxWidth(),
        placeholder = { Text(placeholder) }, singleLine = true,
        leadingIcon = { Icon(Icons.Filled.Search, null) },
        trailingIcon = { if (value.isNotEmpty()) IconButton({ onChange("") }) { Icon(Icons.Filled.Close, "Clear") } },
        shape = RoundedCornerShape(28.dp),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryTab(nav: Nav) {
    val app = appContext()
    val scope = rememberCoroutineScope()
    var tab by rememberSaveable { mutableStateOf(0) }
    var adding by remember { mutableStateOf(false) }
    Scaffold(
        topBar = {
            Column {
                TopAppBar(title = { Text("Library", fontWeight = FontWeight.Bold) },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Palette.bg))
                PrimaryTabRow(selectedTabIndex = tab, containerColor = Palette.bg) {
                    Tab(tab == 0, { tab = 0 }, text = { Text("All reels") })
                    Tab(tab == 1, { tab = 1 }, text = { Text("Collections") })
                }
            }
        },
        floatingActionButton = {
            FloatingActionButton({ adding = true }, containerColor = Palette.accent) { Icon(Icons.Filled.AddLink, "Add reel link") }
        },
        containerColor = Palette.bg,
    ) { pad ->
        Box(Modifier.padding(pad)) {
            if (tab == 0) AllReels(nav) else CollectionsList(nav)
        }
    }
    if (adding) {
        val ctx = LocalContext.current
        TextInputDialog("Add a reel", "Paste an Instagram reel link", confirm = "Save", onDismiss = { adding = false }) { text ->
            scope.launch {
                when (val r = ShareSaver.save(app, text, null)) {
                    is ShareSaver.Outcome.Saved -> ctx.toast("Saved. Fetching the reel…")
                    is ShareSaver.Outcome.Duplicate -> { ctx.toast("Already in your vault"); nav.controller.openReel(r.reel.id) }
                    is ShareSaver.Outcome.Rejected -> ctx.toast(r.message)
                }
            }
        }
    }
}

@Composable
private fun AllReels(nav: Nav) {
    val app = appContext()
    val scope = rememberCoroutineScope()
    val settings by app.prefs.settings.collectAsState(null)
    var search by rememberSaveable { mutableStateOf("") }
    var sort by rememberSaveable { mutableStateOf(Sort.NEWEST) }
    var favorites by rememberSaveable { mutableStateOf(false) }
    var availability by rememberSaveable { mutableStateOf(Availability.ANY) }
    var category by rememberSaveable { mutableStateOf<String?>(null) }
    val query = ReelQuery(search = search, sort = sort, favoritesOnly = favorites, availability = availability, category = category)
    val items by remember(query) { app.repository.observe(query) }.collectAsState(emptyList())
    val grid = settings?.libraryGrid ?: true

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            SearchField(search, { search = it }, "Search captions, creators, tags, notes", Modifier.weight(1f))
            var sortOpen by remember { mutableStateOf(false) }
            Box {
                IconButton({ sortOpen = true }) { Icon(Icons.AutoMirrored.Filled.Sort, "Sort") }
                DropdownMenu(sortOpen, { sortOpen = false }) {
                    Sort.entries.filter { it != Sort.SHUFFLE }.forEach { s ->
                        DropdownMenuItem(text = { Text(s.label) }, onClick = { sort = s; sortOpen = false },
                            trailingIcon = { if (s == sort) Icon(Icons.Filled.Check, null) })
                    }
                }
            }
            IconButton({ scope.launch { app.prefs.setGrid(!grid) } }) {
                Icon(if (grid) Icons.AutoMirrored.Filled.ViewList else Icons.Filled.GridView, "Toggle layout")
            }
        }
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(favorites, { favorites = !favorites }, label = { Text("Favorites") })
            FilterChip(availability == Availability.DOWNLOADED,
                { availability = if (availability == Availability.DOWNLOADED) Availability.ANY else Availability.DOWNLOADED },
                label = { Text("On phone") })
            FilterChip(availability == Availability.NOT_DOWNLOADED,
                { availability = if (availability == Availability.NOT_DOWNLOADED) Availability.ANY else Availability.NOT_DOWNLOADED },
                label = { Text("Link only") })
            var catOpen by remember { mutableStateOf(false) }
            Box {
                FilterChip(category != null, { catOpen = true }, label = { Text(category ?: "Category") })
                DropdownMenu(catOpen, { catOpen = false }) {
                    DropdownMenuItem(text = { Text("All categories") }, onClick = { category = null; catOpen = false })
                    Categories.all.forEach { c ->
                        DropdownMenuItem(text = { Text(c) }, onClick = { category = c; catOpen = false })
                    }
                }
            }
        }
        Text(reelCount(items.size), color = Palette.textDim, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
        ReelCollectionView(
            items, grid,
            onOpen = { i -> nav.controller.openPlayer(query, items[i].reel.id) },
            onDetails = { nav.controller.openReel(it.reel.id) },
        )
    }
}

@Composable
private fun CollectionsList(nav: Nav) {
    val app = appContext()
    val scope = rememberCoroutineScope()
    val custom by app.repository.dao.observeCollectionStats().collectAsState(emptyList())
    val categories by app.repository.dao.observeCategoryCounts().collectAsState(emptyList())
    var creating by remember { mutableStateOf(false) }
    LazyVerticalGrid(
        GridCells.Fixed(2), Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp, 8.dp, 12.dp, 96.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(span = { GridItemSpan(2) }) {
            SectionTitle("My collections", Modifier.padding(start = 0.dp)) {
                TextButton({ creating = true }) { Icon(Icons.Filled.Add, null); Spacer(Modifier.width(4.dp)); Text("New") }
            }
        }
        if (custom.isEmpty()) item(span = { GridItemSpan(2) }) {
            Text("Group reels your way: \"Home ideas\", \"Android UI\", \"Recipes to try\". Add reels from the feed or a reel's details.",
                color = Palette.textDim, fontSize = 13.sp, modifier = Modifier.padding(4.dp))
        }
        items(custom, key = { it.collection.id }) { c ->
            CollectionCard(c.collection.name, c.reelCount, c.coverThumb) { nav.controller.openCollection(c.collection.id) }
        }
        item(span = { GridItemSpan(2) }) { SectionTitle("Auto categories", Modifier.padding(top = 8.dp)) }
        items(categories, key = { "cat-" + it.name }) { c ->
            CollectionCard(c.name, c.count, null) { nav.controller.openList(c.name, ReelQuery(category = c.name)) }
        }
    }
    if (creating) {
        TextInputDialog("New collection", "Name", confirm = "Create", onDismiss = { creating = false }) { name ->
            scope.launch { app.repository.createCollection(name, null) }
        }
    }
}

@Composable
private fun CollectionCard(name: String, count: Int, cover: String?, onClick: () -> Unit) {
    CardBox(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Column {
            LocalImage(cover, Modifier.fillMaxWidth().aspectRatio(1.6f), fallback = Icons.Filled.Bookmarks)
            Column(Modifier.padding(10.dp)) {
                Text(name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(reelCount(count), color = Palette.textDim, fontSize = 12.sp)
            }
        }
    }
}

/** Any filtered set of reels: a tag, audio, category, dashboard drill-down. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReelListScreen(nav: Nav, title: String, query: ReelQuery) {
    val app = appContext()
    val items by remember(query) { app.repository.observe(query) }.collectAsState(emptyList())
    val settings by app.prefs.settings.collectAsState(null)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Column { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(reelCount(items.size), fontSize = 12.sp, color = Palette.textDim) } },
                navigationIcon = { IconButton({ nav.controller.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = {
                    if (items.isNotEmpty()) IconButton({ nav.controller.openPlayer(query, null) }) { Icon(Icons.Filled.PlayArrow, "Play all") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Palette.bg),
            )
        },
        containerColor = Palette.bg,
    ) { pad ->
        ReelCollectionView(items, settings?.libraryGrid ?: true,
            onOpen = { nav.controller.openPlayer(query, items[it].reel.id) },
            onDetails = { nav.controller.openReel(it.reel.id) },
            modifier = Modifier.padding(pad))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CollectionScreen(nav: Nav, id: String) {
    val app = appContext()
    val scope = rememberCoroutineScope()
    val collection by app.repository.dao.observeCollection(id).collectAsState(null)
    val query = ReelQuery(collectionId = id)
    val items by remember(id) { app.repository.observe(query) }.collectAsState(emptyList())
    val settings by app.prefs.settings.collectAsState(null)
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    val c = collection
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Column { Text(c?.name.orEmpty()); Text(reelCount(items.size), fontSize = 12.sp, color = Palette.textDim) } },
                navigationIcon = { IconButton({ nav.controller.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = {
                    if (items.isNotEmpty()) IconButton({ nav.controller.openPlayer(query, null) }) { Icon(Icons.Filled.PlayArrow, "Play all") }
                    IconButton({ renaming = true }) { Icon(Icons.Filled.Edit, "Rename") }
                    IconButton({ deleting = true }) { Icon(Icons.Filled.Delete, "Delete collection") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Palette.bg),
            )
        },
        containerColor = Palette.bg,
    ) { pad ->
        ReelCollectionView(items, settings?.libraryGrid ?: true,
            onOpen = { nav.controller.openPlayer(query, items[it].reel.id) },
            onDetails = { nav.controller.openReel(it.reel.id) },
            modifier = Modifier.padding(pad),
            empty = { EmptyState(Icons.Filled.Bookmarks, "Empty collection", "Use the Collect button on a reel to add it here.") })
    }
    if (renaming && c != null) {
        TextInputDialog("Rename collection", "Name", initial = c.name, onDismiss = { renaming = false }) { name ->
            scope.launch { app.repository.renameCollection(c, name, c.description) }
        }
    }
    if (deleting && c != null) {
        AlertDialog(
            onDismissRequest = { deleting = false },
            title = { Text("Delete \"${c.name}\"?") },
            text = { Text("The reels stay in your vault. Only the collection is removed.") },
            confirmButton = { TextButton({ deleting = false; nav.controller.popBackStack(); scope.launch { app.repository.deleteCollection(c.id) } }) { Text("Delete") } },
            dismissButton = { TextButton({ deleting = false }) { Text("Cancel") } },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreatorsTab(nav: Nav) {
    val app = appContext()
    var search by rememberSaveable { mutableStateOf("") }
    val creators by remember(search) { app.repository.dao.observeCreatorStats(search.trim().lowercase().removePrefix("@")) }
        .collectAsState(emptyList())
    Scaffold(
        topBar = { TopAppBar(title = { Text("Creators", fontWeight = FontWeight.Bold) }, colors = TopAppBarDefaults.topAppBarColors(containerColor = Palette.bg)) },
        containerColor = Palette.bg,
    ) { pad ->
        Column(Modifier.padding(pad)) {
            SearchField(search, { search = it }, "Search creators", Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
            if (creators.isEmpty()) {
                EmptyState(Icons.Filled.People, if (search.isBlank()) "No creators yet" else "No match",
                    "Creators appear here as you save their reels.")
            }
            LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
                items(creators, key = { it.creator.id }) { s ->
                    Row(
                        Modifier.fillMaxWidth().clickable { nav.controller.openCreator(s.creator.id) }.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Avatar(s.creator.profileImagePath, 48)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(handle(s.creator.username), fontWeight = FontWeight.SemiBold)
                            Text(listOfNotNull(s.creator.fullName, "saved ${relativeTime(s.latestSavedAt)}").joinToString(" · "),
                                color = Palette.textDim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        LocalImage(s.latestThumb, Modifier.size(width = 36.dp, height = 54.dp).clip(RoundedCornerShape(4.dp)))
                        Spacer(Modifier.width(10.dp))
                        Text("${s.reelCount}", fontWeight = FontWeight.Bold, color = Palette.accent, fontSize = 16.sp)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreatorScreen(nav: Nav, id: String) {
    val app = appContext()
    val ctx = LocalContext.current
    val creator by app.repository.dao.observeCreator(id).collectAsState(null)
    var sort by rememberSaveable { mutableStateOf(Sort.NEWEST) }
    val query = ReelQuery(creatorId = id, sort = sort)
    val items by remember(query) { app.repository.observe(query) }.collectAsState(emptyList())
    val tags by remember(id) { app.repository.dao.observeCreatorTags(id) }.collectAsState(emptyList())
    val settings by app.prefs.settings.collectAsState(null)
    val c = creator
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(handle(c?.username)) },
                navigationIcon = { IconButton({ nav.controller.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Palette.bg),
            )
        },
        containerColor = Palette.bg,
    ) { pad ->
        ReelCollectionView(
            items, settings?.libraryGrid ?: true,
            onOpen = { nav.controller.openPlayer(query, items[it].reel.id) },
            onDetails = { nav.controller.openReel(it.reel.id) },
            modifier = Modifier.padding(pad),
            header = {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column(Modifier.padding(horizontal = 8.dp, vertical = 8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Avatar(c?.profileImagePath, 72)
                            Spacer(Modifier.width(16.dp))
                            Column(Modifier.weight(1f)) {
                                c?.fullName?.let { Text(it, fontWeight = FontWeight.Bold, fontSize = 17.sp) }
                                Text("${reelCount(items.size)} saved", color = Palette.textDim, fontSize = 13.sp)
                                c?.let { Text("First saved ${relativeTime(it.firstSavedAt)}", color = Palette.textDim, fontSize = 12.sp) }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button({ nav.controller.openPlayer(query, null) }, enabled = items.isNotEmpty()) {
                                Icon(Icons.Filled.PlayArrow, null); Spacer(Modifier.width(4.dp)); Text("Play all")
                            }
                            TextButton({ c?.profileUrl?.let { ctx.openUrl(it) } }) { Text("Open on Instagram") }
                            TextButton({ sort = if (sort == Sort.NEWEST) Sort.OLDEST else Sort.NEWEST }) {
                                Text(if (sort == Sort.NEWEST) "Newest first" else "Oldest first")
                            }
                        }
                        if (tags.isNotEmpty()) {
                            Spacer(Modifier.height(4.dp))
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                tags.forEach { t ->
                                    FilterChip(false, { nav.controller.openList("#${t.name}", ReelQuery(tag = t.name)) },
                                        label = { Text("#${t.name} · ${t.count}") })
                                }
                            }
                        }
                    }
                }
            },
        )
    }
}
