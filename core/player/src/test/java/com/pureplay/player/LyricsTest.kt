package com.pureplay.player

import org.junit.Assert.*
import org.junit.Test

class LyricsTest {
    @Test fun multipleTimeTagsAndOffsets() {
        val lines = parseLrc("[ar:Composer]\n[01:03.4][00:01.02]repeat\n[00:05.123]line\nuntimed")
        assertEquals(listOf(Line(1020,"repeat"), Line(5123,"line"), Line(63400,"repeat")),lines)
    }
    @Test fun invalidFileIsEmpty() {
        assertTrue(parseLrc("No timestamps").isEmpty())
    }
}
