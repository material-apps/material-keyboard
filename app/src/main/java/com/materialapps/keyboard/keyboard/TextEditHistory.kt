package com.materialapps.keyboard.keyboard

/** One edit the keyboard made at the cursor: [removed] text (replaced or deleted) and [added] text (typed or
 * pasted) that took its place. Undo puts [removed] back in place of [added]; redo the other way round. */
internal data class Edit(val removed: String, val added: String)

/** The keyboard's own edit history for the Action Bar's Undo and Redo: a bounded, cursor-relative list of the
 * edits Hex made, so text can be taken back in editors that refuse the system's own undo/redo (Compose text
 * fields, WebViews). Every undo or redo checks the editor still ends with what the edit put there; if not (the
 * text changed elsewhere, or the cursor moved), the history is cleared rather than undoing the wrong text. */
internal class TextEditHistory(private val limit: Int = MAX_ENTRIES) {
    companion object {
        /** Most edits kept back from the cursor. */
        const val MAX_ENTRIES = 100
        /** A single edit larger than this (a huge paste) clears the history instead of being kept. */
        const val MAX_ENTRY = 2000
    }

    private val done = ArrayDeque<Edit>()
    private val undone = ArrayDeque<Edit>()

    /** The caret shift of the last applied undo or redo: characters inserted minus characters deleted. */
    var lastDelta = 0
        private set

    /** Called whenever the history changes (an edit recorded, undone, redone, or cleared while non-empty). */
    var onChange: (() -> Unit)? = null

    val canUndo get() = done.isNotEmpty()
    val canRedo get() = undone.isNotEmpty()

    /** Records an edit: [removed] text took out before the cursor, [added] text put in its place. A new edit
     * drops anything that was undone (the redo queue). */
    fun record(removed: String, added: String) {
        if (removed.isEmpty() && added.isEmpty()) return
        if (removed.length + added.length > MAX_ENTRY) {
            clear()
            return
        }
        done.addLast(Edit(removed, added))
        undone.clear()
        while (done.size > limit) done.removeFirst()
        changed()
    }

    /** Takes back the last edit still in the editor: true when it was applied. */
    fun undo(target: KeyboardTextTarget): Boolean {
        val edit = done.lastOrNull() ?: return false
        if (edit.added.isNotEmpty() && target.before(edit.added.length)?.endsWith(edit.added) != true) {
            clear()
            return false
        }
        target.beginBatch()
        val ok = try {
            (edit.added.isEmpty() || target.deleteBefore(edit.added.length)) &&
                (edit.removed.isEmpty() || target.commit(edit.removed))
        } finally { target.endBatch() }
        if (!ok) return false
        done.removeLast()
        undone.addLast(edit)
        lastDelta = edit.removed.length - edit.added.length
        changed()
        return true
    }

    /** Puts back the last edit that was undone: true when it was applied. */
    fun redo(target: KeyboardTextTarget): Boolean {
        val edit = undone.lastOrNull() ?: return false
        if (edit.removed.isNotEmpty() && target.before(edit.removed.length)?.endsWith(edit.removed) != true) {
            clear()
            return false
        }
        target.beginBatch()
        val ok = try {
            (edit.removed.isEmpty() || target.deleteBefore(edit.removed.length)) &&
                (edit.added.isEmpty() || target.commit(edit.added))
        } finally { target.endBatch() }
        if (!ok) return false
        undone.removeLast()
        done.addLast(edit)
        lastDelta = edit.added.length - edit.removed.length
        changed()
        return true
    }

    /** Forgets every edit, done and undone. */
    fun clear() {
        if (done.isEmpty() && undone.isEmpty()) return
        done.clear()
        undone.clear()
        changed()
    }

    private fun changed() { onChange?.invoke() }
}
