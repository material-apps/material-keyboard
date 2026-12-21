package com.materialapps.keyboard.keyboard

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** Accessibility and reachability rows the Hex menu gained: the Tools page's Keyboard languages row (so long-press
 * space is not the only route to the chooser) and the languages page's announced checked state. */
class KeyboardMenuRowsTest {
    private val source = File("src/main/java/com/materialapps/keyboard/keyboard/KeyboardMenu.kt").readText()

    @Test fun theToolsPageOpensTheLanguageChooser() {
        assertTrue(source.contains("row(s(R.string.settings_keyboard_languages), \"\") { languagesPage() }"))
    }

    @Test fun theLanguagesRowsAnnounceTheSelectedLanguage() {
        assertTrue(source.contains("isSelected = checked"))
        assertTrue(source.contains("R.string.keyboard_selected"))
    }
}
