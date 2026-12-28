package com.materialapps.keyboard.keyboard

import android.content.SharedPreferences
import com.materialapps.keyboard.typing.TypingPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Action Bar mirroring: side-aware chevron rotation and reversed tool order (pure Kotlin, no Android). */
class ActionBarMirrorTest {
    private class MemoryPrefs : SharedPreferences {
        private val map = HashMap<String, Any?>()
        override fun getAll(): MutableMap<String, *> = HashMap(map)
        override fun getString(key: String?, defValue: String?): String? = map[key] as? String ?: defValue
        @Suppress("UNCHECKED_CAST")
        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? =
            (map[key] as? Set<String>)?.toMutableSet() ?: defValues
        override fun getInt(key: String?, defValue: Int): Int = map[key] as? Int ?: defValue
        override fun getLong(key: String?, defValue: Long): Long = map[key] as? Long ?: defValue
        override fun getFloat(key: String?, defValue: Float): Float = map[key] as? Float ?: defValue
        override fun getBoolean(key: String?, defValue: Boolean): Boolean = map[key] as? Boolean ?: defValue
        override fun contains(key: String?): Boolean = map.containsKey(key)
        override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
            private val edits = HashMap<String, Any?>()
            private val removals = HashSet<String>()
            private var clearAll = false
            override fun putString(key: String?, value: String?) = apply { if (key != null) edits[key] = value }
            override fun putStringSet(key: String?, values: MutableSet<String>?) = apply { if (key != null) edits[key] = values?.toSet() }
            override fun putInt(key: String?, value: Int) = apply { if (key != null) edits[key] = value }
            override fun putLong(key: String?, value: Long) = apply { if (key != null) edits[key] = value }
            override fun putFloat(key: String?, value: Float) = apply { if (key != null) edits[key] = value }
            override fun putBoolean(key: String?, value: Boolean) = apply { if (key != null) edits[key] = value }
            override fun remove(key: String?) = apply { if (key != null) removals += key }
            override fun clear() = apply { clearAll = true }
            override fun commit(): Boolean { apply(); return true }
            override fun apply() {
                if (clearAll) map.clear()
                removals.forEach(map::remove)
                map.putAll(edits)
            }
        }
        override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
        override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
    }

    @Test fun actionBarOpenPrefDefaultsClosedAndRoundTrips() {
        assertEquals("actionBarOpen", TypingPreferences.ACTION_BAR_OPEN)
        val raw = MemoryPrefs()
        val prefs = TypingPreferences(raw)
        assertFalse(prefs.actionBarOpen)
        assertFalse(raw.contains(TypingPreferences.ACTION_BAR_OPEN))
        prefs.actionBarOpen = true
        assertTrue(raw.getBoolean(TypingPreferences.ACTION_BAR_OPEN, false))
        assertTrue(TypingPreferences(raw).actionBarOpen)
        prefs.actionBarOpen = false
        assertFalse(raw.getBoolean(TypingPreferences.ACTION_BAR_OPEN, true))
    }

    @Test fun leftChevronOpensFromRightToUp() {
        assertEquals(0f, chevronRotation(left = true, fraction = 0f), 0f)
        assertEquals(-45f, chevronRotation(left = true, fraction = 0.5f), 0f)
        assertEquals(-90f, chevronRotation(left = true, fraction = 1f), 0f)
    }

    @Test fun rightChevronOpensFromLeftToUp() {
        assertEquals(180f, chevronRotation(left = false, fraction = 0f), 0f)
        assertEquals(225f, chevronRotation(left = false, fraction = 0.5f), 0f)
        assertEquals(270f, chevronRotation(left = false, fraction = 1f), 0f)
    }

    @Test fun chevronRotationClampsFractionAndInterpolatesTheShortWay() {
        assertEquals(0f, chevronRotation(left = true, fraction = -1f), 0f)
        assertEquals(-90f, chevronRotation(left = true, fraction = 2f), 0f)
        assertEquals(180f, chevronRotation(left = false, fraction = -1f), 0f)
        assertEquals(270f, chevronRotation(left = false, fraction = 2f), 0f)
        for (left in listOf(true, false)) {
            val quarter = chevronRotation(left, 0.25f)
            val threeQuarters = chevronRotation(left, 0.75f)
            assertEquals(22.5f, kotlin.math.abs(quarter - chevronRotation(left, 0f)), 0f)
            assertEquals(22.5f, kotlin.math.abs(threeQuarters - chevronRotation(left, 1f)), 0f)
        }
    }

    @Test fun leftBarKeepsStoredOrderWithoutMenuInTheScrollRow() {
        val stored = listOf("undo", "redo", "copy", "settings")
        assertEquals(listOf("undo", "redo", "copy", "settings"), actionBarToolOrder(stored, left = true))
        assertFalse(actionBarToolOrder(stored, left = true).contains("menu"))
    }

    @Test fun rightBarReversesTheScrollRowSoFirstStoredToolMeetsTheChevronAndPinnedMenu() {
        val stored = listOf("undo", "redo", "copy", "settings")
        assertEquals(listOf("settings", "copy", "redo", "undo"), actionBarToolOrder(stored, left = false))
        val mirrored = actionBarToolOrder(stored, left = false)
        assertEquals("undo", mirrored.last())
        assertFalse(mirrored.contains("menu"))
    }

    @Test fun singleStoredToolStillSitsByTheRightChevron() {
        assertEquals(listOf("copy"), actionBarToolOrder(listOf("copy"), left = false))
    }

    @Test fun thePinnedMenuIsBuiltOutsideTheScrollableRow() {
        val source = java.io.File("src/main/java/com/materialapps/keyboard/keyboard/ActionBarView.kt").readText()
        assertTrue(source.contains("private val scroll = HorizontalScrollView(context)"))
        assertTrue(source.contains("private val menuSlot = FrameLayout(context)"))
        assertTrue(source.contains("menuSlot.addView(tool(R.drawable.ic_menu"))
        assertTrue(source.contains("applySideOrder()"))
        assertTrue(source.contains("if (scrollFirst)"))
        assertFalse(source.contains("stored + \"menu\""))
    }

    @Test fun copyAndPasteAvailabilityIsCarriedAndDimmedLikeUndoAndRedo() {
        val source = java.io.File("src/main/java/com/materialapps/keyboard/keyboard/ActionBarView.kt").readText()
        assertTrue(source.contains("fun updateToolAvailability(canUndo: Boolean, canRedo: Boolean, canCopy: Boolean, canPaste: Boolean)"))
        assertTrue(source.contains("setToolEnabled(toolButtons[\"copy\"], canCopy)"))
        assertTrue(source.contains("setToolEnabled(toolButtons[\"paste\"], canPaste)"))
        assertTrue(source.contains("enabled = toolCanCopy, key = \"copy\""))
        assertTrue(source.contains("enabled = toolCanPaste, key = \"paste\""))
        val view = java.io.File("src/main/java/com/materialapps/keyboard/keyboard/KeyboardView.kt").readText()
        assertTrue(view.contains("ime.engine.canCopy, ime.hasClipboard()"))
    }
}
