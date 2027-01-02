package com.pureplay.engine

import org.junit.Assert.*
import org.junit.Test

class SuggestionsTest {
    @Test fun handlesBengaliEnglishAndRepeatedSuggestions() {
        val rows = """["a",["বাংলা গান",["NASA"],"nasa","  ","Space",42,null]]"""
        assertEquals(listOf("বাংলা গান","NASA","Space"),parseSuggestions(rows))
        assertTrue(parseSuggestions("[]").isEmpty())
    }

    @Test fun skipsPastedLinksAndIdentifiers() {
        assertTrue(canSuggest("ন"))
        assertTrue(canSuggest("nasa"))
        assertFalse(canSuggest(" "))
        assertFalse(canSuggest("https://youtu.be/abcdefghijk"))
        assertFalse(canSuggest("music.youtube.com/watch?v=abcdefghijk"))
        assertFalse(canSuggest("id:abcdefghijk"))
    }
}
