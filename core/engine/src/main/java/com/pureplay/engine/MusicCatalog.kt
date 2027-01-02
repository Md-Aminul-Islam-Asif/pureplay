package com.pureplay.engine

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive

enum class MusicFilter(val label: String, val params: String? = null) {
    ALL("All"),
    SONGS("Songs","EgWKAQIIAWoKEAkQBRAKEAMQBA=="),
    ALBUMS("Albums","EgWKAQIYAWoKEAkQBRAKEAMQBA=="),
    ARTISTS("Artists","EgWKAQIgAWoKEAkQBRAKEAMQBA=="),
    PLAYLISTS("Playlists","EgWKAQIoAWoKEAkQBRAKEAMQBA==")
}

/** Public Music shelves, artist pages, albums and playlists. */
internal class MusicCatalog(private val http: OkHttpClient) {
    @Volatile private var clientVersion: String? = null

    private val userAgent = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/143.0.0.0 Mobile Safari/537.36"

    suspend fun search(query: String): FeedPage = coroutineScope {
        val songs = async { runCatching { load(query,filter = MusicFilter.SONGS) }.getOrNull() }
        val albums = async { runCatching { load(query,filter = MusicFilter.ALBUMS) }.getOrNull() }
        val top = runCatching { load(query) }.getOrNull()
        val tracks = songs.await()
        val collections = albums.await()
        ensureActive()
        val entries = (top?.entries.orEmpty() + collections?.entries.orEmpty().take(4) +
            tracks?.entries.orEmpty()).distinctBy { it.id }
        FeedPage(entries,tracks?.next ?: top?.next)
    }

    fun load(query: String, browseId: String = "FEmusic_home", token: String? = null,
             filter: MusicFilter = MusicFilter.ALL): FeedPage {
        val origin = "https://music.youtube.com"
        val version = clientVersion ?: http.newCall(Request.Builder().url("$origin/")
            .header("User-Agent",userAgent).build()).execute().use {
            val html = it.body?.string().orEmpty()
            Regex(""""INNERTUBE_CLIENT_VERSION"\s*:\s*"([^"]+)"""").find(html)?.groupValues?.get(1)
                ?: throw java.io.IOException("Music catalog unavailable")
        }
        clientVersion = version
        val client = JSONObject().put("clientName","WEB_REMIX").put("clientVersion",version)
        val payload = JSONObject().put("context",JSONObject().put("client",client))
        val route = if (query.isBlank()) {
            payload.put("browseId",browseId)
            "browse"
        } else {
            payload.put("query",query)
            filter.params?.let { payload.put("params",it) }
            "search"
        }
        val url = okhttp3.HttpUrl.Builder().scheme("https").host("music.youtube.com")
            .addPathSegments("youtubei/v1/$route").addQueryParameter("prettyPrint","false")
        if (token != null) {
            payload.remove("browseId")
            payload.remove("query")
            payload.remove("params")
            payload.put("continuation",token)
            url.addQueryParameter("ctoken",token).addQueryParameter("continuation",token)
        }
        val request = Request.Builder().url(url.build())
            .header("User-Agent",userAgent)
            .header("Origin",origin).header("Referer","$origin/")
            .post(payload.toString().toRequestBody("application/json".toMediaType())).build()
        return http.newCall(request).execute().use {
            if (!it.isSuccessful) {
                clientVersion = null
                throw java.io.IOException("Music catalog unavailable")
            }
            val response = JSONObject(it.body?.string().orEmpty())
            val entries = musicEntries(response)
            val next = musicContinuation(response)
            if (next == null || next == token) FeedPage(entries)
            else FeedPage(entries) { load(query,browseId,next,filter) }
        }
    }
}

private val musicContainers = listOf("contents", "continuationContents", "singleColumnBrowseResultsRenderer",
    "twoColumnBrowseResultsRenderer","secondaryContents","tabbedSearchResultsRenderer","tabs","tabRenderer",
    "content","sectionListRenderer","musicShelfRenderer","musicCarouselShelfRenderer","musicCardShelfRenderer",
    "musicPlaylistShelfRenderer","gridRenderer","items","musicShelfContinuation","sectionListContinuation",
    "musicPlaylistShelfContinuation","gridContinuation","onResponseReceivedActions","appendContinuationItemsAction",
    "continuationItems","continuations")

private fun visitMusic(node: Any?, depth: Int = 0, visit: (JSONObject) -> Unit) {
    if (depth > 24) return
    when (node) {
        is JSONArray -> for (i in 0 until node.length()) visitMusic(node.opt(i),depth+1,visit)
        is JSONObject -> {
            visit(node)
            for (key in musicContainers) node.opt(key)?.let { visitMusic(it,depth+1,visit) }
        }
    }
}

internal fun musicContinuation(response: JSONObject): String? {
    var next: String? = null
    visitMusic(response) { node ->
        val token = node.optJSONObject("nextContinuationData")?.optString("continuation")
            ?: node.optJSONObject("continuationItemRenderer")?.optJSONObject("continuationEndpoint")
                ?.optJSONObject("continuationCommand")?.optString("token")
        if (!token.isNullOrBlank()) next = token
    }
    return next
}

internal fun musicEntries(response: JSONObject): List<Entry> {
    val cards = linkedMapOf<String,Entry>()
    fun JSONObject.text(key: String) = optJSONObject(key)?.optJSONArray("runs")
        ?.optJSONObject(0)?.optString("text").orEmpty()
    visitMusic(response) { node ->
        val row = node.optJSONObject("musicResponsiveListItemRenderer")
            ?: node.optJSONObject("musicTwoRowItemRenderer") ?: return@visitMusic
        fun column(index: Int) = row.optJSONArray("flexColumns")?.optJSONObject(index)
            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")?.text("text").orEmpty()
        val title = column(0).ifBlank { row.text("title") }
        if (title.isBlank()) return@visitMusic
        val artist = column(1).ifBlank { row.text("subtitle") }
        val endpoint = row.optJSONObject("navigationEndpoint")
        val id = row.optJSONObject("playlistItemData")?.optString("videoId")?.takeIf { it.isNotBlank() }
            ?: endpoint?.optJSONObject("watchEndpoint")?.optString("videoId").orEmpty()
        val thumbnails = (row.optJSONObject("thumbnail") ?: row.optJSONObject("thumbnailRenderer"))
            ?.optJSONObject("musicThumbnailRenderer")?.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
        val image = thumbnails?.optJSONObject(thumbnails.length()-1)?.optString("url").orEmpty()
            .takeIf { it.startsWith("https://") }.orEmpty()
        if (id.matches(Regex("[A-Za-z0-9_-]{11}"))) {
            val song = Entry.video(id,title,artist)
            val duration = row.optJSONArray("fixedColumns")?.optJSONObject(0)
                ?.optJSONObject("musicResponsiveListItemFixedColumnRenderer")?.text("text").orEmpty()
            cards.putIfAbsent(id,song.copy(album = column(2),duration = duration,image = image.ifEmpty { song.image }))
        } else {
            val browseId = endpoint?.optJSONObject("browseEndpoint")?.optString("browseId").orEmpty()
            val kind = when {
                browseId.startsWith("MPRE") -> "album"
                browseId.startsWith("UC") -> "artist"
                browseId.startsWith("VL") -> "musicPlaylist"
                else -> return@visitMusic
            }
            val label = when (kind) {
                "musicPlaylist" -> "Playlist"
                "artist" -> "Artist"
                else -> "Album"
            }
            cards.putIfAbsent(browseId,Entry(browseId,title,artist,image,label,kind = kind))
        }
    }
    return cards.values.toList()
}
