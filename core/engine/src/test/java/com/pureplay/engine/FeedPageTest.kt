package com.pureplay.engine

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class FeedPageTest {
    private val first = Entry.video("XkM_04Ch76E","Space tour","NASA")
    private val next = Entry.video("0123456789A","Station tour","NASA")

    @Test fun paginationSkipsDuplicatesAndKeepsOrder() {
        val page = FeedPage(listOf(first)) { FeedPage(listOf(first)) { FeedPage(listOf(next,first)) } }
        val merged = page.advance()
        assertEquals(listOf(first,next),merged.entries)
        assertNull(merged.next)
        assertSame(merged,merged.advance())
    }

    @Test fun failedPageCanBeRetriedAndRepeatingPagesStop() {
        var attempts = 0
        val page = FeedPage(listOf(first)) {
            if (++attempts == 1) throw java.io.IOException()
            FeedPage(listOf(next))
        }
        assertThrows(java.io.IOException::class.java) { page.advance() }
        assertEquals(listOf(first,next),page.advance().entries)
        fun loop(): FeedPage = FeedPage(listOf(first)) { loop() }
        assertNull(loop().advance().next)
    }

    @Test fun recommendationUsesLocalMatchesAndExcludesWatched() {
        val unrelated = Entry.video("abcdefghijk","Cooking","Kitchen")
        assertEquals(listOf(next),recommendations(listOf(unrelated,first,next),listOf(first),emptyList()))
        assertTrue(recommendations(listOf(next),emptyList(),emptyList()).isEmpty())
        assertEquals(listOf(next),recommendations(listOf(next),emptyList(),listOf(first)))
    }

    @Test fun musicCollectionsAndLegacyLibraryRecords() {
        fun card(id: String) = """{"musicTwoRowItemRenderer":{"title":{"runs":[{"text":"Title"}]},
            "navigationEndpoint":{"browseEndpoint":{"browseId":"$id"}}}}"""
        val response = JSONObject("""{"contents":{"musicCarouselShelfRenderer":{"contents":[
            ${card("MPREb123")},${card("UC123")},${card("VL123")}],
            "continuations":[{"nextContinuationData":{"continuation":"pageTwo"}}]}}}""")
        val rows = musicEntries(response)
        assertEquals(listOf("album","artist","musicPlaylist"),rows.map { it.kind })
        assertTrue(rows.all { it.musicCollection && !it.playable && Entry.parse(it.json()) == it })
        assertEquals("pageTwo",musicContinuation(response))
        val legacy = first.json().apply { remove("musicTrack") }
        assertFalse(Entry.parse(legacy).musicTrack)
        assertTrue(Entry.parse(first.copy(musicTrack = true).json()).musicTrack)
    }

    @Test fun playerRetriesHaveAFiniteBudget() {
        assertEquals(800L,retryDelay(1))
        assertEquals(2000L,retryDelay(2))
        assertNull(retryDelay(3))
    }
}
