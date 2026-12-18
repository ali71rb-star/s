package com.abrothers.swiftplayer

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.accessibilityservice.TouchInteractionController
import android.os.Build
import android.view.Display
import android.view.MotionEvent
import android.view.accessibility.AccessibilityEvent

class GestureTouchService : AccessibilityService() {
    companion object {
        @Volatile var wanted = false
        @Volatile var instance: GestureTouchService? = null
        @Volatile var ready = false

        fun ensure() {
            val s = instance ?: return
            if (wanted && !ready) s.setActive(true)
        }

        fun apply(on: Boolean) {
            wanted = on
            instance?.setActive(on)
        }
    }

    private var controller: TouchInteractionController? = null
    private var callback: TouchInteractionController.Callback? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        ready = false
        if (Build.VERSION.SDK_INT < 30) {
            ApkTester.note(this, "G", "Gesture", "Own touch service connected but this Android version (below 11) cannot hand touches to the app")
            return
        }
        ApkTester.note(this, "G", "Gesture", "Own touch service connected; it asks the system for touch control only while the player screen is open")
        if (wanted) setActive(true)
    }

    private fun touchFlag(on: Boolean) {
        runCatching {
            val info = serviceInfo ?: return
            info.flags = if (on) info.flags or AccessibilityServiceInfo.FLAG_REQUEST_TOUCH_EXPLORATION_MODE
                else info.flags and AccessibilityServiceInfo.FLAG_REQUEST_TOUCH_EXPLORATION_MODE.inv()
            serviceInfo = info
        }
    }

    fun setActive(on: Boolean) {
        if (Build.VERSION.SDK_INT < 30) return
        if (on && callback == null) {
            touchFlag(true)
            val c = runCatching { getTouchInteractionController(Display.DEFAULT_DISPLAY) }.getOrElse {
                ApkTester.note(this, "G", "Gesture", "Own touch: the system did not give touch control yet, will retry: ${it.javaClass.simpleName} ${it.message}")
                return
            }
            controller = c
            val cb = object : TouchInteractionController.Callback {
                override fun onMotionEvent(event: MotionEvent) {}
                override fun onStateChanged(state: Int) {
                    if (state != TouchInteractionController.STATE_TOUCH_INTERACTING) return
                    if (!wanted) { setActive(false); return }
                    runCatching { c.requestDelegating() }
                        .onFailure { ApkTester.note(this@GestureTouchService, "G", "Gesture", "Own touch could not take this touch: ${it.javaClass.simpleName} ${it.message}") }
                }
            }
            callback = cb
            runCatching { c.registerCallback(mainExecutor, cb); ready = true }
                .onFailure { callback = null; ready = false; ApkTester.note(this, "G", "Gesture", "Own touch could not start: ${it.javaClass.simpleName} ${it.message}") }
        } else if (!on && callback != null) {
            runCatching { controller?.unregisterCallback(callback!!) }
            callback = null
            ready = false
            touchFlag(false)
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (wanted && !ready) setActive(true)
    }

    override fun onInterrupt() { setActive(false) }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        setActive(false)
        wanted = false; ready = false; instance = null
        return super.onUnbind(intent)
    }
}
