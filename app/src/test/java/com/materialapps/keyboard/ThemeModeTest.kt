package com.materialapps.keyboard

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Theme mode parse/round-trip, dark resolution (including Black), and the source wiring for Black mode,
 * the window background, the palette and the emoji picker following the app theme mode. */
class ThemeModeTest {
    @Test fun themeModeKeysParseAndFallBackToSystem() {
        assertEquals(ThemeMode.SYSTEM, ThemeMode.of("system"))
        assertEquals(ThemeMode.LIGHT, ThemeMode.of("light"))
        assertEquals(ThemeMode.DARK, ThemeMode.of("dark"))
        assertEquals(ThemeMode.BLACK, ThemeMode.of("black"))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.of(null))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.of(""))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.of("unknown"))
    }

    @Test fun themeModeKeysRoundTrip() {
        for (mode in ThemeMode.entries) assertEquals(mode, ThemeMode.of(mode.key))
        assertEquals("system", ThemeMode.SYSTEM.key)
        assertEquals("light", ThemeMode.LIGHT.key)
        assertEquals("dark", ThemeMode.DARK.key)
        assertEquals("black", ThemeMode.BLACK.key)
    }

    @Test fun blackResolvesDarkInLightAndDarkSystems() {
        assertFalse(ThemeMode.LIGHT.resolvesDark(systemDark = true))
        assertFalse(ThemeMode.SYSTEM.resolvesDark(systemDark = false))
        assertTrue(ThemeMode.SYSTEM.resolvesDark(systemDark = true))
        assertTrue(ThemeMode.DARK.resolvesDark(systemDark = false))
        assertTrue(ThemeMode.BLACK.resolvesDark(systemDark = false))
        assertTrue(ThemeMode.BLACK.resolvesDark(systemDark = true))
    }

    @Test fun themePreferencesParseAndPersistBlack() {
        val theme = File("src/main/java/com/materialapps/keyboard/Theme.kt").readText()
        assertTrue(theme.contains("BLACK(\"black\")"))
        assertTrue(theme.contains("ThemeMode.of(prefs(context).getString(KEY_THEME, null))"))
        assertTrue(theme.contains("putString(KEY_THEME, mode.key)"))
        assertTrue(theme.contains("private fun ColorScheme.forBlackTheme()"))
        assertTrue(theme.contains("val black = state.mode == ThemeMode.BLACK"))
        assertTrue(theme.contains("Color(0xFF000000)"))
        assertTrue(theme.contains("surfaceContainerHigh = Color(0xFF171717)"))
        assertTrue(theme.contains("surfaceContainerHighest = Color(0xFF1D1D1D)"))
        // Window background follows the resolved scheme, not only the system-night XML colours.
        assertTrue(theme.contains("a.window.setBackgroundDrawable(ColorDrawable(colorScheme.surfaceContainerLow.toArgb()))"))
        assertTrue(theme.contains("fun applyInitialWindowTheme(activity: ComponentActivity)"))
    }

    @Test fun settingsOfferBlackThemeMode() {
        val settings = File("src/main/java/com/materialapps/keyboard/HexSettings.kt").readText()
        assertTrue(settings.contains("ChoiceOption(ThemeMode.BLACK, stringResource(R.string.theme_black))"))
        assertTrue(settings.contains("ThemeMode.BLACK -> R.string.theme_black"))
        val strings = File("src/main/res/values/strings.xml").readText()
        assertTrue(strings.contains("<string name=\"theme_black\">Black</string>"))
    }

    @Test fun keyboardPalettesFollowThemeModeAndBlack() {
        val palette = File("src/main/java/com/materialapps/keyboard/keyboard/KeyboardPalette.kt").readText()
        assertTrue(palette.contains("fun isDark(context: Context, mode: ThemeMode): Boolean = mode.resolvesDark(systemDark(context))"))
        assertTrue(palette.contains("private fun Context.nightContext(dark: Boolean): Context"))
        assertTrue(palette.contains("createConfigurationContext(config)"))
        assertTrue(palette.contains("val mode = ThemePreferences.themeMode(context)"))
        assertTrue(palette.contains("private const val BLACK = 0xFF000000.toInt()"))
        assertTrue(palette.contains("private const val BLACK_HIGH = 0xFF171717.toInt()"))
        assertTrue(palette.contains("private const val BLACK_HIGHEST = 0xFF1D1D1D.toInt()"))
        assertTrue(palette.contains("lightBars = !dark"))
        // Neutral Light/Dark/Black resolve colours through the night/day configuration context, not context.getColor directly.
        assertTrue(palette.contains("val night = context.nightContext(dark)"))
        assertTrue(palette.contains("fun c(id: Int) = night.getColor(id)"))
        // Keyboard themes independent of the app theme: Light is always light; Dark/Black are always dark.
        assertTrue(palette.contains("fun isDark(context: Context, theme: KeyboardTheme): Boolean"))
        assertTrue(palette.contains("KeyboardTheme.Light -> false"))
        assertTrue(palette.contains("KeyboardTheme.Dark, KeyboardTheme.Black -> true"))
        assertTrue(palette.contains("private fun neutral(context: Context, theme: KeyboardTheme): KeyboardPalette"))
        assertTrue(palette.contains("KeyboardTheme.Light, KeyboardTheme.Dark, KeyboardTheme.Black -> neutral(context, theme)"))
    }

    @Test fun emojiPickerFollowsPaletteDarkAndWindowThemeIsAppliedAtLaunch() {
        val keyPlane = File("src/main/java/com/materialapps/keyboard/keyboard/KeyPlaneView.kt").readText()
        assertTrue(keyPlane.contains("private fun emojiContext(): Context"))
        assertTrue(keyPlane.contains("context.createConfigurationContext(config)"))
        assertTrue(keyPlane.contains("ContextThemeWrapper(context.createConfigurationContext(config), R.style.HexEmoji)"))
        assertTrue(keyPlane.contains("if (host.palette.dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO"))
        assertTrue(keyPlane.contains("p.setBackgroundColor(host.palette.keyboard)"))
        val main = File("src/main/java/com/materialapps/keyboard/MainActivity.kt").readText()
        assertTrue(main.contains("applyInitialWindowTheme(this)"))
        val words = File("src/main/java/com/materialapps/keyboard/words/WordsActivity.kt").readText()
        assertTrue(words.contains("applyInitialWindowTheme(this)"))
        val settings = File("src/main/java/com/materialapps/keyboard/HexSettings.kt").readText()
        assertTrue(settings.contains("R.string.theme_black"))
    }
}
