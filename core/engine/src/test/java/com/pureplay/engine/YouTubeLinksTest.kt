package com.pureplay.engine

import org.junit.Assert.*
import org.junit.Test

class YouTubeLinksTest {
    @Test fun textSearchIsNotLimitedToGuestFeeds() {
        assertFalse(Selection(query="বাংলা খবর").needsWebSearch())
        assertFalse(Selection(query="programming").needsWebSearch())
        assertFalse(Selection().needsWebSearch())
        assertEquals("https://m.youtube.com/results?search_query=a%26b%20%23live", youtubePage("a&b #live"))
        assertTrue(youtubePage("বাংলা").contains("%E0%A6"))
    }
    @Test fun videoAndPlaylistRouting() {
        val id = "aA_-0123456"
        assertEquals(id,linkId("https://www.youtube.com/live/$id?si=123"))
        assertEquals(id,linkId("id:$id"))
        assertFalse(Selection(query="https://youtu.be/$id").needsWebSearch())
        assertTrue(Selection(query="https://youtube.com/playlist?list=ABC").needsWebSearch())
        assertEquals("https://m.youtube.com/playlist?list=ABC",youtubePage("https://youtube.com/playlist?list=ABC"))
        assertEquals("https://m.youtube.com/shorts/$id",youtubePage("https://youtube.com/shorts/$id"))
        assertTrue(youtubePage("https://youtube.com.invalid/@channel").contains("results?"))
    }
    @Test fun nonEmbeddableItemsStayAvailable() {
        val record = Entry.video("aA_-0123456").copy(embeddable=false)
        assertFalse(Entry.parse(record.json()).embeddable)
        assertEquals("https://m.youtube.com/watch?v=aA_-0123456",videoUrl(record))
    }
}
