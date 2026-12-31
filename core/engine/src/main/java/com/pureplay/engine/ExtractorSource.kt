package com.pureplay.engine

import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.Stream
import java.util.concurrent.TimeUnit

/** Public streams only. The extractor has no access to Google grants or WebView cookies. */
internal object ExtractorSource {
    private val http = OkHttpClient.Builder().callTimeout(6,TimeUnit.SECONDS).build()

    init {
        NewPipe.init(object : Downloader() {
            override fun execute(request: Request): Response {
                val builder = okhttp3.Request.Builder().url(request.url())
                for ((name,values) in request.headers()) {
                    if (name.equals("Accept-Encoding",true)) continue
                    for (value in values) builder.addHeader(name,value)
                }
                val body = request.dataToSend()?.toRequestBody()
                val call = http.newCall(builder.method(request.httpMethod(),body).build())
                return call.execute().use {
                    Response(it.code,it.message,it.headers.toMultimap(),it.body?.string().orEmpty(),it.request.url.toString())
                }
            }
        })
    }

    private fun Stream.usable(type: MediaFormat) =
        isUrl && deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP && format == type && mediaUrl(content) != null

    fun resolve(id: String, music: Boolean): PublicVideo? {
        require(id.matches(Regex("[A-Za-z0-9_-]{11}")))
        val extractor = ServiceList.YouTube.getStreamExtractor("https://www.youtube.com/watch?v=$id")
        extractor.fetchPage()
        val audio by lazy {
            extractor.audioStreams.orEmpty().filter { it.usable(MediaFormat.M4A) }.maxByOrNull { it.averageBitrate }
        }
        if (music) audio?.let { return PublicVideo(it.content,false,true) }
        mediaUrl(extractor.hlsUrl.orEmpty())?.let { return PublicVideo(it,true) }
        val videos = extractor.videoOnlyStreams.orEmpty().filter { it.usable(MediaFormat.MPEG_4) }
        val video = videos.filter { it.resolution.substringBefore('p').toIntOrNull() in 1..1080 }
            .maxByOrNull { it.resolution.substringBefore('p').toInt() }
        if (video != null && audio != null) return PublicVideo(video.content,false,audioUrl = audio?.content)
        return extractor.videoStreams.orEmpty().filter { it.usable(MediaFormat.MPEG_4) }
            .maxByOrNull { it.resolution.substringBefore('p').toIntOrNull() ?: 0 }
            ?.let { PublicVideo(it.content,false) }
    }
}
