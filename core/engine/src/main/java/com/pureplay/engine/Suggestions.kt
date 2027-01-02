package com.pureplay.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.util.Locale
import java.util.concurrent.TimeUnit

private val suggestionsClient = OkHttpClient.Builder().callTimeout(4,TimeUnit.SECONDS).build()

fun canSuggest(query: String): Boolean {
    val value = query.trim()
    return value.length in 1..120 && !value.contains("://") && !value.startsWith("id:",true) &&
        !value.contains("youtu.be/",true) && !value.contains("youtube.com/",true)
}

internal fun parseSuggestions(json: String): List<String> {
    val rows = JSONArray(json).optJSONArray(1) ?: return emptyList()
    return (0 until rows.length()).mapNotNull { i ->
        val raw = rows.optJSONArray(i)?.opt(0) ?: rows.opt(i)
        (raw as? String)?.trim()?.takeIf { it.isNotBlank() && it.length <= 160 }
    }.distinctBy { it.lowercase() }.take(12)
}

suspend fun searchSuggestions(query: String): List<String> = withContext(Dispatchers.IO) {
    if (!canSuggest(query)) return@withContext emptyList()
    val language = if (query.any { it in '\u0980'..'\u09ff' }) "bn" else Locale.getDefault().language
    val url = "https://suggestqueries.google.com/complete/search".toHttpUrl().newBuilder()
        .addQueryParameter("client","firefox").addQueryParameter("ds","yt")
        .addQueryParameter("hl",language).addQueryParameter("oe","utf-8")
        .addQueryParameter("q",query.trim()).build()
    try {
        suggestionsClient.newCall(Request.Builder().url(url).build()).execute().use {
            if (it.isSuccessful) parseSuggestions(it.body?.string().orEmpty()) else emptyList()
        }
    } catch (_: Exception) {
        ensureActive()
        emptyList()
    }
}
