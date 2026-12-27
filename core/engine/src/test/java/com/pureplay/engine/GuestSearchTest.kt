package com.pureplay.engine

import org.junit.Assert.*
import org.junit.Test

class GuestSearchTest {
    private fun html(items: String) = """<script>var ytInitialData = {"contents":{"twoColumnSearchResultsRenderer":{
        "primaryContents":{"sectionListRenderer":{"contents":[{"itemSectionRenderer":{"contents":$items}}]}}}}};</script>"""

    @Test fun readsVisibleCardsInOrderWithoutDuplicateOrPromotedEntries() {
        val video = """{"videoRenderer":{"videoId":"0123456789A","title":{"runs":[{"text":"নতুন "},{"text":"ভিডিও"}]},
            "ownerText":{"runs":[{"text":"Demo"}]},"lengthText":{"simpleText":"12:03"}}}"""
        val lockup = """{"lockupViewModel":{"contentType":"LOCKUP_CONTENT_TYPE_VIDEO","contentId":"abcdefghijk",
            "metadata":{"lockupMetadataViewModel":{"title":{"content":"Second"}}}}}"""
        val cards = GuestSearch.parse(html("""[{"adSlotRenderer":{"content":$lockup}},$video,$video,$lockup]"""),SearchFilter.ALL)
        assertEquals(listOf("নতুন ভিডিও","Second"),cards.map { it.title })
        assertEquals("12:03",cards.first().duration)
        assertEquals("Demo",cards.first().author)
        assertTrue(GuestSearch.parse("<html>Consent required</html>", SearchFilter.ALL).isEmpty())
    }
    @Test fun filtersWorkOnWebAndApi() {
        val query = Selection(query="কোড",filter=SearchFilter.LIVE)
        assertEquals("live",query.searchParameters()["eventType"])
        assertFalse(query.searchParameters().containsKey("videoEmbeddable"))
        assertEquals("date",query.copy(filter=SearchFilter.RECENT).searchParameters()["order"])
        assertTrue(youtubePage("art",false,SearchFilter.RECENT).endsWith("&sp=CAI%3D"))
        assertTrue(youtubePage("art",false,SearchFilter.SHORTS).endsWith("art%20%23shorts"))
    }
}
