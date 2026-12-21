package com.materialapps.keyboard.typing

import java.util.Locale

/** Letter case for a language: Turkish's own for "tr", else the root locale's. Turkish has two i's, each with its
 * own capital (i and İ, ı and I), where root rules capitalize i as I, lowercase I as i and İ as i plus U+0307. */
internal object LetterCase {
    private val turkishLocale: Locale = Locale.forLanguageTag("tr")

    fun turkish(language: String?) =
        language?.substringBefore('-')?.substringBefore('_')?.lowercase(Locale.ROOT) == "tr"

    /** The locale whole words are cased in. */
    fun locale(language: String?): Locale = if (turkish(language)) turkishLocale else Locale.ROOT

    /** [c]'s capital: Turkish i takes İ (ı already takes I). */
    fun upper(c: Char, language: String?): Char = if (c == 'i' && turkish(language)) 'İ' else c.uppercaseChar()

    /** [c]'s small letter: Turkish I takes ı (İ already takes i). */
    fun lower(c: Char, language: String?): Char = if (c == 'I' && turkish(language)) 'ı' else c.lowercaseChar()

    /** [text] in small letters: Turkish's own i rules for "tr", else the root locale's. */
    fun lower(text: String, language: String?): String =
        if (turkish(language)) buildString(text.length) { for (c in text) append(lower(c, language)) }
        else text.lowercase(Locale.ROOT)

    /** [text] in capitals: Turkish's own İ rule for "tr", else the root locale's. */
    fun upper(text: String, language: String?): String =
        if (turkish(language)) buildString(text.length) { for (c in text) append(upper(c, language)) }
        else text.uppercase(Locale.ROOT)

    /** [text] with its first letter capitalised in [language]'s rules. */
    fun capitalize(text: String, language: String?): String =
        if (turkish(language)) text.replaceFirstChar { upper(it, language).toString() }
        else text.replaceFirstChar { it.uppercase(Locale.ROOT) }
}
