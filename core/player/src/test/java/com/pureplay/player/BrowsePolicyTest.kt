package com.pureplay.player

import org.junit.Assert.*
import org.junit.Test

class BrowsePolicyTest {
    @Test fun adNetworkOnly() {
        assertTrue(filterAdRequest("ad.doubleclick.net", false))
        assertTrue(filterAdRequest("GOOGLESYNDICATION.COM.", false))
        assertFalse(filterAdRequest("doubleclick.net", true))
        assertFalse(filterAdRequest("notdoubleclick.net", false))
        assertFalse(filterAdRequest("m.youtube.com", false))
        assertFalse(filterAdRequest("example.googlevideo.com", false))
    }
    @Test fun videoAndShortsAdPaths() {
        for (host in listOf("m.youtube.com","www.youtube.com","www.youtube-nocookie.com")) {
            assertTrue(filterAdRequest(host,false,"/pagead/interaction"))
            assertTrue(filterAdRequest(host,false,"/youtubei/v1/player/ad_break"))
            assertTrue(filterAdRequest(host,false,"/api/stats/ads"))
            assertFalse(filterAdRequest(host,true,"/api/stats/ads"))
            assertFalse(filterAdRequest(host,false,"/youtubei/v1/player"))
            assertFalse(filterAdRequest(host,false,"/youtubei/v1/player/ad_breakfast"))
            assertFalse(filterAdRequest(host,false,"/shorts/abc123"))
            assertFalse(filterAdRequest(host,false,"/results"))
        }
        assertFalse(filterAdRequest("notyoutube.com",false,"/pagead/test"))
        assertFalse(filterAdRequest("r1.googlevideo.com",false,"/videoplayback"))
    }
    @Test fun trustedPages() {
        assertTrue(guestHost("m.youtube.com"))
        assertFalse(guestHost("youtube.com.example.org"))
        assertFalse(guestHost("accounts.google.com"))
    }
}
