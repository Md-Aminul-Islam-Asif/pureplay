package com.pureplay.player

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.*
import java.util.Locale

/** A visible official embed. No JavaScript interface into Android, no account login here. */
@SuppressLint("SetJavaScriptEnabled")
class WebPlayer(context: Context, id: String, filterAds: Boolean) : WebView(context) {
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
        webViewClient = object : FilteredWebClient(filterAds) {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                if (!request.isForMainFrame) return false
                if (request.url.scheme == "https" && request.hasGesture()) {
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, request.url)) }
                }
                return true
            }
        }
        val origin = "https://${context.packageName.lowercase(Locale.ROOT)}"
        loadDataWithBaseURL("$origin/", """
          <!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1">
          <style>*{margin:0;border:0}body{background:#000}iframe{position:fixed;inset:0;width:100%;height:100%}</style>
          </head><body><div id="player"></div><script>
          var player, skip=[];
          function onYouTubeIframeAPIReady(){
            player=new YT.Player('player',{videoId:'$id',playerVars:{
              playsinline:1,autoplay:1,fs:0,origin:'$origin'
            }});
          }
          setInterval(function(){
            if(!skip.length||!player||!player.getCurrentTime||player.getPlayerState()!==1)return;
            const t=player.getCurrentTime();
            const part=skip.find(([a,b])=>a<=t&&t<b);
            if(part){skip=skip.filter(x=>x!==part);player.seekTo(part[1],true)}
          },500);
          </script><script src="https://www.youtube.com/iframe_api"></script></body></html>
        """.trimIndent(), "text/html", "utf-8", null)
    }
    fun skip(ranges: List<Pair<Double,Double>>) {
        val data = ranges.filter { it.first.isFinite() && it.second.isFinite() }
            .joinToString(",") { "[${it.first},${it.second}]" }
        evaluateJavascript("window.skip=[$data]", null)
    }
    fun seek(seconds: Int) { evaluateJavascript("window.player?.seekTo?.($seconds,true)", null) }
    fun pauseVideo() { evaluateJavascript("window.player?.pauseVideo?.()", null); onPause() }
}
