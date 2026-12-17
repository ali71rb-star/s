package com.abrothers.swiftplayer

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.graphics.Rect
import android.graphics.Region
import android.os.Build
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager

/**
 * Temporarily lets the Swift Player player window receive raw one-finger touch
 * input while a touch-exploration screen reader is enabled. The reader itself
 * remains enabled; only its touch-exploration path is bypassed in the player
 * window. Dialogs, calls, and other apps restore normal screen-reader touch.
 */
class PlayerTouchAccessibilityService : AccessibilityService() {
    private var foregroundIsPlayer = false
    private var hasPassthrough = false

    override fun onServiceConnected() {
        super.onServiceConnected()
        activeService = this
        foregroundIsPlayer = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_WINDOW_FOCUSED, false)
        refreshPassthrough()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        foregroundIsPlayer = event.packageName?.toString() == packageName
        refreshPassthrough()
    }

    override fun onInterrupt() {
        // An accessibility feedback interruption is not a screen change.
        // Keep the region only if the same guarded player conditions still hold.
        refreshPassthrough()
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        clearPassthrough()
        if (activeService === this) activeService = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        clearPassthrough()
        if (activeService === this) activeService = null
        super.onDestroy()
    }

    private fun refreshPassthrough() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            clearPassthrough()
            return
        }

        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val eligible = prefs.getBoolean(KEY_AUTO_BYPASS, false) &&
            prefs.getBoolean(KEY_PLAYER_ELIGIBLE, false) &&
            foregroundIsPlayer
        val manager = getSystemService(AccessibilityManager::class.java)
        val touchExplorationOn = manager?.isTouchExplorationEnabled == true
        val anotherServiceOwnsTouchExploration = manager
            ?.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            ?.any { enabledInfo ->
                val otherPackage = runCatching { enabledInfo.resolveInfo?.serviceInfo?.packageName }.getOrNull()
                otherPackage != null && otherPackage != packageName &&
                    enabledInfo.flags and AccessibilityServiceInfo.FLAG_REQUEST_TOUCH_EXPLORATION_MODE != 0
            } == true

        if (!eligible || !touchExplorationOn || !anotherServiceOwnsTouchExploration) {
            clearPassthrough()
            return
        }

        val rect = Rect(
            prefs.getInt(KEY_LEFT, 0),
            prefs.getInt(KEY_TOP, 0),
            prefs.getInt(KEY_RIGHT, 0),
            prefs.getInt(KEY_BOTTOM, 0)
        )
        if (rect.isEmpty) {
            clearPassthrough()
            return
        }

        try {
            requestTouchExploration(true)
            val displayId = display?.displayId ?: Display.DEFAULT_DISPLAY
            setTouchExplorationPassthroughRegion(displayId, Region(rect))
            hasPassthrough = true
        } catch (_: Throwable) {
            clearPassthrough()
        }
    }

    private fun requestTouchExploration(enabled: Boolean) {
        val info = serviceInfo ?: return
        val flag = AccessibilityServiceInfo.FLAG_REQUEST_TOUCH_EXPLORATION_MODE
        val newFlags = if (enabled) info.flags or flag else info.flags and flag.inv()
        if (newFlags != info.flags) {
            info.flags = newFlags
            setServiceInfo(info)
        }
    }

    private fun clearPassthrough() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (hasPassthrough) {
                runCatching {
                    val displayId = display?.displayId ?: Display.DEFAULT_DISPLAY
                    setTouchExplorationPassthroughRegion(displayId, Region())
                }
            }
            hasPassthrough = false
            runCatching { requestTouchExploration(false) }
        }
    }

    companion object {
        private const val PREFS_NAME = "smart_player"
        private const val KEY_AUTO_BYPASS = "autoTouchBypass"
        private const val KEY_PLAYER_ELIGIBLE = "touchBypassEligible"
        private const val KEY_WINDOW_FOCUSED = "touchBypassWindowFocused"
        private const val KEY_LEFT = "touchBypassLeft"
        private const val KEY_TOP = "touchBypassTop"
        private const val KEY_RIGHT = "touchBypassRight"
        private const val KEY_BOTTOM = "touchBypassBottom"

        @Volatile
        private var activeService: PlayerTouchAccessibilityService? = null

        /** Called by MainActivity after screen, focus, or preference changes. */
        fun refreshFromActivity(hasWindowFocus: Boolean) {
            val service = activeService ?: return
            service.foregroundIsPlayer = hasWindowFocus
            service.refreshPassthrough()
        }
    }
}
