package com.pureplay.engine

import org.junit.Assert.*
import org.junit.Test
import java.util.Locale

class CatalogTest {
    @Test fun acceptedLinks() {
        val id = "aA_-0123456"
        listOf("https://youtu.be/$id?x=3","https://www.youtube.com/watch?v=$id&t=30",
            "https://music.youtube.com/watch?v=$id","https://youtube.com/shorts/$id",id).forEach {
            assertEquals(id,youtubeId(it))
        }
        assertNull(youtubeId("https://example.org/watch?v=$id"))
        assertNull(youtubeId("https://youtube.com/shorts/invalid"))
    }
    @Test fun localRecordRoundTrip() {
        val sample = Entry("content://test","My file","Creator",kind = "audio", album = "Test")
        assertEquals(sample,Entry.parse(sample.json()))
    }
    @Test fun durationsAndChapters() {
        assertEquals("1:03:09",clock(3789))
        assertEquals("0:00",clock(-1))
        assertEquals(listOf(Chapter(0,"Start"),Chapter(3620,"Scene")),
            chapters("0:00 Start\n1:00:20 - Scene\nMore"))
    }
}
