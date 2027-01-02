package com.pureplay.engine

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class DiscussionTest {
    @Test fun displayTextDecodesEntitiesAndKeepsChapterBreaks() {
        assertEquals("America's & more\n1:20 Launch",watchText("America&apos;s &amp; more<br><a href='/'>1:20</a> Launch"))
        assertEquals("3 days ago",readableDate("3 days ago"))
        assertEquals(readableDate("2025-04-28"),readableDate("2025-04-28T07:01:19-07:00"))
        assertFalse(readableDate("2025-04-28T07:01:19-07:00").contains("07:01"))
    }

    @Test fun pagingPreservesCountAndKeepsDistinctAuthorsAndIds() = runBlocking {
        val a = Comment("Alex","Nice",id = "1")
        val b = a.copy(id = "2")
        val first = Discussion(listOf(a),count = 1234) {
            Discussion(listOf(a,b,Comment("Sam","Nice"))) { Discussion(listOf(Comment("Sam","Nice"))) }
        }
        val second = first.more()
        assertEquals(listOf(a,b,Comment("Sam","Nice")),second.comments)
        assertTrue(second.hasMore)
        val last = second.more()
        assertEquals(1234,last.count)
        assertEquals(second.comments,last.comments)
        assertFalse(last.hasMore)
        assertSame(last,last.more())
    }

    @Test fun disabledCommentsStayDisabled() = runBlocking {
        val disabled = Discussion(emptyList(),disabled = true)
        assertFalse(disabled.hasMore)
        assertTrue(disabled.more().disabled)
    }
}
