package com.abrothers.swiftplayer

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.accessibilityservice.TouchInteractionController
import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.view.Display
import android.view.MotionEvent
import android.view.accessibility.AccessibilityEvent

class GestureTouchService : AccessibilityService() {
    companion object {
        @Volatile var wanted = false
        @Volatile var instance: GestureTouchService? = null
        @Volatile var ready = false
        @Volatile var everConnected = false
        @Volatile var lastUnbind = 0L

        fun ensure() {
            val s = instance ?: return
            if (wanted && !ready) s.setActive(true)
        }

        fun apply(on: Boolean) {
            wanted = on
            instance?.setActive(on)
        }

        fun diagnose(context: Context): String {
            val enabledList = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
            val switchedOn = enabledList.contains("GestureTouchService")
            val power = context.getSystemService(PowerManager::class.java)
            val unrestricted = power?.isIgnoringBatteryOptimizations(context.packageName) == true
            val reasons = mutableListOf<String>()
            if (Build.VERSION.SDK_INT < 30) reasons.add("Android is below 11, which cannot hand touches to an app")
            if (!switchedOn) reasons.add("the service is switched off in Accessibility settings (installing a new APK switches it off, so turn Swift Player Own Touch on again)")
            else if (instance == null) reasons.add("the service is switched on but Android is not running it: ${if (everConnected) "it was stopped after it had connected, usually by battery saving or the phone's app cleaner or a crash" else "it has not started since the app opened, usually a battery restriction or the phone's autostart block"}")
            if (!unrestricted) reasons.add("battery optimization is on for Swift Player (Settings > Apps > Swift Player > Battery > No restrictions)")
            val maker = Build.MANUFACTURER.lowercase()
            if (maker.contains("xiaomi") || maker.contains("redmi") || maker.contains("poco")) reasons.add("Xiaomi phones also need Autostart on and Battery saver set to No restrictions for Swift Player")
            if (maker.contains("vivo") || maker.contains("oppo") || maker.contains("realme") || maker.contains("oneplus")) reasons.add("this phone brand can stop accessibility services in the background; allow Swift Player to run in the background and auto start")
            if (maker.contains("huawei") || maker.contains("honor")) reasons.add("Huawei or Honor phones need Swift Player set to manage battery manually with all three switches on")
            if (maker.contains("samsung")) reasons.add("Samsung phones can put apps to sleep; remove Swift Player from Sleeping apps in Battery settings")
            return "service on in settings=$switchedOn, running=${instance != null}, ready=$ready, battery unrestricted=$unrestricted, phone=${Build.MANUFACTURER} ${Build.MODEL}. Possible reasons: ${reasons.joinToString("; ").ifEmpty { "none found" }}"
        }
    }

    private var controller: TouchInteractionController? = null
    private var callback: TouchInteractionController.Callback? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        everConnected = true
        ready = false
        ApkTester.note(this, "G", "Gesture", "Own touch service connected")
        if (Build.VERSION.SDK_INT >= 30 && wanted) setActive(true)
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

    override fun onInterrupt() {}

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        lastUnbind = System.currentTimeMillis()
        ApkTester.note(this, "G", "Gesture", "Own touch service was stopped by Android")
        callback = null
        wanted = false; ready = false; instance = null
        return super.onUnbind(intent)
    }
}
