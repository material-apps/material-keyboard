package com.materialapps.keyboard.keyboard

import android.content.res.Configuration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** One-handed mode's pure geometry and policy: 20% extra on the blank side (portrait, not compact), side swap,
 * and leaving the mode automatically when rotating to landscape. */
class OneHandedTest {
    @Test fun extraIsTwentyPercentOnlyInPortraitAndOutsideCompact() {
        assertEquals(216, oneHandedExtra(1080, oneHanded = true, portrait = true, compact = false))
        assertEquals(72, oneHandedExtra(360, oneHanded = true, portrait = true, compact = false))
        assertEquals(0, oneHandedExtra(1080, oneHanded = false, portrait = true, compact = false))
        assertEquals(0, oneHandedExtra(1080, oneHanded = true, portrait = false, compact = false))
        assertEquals(0, oneHandedExtra(1080, oneHanded = true, portrait = true, compact = true))
    }

    @Test fun blankSideTakesTheExtraWidth() {
        assertEquals(216 to 0, oneHandedInsets(216, leftAnchored = false))
        assertEquals(0 to 216, oneHandedInsets(216, leftAnchored = true))
        assertEquals(0 to 0, oneHandedInsets(0, leftAnchored = false))
    }

    @Test fun rotatingToLandscapeLeavesOneHandedMode() {
        assertTrue(leavesOneHanded(Configuration.ORIENTATION_LANDSCAPE))
        assertFalse(leavesOneHanded(Configuration.ORIENTATION_PORTRAIT))
        assertFalse(leavesOneHanded(Configuration.ORIENTATION_UNDEFINED))
    }

    @Test fun sideButtonsOnlyMoveAwayFromTheCurrentAnchor() {
        // Right-anchored (default): moving left is available, moving right (already there) is disabled.
        assertTrue(oneHandedCanMove(leftAnchored = false, moveLeft = true))
        assertFalse(oneHandedCanMove(leftAnchored = false, moveLeft = false))
        // Left-anchored: moving right is available, moving left is disabled.
        assertFalse(oneHandedCanMove(leftAnchored = true, moveLeft = true))
        assertTrue(oneHandedCanMove(leftAnchored = true, moveLeft = false))
    }
}
