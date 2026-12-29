package com.materialapps.keyboard.keyboard

import com.materialapps.keyboard.R
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The keyboard palette's pure pieces: the theme preference parse, the ARGB blend used for pressed/action tones,
 * and the R.color id mapping the neutral and App views share. */
class KeyboardPaletteTest {
    private val sample = KeyboardPalette(
        theme = KeyboardTheme.Light,
        page = 0x11,
        sheet = 0x22,
        ink = 0x33,
        quiet = 0x44,
        rule = 0x55,
        keyboard = 0x66,
        key = 0x77,
        modifier = 0x88,
        emojiPressed = 0x99,
        pressed = 0xAA,
        popup = 0xBB,
        popupRim = 0xCC,
        choice = 0xDD,
        choiceInk = 0xEE,
        action = 0x101,
        actionPressed = 0x102,
        actionInk = 0x103,
        dark = false,
        lightBars = true,
    )

    @Test fun keyboardThemeParsesItsKeysAndFallsBackToApp() {
        assertEquals(KeyboardTheme.App, KeyboardTheme.of("app"))
        assertEquals(KeyboardTheme.Light, KeyboardTheme.of("light"))
        assertEquals(KeyboardTheme.Dark, KeyboardTheme.of("dark"))
        assertEquals(KeyboardTheme.Black, KeyboardTheme.of("black"))
        // Legacy "classic" and unknown values fall back to Match app theme.
        assertEquals(KeyboardTheme.App, KeyboardTheme.of("classic"))
        assertEquals(KeyboardTheme.App, KeyboardTheme.of(null))
        assertEquals(KeyboardTheme.App, KeyboardTheme.of(""))
        assertEquals(KeyboardTheme.App, KeyboardTheme.of("unknown"))
    }

    @Test fun keyboardThemeKeysAreStable() {
        assertEquals("app", KeyboardTheme.App.key)
        assertEquals("light", KeyboardTheme.Light.key)
        assertEquals("dark", KeyboardTheme.Dark.key)
        assertEquals("black", KeyboardTheme.Black.key)
    }

    @Test fun colorMapsEveryPaletteResourceId() {
        assertEquals(0x11, sample.color(R.color.page))
        assertEquals(0x22, sample.color(R.color.sheet))
        assertEquals(0x33, sample.color(R.color.ink))
        assertEquals(0x44, sample.color(R.color.quiet))
        assertEquals(0x55, sample.color(R.color.rule))
        assertEquals(0x66, sample.color(R.color.keyboard))
        assertEquals(0x77, sample.color(R.color.key))
        assertEquals(0x88, sample.color(R.color.modifier))
        assertEquals(0x99, sample.color(R.color.emoji_pressed))
        assertEquals(0xAA, sample.color(R.color.pressed))
    }

    @Test fun colorFallsBackToTransparentForOtherIds() {
        assertEquals(0, sample.color(R.color.ic_launcher_background))
    }

    @Test fun blendMixesPerChannel() {
        assertEquals(0xFF404040.toInt(), blend(0xFF000000.toInt(), 0xFF808080.toInt(), 0.5f))
        assertEquals(0xFF336699.toInt(), blend(0xFF336699.toInt(), 0xFFFFFFFF.toInt(), 0f))
        assertEquals(0xFFFFFFFF.toInt(), blend(0xFF336699.toInt(), 0xFFFFFFFF.toInt(), 1f))
        // Alpha is clamped to 0..1.
        assertEquals(0xFF336699.toInt(), blend(0xFF336699.toInt(), 0xFFFFFFFF.toInt(), -1f))
        assertEquals(0xFFFFFFFF.toInt(), blend(0xFF336699.toInt(), 0xFFFFFFFF.toInt(), 2f))
        assertEquals(0xFF808080.toInt(), blend(0xFFFFFFFF.toInt(), 0xFF000000.toInt(), 0.5f))
    }

    @Test fun keyboardChromeViewsReadColorsThroughThePalette() {
        val views = listOf("StripView.kt", "ActionBarView.kt", "KeyboardMenu.kt", "ClipboardPage.kt",
            "LetterFeedback.kt", "EmojiSearchPanel.kt", "EmojiFavouritesRow.kt", "HexKeyboard.kt")
        val direct = Regex("\\bgetColor\\s*\\(\\s*(?:android\\.)?R\\.color\\.")
        for (name in views) {
            val source = File("src/main/java/com/materialapps/keyboard/keyboard/$name").readText()
            assertFalse("$name still resolves a palette colour directly", direct.containsMatchIn(source))
            assertTrue("$name should read colours via KeyboardPalette", source.contains("palette"))
        }
        val palette = File("src/main/java/com/materialapps/keyboard/keyboard/KeyboardPalette.kt").readText()
        assertTrue(palette.contains("fun color(resId: Int): Int"))
    }

    @Test fun themeSettingsOfferAndPersistKeyboardTheme() {
        val settings = File("src/main/java/com/materialapps/keyboard/HexSettings.kt").readText()
        assertTrue(settings.contains("ThemePreferences.keyboardTheme(context)"))
        assertTrue(settings.contains("ThemePreferences.setKeyboardTheme(context, it)"))
        assertTrue(settings.contains("sheet = \"keyboardTheme\""))
        for (key in listOf(
            "settings_keyboard_theme",
            "settings_keyboard_theme_app",
            "settings_keyboard_theme_light",
            "settings_keyboard_theme_dark",
            "settings_keyboard_theme_black",
        )) {
            assertTrue("HexSettings should use R.string.$key", settings.contains("R.string.$key"))
        }
        val strings = File("src/main/res/values/strings.xml").readText()
        assertTrue(strings.contains("<string name=\"settings_keyboard_theme\">Keyboard theme</string>"))
        assertTrue(strings.contains("<string name=\"settings_keyboard_theme_app\">Match app theme</string>"))
        assertTrue(strings.contains("<string name=\"settings_keyboard_theme_light\">Light</string>"))
        assertTrue(strings.contains("<string name=\"settings_keyboard_theme_dark\">Dark</string>"))
        assertTrue(strings.contains("<string name=\"settings_keyboard_theme_black\">Black</string>"))
        assertFalse(strings.contains("settings_keyboard_theme_classic"))
        assertFalse(settings.contains("settings_keyboard_theme_classic"))
        assertTrue(settings.contains("KeyboardTheme.App"))
        assertTrue(settings.contains("KeyboardTheme.Light"))
        assertTrue(settings.contains("KeyboardTheme.Dark"))
        assertTrue(settings.contains("KeyboardTheme.Black"))
        assertFalse(settings.contains("KeyboardTheme.Classic"))
    }
}
