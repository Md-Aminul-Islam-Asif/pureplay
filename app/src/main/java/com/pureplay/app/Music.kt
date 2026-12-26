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

import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.palette.graphics.Palette
import androidx.media3.common.Player

@Composable
fun NowPlaying(lib: Library, item: Entry, collapse: () -> Unit) {
    val context = LocalContext.current
    val player = lib.player ?: return
    var tab by remember { mutableStateOf("Up next") }
    var position by remember(item.id) { mutableLongStateOf(0L) }
    var duration by remember(item.id) { mutableLongStateOf(0L) }
    var dragging by remember { mutableStateOf<Float?>(null) }
    var art by remember(item.id) { mutableStateOf<android.graphics.Bitmap?>(null) }
    var color by remember(item.id) { mutableStateOf(Color(0xff23574d)) }
    var lines by remember(item.id) { mutableStateOf(emptyList<Line>()) }
    var shuffle by remember { mutableStateOf(player.shuffleModeEnabled) }
    var repeat by remember { mutableIntStateOf(player.repeatMode) }
    val scope = rememberCoroutineScope()
    val lrc = rememberLauncherForActivityResult(OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            lines = withContext(Dispatchers.IO) {
                runCatching {
                    val input = context.contentResolver.openInputStream(uri) ?: return@runCatching emptyList<Line>()
                    input.bufferedReader().use { reader ->
                        val chars = CharArray(300000)
                        val length = reader.readBlockLike(chars)
                        parseLrc(String(chars,0,length))
                    }
                }.getOrDefault(emptyList())
            }
            if (lines.isEmpty()) lib.message = "Choose a timestamped .lrc file"
        }
    }
    LaunchedEffect(item.id) {
        val path = item.offline.ifEmpty { item.id }
        if (!path.startsWith("https")) {
            withContext(Dispatchers.IO) {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(context,Uri.parse(path))
                    val bytes = retriever.embeddedPicture ?: return@withContext
                    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true; inSampleSize = 1 }
                    BitmapFactory.decodeByteArray(bytes,0,bytes.size,options)
                    while (maxOf(options.outHeight,options.outWidth) / options.inSampleSize > 1500) options.inSampleSize *= 2
                    options.inJustDecodeBounds = false
                    val bitmap = BitmapFactory.decodeByteArray(bytes,0,bytes.size,options) ?: return@withContext
                    val rgb = Palette.from(bitmap).generate().getDarkVibrantColor(0xff23574d.toInt())
                    withContext(Dispatchers.Main) { art = bitmap; color = Color(rgb) }
                } catch (_: Exception) { ensureActive() } finally { retriever.release() }
            }
        }
    }
    LaunchedEffect(item.id) {
        while (isActive) {
            position = player.currentPosition.coerceAtLeast(0)
            duration = player.duration.coerceAtLeast(0)
            delay(300)
        }
    }
    val current = lines.indexOfLast { it.ms <= position }
    val list = rememberLazyListState()
    LaunchedEffect(current,tab) {
        if (tab == "Lyrics" && current >= 0) list.animateScrollToItem((current - 1).coerceAtLeast(0))
    }
    CompositionLocalProvider(LocalContentColor provides Color.White) {
        Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(color,Color(0xff0e1011)))).safeDrawingPadding()) {
            Row(Modifier.fillMaxWidth(),verticalAlignment = Alignment.CenterVertically) {
                IconButton(collapse) { Icon(Icons.Rounded.KeyboardArrowDown,"Minimize") }
                Text("PurePlay Music",Modifier.weight(1f),fontWeight = FontWeight.Bold)
                IconButton(lib::close) { Icon(Icons.Rounded.Close,"Stop") }
            }
            LazyColumn(Modifier.fillMaxSize(),state = list) {
                item {
                    Column(Modifier.padding(horizontal = 22.dp)) {
                        val artwork = Modifier.align(Alignment.CenterHorizontally).widthIn(max = 380.dp)
                            .fillMaxWidth(.94f).aspectRatio(1f).clip(RoundedCornerShape(16.dp))
                        art?.let { Image(it.asImageBitmap(),item.title,artwork,contentScale = ContentScale.Crop) }
                            ?: Box(artwork.background(Brush.linearGradient(listOf(Color(lib.accent),color,Color.Black))),contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.GraphicEq,null,Modifier.size(108.dp))
                            }
                        Row(Modifier.padding(top = 18.dp),verticalAlignment = Alignment.CenterVertically) {
                            Text(item.title,Modifier.weight(1f),maxLines = 2,overflow = TextOverflow.Ellipsis,
                                fontSize = 24.sp,fontWeight = FontWeight.Bold,letterSpacing = (-.5).sp)
                            IconButton({ lib.favorite(item) }) {
                                Icon(if(lib.saved.any { it.id == item.id }) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,"Favorite")
                            }
                        }
                        Text(item.author,color = Color.LightGray)
                        Slider(dragging ?: position.toFloat(),{ dragging = it },valueRange = 0f..duration.coerceAtLeast(1).toFloat(),
                            enabled = duration > 0,onValueChangeFinished = {
                                dragging?.let { player.seekTo(it.toLong()) }
                                dragging = null
                            },colors = SliderDefaults.colors(activeTrackColor = Color.White,thumbColor = Color.White))
                        Row(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(clock(position/1000),fontSize = 12.sp)
                            Text(clock(duration/1000),fontSize = 12.sp)
                        }
                        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp),horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically) {
                            IconButton({ shuffle = !shuffle; player.shuffleModeEnabled = shuffle }) {
                                Icon(Icons.Rounded.Shuffle,"Shuffle",tint = if (shuffle) Color(lib.accent) else Color.White)
                            }
                            IconButton({ player.seekToPrevious() }) { Icon(Icons.Rounded.SkipPrevious,"Previous") }
                            IconButton({
                                if (lib.playing) player.pause() else {
                                    if (player.playbackState == Player.STATE_ENDED) player.seekTo(0)
                                    player.play()
                                }
                            },Modifier.size(64.dp).background(Color.White,CircleShape)) {
                                Icon(if(lib.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,"Play or pause",Modifier.size(34.dp),Color.Black)
                            }
                            IconButton({ player.seekToNext() }) { Icon(Icons.Rounded.SkipNext,"Next") }
                            IconButton({ repeat = (repeat+1)%3; player.repeatMode = repeat }) {
                                Icon(if (repeat == 1) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,"Repeat",
                                    tint = if (repeat > 0) Color(lib.accent) else Color.White)
                            }
                        }
                    }
                }
                stickyHeader {
                    Row(Modifier.fillMaxWidth().background(Color(0xff121718)),horizontalArrangement = Arrangement.SpaceEvenly) {
                        listOf("Up next","Lyrics","Related").forEach { name ->
                            TextButton({ tab = name }) { Text(name,color = tintForTab(tab,name,lib.accent),fontWeight = FontWeight.Bold) }
                        }
                    }
                }
                if (tab == "Lyrics") {
                    if (lines.isEmpty()) item {
                        TextButton({ lrc.launch(arrayOf("*/*")) }) { Text("Choose a synced lyrics file (.lrc)",color = Color.White) }
                    }
                    itemsIndexed(lines) { i,line ->
                        Text(line.words,Modifier.fillMaxWidth().clickable { player.seekTo(line.ms) }.padding(14.dp),
                            color = if (i == current) Color(lib.accent) else Color.White,fontWeight = FontWeight.Bold,fontSize = 21.sp)
                    }
                } else {
                    val titles = if (tab == "Up next") lib.queue else lib.files.filter {
                        it.kind == "audio" && it.id != item.id && (it.author == item.author || (item.album.isNotBlank() && it.album == item.album))
                    }
                    if (titles.isEmpty()) item { Text("Add more tracks by this artist",Modifier.padding(16.dp)) }
                    items(titles,key = { it.id }) { track -> SmallRow(track) { lib.open(track,titles) } }
                }
            }
        }
    }
}
private fun tintForTab(active: String,name: String,color: Int) = if (active == name) Color(color) else Color.LightGray

private fun java.io.Reader.readBlockLike(chars: CharArray): Int {
    var total = 0
    while (total < chars.size) {
        val count = read(chars,total,chars.size-total)
        if (count < 1) break
        total += count
    }
    return total
}
