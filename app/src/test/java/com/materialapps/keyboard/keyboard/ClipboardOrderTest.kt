package com.materialapps.keyboard.keyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Clipboard page row order: pinned copies always come first, then unpinned stored copies and the live current
 * clip share a recent group newest first by copy time (the current copy first on equal timestamps); the current
 * clip is marked current in its own group rather than hoisted above pinned items. */
class ClipboardOrderTest {
    private val pinnedOld = CopiedText("pinned old", 10, pinned = true)
    private val pinnedNew = CopiedText("pinned new", 30, pinned = true)
    private val recentNew = CopiedText("recent new", 40)
    private val recentOld = CopiedText("recent old", 20)
    private val history = listOf(pinnedNew, pinnedOld, recentNew, recentOld)

    private fun texts(rows: List<ClipboardEntry>) = rows.map {
        when (it) {
            is ClipboardEntry.Stored -> if (it.item.isImage) "image" else it.item.text
            is ClipboardEntry.LiveText -> it.text
            is ClipboardEntry.LiveImage -> "image"
        }
    }
    private fun currents(rows: List<ClipboardEntry>) = rows.map { it.current }

    @Test fun aLiveCurrentClipSitsAfterPinnedItemsAndBeforeOlderRecentCopies() {
        val rows = clipboardEntries(history, CurrentClip(text = "just copied", copiedAt = 50))
        assertEquals(listOf("pinned new", "pinned old", "just copied", "recent new", "recent old"), texts(rows))
        assertEquals(listOf(false, false, true, false, false), currents(rows))
    }

    @Test fun aCurrentClipMatchingTheNewestUnpinnedCopyLeadsTheRecentGroupNotThePinnedGroup() {
        val rows = clipboardEntries(history, CurrentClip(text = "recent new", copiedAt = 40))
        assertEquals(listOf("pinned new", "pinned old", "recent new", "recent old"), texts(rows))
        assertEquals(listOf(false, false, true, false), currents(rows))
        assertFalse(rows[2].pinned)
    }

    @Test fun aCurrentClipMatchingAnOlderUnpinnedCopySortsByItsCopyTime() {
        val rows = clipboardEntries(history, CurrentClip(text = "recent old", copiedAt = 20))
        assertEquals(listOf("pinned new", "pinned old", "recent new", "recent old"), texts(rows))
        assertEquals(listOf(false, false, false, true), currents(rows))
    }

    @Test fun anOldItemUnpinnedAtNowSortsAboveAnEarlierLiveCurrentClip() {
        val unpinnedNow = CopiedText("unpinned old", 60)
        val rows = clipboardEntries(listOf(pinnedNew, pinnedOld, unpinnedNow, recentNew, recentOld),
            CurrentClip(text = "older current", copiedAt = 50))
        assertEquals(listOf("pinned new", "pinned old", "unpinned old", "older current", "recent new", "recent old"),
            texts(rows))
        assertEquals(listOf(false, false, false, true, false, false), currents(rows))
        assertTrue(rows[0].pinned && rows[1].pinned)
    }

    @Test fun aLiveCurrentClipNewerThanTheNewestStoredRecentSortsFirstInRecent() {
        val rows = clipboardEntries(history, CurrentClip(text = "newest", copiedAt = 50))
        assertEquals(listOf("pinned new", "pinned old", "newest", "recent new", "recent old"), texts(rows))
        assertEquals(listOf(false, false, true, false, false), currents(rows))
    }

    @Test fun aLiveCurrentClipWinsATieInCopyTimeWithAStoredCopy() {
        val sameTime = CopiedText("stored same time", 40)
        val rows = clipboardEntries(listOf(pinnedOld, sameTime, recentNew),
            CurrentClip(text = "live same time", copiedAt = 40))
        assertEquals(listOf("pinned old", "live same time", "stored same time", "recent new"), texts(rows))
        assertEquals(listOf(false, true, false, false), currents(rows))
    }

    @Test fun aLiveClipWithoutATimestampSortsLastAmongRecent() {
        val rows = clipboardEntries(history, CurrentClip(text = "no time", copiedAt = 0))
        assertEquals(listOf("pinned new", "pinned old", "recent new", "recent old", "no time"), texts(rows))
        assertEquals(listOf(false, false, false, false, true), currents(rows))
    }

    @Test fun aCurrentClipMatchingAPinnedCopyStaysInItsPinnedPosition() {
        val rows = clipboardEntries(history, CurrentClip(text = "pinned old", copiedAt = 10))
        assertEquals(listOf("pinned new", "pinned old", "recent new", "recent old"), texts(rows))
        assertEquals(listOf(false, true, false, false), currents(rows))
        assertTrue(rows[1].pinned)
    }

    @Test fun recentCopiesAreNewestFirstAndPinnedKeepTheirStoredOrder() {
        val rows = clipboardEntries(listOf(recentOld, pinnedOld, recentNew, pinnedNew), null)
        assertEquals(listOf("pinned old", "pinned new", "recent new", "recent old"), texts(rows))
        assertTrue(rows.none { it.current })
    }

    @Test fun anImageCurrentClipMatchesByTimestampAndObeysTheSameOrder() {
        val image = CopiedText("", 40, uri = "/img.png", mime = "image/png")
        val rows = clipboardEntries(listOf(pinnedOld, image),
            CurrentClip(imageUri = "content://img", mime = "image/png", copiedAt = 40))
        assertEquals(listOf("pinned old", "image"), texts(rows))
        assertEquals(listOf(false, true), currents(rows))
    }

    @Test fun aLiveImageClipSitsAfterPinnedItemsAsALiveRow() {
        val rows = clipboardEntries(listOf(pinnedOld, recentNew),
            CurrentClip(imageUri = "content://new", mime = "image/png", copiedAt = 50))
        assertEquals(listOf("pinned old", "image", "recent new"), texts(rows))
        assertTrue(rows[1] is ClipboardEntry.LiveImage)
        assertEquals(listOf(false, true, false), currents(rows))
    }
}
