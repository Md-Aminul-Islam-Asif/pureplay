package com.pureplay.engine

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class PublicCatalogTest {
    @Test fun escapedSearchCardsStayNative() {
        val json = """{"contents":{"sectionListRenderer":{"contents":[{"itemSectionRenderer":{"contents":[
            {"videoWithContextRenderer":{"videoId":"XkM_04Ch76E","headline":{"runs":[{"text":"ISS Tour"}]}}}
        ]}}]}}}""".replace("\"","\\x22").replace("{","\\x7b")
        val page = GuestSearch.page("""var ytInitialData = '$json';</script>""",SearchFilter.ALL)
        assertEquals("ISS Tour",page.entries.single().title)
    }

    @Test fun searchContinuationReadsOnlyVisibleResults() {
        val video = """{"videoRenderer":{"videoId":"abcdefghijk","title":{"simpleText":"Example"}}}"""
        val next = """{"continuationItemRenderer":{"continuationEndpoint":{"continuationCommand":{"token":"page3"}}}}"""
        val response = JSONObject("""{"onResponseReceivedCommands":[{"appendContinuationItemsAction":{
            "continuationItems":[$video, $next]}}]}""")
        val page = GuestSearch.continuation(response,SearchFilter.ALL,"2.0")
        assertEquals("page3",page.next)
        assertEquals("Example",page.entries.single().title)
    }

    @Test fun audioFormatIsUsedOnlyForMusic() {
        val html = """var ytInitialPlayerResponse = {"videoDetails":{"videoId":"abcdefghijk"},
            "playabilityStatus":{"status":"OK"},"streamingData":{"adaptiveFormats":[
            {"url":"https://rr1.googlevideo.com/audio","mimeType":"audio/mp4","audioQuality":"MEDIUM"}
            ]}};"""
        assertNull(publicVideo(html,"abcdefghijk"))
        assertTrue(publicVideo(html,"abcdefghijk",true)!!.audioOnly)
    }

    @Test fun publicPlaybackRequiresTheRequestedVideoAndAUsableFormat() {
        val format = JSONObject().put("url","https://rr1.googlevideo.com/videoplayback?x=123")
            .put("audioQuality","AUDIO_QUALITY_MEDIUM").put("mimeType","video/mp4")
        fun page() = """var ytInitialPlayerResponse = {"videoDetails":{"videoId":"abcdefghijk"},
            "playabilityStatus":{"status":"OK"},"streamingData":{"formats":[$format]}};</script>"""
        assertEquals(format.getString("url"), publicVideo(page(),"abcdefghijk")?.url)
        assertNull(publicVideo(page(),"0123456789A"))
        format.put("url","https://googlevideo.com.example.org/video")
        assertNull(publicVideo(page(),"abcdefghijk"))
        format.put("url","https://rr1.googlevideo.com/video").put("signatureCipher","protected")
        assertNull(publicVideo(page(),"abcdefghijk"))
    }

    @Test fun musicSearchSkipsAdsAndAlbums() {
        val track = """{"musicResponsiveListItemRenderer":{"playlistItemData":{"videoId":"abcdefghijk"},
            "flexColumns":[{"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Song"}]}}},
            {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Artist"}]}}}]}}"""
        val response = JSONObject("""{"contents":{"musicShelfRenderer":{"contents":[
            {"adSlotRenderer":{"content":$track}},{"musicTwoRowItemRenderer":{}},$track,$track]}}}""")
        assertEquals(listOf(Entry.video("abcdefghijk","Song","Artist")), musicEntries(response))
        assertTrue(musicEntries(JSONObject("""{"contents":{"adSlotRenderer":{"content":$track}}}""")).isEmpty())
    }

    @Test fun nativePlaylistCards() {
        val page = """var ytInitialData = {"contents":{"twoColumnBrowseResultsRenderer":{"tabs":[
            {"tabRenderer":{"content":{"playlistVideoListRenderer":{"contents":[
            {"playlistVideoRenderer":{"videoId":"abcdefghijk","title":{"simpleText":"First"}}}
            ]}}}}]}}};</script>"""
        assertEquals("First", GuestSearch.parse(page,SearchFilter.ALL).single().title)
    }
}
