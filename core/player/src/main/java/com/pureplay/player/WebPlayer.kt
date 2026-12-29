package com.pureplay.player

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.*

/** Player-only fallback for videos with no directly playable public format. */
@SuppressLint("SetJavaScriptEnabled")
class WebPlayer(context: Context, id: String, filterAds: Boolean) : WebView(context) {
    private var ranges = "[]"
    private var target: Int? = null
    private var ready = false

    init {
        require(id.matches(Regex("[a-zA-Z0-9_-]{11}")))
        setBackgroundColor(android.graphics.Color.BLACK)
        settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            mediaPlaybackRequiresUserGesture = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        }
        CookieManager.getInstance().setAcceptThirdPartyCookies(this,false)
        webViewClient = object : FilteredWebClient(filterAds) {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                if (!request.isForMainFrame) return false
                if (request.url.scheme == "https" && request.hasGesture()) {
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, request.url)) }
                }
                return true
            }

            override fun onPageFinished(view: WebView, url: String?) {
                if (url == null || Uri.parse(url).host != "www.youtube.com") return
                super.onPageFinished(view,url)
                ready = true
                evaluateJavascript("""
                    if (!window.purePlayTimer) {
                      window.purePlayTimer = setInterval(() => {
                        const video = document.querySelector('video');
                        if (!video || !video.readyState || document.querySelector('.ad-showing')) return;
                        if (window.purePlaySeek != null) {
                          video.currentTime = window.purePlaySeek;
                          window.purePlaySeek = null;
                        }
                        const t = video.currentTime;
                        const part = window.purePlayRanges?.find(([a,b]) => a <= t && t < b);
                        if (part) video.currentTime = part[1];
                      }, 400);
                    }
                """.trimIndent(), null)
                updatePlayback()
            }
        }
        loadUrl("https://www.youtube.com/embed/$id?playsinline=1&autoplay=1&fs=0",
            mapOf("Referer" to "https://${context.packageName}/"))
    }

    private fun updatePlayback() {
        if (!ready) return
        val seek = target?.let { "window.purePlaySeek=$it;" }.orEmpty()
        evaluateJavascript("window.purePlayRanges=$ranges;$seek", null)
        target = null
    }

    fun skip(segments: List<Pair<Double,Double>>) {
        ranges = segments.filter { it.first.isFinite() && it.second.isFinite() }
            .joinToString(",", "[", "]") { "[${it.first},${it.second}]" }
        updatePlayback()
    }

    fun seek(seconds: Int) {
        target = seconds
        updatePlayback()
    }

    fun pauseVideo() {
        evaluateJavascript("document.querySelector('video')?.pause()", null)
        onPause()
    }
}
