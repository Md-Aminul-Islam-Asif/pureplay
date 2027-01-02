package com.pureplay.app

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import coil.compose.AsyncImage
import com.pureplay.engine.*
import com.pureplay.player.*
import kotlinx.coroutines.*

import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.ui.graphics.Brush

@Composable
fun Browse(lib: Library, selection: Selection, listState: LazyListState, change: (Selection) -> Unit, settings: () -> Unit, add: () -> Unit) {
    val (section,music,category,query,parent) = selection
    val catalog = lib.catalog
    var retry by remember { mutableIntStateOf(0) }
    val accountOnly = section in listOf("Likes","Playlists","Subscriptions")
    val unlocked = !accountOnly || catalog.connected || section == "Subscriptions"
    var remote by remember(selection,catalog) { mutableStateOf(listOf<Entry>()) }
    val feed = if (section == "Subscriptions") (lib.followed + remote).distinctBy { it.id } else remote
    var loading by remember(selection,catalog) { mutableStateOf(true) }
    var issue by remember(selection,catalog) { mutableStateOf<String?>(null) }
    var loadingMore by remember(selection,catalog) { mutableStateOf(false) }
    var hasMore by remember(selection,catalog) { mutableStateOf(false) }
    var pageFailed by remember(selection,catalog) { mutableStateOf(false) }
    fun requestMore() {
        if (hasMore && !loadingMore && !pageFailed) loadingMore = true
    }
    LaunchedEffect(selection,catalog,loadingMore) {
        if (loadingMore) {
            try {
                remote = catalog.more(selection)
                hasMore = catalog.hasMore(selection)
            } catch (e: Exception) {
                ensureActive()
                pageFailed = true
            } finally { loadingMore = false }
        }
    }
    LaunchedEffect(selection,retry,catalog) {
        if (unlocked && section !in listOf("You","Explore")) {
            loading = true
            issue = null
            try {
                remote = if (section == "Subscriptions" && !catalog.connected) emptyList() else catalog.browse(selection)
                hasMore = catalog.hasMore(selection)
            }
            catch (e: Exception) { ensureActive(); issue = e.message ?: "Couldn’t connect" }
            finally { loading = false }
        }
    }
    fun play(item: Entry) {
        if (item.playable) lib.open(item,feed)
        else change(Selection("Home",music,parent = item))
    }
    when {
        section == "You" -> DeviceLibrary(lib,change,settings,add)
        section == "Explore" -> Explore(lib,change,add)
        !unlocked -> Empty(Icons.Rounded.AccountCircle,"Your $section","Connect your YouTube account to see this list.","Open settings",settings)
        loading && feed.isEmpty() -> Box(Modifier.fillMaxSize(),contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        section == "Shorts" && feed.isNotEmpty() -> {
            val pager = rememberPagerState { feed.size }
            LaunchedEffect(pager.settledPage,feed.size,hasMore) {
                if (pager.settledPage >= feed.size - 3) requestMore()
            }
            VerticalPager(pager,key = { feed[it].id }) { i ->
                val item = feed[i]
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    if (pager.settledPage == i) {
                        LaunchedEffect(item.id,lib.player) {
                            if (lib.player != null && lib.current?.id != item.id) {
                                lib.open(item,feed,expand = false,asMusic = false)
                            }
                        }
                        Column {
                            Box(Modifier.weight(1f).fillMaxWidth()) { StreamSurface(lib,item) }
                            if (pageFailed) TextButton({ pageFailed = false; requestMore() }) { Text("Retry loading Shorts") }
                            Row(Modifier.padding(14.dp),verticalAlignment = Alignment.CenterVertically) {
                                Text(item.title,Modifier.weight(1f),color = Color.White,maxLines = 2,overflow = TextOverflow.Ellipsis)
                                IconButton({ lib.favorite(item) }) { Icon(if(lib.saved.any { it.id == item.id }) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,"Save",tint = Color.White) }
                                IconButton({ lib.expanded = true },enabled = lib.current?.id == item.id) {
                                    Icon(Icons.Rounded.OpenInFull,"Details",tint = Color.White)
                                }
                            }
                        }
                    } else Cover(item,Modifier.fillMaxSize())
                }
            }
        }
        else -> key(selection) {
            val isHome = section == "Home" && query.isEmpty() && parent == null
            val picks = remember(feed,lib.history,lib.saved,lib.filters) {
                if (isHome && !music) recommendations(feed,if ("incognito" in lib.filters) emptyList() else lib.history,lib.saved)
                else emptyList()
            }
            val visible = remember(feed,picks) { feed.filterNot { it in picks } }
            val nearEnd by remember(listState) { derivedStateOf {
                val layout = listState.layoutInfo
                val last = layout.visibleItemsInfo.lastOrNull()?.index ?: -1
                last >= 0 && last >= layout.totalItemsCount - 5
            } }
            LaunchedEffect(nearEnd,feed.size,hasMore) {
                if (nearEnd) requestMore()
            }
            LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(bottom = 14.dp)) {
                if (section == "Home" && parent == null && query.isEmpty()) {
                    item {
                        val categories = if (music) listOf("All","New releases","Charts","Chill","Workout","Focus","Indie","Jazz")
                            else YouTube.categories.keys.toList() + listOf("Live","News","Technology","Travel","Learning")
                        Options(categories,category) { choice ->
                            when {
                                music -> change(selection.copy(category = choice))
                                choice == "Live" -> change(selection.copy(query = "live",filter = SearchFilter.LIVE))
                                choice != "All" && (!catalog.configured || choice !in YouTube.categories) ->
                                    change(selection.copy(query = choice))
                                else -> change(selection.copy(category = choice))
                            }
                        }
                    }
                    if (picks.isNotEmpty()) item {
                        Heading("Recommended for you")
                        Shelf(picks) { lib.open(it,feed) }
                    }
                    val recent = lib.history.filter { if(music) it.kind == "audio" || it.musicTrack else it.kind != "audio" && !it.musicTrack }
                    if (recent.isNotEmpty()) item {
                        Heading(if (music) "Listen again" else "Recently played")
                        Shelf(recent.take(10)) { lib.open(it,recent) }
                    }
                    if (music) {
                        item { Heading("Quick picks") }
                        val tracks = lib.files.filter { it.kind == "audio" }
                        items(tracks.take(5),key = { "local-"+it.id }) { track -> SmallRow(track) { lib.open(track,tracks) } }
                    }
                }
                if (parent != null) item {
                    Row(Modifier.fillMaxWidth(),verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) { Heading(parent.title) }
                        if (parent.kind == "channel") Subscribe(lib,parent,Modifier.padding(end = 12.dp))
                        if (parent.musicCollection) TextButton({ lib.favorite(parent) }) {
                            Text(if (lib.saved.any { it.id == parent.id }) "Remove from library" else "Save to library")
                        }
                    }
                }
                if (query.isNotBlank() && linkId(query) == null) item {
                    if (music) Options(MusicFilter.entries.map { it.label },selection.musicFilter.label) { choice ->
                        change(selection.copy(musicFilter = MusicFilter.entries.first { it.label == choice }))
                    } else Options(SearchFilter.entries.map { it.label },selection.filter.label) { choice ->
                        change(selection.copy(filter = SearchFilter.entries.first { it.label == choice }))
                    }
                }
                when {
                    section == "Subscriptions" && !catalog.connected && feed.isEmpty() -> item {
                        Empty(Icons.Rounded.Subscriptions,"Your subscriptions","Subscribe below a video to follow its channel on this device.","Browse videos") { change(Selection()) }
                    }
                    feed.isEmpty() -> item {
                        Empty(Icons.Rounded.PlayCircle,"Nothing to show",issue ?: "Try another search or filter.",
                            "Try again") {
                            retry++
                        }
                    }
                    else -> {
                        items(visible,key = { it.id },contentType = { it.kind }) { item ->
                            if (music) SmallRow(item,extra = {
                                val saved = lib.saved.any { it.id == item.id }
                                IconButton({ lib.favorite(if (item.youtube) item.copy(musicTrack = true) else item) }) {
                                    Icon(if (saved) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                        if (saved) "Remove from library" else "Save to library")
                                }
                            }) { play(item) }
                            else if (!item.playable) SmallRow(item) { play(item) } else VideoCard(item) { play(item) }
                        }
                        if (hasMore) item {
                            Box(Modifier.fillMaxWidth().padding(12.dp),contentAlignment = Alignment.Center) {
                                if (loadingMore) CircularProgressIndicator()
                                else if (pageFailed) FilledTonalButton({ pageFailed = false; requestMore() }) { Text("Retry loading more") }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun Cover(item: Entry, modifier: Modifier) {
    Box(modifier.background(Brush.linearGradient(listOf(Color(0xff19554f),Color(0xff102527)))),contentAlignment = Alignment.Center) {
        if (item.image.isEmpty()) Icon(if (item.kind == "audio") Icons.Rounded.MusicNote else Icons.Rounded.PlayCircle,null,tint = Color.White)
        else AsyncImage(item.image,null,Modifier.fillMaxSize(),contentScale = ContentScale.Crop)
    }
}

@Composable
fun VideoCard(item: Entry, click: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = click)) {
        Box {
            Cover(item,Modifier.fillMaxWidth().aspectRatio(16f/9))
            if (item.duration.isNotBlank()) Text(item.duration,Modifier.align(Alignment.BottomEnd).padding(8.dp)
                .background(if (item.duration == "LIVE") Color.Red else Color.Black.copy(.8f),RoundedCornerShape(5.dp))
                .padding(horizontal = 5.dp,vertical = 1.dp),Color.White,fontSize = 12.sp,fontWeight = FontWeight.Bold)
        }
        Row(Modifier.padding(14.dp),horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(38.dp).background(MaterialTheme.colorScheme.secondaryContainer,CircleShape),contentAlignment = Alignment.Center) {
                Text(item.author.take(1).uppercase(),fontWeight = FontWeight.Bold)
            }
            Column(Modifier.weight(1f)) {
                Text(item.title,fontWeight = FontWeight.SemiBold,maxLines = 2,overflow = TextOverflow.Ellipsis)
                Text(item.author,fontSize = 13.sp,color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun SmallRow(item: Entry, extra: (@Composable () -> Unit)? = null, click: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = click).padding(horizontal = 16.dp,vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Cover(item,Modifier.size(58.dp).clip(if (item.kind == "channel") CircleShape else RoundedCornerShape(8.dp)))
        Column(Modifier.weight(1f)) {
            Text(item.title,maxLines = 2,overflow = TextOverflow.Ellipsis,fontWeight = FontWeight.SemiBold)
            Text(listOf(item.author,item.duration).filter(String::isNotEmpty).joinToString(" · "),maxLines = 1,
                style = MaterialTheme.typography.bodySmall,color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        extra?.invoke()
    }
}

@Composable
fun Shelf(items: List<Entry>, click: (Entry) -> Unit) {
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp),horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(items,key = { it.id }) { item ->
            Column(Modifier.width(130.dp).clickable { click(item) }) {
                Cover(item,Modifier.size(130.dp).clip(RoundedCornerShape(10.dp)))
                Text(item.title,Modifier.padding(top = 6.dp),fontWeight = FontWeight.Medium,fontSize = 14.sp,maxLines = 2,overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
fun DeviceLibrary(lib: Library, change: (Selection) -> Unit, settings: () -> Unit, add: () -> Unit) {
    val music = lib.music
    var tab by remember(music) { mutableStateOf(if (music) "Songs" else "Files") }
    val list = when (tab) {
        "Songs" -> (lib.saved.filter { it.musicTrack } + lib.files.filter { it.kind == "audio" }).distinctBy { it.id }
        "Albums" -> lib.saved.filter { it.kind == "album" }
        "Artists" -> lib.saved.filter { it.kind == "artist" }
        "Playlists" -> lib.saved.filter { it.kind == "musicPlaylist" }
        "History" -> lib.history
        "Liked" -> lib.liked
        "Saved" -> lib.saved.filter { music || !it.musicCollection }
        "Downloads" -> lib.files.filter { it.offline.isNotBlank() }
        else -> lib.files
    }
    var removing by remember { mutableStateOf<Entry?>(null) }
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Heading(if (music) "Music library" else if (lib.catalog.connected) "Your library" else "Guest library")
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (lib.catalog.connected) {
                    listOf("Likes","Playlists").forEach { section ->
                        OutlinedButton({ change(Selection(section,lib.music)) }) { Text(section) }
                    }
                } else OutlinedButton(settings) { Text("Connect Google") }
            }
            val tabs = if (music) listOf("Songs","Albums","Artists","Playlists","Saved","History","Downloads","Files")
                else listOf("Files","Saved","Liked","History","Downloads")
            Options(tabs,tab) { tab = it }
            Row(Modifier.padding(horizontal = 14.dp),verticalAlignment = Alignment.CenterVertically) {
                FilledTonalButton(add) { Icon(Icons.Rounded.Add,null); Text(" Add media") }
                if (tab == "History") TextButton(lib::clearHistory) { Text("Clear history") }
            }
            if (list.isEmpty()) {
                if (music && tab in listOf("Songs","Albums","Artists","Playlists")) {
                    TextButton({ change(Selection(music = true)) }) { Text("Browse Music to save " + tab.lowercase()) }
                } else Text("No items here yet",Modifier.padding(18.dp),color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        items(list,key = { it.id }) { item ->
            SmallRow(item,extra = {
                if (tab == "Files" || tab == "Downloads") IconButton({ removing = item }) {
                    Icon(Icons.Rounded.DeleteOutline,"Remove")
                }
            }) {
                if (item.musicCollection) change(Selection(music = true,parent = item))
                else lib.open(item,list)
            }
        }
    }
    removing?.let { entry ->
        AlertDialog(onDismissRequest = { removing = null }, title = { Text("Remove from library?") },
            text = { Text(if (entry.offline.isNotBlank()) "This also deletes the downloaded copy." else "The original file will stay on your device.") },
            confirmButton = { TextButton({ lib.remove(entry); removing = null }) { Text("Remove") } },
            dismissButton = { TextButton({ removing = null }) { Text("Cancel") } })
    }
}

@Composable
fun Explore(lib: Library,change: (Selection) -> Unit,add: () -> Unit) {
    val songs = lib.files.filter { it.kind == "audio" }
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Heading("Moods & genres")
            Options(listOf("Energy","Relax","Jazz","Pop","Indie","Focus"),"") { change(Selection(music = true,query = it)) }
        }
        for (field in listOf("Albums","Artists")) {
            item { Heading(field) }
            val groups = songs.groupBy { if (field == "Albums") it.album.ifBlank { "Singles" } else it.author }
            items(groups.keys.toList(),key = { field + it }) { name ->
                val tracks = groups.getValue(name)
                SmallRow(tracks.first().copy(title = name,author = "${tracks.size} tracks",duration = "")) {
                    lib.open(tracks.first(),tracks)
                }
            }
            if (groups.isEmpty()) item {
                TextButton(add,Modifier.padding(horizontal = 10.dp)) { Text("Add music from this device") }
            }
        }
    }
}
