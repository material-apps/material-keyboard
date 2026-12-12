package com.materialapps.keyboard.keyboard

import com.materialapps.keyboard.typing.Spoken
import com.materialapps.keyboard.typing.swipeUnreadableIn
import com.materialapps.keyboard.typing.typingLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Magyar as iPhone Hex has it: the standard Hungarian QWERTZ with its nine accented vowels held, QWERTY with Labs ›
 * Keyboard › Hungarian QWERTY layout, and no typing model yet. */
class HungarianLayoutTest {
    private fun page(language: Spoken, qwerty: Boolean) =
        KeyboardPage(language, symbols = false, more = false, shifted = false, locked = false, enter = EnterKey(null, 0),
            hungarianQwerty = qwerty)

    @Test fun hungarianIsALayoutWithNoTypingModelYet() {
        assertEquals("Magyar", Spoken.Hungarian.label)
        assertEquals(Spoken.Hungarian, Spoken.matching("hu"))
        assertEquals(Spoken.Hungarian, Spoken.automatic(listOf("hu", "en")))
        // No typing model yet, pinned or automatic: its letters type as tapped, and swipes say so.
        assertEquals(null, typingLayout(Spoken.Hungarian))
        assertEquals(null, typingLayout(null))
        assertEquals("Magyar", swipeUnreadableIn(Spoken.Hungarian))
        assertEquals(null, swipeUnreadableIn(null))
    }

    @Test fun qwertzByDefaultWithEveryAccentedVowelHeld() {
        val off = page(Spoken.Hungarian, qwerty = false)
        assertEquals("hu", off.letterLayout)
        assertEquals(listOf("qwertzuiop", "asdfghjkl", "yxcvbnm"), off.lines)
        assertEquals(listOf("o", "ó", "ö", "ő"), LetterFeedback.options('o', off.letterLayout).take(4))
        assertEquals(listOf("u", "ú", "ü", "ű"), LetterFeedback.options('u', off.letterLayout).take(4))
        assertEquals(listOf("U", "Ú", "Ü", "Ű"), LetterFeedback.options('U', off.letterLayout).take(4))
        assertEquals(listOf("a", "á"), LetterFeedback.options('a', off.letterLayout).take(2))
        assertEquals(listOf("e", "é"), LetterFeedback.options('e', off.letterLayout).take(2))
        assertEquals(listOf("i", "í"), LetterFeedback.options('i', off.letterLayout).take(2))
        // ő and ű are the double-acute letters, not õ or û.
        assertTrue("\u0151" in LetterFeedback.options('o', off.letterLayout))
        assertTrue("\u0171" in LetterFeedback.options('u', off.letterLayout))
        // Row 1's digit stays first under the finger.
        assertEquals(listOf("9", "o", "ó"), LetterFeedback.holds('o', off.letterLayout, '9').take(3))
        // Its consonants hold nothing.
        for (c in "qwrtzpsdfghjklyxcvbnm") assertEquals(emptyList<String>(), LetterFeedback.options(c, off.letterLayout))
    }

    @Test fun qwertyLabSwapsZAndYAndKeepsTheHolds() {
        val on = page(Spoken.Hungarian, qwerty = true)
        assertEquals(listOf("qwertyuiop", "asdfghjkl", "zxcvbnm"), on.lines)
        for (c in "aeiou") assertEquals(LetterFeedback.options(c, "hu"), LetterFeedback.options(c, on.letterLayout))
        // Other layouts ignore it.
        for (language in Spoken.entries.filter { it != Spoken.Hungarian })
            assertEquals(page(language, qwerty = false).lines, page(language, qwerty = true).lines)
    }
}
