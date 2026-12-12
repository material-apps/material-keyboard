package com.materialapps.keyboard.keyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InsertionTest {
    @Test fun replacesASelectedWordWithoutJoiningItsNeighbours() {
        assertEquals(" hello ", insertion(" hello ", 'a', 'b'))
    }
    @Test fun respectsWhitespaceAndClosingPunctuationInTheEditor() {
        assertEquals("Hello", insertion("  Hello ", '\n', '!'))
        assertEquals("hello", insertion("hello", '(', ')'))
        assertEquals(", yes", insertion(", yes", 'e', null))
    }
    @Test fun emptyResultMakesNoEdit() {
        assertEquals("", insertion(" \n ", 'a', 'b'))
    }

    // The space bar (SpaceGesture, CursorSlide). These belong in a KeyboardGestureTest once new test files are agreed.
    @Test fun quickSpaceTapsThatDriftStillTypeTheirSpace() {
        for (ms in listOf(60L, 100L, 150L)) for (drift in listOf(8f, 21f, 42f, 63f)) {
            val space = SpaceGesture(start = 45f, step = 33f, stillSlop = 21f)
            space.down(500f, 50f, 0)
            for (t in 10L..ms step 10L) assertEquals(null, space.move(500f - drift * t / ms, 50f, t))
            assertEquals(true, space.up())
        }
    }
    @Test fun aSpaceSlideMovesTheCursorAtGboardsSteps() {
        val space = SpaceGesture(start = 45f, step = 33f, stillSlop = 21f)
        space.down(500f, 50f, 0)
        assertEquals(null, space.move(458f, 50f, 300))
        assertEquals(-1, space.move(455f, 50f, 310))
        assertEquals(-3, space.move(374f, 50f, 320))
        assertEquals(-15, space.move(-25f, 50f, 330))
        assertEquals(2, space.move(580f, 50f, 340))
        assertEquals(false, space.up())
    }
    // Labs › Keyboard › Hold space to move the cursor: a hold is a trackpad from where the finger is, and types no space.
    @Test fun aHeldSpaceBarMovesTheCursorFromWhereItWasHeldAndTypesNothing() {
        val space = SpaceGesture(start = 45f, step = 33f, stillSlop = 21f)
        space.down(500f, 50f, 0)
        assertEquals(null, space.move(510f, 50f, 200))
        space.hold()
        assertEquals(true, space.held)
        assertEquals(0, space.move(530f, 50f, 600))
        assertEquals(1, space.move(543f, 50f, 610))
        assertEquals(-2, space.move(444f, 50f, 620))
        assertEquals(false, space.up())
        val still = SpaceGesture(start = 45f, step = 33f, stillSlop = 21f)
        still.down(500f, 50f, 0); still.hold()
        assertEquals(false, still.up())
        still.down(500f, 50f, 1000)
        assertEquals(false, still.held)
        assertEquals(true, still.up())
    }
    // Labs › Keyboard › Hold delay: Default is exactly today's timing; the other steps scale the space bar's too.
    @Test fun holdDelayDefaultKeepsTodaysTimingAndTheSpaceBarScales() {
        assertEquals(HoldDelay.Default, HoldDelay.of(null))
        assertEquals(HoldDelay.Default, HoldDelay.of("unknown"))
        assertEquals(KeyboardMetrics.HOLD_MS, HoldDelay.Default.millis)
        for (system in listOf(400L, 1000L, 1500L)) assertEquals(system, HoldDelay.Default.space(system))
        assertEquals(listOf(150L, 200L, 300L, 500L), HoldDelay.entries.map { it.millis })
        assertEquals(200L, HoldDelay.VeryShort.space(400))
        assertEquals(266L, HoldDelay.Short.space(400))
        assertEquals(666L, HoldDelay.Long.space(400))
        for (step in HoldDelay.entries) assertEquals(step, HoldDelay.of(step.key))
        for (step in HoldDelay.entries) assertTrue(step.space(400) > step.millis)
    }
    @Test fun aCursorSlideStepsOverWholeCharacters() {
        val moves = ArrayList<Int>()
        val text = "ab\uD83D\uDC4D\uD83C\uDFFDcd"
        val target = object : KeyboardTextTarget {
            override val connected = true
            override fun before(length: Int) = text
            override fun after(length: Int) = ""
            override fun selected() = ""
            override fun capsMode(mask: Int) = 0
            override fun commit(text: String) = true
            override fun deleteBefore(length: Int) = true
            override fun deleteCodePointsBefore(count: Int) = true
            override fun beginBatch() {}
            override fun endBatch() {}
            override fun setSelection(start: Int, end: Int) = moves.add(start)
            override fun performEditorAction(id: Int) = true
            override fun defaultEditorAction() = true
            override fun sendKey(code: Int) {}
        }
        val slide = CursorSlide(target, text.length, text.length, readable = true)
        for (n in listOf(-1, -2, -3, -4, -5, -9, 1)) slide.moveTo(n)
        assertEquals(listOf(7, 6, 2, 1, 0, 8), moves)
    }
    @Test fun aHeldDeleteTakesWordsFasterTheLongerItIsHeld() {
        // Labs › Keyboard › Delete words when held: 500, 400, 320, 256… ms, never under 90 ms.
        val gaps = generateSequence(HeldDeleteWords.FIRST_GAP.toLong()) { HeldDeleteWords.next(it) }.take(12).toList()
        assertEquals(listOf(500L, 400L, 320L, 256L, 205L, 164L, 131L, 105L, 90L, 90L), gaps.take(10))
        assertEquals(90L, gaps.last())
        // Its sliders (#3032): no acceleration keeps the initial delay; the most halves each gap, still never under 90.
        assertEquals(listOf(800L, 800L, 800L), generateSequence(800L) { HeldDeleteWords.next(it, 0) }.take(3).toList())
        assertEquals(listOf(1000L, 500L, 250L, 125L, 90L), generateSequence(1000L) { HeldDeleteWords.next(it, 50) }.take(5).toList())
        assertEquals(50, HeldDeleteWords.clampSpeedup(90)); assertEquals(200, HeldDeleteWords.clampDelay(10))
    }
    @Test fun aDeleteSlideSelectsWholeWordsWithTheirSpaces() {
        assertEquals(listOf(4, 9, 14), DeleteSlide.wordLengths("far away from home").take(3))
        assertEquals(listOf(7, 14), DeleteSlide.wordLengths("Hello, world. ").toList())
        assertEquals(listOf(6), DeleteSlide.wordLengths("don't ").toList())
        val delete = DeleteGesture(start = 140f, step = 95f, cancel = 84f, stillSlop = 21f)
        delete.down(1000f)
        assertEquals(0, delete.move(940f)); assertEquals(true, delete.tap)
        assertEquals(0, delete.move(870f)); assertEquals(false, delete.tap)
        assertEquals(1, delete.move(840f)); assertEquals(2, delete.move(750f)); assertEquals(0, delete.move(900f))
    }
    @Test fun shiftChordsLockAndAutoCapitals() {
        val shift = ShiftState()
        shift.down(0); shift.typed(); shift.typed(); shift.up()
        assertEquals(false, shift.uppercase)                 // a chord: capitals while held, off after
        shift.down(1000); shift.up(); shift.down(1200); shift.up()
        assertEquals(true, shift.locked)                     // two taps within 300 ms
        shift.typed(); assertEquals(true, shift.uppercase)
        shift.down(5000); shift.up(); assertEquals(false, shift.uppercase)
        shift.down(6000); shift.up(); shift.down(6400); shift.up()
        assertEquals(false, shift.locked)                    // 400 ms apart: two single shifts
        shift.auto(true); assertEquals(true, shift.uppercase)
        shift.typed(); assertEquals(false, shift.uppercase)
    }
    @Test fun aClosingQuoteTakesTheSpaceOnlyWhileAQuoteIsOpen() {
        assertEquals(true, SpaceRules.closingQuoteTakesSpace("she said \"see you soon "))
        assertEquals(true, SpaceRules.closingQuoteTakesSpace("she said “see you soon "))
        assertEquals(true, SpaceRules.closingQuoteTakesSpace("\"a\" and “b, "))
        // No quote open: an opening quote keeps its space.
        assertEquals(false, SpaceRules.closingQuoteTakesSpace("she said "))
        assertEquals(false, SpaceRules.closingQuoteTakesSpace("\"hi\" she said "))
        assertEquals(false, SpaceRules.closingQuoteTakesSpace("“hi” she said "))
        // Only this paragraph counts.
        assertEquals(false, SpaceRules.closingQuoteTakesSpace("\"open\nnext line "))
        // Only one space after a word, never right after the quote that opened.
        assertEquals(false, SpaceRules.closingQuoteTakesSpace("\"soon  "))
        assertEquals(false, SpaceRules.closingQuoteTakesSpace("say \" "))
        assertEquals(false, SpaceRules.closingQuoteTakesSpace("\"soon"))
        assertEquals(false, SpaceRules.closingQuoteTakesSpace(" "))
    }
    @Test fun spacesAndMarksFollowGboard() {
        assertEquals(true, SpaceRules.periodFits("Hi "))
        assertEquals(true, SpaceRules.periodFits("at 5 "))
        assertEquals(false, SpaceRules.periodFits("Hi. "))
        assertEquals(false, SpaceRules.periodFits(" "))
        assertEquals(true, SpaceRules.separates(" fox"))
        assertEquals(true, SpaceRules.separates(", fox"))
        assertEquals(false, SpaceRules.separates("\nfox"))
        assertEquals(false, SpaceRules.separates("fox"))
        assertEquals(false, SpaceRules.separates(null))
        // A picked word's space (Gboard adds one in Chrome's address bar too): a clause mark takes it anywhere, and in
        // a URL field so do . / and the other joiners ("github." and "github/", never "github /").
        for (mark in ",.!?;:)") {
            assertEquals("$mark", true, SpaceRules.takesPickedSpace(mark, url = false))
            assertEquals("$mark", true, SpaceRules.takesPickedSpace(mark, url = true))
        }
        assertEquals(false, SpaceRules.takesPickedSpace('/', url = false))
        assertEquals(true, SpaceRules.takesPickedSpace('/', url = true))
        assertEquals(true, SpaceRules.takesPickedSpace('-', url = true))
        assertEquals(false, SpaceRules.takesPickedSpace('(', url = true))
        assertEquals(false, SpaceRules.takesPickedSpace('w', url = true))
        // Labs › Keyboard › Space after punctuation (#3000): a clause mark puts the space back after itself ("here, "),
        // except in a URL field, which keeps joining ("github.").
        for (mark in ",.!?;:)") {
            assertEquals("$mark", true, SpaceRules.movesPickedSpace(mark, url = false))
            assertEquals("$mark", false, SpaceRules.movesPickedSpace(mark, url = true))
        }
        assertEquals(false, SpaceRules.movesPickedSpace('/', url = false))
        assertEquals(false, SpaceRules.movesPickedSpace('-', url = false))
        // Its space never makes a double-space period: a mark, not a letter or digit, is before it.
        assertEquals(false, SpaceRules.periodFits("here, "))
        assertEquals(false, SpaceRules.periodFits("here) "))
    }
    // Batch 3 (Rollover, holds, field kinds). These belong in a KeyboardTouchTest once new test files are agreed.
    @Test fun overlappingKeysTypeInTheOrderTheyWentDown() {
        val typed = StringBuilder()
        val roll = Rollover()
        fun down(key: String) = roll.down(key) { typed.append(key) }
        fun up(key: String) { if (roll.up(key)) typed.append(key) }
        down("a"); down("s"); up("s"); up("a")              // a down, s down, s up, a up
        down("d"); up("d")
        down(" "); down("f"); up(" "); up("f")             // space held, f down: the space first
        roll.down("shift"); down("g"); up("g"); up("shift") // shift acts as it goes down; it types nothing
        down("h"); roll.down("shift"); up("h")              // h held, shift down: h types first
        assertEquals("asd fgh", typed.toString())
    }
    @Test fun keyboardHeightIsGboardsStepsAndNormalUntilChosen() {
        assertEquals(KeyboardHeight.Normal, KeyboardHeight.of(null))
        assertEquals(KeyboardHeight.Normal, KeyboardHeight.of("huge"))
        for (step in KeyboardHeight.entries) assertEquals(step, KeyboardHeight.of(step.key))
        val shares = KeyboardHeight.entries.map { it.share }
        assertEquals(shares.sorted(), shares)
        assertEquals(1f, KeyboardHeight.Normal.share)
        assertEquals(7, KeyboardHeight.entries.size)
        // Inside Gboard's Resize (0.69 to 1.62 of the step); only the keys change, the gap between rows stays.
        assertTrue(shares.first() >= 0.69f && shares.last() <= 1.62f)
        val rows = KeyRows.of(375f, landscape = false)
        for (step in KeyboardHeight.entries) assertEquals(rows.gap, step.of(rows).gap, 0.001f)
        assertEquals(rows, KeyboardHeight.Normal.of(rows))
    }
    @Test fun heldKeysOfferGboardsOptions() {
        assertEquals(listOf("3", "e", "è", "é"), LetterFeedback.holds('e', "en", KeyboardLetters.digit(0, 2)).take(4))
        assertEquals(listOf("1"), LetterFeedback.holds('q', "en", KeyboardLetters.digit(0, 0)))
        assertEquals(listOf("0"), LetterFeedback.holds('p', "en", KeyboardLetters.digit(0, 9)))
        assertEquals(null, KeyboardLetters.digit(0, 10))                 // å, ü: no digit
        assertEquals(null, KeyboardLetters.digit(1, 0))
        assertEquals("¢", LetterFeedback.symbolHolds('$').first())
        assertEquals(",", LetterFeedback.periodHolds[0][LetterFeedback.PERIOD_DEFAULT])
        assertEquals(emptyList<String>(), LetterFeedback.symbolHolds('@'))
    }
    @Test fun heldLettersOfferSymbolsWhenTheLabIsOn() {
        // Off, every key offers exactly what it did: accents alone, and none on a letter without them.
        assertEquals(LetterFeedback.options('a', "en"), LetterFeedback.holds('a', "en", null))
        assertEquals(emptyList<String>(), LetterFeedback.holds('m', "en", null))
        // On, a key without a digit offers its symbol first, then the same accents after it.
        val a = LetterFeedback.holds('a', "en", null, symbolsOnLetters = true)
        assertEquals("@", a.first())
        assertEquals(LetterFeedback.options('a', "en"), a.drop(1))
        assertEquals(listOf("?"), LetterFeedback.holds('m', "en", null, symbolsOnLetters = true))
        assertEquals(LetterFeedback.options('e', "en"), LetterFeedback.holds('e', "en", null, symbolsOnLetters = true))
        // On the top row, with the number row hiding its digit, a letter offers Gboard's symbol first.
        assertEquals(listOf("%"), LetterFeedback.holds('q', "en", null, symbolsOnLetters = true, topRow = true))
        assertEquals(listOf("|") + LetterFeedback.options('e', "en"),
            LetterFeedback.holds('e', "en", null, symbolsOnLetters = true, topRow = true))
        // A capital offers the same symbol, and row 1 keeps its digit first.
        assertEquals("@", LetterFeedback.holds('A', "en", null, symbolsOnLetters = true).first())
        assertEquals("1", LetterFeedback.holds('q', "en", '1', symbolsOnLetters = true).first())
    }
    @Test fun emailAndWebAddressFieldsSwapTheComma() {
        val text = android.text.InputType.TYPE_CLASS_TEXT
        assertEquals("@", FieldKind.of(text or android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS).mark)
        assertEquals("@", FieldKind.of(text or android.text.InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS).mark)
        assertEquals("/", FieldKind.of(text or android.text.InputType.TYPE_TEXT_VARIATION_URI).mark)
        assertEquals(",", FieldKind.of(text or android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES).mark)
        assertEquals(",", FieldKind.of(android.text.InputType.TYPE_CLASS_NUMBER).mark)
    }
    @Test fun deleteTakesAWholeEmoji() {
        assertEquals(4, DeleteSlide.lastCharacter("a\uD83D\uDC4D\uD83C\uDFFD"))                  // 👍🏽
        assertEquals(4, DeleteSlide.lastCharacter("\uD83C\uDDEB\uD83C\uDDF7"))                   // 🇫🇷
        assertEquals(8, DeleteSlide.lastCharacter("\uD83D\uDC68\u200D\uD83D\uDC69\u200D\uD83D\uDC67")) // 👨‍👩‍👧
        assertEquals(7, DeleteSlide.lastCharacter("\uD83D\uDE4B\uD83C\uDFFC\u200D\u2640\uFE0F")) // 🙋🏼‍♀️
        assertEquals(1, DeleteSlide.lastCharacter("ab"))
        assertEquals(0, DeleteSlide.lastCharacter(""))
    }
    @Test fun fieldsGetGboardsPads() {
        assertEquals(Pad.Number, Pad.of(android.text.InputType.TYPE_CLASS_NUMBER))
        assertEquals(Pad.Number, Pad.of(android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL))
        assertEquals(Pad.Pin, Pad.of(android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD))
        assertEquals(Pad.Phone, Pad.of(android.text.InputType.TYPE_CLASS_PHONE))
        assertEquals(Pad.Date, Pad.of(android.text.InputType.TYPE_CLASS_DATETIME or android.text.InputType.TYPE_DATETIME_VARIATION_DATE))
        assertEquals(Pad.Time, Pad.of(android.text.InputType.TYPE_CLASS_DATETIME or android.text.InputType.TYPE_DATETIME_VARIATION_TIME))
        assertEquals(Pad.DateTime, Pad.of(android.text.InputType.TYPE_CLASS_DATETIME))
        assertEquals(null, Pad.of(android.text.InputType.TYPE_CLASS_TEXT))
        // Every pad has four rows that fill their cells without overlapping (the symbol pad's first three
        // leave its operator column's 1.5 cells), and the phone pad's 0 holds a plus.
        for (pad in Pad.entries) {
            val rows = KeyPads.rows(pad)
            assertEquals(4, rows.size)
            for ((i, row) in rows.withIndex()) {
                val first = if (pad == Pad.Symbols && i < 3) 1.5f else if (pad == Pad.Pin) 0.5f else 0f
                var at = first
                for (key in row) { assertEquals(at, key.start, 0.001f); at += key.width }
                assertEquals(if (pad == Pad.Pin) 3.5f else KeyPads.cells(pad), at, 0.001f)
            }
        }
        assertEquals("+", KeyPads.rows(Pad.Phone)[3][1].hold)
        assertEquals(listOf(",", "0", "."), KeyPads.rows(Pad.Number)[3].take(3).map { it.label })
    }

    // Keyboard › Swipe typing: where a swiped word's space goes (Gboard's, and iPhone Hex's where Gboard says nothing).
    @Test fun aSwipedWordGetsASpaceBeforeItUnlessTheTextOpensOne() {
        assertFalse(SwipeText.needsSpace(null))
        assertFalse(SwipeText.needsSpace(""))
        assertTrue(SwipeText.needsSpace("Hello"))
        assertTrue(SwipeText.needsSpace("Hello,"))
        assertTrue(SwipeText.needsSpace("Hi."))
        assertFalse(SwipeText.needsSpace("Hello "))
        assertFalse(SwipeText.needsSpace("Hello\n"))
        for (opening in listOf("(", "[", "“", "¿", "¡", "@", "#", "/")) assertFalse(opening, SwipeText.needsSpace("see $opening"))
        assertFalse(SwipeText.needsSpace("he said \""))
        assertTrue(SwipeText.needsSpace("he said \"yes\""))
    }

    @Test fun aSwipeWhereDeleteTookAWordBackTypesItsNextReading() {
        val retries = SwipeRetries()
        val readings = listOf("there", "they're", "three")
        assertEquals(readings, retries.typing(readings, "Hello world "))
        retries.tookBack("there", "Hello world ")
        assertEquals(listOf("they're", "three", "there"), retries.typing(readings, "Hello world "))
        retries.tookBack("they're", "Hello world")
        assertEquals(listOf("three", "there", "they're"), retries.typing(readings, "Hello world "))
        // Somewhere else, or after any other edit, the words are forgotten.
        assertEquals(readings, retries.typing(readings, "Goodbye "))
        retries.tookBack("there", "Hello world ")
        retries.forget()
        assertEquals(readings, retries.typing(readings, "Hello world "))
    }

    // Labs › Keyboard › Delete swiped words letter by letter: on, delete after a swipe is an ordinary one.
    @Test fun deleteTakesASwipedWordBackOnlyWhereTheSwipeLeftItAndOnlyWithTheLabOff() {
        assertTrue(SwipeText.takesBack("Hello world", "Hello world", "world", letterByLetter = false))
        assertFalse(SwipeText.takesBack("Hello world", "Hello world", "world", letterByLetter = true))
        // The text changed or the cursor moved since the swipe: the word is ordinary text by then.
        assertFalse(SwipeText.takesBack("Hello worl", "Hello world", "world", letterByLetter = false))
        assertFalse(SwipeText.takesBack("Hello world", null, "world", letterByLetter = false))
        assertFalse(SwipeText.takesBack("Hello world!", "Hello world!", "world", letterByLetter = false))
    }


}
