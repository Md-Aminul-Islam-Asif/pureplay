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

/** Parse only visible video listings on a public search page. No login, continuation,
 * player, advertising or session data is used by the catalog. */
internal object GuestSearch {
    private val assignment = Regex("""var\s+ytInitialData\s*=\s*""")
    private val idPattern = Regex("[a-zA-Z0-9_-]{11}")
    private val duration = Regex("""\d{1,3}:\d\d(?::\d\d)?""")

    fun parse(html: String, filter: SearchFilter): List<Entry> {
        val start = (assignment.find(html)?.range?.last ?: return emptyList()) + 1
        val end = html.indexOf("</script>",start).takeIf { it >= 0 } ?: return emptyList()
        val root = JSONObject(html.substring(start,end).trim().removeSuffix(";")).optJSONObject("contents")
            ?: return emptyList()
        val primary = root.obj("twoColumnSearchResultsRenderer","primaryContents")
            ?: root.optJSONObject("singleColumnSearchResultsRenderer") ?: return emptyList()
        val cards = linkedMapOf<String,Entry>()
        fun visit(node: Any?, depth: Int) {
            if (depth > 15 || cards.size >= 60) return
            when (node) {
                is JSONArray -> for (i in 0 until node.length()) visit(node.opt(i),depth+1)
                is JSONObject -> {
                    val entry = card(node,filter)
                    if (entry != null) cards.putIfAbsent(entry.id,entry)
                    else for (key in containers) node.opt(key)?.let { visit(it,depth+1) }
                }
            }
        }
        visit(primary,0)
        return cards.values.toList()
    }

    private val containers = listOf("sectionListRenderer","contents","itemSectionRenderer","shelfRenderer",
        "content","verticalListRenderer","horizontalListRenderer","reelShelfRenderer","items","richItemRenderer",
        "richGridRenderer","gridRenderer")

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
        val v = node.optJSONObject("videoRenderer") ?: node.optJSONObject("compactVideoRenderer") ?: lock ?: reel ?: return null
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
