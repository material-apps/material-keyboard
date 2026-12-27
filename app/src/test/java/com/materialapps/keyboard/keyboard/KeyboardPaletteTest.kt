package com.materialapps.keyboard.keyboard

import com.materialapps.keyboard.R
import org.junit.Assert.assertEquals
import org.junit.Test

/** The keyboard palette's pure pieces: the theme preference parse, the ARGB blend used for pressed/action tones,
 * and the R.color id mapping Classic and App views share. */
class KeyboardPaletteTest {
    private val sample = KeyboardPalette(
        theme = KeyboardTheme.Classic,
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
        assertEquals(KeyboardTheme.Classic, KeyboardTheme.of("classic"))
        assertEquals(KeyboardTheme.App, KeyboardTheme.of(null))
        assertEquals(KeyboardTheme.App, KeyboardTheme.of(""))
        assertEquals(KeyboardTheme.App, KeyboardTheme.of("unknown"))
    }

    @Test fun keyboardThemeKeysAreStable() {
        assertEquals("app", KeyboardTheme.App.key)
        assertEquals("classic", KeyboardTheme.Classic.key)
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
}
