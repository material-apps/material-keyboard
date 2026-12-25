package com.materialapps.keyboard.keyboard

import android.content.ClipDescription
import java.io.File
import java.nio.file.Files
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Labs › Keyboard › Clipboard history (ClipboardHistory.kt): what is never kept, how long the rest stays, pins, the
 * limits, Clear, and that off means no listener, no read and nothing kept. */
class ClipboardHistoryTest {
    private val hour = 60 * 60 * 1000L
    private val day = 24 * hour
    private fun keeps(text: String? = "a copy", isText: Boolean = true, sensitive: Boolean = false, own: Boolean = false,
                      secureField: Boolean = false, noLearning: Boolean = false) =
        ClipboardRules.keeps(text, isText, sensitive, own, secureField, noLearning)
    /** A description's extras as the store reads them: one boolean per key. */
    private fun extras(vararg set: String): (String) -> Boolean = { it in set }

    @Test fun aPlainCopyIsKept() = assertTrue(keeps())

    // What is never kept, one case each.

    @Test fun aClipMarkedSensitiveWithAndroid13sConstantIsNotKept() {
        // ClipDescription.EXTRA_IS_SENSITIVE (Android 13 and later) is the key the store reads.
        assertEquals(ClipDescription.EXTRA_IS_SENSITIVE, ClipboardRules.SENSITIVE)
        assertTrue(ClipboardRules.sensitive(extras(ClipDescription.EXTRA_IS_SENSITIVE)))
        assertFalse(keeps(sensitive = true))
    }

    @Test fun aClipMarkedSensitiveWithTheLiteralKeyOlderPasswordManagersSetIsNotKept() {
        // Below Android 13 password managers put the key as a string (KeePassDX; Bitwarden does both).
        assertTrue(ClipboardRules.sensitive(extras("android.content.extra.IS_SENSITIVE")))
        assertFalse(ClipboardRules.sensitive(extras()))
        assertFalse(ClipboardRules.sensitive(extras(ClipboardRules.OWN)))
    }

    @Test fun aCopyMadeWhileAPasswordFieldIsOpenIsNotKept() = assertFalse(keeps(secureField = true))

    @Test fun aCopyMadeInAFieldThatAsksNotToBeLearnedFromIsNotKept() = assertFalse(keeps(noLearning = true))

    @Test fun aClipThatIsNotTextIsNotKept() = assertFalse(keeps(isText = false))

    @Test fun aClipWithNoTextIsNotKept() = assertFalse(keeps(text = null))

    @Test fun blankTextIsNotKept() {
        assertFalse(keeps(text = ""))
        assertFalse(keeps(text = " \n\t"))
    }

    @Test fun textOverTheLengthLimitIsNotKept() {
        assertFalse(keeps(text = "x".repeat(ClipboardRules.MAX_LENGTH + 1)))
        assertTrue(keeps(text = "x".repeat(ClipboardRules.MAX_LENGTH)))
    }

    @Test fun hexsOwnCopiesAreNotKept() {
        assertTrue(ClipboardRules.own(extras(ClipboardRules.OWN)))
        assertFalse(ClipboardRules.own(extras(ClipboardRules.SENSITIVE)))
        assertFalse(keeps(own = true))
    }

    @Test fun normalImagesAreKeptAndSensitiveOwnOrUnsafeFieldsSkipThem() {
        assertTrue(ClipboardRules.keepsImage(sensitive = false, own = false, secureField = false, noLearning = false))
        assertFalse(ClipboardRules.keepsImage(sensitive = true, own = false, secureField = false, noLearning = false))
        assertFalse(ClipboardRules.keepsImage(sensitive = false, own = true, secureField = false, noLearning = false))
        assertFalse(ClipboardRules.keepsImage(sensitive = false, own = false, secureField = true, noLearning = false))
        assertFalse(ClipboardRules.keepsImage(sensitive = false, own = false, secureField = false, noLearning = true))
    }

    // The current clip (ClipboardPage's first tile) is typed: text only from text, images by their URI.

    @Test fun theCurrentClipIsTextOrImageAndNeverCoercedText() {
        assertEquals(CurrentClip(text = "hello", copiedAt = 5),
            ClipboardRules.currentClip("hello", "content://file", textMime = true, imageMime = false,
                mime = "text/plain", copiedAt = 5, sensitive = false))
        assertEquals(CurrentClip(imageUri = "content://img", mime = "image/png", copiedAt = 6),
            ClipboardRules.currentClip(null, "content://img", textMime = false, imageMime = true,
                mime = "image/png", copiedAt = 6, sensitive = false))
        // A content URI with no item text is never coerced into binary gibberish.
        assertNull(ClipboardRules.currentClip(null, "content://file", textMime = true, imageMime = false,
            mime = null, copiedAt = 7, sensitive = false))
        assertNull(ClipboardRules.currentClip("secret", null, textMime = false, imageMime = false,
            mime = null, copiedAt = 8, sensitive = true))
    }

    @Test fun theFirstCopyAfterEnablingIsNotDroppedByItsTimestamp() {
        assertTrue(ClipboardRules.fresh(100, 100, empty = true))
        assertTrue(ClipboardRules.fresh(99, 100, empty = true))
        assertFalse(ClipboardRules.fresh(100, 100, empty = false))
        assertFalse(ClipboardRules.fresh(99, 100, empty = false))
        assertTrue(ClipboardRules.fresh(101, 100, empty = false))
    }

    @Test fun anImageCanBeAddedPinnedAndARepeatedCopyKeepsItsPin() {
        val pinned = ClipboardRules.addImage(emptyList(), "/img/a.png", "image/png", 10, pinned = true)
        assertEquals(listOf(CopiedText("", 10, pinned = true, uri = "/img/a.png", mime = "image/png")), pinned)
        val repeated = ClipboardRules.addImage(pinned, "/img/a.png", "image/png", 20)
        assertEquals(listOf(CopiedText("", 20, pinned = true, uri = "/img/a.png", mime = "image/png")), repeated)
    }

    // The lab off.

    @Test fun withTheLabOffTheClipboardIsNeverListenedToOrRead() {
        var listens = 0; var reads = 0; var forgets = 0
        val keeper = ClipboardKeeper(enabled = { false }, listen = { listens++ }, read = { reads++ }, forget = { forgets++ })
        keeper.sync(); keeper.copied(); keeper.copied(); keeper.stop()
        assertEquals(listOf(0, 0, 0), listOf(listens, reads, forgets))
        assertFalse(keeper.listening)
    }

    @Test fun turningItOffRemovesTheListenerAndDeletesEverything() {
        var on = true
        val calls = mutableListOf<String>()
        val keeper = ClipboardKeeper(enabled = { on }, listen = { calls += if (it) "add" else "remove" },
            read = { calls += "read" }, forget = { calls += "forget" })
        keeper.sync(); keeper.sync(); keeper.copied()
        on = false
        keeper.copied() // a copy announced as the lab turns off is not read
        keeper.sync(); keeper.copied()
        assertEquals(listOf("add", "read", "remove", "forget"), calls)
        assertFalse(keeper.listening)
    }

    @Test fun theKeyboardGoingAwayRemovesTheListenerButKeepsTheTexts() {
        val calls = mutableListOf<String>()
        val keeper = ClipboardKeeper(enabled = { true }, listen = { calls += if (it) "add" else "remove" },
            read = { calls += "read" }, forget = { calls += "forget" })
        keeper.sync(); keeper.stop(); keeper.copied()
        assertEquals(listOf("add", "remove"), calls)
    }

    // How long texts stay, pins, limits and Clear.

    @Test fun anUnpinnedTextGoesAnHourAfterItWasCopiedWhenThatIsTheRetention() {
        val items = listOf(CopiedText("old", 0), CopiedText("new", hour / 2))
        assertEquals(listOf("new", "old"), ClipboardRules.current(items, hour - 1, hour).map { it.text })
        assertEquals(listOf("new"), ClipboardRules.current(items, hour, hour).map { it.text })
    }

    @Test fun theDefaultRetentionIsADay() {
        assertEquals(24 * hour, ClipboardRules.DEFAULT_LIFETIME_MS)
        val items = listOf(CopiedText("old", 0), CopiedText("new", day / 2))
        assertEquals(listOf("new", "old"), ClipboardRules.current(items, day - 1).map { it.text })
        assertEquals(listOf("new"), ClipboardRules.current(items, day).map { it.text })
        assertEquals(day, ClipboardRules.nextExpiry(items, day / 2))
    }

    @Test fun aChosenRetentionSetsWhenAnUnpinnedCopyGoes() {
        val week = 7 * day
        val items = listOf(CopiedText("old", 0))
        assertEquals(listOf("old"), ClipboardRules.current(items, week - 1, week).map { it.text })
        assertEquals(emptyList<CopiedText>(), ClipboardRules.current(items, week, week))
        assertEquals(week, ClipboardRules.nextExpiry(items, week - 1, week))
    }

    @Test fun neverRetentionKeepsUnpinnedCopiesAndSetsNoTimer() {
        val items = listOf(CopiedText("old", 0), CopiedText("new", 10))
        assertEquals(listOf("new", "old"), ClipboardRules.current(items, 10 * 365 * day, null).map { it.text })
        assertNull(ClipboardRules.nextExpiry(items, 10 * 365 * day, null))
    }

    @Test fun theTimerIsSetForTheOldestUnpinnedTextAndMovesOnOnceItIsDue() {
        val items = listOf(CopiedText("pin", 0, pinned = true), CopiedText("new", hour / 2), CopiedText("old", hour / 4))
        assertEquals(hour / 4 + hour, ClipboardRules.nextExpiry(items, hour / 2, hour))
        // At that moment "old" is due; the pin stays and the timer moves to "new".
        assertEquals(listOf("pin", "new"), ClipboardRules.current(items, hour / 4 + hour, hour).map { it.text })
        assertEquals(hour / 2 + hour, ClipboardRules.nextExpiry(items, hour / 4 + hour, hour))
    }

    @Test fun noTimerWhileNothingUnpinnedIsKept() {
        assertNull(ClipboardRules.nextExpiry(emptyList(), 0))
        assertNull(ClipboardRules.nextExpiry(listOf(CopiedText("pin", 0, pinned = true)), 2 * day))
        assertNull(ClipboardRules.nextExpiry(listOf(CopiedText("old", 0)), day))
        assertNull(ClipboardRules.nextExpiry(listOf(CopiedText("old", 0)), hour, hour))
    }

    @Test fun aPinnedTextOutlivesAnyRetention() {
        val items = listOf(CopiedText("kept", 0, pinned = true), CopiedText("old", 0))
        assertEquals(listOf("kept"), ClipboardRules.current(items, 30 * day).map { it.text })
        assertEquals(listOf("kept"), ClipboardRules.current(items, 30 * day, hour).map { it.text })
        assertEquals(listOf("kept"), ClipboardRules.current(items, 30 * day, null).map { it.text })
        assertNull(ClipboardRules.nextExpiry(listOf(CopiedText("kept", 0, pinned = true)), 30 * day, null))
    }

    @Test fun aTextDatedInTheFutureByAClockSetBackGoes() {
        assertEquals(emptyList<CopiedText>(), ClipboardRules.current(listOf(CopiedText("later", 5_000)), 1_000))
    }

    @Test fun pinningAndUnpinningMoveATextBetweenTheTwoGroups() {
        val items = listOf(CopiedText("b", 20), CopiedText("a", 10))
        val pinned = ClipboardRules.pin(items, "a", true)
        assertEquals(listOf(CopiedText("a", 10, pinned = true), CopiedText("b", 20)), pinned)
        // Unpinning refreshes the copy time to now, so "a" lands at the top of the recent (unpinned) list.
        assertEquals(listOf(CopiedText("a", 30), CopiedText("b", 20)), ClipboardRules.pin(pinned, "a", false, now = 30))
    }

    @Test fun unpinningAnOldPinnedTextKeepsItAtTheTopOfTheRecentList() {
        val now = 10 * day
        val pinned = listOf(CopiedText("old pin", 0, pinned = true), CopiedText("recent", now - hour))
        // Both the text pin and the item pin refresh the copy time when unpinning.
        for (unpinned in listOf(
            ClipboardRules.pinItem(pinned, pinned[0], false, now),
            ClipboardRules.pin(pinned, "old pin", false, now),
        )) {
            assertEquals(CopiedText("old pin", now), unpinned.first())
            assertEquals(now, unpinned.first().copiedAt)
            // It survives current()/update(); "recent" expires first, then the refreshed pin a full lifetime from now.
            assertEquals(listOf("old pin", "recent"), ClipboardRules.current(unpinned, now).map { it.text })
            val recentExpiry = now - hour + ClipboardRules.DEFAULT_LIFETIME_MS
            assertEquals(recentExpiry, ClipboardRules.nextExpiry(unpinned, now))
            assertEquals(now + ClipboardRules.DEFAULT_LIFETIME_MS, ClipboardRules.nextExpiry(unpinned, recentExpiry))
            // Pinning it again keeps the copy time.
            assertEquals(CopiedText("old pin", now, pinned = true), ClipboardRules.pinItem(unpinned, unpinned[0], true).first())
        }
    }

    @Test fun unpinningAnOldPinnedImageRefreshesItsCopyTimeToo() {
        val now = 10 * day
        val image = CopiedText("", 0, pinned = true, uri = "/img/a.png", mime = "image/png")
        val items = listOf(image, CopiedText("recent", now - hour))
        val unpinned = ClipboardRules.pinItem(items, image, false, now)
        assertEquals(CopiedText("", now, pinned = false, uri = "/img/a.png", mime = "image/png"), unpinned.first())
        assertEquals(listOf(unpinned.first(), CopiedText("recent", now - hour)), ClipboardRules.current(unpinned, now))
    }

    @Test fun aRepeatedCopyMovesToTheTopAndKeepsItsPin() {
        val start = listOf(CopiedText("b", 20), CopiedText("a", 10, pinned = true))
        assertEquals(listOf(CopiedText("a", 30, pinned = true), CopiedText("b", 20)), ClipboardRules.add(start, "a", 30))
        assertEquals(listOf("c", "b"), ClipboardRules.add(listOf(CopiedText("b", 20)), "c", 30).map { it.text })
    }

    @Test fun twentyRecentAndTwentyPinnedAreKeptPinnedFirst() {
        val recent = (1..25).map { CopiedText("r$it", it.toLong()) }
        val pinned = (1..25).map { CopiedText("p$it", it.toLong(), pinned = true) }
        val kept = ClipboardRules.current(recent + pinned, 30)
        assertEquals((25 downTo 6).map { "p$it" } + (25 downTo 6).map { "r$it" }, kept.map { it.text })
    }

    @Test fun theTwentyFirstCopyPushesOutTheOldest() {
        val items = (1..20).fold(emptyList<CopiedText>()) { list, i -> ClipboardRules.add(list, "t$i", i.toLong()) }
        val after = ClipboardRules.add(items, "t21", 21)
        assertEquals(20, after.size)
        assertFalse(after.any { it.text == "t1" })
        assertEquals("t21", after.first().text)
    }

    @Test fun deleteRemovesOneTextPinnedOrNot() {
        val items = listOf(CopiedText("a", 2, pinned = true), CopiedText("b", 1))
        assertEquals(listOf("b"), ClipboardRules.delete(items, "a").map { it.text })
        assertEquals(listOf("a"), ClipboardRules.delete(items, "b").map { it.text })
    }

    @Test fun clearLeavesThePinnedTexts() {
        val items = listOf(CopiedText("p", 1, pinned = true), CopiedText("a", 3), CopiedText("b", 2))
        assertEquals(listOf(CopiedText("p", 1, pinned = true)), ClipboardRules.clear(items))
    }

    @Test fun thePanelShowsATextsOwnLinesWithoutBlankOnes() {
        assertEquals("first\nsecond\nthird", ClipboardRules.preview("  first\n\n\n  second\nthird \n"))
    }

    @Test fun persistenceRunsOffTheCallerThreadCoalescesBurstsAndHonorsDelete() {
        val dir = Files.createTempDirectory("hex-clipboard-persist").toFile()
        val executor = Executors.newSingleThreadExecutor { Thread(it, "test-clipboard-writer").apply { isDaemon = true } }
        try {
            val target = File(dir, "clipboard-history.json")
            val firstStarted = CountDownLatch(1)
            val releaseFirst = CountDownLatch(1)
            val settled = CountDownLatch(2)
            val writerThread = AtomicReference<Thread>()
            val events = Collections.synchronizedList(ArrayList<String>())

            val persistence = ClipboardPersistence<String>(
                executor = executor,
                write = { file, snapshot ->
                    writerThread.set(Thread.currentThread())
                    if (snapshot == "v1") {
                        firstStarted.countDown()
                        assertTrue(releaseFirst.await(5, TimeUnit.SECONDS))
                    }
                    file.writeText(snapshot)
                    events.add("write:$snapshot")
                    settled.countDown()
                },
                remove = { file ->
                    file.delete()
                    events.add("delete")
                },
            )

            // v1 starts on the background thread; caller returns immediately without blocking on fsync.
            persistence.save(target, "v1")
            assertTrue(firstStarted.await(5, TimeUnit.SECONDS))
            assertNotEquals(Thread.currentThread(), writerThread.get())

            // Rapid intermediate snapshots v2..v19 coalesce into v20 while v1 is in flight.
            for (i in 2..20) persistence.save(target, "v$i")
            releaseFirst.countDown()
            assertTrue(settled.await(5, TimeUnit.SECONDS))
            executor.submit {}.get(5, TimeUnit.SECONDS)

            assertEquals(listOf("write:v1", "write:v20"), events.toList())
            assertEquals("v20", target.readText())

            // A delete queued after a write removes the file and never lets an earlier queued write win.
            val blockWrite = CountDownLatch(1)
            val writeEntered = CountDownLatch(1)
            val log = Collections.synchronizedList(ArrayList<String>())
            val deleting = ClipboardPersistence<String>(
                executor = executor,
                write = { file, snapshot ->
                    if (snapshot == "hold") {
                        writeEntered.countDown()
                        assertTrue(blockWrite.await(5, TimeUnit.SECONDS))
                    }
                    file.writeText(snapshot)
                    log.add("write:$snapshot")
                },
                remove = { file ->
                    file.delete()
                    log.add("delete")
                },
            )

            deleting.save(target, "hold")
            assertTrue(writeEntered.await(5, TimeUnit.SECONDS))
            deleting.save(target, "superseded")
            deleting.delete(target)
            blockWrite.countDown()
            executor.submit {}.get(5, TimeUnit.SECONDS)

            assertEquals(listOf("write:hold", "delete"), log.toList())
            assertFalse(target.exists())
        } finally {
            executor.shutdownNow()
            dir.deleteRecursively()
        }
    }
}
