package com.abrothers.swiftplayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerGestureLogicTest {
    @Test fun allFourDirectionsAreRecognizedRegardlessOfSwipeDuration() {
        val threshold = 64f
        assertEquals(PlayerGestureDirection.RIGHT, PlayerGestureLogic.direction(100f, 8f, threshold))
        assertEquals(PlayerGestureDirection.LEFT, PlayerGestureLogic.direction(-100f, 8f, threshold))
        assertEquals(PlayerGestureDirection.UP, PlayerGestureLogic.direction(8f, -100f, threshold))
        assertEquals(PlayerGestureDirection.DOWN, PlayerGestureLogic.direction(8f, 100f, threshold))
        assertNull(PlayerGestureLogic.direction(20f, 10f, threshold))
    }

    @Test fun aSlowOrdinarySwipeIsNotMistakenForAnAdjustmentDrag() {
        assertTrue(PlayerGestureLogic.shouldTreatAsDirectionalSwipe(
            distancePx = 90f, swipeThresholdPx = 64f,
            doubleTapCandidate = false, heldMs = 900L, holdThresholdMs = 350L
        ))
        assertFalse(PlayerGestureLogic.shouldStartDoubleTapAdjustment(
            oneFingerScreenReaderMode = true, doubleTapCandidate = false,
            heldMs = 900L, distancePx = 90f, holdThresholdMs = 350L,
            movementThresholdPx = 24f
        ))
    }

    @Test fun movementBeforeStationaryHoldCancelsAdjustmentAndKeepsSwipeAvailable() {
        assertTrue(PlayerGestureLogic.shouldCancelDoubleTapHoldForMovement(
            doubleTapCandidate = true, heldMs = 180L, distancePx = 20f,
            holdThresholdMs = 350L, stationarySlopPx = 16f
        ))
        assertFalse(PlayerGestureLogic.shouldCancelDoubleTapHoldForMovement(
            doubleTapCandidate = true, heldMs = 360L, distancePx = 20f,
            holdThresholdMs = 350L, stationarySlopPx = 16f
        ))
        assertFalse(PlayerGestureLogic.shouldCancelDoubleTapHoldForMovement(
            doubleTapCandidate = false, heldMs = 180L, distancePx = 20f,
            holdThresholdMs = 350L, stationarySlopPx = 16f
        ))
    }

    @Test fun onlySecondTapHeldBeforeDraggingEntersAdjustmentMode() {
        assertTrue(PlayerGestureLogic.shouldStartDoubleTapAdjustment(
            oneFingerScreenReaderMode = true, doubleTapCandidate = true,
            heldMs = 360L, distancePx = 28f, holdThresholdMs = 350L,
            movementThresholdPx = 24f
        ))
        assertFalse(PlayerGestureLogic.shouldStartDoubleTapAdjustment(
            oneFingerScreenReaderMode = true, doubleTapCandidate = true,
            heldMs = 200L, distancePx = 90f, holdThresholdMs = 350L,
            movementThresholdPx = 24f
        ))
        assertFalse(PlayerGestureLogic.shouldStartDoubleTapAdjustment(
            oneFingerScreenReaderMode = false, doubleTapCandidate = true,
            heldMs = 500L, distancePx = 90f, holdThresholdMs = 350L,
            movementThresholdPx = 24f
        ))
    }

    @Test fun doubleTapCandidateMustBeNearPreviousTapAndWithinTimeWindow() {
        assertTrue(PlayerGestureLogic.isDoubleTapCandidate(1000L, 1250L, 10f, 10f, 14f, 13f, 450L, 72f))
        assertFalse(PlayerGestureLogic.isDoubleTapCandidate(1000L, 1500L, 10f, 10f, 14f, 13f, 450L, 72f))
        assertFalse(PlayerGestureLogic.isDoubleTapCandidate(1000L, 1250L, 10f, 10f, 200f, 200f, 450L, 72f))
    }

    @Test fun horizontalAdjustmentChangesSpeedAndVerticalAdjustmentChangesVolume() {
        assertEquals(PlayerAdjustmentAxis.SPEED, PlayerGestureLogic.adjustmentAxis(80f, 10f))
        assertEquals(PlayerAdjustmentAxis.SPEED, PlayerGestureLogic.adjustmentAxis(-80f, 10f))
        assertEquals(PlayerAdjustmentAxis.VOLUME, PlayerGestureLogic.adjustmentAxis(10f, -80f))
        assertEquals(PlayerAdjustmentAxis.VOLUME, PlayerGestureLogic.adjustmentAxis(10f, 80f))
    }
    @Test fun horizontalSpeedTrackingAndVerticalVolumeTrackingUseRequestedDirections() {
        val presets = 13
        assertTrue(PlayerGestureLogic.speedPresetIndex(6, 96f, 48f, presets) > 6)
        assertTrue(PlayerGestureLogic.speedPresetIndex(6, -96f, 48f, presets) < 6)
        assertEquals(10, PlayerGestureLogic.volumeForDrag(8, -56f, 28f, 15))
        assertEquals(6, PlayerGestureLogic.volumeForDrag(8, 56f, 28f, 15))
        assertEquals(0, PlayerGestureLogic.volumeForDrag(1, 500f, 28f, 15))
        assertEquals(15, PlayerGestureLogic.volumeForDrag(14, -500f, 28f, 15))
    }

    @Test fun focusRestorationIsLimitedToBrowseFileAndFolderRows() {
        assertTrue(PlayerGestureLogic.isBrowseRowFocusTarget("browse", "row:/storage/emulated/0/Music"))
        assertFalse(PlayerGestureLogic.isBrowseRowFocusTarget("browse", "Sort By: A-Z"))
        assertFalse(PlayerGestureLogic.isBrowseRowFocusTarget("settings", "row:/storage/emulated/0/Music"))
        assertFalse(PlayerGestureLogic.isBrowseRowFocusTarget("home", "Scan"))
    }

    @Test fun accessibilityLongClickArmsContinuousAdjustmentOnlyAfterMovement() {
        assertFalse(PlayerGestureLogic.shouldStartAccessibilityLongHoldDrag(
            longClickArmed = false, distancePx = 80f, movementThresholdPx = 24f
        ))
        assertFalse(PlayerGestureLogic.shouldStartAccessibilityLongHoldDrag(
            longClickArmed = true, distancePx = 12f, movementThresholdPx = 24f
        ))
        assertTrue(PlayerGestureLogic.shouldStartAccessibilityLongHoldDrag(
            longClickArmed = true, distancePx = 25f, movementThresholdPx = 24f
        ))
    }

    @Test fun aBrowseRowMayReceiveRestoredFocusButSettingsNeverDoes() {
        assertTrue(PlayerGestureLogic.isBrowseRowFocusTarget("browse", "row:content://media/item/7"))
        assertFalse(PlayerGestureLogic.isBrowseRowFocusTarget("settings", "row:content://media/item/7"))
        assertFalse(PlayerGestureLogic.isBrowseRowFocusTarget("audioSettings", "row:content://media/item/7"))
    }

    @Test fun settingsTitlesDoNotBecomeAccessibilityFocusTargets() {
        assertTrue(PlayerGestureLogic.shouldHideScreenHeadingFromAccessibility("settings"))
        assertTrue(PlayerGestureLogic.shouldHideScreenHeadingFromAccessibility("audioSettings"))
        assertFalse(PlayerGestureLogic.shouldHideScreenHeadingFromAccessibility("browse"))
        assertFalse(PlayerGestureLogic.shouldHideScreenHeadingFromAccessibility("player"))
    }

}
