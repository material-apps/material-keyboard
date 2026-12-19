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

    @Test fun indonesianLegacyLanguageCodeResolvesToIndonesian() {
        // Android/Java report Indonesian's language subtag as the legacy "in" code.
        assertEquals(Spoken.Indonesian, Spoken.matching("in"))
        assertEquals(Spoken.Indonesian, Spoken.matching("id"))
        assertEquals(Spoken.Indonesian, Spoken.automatic(listOf("in")))
        assertEquals(Spoken.Indonesian, Spoken.automatic(listOf("in", "en")))
        assertEquals("id", Spoken.matching("in")?.layoutCode)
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

    @Test fun automaticForANewModelLanguageResolvesItsLayout() {
        // Русский, Türkçe and العربية now have models too: automatic picks the layout and typingLayout
        // keeps it so installed packs read their own language model.
        for ((code, language) in listOf("ru" to Spoken.Russian, "tr" to Spoken.Turkish,
                "ar" to Spoken.Arabic, "id" to Spoken.Indonesian, "nl" to Spoken.Dutch,
                "pl" to Spoken.Polish, "vi" to Spoken.Vietnamese,
                "hi" to Spoken.Hindi, "bn" to Spoken.Bengali, "ur" to Spoken.Urdu)) {
            assertEquals(language, Spoken.matching(code))
            assertEquals(language, Spoken.automatic(listOf(code)))
            assertEquals(language.layoutCode, code)
            assertEquals(language, typingLayout(language))
            assertEquals(language.label, Spoken.matching(code)?.label)
        }
        assertEquals(Spoken.Russian, Spoken.automatic(listOf("ru")))
        assertEquals(Spoken.Russian, typingLayout(Spoken.automatic(listOf("ru"))))
        assertEquals(Spoken.English, typingLayout(Spoken.English))
    }

    @Test fun automaticForALayoutWithoutAModelTypesAsTapped() {
        // Magyar has keys but no typing model yet: the automatic layout is Hungarian, and its typing
        // layout is null (letters type as tapped, with no suggestions from another language).
        assertEquals(Spoken.Hungarian, Spoken.automatic(listOf("hu")))
        assertNull(typingLayout(Spoken.automatic(listOf("hu"))))
        assertNull(typingLayout(Spoken.Hungarian))
        // A pinned layout with a model still wins over the automatic one.
        assertEquals(Spoken.English, typingLayout(Spoken.English))
    }
}
