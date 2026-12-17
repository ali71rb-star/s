package com.abrothers.swiftplayer

import android.content.Context
import android.os.Build
import android.os.SystemClock
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ApkTester {
    private val lock = Any()
    private const val RECORD = "apk-tester-record.txt"
    private const val MAX_BYTES = 200_000L
    @Volatile private var lastFeature = ""
    @Volatile private var lastAt = 0L
    // Tester consent may be enabled before playback, but diagnostic capture must not
    // restart merely because the player screen was opened after a Clear operation.
    @Volatile private var playbackCaptureActive = false
    @Volatile private var playbackStartReason = ""
    data class Item(val time: String, val kind: String, val feature: String, val text: String)

    private fun stamp() = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
    private fun flat(value: String) = value.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ').trim()
    private fun recordFile(context: Context) = File(context.filesDir, RECORD)

    private fun append(context: Context, kind: String, feature: String, text: String) {
        runCatching { synchronized(lock) {
            val file = recordFile(context)
            file.appendText("${stamp()}\t$kind\t${flat(feature)}\t${flat(text)}\n")
            if (file.length() > MAX_BYTES) file.writeText(file.readLines().takeLast(1500).joinToString("\n", postfix = "\n"))
        } }
    }

    /** Starts capture only on an explicit user Play/start action, never on screen entry. */
    fun expectPlaybackStart(context: Context, reason: String) {
        if (!AppLog.enabled(context) || playbackCaptureActive) return
        synchronized(lock) {
            if (!AppLog.enabled(context) || playbackCaptureActive) return
            playbackCaptureActive = true
            playbackStartReason = flat(reason)
            append(context, "G", "Playback session", "PLAYBACK_CAPTURE_STARTED | explicit user Play/start action; trigger=$playbackStartReason")
            lastFeature = "Play: $playbackStartReason"
            lastAt = SystemClock.elapsedRealtime()
            append(context, "U", lastFeature, "")
        }
    }

    fun stopCapture() {
        playbackCaptureActive = false
        playbackStartReason = ""
        lastFeature = ""
        lastAt = 0L
    }

    fun used(context: Context, feature: String) {
        if (feature.isBlank() || !AppLog.enabled(context) || !playbackCaptureActive) return
        lastFeature = feature; lastAt = SystemClock.elapsedRealtime()
        append(context, "U", feature, "")
    }

    /** Capture gesture traces only after the user has actually started media playback. */
    fun gesture(context: Context, stage: String, details: String) {
        if (!AppLog.enabled(context) || !playbackCaptureActive) return
        append(context, "G", "Player gesture", "$stage | $details")
    }

    fun problem(context: Context, area: String, error: Throwable) {
        if (!AppLog.enabled(context) || !playbackCaptureActive) return
        val recent = lastFeature.isNotEmpty() && SystemClock.elapsedRealtime() - lastAt < 30_000
        val feature = if (area.startsWith("Uncaught")) "App stopped suddenly" else if (recent) lastFeature else friendlyArea(area)
        append(context, "P", feature, explain(area, error))
    }
    fun clear(context: Context) {
        synchronized(lock) { recordFile(context).delete() }
        stopCapture()
    }
    fun hasRecords(context: Context) = synchronized(lock) { recordFile(context).let { it.isFile && it.length() > 0 } }

    private fun friendlyArea(area: String) = when {
        area.startsWith("Delete") -> "Delete"
        area.startsWith("Rename") -> "Rename"
        area.startsWith("Playback") -> "Playing a file"
        area.startsWith("Startup") -> "Opening the app"
        else -> "Using the app"
    }

    fun explain(area: String, error: Throwable): String {
        val message = error.message.orEmpty()
        val plain = when {
            area.startsWith("Uncaught") -> "The app stopped working suddenly. Please tell the developer what you were doing just before this happened."
            error is DuplicateNameException -> "A file with this name is already in this folder. Please choose a different name."
            error is SecurityException && message.contains("read-only", true) -> "This file can only be read. It can be changed only in the app that gave it to Swift Player."
            error is SecurityException || message.contains("permission", true) || message.contains("All Files Access", true) ->
                "Android did not allow this action. Open Permission Manager in Settings and allow access, or change the file in the app that owns it."
            error is java.io.FileNotFoundException -> "The file could not be found. It may have been moved or deleted, or the memory card or USB drive was removed."
            error is java.net.UnknownHostException || error is java.net.SocketTimeoutException || error is java.net.ConnectException || message.contains("HTTP") ->
                "The internet did not work. Please check your internet connection and try again."
            error is OutOfMemoryError -> "The phone ran out of memory. Close other apps and try again."
            message.contains("space", true) || message.contains("ENOSPC") -> "There is not enough free space on the phone, memory card or USB drive."
            message.contains("Playback", true) || message.contains("decoder", true) || message.contains("codec", true) ->
                "This file could not be played. The file may be damaged, or this phone may not support its format."
            message.contains("Rename failed", true) -> "The file could not be renamed. Please check the permission and try again."
            error is java.io.IOException -> "The phone could not read or write the file. Check that the storage is connected and has free space."
            else -> "Something went wrong while using this feature. Please tell the developer which button you pressed."
        }

        val frame = (listOf(error) + generateSequence(error.cause) { it.cause }.take(4)).flatMap { it.stackTrace.asList() }
            .firstOrNull { it.className.startsWith("com.abrothers.swiftplayer") }?.let { " at ${it.fileName}:${it.lineNumber} ${it.methodName}" }.orEmpty()
        val detail = " [Developer note: $area - ${message.replace('\n', ' ').replace('\t', ' ').take(160)}$frame]"
        return "$plain (Error type: ${error.javaClass.simpleName.ifBlank { "Error" }})$detail"
    }

    fun items(context: Context): List<Item> = synchronized(lock) {
        val file = recordFile(context)
        if (!file.isFile) emptyList() else file.readLines().mapNotNull { line ->
            val parts = line.split('\t')
            if (parts.size >= 3) Item(parts[0], parts[1], parts[2], parts.getOrElse(3) { "" }) else null
        }
    }
    fun reportText(context: Context): String {
        val all = items(context)
        val out = StringBuilder()
        out.append("APK TESTER REPORT\n")
        out.append("App: ${context.getString(R.string.app_name)}\nVersion: ${BuildConfig.VERSION_NAME}\n")
        out.append("Phone: ${Build.MANUFACTURER} ${Build.MODEL}\nAndroid: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})\n")
        out.append("Report created: ${stamp()}\n\n")
        out.append("Tester capture begins immediately when the user explicitly presses Play, starts a file, or resumes playback. Merely opening Player, returning from Settings, opening a dialog, or reopening APK Tester after Clear does not start recording. Clear stops capture; another explicit Play/start action is required to begin again.\n\n")
        val uses = all.filter { it.kind == "U" }
        val problems = all.filter { it.kind == "P" }
        val gestures = all.filter { it.kind == "G" }
        val prefs = PlayerPrefs(context)
        val accessibility = context.getSystemService(android.view.accessibility.AccessibilityManager::class.java)
        val controlBy = prefs.str("controlBy", "controls_gestures")
        val oneFinger = prefs.bool("gestureNoReader", false)
        val nativeTouch = prefs.bool("autoTouchBypass", false)
        val touchExploration = accessibility?.isTouchExplorationEnabled == true
        val audio = context.getSystemService(android.media.AudioManager::class.java)
        val mediaVolume = audio?.getStreamVolume(android.media.AudioManager.STREAM_MUSIC) ?: -1
        val mediaVolumeMax = audio?.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC) ?: -1
        out.append("GESTURE ALGORITHM, CURRENT SETTINGS & DIAGNOSTICS\n")
        out.append("Algorithm: direction swipe threshold ${PlayerGestureLogic.SWIPE_THRESHOLD_DP}dp; horizontal right=Fast Forward, left=Rewind; vertical up=Next Track and down=Previous Track (Open With mode uses volume up/down). Direction recognition has no 400ms timeout.\n")
        out.append("Adjustment: first make a quick tap, then tap again in the same area within ${PlayerGestureLogic.DOUBLE_TAP_WINDOW_MS}ms; keep the second tap still for ${PlayerGestureLogic.DOUBLE_TAP_HOLD_MS}ms, then drag. Drag right raises playback speed, drag left lowers playback speed; drag up raises media volume, drag down lowers media volume. Values track continuously while moving, and release announces the final value. The adjustment movement threshold is ${PlayerGestureLogic.ADJUSTMENT_THRESHOLD_DP}dp. Moving ${PlayerGestureLogic.DOUBLE_TAP_STATIONARY_SLOP_DP}dp or more before the hold completes cancels adjustment and leaves the stroke as a normal directional swipe. The same adjustment rules run for both raw touch and screen-reader hover events.\n")
        out.append("Event sources: PlayerTouchShell is exposed as a generic android.view.View (not Button) with ACTION_CLICK for Play/Pause and ACTION_LONG_CLICK for screen-reader double-tap-and-hold. LONG_CLICK arms continuous speed/volume tracking; HOVER_ENTER/MOVE/EXIT and Activity DOWN/MOVE/UP/CANCEL then track movement if the screen reader/framework forwards those events. A raw-touch/hover owner prevents duplicate handling. Normal swipes: right=Fast Forward, left=Rewind, up=Next, down=Previous. Hold-drag: right=speed up, left=speed down, up=volume up, down=volume down. Diagnostics identify ACTION_CLICK/LONG_CLICK, candidate timing, event source, axis, tracked/release value, swipe action and cancellation reason.\n")
        out.append("Focus scope: only a verified Browse media-list file/folder row can receive one accessibility-focus restore after Back. No requestFocus/input-focus call is used, and no Settings, Audio Settings, toolbar, search, menu, home/about/tester option or player control receives forced focus. Settings and Audio Settings page titles are hidden from accessibility focus to avoid the title repeatedly taking focus; no screen pane-title focus is created.\n")
        out.append("Control By=$controlBy; Gesture-Only=${controlBy == "gestures_only"}; Use One Finger Gestures=$oneFinger; Use Player's Own Touch System=$nativeTouch; Accessibility enabled=${accessibility?.isEnabled == true}; Touch Exploration=$touchExploration; one-finger reader mode=${oneFinger && touchExploration}; saved playback speed=${prefs.speed}x; media volume=$mediaVolume/$mediaVolumeMax; Fast Forward/Rewind=${prefs.ff / 1000}s.\n")
        out.append("The native gesture surface requires: player screen + window focus + Touch Exploration ON + Gesture-Only + One Finger Gestures ON + Use Player's Own Touch System ON.\n")
        out.append("Playback capture active=${playbackCaptureActive}; last explicit Play trigger=${playbackStartReason.ifBlank { "none" }}; player opening/screen focus changes alone never start capture.\n")
        if (gestures.isEmpty()) {
            out.append("No gesture event trace was captured after an explicit Play/start action. Enable APK Tester logging, press Play or start a file, then try each swipe and hold-drag. If Play has not been pressed since Clear, no trace is expected. If no TOUCH_DOWN, HOVER_ENTER, ACTION_CLICK or ACTION_LONG_CLICK appears after Play and a gesture is attempted, Android/Jieshuo did not deliver the corresponding event to Swift Player.\n")
        } else {
            out.append("GESTURE EVENT TRACE (${gestures.size} entries; newest 400 shown)\n")
            gestures.takeLast(400).forEachIndexed { index, item ->
                out.append("${index + 1}. ${item.time} ${item.text}\n")
            }
        }
        out.append("\nFEATURES TESTED\n")
        if (uses.isEmpty() && problems.isEmpty() && gestures.isEmpty()) out.append("Nothing was recorded yet. Turn the checkbox on, use the player buttons and options one by one, then share the report.\n")
        val counts = linkedMapOf<String, Int>()
        uses.forEach { counts[it.feature] = (counts[it.feature] ?: 0) + 1 }
        val broken = problems.map { it.feature }.toSet()
        counts.entries.forEachIndexed { index, e ->
            out.append("${index + 1}. ${e.key} - used ${e.value} time${if (e.value == 1) "" else "s"} - ${if (e.key in broken) "PROBLEM FOUND" else "No error seen"}\n")
        }
        out.append("\nPROBLEMS FOUND\n")
        if (problems.isEmpty()) out.append("No error was recorded for the features you tested.\n")
        problems.forEachIndexed { index, p ->
            out.append("${index + 1}. ${p.feature} (${p.time})\n   What went wrong: ${p.text}\n")
        }
        return out.toString()
    }

    fun reportFile(context: Context): File {
        val folder = File(context.filesDir, "tester-reports").apply { mkdirs() }
        val file = File(folder, "Swift-Player-APK-Tester-${System.currentTimeMillis()}.txt")
        file.writeText(reportText(context))
        folder.listFiles()?.sortedByDescending { it.lastModified() }?.drop(5)?.forEach { it.delete() }
        return file
    }
}
