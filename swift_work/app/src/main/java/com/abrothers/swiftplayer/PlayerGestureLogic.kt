package com.abrothers.swiftplayer

import kotlin.math.abs
import kotlin.math.hypot

internal enum class PlayerGestureDirection { RIGHT, LEFT, UP, DOWN }
internal enum class PlayerAdjustmentAxis { SPEED, VOLUME }

/** Pure gesture rules shared by the player and its regression tests. */
internal object PlayerGestureLogic {
    const val SWIPE_THRESHOLD_DP = 64
    const val ADJUSTMENT_THRESHOLD_DP = 24
    const val DOUBLE_TAP_WINDOW_MS = 450L
    const val DOUBLE_TAP_HOLD_MS = 350L
    const val TAP_MAX_DURATION_MS = 350L
    const val DOUBLE_TAP_DISTANCE_DP = 72
    const val NON_READER_ADJUST_HOLD_MS = 400L
    const val DOUBLE_TAP_STATIONARY_SLOP_DP = 16

    fun direction(dx: Float, dy: Float, thresholdPx: Float): PlayerGestureDirection? {
        if (maxOf(abs(dx), abs(dy)) < thresholdPx) return null
        return if (abs(dx) > abs(dy)) {
            if (dx > 0f) PlayerGestureDirection.RIGHT else PlayerGestureDirection.LEFT
        } else {
            if (dy < 0f) PlayerGestureDirection.UP else PlayerGestureDirection.DOWN
        }
    }

    fun adjustmentAxis(dx: Float, dy: Float): PlayerAdjustmentAxis =
        if (abs(dx) > abs(dy)) PlayerAdjustmentAxis.SPEED else PlayerAdjustmentAxis.VOLUME

    fun isDoubleTapCandidate(
        previousTapUpTime: Long,
        currentDownTime: Long,
        previousTapX: Float,
        previousTapY: Float,
        currentDownX: Float,
        currentDownY: Float,
        maxGapMs: Long,
        maxDistancePx: Float
    ): Boolean {
        val gap = currentDownTime - previousTapUpTime
        return previousTapUpTime > 0L && gap in 0..maxGapMs &&
            hypot(currentDownX - previousTapX, currentDownY - previousTapY) <= maxDistancePx
    }

    /** A normal swipe that begins before the second-tap hold period must cancel adjustment arming. */
    fun shouldCancelDoubleTapHoldForMovement(
        doubleTapCandidate: Boolean,
        heldMs: Long,
        distancePx: Float,
        holdThresholdMs: Long,
        stationarySlopPx: Float
    ): Boolean = doubleTapCandidate && heldMs < holdThresholdMs && distancePx >= stationarySlopPx

    fun shouldStartDoubleTapAdjustment(
        oneFingerScreenReaderMode: Boolean,
        doubleTapCandidate: Boolean,
        heldMs: Long,
        distancePx: Float,
        holdThresholdMs: Long,
        movementThresholdPx: Float
    ): Boolean = oneFingerScreenReaderMode && doubleTapCandidate &&
        heldMs >= holdThresholdMs && distancePx >= movementThresholdPx

    fun shouldTreatAsDirectionalSwipe(
        distancePx: Float,
        swipeThresholdPx: Float,
        doubleTapCandidate: Boolean,
        heldMs: Long,
        holdThresholdMs: Long
    ): Boolean = distancePx >= swipeThresholdPx &&
        (!doubleTapCandidate || heldMs < holdThresholdMs)
}
