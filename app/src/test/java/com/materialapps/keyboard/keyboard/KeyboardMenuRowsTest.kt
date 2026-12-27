package com.materialapps.keyboard.keyboard

import com.materialapps.keyboard.typing.ActionOrder
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Hex menu's structure: the Action Bar's tools toggled in place, reorder on its own page, the announced
 * language rows, no root navigation rows for Keyboard languages or Clipboard and no dead Typing feedback page. */
class KeyboardMenuRowsTest {
    private val source = File("src/main/java/com/materialapps/keyboard/keyboard/KeyboardMenu.kt").readText()
    private val view = File("src/main/java/com/materialapps/keyboard/keyboard/KeyboardView.kt").readText()
    private val strip = File("src/main/java/com/materialapps/keyboard/keyboard/StripView.kt").readText()
    private val actionBar = File("src/main/java/com/materialapps/keyboard/keyboard/ActionBarView.kt").readText()
    private val strings = File("src/main/res/values/strings_keyboard.xml").readText()

    @Test fun theRootPageHasNoLanguageOrClipboardRows() {
        assertFalse(source.contains("languagesPage(direct = false)"))
        assertFalse(source.contains("clipboardPage(direct = false)"))
        assertFalse(source.contains("R.string.settings_keyboard_languages) {"))
        assertFalse(source.contains("navRow(R.drawable.ic_keyboard"))
        assertFalse(source.contains("navRow(R.drawable.ic_clipboard"))
        // Both pages stay reachable directly from the keyboard: held space and the Clipboard tool.
        assertTrue(view.contains("menu.languagesPage(direct = true)"))
        assertTrue(view.contains("menu.clipboardPage(direct = true)"))
        assertTrue(source.contains("fun languagesPage(direct: Boolean)"))
        assertTrue(source.contains("fun clipboardPage(direct: Boolean)"))
        assertTrue(source.contains("Page.Languages, Page.Clipboard -> if (direct) close(true) else tools()"))
    }

    @Test fun theMenuHidesTheInlineBarWhileChoosingAndRestoresItAfter() {
        val openMenu = view.substringAfter("fun openMenu()").substringBefore("fun openClipboard")
        assertTrue(openMenu.contains("restoreActionBar()"))
        assertFalse(openMenu.contains("setExpanded(false"))
        // Choosing keeps the Action Bar hidden in both placements so the page title shows; closing restores the stored state.
        val restore = view.substringAfter("private fun restoreActionBar()").substringBefore("override fun onDetachedFromWindow")
        assertTrue(restore.contains("ime.feedback.actionBarOpen && !compact && !strip.choosing"))
        // Emoji still hides the bar for its panel; the menu no longer collapses it via setExpanded.
        val openEmoji = view.substringAfter("fun openEmoji()").substringBefore("val searchingEmoji")
        assertTrue(openEmoji.contains("strip.setExpanded(false, persist = false)"))
    }

    @Test fun theMenuTitleIsAlwaysLeftAlignedWhileChoosingAndOnlyChoosingShowsTheCloseX() {
        val placeTitle = strip.substringAfter("private fun placeTitle()").substringBefore("fun showCopy")
        assertTrue(placeTitle.contains("idleRow.gravity = Gravity.CENTER_VERTICAL or Gravity.START"))
        assertFalse(placeTitle.contains("Gravity.END"))
        val chevron = view.substringAfter("private fun updateChevron(").substringBefore("fun refreshChevron")
        assertTrue(chevron.contains("val close = strip.choosing"))
        assertFalse(chevron.contains("strip.barOpen"))
        assertTrue(chevron.contains("R.string.keyboard_close"))
    }

    @Test fun theActionBarHasItsOwnRowAboveTheStripInRowMode() {
        assertTrue(view.contains("private val actionBarRow = FrameLayout(context)"))
        assertTrue(view.contains("barInRow = ime.feedback.actionBarMode == ActionBarMode.Row"))
        assertTrue(view.contains("attachActionBar(barInRow)"))
        assertTrue(view.contains("panel.addView(actionBarRow"))
        assertTrue(view.contains("actionBar.setRowMode(row)"))
        assertTrue(view.contains("if (barInRow) actionBarRow.visibility = VISIBLE"))
        assertTrue(view.contains("if (show && barInRow && from <= 0f)"))
        assertTrue(actionBar.contains("fun setRowMode(inRow: Boolean)"))
        assertTrue(actionBar.contains("override fun dispatchDraw(canvas: Canvas)"))
    }

    @Test fun thereIsNoDoneLabelWhileChoosingAndOnlyTheChevronSideIsReserved() {
        assertFalse(strings.contains("name=\"keyboard_menu_done\""))
        assertFalse(source.contains("keyboard_menu_done"))
        assertFalse(strip.contains("keyboard_menu_done"))
        assertTrue(strip.contains("menuTitle.visibility = if (compact) GONE else VISIBLE"))
        assertTrue(strip.contains("if (choosing) pageTitle else"))
        assertTrue(Regex("if \\(choosing\\) \\{\\s+menuTitle\\.text = text").containsMatchIn(strip))
        assertTrue(strip.contains("useUnbounded(500)"))
        assertTrue(strip.contains("if (choosing) host.backInMenu()"))
        // No mic placeholder remains in the strip; the chevron's width is reserved on its own side only.
        assertFalse(strip.contains("micKey"))
        assertFalse(strip.contains("keyboard_mic_coming_soon"))
        assertTrue(strip.contains("marginStart = side + (if (left) reserve else 0)"))
        assertTrue(strip.contains("marginEnd = side + (if (left) 0 else reserve)"))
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
