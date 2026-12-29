package com.pureplay.player

import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import java.io.ByteArrayInputStream

open class FilteredWebClient(private val enabled: Boolean) : WebViewClient() {
    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
        if (!enabled || !filterAdRequest(request.url.host,request.isForMainFrame,request.url.path.orEmpty())) return null
        return WebResourceResponse("text/plain","utf-8",204,"No Content",emptyMap(),ByteArrayInputStream(byteArrayOf()))
    }

    // Run only inside the player document. No bridge to Android.
    override fun onPageFinished(view: WebView, url: String?) {
        if (enabled && url != null && android.net.Uri.parse(url).host in setOf("m.youtube.com","www.youtube.com","youtube.com","music.youtube.com")) {
            view.evaluateJavascript(GUEST_CLEANUP, null)
        }
    }

    private companion object {
        val GUEST_CLEANUP = """
            (() => {
              if (!['m.youtube.com','www.youtube.com','youtube.com','music.youtube.com'].includes(location.hostname)
                  || document.getElementById('pureplay-cosmetic')) return;
              const sheet = document.createElement('style');
              sheet.id = 'pureplay-cosmetic';
              sheet.textContent = `
                ytm-ad-slot-renderer, ytd-ad-slot-renderer, ytm-promoted-video-renderer,
                ytd-promoted-video-renderer, ytm-promoted-sparkles-web-renderer,
                ytd-promoted-sparkles-web-renderer, ytm-display-ad-renderer,
                ytd-display-ad-renderer, ytd-banner-promo-renderer, ytm-in-feed-ad-layout-renderer,
                ytd-in-feed-ad-layout-renderer, ytm-promoted-sparkles-text-search-renderer,
                ytd-promoted-sparkles-text-search-renderer, ytd-companion-slot-renderer,
                ytm-companion-slot-renderer, ytm-masthead-ad-renderer, #masthead-ad,
                #player-ads, .ytp-ad-overlay-container {display:none !important}
                .html5-video-player.ad-showing video {opacity:0 !important}
                .html5-video-player.ad-showing .html5-video-container::after {
                  content:"Waiting for video…"; position:absolute; inset:0; display:grid;
                  place-items:center; background:#111; color:white; pointer-events:none;
                }
              `;
              document.head.appendChild(sheet);
              // Use only the visible, enabled Skip control when YouTube offers it.
              const muted = new Map();
              let clicked = null;
              function refresh() {
                const ads = new Set(document.querySelectorAll('.html5-video-player.ad-showing video'));
                for (const [video, original] of muted) {
                  if (!ads.has(video)) {
                    muted.delete(video);
                    video.muted = original;
                  }
                }
                for (const video of ads) {
                  if (!muted.has(video)) muted.set(video, video.muted);
                  if (!video.muted) video.muted = true;
                }
                if (!ads.size) { clicked = null; return; }
                if (document.hidden) return;
                const buttons = document.querySelectorAll(
                  '.ad-showing button.ytp-skip-ad-button, .ad-showing button.ytp-ad-skip-button, .ad-showing button.ytp-ad-skip-button-modern'
                );
                for (const button of buttons) {
                  if (button.disabled || button.getAttribute('aria-disabled') === 'true' ||
                      !button.getClientRects().length) continue;
                  const style = getComputedStyle(button);
                  if (style.visibility !== 'visible' || style.opacity === '0') continue;
                  if (clicked !== button) { clicked = button; button.click(); }
                  return;
                }
                clicked = null;
              }
              new MutationObserver(records => {
                if (records.some(r => r.target.classList.contains('html5-video-player'))) refresh();
              }).observe(document.documentElement, {subtree:true, attributes:true, attributeFilter:['class']});
              setInterval(refresh, 300);
              refresh();
            })()
        """.trimIndent()
    }
}
