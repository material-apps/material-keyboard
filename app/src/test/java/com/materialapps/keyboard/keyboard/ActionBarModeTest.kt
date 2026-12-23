package com.materialapps.keyboard.keyboard

import android.content.SharedPreferences
import com.materialapps.keyboard.typing.TypingPreferences
import org.junit.Assert.assertEquals
import org.junit.Test

/** Keyboard › Action bar position: both placements, the default above the suggestions, and the stored preference's
 * validation fallback. */
class ActionBarModeTest {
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

    @Test fun theDefaultIsTheRowAboveTheKeyboard() {
        assertEquals(ActionBarMode.Row, ActionBarMode.of(null))
        assertEquals(ActionBarMode.Row, ActionBarMode.of(""))
        assertEquals(ActionBarMode.Row, ActionBarMode.of("unknown"))
    }

    @Test fun bothPlacementsRoundTripByKey() {
        assertEquals(setOf("row", "overlay"), ActionBarMode.entries.map { it.key }.toSet())
        ActionBarMode.entries.forEach { assertEquals(it, ActionBarMode.of(it.key)) }
        assertEquals(ActionBarMode.Overlay, ActionBarMode.of("overlay"))
        assertEquals(ActionBarMode.Row, ActionBarMode.of("row"))
    }

    @Test fun thePreferenceDefaultsToRowAndFallsBackOnStaleValues() {
        val raw = MemoryPrefs()
        val prefs = TypingPreferences(raw)
        assertEquals(ActionBarMode.Row, prefs.actionBarMode)
        prefs.actionBarMode = ActionBarMode.Overlay
        assertEquals("overlay", raw.getString(TypingPreferences.ACTION_BAR_MODE, null))
        assertEquals(ActionBarMode.Overlay, prefs.actionBarMode)
        prefs.actionBarMode = ActionBarMode.Row
        assertEquals("row", raw.getString(TypingPreferences.ACTION_BAR_MODE, null))
        raw.edit().putString(TypingPreferences.ACTION_BAR_MODE, "bogus").apply()
        assertEquals(ActionBarMode.Row, prefs.actionBarMode)
    }
}
