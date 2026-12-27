package com.materialapps.keyboard.keyboard

import com.materialapps.keyboard.typing.Spoken
import com.materialapps.keyboard.typing.swipeUnreadableIn
import com.materialapps.keyboard.typing.typingLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Polski: a model-backed standard QWERTY layout whose nine diacritics are held on their base letters. */
class PolishLayoutTest {
    private fun page(language: Spoken) =
        KeyboardPage(language, symbols = false, more = false, shifted = false, locked = false, enter = EnterKey(null, 0))

    @Test fun polishIsAModelBackedQwerty() {
        assertEquals("Polski", Spoken.Polish.label)
        assertEquals(Spoken.Polish, Spoken.matching("pl"))
        assertEquals("pl", Spoken.Polish.layoutCode)
        assertTrue(Spoken.Polish.hasModel)
        assertTrue(Spoken.Polish in Spoken.available())
        assertEquals(Spoken.Polish, typingLayout(Spoken.Polish))
        assertEquals(null, swipeUnreadableIn(Spoken.Polish))
        val polski = page(Spoken.Polish)
        assertEquals("pl", polski.letterLayout)
        assertEquals(listOf("qwertyuiop", "asdfghjkl", "zxcvbnm"), polski.lines)
        assertEquals(1.5f, KeyboardMetrics.sideWidth(polski, polski.lines))
    }

    @Test fun polishHoldsItsDiacriticsOnTheBaseLetters() {
        assertEquals(listOf("a", "ą"), LetterFeedback.options('a', "pl"))
        assertEquals(listOf("A", "Ą"), LetterFeedback.options('A', "pl"))
        assertEquals(listOf("c", "ć"), LetterFeedback.options('c', "pl"))
        assertEquals(listOf("e", "ę"), LetterFeedback.options('e', "pl"))
        assertEquals(listOf("l", "ł"), LetterFeedback.options('l', "pl"))
        assertEquals(listOf("n", "ń"), LetterFeedback.options('n', "pl"))
        assertEquals(listOf("o", "ó"), LetterFeedback.options('o', "pl"))
        assertEquals(listOf("s", "ś"), LetterFeedback.options('s', "pl"))
        assertEquals(listOf("z", "ź", "ż"), LetterFeedback.options('z', "pl"))
        assertEquals(listOf("Z", "Ź", "Ż"), LetterFeedback.options('Z', "pl"))
        // Letters without a Polish diacritic hold nothing.
        for (c in "bdfghijkmprtuwy") assertEquals(emptyList<String>(), LetterFeedback.options(c, "pl"))
        // Other layouts keep their own holds.
        assertTrue("ś" !in LetterFeedback.options('s', "en"))
        assertTrue("ą" !in LetterFeedback.options('a', "en"))
    }
}
