package com.materialapps.keyboard.typing

import android.content.SharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Multi-language selection: the pure layout resolver, the enabled_layouts preference (parsing,
 * legacy migration, materialisation) and pinning without narrowing the list. */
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
        // A pinned layout that is unavailable behaves the same.
        assertEquals(Spoken.English, resolveLayout(listOf("en", "de"), Spoken.Polish,
            listOf(Spoken.English, Spoken.Polish)) { it != Spoken.Polish })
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
            listOf(Spoken.Polish, Spoken.Portuguese)) { it != Spoken.Polish })
    }

    @Test fun resolverFallsBackToEnglishWhenNothingEnabledIsAvailable() {
        assertEquals(Spoken.English, resolveLayout(listOf("de"), null, emptyList(), all))
        assertEquals(Spoken.English, resolveLayout(listOf("de"), Spoken.German, listOf(Spoken.German)) { false })
    }

    @Test fun effectiveEnabledLayoutsDerivesLegacyAutomaticAndPinnedLayouts() {
        val prefs = TypingPreferences(MemoryPrefs())
        val available = listOf(Spoken.English, Spoken.Spanish, Spoken.Polish)
        // Never set: Automatic behaves as every available language.
        assertNull(prefs.enabledLayouts)
        assertEquals(available, prefs.effectiveEnabledLayouts(available))
        // Legacy pinned layout: that language alone is enabled.
        prefs.layout = Spoken.Spanish
        assertEquals(listOf(Spoken.Spanish), prefs.effectiveEnabledLayouts(available))
        // Explicit list wins over both.
        prefs.enabledLayouts = listOf(Spoken.English, Spoken.Polish)
        assertEquals(listOf(Spoken.English, Spoken.Polish), prefs.effectiveEnabledLayouts(available))
    }

    @Test fun enabledLayoutsPrefStoresCanonicalCodesAndParsesAliasesDedupedInOrder() {
        val store = MemoryPrefs()
        val prefs = TypingPreferences(store)
        prefs.enabledLayouts = listOf(Spoken.Norwegian, Spoken.Polish, Spoken.Spanish)
        assertEquals("nb,pl,es", store.getString(TypingPreferences.ENABLED_LAYOUTS, null))
        // Stale and alias codes: unknown dropped (including the removed hu), aliases resolved to the same
        // canonical layout, first kept.
        store.edit().putString(TypingPreferences.ENABLED_LAYOUTS, " es , nb, zh, es , nn , pl , hu , ").apply()
        assertEquals(listOf(Spoken.Spanish, Spoken.Norwegian, Spoken.Polish), prefs.enabledLayouts)
        // An explicit empty list, never a crash.
        store.edit().putString(TypingPreferences.ENABLED_LAYOUTS, "zh").apply()
        assertEquals(emptyList<Spoken>(), prefs.enabledLayouts)
    }

    @Test fun materialiseAddAndRemoveEditTheExplicitList() {
        val store = MemoryPrefs()
        val prefs = TypingPreferences(store)
        val available = listOf(Spoken.English, Spoken.Spanish, Spoken.Polish)
        // Legacy Automatic materialises as all available, then removes Spanish.
        assertEquals(listOf(Spoken.English, Spoken.Spanish, Spoken.Polish),
            prefs.materializeEnabledLayouts(available))
        assertTrue(store.contains(TypingPreferences.ENABLED_LAYOUTS))
        assertEquals(listOf(Spoken.English, Spoken.Polish),
            prefs.removeEnabledLayout(Spoken.Spanish, available))
        // Removing one that is not there changes nothing and keeps the order.
        assertEquals(listOf(Spoken.English, Spoken.Polish),
            prefs.removeEnabledLayout(Spoken.Spanish, available))

        // Legacy pinned layout materialises as that language alone; adding appends in order.
        val pinnedStore = MemoryPrefs()
        val pinned = TypingPreferences(pinnedStore)
        pinned.layout = Spoken.Polish
        assertEquals(listOf(Spoken.Polish, Spoken.Spanish),
            pinned.addEnabledLayout(Spoken.Spanish, available))
        assertEquals("pl,es", pinnedStore.getString(TypingPreferences.ENABLED_LAYOUTS, null))
    }

    @Test fun pruneLayoutClearsDeletedPackFromPinnedAndExplicitEnabledLists() {
        val store = MemoryPrefs()
        val prefs = TypingPreferences(store)
        prefs.layout = Spoken.Spanish
        prefs.enabledLayouts = listOf(Spoken.English, Spoken.Spanish, Spoken.French)
        prefs.pruneLayout("es")
        assertNull(prefs.layout)
        assertEquals(listOf(Spoken.English, Spoken.French), prefs.enabledLayouts)
        // Unknown codes and languages that are not listed change nothing.
        prefs.pruneLayout("zh")
        prefs.pruneLayout("de")
        assertEquals(listOf(Spoken.English, Spoken.French), prefs.enabledLayouts)
        // Removing itself from an implicit (legacy Automatic) list leaves it unset rather than materialised.
        val implicit = TypingPreferences(MemoryPrefs())
        implicit.layout = Spoken.German
        implicit.pruneLayout("de")
        assertNull(implicit.layout)
        assertNull(implicit.enabledLayouts)
        // Norwegian aliases prune the same layout.
        val norwegian = TypingPreferences(MemoryPrefs())
        norwegian.layout = Spoken.Norwegian
        norwegian.enabledLayouts = listOf(Spoken.English, Spoken.Norwegian)
        norwegian.pruneLayout("no")
        assertNull(norwegian.layout)
        assertEquals(listOf(Spoken.English), norwegian.enabledLayouts)
    }

    @Test fun selectLayoutPinsWithoutNarrowingLegacyAutomaticList() {
        val store = MemoryPrefs()
        val prefs = TypingPreferences(store)
        val available = listOf(Spoken.English, Spoken.Spanish)
        // Legacy Automatic: picking Spanish must keep every available language enabled.
        prefs.selectLayout(Spoken.Spanish, available)
        assertEquals(Spoken.Spanish, prefs.layout)
        assertEquals(listOf(Spoken.English, Spoken.Spanish), prefs.enabledLayouts)
        // An explicit list is left as it is.
        prefs.enabledLayouts = listOf(Spoken.English)
        prefs.selectLayout(null, available)
        assertNull(prefs.layout)
        assertEquals(listOf(Spoken.English), prefs.enabledLayouts)
        // Legacy pinned layout: going back to Automatic leaves the explicit list unset, so Automatic
        // again covers every available language as before.
        val legacy = TypingPreferences(MemoryPrefs())
        legacy.layout = Spoken.Spanish
        legacy.selectLayout(null, available)
        assertNull(legacy.layout)
        assertNull(legacy.enabledLayouts)
        assertEquals(available, legacy.effectiveEnabledLayouts(available))
    }
}
