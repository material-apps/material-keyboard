package com.materialapps.keyboard.keyboard

import com.materialapps.keyboard.typing.ActionOrder
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Hex menu's structure: root navigation rows for the language chooser and Clipboard, the Action Bar's
 * tools toggled in place, reorder on its own page, the announced language rows and no dead Typing feedback page. */
class KeyboardMenuRowsTest {
    private val source = File("src/main/java/com/materialapps/keyboard/keyboard/KeyboardMenu.kt").readText()
    private val view = File("src/main/java/com/materialapps/keyboard/keyboard/KeyboardView.kt").readText()
    private val strings = File("src/main/res/values/strings_keyboard.xml").readText()

    @Test fun theRootPageOpensTheLanguageChooserAndReturnsToTheRoot() {
        assertTrue(source.contains("languagesPage(direct = false)"))
        assertTrue(view.contains("menu.languagesPage(direct = true)"))
    }

    @Test fun theRootPageOpensTheClipboardAsASubpage() {
        assertTrue(source.contains("clipboardPage(direct = false)"))
        assertTrue(view.contains("menu.clipboardPage(direct = true)"))
    }

    @Test fun theRepeatedHeaderAndDeadTypingFeedbackPageAreGone() {
        assertFalse(source.contains("headerRow"))
        assertFalse(source.contains("Feedback"))
        assertFalse(strings.contains("name=\"keyboard_menu_feedback\""))
        assertFalse(strings.contains("name=\"keyboard_menu_popups\""))
        assertFalse(strings.contains("name=\"keyboard_menu_haptics\""))
    }

    @Test fun theToolsAreToggledInTheRootAndReorderedOnTheirOwnPage() {
        assertTrue(strings.contains("name=\"keyboard_menu_section_action_bar\""))
        assertTrue(strings.contains("name=\"keyboard_tools_reorder\""))
        assertTrue(source.contains("R.string.keyboard_menu_section_action_bar"))
        assertTrue(source.contains("R.string.keyboard_tools_reorder"))
        assertTrue(source.contains("setTool(id, !toolOn(id))"))
        assertTrue(source.contains("movedTool(f.actionOrder, index, -1)"))
        assertTrue(source.contains("movedTool(f.actionOrder, index, 1)"))
        assertTrue(source.contains("show(Page.Reorder)"))
    }

    @Test fun theLanguagesRowsAnnounceTheSelectedLanguage() {
        assertTrue(source.contains("isSelected = checked"))
        assertTrue(source.contains("R.string.keyboard_selected"))
    }

    @Test fun movingAToolSwapsItWithItsNeighbourAndKeepsTheInputOrder() {
        val order = ActionOrder.canonical
        assertEquals(listOf("redo", "undo", "selectAll", "copy", "paste", "clipboard", "oneHanded", "settings"),
            movedTool(order, 0, 1))
        assertEquals(listOf("undo", "selectAll", "redo", "copy", "paste", "clipboard", "oneHanded", "settings"),
            movedTool(order, 2, -1))
        assertEquals(listOf("undo", "redo", "selectAll", "copy", "paste", "clipboard", "settings", "oneHanded"),
            movedTool(order, 7, -1))
        assertEquals(ActionOrder.canonical, order)
    }

    @Test fun movingAToolPastEitherEndDoesNothing() {
        assertNull(movedTool(ActionOrder.canonical, 0, -1))
        assertNull(movedTool(ActionOrder.canonical, ActionOrder.canonical.lastIndex, 1))
        assertNull(movedTool(ActionOrder.canonical, -1, 1))
        assertNull(movedTool(ActionOrder.canonical, 8, -1))
    }
}
