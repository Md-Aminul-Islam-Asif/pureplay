package com.pureplay.engine

import org.json.JSONObject

/** Source-independent items. Never store OAuth state or resolved transport URLs here. */
data class Entry(
    val id: String,
    val title: String,
    val author: String = "",
    val image: String = "",
    val duration: String = "",
    val description: String = "",
    val kind: String = "video",
    val album: String = "",
    val offline: String = "",
    val embeddable: Boolean = true,
    val musicTrack: Boolean = false
) {
    val youtube get() = kind == "video" || kind == "short"
    val musicCollection get() = kind in listOf("album","artist","musicPlaylist")
    val playable get() = !musicCollection && kind != "channel" && kind != "playlist"
    fun json() = JSONObject().put("id", id).put("title", title).put("author", author)
        .put("image", image).put("duration", duration).put("description", description)
        .put("kind", kind).put("album", album).put("offline", offline).put("embeddable",embeddable).put("musicTrack",musicTrack)

    companion object {
        fun parse(j: JSONObject) = Entry(j.getString("id"), j.getString("title"), j.optString("author"),
            j.optString("image"), j.optString("duration"), j.optString("description"), j.optString("kind","video"),
            j.optString("album"), j.optString("offline"), j.optBoolean("embeddable",true),j.optBoolean("musicTrack",false))
        fun video(id: String, title: String = "YouTube video", author: String = "YouTube", short: Boolean = false): Entry {
            require(Regex("[A-Za-z0-9_-]{11}").matches(id))
            return Entry(id, title, author, "https://i.ytimg.com/vi/$id/hqdefault.jpg", kind = if (short) "short" else "video")
        }
    }
}

data class Selection(val section: String = "Home", val music: Boolean = false,
    val category: String = "All", val query: String = "", val parent: Entry? = null, val filter: SearchFilter = SearchFilter.ALL,
    val musicFilter: MusicFilter = MusicFilter.ALL)
data class Segment(val start: Double, val end: Double, val category: String)
data class Comment(val author: String, val body: String, val avatar: String = "", val date: String = "",
                   val likes: Int = -1, val id: String = "")
data class Chapter(val seconds: Int, val title: String)

interface Catalog {
    suspend fun browse(selection: Selection): List<Entry>
    suspend fun comments(id: String): List<Comment>
    suspend fun segments(id: String): List<Segment>
    suspend fun dislikes(id: String): Long
}

fun youtubeId(text: String): String? {
    val raw = text.trim()
    if (Regex("[A-Za-z0-9_-]{11}").matches(raw)) return raw
    val url = runCatching { java.net.URI(raw) }.getOrNull() ?: return null
    if (url.scheme?.lowercase() !in setOf("http","https") || url.userInfo != null) return null
    return when (url.host?.lowercase()?.removePrefix("www.")) {
        "youtu.be" -> url.path.removePrefix("/").substringBefore("/")
        "youtube.com", "music.youtube.com", "m.youtube.com" -> when {
            url.path == "/watch" -> url.query?.split("&")?.find { it.startsWith("v=") }?.substring(2)
            url.path.startsWith("/shorts/") || url.path.startsWith("/live/") || url.path.startsWith("/embed/") -> url.path.split("/").getOrNull(2)
            else -> null
        }
        else -> null
    }?.takeIf { it.matches(Regex("[A-Za-z0-9_-]{11}")) }
}

fun chapters(description: String): List<Chapter> =
    Regex("""(?m)^\s*((?:\d{1,2}:)?\d{1,3}:\d{2})\s+[-–—]?\s*(.+)$""")
        .findAll(description).map {
            Chapter(it.groupValues[1].split(":").fold(0) { acc, d -> acc * 60 + d.toInt() }, it.groupValues[2].trim())
        }.sortedBy { it.seconds }.toList()

fun clock(seconds: Long): String {
    val s = seconds.coerceAtLeast(0)
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60)
        else "%d:%02d".format(s / 60, s % 60)
}
