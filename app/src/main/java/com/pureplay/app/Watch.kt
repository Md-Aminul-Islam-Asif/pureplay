@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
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

import android.app.PictureInPictureParams
import android.content.pm.PackageManager
import android.util.Rational
import androidx.compose.foundation.gestures.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.Lifecycle

import java.text.NumberFormat

@Composable
fun MiniPlayer(lib: Library) {
    val item = lib.current ?: return
    val player = lib.player ?: return
    var offset by remember { mutableFloatStateOf(0f) }
    Surface(tonalElevation = 5.dp,modifier = Modifier.padding(horizontal = 8.dp).offset { IntOffset(0,offset.toInt()) }
        .pointerInput(Unit) {
            detectVerticalDragGestures(onDragEnd = {
                if (offset < -40) lib.expanded = true
                if (offset > 48) lib.close()
                offset = 0f
            },onDragCancel = { offset = 0f }) { _,y -> offset = (offset + y).coerceIn(-120f,100f) }
        }.clickable { lib.expanded = true },shape = RoundedCornerShape(14.dp)) {
        Row(Modifier.padding(6.dp),verticalAlignment = Alignment.CenterVertically) {
            Cover(item,Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)))
            Text(item.title,Modifier.weight(1f).padding(horizontal = 10.dp),maxLines = 1,overflow = TextOverflow.Ellipsis)
            IconButton({ if(lib.playing) player.pause() else player.play() }) {
                Icon(if(lib.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,"Play or pause")
            }
            IconButton(lib::close) { Icon(Icons.Rounded.Close,"Stop") }
        }
    }
}

@Composable
fun Embed(lib: Library,item: Entry, seek: Pair<Int,Int>? = null) {
    val context = LocalContext.current
    val filterAds = "allowGuestAds" !in lib.filters
    val web = remember(item.id,filterAds) { WebPlayer(context,item.id,filterAds) }
    DisposableEffect(web) { onDispose { web.stopLoading(); web.destroy() } }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { web.pauseVideo() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { web.onResume() }
    key(web) { AndroidView({ web },Modifier.fillMaxSize()) }
    LaunchedEffect(web,lib.filters) {
        if (lib.filters.any { it in listOf("sponsor","intro","outro","selfpromo") }) {
            val ranges = runCatching { lib.catalog.segments(item.id) }.getOrDefault(emptyList())
            ensureActive()
            web.skip(ranges.filter { it.category in lib.filters }.map { it.start to it.end })
        }
    }
    LaunchedEffect(web,seek) { seek?.let { web.seek(it.first) } }
}

@Composable
fun Watch(lib: Library,host: MainActivity,pip: Boolean, back: () -> Unit) {
    val item = lib.current ?: return
    val p = lib.player
    val full = lib.fullscreen || pip
    DisposableEffect(full) {
        val bars = WindowCompat.getInsetsController(host.window,host.window.decorView)
        if (full) bars.hide(WindowInsetsCompat.Type.systemBars())
        onDispose { bars.show(WindowInsetsCompat.Type.systemBars()) }
    }
    DisposableEffect(item,lib.filters,lib.expanded) {
        if (item.kind == "local" && "pip" in lib.filters && host.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) {
            host.enterVideoPip = {
                if (p?.isPlaying == true) runCatching {
                    host.enterPictureInPictureMode(PictureInPictureParams.Builder().setAspectRatio(Rational(16,9)).build())
                }
            }
        }
        onDispose { host.enterVideoPip = null }
    }
    if (item.kind == "audio") { NowPlaying(lib, item, back); return }
    var sheet by remember(item.id) { mutableStateOf("") }
    var seek by remember(item.id) { mutableStateOf<Pair<Int,Int>?>(null) }
    var dislikes by remember(item.id) { mutableStateOf<Long?>(null) }
    var quality by remember { mutableStateOf("Auto") }
    LaunchedEffect(item.id) {
        if (item.youtube && "dislikes" in lib.filters) dislikes = runCatching { lib.catalog.dislikes(item.id) }.getOrNull()
    }
    Column(Modifier.fillMaxSize().then(if (full) Modifier else Modifier.safeDrawingPadding())) {
        var delta by remember { mutableFloatStateOf(0f) }
        Box(Modifier.fillMaxWidth().then(if (full) Modifier.weight(1f) else Modifier.aspectRatio(16f/9).heightIn(min = 200.dp))
            .background(Color.Black).pointerInput(full) {
                detectVerticalDragGestures(onDragStart = { delta = 0f },onDragEnd = {
                    if (item.youtube && delta < -60) lib.fullscreen = true
                    if (item.youtube && delta > 60) back()
                }) { _,d -> delta += d }
            }) {
            if (item.youtube) key(item.id) { Embed(lib,item,seek) }
            else if (p != null) {
                AndroidView(factory = { GesturePlayerView(it) { up ->
                    if (up) lib.fullscreen = true else back()
                }.apply { player = p } }, modifier = Modifier.fillMaxSize(),
                    update = { it.useController = !pip }, onRelease = { it.player = null })
            }
        }
        if (!full) LazyColumn(Modifier.fillMaxSize()) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(back) { Icon(if (item.youtube) Icons.Rounded.Close else Icons.Rounded.KeyboardArrowDown,"Back") }
                    Text(item.title,Modifier.weight(1f).clickable { sheet = "Description" },maxLines = 2,
                        overflow = TextOverflow.Ellipsis,fontWeight = FontWeight.Bold,fontSize = 17.sp)
                    IconButton({ lib.fullscreen = true }) { Icon(Icons.Rounded.Fullscreen,"Fullscreen") }
                }
                Text(item.author,Modifier.padding(horizontal = 16.dp),fontWeight = FontWeight.SemiBold)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp),contentPadding = PaddingValues(horizontal = 14.dp)) {
                    if (item.youtube) {
                        item { OutlinedButton({ lib.browseYouTube(videoUrl(item)) }) { Text("Watch on site") } }
                        item { OutlinedButton({ host.officialYouTube(videoUrl(item)) }) { Text("YouTube ↗") } }
                    }
                    item { FilledTonalButton({ lib.favorite(item) }) { Text(if (lib.saved.any { it.id == item.id }) "Saved" else "Save") } }
                    if (item.youtube) {
                        item { FilledTonalButton({ sheet = "Description" }) { Text("Description") } }
                        item { FilledTonalButton({ sheet = "Comments" }) { Text("Comments") } }
                    }
                }
                dislikes?.let { Text("Estimated dislikes · ${NumberFormat.getInstance().format(it)} · RYD",Modifier.padding(16.dp)) }
                if (!item.youtube) Options(listOf("Auto","480p","720p","1080p","1440p","2160p"),quality) {
                    quality = it
                    p?.limitHeight(it.removeSuffix("p").toIntOrNull() ?: 0)
                }
                val chapters = chapters(item.description)
                if (chapters.isNotEmpty()) {
                    Heading("Chapters")
                    LazyRow(Modifier.padding(horizontal = 12.dp),horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(chapters) { chapter ->
                            OutlinedButton({ seek = chapter.seconds to ((seek?.second ?: 0) + 1) }) {
                                Text(clock(chapter.seconds.toLong()) + "  " + chapter.title)
                            }
                        }
                    }
                }
                if (lib.queue.size > 1) Heading("Up next")
            }
            items(lib.queue.filterNot { it.id == item.id },key = { it.id }) { next -> SmallRow(next) { lib.open(next,lib.queue) } }
        }
    }
    if (sheet.isNotEmpty()) ModalBottomSheet({ sheet = "" }) {
        var comments by remember { mutableStateOf<List<Comment>?>(null) }
        var error by remember { mutableStateOf<String?>(null) }
        LaunchedEffect(sheet) {
            if (sheet == "Comments") try { comments = lib.catalog.comments(item.id) }
            catch (e: Exception) { error = e.message ?: "Comments unavailable" }
        }
        LazyColumn(contentPadding = PaddingValues(16.dp)) {
            item { Text(sheet,fontSize = 22.sp,fontWeight = FontWeight.Bold,modifier = Modifier.padding(bottom = 16.dp)) }
            if (sheet == "Description") item { Text(item.description.ifBlank { item.title }) }
            else when {
                error != null -> item { Text(error!!) }
                comments == null -> item { CircularProgressIndicator() }
                comments!!.isEmpty() -> item { Text("No comments yet") }
                else -> items(comments!!) { comment ->
                    Text(comment.author,fontWeight = FontWeight.SemiBold)
                    Text(comment.body,Modifier.padding(bottom = 20.dp))
                }
            }
        }
    }
}
