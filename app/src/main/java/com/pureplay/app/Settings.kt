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

import android.net.Uri
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

@Composable
fun Settings(lib: Library, dismiss: () -> Unit, connect: () -> Unit, check: () -> Unit) {
    val context = LocalContext.current
    var endpoint by remember { mutableStateOf(lib.endpoint) }
    val urlValid = endpoint.isEmpty() || (endpoint.startsWith("https://") && !Uri.parse(endpoint).host.isNullOrBlank())
    ModalBottomSheet(dismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).imePadding().padding(bottom = 24.dp)) {
            Heading("Settings")
            Column(Modifier.padding(horizontal = 16.dp)) {
                Text(if (lib.catalog.connected) "Google connected · Read-only" else "Guest mode",fontWeight = FontWeight.Bold)
                Text("Connect for YouTube subscriptions, likes and playlists. History and bookmarks stay on this device. Embedded videos may show YouTube ads.",style = MaterialTheme.typography.bodyMedium)
                Row {
                    TextButton(connect) { Text(if (lib.catalog.connected) "Reconnect" else "Connect Google") }
                    if (lib.authWanted) TextButton({ lib.session(null) }) { Text("Use guest mode") }
                }
            }
            Heading("YouTube playback")
            Column(Modifier.padding(horizontal = 16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Open in YouTube app",Modifier.weight(1f))
                    Switch(lib.preferOfficial, {
                        lib.filters = if (it) lib.filters + "official" else lib.filters - "official"
                        lib.persist()
                    })
                }
                Text("Use your signed-in YouTube app for Premium benefits. This switch doesn’t include a subscription.",
                    style = MaterialTheme.typography.bodySmall)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Block ads in PurePlay",Modifier.weight(1f))
                    Switch("allowGuestAds" !in lib.filters, {
                        lib.filters = if (it) lib.filters - "allowGuestAds" else lib.filters + "allowGuestAds"
                        lib.persist()
                    })
                }
                Text("Filters known ad requests in videos, Shorts and guest browsing. The mobile site also hides sponsored cards and skips ads when a Skip button is available. Some video ads may still play. External apps are unaffected.",
                    style = MaterialTheme.typography.bodySmall)
            }
            Heading("Appearance")
            Options(listOf("Dark","Black","Light"),lib.theme) { lib.theme = it; lib.persist() }
            Row(Modifier.padding(start = 16.dp,top = 8.dp),horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                listOf(0xff52f2c0L to "Mint",0xff95bcffL to "Sky",0xffff9097L to "Coral",0xffd5a3ffL to "Lilac").forEach { (color,label) ->
                    Box(Modifier.size(44.dp).background(Color(color),CircleShape).clip(CircleShape)
                        .semantics { contentDescription = label }.clickable { lib.accent = color.toInt(); lib.persist() },contentAlignment = Alignment.Center) {
                        if (lib.accent == color.toInt()) Icon(Icons.Rounded.Check,null,tint = Color.Black)
                    }
                }
            }
            Heading("Playback & privacy")
            Text("Optional community lookups send the current YouTube video ID to SponsorBlock or Return YouTube Dislike. Counts are estimates.",
                Modifier.padding(horizontal = 16.dp),style = MaterialTheme.typography.bodyMedium)
            mapOf("incognito" to "Pause local history","pip" to "Picture-in-picture for personal videos",
                "sponsor" to "Skip sponsor segments","intro" to "Skip intros","outro" to "Skip outros",
                "selfpromo" to "Skip self-promotion","dislikes" to "Show estimated dislikes").forEach { (name,title) ->
                Row(Modifier.padding(horizontal = 16.dp),verticalAlignment = Alignment.CenterVertically) {
                    Text(title,Modifier.weight(1f))
                    Switch(name in lib.filters, { lib.filters = if (it) lib.filters + name else lib.filters - name; lib.persist() })
                }
            }
            Heading("Updates · v${BuildConfig.VERSION_NAME}")
            Column(Modifier.padding(horizontal = 16.dp)) {
                OutlinedTextField(endpoint,{ endpoint = it.trim() },Modifier.fillMaxWidth(),singleLine = true,
                    label = { Text("Trusted HTTPS version.json address") },isError = !urlValid)
                Text("Only the same signing key can update this app.",style = MaterialTheme.typography.bodySmall)
                Button({
                    lib.endpoint = endpoint
                    lib.persist()
                    dismiss()
                    check()
                },enabled = urlValid && endpoint.isNotBlank()) { Text("Save & check for updates") }
                if (endpoint.isEmpty()) Text("Enter your release feed to enable automatic checks.")
                TextButton({ context.openWeb("https://www.youtube.com/t/terms") }) { Text("YouTube Terms of Service") }
                TextButton({ context.openWeb("https://policies.google.com/privacy") }) { Text("Google Privacy Policy") }
                TextButton({ context.openWeb("https://myaccount.google.com/connections") }) { Text("Manage Google access") }
            }
        }
    }
}

private fun mediaSource(url: String): Boolean {
    val u = Uri.parse(url)
    val host = u.host?.lowercase() ?: return false
    return u.scheme == "https" && u.userInfo == null && u.query == null && u.fragment == null &&
        listOf("youtube.com","youtu.be","googlevideo.com","youtube-nocookie.com").none { host == it || host.endsWith(".$it") }
}

@Composable
fun ImportSheet(lib: Library,dismiss: () -> Unit,choose: () -> Unit) {
    var sources by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf("Video") }
    val variants = sources.lines().map { it.trim() }.filter { it.isNotEmpty() }
        .associate { it.substringBefore(" ", "Original") to it.substringAfter(" ").trim() }
    var quality by remember(sources) { mutableStateOf(variants.keys.firstOrNull().orEmpty()) }
    val url = variants[quality].orEmpty()
    val valid = mediaSource(url)
    val adaptive = url.endsWith(".m3u8",true) || url.endsWith(".mpd",true)
    fun item() = Entry(url,title.ifBlank { Uri.parse(url).lastPathSegment ?: "My stream" },Uri.parse(url).host.orEmpty(),
        kind = if (kind == "Audio") "audio" else "local")
    ModalBottomSheet(dismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).imePadding().padding(18.dp),verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Add media",style = MaterialTheme.typography.headlineSmall,fontWeight = FontWeight.Bold)
            Button(choose) { Text("Choose files on this device") }
            HorizontalDivider()
            Text("Your own HTTPS media",fontWeight = FontWeight.Bold)
            Text("Use direct files or adaptive streams you have permission to play. For multiple qualities, put one label and URL on each line. Avoid private or temporary links.",style = MaterialTheme.typography.bodySmall)
            Options(listOf("Video","Audio"),kind) { kind = it }
            OutlinedTextField(title,{ title = it },Modifier.fillMaxWidth(),singleLine = true,label = { Text("Title") })
            OutlinedTextField(sources,{ sources = it },Modifier.fillMaxWidth(),label = { Text("Media URLs") },
                placeholder = { Text("1080p https://example.org/movie.mp4\n720p https://example.org/small.mp4") },isError = sources.isNotEmpty() && !valid)
            if (variants.size > 1) Options(variants.keys.toList(),quality) { quality = it }
            if (adaptive) Text("Adaptive streams are available for playback only.")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button({ lib.add(item()); dismiss() },enabled = valid) { Text("Add to library") }
                OutlinedButton({
                    runCatching { lib.download(item()); dismiss() }.onFailure { lib.message = "Download unavailable" }
                },enabled = valid && !adaptive) { Text("Download") }
            }
        }
    }
}
