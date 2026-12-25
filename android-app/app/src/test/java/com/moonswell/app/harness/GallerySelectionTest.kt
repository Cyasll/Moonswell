package com.moonswell.app.harness

import com.moonswell.app.data.*
import com.moonswell.app.system.DeviceGalleryManager
import com.moonswell.app.system.GalleryMediaItem
import com.moonswell.app.system.atLocation
import com.moonswell.app.ui.components.MarkdownBlock
import com.moonswell.app.ui.components.MarkdownParser
import org.junit.Assert.*
import org.junit.Test

class GallerySelectionTest {
    @Test fun invalidDatesAndMisspelledFiltersNeverWidenSearch() {
        for (args in listOf("""{"start_date":"2026-02-29"}""", """{"end_date":"2024-03-05oops"}""",
            """{"start_date":"2026","end_date":"2025-10"}""", """{"end_date":"2025-20"}""",
            """{"album":" "}""", """{"location":null}""", """{"start":2025}""",
            """{"duration":3}""", """{"limit":0}""", """{"end_date":false}""", """{"media_type":"wrong"}""")) {
            assertFalse(args, GallerySelection.validSearch(args))
        }
        assertTrue(GallerySelection.validSearch("{}"))
        assertTrue(GallerySelection.validSearch("""{"album":"Coast","start_date":"2024-02-29","end_date":"2024-03","limit":8}"""))
    }

    @Test fun emptyLocationHasNoFallbackAndIrrelevantLocationIsWithheld() {
        val sea = GalleryMediaItem(23, "image", "Shell", "Holiday", 123, locationHint = "Pacific")
        val city = sea.copy(id = 24, album = "Port", locationHint = "London")
        val items = listOf(sea, city)
        assertEquals(emptyList<GalleryMediaItem>(), items.atLocation("Detroit"))
        assertEquals(items, items.atLocation(""))
        assertEquals(listOf(sea), items.atLocation("pAcIfIc"))
        assertEquals(listOf(city.copy(locationHint = null)), items.atLocation("Port"))
    }

    @Test fun galleryIsScopedToOneTurnAndReturnedTypeAndIdPairs() {
        val scope = GallerySelection()
        val request = """{"media_refs":["image:3","video:9"]}"""
        assertTrue(scope.forReview(request).isEmpty())
        scope.record(setOf("image:3","video:9"))
        assertEquals(listOf("image" to 3L, "video" to 9L), scope.forReview(request))
        assertEquals(2, scope.forReview("""{"media_refs":["moonflow-media://video/9","moonswell-media://image/3","3"]}""").size)
        assertTrue(GallerySelection().forReview(request).isEmpty())
        for (args in listOf("""{"media_refs":[]}""", """{"media_refs":["image:9"]}""",
            """{"media_refs":["video:9","image:8"]}""", """{"media_refs":["file:3"]}""",
            """{"media_refs":["3","3","3","3","3","3","3"]}""", """{"media_refs":[3]}""")) {
            assertTrue(args, scope.forReview(args).isEmpty())
        }
        for (ref in listOf("bad:3","content://image/3","image:0","video:-1","moonflow-media://file/3")) {
            assertNull(DeviceGalleryManager.parseMediaRef(ref))
        }
    }

    @Test fun unverifiedLinksNeverProduceAThumbnailEvenDuringStreamingOrFromAnOldChat() {
        val scope = GallerySelection()
        val reply = "[Sea](moonswell-media://image/3) and [City](moonflow-media://video/8)"
        scope.record(setOf("image:3","image:8","video:9"))
        val refs = scope.referencedIn(reply)
        assertEquals(setOf("image:3"), refs)
        fun cards(allowed: Set<String>) = MarkdownParser.parse(MarkdownParser.verifiedLinks(reply, allowed, "media"))
            .filterIsInstance<MarkdownBlock.MediaGalleryBlock>().flatMap { it.items }
        assertEquals(listOf(3L), cards(refs).map { it.mediaId })
        assertTrue(cards(emptySet()).isEmpty())
        assertEquals("Sea and City", MarkdownParser.verifiedLinks(reply, emptySet(), "media"))
        assertEquals(emptySet<String>(), scope.referencedIn("No media links."))
    }

    @Test fun turningOffSearchRemovesInspectionUntilTheSessionIsRefreshed() {
        val core = VaultRepository.defaultCoreMcpServer()
        val snapshot = VaultSnapshot(mcpServers = listOf(core))
        for (remote in listOf(false, true)) {
            val session = ChatSession("fresh", coreTools = snapshot.coreEnabled())
            fun offersInspection(v: VaultSnapshot, chat: ChatSession) =
                v.serversFor(chat, remote, 35).single().discoveredTools.any { it.name == "gallery_inspect_media" }
            assertTrue(offersInspection(snapshot, session))
            val disabled = snapshot.copy(mcpServers = listOf(core.copy(disabledTools = setOf("gallery_search_media"))))
            assertFalse(offersInspection(disabled, session))
            assertFalse(offersInspection(snapshot, session.copy(coreTools = disabled.coreEnabled())))
        }
    }
}
