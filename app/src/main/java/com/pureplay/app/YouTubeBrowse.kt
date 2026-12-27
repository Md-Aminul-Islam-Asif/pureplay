package com.pureplay.app

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.webkit.*
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.pureplay.engine.*
import com.pureplay.player.FilteredWebClient
import com.pureplay.player.guestHost

fun Context.officialYouTube(url: String): Boolean {
    val uri = Uri.parse(url)
    if (uri.scheme != "https" || !guestHost(uri.host)) return false
    val intent = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    return runCatching {
        startActivity(intent.setPackage("com.google.android.youtube"))
        true
    }.getOrElse {
        runCatching { startActivity(intent.setPackage(null)); true }.getOrDefault(false)
    }
}

/** Full mobile browsing without extracting page data or sharing the API's OAuth grant. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YouTubeBrowse(host: MainActivity, lib: Library, initial: String) {
    val web = remember { WebView(host) }
    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    var hasHistory by remember { mutableStateOf(false) }
    var current by remember { mutableStateOf(initial) }
    var full by remember { mutableStateOf<View?>(null) }
    var customCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }
    val blockAds = "allowGuestAds" !in lib.filters

    fun hideFull() {
        val callback = customCallback
        customCallback = null
        full = null
        callback?.onCustomViewHidden()
    }
    fun back() {
        when {
            full != null -> hideFull()
            web.canGoBack() -> web.goBack()
            else -> lib.browserUrl = null
        }
    }
    BackHandler { back() }
    DisposableEffect(full != null) {
        val controller = WindowCompat.getInsetsController(host.window,host.window.decorView)
        if (full != null) controller.hide(WindowInsetsCompat.Type.systemBars())
        onDispose { controller.show(WindowInsetsCompat.Type.systemBars()) }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { web.onPause() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { web.onResume() }
    DisposableEffect(web) {
        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowContentAccess = false
            allowFileAccess = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            mediaPlaybackRequiresUserGesture = true
        }
        CookieManager.getInstance().setAcceptThirdPartyCookies(web,false)
        web.webChromeClient = object : WebChromeClient() {
            override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                if (full != null) { callback.onCustomViewHidden(); return }
                customCallback = callback
                full = view
            }
            override fun onHideCustomView() { hideFull() }
        }
        web.webViewClient = object : FilteredWebClient(blockAds) {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                if (!request.isForMainFrame) return false
                val url = request.url
                if (url.scheme == "https" && guestHost(url.host) && url.userInfo == null && url.port in listOf(-1,443)) return false
                if (request.hasGesture() && url.scheme == "https") host.openWeb(url.toString())
                else if (url.host == "accounts.google.com" || url.scheme == "intent") {
                    lib.message = "Tap YouTube ↗ to continue in the official app."
                }
                return true
            }
            override fun onPageStarted(view: WebView, url: String?, favicon: android.graphics.Bitmap?) {
                failed = false
                loading = true
            }
            override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
                if (url != null && guestHost(Uri.parse(url).host)) current = url
                hasHistory = view.canGoBack()
            }
            override fun onPageFinished(view: WebView, url: String?) {
                super.onPageFinished(view,url)
                loading = false
                hasHistory = view.canGoBack()
            }
            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (request.isForMainFrame) { loading = false; failed = true }
            }
            override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: WebResourceResponse) {
                if (request.isForMainFrame && response.statusCode >= 400) { loading = false; failed = true }
            }
        }
        web.loadUrl(initial)
        onDispose {
            hideFull()
            web.stopLoading()
            web.webChromeClient = null
            web.webViewClient = WebViewClient()
            (web.parent as? ViewGroup)?.removeView(web)
            web.destroy()
        }
    }
    fun external() {
        if (!host.officialYouTube(current)) lib.message = "No YouTube app or browser available."
    }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
            Row(Modifier.fillMaxWidth().height(48.dp),verticalAlignment = Alignment.CenterVertically) {
                IconButton({ lib.browserUrl = null }) { Icon(Icons.Rounded.Close,"Close YouTube") }
                if (hasHistory) IconButton(::back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack,"Back") }
                IconButton({ web.reload() }) { Icon(Icons.Rounded.Refresh,"Reload") }
                Spacer(Modifier.weight(1f))
                linkId(current)?.let { id ->
                    val item = Entry.video(id,short = current.contains("/shorts/"))
                    IconButton({ lib.favorite(item.copy(title = web.title?.removeSuffix(" - YouTube") ?: item.title)) }) {
                        Icon(if (lib.saved.any { it.id == id }) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,"Save")
                    }
                }
                TextButton(::external) { Text("YouTube ↗") }
            }
            Box(Modifier.weight(1f)) {
                AndroidView(factory = { web },modifier = Modifier.fillMaxSize())
                if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (failed) Surface(Modifier.fillMaxSize()) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally,verticalArrangement = Arrangement.Center) {
                        Text("Couldn’t load YouTube")
                        Button({ web.loadUrl(current) }) { Text("Retry") }
                        TextButton(::external) { Text("Open YouTube app") }
                    }
                }
            }
        }
        full?.let { view ->
            AndroidView(factory = { view },modifier = Modifier.fillMaxSize().background(Color.Black))
        }
    }
}
