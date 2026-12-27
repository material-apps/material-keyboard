package com.materialapps.keyboard.typing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Automatic layout (Spoken.automatic): the caller passes each system locale's language subtag
 * ({@code it.language}, e.g. "en" for en-US), in the person's order. */
class SpokenTest {
    @Test fun automaticOnAnEnglishPhoneIsEnglish() {
        assertEquals(Spoken.English, Spoken.automatic(listOf("en")))
        assertEquals(Spoken.English, Spoken.automatic(listOf("en", "de")))
    }

    @Test fun automaticFollowsThePhonesFirstLanguageWithALayout() {
        assertEquals(Spoken.German, Spoken.automatic(listOf("de", "en")))
        assertEquals(Spoken.Spanish, Spoken.automatic(listOf("es")))
        assertEquals(Spoken.Norwegian, Spoken.automatic(listOf("nb")))
        assertEquals(Spoken.Norwegian, Spoken.automatic(listOf("nn", "en")))
        assertEquals(Spoken.Polish, Spoken.automatic(listOf("pl", "en")))
    }

    @Test fun automaticTypingLayoutResolvesThroughTheAutomaticLayout() {
        // The regression: Automatic on an English phone must still read English's typing model, so
        // typingLayout(automatic(...)) is English, never null from the raw (null) pinned preference.
        assertEquals(Spoken.English, typingLayout(Spoken.automatic(listOf("en"))))
        assertNotNull(typingLayout(Spoken.automatic(listOf("en"))))
        assertEquals(Spoken.German, typingLayout(Spoken.automatic(listOf("de"))))
        assertEquals(Spoken.Polish, typingLayout(Spoken.automatic(listOf("pl"))))
    }

    @Test fun automaticWithNoMatchingLocaleFallsBackToEnglishWithAModel() {
        assertEquals(Spoken.English, Spoken.automatic(listOf("ja")))
        assertEquals(Spoken.English, Spoken.automatic(emptyList()))
        assertNotNull(typingLayout(Spoken.automatic(listOf("ja"))))
        assertEquals(Spoken.English, typingLayout(Spoken.automatic(listOf("ja"))))
    }

    @Test fun everyOfferedLanguageHasAModelAndRemovedLayoutsAreGone() {
        // Only HXTM-model languages are offered: English, Spanish, German, Norwegian, French, Italian,
        // Portuguese and Polish.
        assertEquals(listOf("en", "es", "de", "nb", "fr", "it", "pt", "pl"),
            Spoken.available().map { it.layoutCode })
        for (language in Spoken.available()) {
            assertTrue(language.hasModel)
            assertEquals(language, typingLayout(language))
            assertNull(swipeUnreadableIn(language))
        }
        // The layout-only languages, Arabic layout and their Labs settings are gone.
        for (code in listOf("ru", "hu", "sv", "tr", "ar")) assertNull(Spoken.matching(code))
        assertNull(Spoken.matching("pl-PL"))
        assertEquals(Spoken.Polish, Spoken.matching("pl"))
    }
}
