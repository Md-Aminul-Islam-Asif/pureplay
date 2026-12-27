package com.pureplay.player

private val advertisingHosts = setOf(
    "doubleclick.net", "doubleclick.com", "googlesyndication.com", "googleadservices.com",
    "adservice.google.com", "adsrvr.org", "adnxs.com", "amazon-adsystem.com",
    "googletagservices.com", "ads.youtube.com", "ads.ytimg.com", "admob.com",
    "pubmatic.com", "rubiconproject.com", "openx.net", "casalemedia.com",
    "criteo.com", "criteo.net", "adsystem.com", "adsafeprotected.com"
)

private val youtubeAdPaths = listOf(
    "/pagead", "/api/stats/ads", "/ptracking/ads", "/get_midroll_info",
    "/youtubei/v1/player/ad_break", "/youtubei/v1/player/ad_placement",
    "/youtubei/v1/ads", "/ad_data", "/ad_break"
)

private fun String.matchesDomain(domain: String) = this == domain || endsWith(".$domain")
private fun String.matchesPath(root: String) = this == root || startsWith("$root/")

/** Match host and path boundaries, never a search term, video ID or arbitrary query string. */
fun filterAdRequest(host: String?, mainDocument: Boolean, path: String = ""): Boolean {
    if (mainDocument || host == null) return false
    val name = host.lowercase().trimEnd('.')
    if (advertisingHosts.any { name.matchesDomain(it) }) return true
    return when {
        name.matchesDomain("youtube.com") || name.matchesDomain("youtube-nocookie.com") ->
            youtubeAdPaths.any { path.matchesPath(it) }
        name.matchesDomain("google.com") -> path.matchesPath("/pagead") || path.matchesPath("/ads/measurement")
        else -> false
    }
}

fun guestHost(host: String?) = host?.lowercase() in setOf(
    "youtube.com", "www.youtube.com", "m.youtube.com", "music.youtube.com",
    "youtu.be", "consent.youtube.com", "consent.google.com"
)
