package com.pureplay.engine

import android.text.Html
import android.util.Xml
import kotlinx.coroutines.*
import okhttp3.*
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.IOException
import java.io.StringReader
import java.time.Duration
import java.util.Locale
import java.util.concurrent.TimeUnit

class YouTube(private val key: String, private val bearer: String?, private val certificate: String) : Catalog {
    val connected get() = !bearer.isNullOrBlank()
    val configured get() = connected || key.isNotBlank()
    private val musicCatalog = MusicCatalog(http)

    suspend fun extractedSource(id: String, music: Boolean): PublicVideo? = withContext(Dispatchers.IO) {
        try {
            ExtractorSource.resolve(id,music)
        } catch (_: LinkageError) {
            null
        } catch (_: Exception) {
            ensureActive()
            null
        }
    }

    suspend fun publicSource(id: String, music: Boolean): PublicVideo? = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder().url("https://www.youtube.com/watch?v=$id").build()
            http.newBuilder().callTimeout(4, TimeUnit.SECONDS).build().newCall(request).execute().use {
                if (it.isSuccessful) publicVideo(it.body?.string().orEmpty(),id,music) else null
            }
        } catch (_: Exception) {
            ensureActive()
            null
        }
    }

    private fun listings(query: String, music: Boolean, filter: SearchFilter, selection: Selection? = null): List<Entry> {
        val url = youtubePage(query,music,filter).replaceFirst("https://m.youtube.com/", "https://www.youtube.com/")
        val page = GuestSearch.page(get(url,emptyMap()),filter)
        if (selection != null && page.next != null) synchronized(cache) { continuations[selection] = page }
        return page.entries
    }

    private val continuations = object : LinkedHashMap<Selection,GuestPage>() {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Selection,GuestPage>) = size > 12
    }
    fun hasMore(selection: Selection) = synchronized(cache) { selection in continuations }

    suspend fun more(selection: Selection): List<Entry> = withContext(Dispatchers.IO) {
        val page = synchronized(cache) { continuations[selection] } ?: return@withContext browse(selection)
        val client = JSONObject().put("clientName",page.client).put("clientVersion",page.version)
        val origin = if (page.client == "MWEB") "https://m.youtube.com" else "https://www.youtube.com"
        val payload = JSONObject().put("context",JSONObject().put("client",client)).put("continuation",page.next)
        val request = Request.Builder().url("$origin/youtubei/v1/search?prettyPrint=false")
            .header("Origin",origin)
            .post(payload.toString().toRequestBody("application/json".toMediaType())).build()
        val next = http.newCall(request).execute().use {
            if (!it.isSuccessful) throw IOException("Couldn’t load more results.")
            GuestSearch.continuation(JSONObject(it.body?.string().orEmpty()),selection.filter,page.version)
        }
        ensureActive()
        synchronized(cache) {
            if (continuations[selection] !== page) return@synchronized cache[selection]?.second ?: page.entries
            val entries = (page.entries + next.entries).distinctBy { it.id }
            if (next.next == null || next.next == page.next || next.entries.isEmpty()) continuations.remove(selection)
            else continuations[selection] = next.copy(entries = entries,client = page.client)
            cache[selection] = android.os.SystemClock.elapsedRealtime() to entries
            entries
        }
    }

    private fun get(endpoint: String, params: Map<String,String>, google: Boolean = false): String {
        val url = endpoint.toHttpUrl().newBuilder()
        params.forEach { (k, v) -> url.addQueryParameter(k,v) }
        val request = Request.Builder()
        if (google) {
            require(url.build().host == "www.googleapis.com")
            if (connected) request.header("Authorization", "Bearer $bearer")
            else {
                if (key.isBlank()) throw IOException("Connect Google in Settings for this feature.")
                request.header("X-Goog-Api-Key", key)
                request.header("X-Android-Package", "com.pureplay.app")
                request.header("X-Android-Cert", certificate)
            }
        }
        return http.newCall(request.url(url.build()).build()).execute().use {
            if (!it.isSuccessful) throw IOException(when (it.code) {
                401 -> "Google access expired. Reconnect in Settings."
                403 -> "Access is unavailable. Check permissions or the daily YouTube quota."
                else -> "Couldn’t load this page (HTTP ${it.code})."
            })
            it.body?.string() ?: throw IOException("No response from the service.")
        }
    }

    private fun items(resource: String, vararg params: Pair<String,String>): List<JSONObject> {
        val query = mapOf("part" to "snippet", "maxResults" to "25") + params
        val result = JSONObject(get("https://www.googleapis.com/youtube/v3/$resource", query, true)).getJSONArray("items")
        return List(result.length()) { result.getJSONObject(it) }
    }
    private fun entry(row: JSONObject, type: String = "video"): Entry {
        val s = row.getJSONObject("snippet")
        val thumbs = s.optJSONObject("thumbnails")
        val image = listOf("maxres","high","medium","default").firstNotNullOfOrNull {
            thumbs?.optJSONObject(it)?.optString("url")
        }.orEmpty()
        val id = s.optJSONObject("resourceId")?.let { it.optString(if (type == "channel") "channelId" else "videoId") }
            ?: row.optJSONObject("id")?.optString("videoId") ?: row.getString("id")
        val duration = if (s.optString("liveBroadcastContent") == "live") "LIVE"
            else row.optJSONObject("contentDetails")?.optString("duration")?.let {
                runCatching { clock(Duration.parse(it).seconds) }.getOrNull()
            }.orEmpty()
        return Entry(id, Html.fromHtml(s.getString("title"), 0).toString(),
            s.optString("videoOwnerChannelTitle", s.optString("channelTitle")), image, duration, s.optString("description"), type,
            embeddable = row.optJSONObject("status")?.optBoolean("embeddable",true) ?: true)
    }

    private fun videos(ids: List<String>, kind: String): List<Entry> {
        if (ids.isEmpty()) return emptyList()
        val byId = items("videos", "id" to ids.joinToString(","), "part" to "snippet,contentDetails,status")
            .associate { it.getString("id") to entry(it, kind) }
        return ids.mapNotNull { byId[it] }
    }

    // Per-session bounded memory cache. Returning from a watch page must not repeat a search.
    private val cache = object : LinkedHashMap<Selection, Pair<Long,List<Entry>>>() {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Selection,Pair<Long,List<Entry>>>) = size > 12
    }

    override suspend fun browse(selection: Selection): List<Entry> {
        val hit = synchronized(cache) { cache[selection] }
        if (hit != null && android.os.SystemClock.elapsedRealtime() - hit.first < 180_000) return hit.second
        synchronized(cache) { continuations.remove(selection) }
        val result = load(selection)
        if (result.isNotEmpty()) synchronized(cache) {
            cache[selection] = android.os.SystemClock.elapsedRealtime() to result
        }
        return result
    }

    private suspend fun load(selection: Selection): List<Entry> = withContext(Dispatchers.IO) {
        val (section, music, category, query, parent) = selection
        linkId(query)?.let { id ->
            val short = query.contains("/shorts/")
            val result = if (!configured) emptyList() else try {
                videos(listOf(id), if (short) "short" else "video")
            } catch (_: IOException) { emptyList() }
            return@withContext result.ifEmpty { listOf(Entry.video(id, short = short)) }
        }
        if (selection.needsWebSearch()) return@withContext listings(query,false,SearchFilter.ALL)
        if (music && section == "Home" && parent == null && selection.filter == SearchFilter.ALL) {
            val tracks = try {
                musicCatalog.load(query.ifBlank { category.takeUnless { it == "All" }.orEmpty() })
            } catch (_: Exception) {
                ensureActive()
                emptyList()
            }
            if (tracks.isNotEmpty()) return@withContext tracks
        }
        when {
            parent?.kind == "playlist" -> videos(items("playlistItems", "playlistId" to parent.id)
                .map { entry(it).id }, "video")
            section == "Subscriptions" -> items("subscriptions", "mine" to "true", "order" to "alphabetical").map { entry(it,"channel") }
            section == "Playlists" -> items("playlists", "mine" to "true").map { entry(it,"playlist") }
            section == "Likes" -> items("videos", "myRating" to "like", "part" to "snippet,contentDetails,status").map { entry(it) }
            !configured && query.isNotBlank() -> listings(query,music,selection.filter,selection)
            !configured -> {
                val shorts = section == "Shorts"
                val results = try {
                    when {
                        shorts -> listings("#shorts",false,SearchFilter.ALL).filter { it.kind == "short" }
                        music -> listings("new releases",true,SearchFilter.ALL)
                        else -> listings("",false,SearchFilter.ALL)
                    }
                } catch (_: Exception) {
                    ensureActive()
                    emptyList()
                }
                results.ifEmpty { feeds(music,shorts,category) }
            }
            query.isNotBlank() || parent != null || section == "Shorts" || category !in categories -> {
                val search = selection.searchParameters().toMutableMap()
                if (parent != null) {
                    search.remove("q")
                    search["channelId"] = parent.id
                    search["order"] = "date"
                } else if (section == "Shorts") {
                    search["q"] = "#shorts"
                    search["videoDuration"] = "short"
                }
                videos(items("search", *search.toList().toTypedArray()).map { entry(it).id },
                    if (section == "Shorts" || selection.filter == SearchFilter.SHORTS) "short" else "video")
            }
            else -> {
                val options = mutableMapOf("chart" to "mostPopular", "part" to "snippet,contentDetails,status",
                    "regionCode" to (Locale.getDefault().country.takeIf { it.length == 2 } ?: "US"))
                if (music) options["videoCategoryId"] = "10"
                else categories[category]?.takeIf { it.isNotEmpty() }?.let { options["videoCategoryId"] = it }
                val trending = items("videos", *options.toList().toTypedArray()).map { entry(it) }
                if (connected && category == "All") {
                    val personal = runCatching {
                        if (music) items("videos", "myRating" to "like", "part" to "snippet,contentDetails,status")
                            .filter { it.getJSONObject("snippet").optString("categoryId") == "10" }.map { entry(it) }
                        else {
                            val channels = items("subscriptions", "mine" to "true", "order" to "relevance")
                                .take(4).map { entry(it,"channel").id }
                            val recent = channels.map { id -> async {
                                runCatching {
                                    items("playlistItems", "playlistId" to ("UU"+id.drop(2)), "maxResults" to "2").map { entry(it).id }
                                }.getOrDefault(emptyList())
                            } }.awaitAll().flatten()
                            videos(recent, "video")
                        }
                    }.getOrDefault(emptyList())
                    personal + trending
                } else trending
            }
        }.distinctBy { it.id }
    }

    private suspend fun feeds(music: Boolean, shorts: Boolean, category: String): List<Entry> = coroutineScope {
        val sources = when {
            music -> channels.getValue("Music")
            category in channels -> channels.getValue(category)
            else -> channels.values.flatten()
        }
        val batches = sources.map { id -> async {
            try { parseFeed(get("https://www.youtube.com/feeds/videos.xml", mapOf("channel_id" to id))) }
            catch (e: Exception) { ensureActive(); emptyList() }
        } }.awaitAll()
        if (batches.all { it.isEmpty() }) throw IOException("Couldn’t reach the guest feeds. Try a YouTube link in search.")
        val mixed = (0..14).flatMap { n -> batches.mapNotNull { it.getOrNull(n) } }
        if (shorts) mixed.filter { it.kind == "short" } else mixed
    }

    private fun parseFeed(xml: String): List<Entry> {
        val reader = Xml.newPullParser()
        reader.setInput(StringReader(xml))
        val list = mutableListOf<Entry>()
        var id = ""
        var title = ""
        var author = ""
        var inside = false
        var isShort = false
        var description = ""
        while (reader.eventType != XmlPullParser.END_DOCUMENT) {
            if (reader.eventType == XmlPullParser.START_TAG) {
                if (reader.name == "entry") { inside = true; id = ""; title = ""; author = ""; description = ""; isShort = false }
                if (inside) when (reader.name.substringAfter(':')) {
                    "description" -> description = reader.nextText()
                    "link" -> isShort = isShort || reader.getAttributeValue(null,"href").orEmpty().contains("/shorts/")
                    "videoId" -> id = reader.nextText()
                    "title" -> title = reader.nextText()
                    "name" -> author = reader.nextText()
                }
            } else if (reader.eventType == XmlPullParser.END_TAG && reader.name == "entry") {
                if (id.length == 11) list.add(Entry.video(id,title,author,isShort || title.contains("#shorts",true)).copy(description = description))
                inside = false
            }
            reader.next()
        }
        return list
    }

    override suspend fun comments(id: String) = withContext(Dispatchers.IO) {
        items("commentThreads", "videoId" to id, "textFormat" to "plainText", "order" to "relevance").map {
            val s = it.getJSONObject("snippet").getJSONObject("topLevelComment").getJSONObject("snippet")
            Comment(s.getString("authorDisplayName"), s.getString("textDisplay"))
        }
    }

    override suspend fun segments(id: String) = withContext(Dispatchers.IO) {
        val data = JSONArray(get("https://sponsor.ajay.app/api/skipSegments",
            mapOf("videoID" to id, "categories" to JSONArray(listOf("sponsor","intro","outro","selfpromo")).toString())))
        List(data.length()) { i ->
            val item = data.getJSONObject(i)
            val times = item.getJSONArray("segment")
            Segment(times.getDouble(0), times.getDouble(1), item.getString("category"))
        }.filter { it.start >= 0 && it.end > it.start && it.end.isFinite() }
    }
    override suspend fun dislikes(id: String) = withContext(Dispatchers.IO) {
        JSONObject(get("https://returnyoutubedislikeapi.com/votes",mapOf("videoId" to id))).getLong("dislikes")
    }

    companion object {
        private val http = OkHttpClient.Builder().callTimeout(18, TimeUnit.SECONDS)
            .followSslRedirects(false).followRedirects(false).build()
        val categories = linkedMapOf("All" to "", "Music" to "10", "Gaming" to "20", "Science" to "28", "Sports" to "17")
        val channels = mapOf(
            "Science" to listOf("UCsXVk37bltHxD1rDPwtNM8Q", "UCHnyfMqiRRG1u-2MsSQLbXA"),
            "Music" to listOf("UC4eYXhJI4-7wSWc8UNRwD4A","UCJ6td3C9QlPO9O_J5dF4ZzA"),
            "Gaming" to listOf("UC4w1YQAJMWOz4qtxinq55LQ","UCIPPMRA040LQr5QPyJEbmXA"),
            "Sports" to listOf("UCWJ2lWNubArHWmf3FIHbfcQ","UCpcTrCXblq78GZrTUTLWeBw")
        )
    }
}
