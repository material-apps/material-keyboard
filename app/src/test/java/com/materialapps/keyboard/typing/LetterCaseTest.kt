package com.materialapps.keyboard.typing

import org.junit.Assert.assertEquals
import org.junit.Test

/** Turkish keeps its two i's (i/İ, ı/I) in helper casing used across the typing engine; other
 * languages keep the root locale's rules. */
class LetterCaseTest {
    @Test fun turkishStringCasingUsesItsOwnI() {
        assertEquals("istanbul", LetterCase.lower("İSTANBUL", "tr"))
        assertEquals("İSTANBUL", LetterCase.upper("istanbul", "tr"))
        assertEquals("İstanbul", LetterCase.capitalize("istanbul", "tr"))
        assertEquals("ı", LetterCase.lower("I", "tr"))
        assertEquals("I", LetterCase.upper("ı", "tr"))
        assertEquals("i", LetterCase.lower("İ", "tr"))
        assertEquals("İ", LetterCase.upper("i", "tr"))
        // Regional tags and uppercase language codes still select Turkish.
        assertEquals("istanbul", LetterCase.lower("İSTANBUL", "tr-TR"))
        assertEquals("istanbul", LetterCase.lower("İSTANBUL", "TR"))
    }

    @Test fun otherLanguagesKeepRootCasing() {
        assertEquals("i\u0307stanbul", LetterCase.lower("İSTANBUL", "en"))
        assertEquals("ISTANBUL", LetterCase.upper("istanbul", "en"))
        assertEquals("Istanbul", LetterCase.capitalize("istanbul", "en"))
        assertEquals("I", LetterCase.upper("i", null))
        assertEquals("i\u0307", LetterCase.lower("İ", null))
    }

    @Test fun previousWordUsesLanguageCasingForTurkish() {
        assertEquals("istanbul", TypingWord.previousWord("İSTANBUL ", "tr"))
        assertEquals("i\u0307stanbul", TypingWord.previousWord("İSTANBUL "))
    }

    @Test fun everyPreviousWordCallInTypingWordPassesTheModelLanguage() {
        val file = java.io.File("src/main/java/com/materialapps/keyboard/typing/TypingWord.kt")
        val calls = file.readLines().filter { "previousWord(" in it && "fun previousWord" !in it }
        assertEquals(3, calls.size)
        calls.forEach { assertTrue(it, "model.language" in it) }
    }
}
