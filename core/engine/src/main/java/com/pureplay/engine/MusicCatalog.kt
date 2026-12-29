package com.pureplay.engine

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

/** Public Music shelves and search results. Only playable tracks become feed entries. */
internal class MusicCatalog(private val http: OkHttpClient) {
    @Volatile private var clientVersion: String? = null

    fun load(query: String): List<Entry> {
        val origin = "https://music.youtube.com"
        val version = clientVersion ?: http.newCall(Request.Builder().url("$origin/").build()).execute().use {
            val html = it.body?.string().orEmpty()
            Regex(""""INNERTUBE_CLIENT_VERSION"\s*:\s*"([^"]+)"""").find(html)?.groupValues?.get(1)
                ?: return emptyList()
        }
        clientVersion = version
        val client = JSONObject().put("clientName","WEB_REMIX").put("clientVersion",version)
        val payload = JSONObject().put("context",JSONObject().put("client",client))
        val route = if (query.isBlank()) {
            payload.put("browseId","FEmusic_home")
            "browse"
        } else {
            payload.put("query",query)
            "search"
        }
        val request = Request.Builder().url("$origin/youtubei/v1/$route?prettyPrint=false")
            .header("Origin",origin).header("Referer","$origin/")
            .post(payload.toString().toRequestBody("application/json".toMediaType())).build()
        return http.newCall(request).execute().use {
            if (!it.isSuccessful) {
                clientVersion = null
                return emptyList()
            }
            musicEntries(JSONObject(it.body?.string().orEmpty()))
        }
    }
}

internal fun musicEntries(response: JSONObject): List<Entry> {
    val cards = linkedMapOf<String, Entry>()
    val containers = listOf("singleColumnBrowseResultsRenderer", "tabbedSearchResultsRenderer",
        "tabs", "tabRenderer", "content", "sectionListRenderer", "contents", "musicShelfRenderer",
        "musicCarouselShelfRenderer", "musicCardShelfRenderer", "musicPlaylistShelfRenderer")
    fun JSONObject.text(key: String): String =
        optJSONObject(key)?.optJSONArray("runs")?.optJSONObject(0)?.optString("text").orEmpty()
    fun visit(node: Any?, depth: Int) {
        if (depth > 20 || cards.size >= 100) return
        when (node) {
            is JSONArray -> for (i in 0 until node.length()) visit(node.opt(i),depth+1)
            is JSONObject -> {
                val row = node.optJSONObject("musicResponsiveListItemRenderer")
                    ?: node.optJSONObject("musicTwoRowItemRenderer")
                if (row == null) {
                    for (key in containers) node.opt(key)?.let { visit(it,depth+1) }
                    return
                }
                val id = row.optJSONObject("playlistItemData")?.optString("videoId")?.takeIf { it.isNotBlank() }
                    ?: row.optJSONObject("navigationEndpoint")?.optJSONObject("watchEndpoint")?.optString("videoId")
                    ?: return
                if (!id.matches(Regex("[A-Za-z0-9_-]{11}"))) return
                fun column(index: Int) = row.optJSONArray("flexColumns")?.optJSONObject(index)
                    ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")?.text("text").orEmpty()
                val title = column(0).ifBlank { row.text("title") }
                val artist = column(1).ifBlank { row.text("subtitle") }
                if (title.isNotBlank()) cards.putIfAbsent(id, Entry.video(id,title,artist))
            }
        }
    }
    visit(response.optJSONObject("contents"),0)
    return cards.values.toList()
}
