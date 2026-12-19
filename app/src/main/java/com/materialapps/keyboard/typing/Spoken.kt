package com.materialapps.keyboard.typing

import android.app.LocaleManager
import android.content.Context
import android.content.res.Resources
import android.os.Build
import java.util.Locale

/** A keyboard layout's language: its keys, accents and typing model. A layout can have keys
 * without a typing model of its own yet ([hasModel] false): Magyar's QWERTZ and Svenska's QWERTY
 * type their letters as tapped. The rest, including العربية, Русский and Türkçe, read their
 * language pack's model when installed. */
internal enum class Spoken(val code: String, val label: String, val hasModel: Boolean = true) {
    English("en", "English"), Spanish("es", "Español"), German("de", "Deutsch"), Norwegian("no", "Norsk"),
    French("fr", "Français"), Italian("it", "Italiano"), Portuguese("pt", "Português"),
    Russian("ru", "Русский"), Hungarian("hu", "Magyar", hasModel = false),
    Swedish("sv", "Svenska", hasModel = false), Turkish("tr", "Türkçe"),
    // Apple's Arabic keyboard's rows and holds, as iPhone Hex draws them (iOS KeyboardLanguage.swift, #2433):
    // Arabic writes without capitals, so shift types the same letters, and its digits are Eastern Arabic.
    Arabic("ar", "العربية"), Indonesian("id", "Bahasa Indonesia"), Dutch("nl", "Nederlands"),
    Polish("pl", "Polski"), Vietnamese("vi", "Tiếng Việt"),
    // Devanagari, Bengali and Urdu scripts write without capitals; like العربية and Русский, shift types the
    // same letters, and the remaining alphabet forms are held on the keys (LetterFeedback).
    Hindi("hi", "हिन्दी"), Bengali("bn", "বাংলা"), Urdu("ur", "اردو");

    // The typing model uses BCP 47 "nb" for Norwegian.
    val layoutCode get() = if (this == Norwegian) "nb" else code
    companion object {
        fun matching(code: String?): Spoken? = when (code) {
            "no", "nb", "nn" -> Norwegian
            // Android/Java reports Indonesian's language as the legacy "in" code.
            "in" -> Indonesian
            else -> entries.firstOrNull { it.code == code }
        }
        /** The layouts Keyboard › Keyboard layout offers. */
        fun available(): List<Spoken> = entries
        /** The automatic layout: the phone's first language with a layout of its own that is usable
         * ([available], e.g. its language pack is installed), else English. Layout-only languages
         * (no model) are always available; callers with no install state keep the old behaviour. */
        fun automatic(system: List<String>, available: (Spoken) -> Boolean = { true }): Spoken =
            system.firstNotNullOfOrNull { code -> matching(code)?.takeIf(available) } ?: English
    }
}

/** The phone's languages, in the person's order: Android's system list, never the app language. From Android 13
 * an app language is folded into the process's configuration, Resources.getSystem()'s included, so only
 * LocaleManager still has the system's own list. */
internal fun systemLocales(context: Context): List<Locale> {
    val locales = (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
        context.getSystemService(LocaleManager::class.java)?.systemLocales else null) ?: Resources.getSystem().configuration.locales
    return (0 until locales.size()).map { locales[it] }
}

/** The layout whose typing model the keyboard reads: the one pinned in Keyboard › Keyboard layout, else the
 * automatic layout's own. Null for a layout with no model of its own yet, whose letters type as tapped. */
internal fun typingLayout(pinned: Spoken?): Spoken? = pinned?.takeIf { it.hasModel }

/** The language a swipe can't be read in, named in the strip's note: the layout's own when it has no typing model
 * yet. Null where swipes read a model. */
internal fun swipeUnreadableIn(pinned: Spoken?): String? =
    if (pinned != null && !pinned.hasModel) pinned.label else null
