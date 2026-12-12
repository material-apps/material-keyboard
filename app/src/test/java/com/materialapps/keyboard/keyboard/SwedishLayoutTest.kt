package com.materialapps.keyboard.keyboard

import com.materialapps.keyboard.typing.Spoken
import com.materialapps.keyboard.typing.swipeUnreadableIn
import com.materialapps.keyboard.typing.typingLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Svenska as iPhone Hex has it: Apple's "QWERTY-Swedish-Finnish" rows, å ending row 1 and ö ä row 2, Apple's
 * Swedish long-press options held on the letters, and no typing model yet. */
class SwedishLayoutTest {
    private fun page(language: Spoken) =
        KeyboardPage(language, symbols = false, more = false, shifted = false, locked = false, enter = EnterKey(null, 0))

    @Test fun swedishIsALayoutWithNoTypingModelYet() {
        assertEquals("Svenska", Spoken.Swedish.label)
        assertEquals(Spoken.Swedish, Spoken.matching("sv"))
        assertEquals(Spoken.Swedish, Spoken.automatic(listOf("sv", "en")))
        // No typing model yet, pinned or automatic: its letters type as tapped, and swipes say so.
        assertEquals(null, typingLayout(Spoken.Swedish))
        assertEquals(null, typingLayout(null))
        assertEquals("Svenska", swipeUnreadableIn(Spoken.Swedish))
        assertEquals(null, swipeUnreadableIn(null))
    }

    @Test fun qwertyWithAringAndTheTwoDottedVowelsOnKeysOfTheirOwn() {
        val svenska = page(Spoken.Swedish)
        assertEquals("sv", svenska.letterLayout)
        assertEquals(listOf("qwertyuiopå", "asdfghjklöä", "zxcvbnm"), svenska.lines)
        // å, ö and ä have keys, so the vowels beside them hold neither.
        assertEquals(listOf("a", "á"), LetterFeedback.options('a', svenska.letterLayout).take(2))
        assertTrue("å" !in LetterFeedback.options('a', svenska.letterLayout))
        assertTrue("ä" !in LetterFeedback.options('a', svenska.letterLayout))
        assertEquals(listOf("o", "ő", "ọ", "ȯ"), LetterFeedback.options('o', svenska.letterLayout).take(4))
        assertTrue("ö" !in LetterFeedback.options('o', svenska.letterLayout))
        // Ö holds Ø and Ä holds Æ, as Apple's Swedish does, in capitals too.
        assertEquals(listOf("ö", "ø"), LetterFeedback.options('ö', svenska.letterLayout))
        assertEquals(listOf("ä", "æ"), LetterFeedback.options('ä', svenska.letterLayout))
        assertEquals(listOf("Ö", "Ø"), LetterFeedback.options('Ö', svenska.letterLayout))
        // Apple's Swedish consonants hold nothing, and neither does a key it leaves out.
        for (c in "qwrfphjxvm") assertEquals(emptyList<String>(), LetterFeedback.options(c, svenska.letterLayout))
        // Row 1's digit stays first under the finger; å, the eleventh key, has no digit to offer.
        assertEquals(listOf("1", "a", "á"), LetterFeedback.holds('a', svenska.letterLayout, '1').take(3))
        assertEquals(emptyList<String>(), LetterFeedback.holds('å', svenska.letterLayout, null))
    }
}
