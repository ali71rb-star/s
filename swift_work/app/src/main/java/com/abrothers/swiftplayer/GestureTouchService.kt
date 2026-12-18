package com.abrothers.swiftplayer

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.accessibilityservice.TouchInteractionController
import android.os.Build
import android.view.Display
import android.view.MotionEvent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager

class GestureTouchService : AccessibilityService() {
    companion object {
        @Volatile var wanted = false
        @Volatile var instance: GestureTouchService? = null
        @Volatile var ready = false
        @Volatile var delegated = 0
    }

    private var controller: TouchInteractionController? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        ready = false
        if (Build.VERSION.SDK_INT < 30) {
            ApkTester.note(this, "G", "Gesture", "Own touch service connected but this Android version (below 11) cannot hand touches to the app")
            return
        }
        runCatching {
            val c = getTouchInteractionController(Display.DEFAULT_DISPLAY)
            controller = c
            c.registerCallback(mainExecutor, object : TouchInteractionController.Callback {
                override fun onMotionEvent(event: MotionEvent) {}
                override fun onStateChanged(state: Int) {
                    if (state != TouchInteractionController.STATE_TOUCH_INTERACTING) return
                    runCatching {
                        if (wanted) {
                            delegated++
                            c.requestDelegating()
                        } else if (otherReaderRunning()) c.requestTouchExploration()
                        else c.requestDelegating()
                    }.onFailure { ApkTester.note(this@GestureTouchService, "G", "Gesture", "Own touch could not take over this touch: ${it.javaClass.simpleName} ${it.message}") }
                }
            })
            ready = true
            ApkTester.note(this, "G", "Gesture", "Own touch service connected and ready; it takes the touch only while the player screen is open")
        }.onFailure {
            ApkTester.note(this, "G", "Gesture", "Own touch service connected but the system did not give touch control: ${it.javaClass.simpleName} ${it.message}")
        }
    }

    private fun otherReaderRunning(): Boolean {
        val manager = getSystemService(AccessibilityManager::class.java) ?: return false
        return manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_SPOKEN).any { it.resolveInfo.serviceInfo.packageName != packageName }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        wanted = false; ready = false; instance = null
        return super.onUnbind(intent)
    }
}
