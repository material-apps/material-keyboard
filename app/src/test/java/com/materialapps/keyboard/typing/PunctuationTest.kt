package com.materialapps.keyboard.typing

import com.materialapps.keyboard.keyboard.SpaceRules
import com.materialapps.keyboard.typingModelFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Devanagari danda/double danda and Arabic/Urdu punctuation: word and sentence boundaries,
 * clause starters, and picked-word spacing. */
class PunctuationTest {
    private fun word(language: String = "en") =
        TypingWord(SpatialDecoder(TypingModel.file(typingModelFile(language), language)), spatial = false)

    @Test fun dandaAndArabicMarksCloseWordsAndSentences() {
        for (c in "\u0964\u0965\u061F\u060C\u061B") assertTrue("U+${c.code.toString(16)} ends a word", TypingWord.endsWord(c))
        for (c in "\u0964\u0965\u061F") {
            val mark = "U+${c.code.toString(16)}"
            assertTrue("$mark starts a sentence", TypingWord.startsSentence("टेक्स्ट$c "))
            assertTrue("$mark is a boundary", TypingWord.boundary(c))
            assertFalse("$mark leaves a bare word", TypingWord.endsBareWord("टेक्स्ट$c"))
        }
        for (c in "\u060C\u061B") {
            val mark = "U+${c.code.toString(16)}"
            assertFalse("$mark is mid-sentence", TypingWord.startsSentence("टेक्स्ट$c "))
            assertTrue("$mark is a boundary", TypingWord.boundary(c))
            assertFalse("$mark leaves a bare word", TypingWord.endsBareWord("टेक्स्ट$c"))
        }
        // A trailing danda or Arabic comma does not carry the token on.
        assertEquals(null, TypingWord.currentToken("नमस्ते\u0964 "))
        assertEquals(null, TypingWord.currentToken("مرحبا\u060C "))
    }

    @Test fun sentenceAndClauseMarksDrivePredictions() {
        val w = word()
        for (mark in listOf('\u0964', '\u0965', '\u061F')) {
            assertEquals("after U+${mark.code.toString(16)}", listOf("I", "The", "I'm"), w.predictions("Done$mark "))
            assertEquals(listOf("I", "the", "I'm"), w.predictions("Done$mark ", capitalize = false))
        }
        for (mark in listOf('\u060C', '\u061B')) {
            assertEquals("after U+${mark.code.toString(16)}", listOf("I", "but", "and"), w.predictions("Running late$mark "))
        }
    }

    @Test fun spaceRulesTreatTheNewMarksAsClauseMarks() {
        for (c in "\u0964\u0965\u061F\u060C\u061B") {
            val mark = "U+${c.code.toString(16)}"
            assertTrue("$mark takes a picked space", SpaceRules.takesPickedSpace(c, url = false))
            assertTrue("$mark joins in a URL", SpaceRules.takesPickedSpace(c, url = true))
            assertTrue("$mark puts the space back", SpaceRules.movesPickedSpace(c, url = false))
            assertFalse("$mark keeps joining in a URL", SpaceRules.movesPickedSpace(c, url = true))
            assertTrue("$mark separates a picked word", SpaceRules.separates("$c next"))
        }
    }
}
