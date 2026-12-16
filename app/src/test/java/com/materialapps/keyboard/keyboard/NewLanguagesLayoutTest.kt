package com.materialapps.keyboard.keyboard

import com.materialapps.keyboard.typing.Spoken
import com.materialapps.keyboard.typing.typingLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Indonesian, Dutch, Polish and Vietnamese: new model-backed QWERTY layouts in 0.1.24, with Polish and
 * Vietnamese diacritics held on the letters. */
class NewLanguagesLayoutTest {
    private fun page(language: Spoken) =
        KeyboardPage(language, symbols = false, more = false, shifted = false, locked = false, enter = EnterKey(null, 0))

    @Test fun indonesianDutchPolishVietnameseAreModelBackedQwerty() {
        for ((code, language, label) in listOf(
            Triple("id", Spoken.Indonesian, "Bahasa Indonesia"),
            Triple("nl", Spoken.Dutch, "Nederlands"),
            Triple("pl", Spoken.Polish, "Polski"),
            Triple("vi", Spoken.Vietnamese, "Tiếng Việt"),
        )) {
            assertEquals(label, language.label)
            assertEquals(language, Spoken.matching(code))
            assertEquals(code, language.layoutCode)
            assertTrue(language.hasModel)
            assertEquals(language, typingLayout(language))
            assertEquals(listOf("qwertyuiop", "asdfghjkl", "zxcvbnm"), page(language).lines)
        }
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
        assertTrue("ś" !in LetterFeedback.options('s', "en"))
        assertTrue("ą" !in LetterFeedback.options('a', "en"))
    }

    @Test fun vietnameseHoldsDStrokeAndPrecomposedToneForms() {
        assertEquals(listOf("d", "đ"), LetterFeedback.options('d', "vi"))
        assertEquals(listOf("D", "Đ"), LetterFeedback.options('D', "vi"))
        for ((base, chars) in listOf(
            'a' to "àảãáạăằẳẵắặâầẩẫấậ",
            'e' to "èẻẽéẹêềểễếệ",
            'i' to "ìỉĩíị",
            'o' to "òỏõóọôồổỗốộơờởỡớợ",
            'u' to "ùủũúụưừửữứự",
            'y' to "ỳỷỹýỵ",
        )) {
            val options = LetterFeedback.options(base, "vi")
            assertEquals(base.toString(), options.first())
            for (c in chars) assertTrue("$base lacks $c", c.toString() in options)
            assertEquals(options, LetterFeedback.options(base.uppercaseChar(), "vi").map { it.lowercaseChar().toString() })
        }
    }

    @Test fun longVietnameseHoldsSplitIntoReadableRows() {
        val o = LetterFeedback.options('o', "vi")
        val rows = LetterFeedback.holdRows(o)
        assertTrue(rows.size > 1)
        assertEquals(o, rows.flatten())
        assertTrue(rows.all { it.size <= 10 })
        // Short lists stay one row, as every existing layout expects.
        assertEquals(listOf(listOf("a", "ą")), LetterFeedback.holdRows(LetterFeedback.options('a', "pl")))
    }
}
