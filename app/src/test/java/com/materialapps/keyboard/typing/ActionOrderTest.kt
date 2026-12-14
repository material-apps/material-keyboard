package com.materialapps.keyboard.typing

import org.junit.Assert.assertEquals
import org.junit.Test

/** ActionOrder.parse: the stored Action Bar order read back (pure Kotlin, no Android). */
class ActionOrderTest {
    @Test fun nullOrBlankIsTheCanonicalOrder() {
        assertEquals(ActionOrder.canonical, ActionOrder.parse(null))
        assertEquals(ActionOrder.canonical, ActionOrder.parse(""))
        assertEquals(ActionOrder.canonical, ActionOrder.parse("   "))
    }

    @Test fun aCustomOrderIsPreserved() {
        assertEquals(
            listOf("settings", "undo", "redo", "selectAll", "copy", "paste", "clipboard", "oneHanded"),
            ActionOrder.parse("settings,undo,redo,selectAll,copy,paste,clipboard,oneHanded"))
    }

    @Test fun unknownIdsAreFiltered() {
        assertEquals(ActionOrder.canonical, ActionOrder.parse("bogus,undo,redo,selectAll,copy,paste,clipboard,oneHanded,settings,menu"))
        assertEquals(ActionOrder.canonical, ActionOrder.parse(",,"))
    }

    @Test fun duplicatesKeepTheirFirstOccurrence() {
        assertEquals(
            listOf("paste", "undo", "redo", "selectAll", "copy", "clipboard", "oneHanded", "settings"),
            ActionOrder.parse("paste,undo,paste,redo,selectAll,copy,clipboard,oneHanded,settings"))
    }

    @Test fun missingIdsAreAppendedInCanonicalOrder() {
        assertEquals(
            listOf("settings", "undo", "redo", "selectAll", "copy", "paste", "clipboard", "oneHanded"),
            ActionOrder.parse("settings"))
        assertEquals(ActionOrder.canonical, ActionOrder.parse("undo,redo"))
    }

    @Test fun whitespaceAroundIdsIsTrimmed() {
        assertEquals(
            listOf("copy", "undo", "redo", "selectAll", "paste", "clipboard", "oneHanded", "settings"),
            ActionOrder.parse(" copy , undo "))
    }
}
