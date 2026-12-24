package com.materialapps.keyboard.keyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The keyboard's own edit history (Action Bar Undo/Redo): cursor-relative edits are undone and redone in
 * order, verified against the field's text, bounded, and cleared when the field no longer matches. */
class TextEditHistoryTest {
    /** An in-memory editor at a single cursor, enough for the history's reads and edits. */
    private class FakeTarget(initial: String = "") : KeyboardTextTarget {
        val text = StringBuilder(initial)
        var cursor = initial.length
        var batches = 0
        var failCommit = false
        var failDelete = false
        override val connected = true
        override fun before(length: Int) = text.substring(0, cursor).takeLast(length)
        override fun after(length: Int) = text.substring(cursor, minOf(text.length, cursor + length))
        override fun selected() = ""
        override fun capsMode(mask: Int) = 0
        override fun commit(text: String): Boolean {
            if (failCommit) return false
            this.text.insert(cursor, text)
            cursor += text.length
            return true
        }
        override fun deleteBefore(length: Int): Boolean {
            if (failDelete) return false
            val lo = (cursor - length).coerceAtLeast(0)
            text.delete(lo, cursor)
            cursor = lo
            return true
        }
        override fun deleteCodePointsBefore(count: Int): Boolean {
            if (failDelete) return false
            var idx = cursor
            repeat(count) { if (idx > 0) idx = Character.offsetByCodePoints(text, idx, -1) }
            text.delete(idx, cursor)
            cursor = idx
            return true
        }
        override fun beginBatch() { batches++ }
        override fun endBatch() { batches-- }
        override fun setSelection(start: Int, end: Int): Boolean { cursor = start; return true }
        override fun performEditorAction(id: Int) = true
        override fun defaultEditorAction() = true
        override fun sendKey(code: Int) {}
    }

    @Test fun typeThenUndoThenRedo() {
        val target = FakeTarget()
        val history = TextEditHistory()
        target.commit("hello")
        history.record("", "hello")
        assertTrue(history.canUndo)
        assertFalse(history.canRedo)

        assertTrue(history.undo(target))
        assertEquals("", target.text.toString())
        assertEquals(0, target.cursor)
        assertFalse(history.canUndo)
        assertTrue(history.canRedo)
        assertEquals(-5, history.lastDelta)
        assertEquals(0, target.batches)

        assertTrue(history.redo(target))
        assertEquals("hello", target.text.toString())
        assertEquals(5, target.cursor)
        assertTrue(history.canUndo)
        assertFalse(history.canRedo)
        assertEquals(5, history.lastDelta)
        assertEquals(0, target.batches)
    }

    @Test fun deleteThenUndoThenRedo() {
        val target = FakeTarget("hello")
        val history = TextEditHistory()
        target.deleteBefore(2)
        history.record("lo", "")

        assertTrue(history.undo(target))
        assertEquals("hello", target.text.toString())
        assertEquals(5, target.cursor)
        assertEquals("lo", target.before(2))

        assertTrue(history.redo(target))
        assertEquals("hel", target.text.toString())
        assertEquals(3, target.cursor)
    }

    @Test fun replaceThenUndoThenRedo() {
        val target = FakeTarget("hello")
        val history = TextEditHistory()
        target.deleteBefore(5)
        target.commit("hi")
        history.record("hello", "hi")

        assertTrue(history.undo(target))
        assertEquals("hello", target.text.toString())
        assertTrue(history.redo(target))
        assertEquals("hi", target.text.toString())
    }

    @Test fun multiStepUndoAndRedoKeepOrder() {
        val target = FakeTarget()
        val history = TextEditHistory()
        for (c in "abc") {
            target.commit(c.toString())
            history.record("", c.toString())
        }
        assertEquals("abc", target.text.toString())

        assertTrue(history.undo(target))
        assertEquals("ab", target.text.toString())
        assertTrue(history.undo(target))
        assertEquals("a", target.text.toString())
        assertTrue(history.undo(target))
        assertEquals("", target.text.toString())
        assertFalse(history.undo(target))

        assertTrue(history.redo(target))
        assertEquals("a", target.text.toString())
        assertTrue(history.redo(target))
        assertEquals("ab", target.text.toString())
        assertTrue(history.redo(target))
        assertEquals("abc", target.text.toString())
        assertFalse(history.redo(target))
    }

    @Test fun newEditDropsRedoQueue() {
        val target = FakeTarget()
        val history = TextEditHistory()
        target.commit("a"); history.record("", "a")
        target.commit("b"); history.record("", "b")
        assertTrue(history.undo(target))
        assertTrue(history.canRedo)
        target.commit("c"); history.record("", "c")
        assertFalse(history.canRedo)
        assertFalse(history.redo(target))
        assertEquals("ac", target.text.toString())
        assertTrue(history.undo(target))
        assertEquals("a", target.text.toString())
    }

    @Test fun mismatchClearsTheHistoryInsteadOfUndoingElsewhere() {
        val target = FakeTarget("hello")
        val history = TextEditHistory()
        history.record("", "hello")
        // The editor's text changed behind the history's back.
        target.text.replace(0, target.text.length, "world")
        target.cursor = 5
        assertFalse(history.undo(target))
        assertFalse(history.canUndo)
        assertFalse(history.canRedo)
        assertEquals("world", target.text.toString())
    }

    @Test fun failedTargetOperationLeavesTextAndDoesNotMoveTheEdit() {
        val target = FakeTarget("hello")
        val history = TextEditHistory()
        history.record("", "hello")
        target.failDelete = true
        assertFalse(history.undo(target))
        assertEquals("hello", target.text.toString())
        assertEquals(0, target.batches)
        target.failDelete = false
        assertTrue(history.undo(target))
        assertEquals("", target.text.toString())
    }

    @Test fun historyIsLimitedToMostRecentEntries() {
        val target = FakeTarget()
        val history = TextEditHistory(limit = 2)
        for (c in "abc") {
            target.commit(c.toString())
            history.record("", c.toString())
        }
        assertTrue(history.undo(target))
        assertEquals("ab", target.text.toString())
        assertTrue(history.undo(target))
        assertEquals("a", target.text.toString())
        assertFalse(history.undo(target))
        assertEquals("a", target.text.toString())
    }

    @Test fun oversizedEditClearsTheHistory() {
        val target = FakeTarget()
        val history = TextEditHistory()
        target.commit("ok"); history.record("", "ok")
        assertTrue(history.canUndo)
        history.record("", "x".repeat(TextEditHistory.MAX_ENTRY + 1))
        assertFalse(history.canUndo)
        assertFalse(history.canRedo)
        // Recording a small edit again starts a fresh history.
        target.commit("y"); history.record("", "y")
        assertTrue(history.canUndo)
    }

    @Test fun emptyEditsAreIgnored() {
        val history = TextEditHistory()
        var changes = 0
        history.onChange = { changes++ }
        history.record("", "")
        assertEquals(0, changes)
        assertFalse(history.canUndo)
        assertFalse(history.canRedo)
        history.clear()
        assertEquals(0, changes)
    }

    @Test fun onChangeFiresOnRecordUndoRedoAndClear() {
        val target = FakeTarget()
        val history = TextEditHistory()
        var changes = 0
        history.onChange = { changes++ }
        target.commit("a"); history.record("", "a")
        assertEquals(1, changes)
        assertTrue(history.undo(target))
        assertEquals(2, changes)
        assertTrue(history.redo(target))
        assertEquals(3, changes)
        history.clear()
        assertEquals(4, changes)
        history.clear()
        assertEquals(4, changes)
    }

    @Test fun failedVerificationClearsOnceThroughOnChange() {
        val target = FakeTarget("hello")
        val history = TextEditHistory()
        var changes = 0
        history.record("", "hello")
        history.onChange = { changes++ }
        target.text.replace(0, 5, "world")
        assertFalse(history.undo(target))
        assertEquals(1, changes)
        assertFalse(history.canUndo)
    }
}
