package com.materialapps.keyboard.keyboard

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import com.materialapps.keyboard.R
import com.materialapps.keyboard.ThemeMode
import com.materialapps.keyboard.ThemePreferences
import com.materialapps.keyboard.materialScheme
import com.materialapps.keyboard.resolvesDark
import com.materialkolor.dynamiccolor.DynamicColor
import com.materialkolor.dynamiccolor.MaterialDynamicColors
import kotlin.math.roundToInt

/** Near-black steps mirroring the Black theme's neutral surfaces (Theme.kt `forBlackTheme`). */
private const val BLACK = 0xFF000000.toInt()
private const val BLACK_HIGH = 0xFF171717.toInt()
private const val BLACK_HIGHEST = 0xFF1D1D1D.toInt()

/** Which palette the keyboard's custom Views draw in. [App] follows the app's Material theme (seed colour,
 * Dynamic colour, theme mode and the "theme" preferences' scheme), so the keyboard matches the app's Material You
 * surfaces. [Light], [Dark] and [Black] keep the keyboard's own neutral resources (values/ and values-night/
 * colors.xml) independent of the app's Theme mode: Light uses the day values, Dark the night values, and Black
 * uses the night values on a true-black keyboard and page. The legacy "classic" value falls back to [App]. */
internal enum class KeyboardTheme(val key: String) {
    App("app"),
    Light("light"),
    Dark("dark"),
    Black("black");

    companion object {
        fun of(key: String?): KeyboardTheme = entries.firstOrNull { it.key == key } ?: App
    }
}

/**
 * One resolved keyboard palette: every colour the keyboard's Views draw with, as ARGB ints (possibly with alpha
 * for [emojiPressed]), plus the theme it came from, whether it is the dark scheme ([dark]) and whether the
 * navigation bar needs light icons ([lightBars]).
 *
 * The ten resource-named roles ([page] … [pressed]) mirror `res/values/colors.xml`; the extra key-path roles
 * ([popup], [popupRim], [choice], [choiceInk], [action], [actionPressed], [actionInk]) name the surfaces and
 * states the key views and feedback draw that have no resource of their own in Light/Dark/Black.
 */
internal data class KeyboardPalette(
    val theme: KeyboardTheme,
    val page: Int,
    val sheet: Int,
    val ink: Int,
    val quiet: Int,
    val rule: Int,
    val keyboard: Int,
    val key: Int,
    val modifier: Int,
    val emojiPressed: Int,
    val pressed: Int,
    val popup: Int,
    val popupRim: Int,
    val choice: Int,
    val choiceInk: Int,
    val action: Int,
    val actionPressed: Int,
    val actionInk: Int,
    val dark: Boolean,
    val lightBars: Boolean,
) {
    /**
     * The palette colour for one of the keyboard's `R.color` ids: [R.color.page], [R.color.sheet],
     * [R.color.ink], [R.color.quiet], [R.color.rule], [R.color.keyboard], [R.color.key], [R.color.modifier],
     * [R.color.emoji_pressed] and [R.color.pressed]. Any other id yields 0 (transparent).
     */
    fun color(resId: Int): Int = when (resId) {
        R.color.page -> page
        R.color.sheet -> sheet
        R.color.ink -> ink
        R.color.quiet -> quiet
        R.color.rule -> rule
        R.color.keyboard -> keyboard
        R.color.key -> key
        R.color.modifier -> modifier
        R.color.emoji_pressed -> emojiPressed
        R.color.pressed -> pressed
        else -> 0
    }
}

/** Resolves the keyboard's palette from the app's "theme" preferences and the phone's night mode. */
internal object KeyboardPalettes {
    /** Whether the phone is in night mode right now (the system's uiMode, regardless of the app's theme mode). */
    fun systemDark(context: Context): Boolean =
        (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES

    /** Whether [mode] asks for the dark scheme with this phone's night setting. Black counts as dark. */
    fun isDark(context: Context, mode: ThemeMode): Boolean = mode.resolvesDark(systemDark(context))

    /** Whether [theme] resolves to the dark keyboard palette: App follows the app's Theme mode, Light is always
     * light, and Dark and Black are always dark, whatever the app's Theme mode is. */
    fun isDark(context: Context, theme: KeyboardTheme): Boolean = when (theme) {
        KeyboardTheme.App -> isDark(context, ThemePreferences.themeMode(context))
        KeyboardTheme.Light -> false
        KeyboardTheme.Dark, KeyboardTheme.Black -> true
    }

    /** A copy of this context whose resources resolve the night or day resource folder for [dark] (uiMode night
     * YES/NO), so values/ and values-night/ colours follow the app's theme mode instead of only the system. */
    private fun Context.nightContext(dark: Boolean): Context {
        val config = Configuration(resources.configuration)
        config.uiMode = (config.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
            (if (dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO)
        return createConfigurationContext(config)
    }

    /** The palette the keyboard draws with now, from the app's "theme" preferences. */
    fun resolve(context: Context): KeyboardPalette = resolve(context, ThemePreferences.keyboardTheme(context))

    /** The palette for [theme]: App follows the app's Material theme (seed, Dynamic colour, Theme mode and its
     * Black overlay), while Light, Dark and Black use the keyboard's own neutral resources and ignore the app's
     * Theme mode. */
    fun resolve(context: Context, theme: KeyboardTheme): KeyboardPalette = when (theme) {
        KeyboardTheme.App -> app(context)
        KeyboardTheme.Light, KeyboardTheme.Dark, KeyboardTheme.Black -> neutral(context, theme)
    }

    /** Light/Dark/Black: the keyboard's own neutral resources from values/ (Light) or values-night/ (Dark and
     * Black), independent of the app's Theme mode. [KeyboardPalette.action] is the modifier colour, so enter keys
     * stay special keys and the palette matches the neutral look exactly. Black pins the keyboard and page to true
     * black. */
    private fun neutral(context: Context, theme: KeyboardTheme): KeyboardPalette {
        val dark = isDark(context, theme)
        val black = theme == KeyboardTheme.Black
        val night = context.nightContext(dark)
        fun c(id: Int) = night.getColor(id)
        val sheet = c(R.color.sheet)
        val page = if (black) BLACK else c(R.color.page)
        val ink = c(R.color.ink)
        val rule = c(R.color.rule)
        val key = c(R.color.key)
        val modifier = c(R.color.modifier)
        val pressed = c(R.color.pressed)
        return KeyboardPalette(
            theme = theme,
            page = page,
            sheet = sheet,
            ink = ink,
            quiet = c(R.color.quiet),
            rule = rule,
            keyboard = if (black) BLACK else c(R.color.keyboard),
            key = key,
            modifier = modifier,
            emojiPressed = c(R.color.emoji_pressed),
            pressed = pressed,
            popup = sheet,
            popupRim = rule,
            choice = key,
            choiceInk = page,
            action = modifier,
            actionPressed = pressed,
            actionInk = ink,
            dark = dark,
            lightBars = !dark,
        )
    }

    /**
     * App: a Material You keyboard palette from the app theme's source colour, Dynamic colour and light/dark
     * mode, using the same Material Color Utilities HCT scheme as Compose's `HexTheme` ([materialScheme]):
     * `surfaceContainer` keyboard (light) / `surfaceContainerLowest` (dark), `surfaceContainerLowest` /
     * `surfaceContainerHigh` keys, `surfaceContainerHighest` modifier keys, `onSurface` ink, `onSurfaceVariant`
     * quiet, `outlineVariant` rules and pop-up rims, `secondaryContainer`/`onSecondaryContainer` held-key
     * choices, `primary`/`onPrimary` action keys, and `surfaceContainerHigh` sheets and pop-ups.
     *
     * In Black mode the neutral surfaces are overlaid with the Black theme's true-black steps (keyboard and page
     * #000000, keys and pop-ups #171717, modifiers #1D1D1D) while ink, quiet, rules, choices and action accents
     * stay on the generated dark scheme.
     *
     * This View layer has no Compose, so Dynamic colour on Android 12+ (API 31) is approximated from the
     * phone's system accent (`android.R.color.system_accent1_500`) as the `SchemeTonalSpot` seed; if that
     * resource is unavailable it falls back to the app's seed colour. The platform exposes accent tones, not
     * a Material scheme, so the app's Compose surfaces use the platform's dynamic scheme while the keyboard
     * derives a matching tonal-spot scheme from the same accent family.
     */
    private fun app(context: Context): KeyboardPalette {
        val mode = ThemePreferences.themeMode(context)
        val dark = isDark(context, mode)
        val black = mode == ThemeMode.BLACK
        val seed = if (ThemePreferences.dynamicColor(context) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            dynamicSeed(context)
        } else ThemePreferences.seedColor(context)
        val scheme = materialScheme(seed, dark)
        val colors = MaterialDynamicColors()
        fun role(color: DynamicColor): Int = color.getArgb(scheme)
        val surface = if (black) BLACK else role(colors.surface())
        val onSurface = role(colors.onSurface())
        val key = when {
            black -> BLACK_HIGH
            dark -> role(colors.surfaceContainerHigh())
            else -> role(colors.surfaceContainerLowest())
        }
        val modifier = if (black) BLACK_HIGHEST else role(colors.surfaceContainerHighest())
        val sheet = if (black) BLACK_HIGH else role(colors.surfaceContainerHigh())
        val primary = role(colors.primary())
        return KeyboardPalette(
            theme = KeyboardTheme.App,
            page = surface,
            sheet = sheet,
            ink = onSurface,
            quiet = role(colors.onSurfaceVariant()),
            rule = role(colors.outlineVariant()),
            keyboard = when {
                black -> BLACK
                dark -> role(colors.surfaceContainerLowest())
                else -> role(colors.surfaceContainer())
            },
            key = key,
            modifier = modifier,
            emojiPressed = onSurface.withAlpha(if (dark) 0x40 else 0x33),
            pressed = blend(key, onSurface, 0.16f),
            popup = sheet,
            popupRim = role(colors.outlineVariant()),
            choice = role(colors.secondaryContainer()),
            choiceInk = role(colors.onSecondaryContainer()),
            action = primary,
            actionPressed = blend(primary, if (dark) Color.WHITE else Color.BLACK, 0.12f),
            actionInk = role(colors.onPrimary()),
            dark = dark,
            lightBars = !dark,
        )
    }

    /** The phone's system accent as the Dynamic colour seed (API 31+), or the app's seed if it is missing. */
    @Suppress("NewApi")
    private fun dynamicSeed(context: Context): Int = try {
        context.getColor(android.R.color.system_accent1_500)
    } catch (_: RuntimeException) {
        ThemePreferences.seedColor(context)
    }
}

/** [over] drawn over [base] at [alpha] (0..1), per ARGB channel; opaque inputs give an opaque result. */
internal fun blend(base: Int, over: Int, alpha: Float): Int {
    val a = alpha.coerceIn(0f, 1f)
    fun channel(shift: Int): Int {
        val b = (base shr shift) and 0xFF
        val o = (over shr shift) and 0xFF
        return (b + (o - b) * a).roundToInt().coerceIn(0, 255)
    }
    return Color.argb(channel(24), channel(16), channel(8), channel(0))
}

/** The same colour with [alpha] (0..255) as its alpha channel. */
private fun Int.withAlpha(alpha: Int): Int = (this and 0x00FFFFFF) or (alpha shl 24)
