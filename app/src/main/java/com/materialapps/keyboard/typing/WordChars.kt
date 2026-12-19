package com.materialapps.keyboard.typing

/** The characters that make up a word when typing, tokenizing text before the cursor, predicting,
 * correcting and deleting words: letters and the combining marks that attach to them (Devanagari,
 * Bengali and Urdu vowel signs, nukta, halant, anusvara and other spacing, non-spacing and
 * enclosing marks). Digits and apostrophes stay separate: callers that already treated digits as
 * word characters use [isWordCharOrDigit], and apostrophe handling remains at each call site. */
internal object WordChars {
    private fun isMark(type: Int) =
        type == Character.NON_SPACING_MARK.toInt() ||
            type == Character.COMBINING_SPACING_MARK.toInt() ||
            type == Character.ENCLOSING_MARK.toInt()

    /** Whether [c] is a letter or a combining mark that belongs to a word. */
    fun isWordChar(c: Char): Boolean = c.isLetter() || isMark(Character.getType(c))

    /** [isWordChar] for a Unicode code point, where text is scanned by code point. */
    fun isWordChar(codePoint: Int): Boolean = Character.isLetter(codePoint) || isMark(Character.getType(codePoint))

    /** [isWordChar] or a digit, for call sites that previously used isLetterOrDigit. */
    fun isWordCharOrDigit(c: Char): Boolean = isWordChar(c) || c.isDigit()

    /** [isWordCharOrDigit] for a Unicode code point, where text is scanned by code point. */
    fun isWordCharOrDigit(codePoint: Int): Boolean = isWordChar(codePoint) || Character.isDigit(codePoint)
}
