package com.materialapps.keyboard.typing

import com.materialapps.keyboard.typingModelFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Next-word fallbacks: frequent unigrams fill short pair rows and stand in for unknown previous
 * words and for languages without their built-in starter tables. */
class TypingFallbackTest {
    private fun model(language: String = "en") = TypingModel.file(typingModelFile(language), language)
    private fun word(language: String = "en") = TypingWord(SpatialDecoder(model(language)), spatial = false)

    @Test fun frequentWordsAndShortPairRowsFillToThree() {
        val m = model()
        val top = m.frequentWords(swears = false)
        assertEquals(listOf("the", "of", "and"), top)
        assertEquals(top, m.nextWords(-1, swears = false))
        val hi = m.index("hi")
        assertTrue("hi is in the English model", hi >= 0)
        // "hi" has no stored pair row: fill tops the empty row up with the commonest unigrams.
        assertEquals(top, m.nextWords(hi, swears = false, fill = true))
        assertTrue(m.nextWords(hi, swears = false, fill = false).isEmpty())
    }

    @Test fun startersFallBackToModelUnigramsForLanguagesWithoutTables() {
        val m = model()
        assertEquals(listOf("I", "the", "I'm"), TypingWord.starters("en", sentence = true, m, swears = false))
        assertEquals(listOf("I", "but", "and"), TypingWord.starters("en", sentence = false, m, swears = false))
        // No built-in table for Hindi (or any newer model language): the model's commonest allowed words.
        assertEquals(listOf("the", "of", "and"), TypingWord.starters("hi", sentence = true, m, swears = false))
        assertEquals(listOf("the", "of", "and"), TypingWord.starters("hi", sentence = false, m, swears = false))
    }

    @Test fun unknownPreviousFallsBackToFrequentUnigrams() {
        assertEquals(listOf("the", "of", "and"), word().predictions("zzqx "))
        // A different language falls back to its own model's commonest unigrams.
        assertEquals(listOf("de", "la", "y"), word("es").predictions("zzqx "))
    }
}
