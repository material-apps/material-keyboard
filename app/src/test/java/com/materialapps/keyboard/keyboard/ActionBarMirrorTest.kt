package com.materialapps.keyboard.keyboard

import org.junit.Assert.assertEquals
import org.junit.Test

/** Action Bar mirroring: side-aware chevron rotation and reversed tool order (pure Kotlin, no Android). */
class ActionBarMirrorTest {
    @Test fun leftChevronOpensFromRightToUp() {
        assertEquals(0f, chevronRotation(left = true, fraction = 0f), 0f)
        assertEquals(-45f, chevronRotation(left = true, fraction = 0.5f), 0f)
        assertEquals(-90f, chevronRotation(left = true, fraction = 1f), 0f)
    }

    @Test fun rightChevronOpensFromLeftToUp() {
        assertEquals(180f, chevronRotation(left = false, fraction = 0f), 0f)
        assertEquals(225f, chevronRotation(left = false, fraction = 0.5f), 0f)
        assertEquals(270f, chevronRotation(left = false, fraction = 1f), 0f)
    }

    @Test fun chevronRotationClampsFractionAndInterpolatesTheShortWay() {
        assertEquals(0f, chevronRotation(left = true, fraction = -1f), 0f)
        assertEquals(-90f, chevronRotation(left = true, fraction = 2f), 0f)
        assertEquals(180f, chevronRotation(left = false, fraction = -1f), 0f)
        assertEquals(270f, chevronRotation(left = false, fraction = 2f), 0f)
        for (left in listOf(true, false)) {
            val quarter = chevronRotation(left, 0.25f)
            val threeQuarters = chevronRotation(left, 0.75f)
            assertEquals(22.5f, kotlin.math.abs(quarter - chevronRotation(left, 0f)), 0f)
            assertEquals(22.5f, kotlin.math.abs(threeQuarters - chevronRotation(left, 1f)), 0f)
        }
    }

    @Test fun leftBarKeepsStoredOrderThenMenu() {
        val stored = listOf("undo", "redo", "copy", "settings")
        assertEquals(listOf("undo", "redo", "copy", "settings", "menu"), actionBarToolOrder(stored, left = true))
    }

    @Test fun rightBarReversesTheWholeRowSoFirstStoredToolMeetsTheChevron() {
        val stored = listOf("undo", "redo", "copy", "settings")
        assertEquals(listOf("menu", "settings", "copy", "redo", "undo"), actionBarToolOrder(stored, left = false))
        val mirrored = actionBarToolOrder(stored, left = false)
        assertEquals("undo", mirrored.last())
        assertEquals("menu", mirrored.first())
    }

    @Test fun singleStoredToolStillSitsByTheRightChevron() {
        assertEquals(listOf("menu", "copy"), actionBarToolOrder(listOf("copy"), left = false))
    }
}
