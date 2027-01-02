@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package com.pureplay.app

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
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

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.core.view.WindowCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pureplay.auth.GoogleAccess

@Composable
fun PurePlay(host: MainActivity, pip: Boolean, lib: Library = viewModel()) {
    val scope = rememberCoroutineScope()
    val auth = remember(host) { GoogleAccess(host) }
    val fail = { lib.message = "Google access unavailable. Check the Android OAuth registration or continue as a guest." }
    val consent = rememberLauncherForActivityResult(StartIntentSenderForResult()) { response ->
        if (response.resultCode == android.app.Activity.RESULT_OK) runCatching {
            lib.session((auth.finish(response.data) as GoogleAccess.Result.Granted).accessToken)
        }.onFailure { fail() }
    }
    fun authorize(interactive: Boolean) {
        scope.launch {
            try {
                when (val result = auth.connect()) {
                    is GoogleAccess.Result.Consent -> if (interactive) {
                        consent.launch(IntentSenderRequest.Builder(result.sender).build())
                    }
                    is GoogleAccess.Result.Granted -> lib.session(result.accessToken)
                }
            } catch (_: Exception) { if (interactive) fail() }
        }
    }
    LaunchedEffect(Unit) { if (lib.authWanted) authorize(false) }
    LaunchedEffect(lib.message) {
        lib.message?.let { Toast.makeText(host,it,Toast.LENGTH_LONG).show(); lib.message = null }
    }
    SideEffect {
        WindowCompat.getInsetsController(host.window,host.window.decorView).isAppearanceLightStatusBars =
            lib.theme == "Light" && !lib.fullscreen && lib.current?.kind != "audio"
    }

    var selection by remember { mutableStateOf(Selection(music = lib.music)) }
    val parents = remember(lib.music) { mutableStateListOf<Selection>() }
    val feedState = remember(selection) { LazyListState() }
    var settings by remember { mutableStateOf(false) }
    var searching by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    var check by remember { mutableIntStateOf(0) }
    val filePicker = rememberLauncherForActivityResult(OpenMultipleDocuments()) { uris ->
        uris.forEach { lib.import(it) }
    }
    fun navigate(target: Selection) {
        if (target.section == "Shorts" && lib.preferOfficial && host.officialYouTube("https://m.youtube.com/shorts/")) {
            lib.player?.pause()
            return
        }
        if (target.parent != null) parents.add(selection)
        else parents.clear()
        selection = target
    }
    fun back() {
        when {
            lib.fullscreen -> lib.fullscreen = false
            lib.expanded -> if (lib.canMinimize || selection.section == "Shorts") lib.expanded = false else lib.close()
            searching -> searching = false
            selection.parent != null -> selection = parents.removeLastOrNull() ?: Selection(music = lib.music)
            selection.section in listOf("Likes","Playlists") -> selection = Selection("You",lib.music)
            else -> selection = Selection(music = lib.music)
        }
    }
    BackHandler(lib.expanded || lib.fullscreen || searching || selection != Selection(music = lib.music)) { back() }

    PureTheme(lib.theme, lib.accent) {
        Surface(Modifier.fillMaxSize()) {
            if (!pip && !lib.expanded) {
                Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                    val sub = selection.parent != null || selection.query.isNotBlank() || selection.section in listOf("Likes","Playlists")
                    if (searching) SearchBox(lib,selection.query, { searching = false }) { text ->
                        lib.rememberSearch(text)
                        navigate(Selection(music = lib.music,query = text))
                        searching = false
                    } else {
                        Row(Modifier.fillMaxWidth().height(58.dp).padding(horizontal = 6.dp),verticalAlignment = Alignment.CenterVertically) {
                            if (sub) {
                                IconButton(onClick = ::back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack,"Back") }
                                Text(selection.parent?.title ?: selection.query.ifBlank { selection.section },
                                    Modifier.weight(1f),maxLines = 1,overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold)
                            } else {
                                Row(Modifier.weight(1f).clickable(onClickLabel = "Switch mode") {
                                    lib.music = !lib.music
                                    lib.persist()
                                    selection = Selection(music = lib.music)
                                },verticalAlignment = Alignment.CenterVertically) {
                                    Icon(painterResource(R.drawable.mark),null, Modifier.size(50.dp),tint = Color.Unspecified)
                                    Text(if (lib.music) "PurePlay Music" else "PurePlay",
                                        fontSize = 21.sp,letterSpacing = (-.8).sp, fontWeight = FontWeight.ExtraBold)
                                    Icon(Icons.Rounded.UnfoldMore,"Switch mode", Modifier.size(18.dp))
                                }
                            }
                            IconButton({ searching = true }) { Icon(Icons.Rounded.Search,"Search") }
                            IconButton({ settings = true }) { Icon(Icons.Rounded.Settings,"Settings") }
                        }
                        Box(Modifier.weight(1f)) {
                            Browse(lib,selection,feedState,::navigate,{ settings = true },{ importing = true })
                        }
                        if (selection.section != "Shorts" && lib.current != null && lib.canMinimize) MiniPlayer(lib)
                        NavigationBar(containerColor = MaterialTheme.colorScheme.surface,windowInsets = WindowInsets(0)) {
                            val tabs = if (lib.music) listOf("Home" to Icons.Rounded.Home,"Explore" to Icons.Rounded.Explore,
                                "You" to Icons.Rounded.LibraryMusic) else listOf("Home" to Icons.Rounded.Home,
                                "Shorts" to Icons.Rounded.SlowMotionVideo,"Subscriptions" to Icons.Rounded.Subscriptions,"You" to Icons.Rounded.AccountCircle)
                            tabs.forEach { (name,icon) ->
                                NavigationBarItem(selection.section == name, {
                                    navigate(Selection(name,lib.music))
                                    searching = false
                                }, icon = { Icon(icon, name) },label = {
                                    Text(if (name == "You" && lib.music) "Library" else name,
                                        fontSize = if (name.length > 10) 10.sp else 12.sp, maxLines = 1)
                                })
                            }
                        }
                    }
                }
            }
            if (lib.current != null && (lib.expanded || pip)) Watch(lib,host,pip,::back) { channel ->
                lib.expanded = false
                if (!lib.canMinimize) lib.close()
                navigate(if (channel.id.isBlank()) Selection(query = channel.title) else Selection(parent = channel))
            }
            if (settings) Settings(lib,{ settings = false },{ authorize(true) },{ check++ })
            if (importing) ImportSheet(lib,{ importing = false }) {
                importing = false
                filePicker.launch(arrayOf("video/*","audio/*"))
            }
            if (!pip) UpdatePrompt(lib,check)
        }
    }
}

@Composable
fun SearchBox(lib: Library, initial: String, dismiss: () -> Unit, search: (String) -> Unit) {
    var field by remember { mutableStateOf(TextFieldValue(initial,TextRange(initial.length))) }
    val focus = remember { FocusRequester() }
    val query = field.text.trim()
    val send = { if (query.isNotEmpty()) search(query) }
    var online by remember(query) { mutableStateOf(emptyList<String>()) }
    var loading by remember(query) { mutableStateOf(false) }
    val recent = if ("incognito" in lib.filters) emptyList() else lib.searches
        .filter { it.contains(query,true) }.take(if (query.isEmpty()) 12 else 3)
    val local = if (query.isEmpty() || !canSuggest(query)) emptyList() else {
        val history = if ("incognito" in lib.filters) emptyList() else lib.history
        (lib.saved + history).map { it.title }.filter { it.contains(query,true) }.take(4)
    }
    val suggestions = (recent + online + local).distinctBy { it.lowercase() }.take(14)
    LaunchedEffect(query) {
        if (canSuggest(query)) {
            delay(200)
            loading = true
            online = searchSuggestions(query)
            loading = false
        }
    }
    Row(Modifier.fillMaxWidth().padding(end = 8.dp,top = 6.dp,bottom = 6.dp),verticalAlignment = Alignment.CenterVertically) {
        IconButton(dismiss) { Icon(Icons.AutoMirrored.Rounded.ArrowBack,"Close search") }
        TextField(field,{ field = it },Modifier.weight(1f).focusRequester(focus),
            placeholder = { Text(if (lib.music) "Search music" else "Search videos or paste a link",maxLines = 1) },
            shape = RoundedCornerShape(28.dp),singleLine = true,
            colors = TextFieldDefaults.colors(focusedIndicatorColor = Color.Transparent,unfocusedIndicatorColor = Color.Transparent),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),keyboardActions = KeyboardActions(onSearch = { send() }),
            trailingIcon = {
                if (field.text.isNotEmpty()) IconButton({ field = TextFieldValue(""); focus.requestFocus() }) {
                    Icon(Icons.Rounded.Close,"Clear search")
                }
            })
        IconButton(send,enabled = query.isNotEmpty()) { Icon(Icons.Rounded.Search,"Submit search") }
    }
    if (loading) LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp))
    key(query) {
        LazyColumn(Modifier.fillMaxSize().imePadding()) {
            items(suggestions,key = { it }) { suggestion ->
                val previous = suggestion in recent
                Row(Modifier.fillMaxWidth().clickable { search(suggestion) }
                    .padding(start = 16.dp,end = 4.dp).heightIn(min = 54.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (previous) Icons.Rounded.History else Icons.Rounded.Search,null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(suggestion,Modifier.weight(1f).padding(horizontal = 14.dp,vertical = 8.dp),
                        maxLines = 2,overflow = TextOverflow.Ellipsis)
                    if (previous) IconButton({ lib.removeSearch(suggestion) }) {
                        Icon(Icons.Rounded.Close,"Remove from search history",Modifier.size(18.dp))
                    }
                    IconButton({
                        field = TextFieldValue(suggestion,TextRange(suggestion.length))
                        focus.requestFocus()
                    }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack,"Edit suggestion",Modifier.rotate(45f))
                    }
                }
            }
        }
    }
    LaunchedEffect(Unit) { focus.requestFocus() }
}

@Composable
fun Heading(text: String) {
    Text(text,Modifier.padding(start = 16.dp,top = 20.dp,bottom = 10.dp,end = 16.dp),
        fontWeight = FontWeight.Bold, fontSize = 21.sp,letterSpacing = (-.5).sp)
}

@Composable
fun Options(values: List<String>, active: String, choose: (String) -> Unit) {
    LazyRow(contentPadding = PaddingValues(horizontal = 14.dp),horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(values,key = { it }) { option ->
            FilterChip(option == active,{ choose(option) },label = { Text(option) },
                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MaterialTheme.colorScheme.onSurface,
                    selectedLabelColor = MaterialTheme.colorScheme.surface))
        }
    }
}

@Composable
fun Empty(icon: ImageVector,title: String, detail: String, action: String, click: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(28.dp),horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(icon,null,Modifier.size(48.dp),tint = MaterialTheme.colorScheme.primary)
        Text(title,style = MaterialTheme.typography.titleLarge,fontWeight = FontWeight.Bold)
        Text(detail,color = MaterialTheme.colorScheme.onSurfaceVariant)
        Button(click) { Text(action) }
    }
}

fun Context.openWeb(url: String) {
    runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
        .onFailure { Toast.makeText(this,"No compatible browser installed",Toast.LENGTH_SHORT).show() }
}
