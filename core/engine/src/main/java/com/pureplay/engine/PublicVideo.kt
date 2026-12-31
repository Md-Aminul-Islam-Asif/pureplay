package com.pureplay.engine

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONObject
import org.json.JSONTokener

data class PublicVideo(val url: String, val hls: Boolean, val audioOnly: Boolean = false, val audioUrl: String? = null)

internal fun mediaUrl(raw: String): String? {
    val url = raw.toHttpUrlOrNull() ?: return null
    return raw.takeIf { url.isHttps && url.host.endsWith(".googlevideo.com") &&
        url.port == 443 && url.username.isEmpty() && url.password.isEmpty() }
}

internal fun publicVideo(html: String, id: String, music: Boolean = false): PublicVideo? {
    val start = Regex("""var\s+ytInitialPlayerResponse\s*=\s*""").find(html)?.range?.last ?: return null
    val raw = html.substring(start + 1).substringBefore("</script>")
    val response = if (raw.startsWith("'")) initialObject(raw) else JSONTokener(raw).nextValue() as? JSONObject ?: return null
    if (response.optJSONObject("videoDetails")?.optString("videoId") != id ||
        response.optJSONObject("playabilityStatus")?.optString("status") != "OK") return null
    val data = response.optJSONObject("streamingData") ?: return null
    fun bestFormat(audio: Boolean): PublicVideo? {
        val formats = data.optJSONArray(if (audio) "adaptiveFormats" else "formats") ?: return null
        val type = if (audio) "audio/mp4" else "video/mp4"
        return (0 until formats.length()).mapNotNull { index ->
            val format = formats.optJSONObject(index) ?: return@mapNotNull null
            if (!format.optString("mimeType").startsWith(type) || !format.has("audioQuality") ||
                format.has("drmFamilies") || format.has("signatureCipher") || format.has("cipher")) return@mapNotNull null
            val url = mediaUrl(format.optString("url")) ?: return@mapNotNull null
            format.optInt(if (audio) "bitrate" else "height") to url
        }.maxByOrNull { it.first }?.let { PublicVideo(it.second, false, audio) }
    }
    if (music) bestFormat(true)?.let { return it }
    mediaUrl(data.optString("hlsManifestUrl"))?.let { return PublicVideo(it, true) }
    return bestFormat(false)
}
