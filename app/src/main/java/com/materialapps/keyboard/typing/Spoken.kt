package com.materialapps.keyboard.typing

import android.app.LocaleManager
import android.content.Context
import android.content.res.Resources
import android.os.Build
import java.util.Locale

/** A keyboard layout's language: its keys, accents and typing model. A layout can have keys
 * without a typing model of its own yet ([hasModel] false): Русский's ЙЦУКЕН, Magyar's QWERTZ, Svenska's
 * QWERTY and Türkçe's Q type their letters as tapped. العربية is Labs › Keyboard › Arabic layout ([labs], off): its keys type as tapped too,
 * as iPhone Hex's Arabic does. */
internal enum class Spoken(val code: String, val label: String, val hasModel: Boolean = true, val labs: Boolean = false) {
    English("en", "English"), Spanish("es", "Español"), German("de", "Deutsch"), Norwegian("no", "Norsk"),
    French("fr", "Français"), Italian("it", "Italiano"), Portuguese("pt", "Português"),
    Russian("ru", "Русский", hasModel = false), Hungarian("hu", "Magyar", hasModel = false),
    Swedish("sv", "Svenska", hasModel = false), Turkish("tr", "Türkçe", hasModel = false),
    // Apple's Arabic keyboard's rows and holds, as iPhone Hex draws them (iOS KeyboardLanguage.swift, #2433):
    // Arabic writes without capitals, so shift types the same letters, and its digits are Eastern Arabic.
    Arabic("ar", "العربية", hasModel = false, labs = true);

    // The typing model uses BCP 47 "nb" for Norwegian.
    val layoutCode get() = if (this == Norwegian) "nb" else code
    companion object {
        fun matching(code: String?): Spoken? = when (code) {
            "no", "nb", "nn" -> Norwegian
            else -> entries.firstOrNull { it.code == code }
        }
        /** The layouts Keyboard › Keyboard layout offers: the Arabic one only while Labs › Keyboard › Arabic
         * layout is on, so the lab off hides it exactly as a shipped build does. */
        fun available(arabicLayout: Boolean = false): List<Spoken> =
            entries.filter { !it.labs || (it == Arabic && arabicLayout) }
        /** The automatic layout: the phone's first language with a layout of its own that is usable
         * ([available], e.g. its language pack is installed), else English. Layout-only languages
         * (no model) are always available; callers with no install state keep the old behaviour. */
        fun automatic(system: List<String>, arabicLayout: Boolean = false,
                       available: (Spoken) -> Boolean = { true }): Spoken =
            system.firstNotNullOfOrNull { code ->
                matching(code)?.takeIf { l -> (!l.labs || (l == Arabic && arabicLayout)) && available(l) }
            } ?: English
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
