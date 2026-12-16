package com.materialapps.keyboard.keyboard

import com.materialapps.keyboard.typing.Spoken
import com.materialapps.keyboard.typing.swipeUnreadableIn
import com.materialapps.keyboard.typing.typingLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Türkçe: the Turkish Q keys with both i's, Turkish case (i/İ, ı/I), and its typing model when installed. */
class TurkishLayoutTest {
    private fun page(shifted: Boolean = false) =
        KeyboardPage(Spoken.Turkish, symbols = false, more = false, shifted = shifted, locked = false, enter = EnterKey(null, 0))

    @Test fun turkishHasATypingModelAndItsOwnQKeys() {
        assertEquals("Türkçe", Spoken.Turkish.label)
        assertEquals(Spoken.Turkish, Spoken.matching("tr"))
        assertTrue(Spoken.Turkish in Spoken.available())
        assertTrue(Spoken.Turkish.hasModel)
        assertEquals(Spoken.Turkish, typingLayout(Spoken.Turkish))
        assertEquals(Spoken.Turkish, Spoken.automatic(listOf("tr", "en")))
        assertEquals(null, swipeUnreadableIn(Spoken.Turkish))
        assertEquals(null, swipeUnreadableIn(null))
    }

    @Test fun turkishQWithBothIsAndTheirOwnCapitals() {
        val turkish = page()
        assertEquals("tr", turkish.letterLayout)
        assertEquals(listOf("qwertyuıopğü", "asdfghjklşi", "zxcvbnmöç"), turkish.lines)
        assertEquals(1.5f, KeyboardMetrics.sideWidth(turkish, turkish.lines))
        // The circumflex first, then the other i; shifted, ı's key holds I İ Î and i's İ Î I.
        assertEquals(listOf("ı", "i", "î"), LetterFeedback.options('ı', "tr").take(3))
        assertEquals(listOf("i", "î", "ı"), LetterFeedback.options('i', "tr").take(3))
        assertEquals(listOf("I", "İ", "Î"), LetterFeedback.options('I', "tr").take(3))
        assertEquals(listOf("İ", "Î", "I"), LetterFeedback.options('İ', "tr").take(3))
        assertEquals(listOf("a", "â"), LetterFeedback.options('a', "tr").take(2))
        // ç, ö and ü have keys, so c, o and u no longer hold them, and the Turkish letters hold nothing.
        assertTrue("ç" !in LetterFeedback.options('c', "tr"))
        assertTrue("ö" !in LetterFeedback.options('o', "tr"))
        assertTrue("ü" !in LetterFeedback.options('u', "tr"))
        for (c in "ğüşöç") assertEquals(emptyList<String>(), LetterFeedback.options(c, "tr"))
        // Other layouts keep root case: English's shifted i still holds I.
        assertEquals("I", LetterFeedback.options('I', "en").first())
    }
}
