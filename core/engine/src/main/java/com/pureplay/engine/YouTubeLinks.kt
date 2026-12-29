package com.pureplay.engine

import java.net.URLEncoder
import java.net.URI

/** Treat ordinary eleven-letter words as searches. Explicit IDs can be prefixed with id:. */
fun linkId(text: String): String? {
    val raw = text.trim()
    if (raw.startsWith("id:")) return youtubeId(raw.drop(3))
    if (raw.all { it.isLetterOrDigit() || it == '_' || it == '-' }) return null
    return youtubeId(raw)
}

fun videoUrl(item: Entry): String {
    require(item.youtube && youtubeId(item.id) == item.id)
    return if (item.kind == "short") "https://m.youtube.com/shorts/${item.id}"
        else "https://m.youtube.com/watch?v=${item.id}"
}

fun youtubePage(query: String = "", music: Boolean = false, filter: SearchFilter = SearchFilter.ALL): String {
    val raw = query.trim()
    linkId(raw)?.let { return videoUrl(Entry.video(it,short = raw.contains("/shorts/"))) }
    if (raw.isEmpty()) return if (music) "https://music.youtube.com/" else "https://m.youtube.com/"
    val url = runCatching { URI(raw) }.getOrNull()
    if (url != null && url.scheme == "https" && url.host in setOf("youtube.com","www.youtube.com","m.youtube.com","music.youtube.com")
        && url.userInfo == null && url.port == -1 && (url.path == "/playlist" || url.path.startsWith("/@") || url.path.startsWith("/channel/"))) {
        return "https://m.youtube.com" + url.rawPath + (url.rawQuery?.let { "?$it" } ?: "")
    }
    val terms = listOfNotNull(raw,if (music) "music" else null,
        if (filter == SearchFilter.SHORTS) "#shorts" else null).joinToString(" ")
    fun encode(value: String) = URLEncoder.encode(value,"UTF-8").replace("+","%20")
    return "https://m.youtube.com/results?search_query=" + encode(terms) +
        (filter.webParam?.let { "&sp=" + encode(it) } ?: "")
}

fun Selection.needsWebSearch(): Boolean =
    query.isNotBlank() && linkId(query) == null && !youtubePage(query).startsWith("https://m.youtube.com/results?")
