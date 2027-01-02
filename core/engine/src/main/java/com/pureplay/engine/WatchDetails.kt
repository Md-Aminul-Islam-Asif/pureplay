package com.pureplay.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabs
import org.schabi.newpipe.extractor.stream.StreamInfoItem

data class WatchDetails(
    val title: String, val channel: Entry, val subscribers: Long, val views: Long,
    val likes: Long, val published: String, val description: String, val related: List<Entry>
)

class Discussion internal constructor(
    val comments: List<Comment>, val count: Int = -1, val disabled: Boolean = false,
    private val next: (() -> Discussion)? = null
) {
    val hasMore get() = next != null
    suspend fun more(): Discussion = withContext(Dispatchers.IO) {
        val page = next?.invoke() ?: return@withContext this@Discussion
        Discussion((comments + page.comments).distinctBy { it.id.ifBlank { it.author + it.body } },
            count,disabled,page.next)
    }
}

internal fun readableDate(value: String): String = runCatching {
    LocalDate.parse(value.substringBefore('T')).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
}.getOrDefault(value)

internal fun watchText(value: String): String =
    if ('&' in value || '<' in value) Jsoup.parseBodyFragment(value).body().wholeText().trim() else value

private fun StreamInfoItem.video(): Entry? {
    val id = youtubeId(url) ?: return null
    return Entry.video(id,name,uploaderName.orEmpty(),url.contains("/shorts/"))
        .copy(duration = if (duration > 0) clock(duration) else "")
}

private fun videoAddress(id: String): String {
    require(youtubeId(id) == id)
    return "https://www.youtube.com/watch?v=$id"
}

internal fun ExtractorSource.details(id: String): WatchDetails {
    val video = ServiceList.YouTube.getStreamExtractor(videoAddress(id))
    video.fetchPage()
    val channelId = runCatching { video.uploaderUrl.substringAfterLast("/").substringBefore("?") }.getOrDefault("")
    val channel = Entry(channelId,runCatching { video.uploaderName }.getOrDefault(""),
        image = runCatching { video.uploaderAvatars.lastOrNull()?.url.orEmpty() }.getOrDefault(""),kind = "channel")
    val related = runCatching {
        video.relatedItems?.items.orEmpty().filterIsInstance<StreamInfoItem>().mapNotNull { it.video() }
            .filter { it.id != id }.distinctBy { it.id }
    }.getOrDefault(emptyList())
    return WatchDetails(video.name,channel,runCatching { video.uploaderSubscriberCount }.getOrDefault(-1L),
        runCatching { video.viewCount }.getOrDefault(-1L),runCatching { video.likeCount }.getOrDefault(-1L),
        runCatching { readableDate(video.textualUploadDate.orEmpty()) }.getOrDefault(""),
        runCatching { watchText(video.description.content()) }.getOrDefault(""),related)
}

internal fun ExtractorSource.discussion(id: String): Discussion {
    val extractor = requireNotNull(ServiceList.YouTube.getCommentsExtractor(videoAddress(id)))
    extractor.fetchPage()
    if (extractor.isCommentsDisabled) return Discussion(emptyList(),disabled = true)
    val count = runCatching { extractor.commentsCount }.getOrDefault(-1)
    fun read(cursor: Page?): Discussion {
        val result = if (cursor == null) extractor.initialPage else extractor.getPage(cursor)
        val comments = result.items.mapNotNull { comment ->
            val text = watchText(comment.commentText?.content().orEmpty())
            if (text.isBlank()) return@mapNotNull null
            Comment(comment.uploaderName.orEmpty(),text,comment.uploaderAvatars.lastOrNull()?.url.orEmpty(),
                comment.textualUploadDate.orEmpty(),comment.likeCount,comment.commentId.orEmpty())
        }
        val next = result.nextPage
        return if (Page.isValid(next) && comments.isNotEmpty()) Discussion(comments,count) { read(next) }
            else Discussion(comments,count)
    }
    return read(null)
}

internal fun ExtractorSource.channelVideos(id: String): FeedPage {
    require(id.matches(Regex("UC[A-Za-z0-9_-]{22}")))
    val extractor = ServiceList.YouTube.getChannelTabExtractorFromId(id,ChannelTabs.VIDEOS)
    extractor.fetchPage()
    fun read(cursor: Page?): FeedPage {
        val result = if (cursor == null) extractor.initialPage else extractor.getPage(cursor)
        val entries = result.items.filterIsInstance<StreamInfoItem>().mapNotNull { it.video() }.distinctBy { it.id }
        val next = result.nextPage
        return if (Page.isValid(next)) FeedPage(entries) { read(next) } else FeedPage(entries)
    }
    return read(null)
}

suspend fun watchDetails(id: String) = withContext(Dispatchers.IO) { ExtractorSource.details(id) }

suspend fun YouTube.discussion(id: String): Discussion = withContext(Dispatchers.IO) {
    try {
        ExtractorSource.discussion(id)
    } catch (e: Exception) {
        if (!configured) throw e
        Discussion(comments(id))
    }
}
