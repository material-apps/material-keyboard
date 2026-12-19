package com.materialapps.keyboard.typing

import com.materialapps.keyboard.keyboard.DeleteSlide
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Combining marks in Devanagari, Bengali and Urdu belong to words: vowel signs, nukta, halant and
 * anusvara keep a word together for typing, suggestions, previous-word context and deletion. */
class WordCharsTest {
    @Test fun lettersAndCombiningMarksAreWordCharacters() {
        for (c in listOf('क', 'ि', 'ा', '्', '़', 'ं', 'ँ', 'ी', 'ক', 'ি', '়', '্', 'ং')) {
            assertTrue("U+${c.code.toString(16)} should be a word character", WordChars.isWordChar(c))
        }
        // Enclosing mark (Me) too.
        assertTrue(WordChars.isWordChar('\u20DD'))
        assertFalse(WordChars.isWordChar('1'))
        assertFalse(WordChars.isWordChar(' '))
        assertFalse(WordChars.isWordChar('.'))
        assertFalse(WordChars.isWordChar('\''))
        assertTrue(WordChars.isWordCharOrDigit('7'))
        assertTrue(WordChars.isWordCharOrDigit('ि'))
        assertFalse(WordChars.isWordCharOrDigit('!'))
        // Supplementary-plane code point checks used by deletion and word files.
        assertTrue(WordChars.isWordChar(0x0915)) // क
        assertTrue(WordChars.isWordChar(0x093F)) // ि
        assertTrue(WordChars.isWordCharOrDigit(0x09BE)) // া (Mc)
        assertFalse(WordChars.isWordCharOrDigit('!'.code))
    }

    @Test fun wordTokenizationKeepsTrailingAndMedialMarks() {
        assertEquals("कि", TypingWord.currentToken("कि"))
        assertEquals(2, TypingWord.currentToken("कि")!!.length)
        assertEquals("कि", TypingWord.currentToken("मैं कि"))
        assertEquals("कि", TypingWord.previousWord("कि "))
        assertEquals("কি", TypingWord.previousWord("আমি কি "))
        assertTrue(TypingWord.endsBareWord("कि"))
        assertTrue(TypingWord.endsBareWord("কি"))
    }

    @Test fun deleteSlideCountsMarksInTheWord() {
        assertEquals(listOf(3), DeleteSlide.wordLengths("कि ").toList())
        assertEquals(listOf(3, 6), DeleteSlide.wordLengths("दो कि ").toList())
    }
}
