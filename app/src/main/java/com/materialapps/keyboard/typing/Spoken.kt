package com.materialapps.keyboard.typing

import android.app.LocaleManager
import android.content.Context
import android.content.res.Resources
import android.os.Build
import java.util.Locale

/** A keyboard layout's language: its keys, accents and typing model. Every language offered has a Hex
 * HXTM v3 model: English's is bundled in the APK, the others are downloadable packs. */
internal enum class Spoken(val code: String, val label: String, val hasModel: Boolean = true) {
    English("en", "English"), Spanish("es", "Español"), German("de", "Deutsch"), Norwegian("no", "Norsk"),
    French("fr", "Français"), Italian("it", "Italiano"), Portuguese("pt", "Português"),
    Polish("pl", "Polski");

    // The typing model uses BCP 47 "nb" for Norwegian.
    val layoutCode get() = if (this == Norwegian) "nb" else code
    companion object {
        fun matching(code: String?): Spoken? = when (code) {
            "no", "nb", "nn" -> Norwegian
            else -> entries.firstOrNull { it.code == code }
        }
        /** The layouts the keyboard offers: every one has an HXTM model (English bundled, the rest as packs). */
        fun available(): List<Spoken> = entries
        /** The automatic layout: the phone's first language with a layout of its own that is usable
         * ([available], e.g. its language pack is installed), else English. Callers with no install state
         * keep the old behaviour. */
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
 * automatic layout's own. */
internal fun typingLayout(pinned: Spoken?): Spoken? = pinned?.takeIf { it.hasModel }

/** The language a swipe can't be read in, named in the strip's note: null for every offered language, since each
 * has a typing model (kept for layouts without a model of their own). */
internal fun swipeUnreadableIn(pinned: Spoken?): String? =
    if (pinned != null && !pinned.hasModel) pinned.label else null
