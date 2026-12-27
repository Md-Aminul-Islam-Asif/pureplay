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

    // Only the top-level mobile site. No bridge to Android and no access to the cross-origin iframe.
    override fun onPageFinished(view: WebView, url: String?) {
        if (enabled && url != null && android.net.Uri.parse(url).host in setOf("m.youtube.com","www.youtube.com","youtube.com")) {
            view.evaluateJavascript(GUEST_CLEANUP, null)
        }
    }

    private companion object {
        val GUEST_CLEANUP = """
            (() => {
              if (!['m.youtube.com','www.youtube.com','youtube.com'].includes(location.hostname)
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
              `;
              document.head.appendChild(sheet);
              // Use only the visible, enabled Skip control when YouTube offers it.
              const clicked = new WeakSet();
              setInterval(() => {
                if (document.hidden) return;
                const button = document.querySelector(
                  '.ad-showing button.ytp-skip-ad-button, .ad-showing button.ytp-ad-skip-button, .ad-showing button.ytp-ad-skip-button-modern'
                );
                if (!button || clicked.has(button) || button.disabled ||
                    button.getAttribute('aria-disabled') === 'true' || !button.getClientRects().length) return;
                const style = getComputedStyle(button);
                if (style.visibility !== 'visible' || style.opacity === '0') return;
                clicked.add(button);
                button.click();
              }, 600);
            })()
        """.trimIndent()
    }
}
