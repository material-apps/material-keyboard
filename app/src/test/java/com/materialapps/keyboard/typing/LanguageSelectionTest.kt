package com.materialapps.keyboard.typing

import android.content.SharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Multi-language selection: the pure layout resolver, the enabled_layouts preference (parsing,
 * legacy migration, materialisation, pack-deletion pruning) and pinning without narrowing the list. */
class LanguageSelectionTest {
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

    private val all = { _: Spoken -> true }

    @Test fun resolverUsesPinnedLanguageWhenEnabledAndAvailable() {
        assertEquals(Spoken.Spanish, resolveLayout(listOf("de"), Spoken.Spanish,
            listOf(Spoken.English, Spoken.Spanish), all))
    }

    @Test fun resolverFallsBackToSystemLanguageWhenPinnedIsNotEnabled() {
        // Pinned layout is Spanish, but only English and German are enabled: Automatic among them wins.
        assertEquals(Spoken.German, resolveLayout(listOf("de", "en"), Spoken.Spanish,
            listOf(Spoken.English, Spoken.German), all))
        // A pinned layout whose pack is unavailable behaves the same.
        assertEquals(Spoken.English, resolveLayout(listOf("en", "de"), Spoken.Hindi,
            listOf(Spoken.English, Spoken.Hindi)) { it != Spoken.Hindi })
    }

    @Test fun resolverPicksThePhonesFirstEnabledAndAvailableLanguage() {
        assertEquals(Spoken.French, resolveLayout(listOf("ja", "fr", "de"), null,
            listOf(Spoken.English, Spoken.French, Spoken.German), all))
        // The first system language not enabled is skipped for the next one that is.
        assertEquals(Spoken.German, resolveLayout(listOf("es", "de"), null,
            listOf(Spoken.English, Spoken.German), all))
    }

    @Test fun resolverFallsBackToFirstEnabledAvailableWhenNoSystemLanguageMatches() {
        assertEquals(Spoken.Italian, resolveLayout(listOf("ja", "ko"), null,
            listOf(Spoken.English, Spoken.Italian), all))
        // Unavailable enabled languages are skipped.
        assertEquals(Spoken.Portuguese, resolveLayout(emptyList(), null,
            listOf(Spoken.Hindi, Spoken.Portuguese)) { it != Spoken.Hindi })
    }

    @Test fun resolverFallsBackToEnglishWhenNothingEnabledIsAvailable() {
        assertEquals(Spoken.English, resolveLayout(listOf("de"), null, emptyList(), all))
        assertEquals(Spoken.English, resolveLayout(listOf("de"), Spoken.German, listOf(Spoken.German)) { false })
    }

    @Test fun effectiveEnabledLayoutsDerivesLegacyAutomaticAndPinnedLayouts() {
        val prefs = TypingPreferences(MemoryPrefs())
        val installed = listOf(Spoken.English, Spoken.Spanish, Spoken.Hungarian)
        // Never set: Automatic behaves as every available language.
        assertNull(prefs.enabledLayouts)
        assertEquals(installed, prefs.effectiveEnabledLayouts(installed))
        // Legacy pinned layout: that language alone is enabled.
        prefs.layout = Spoken.Spanish
        assertEquals(listOf(Spoken.Spanish), prefs.effectiveEnabledLayouts(installed))
        // Explicit list wins over both.
        prefs.enabledLayouts = listOf(Spoken.English, Spoken.Hungarian)
        assertEquals(listOf(Spoken.English, Spoken.Hungarian), prefs.effectiveEnabledLayouts(installed))
    }

    @Test fun enabledLayoutsPrefStoresCanonicalCodesAndParsesAliasesDedupedInOrder() {
        val store = MemoryPrefs()
        val prefs = TypingPreferences(store)
        prefs.enabledLayouts = listOf(Spoken.Norwegian, Spoken.Indonesian, Spoken.Spanish)
        assertEquals("nb,id,es", store.getString(TypingPreferences.ENABLED_LAYOUTS, null))
        // Stale and alias codes: unknown dropped, aliases resolved to the same canonical layout, first kept.
        store.edit().putString(TypingPreferences.ENABLED_LAYOUTS, " es , in, nb, zh, es , nn , ").apply()
        assertEquals(listOf(Spoken.Spanish, Spoken.Indonesian, Spoken.Norwegian), prefs.enabledLayouts)
        // An explicit empty/blank list is an empty list, never a crash.
        store.edit().putString(TypingPreferences.ENABLED_LAYOUTS, "zh").apply()
        assertEquals(emptyList<Spoken>(), prefs.enabledLayouts)
    }

    @Test fun materialiseAddAndRemoveEditTheExplicitList() {
        val store = MemoryPrefs()
        val prefs = TypingPreferences(store)
        val installed = listOf(Spoken.English, Spoken.Spanish, Spoken.Hungarian)
        // Legacy Automatic materialises as all available, then removes Spanish.
        assertEquals(listOf(Spoken.English, Spoken.Spanish, Spoken.Hungarian),
            prefs.materializeEnabledLayouts(installed))
        assertTrue(store.contains(TypingPreferences.ENABLED_LAYOUTS))
        assertEquals(listOf(Spoken.English, Spoken.Hungarian),
            prefs.removeEnabledLayout(Spoken.Spanish, installed))
        // Removing one that is not there changes nothing and keeps the order.
        assertEquals(listOf(Spoken.English, Spoken.Hungarian),
            prefs.removeEnabledLayout(Spoken.Spanish, installed))

        // Legacy pinned layout materialises as that language alone; adding appends in order.
        val pinnedStore = MemoryPrefs()
        val pinned = TypingPreferences(pinnedStore)
        pinned.layout = Spoken.Hungarian
        assertEquals(listOf(Spoken.Hungarian, Spoken.Spanish),
            pinned.addEnabledLayout(Spoken.Spanish, installed))
        assertEquals("hu,es", pinnedStore.getString(TypingPreferences.ENABLED_LAYOUTS, null))
    }

    @Test fun removeFromEnabledIfPrunesDeletedPackAndLeavesImplicitListAlone() {
        val store = MemoryPrefs()
        val prefs = TypingPreferences(store)
        prefs.enabledLayouts = listOf(Spoken.English, Spoken.Hindi, Spoken.Indonesian)
        prefs.removeFromEnabledIf("hi")
        assertEquals(listOf(Spoken.English, Spoken.Indonesian), prefs.enabledLayouts)
        // Legacy Indonesian code prunes Indonesian; unknown/stale codes are ignored.
        prefs.removeFromEnabledIf("in")
        assertEquals(listOf(Spoken.English), prefs.enabledLayouts)
        prefs.removeFromEnabledIf("zh")
        assertEquals(listOf(Spoken.English), prefs.enabledLayouts)
        // A deleted pack's pinned layout and enabled code both go, as TypingPackInstaller.delete does.
        prefs.layout = Spoken.Hindi
        prefs.enabledLayouts = listOf(Spoken.English, Spoken.Hindi)
        prefs.pruneLayout("hi")
        assertNull(prefs.layout)
        assertEquals(listOf(Spoken.English), prefs.enabledLayouts)
        // Implicit lists are not materialised by a pack deletion.
        val implicit = TypingPreferences(MemoryPrefs())
        implicit.layout = Spoken.Hindi
        implicit.removeFromEnabledIf("hi")
        assertNull(implicit.enabledLayouts)
        assertFalse(implicit.effectiveEnabledLayouts(listOf(Spoken.English)).isEmpty())
    }

    @Test fun selectLayoutPinsWithoutNarrowingLegacyAutomaticList() {
        val store = MemoryPrefs()
        val prefs = TypingPreferences(store)
        val installed = listOf(Spoken.English, Spoken.Spanish)
        // Legacy Automatic: picking Spanish must keep every installed language enabled.
        prefs.selectLayout(Spoken.Spanish, installed)
        assertEquals(Spoken.Spanish, prefs.layout)
        assertEquals(listOf(Spoken.English, Spoken.Spanish), prefs.enabledLayouts)
        // An explicit list is left as it is.
        prefs.enabledLayouts = listOf(Spoken.English)
        prefs.selectLayout(null, installed)
        assertNull(prefs.layout)
        assertEquals(listOf(Spoken.English), prefs.enabledLayouts)
        // Legacy pinned layout: going back to Automatic leaves the explicit list unset, so Automatic
        // again covers every available language as before.
        val legacy = TypingPreferences(MemoryPrefs())
        legacy.layout = Spoken.Spanish
        legacy.selectLayout(null, installed)
        assertNull(legacy.layout)
        assertNull(legacy.enabledLayouts)
        assertEquals(installed, legacy.effectiveEnabledLayouts(installed))
    }
}
