package com.materialapps.keyboard.keyboard

import android.content.SharedPreferences
import com.materialapps.keyboard.typing.ClipboardRetention
import com.materialapps.keyboard.typing.TypingPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Labs › Keyboard › Clipboard history › Keep copied items for: the four choices, the 24-hour default, and the
 * stored preference's validation fallback. */
class ClipboardRetentionTest {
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

    @Test fun theDefaultIsADay() {
        assertEquals(ClipboardRetention.OneDay, ClipboardRetention.of(null))
        assertEquals(ClipboardRetention.OneDay, ClipboardRetention.of(""))
        assertEquals(ClipboardRetention.OneDay, ClipboardRetention.of("unknown"))
        assertEquals(ClipboardRetention.OneDay, TypingPreferences(MemoryPrefs()).clipboardRetention)
    }

    @Test fun everyRetentionRoundTripsByKey() {
        assertEquals(setOf("hour", "day", "week", "never"), ClipboardRetention.entries.map { it.key }.toSet())
        ClipboardRetention.entries.forEach { assertEquals(it, ClipboardRetention.of(it.key)) }
        assertEquals(60 * 60 * 1000L, ClipboardRetention.OneHour.ms)
        assertEquals(24 * 60 * 60 * 1000L, ClipboardRetention.OneDay.ms)
        assertEquals(7 * 24 * 60 * 60 * 1000L, ClipboardRetention.SevenDays.ms)
        assertNull(ClipboardRetention.Never.ms)
    }

    @Test fun thePreferenceStoresTheKeyAndFallsBackOnStaleValues() {
        val raw = MemoryPrefs()
        val prefs = TypingPreferences(raw)
        prefs.clipboardRetention = ClipboardRetention.SevenDays
        assertEquals("week", raw.getString(TypingPreferences.CLIPBOARD_RETENTION, null))
        assertEquals(ClipboardRetention.SevenDays, prefs.clipboardRetention)
        prefs.clipboardRetention = ClipboardRetention.Never
        assertEquals("never", raw.getString(TypingPreferences.CLIPBOARD_RETENTION, null))
        assertNull(prefs.clipboardRetention.ms)
        raw.edit().putString(TypingPreferences.CLIPBOARD_RETENTION, "bogus").apply()
        assertEquals(ClipboardRetention.OneDay, prefs.clipboardRetention)
    }
}
