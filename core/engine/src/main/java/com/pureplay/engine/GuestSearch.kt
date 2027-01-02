package com.pureplay.engine

import org.json.JSONArray
import org.json.JSONObject

enum class SearchFilter(val label: String, val webParam: String? = null) {
    ALL("All"), VIDEOS("Videos","EgIQAQ=="), SHORTS("Shorts"), LIVE("Live","EgJAAQ=="), RECENT("Recently uploaded","CAI=")
}

fun Selection.searchParameters(): Map<String,String> {
    val terms = query.trim().ifBlank { category }
    val params = mutableMapOf("q" to terms, "type" to "video", "maxResults" to "50")
    when (filter) {
        SearchFilter.SHORTS -> {
            params["q"] = "$terms #shorts"
            params["videoDuration"] = "short"
        }
        SearchFilter.LIVE -> params["eventType"] = "live"
        SearchFilter.RECENT -> params["order"] = "date"
        else -> Unit
    }
    if (music) params["videoCategoryId"] = "10"
    return params
}

internal data class GuestPage(val entries: List<Entry>, val next: String?, val version: String, val client: String = "WEB")

/** Some responses supply JSON inside an escaped JavaScript string. Decode data only. */
internal fun initialObject(text: String): JSONObject {
    val raw = text.trim().removeSuffix(";").trim()
    if (!raw.startsWith("'") || !raw.endsWith("'")) return JSONObject(raw)
    val escapes = Regex("""\\(x[0-9a-fA-F]{2}|u[0-9a-fA-F]{4}|.)""")
    val json = escapes.replace(raw.substring(1,raw.lastIndex)) {
        val part = it.groupValues[1]
        when (part) {
            "n" -> "\n"
            "r" -> "\r"
            "t" -> "\t"
            else -> if (part.length == 1) part else part.drop(1).toInt(16).toChar().toString()
        }
    }
    return JSONObject(json)
}

/** Only traverse listing containers, excluding promoted slots and unrelated metadata. */
internal object GuestSearch {
    private val assignment = Regex("""var\s+ytInitialData\s*=\s*""")
    private val idPattern = Regex("[a-zA-Z0-9_-]{11}")
    private val duration = Regex("""\d{1,3}:\d\d(?::\d\d)?""")

    fun parse(html: String, filter: SearchFilter) = page(html,filter).entries

    fun page(html: String, filter: SearchFilter): GuestPage {
        val empty = GuestPage(emptyList(),null,"")
        val start = (assignment.find(html)?.range?.last ?: return empty) + 1
        val end = html.indexOf("</script>",start).takeIf { it >= 0 } ?: return empty
        val root = initialObject(html.substring(start,end)).optJSONObject("contents")
            ?: return empty
        val primary = root.obj("twoColumnSearchResultsRenderer","primaryContents")
            ?: root.optJSONObject("singleColumnSearchResultsRenderer")
            ?: root.optJSONObject("twoColumnBrowseResultsRenderer")
            ?: root.optJSONObject("singleColumnBrowseResultsRenderer")
            ?: root.optJSONObject("sectionListRenderer") ?: root.optJSONObject("richGridRenderer") ?: return empty
        val version = Regex(""""INNERTUBE_CLIENT_VERSION"\s*:\s*"([^"]+)"""").find(html)?.groupValues?.get(1).orEmpty()
        val client = if (html.contains(""""clientName":"MWEB"""")) "MWEB" else "WEB"
        return read(primary,filter,version).copy(client = client)
    }

    fun continuation(response: JSONObject, filter: SearchFilter, version: String): GuestPage {
        val commands = response.optJSONArray("onResponseReceivedCommands")
            ?: response.optJSONArray("onResponseReceivedActions")
            ?: response.optJSONArray("onResponseReceivedEndpoints")
            ?: response.optJSONObject("continuationContents")
        return read(commands,filter,version)
    }

    private fun read(primary: Any?, filter: SearchFilter, version: String): GuestPage {
        var next: String? = null
        val cards = linkedMapOf<String,Entry>()
        fun visit(node: Any?, depth: Int) {
            if (depth > 22 || cards.size >= 100) return
            when (node) {
                is JSONArray -> for (i in 0 until node.length()) visit(node.opt(i),depth+1)
                is JSONObject -> {
                    val command = node.obj("continuationItemRenderer","continuationEndpoint","continuationCommand")
                    if (command != null && version.isNotBlank()) next = command.optString("token").takeIf { it.isNotBlank() }
                    val entry = card(node,filter)
                    if (entry != null) cards.putIfAbsent(entry.id,entry)
                    else for (key in containers) node.opt(key)?.let { visit(it,depth+1) }
                }
            }
        }
        visit(primary,0)
        return GuestPage(cards.values.toList(),next,version)
    }

    private val containers = listOf("sectionListRenderer","contents","itemSectionRenderer","shelfRenderer",
        "content","verticalListRenderer","horizontalListRenderer","reelShelfRenderer","items","richItemRenderer",
        "richGridRenderer","gridRenderer","tabs","tabRenderer","playlistVideoListRenderer","richSectionRenderer","richShelfRenderer",
        "appendContinuationItemsAction","continuationItems","reloadContinuationItemsCommand",
        "sectionListContinuation","richGridContinuation","playlistVideoListContinuation")

    private fun JSONObject.obj(vararg path: String): JSONObject? {
        var current = this
        for (name in path) current = current.optJSONObject(name) ?: return null
        return current
    }

    private fun JSONObject.label(key: String): String {
        val value = optJSONObject(key) ?: return ""
        val runs = value.optJSONArray("runs")
        if (runs != null) return (0 until runs.length()).joinToString("") { runs.optJSONObject(it)?.optString("text").orEmpty() }
        return value.optString("simpleText",value.optString("content"))
    }

    private fun card(node: JSONObject,filter: SearchFilter): Entry? {
        val lock = node.optJSONObject("lockupViewModel")
        val reel = node.optJSONObject("shortsLockupViewModel") ?: node.optJSONObject("reelItemRenderer")
        val v = node.optJSONObject("videoRenderer") ?: node.optJSONObject("compactVideoRenderer")
            ?: node.optJSONObject("videoWithContextRenderer")
            ?: node.optJSONObject("playlistVideoRenderer") ?: node.optJSONObject("gridVideoRenderer") ?: lock ?: reel ?: return null
        if (lock != null && lock.optString("contentType") != "LOCKUP_CONTENT_TYPE_VIDEO") return null
        val id = v.optString("videoId").ifEmpty { v.optString("contentId") }.ifEmpty {
            v.obj("onTap","innertubeCommand","reelWatchEndpoint")?.optString("videoId").orEmpty()
        }
        if (!idPattern.matches(id)) return null
        val meta = v.obj("metadata","lockupMetadataViewModel")
        val title = v.label("title").ifEmpty { v.label("headline") }.ifEmpty { meta?.label("title").orEmpty() }
            .ifEmpty { v.optJSONObject("overlayMetadata")?.label("primaryText").orEmpty() }
        if (title.isBlank()) return null
        val by = v.label("ownerText").ifEmpty { v.label("shortBylineText") }.ifEmpty {
            meta?.obj("metadata","contentMetadataViewModel")?.optJSONArray("metadataRows")
                ?.optJSONObject(0)?.optJSONArray("metadataParts")?.optJSONObject(0)?.label("text").orEmpty()
        }
        val short = reel != null || v.obj("navigationEndpoint","commandMetadata","webCommandMetadata")
            ?.optString("url")?.startsWith("/shorts/") == true || title.contains("#shorts",true)
        if (short && filter in listOf(SearchFilter.VIDEOS,SearchFilter.LIVE)) return null
        val length = v.label("lengthText").ifEmpty {
            val badges = v.obj("contentImage","thumbnailViewModel")?.optJSONArray("overlays")
            if (badges != null) duration.find(badges.toString())?.value.orEmpty() else ""
        }
        val live = v.optJSONArray("badges")?.toString()?.contains("BADGE_STYLE_TYPE_LIVE_NOW") == true
        return Entry.video(id,title,by.ifBlank { "YouTube" },short || filter == SearchFilter.SHORTS)
            .copy(duration = if (live) "LIVE" else length)
    }
}
