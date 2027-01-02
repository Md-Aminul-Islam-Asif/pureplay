package com.pureplay.engine

/** Each continuation belongs to its own query and carries only its next request. */
internal data class FeedPage(val entries: List<Entry>, val next: (() -> FeedPage)? = null) {
    fun advance(): FeedPage {
        var load = next ?: return this
        // YouTube sometimes repeats a shelf across page boundaries.
        repeat(3) {
            val page = load()
            val merged = (entries + page.entries).distinctBy { it.id }
            if (merged.size > entries.size || page.next == null) return FeedPage(merged,page.next)
            load = page.next
        }
        return FeedPage(entries)
    }
}

/** Rank only candidates already present on the device. */
fun recommendations(candidates: List<Entry>, history: List<Entry>, saved: List<Entry>): List<Entry> {
    val seeds = (saved.take(20) + history.take(30)).filter { it.youtube }.distinctBy { it.id }
    val seen = seeds.map { it.id }.toSet()
    val authors = seeds.map { it.author.trim().lowercase() }.filter { it.isNotBlank() && it != "youtube" }.toSet()
    val terms = Regex("""[\p{L}\p{M}\p{N}]{4,}""")
    fun tokens(title: String) = terms.findAll(title.lowercase()).map { it.value }.toSet()
    val keywords = seeds.flatMap { tokens(it.title) }.toSet()
    val matches = candidates.filter { it.youtube && it.id !in seen }.map { video ->
        val author = if (video.author.trim().lowercase() in authors) 6 else 0
        video to author + tokens(video.title).count { it in keywords }
    }.filter { it.second > 0 }.sortedByDescending { it.second }
    return matches.take(8).map { it.first }
}

fun retryDelay(attempt: Int): Long? = when (attempt) {
    1 -> 800L
    2 -> 2000L
    else -> null
}
