@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package com.pureplay.app

import android.content.Intent
import android.net.Uri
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import coil.compose.AsyncImage
import com.pureplay.engine.*
import kotlinx.coroutines.*
import java.text.NumberFormat
import java.util.Locale

private fun compact(count: Long): String {
    val unit = when {
        count >= 1_000_000_000 -> 1_000_000_000 to "B"
        count >= 1_000_000 -> 1_000_000 to "M"
        count >= 1_000 -> 1_000 to "K"
        else -> return count.toString()
    }
    return String.format(Locale.US,"%.1f",count.toDouble()/unit.first).removeSuffix(".0") + unit.second
}

@Composable
fun Subscribe(lib: Library, channel: Entry, modifier: Modifier = Modifier) {
    val selected = lib.followed.any { it.id == channel.id }
    val colors = if (selected) ButtonDefaults.filledTonalButtonColors() else ButtonDefaults.buttonColors()
    Button({ lib.follow(channel) },modifier,colors = colors,contentPadding = PaddingValues(horizontal = 16.dp)) {
        Text(if (selected) "Subscribed" else "Subscribe")
    }
}

@Composable
private fun ProfilePhoto(name: String, url: String, size: Dp) {
    Box(Modifier.size(size).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer),
        contentAlignment = Alignment.Center) {
        Text(name.removePrefix("@").take(1).uppercase(),color = MaterialTheme.colorScheme.onSecondaryContainer)
        if (url.isNotBlank()) AsyncImage(url,null,Modifier.fillMaxSize(),contentScale = ContentScale.Crop)
    }
}

@Composable
private fun CommentRow(comment: Comment, preview: Boolean) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp),horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        ProfilePhoto(comment.author,comment.avatar,if (preview) 26.dp else 36.dp)
        Column {
            if (!preview) Text(listOf(comment.author,comment.date).filter { it.isNotBlank() }.joinToString("  ·  "),
                style = MaterialTheme.typography.labelMedium,color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(comment.body,style = MaterialTheme.typography.bodyMedium,maxLines = if (preview) 2 else Int.MAX_VALUE,
                overflow = TextOverflow.Ellipsis)
            if (!preview && comment.likes > 0) Row(Modifier.padding(top = 6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.ThumbUp,"Likes",Modifier.size(15.dp))
                Text("  " + compact(comment.likes.toLong()),style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun WatchActions(lib: Library, host: MainActivity, item: Entry, likes: Long, open: () -> Unit) {
    val liked = lib.liked.any { it.id == item.id }
    val disliked = lib.disliked.any { it.id == item.id }
    val saved = lib.saved.any { it.id == item.id }
    val colors = MaterialTheme.colorScheme
    val padding = PaddingValues(horizontal = 14.dp)
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp),contentPadding = padding,
        verticalAlignment = Alignment.CenterVertically) {
        item {
            Surface(shape = CircleShape,color = colors.secondaryContainer) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.clickable { lib.react(item,true) }.height(40.dp).padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.ThumbUp,if (liked) "Remove like" else "Like",Modifier.size(19.dp),
                            tint = if (liked) colors.primary else colors.onSecondaryContainer)
                        Text("  " + if (likes >= 0) compact(likes) else "Like",style = MaterialTheme.typography.labelLarge)
                    }
                    VerticalDivider(Modifier.height(20.dp),color = colors.onSecondaryContainer.copy(alpha = .25f))
                    Box(Modifier.clickable { lib.react(item,false) }.size(48.dp,40.dp),contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.ThumbUp,if (disliked) "Remove dislike" else "Dislike",Modifier.size(19.dp).rotate(180f),
                            tint = if (disliked) colors.primary else colors.onSecondaryContainer)
                    }
                }
            }
        }
        item {
            FilledTonalButton({
                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,videoUrl(item))
                host.startActivity(Intent.createChooser(send,"Share video"))
            },contentPadding = padding) {
                Icon(Icons.Rounded.Share,null,Modifier.size(18.dp))
                Text("  Share")
            }
        }
        item {
            FilledTonalButton({ lib.favorite(item) },contentPadding = padding) {
                Icon(if (saved) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,null,Modifier.size(18.dp))
                Text(if (saved) "  Saved" else "  Save")
            }
        }
        item { FilledTonalButton(open,contentPadding = padding) { Text("YouTube ↗") } }
    }
}

@Composable
fun WatchInfo(lib: Library, host: MainActivity, item: Entry, back: () -> Unit,
              onChannel: (Entry) -> Unit, hidden: Boolean, seek: (Int) -> Unit) {
    var sheet by remember { mutableStateOf("") }
    var info by remember { mutableStateOf<WatchDetails?>(null) }
    var retry by remember { mutableIntStateOf(0) }
    var failed by remember { mutableStateOf(false) }
    var discussion by remember { mutableStateOf<Discussion?>(null) }
    var commentRetry by remember { mutableIntStateOf(0) }
    var commentError by remember { mutableStateOf(false) }
    var more by remember { mutableStateOf(false) }
    var dislikes by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(retry) {
        failed = false
        try { info = watchDetails(item.id) } catch (e: Exception) { ensureActive(); failed = true }
    }
    LaunchedEffect(lib.catalog,commentRetry) {
        commentError = false
        try { discussion = discussion?.more() ?: lib.catalog.discussion(item.id) }
        catch (e: Exception) { ensureActive(); commentError = true }
        finally { more = false }
    }
    LaunchedEffect(lib.filters) {
        if ("dislikes" in lib.filters) dislikes = runCatching { lib.catalog.dislikes(item.id) }.getOrNull()
    }
    fun openYouTube() {
        lib.player?.pause()
        val url = videoUrl(item)
        val intent = Intent(Intent.ACTION_VIEW,Uri.parse(url)).setPackage("app.revanced.android.youtube")
        if (runCatching { host.startActivity(intent) }.isFailure && !host.officialYouTube(url))
            lib.message = "Couldn’t open YouTube"
    }
    val data = info
    val title = data?.title?.takeIf { it.isNotBlank() } ?: item.title
    val channel = data?.channel?.takeIf { it.title.isNotBlank() } ?: Entry("",item.author,kind = "channel")
    val next = data?.related?.takeIf { it.isNotEmpty() } ?: lib.queue.filter { it.id != item.id }
    val body = data?.description?.takeIf { it.isNotBlank() } ?: item.description
    val thread = discussion
    val count = thread?.count?.takeIf { it >= 0 }?.let { "  " + compact(it.toLong()) }.orEmpty()
    val commentStatus = when {
        thread?.disabled == true -> "Comments are turned off"
        commentError -> "Couldn’t load comments. Tap to retry."
        thread == null -> "Loading comments…"
        else -> "No comments yet"
    }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val listState = rememberLazyListState()
    if (hidden) return
    LazyColumn(Modifier.fillMaxSize(),state = listState) {
        item {
            Row(Modifier.padding(top = 8.dp),verticalAlignment = Alignment.CenterVertically) {
                IconButton(back) { Icon(if (lib.canMinimize) Icons.Rounded.KeyboardArrowDown else Icons.Rounded.Close,"Back") }
                Column(Modifier.weight(1f).clickable { sheet = "Description" }) {
                    Text(title,maxLines = 2,overflow = TextOverflow.Ellipsis,fontSize = 18.sp,
                        lineHeight = 22.sp,fontWeight = FontWeight.Bold)
                    val stats = listOfNotNull(data?.views?.takeIf { it >= 0 }?.let { compact(it) + " views" },
                        data?.published?.takeIf { it.isNotBlank() }).joinToString("  ·  ")
                    Text("$stats  …more".trim(),style = MaterialTheme.typography.bodySmall,color = muted)
                }
                IconButton({ lib.fullscreen = true }) { Icon(Icons.Rounded.Fullscreen,"Fullscreen") }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp,vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.weight(1f).clickable(enabled = channel.title.isNotBlank()) { onChannel(channel) },
                    verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ProfilePhoto(channel.title,channel.image,38.dp)
                    Column {
                        Text(channel.title,fontWeight = FontWeight.SemiBold,maxLines = 1,overflow = TextOverflow.Ellipsis)
                        if (data != null && data.subscribers >= 0) Text(compact(data.subscribers) + " subscribers",
                            style = MaterialTheme.typography.bodySmall,color = muted)
                    }
                }
                if (channel.id.isNotBlank()) Subscribe(lib,channel)
                else if (failed) TextButton({ retry++ }) { Text("Retry details") }
                else if (data == null) CircularProgressIndicator(Modifier.size(20.dp),strokeWidth = 2.dp)
            }
            WatchActions(lib,host,item.copy(title = title,author = channel.title),data?.likes ?: -1,::openYouTube)
            if (lib.playback == Library.Playback.EMBED) Text("Embedded player · Background play unavailable",
                Modifier.padding(horizontal = 16.dp),style = MaterialTheme.typography.bodySmall,color = muted)
            Surface(onClick = {
                if (commentError && thread == null) commentRetry++ else sheet = "Comments"
            },modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp,vertical = 10.dp),
                shape = RoundedCornerShape(16.dp),color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Column(Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Comments",fontWeight = FontWeight.Bold)
                        Text(count,Modifier.weight(1f),color = muted)
                        Icon(Icons.Rounded.UnfoldMore,"View comments",Modifier.size(18.dp))
                    }
                    val preview = thread?.comments?.firstOrNull()
                    if (preview != null) CommentRow(preview,true)
                    else Text(commentStatus,Modifier.padding(top = 6.dp),style = MaterialTheme.typography.bodyMedium,color = muted)
                }
            }
            if (next.isNotEmpty()) Heading("Up next")
        }
        items(next,key = { it.id }) { video -> VideoCard(video) { lib.open(video,next) } }
    }
    if (sheet.isNotEmpty()) ModalBottomSheet(onDismissRequest = { sheet = "" },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Row(Modifier.padding(horizontal = 16.dp),verticalAlignment = Alignment.CenterVertically) {
            Text(sheet + if (sheet == "Comments") count else "",Modifier.weight(1f),fontSize = 21.sp,fontWeight = FontWeight.Bold)
            IconButton({ sheet = "" }) { Icon(Icons.Rounded.Close,"Close") }
        }
        HorizontalDivider()
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 460.dp),contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (sheet == "Description") {
                item { Text(title,fontWeight = FontWeight.Bold) }
                item {
                    val format = NumberFormat.getInstance()
                    Text(listOfNotNull(data?.views?.takeIf { it >= 0 }?.let { format.format(it) + " views" },
                        data?.likes?.takeIf { it >= 0 }?.let { format.format(it) + " likes" },data?.published)
                        .joinToString("  ·  "),color = muted)
                    dislikes?.let { Text("Estimated dislikes · " + format.format(it) + " · RYD",color = muted) }
                }
                items(chapters(body)) { chapter ->
                    OutlinedButton({ seek(chapter.seconds); sheet = "" }) {
                        Text(clock(chapter.seconds.toLong()) + "  " + chapter.title)
                    }
                }
                item { Text(body.ifBlank { if (data == null && !failed) "Loading…" else "No description available" }) }
            } else {
                if (thread?.disabled != true) item {
                    FilledTonalButton(::openYouTube,Modifier.fillMaxWidth()) { Text("Comment on YouTube ↗") }
                }
                if (thread?.comments.isNullOrEmpty()) item { Text(commentStatus) }
                items(thread?.comments.orEmpty()) { comment -> CommentRow(comment,false) }
                if (thread?.hasMore == true || commentError) item {
                    TextButton({ more = true; commentRetry++ },enabled = !more) {
                        Text(if (more) "Loading…" else if (commentError) "Retry" else "Load more comments")
                    }
                }
            }
        }
    }
}
