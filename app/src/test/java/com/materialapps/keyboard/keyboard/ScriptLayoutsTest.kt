package com.materialapps.keyboard.keyboard

import com.materialapps.keyboard.typing.LetterCase
import com.materialapps.keyboard.typing.Spoken
import com.materialapps.keyboard.typing.swipeUnreadableIn
import com.materialapps.keyboard.typing.typingLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** हिन्दी, বাংলা and اردو: the final three Devanagari, Bengali and Urdu script layouts, each model-backed. */
class ScriptLayoutsTest {
    private fun page(language: Spoken, shifted: Boolean = false) =
        KeyboardPage(language, symbols = false, more = false, shifted = shifted, locked = false, enter = EnterKey(null, 0))

    private val languages = listOf(
        Triple("hi", Spoken.Hindi, "हिन्दी") to listOf("ौैाीूबहगदजड\u093C", "ोे्िुपरकतचट", "ॉंँृमनवलसय"),
        Triple("bn", Spoken.Bengali, "বাংলা") to listOf("ৌৈাীূবহগদজড\u09BC", "োে্িুপরকতচট", "ৃংঁঃৎমনলসয"),
        Triple("ur", Spoken.Urdu, "اردو") to listOf("طصھدٹپتبجچحخ", "فقلاےرنومکگ", "ضعسشغئہیںڈ"),
    )

    /** Every letter of each language's MTKB alphabet (Hindi 61, Bengali 60, Urdu 50). */
    private val alphabets = mapOf(
        Spoken.Hindi to "अआइईउऊऋएऐओऔऑकखगघङचछजझञटठडढणतथदधनपफबभमयरलवशषसहािीुूृेैोौॉंँः़्",
        Spoken.Bengali to "অআইঈউঊঋএঐওঔকখগঘঙচছজঝঞটঠডঢণতথদধনপফবভমযরলশষসহািীুূৃেৈোৌংঁঃ্ৎ়ৗ",
        Spoken.Urdu to "ءآأؤإئابةتثجحخدذرزسشصضطظعغفقكلمنهوىيپٹچڈڑژگکںھہیےۃ",
    )

    @Test fun hindiBengaliUrduAreModelBackedLanguages() {
        for ((triple, _) in languages) {
            val (code, language, label) = triple
            assertEquals(label, language.label)
            assertEquals(language, Spoken.matching(code))
            assertTrue(language in Spoken.available())
            assertTrue(language.hasModel)
            assertEquals(language, typingLayout(language))
            assertEquals(language, Spoken.automatic(listOf(code)))
            assertEquals(code, language.layoutCode)
            assertNull(swipeUnreadableIn(language))
        }
    }

    @Test fun rowsAreThreeBalancedRowsWithoutDuplicates() {
        for ((triple, expected) in languages) {
            val (_, language, _) = triple
            val shown = page(language)
            assertEquals(expected, shown.lines)
            assertEquals(listOf(12, 11, 10), shown.lines.map { it.length })
            assertEquals(12, KeyboardMetrics.columns(shown.lines))
            // Row 3's ten keys share its width with one-cell shift and delete.
            assertEquals(1f, KeyboardMetrics.sideWidth(shown, shown.lines))
            val all = shown.lines.joinToString("")
            assertEquals("${language.code} repeats a key", all.length, all.toSet().size)
        }
    }

    @Test fun everyAlphabetCharacterAndNuktaFormIsReachable() {
        for ((triple, _) in languages) {
            val (_, language, _) = triple
            val shown = page(language)
            val reachable = LinkedHashSet<Char>()
            val heldStrings = ArrayList<String>()
            for ((row, line) in shown.lines.withIndex()) for ((position, c) in line.withIndex()) {
                reachable += c
                val holds = LetterFeedback.holds(c, language.layoutCode, shown.hint(row, position))
                val options = LetterFeedback.options(c, language.layoutCode)
                if (options.isNotEmpty()) assertEquals(c.toString(), options.first())
                for (option in holds) {
                    reachable += option.toList()
                    if (row > 0 || position >= KeyboardLetters.DIGITS.length) heldStrings += option
                    else if (option.length > 1) heldStrings += option
                }
                // Long holds split into readable pop-up rows without losing anything.
                val rows = LetterFeedback.holdRows(options)
                assertEquals(options, rows.flatten())
                assertTrue(rows.all { it.size <= 10 })
            }
            val missing = alphabets.getValue(language).filter { it !in reachable }
            assertTrue("${language.code} cannot type $missing", missing.isEmpty())
            for (form in when (language) {
                Spoken.Hindi -> listOf("\u0915\u093C", "\u0916\u093C", "\u0917\u093C", "\u091C\u093C",
                    "\u0921\u093C", "\u0922\u093C", "\u092B\u093C")
                Spoken.Bengali -> listOf("\u09A1\u09BC", "\u09A2\u09BC", "\u09AF\u09BC")
                else -> listOf("آ", "أ", "إ", "ؤ", "ئ", "ء", "ي", "ى", "ه", "ة", "ۃ", "ك", "ڑ", "ز", "ژ", "ذ", "ث", "ظ")
            }) {
                val ok = if (form.length == 1) form[0] in reachable else form in heldStrings
                assertTrue("${language.code} lacks held form $form", ok)
            }
        }
    }

    @Test fun heldFamiliesAndSignsStayOrdered() {
        // क holds its varga, क़ ख़ ग़, and the rest; vowel signs hold their independent vowels.
        assertEquals(listOf("क", "क\u093C", "ख", "ख\u093C", "ग", "ग\u093C", "घ", "ङ"),
            LetterFeedback.options('क', "hi"))
        assertEquals(listOf("ा", "अ", "आ"), LetterFeedback.options('ा', "hi"))
        assertEquals(listOf("ौ", "औ"), LetterFeedback.options('ौ', "hi"))
        assertEquals(listOf("ॉ", "ऑ"), LetterFeedback.options('ॉ', "hi"))
        assertEquals(listOf("ं", "ँ", "ः"), LetterFeedback.options('ं', "hi"))
        assertEquals(listOf("ा", "অ", "আ"), LetterFeedback.options('া', "bn"))
        assertEquals(listOf("ৌ", "ঔ", "ৗ"), LetterFeedback.options('ৌ', "bn"))
        assertEquals(listOf("য", "য\u09BC", "র", "ল", "শ", "ষ", "স", "হ"), LetterFeedback.options('য', "bn"))
        assertEquals(listOf("ا", "آ", "أ", "إ", "ء"), LetterFeedback.options('ا', "ur"))
        assertEquals(listOf("ی", "ي", "ى", "ئ", "ے"), LetterFeedback.options('ی', "ur"))
        assertEquals(listOf("ہ", "ه", "ة", "ۃ"), LetterFeedback.options('ہ', "ur"))
        assertEquals(listOf("ر", "ڑ", "ز", "ژ"), LetterFeedback.options('ر', "ur"))
        // Keys with no held family still type themselves.
        assertEquals(emptyList<String>(), LetterFeedback.options('ब', "hi"))
        assertEquals(emptyList<String>(), LetterFeedback.options('ম', "bn"))
        assertEquals(emptyList<String>(), LetterFeedback.options('ل', "ur"))
    }

    @Test fun caselessScriptsKeepTheirLettersUnderShift() {
        // Like العربية and Русский, these scripts have no capitals; shift changes neither the rows nor the holds.
        for ((triple, _) in languages) {
            val (_, language, _) = triple
            val plain = page(language)
            val shifted = page(language, shifted = true)
            assertEquals(plain.lines, shifted.lines)
            for (line in plain.lines) for (c in line) {
                assertEquals(c, LetterCase.upper(c, language.layoutCode))
                assertEquals(c, LetterCase.lower(c, language.layoutCode))
                assertEquals(LetterFeedback.options(c, language.layoutCode),
                    LetterFeedback.options(c.uppercaseChar(), language.layoutCode))
            }
        }
    }
}
