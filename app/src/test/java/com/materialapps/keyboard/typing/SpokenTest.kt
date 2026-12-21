package com.materialapps.keyboard.typing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
    }

    @Test fun automaticTypingLayoutResolvesThroughTheAutomaticLayout() {
        // The regression: Automatic on an English phone must still read English's typing model, so
        // typingLayout(automatic(...)) is English, never null from the raw (null) pinned preference.
        assertEquals(Spoken.English, typingLayout(Spoken.automatic(listOf("en"))))
        assertNotNull(typingLayout(Spoken.automatic(listOf("en"))))
        assertEquals(Spoken.German, typingLayout(Spoken.automatic(listOf("de"))))
    }

    @Test fun automaticWithNoMatchingLocaleFallsBackToEnglishWithAModel() {
        assertEquals(Spoken.English, Spoken.automatic(listOf("ja")))
        assertEquals(Spoken.English, Spoken.automatic(emptyList()))
        assertNotNull(typingLayout(Spoken.automatic(listOf("ja"))))
        assertEquals(Spoken.English, typingLayout(Spoken.automatic(listOf("ja"))))
    }

    @Test fun automaticForALayoutWithoutAModelTypesAsTapped() {
        // Русский has keys but no typing model yet: the automatic layout is Russian, and its typing
        // layout is null (letters type as tapped, with no suggestions from another language).
        assertEquals(Spoken.Russian, Spoken.automatic(listOf("ru")))
        assertNull(typingLayout(Spoken.automatic(listOf("ru"))))
        // A pinned layout with a model still wins over the automatic one.
        assertEquals(Spoken.English, typingLayout(Spoken.English))
    }
}
