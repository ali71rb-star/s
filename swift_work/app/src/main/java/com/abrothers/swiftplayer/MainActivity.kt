package com.abrothers.swiftplayer

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.graphics.Color
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowManager
import android.view.accessibility.AccessibilityManager
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckedTextView
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import android.widget.Switch
import android.view.accessibility.AccessibilityNodeInfo
import android.content.pm.ActivityInfo
import java.io.File
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.Executors
import java.util.concurrent.Future

class MainActivity : Activity() {
    private lateinit var prefs: PlayerPrefs
    private lateinit var repo: MediaRepository
    private lateinit var shell: LinearLayout
    private lateinit var body: LinearLayout
    private lateinit var heading: TextView
    private val handler = Handler(Looper.getMainLooper())
    private val workers = Executors.newFixedThreadPool(2)
    private var scanJob: Future<*>? = null
    private var statsJob: Future<*>? = null
    private var scanGeneration = 0
    private var statsGeneration = 0
    private var service: PlaybackService? = null
    private var bound = false
    private var pendingAction: (() -> Unit)? = null
    private var screen = "home"
    private var backAction: () -> Unit = { home() }
    private var root = "/storage/emulated/0"
    private var browsePath = root
    private var mediaType = "audio"
    private var mode = "folders"
    private var query = ""
    private var entries = emptyList<MediaEntry>()
    private var selected = linkedSetOf<String>()
    private var multi = false
    private var browseParents = mutableListOf<String>()
    private data class BrowseReturnState(
        val root: String,
        val path: String,
        val mediaType: String,
        val mode: String,
        val query: String,
        val parents: List<String>,
        val firstVisiblePosition: Int,
        val firstVisibleTop: Int,
        val focusedLocation: String?,
        val focusedRowTop: Int?
    )
    private var playerBrowseReturnState: BrowseReturnState? = null
    private var lastBrowseState: BrowseReturnState? = null
    private var pendingRowTopOffset: Int? = null
    private var pendingRestoreFirstPosition: Int? = null
    private var pendingRestoreFirstTop: Int = 0
    private var focusRestoreGeneration = 0
    private var list: ListView? = null
    private var rowAdapter: ArrayAdapter<MediaEntry>? = null
    private val rowData = mutableListOf<MediaEntry>()
    private var selectionBar: LinearLayout? = null
    private var selectionText: TextView? = null
    private var titleRef: TextView? = null
    private var timeRef: TextView? = null
    private var messageRef: TextView? = null
    private var playRef: Button? = null
    private var repeatRef: Button? = null
    private var boostRef: Button? = null
    private var sleepRef: Button? = null
    private var speedRef: Button? = null
    private var seekRef: SeekBar? = null
    private var seeking = false
    private var desiredSeek=-1
    private var seekHoldUntil=0L
    private var cueFinishing=false
    private var permissionAction:(()->Unit)?=null
    private var permissionEntry:MediaEntry?=null
    private var permissionReplacement:((MediaEntry)->Unit)?=null
    private var permissionDialog:AlertDialog?=null
    private var pendingMutationDelete=false
    private val editableOverrides=mutableMapOf<String,MediaEntry>()
    private var playerHasVideo = false
    private var folderRequestKey = ""
    private var externalMode = false
    private var gestureDownX = 0f
    private var gestureDownY = 0f
    private var gestureConsumed = false
    private val speedPresets = floatArrayOf(0.5f, 0.8f, 1f, 1.25f, 1.5f, 1.75f, 2f, 2.5f, 2.75f, 3f, 3.5f, 3.75f, 4f)
    private var dragStartIndex = 2
    private var dragAxis = 0
    private var dragBlocked = false
    private var dragReader = false
    private var dragStartTime = 0L
    private var lastHoverSwipeAt = 0L
    private var lastHoverGestureAt = 0L
    private var lastTouchGestureAt = 0L
    private var hoverInputActive = false
    private var hoverSuppressedByTouch = false
    private var touchGestureInProgress = false
    private var touchGestureSuppressedByHover = false
    private var touchPendingLogged = false
    private var hoverTracking = false
    private var hoverActionTaken = false
    private var hoverStartX = 0f
    private var hoverStartY = 0f
    private var hoverStartedAt = 0L
    private var hoverDoubleTapCandidate = false
    private var hoverPendingLogged = false
    private var hoverAdjustmentAxis = 0
    private var hoverStartIndex = 2
    private var hoverStartVolume = 0
    private var hoverLastSpeed = 1f
    private var hoverLastVolume = 0
    private var hoverLongDragArmed = false
    private var lastHoverX = 0f
    private var lastHoverY = 0f
    private var accessibilityLongDragArmed = false
    private var suppressAccessibleClickUntil = 0L
    private var dragDecided = false
    private var doubleTapHoldArmed = false
    private var lastTapUpTime = 0L
    private var lastTapX = 0f
    private var lastTapY = 0f
    private var gestureMoveCount = 0
    private var dragStartVolume = 0
    private var dragLastSpeed = 1f
    private var dragLastVolume = 0
    private var twoTapActive = false
    private var twoTapStartTime = 0L
    private var twoTapStartX = 0f
    private var twoTapStartY = 0f
    private var lastTwoTapTime = 0L
    private var twoSwipeActive = false
    private var incomingHandled = false
    private var tutorialDialog: AlertDialog? = null
    private var tutorialPlayer: MediaPlayer? = null
    private var downloadCancelled = false
    private var tutorialTransfer: Future<*>?=null
    private var tutorialPlaybackTick: Runnable? = null
    private var liveSearch: Runnable? = null
    private var splashSound: MediaPlayer? = null
    private var speech: TextToSpeech? = null
    private var speechReady = false
    private var shareSelectedButton: Button? = null
    private var deleteSelectedButton: Button? = null
    private var moveSelectedButton: Button? = null
    private var copySelectedButton: Button? = null
    private var bottomControls: LinearLayout? = null
    private val transferWorker = Executors.newSingleThreadExecutor()
    private var destItems = emptyList<MediaEntry>()
    private var destMove = true
    private var destType = "audio"
    private var destRoot = ""
    private var destPath = ""
    private val destParents = mutableListOf<String>()
    private var destReturn: () -> Unit = { home() }
    private var fullScreenVideo = false
    private var videoSurface: android.view.SurfaceView? = null
    private var pendingTitle = ""
    private var playerOriginKnown = false
    private var waOrigin: Boolean? = null
    private var exiting = false
    private var scanReturn: (() -> Unit)? = null
    private lateinit var updates: UpdateManager
    private val connected = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            service = (binder as? PlaybackService.LocalBinder)?.service ?: return
            if (isDestroyed) return
            bound = true
            service?.onChange = {
                if (screen == "player") {
                    val newVideo = service?.current?.let(repo::isVideo) == true
                    if (newVideo != playerHasVideo) playerScreen() else updatePlayer()
                }
            }
            val action = pendingAction; pendingAction = null
            if (action != null) action() else if (intent.getBooleanExtra("showPlayer", false) && service?.current != null) playerScreen()
        }
        override fun onServiceDisconnected(name: ComponentName?) { service = null; bound = false }
    }
    private val ticker = object : Runnable {
        override fun run() { if (screen == "player") updatePlayer(); handler.postDelayed(this, 500) }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = " "
        prefs = PlayerPrefs(this); repo = MediaRepository(this)
        playerOriginKnown = decodeBrowseReturnState(prefs.str("playerBrowseReturnState")).let { it != null }
        speech = TextToSpeech(this) { status ->
            speechReady = status == TextToSpeech.SUCCESS
            if (speechReady) speech?.language = Locale.US
        }
        volumeControlStream = AudioManager.STREAM_MUSIC
        val serviceIntent = Intent(this, PlaybackService::class.java)
        startService(serviceIntent)
        bound = bindService(serviceIntent, connected, BIND_AUTO_CREATE)
        shell = PlayerTouchShell(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(247, 249, 250))
            setOnApplyWindowInsetsListener { v, insets ->
                if (Build.VERSION.SDK_INT >= 30) {
                    val bars = insets.getInsets(WindowInsets.Type.systemBars())
                    v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
                } else {
                    @Suppress("DEPRECATION") v.setPadding(insets.systemWindowInsetLeft, insets.systemWindowInsetTop, insets.systemWindowInsetRight, insets.systemWindowInsetBottom)
                }
                insets
            }
        }
        setContentView(shell)
        if (Build.VERSION.SDK_INT >= 33) onBackInvokedDispatcher.registerOnBackInvokedCallback(
            android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT) { navigateBack() }
        updates = UpdateManager(this)
        showSplash()
        handler.post(ticker)
    }
    private var startupGeneration = 0
    private var startupStartedAt = 0L
    private var startupDone: (() -> Unit)? = null
    private fun showSplash() {
        val token=++startupGeneration
        screen="splash"; service?.pause()
        runCatching { splashSound?.release() };splashSound=null
        val launchIntent=Intent(intent)
        val external=launchIntent.action in listOf(Intent.ACTION_VIEW,Intent.ACTION_SEND,Intent.ACTION_SEND_MULTIPLE)
        val picture=ImageView(this).apply {
            tag="startup-markhor"
            runCatching { ProtectedAssets.image(this@MainActivity,this) }.onFailure { AppLog.record(this@MainActivity,"Startup image",it) }
            scaleType=ImageView.ScaleType.FIT_CENTER
            importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
            setBackgroundColor(Color.BLACK)
        }
        shell.removeAllViews();shell.addView(picture,LinearLayout.LayoutParams(-1,-1))
        startupStartedAt=android.os.SystemClock.elapsedRealtime()
        var finished=false
        startupDone={
            val wait=(700L-(android.os.SystemClock.elapsedRealtime()-startupStartedAt)).coerceAtLeast(0)
            handler.postDelayed({
                if(!finished && token==startupGeneration && !isFinishing && !isDestroyed) {
                    finished=true;startupDone=null
                    if(external) { incomingHandled=true;externalMode=true;pendingTitle="";handleIncoming(launchIntent) }
                    else {
                        home()
                        askStartupPermissions()
                        if(launchIntent.getBooleanExtra("showPlayer",false) && service?.current!=null)playerScreen()
                        if(launchIntent.getBooleanExtra("installUpdate",false))updates.installPending()
                    }
                    if(prefs.bool("autoUpdate"))updates.check(false)
                }
            },wait)
        }

        picture.postOnAnimation {
            if(token==startupGeneration && !isDestroyed) {
                if(!prefs.bool("playAppSounds",true)) { startupDone?.invoke();return@postOnAnimation }
                splashSound=ProtectedAssets.sound(this,"s") { if(token==startupGeneration) { splashSound=null;startupDone?.invoke() } }
                handler.postDelayed({
                    if(token==startupGeneration && !finished) {
                        runCatching { splashSound?.release() };splashSound=null;startupDone?.invoke()
                    }
                },3200)
            }
        }
    }
    private fun playStartupSound() {
        if(!prefs.bool("playAppSounds",true))return
        runCatching { splashSound?.release() }
        splashSound=ProtectedAssets.sound(this,"s") { splashSound=null }
    }
    private fun exitWithCue(finishAction:()->Unit) { finishAction() }
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent); if(exiting)return;setIntent(intent)
        if (intent.getBooleanExtra("showPlayer", false)) {
            externalMode = false
            if (service?.current != null) playerScreen() else restore()
        } else if (intent.getBooleanExtra("installUpdate", false)) updates.installPending() else if(intent.action in listOf(Intent.ACTION_VIEW,Intent.ACTION_SEND,Intent.ACTION_SEND_MULTIPLE))showSplash()
        else handleIncoming(intent)
    }
    private fun handleIncoming(intent: Intent) {
        val launchToken=startupGeneration
        val uris = mutableListOf<Uri>()
        when (intent.action) {
            Intent.ACTION_VIEW -> intent.data?.let { uris.add(it) }
            Intent.ACTION_SEND -> @Suppress("DEPRECATION") (intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM))?.let { uris.add(it) }
            Intent.ACTION_SEND_MULTIPLE -> @Suppress("DEPRECATION") intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)?.let { uris.addAll(it) }
        }
        if (uris.isEmpty()) return
        externalMode = true
        playerScreen()
        workers.submit {
            runCatching { uris.map { u -> retainUriGrant(u, intent.flags); repo.entry(u) } }
                .onSuccess { items -> runOnUiThread {
                    if(exiting || isDestroyed || isFinishing || launchToken!=startupGeneration)return@runOnUiThread
                    mediaType = if ((intent.type ?: "").startsWith("video/") || items.any(repo::isVideo)) "video" else "audio"
                    prefs.put("mediaType", mediaType)
                    var start = 0; var at = 0
                    if (prefs.bool("separateHistory", false)) {
                        val saved = MediaEntry.decode(prefs.str("ext_queue", "[]"))
                        fun same(a: MediaEntry, b: MediaEntry) = a.location == b.location || (a.name == b.name && (a.size == b.size || a.size == 0L || b.size == 0L))
                        if (saved.size == items.size && saved.indices.all { same(saved[it], items[it]) }) {
                            start = prefs.long("ext_queueIndex").toInt().coerceIn(0, items.lastIndex)
                            at = prefs.long("ext_lastPosition").coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
                        }
                    }
                    play(items, start, at)
                } }
                .onFailure { e -> runOnUiThread { error(e) } }
        }
    }
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    /**
     * The player surface remains an accessible target for Jieshuo's double-tap action.
     * Hover gestures are handled by the same direction/adjustment rules as raw touch.
     */
    private inner class PlayerTouchShell(context: Context) : LinearLayout(context) {
        var gestureSurfaceActive = false

        override fun onInterceptHoverEvent(event: android.view.MotionEvent): Boolean {
            return gestureSurfaceActive || super.onInterceptHoverEvent(event)
        }

        override fun onHoverEvent(event: android.view.MotionEvent): Boolean {
            if (gestureSurfaceActive) this@MainActivity.handlePlayerHover(event)
            else this@MainActivity.resetPlayerHoverTracking()
            return super.onHoverEvent(event) || gestureSurfaceActive
        }

        // A generic gesture target, never a Button. The explicit long-click action is
        // important: screen readers expose double-tap-and-hold through LONG_CLICK.
        override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
            super.onInitializeAccessibilityNodeInfo(info)
            if (!gestureSurfaceActive) return
            info.className = View::class.java.name
            info.contentDescription = null
            info.isClickable = true
            info.isLongClickable = true
            info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_CLICK)
            info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_LONG_CLICK)
            if (Build.VERSION.SDK_INT >= 28) info.isHeading = false
        }

        override fun performAccessibilityAction(action: Int, arguments: android.os.Bundle?): Boolean {
            if (!gestureSurfaceActive) return super.performAccessibilityAction(action, arguments)
            return when (action) {
                AccessibilityNodeInfo.ACTION_CLICK -> {
                    this@MainActivity.handleAccessiblePlayerClick()
                    sendAccessibilityEvent(android.view.accessibility.AccessibilityEvent.TYPE_VIEW_CLICKED)
                    true
                }
                AccessibilityNodeInfo.ACTION_LONG_CLICK -> {
                    this@MainActivity.armAccessibilityHoldDrag("accessibility-long-click")
                    sendAccessibilityEvent(android.view.accessibility.AccessibilityEvent.TYPE_VIEW_LONG_CLICKED)
                    true
                }
                else -> super.performAccessibilityAction(action, arguments)
            }
        }
    }

    private fun text(value: String, size: Float = 16f) = TextView(this).apply {
        text = value; textSize = size; setTextColor(Color.rgb(26, 46, 58)); setPadding(dp(8), dp(10), dp(8), dp(10))
    }
    private fun button(label: String, log: Boolean = true, action: () -> Unit) = Button(this).apply {
        text = label; isAllCaps = false; minHeight = dp(48); tag = label; contentDescription = label
        setOnClickListener {
            if (log) ApkTester.used(this@MainActivity, ((it as? Button)?.text?.toString() ?: label).replace(Regex("\\d+ items"), "selected items"))
            action()
        }
    }
    private var focusMemory: String? = null
    private var pendingRowFocus: String? = null

    /** Cancel only a pending Browse-row restore; never move focus to a generic control. */
    private fun cancelPendingBrowseRowFocus(reason: String) {
        val target = pendingRowFocus ?: return
        focusRestoreGeneration++
        pendingRowFocus = null
        pendingRowTopOffset = null
        pendingRestoreFirstPosition = null
        pendingRestoreFirstTop = 0
        ApkTester.gesture(this, "BROWSE_ROW_FOCUS_CANCELLED",
            "target=${target.removePrefix("row:")} reason=$reason; focus remains with the user's current control")
    }

    private fun isHoverOverPendingBrowseRow(event: android.view.MotionEvent): Boolean {
        val target = pendingRowFocus ?: return false
        if (!PlayerGestureLogic.isBrowseRowFocusTarget(screen, target)) return false
        val lv = list ?: return false
        val index = entries.indexOfFirst { it.location == target.removePrefix("row:") }
        if (index < lv.firstVisiblePosition || index > lv.lastVisiblePosition) return false
        val child = lv.getChildAt(index - lv.firstVisiblePosition) ?: return false
        if (child.tag?.toString() != target) return false
        val bounds = android.graphics.Rect()
        return child.getGlobalVisibleRect(bounds) && bounds.contains(event.rawX.toInt(), event.rawY.toInt())
    }

    private fun findTagged(group: ViewGroup, tag: String): View? {
        for (i in 0 until group.childCount) {
            val child = group.getChildAt(i)
            if (child.tag == tag && child.isShown) return child
            if (child is ViewGroup) findTagged(child, tag)?.let { return it }
        }
        return null
    }

    private fun firstControl(): View? {
        val lv = list
        if (lv != null && lv.adapter?.count ?: 0 > 0) return lv
        for (i in 0 until body.childCount) if (body.getChildAt(i) is Button) return body.getChildAt(i)
        return null
    }
    private fun makeScreen(title: String, kind: String, back: () -> Unit = { home() }): LinearLayout {
        scanGeneration++; scanJob?.cancel(true); liveSearch?.let(handler::removeCallbacks)
        screen = kind; backAction = back
        if (kind != "browse") {
            focusRestoreGeneration++
            focusMemory = null
            pendingRowFocus = null
            pendingRowTopOffset = null
            pendingRestoreFirstPosition = null
            pendingRestoreFirstTop = 0
        }
        list = null; rowAdapter = null; rowData.clear()
        titleRef = null; timeRef = null; messageRef = null
        playRef = null; repeatRef = null; sleepRef = null; speedRef = null; boostRef = null; seekRef = null; bottomControls = null
        if (kind != "player") { service?.setSurface(null); window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
        shell.removeAllViews()
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setBackgroundColor(Color.rgb(23, 61, 82)) }
        heading = text(title, 19f).apply {
            setTextColor(Color.WHITE); setPadding(dp(16), dp(14), dp(16), dp(14))
            isFocusable = false
            // Settings titles were being re-announced as a fresh heading whenever the
            // screen rebuilt. Keep focus on the actual option the user entered instead.
            if (Build.VERSION.SDK_INT >= 28) {
                isAccessibilityHeading = !PlayerGestureLogic.shouldHideScreenHeadingFromAccessibility(kind)
            }
            if (kind == "home" || PlayerGestureLogic.shouldHideScreenHeadingFromAccessibility(kind)) {
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
        }
        top.addView(heading, LinearLayout.LayoutParams(-1, LinearLayout.LayoutParams.WRAP_CONTENT)); shell.addView(top)
        body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), dp(8), dp(12), dp(8)) }
        // Do not publish every screen as a new accessibility pane: on some readers this
        // repeatedly re-announces or repositions focus while the user navigates Settings.
        shell.addView(body, LinearLayout.LayoutParams(-1, 0, 1f))
        refreshBuiltInTouchSurface()
        return body
    }
    private fun scroll(container: LinearLayout = body): LinearLayout {
        val inside = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        container.addView(ScrollView(this).apply { addView(inside); isFillViewport = true }, LinearLayout.LayoutParams(-1, -1)); return inside
    }
    private fun home() {
        multi = false; selected.clear(); externalMode = false
        makeScreen(getString(R.string.app_name), "home") { exitApp() }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), dp(8), dp(12), dp(8)) }
        body.addView(col, LinearLayout.LayoutParams(-1, -1))
        col.addView(button("Scan") { scanReturn = { home() }; storageMenu() })
        if (prefs.bool("showWhatsApp")) col.addView(button("WhatsApp Media") { whatsAppMenu() })

        val openWithLive = prefs.bool("separateHistory", false) && prefs.str("playSlot", "") == "ext_"
        if ((service?.current != null && !openWithLive) || MediaEntry.decode(prefs.str("queue", "[]")).isNotEmpty()) {
            col.addView(button("Open Last Resume") {
                if (!openWithLive && service?.isPrepared == true) {
                    if (service?.isPlaying != true) ApkTester.expectPlaybackStart(this, "Open Last Resume")
                    playerScreen(); service?.resume()
                } else restore()
            })
        }
        col.addView(button("Settings") { settingsMenu() })
        col.addView(button("Exit App") { exitApp() })
    }
    private fun exitApp() {
        exiting = true; service?.onChange = null; service?.saveAndStop(); prefs.put("exitPending", true)
        exitWithCue { finishAndRemoveTask() }
    }
    private class StorageChoice(val label: String, val paths: List<String>, val emptyMessage: String = "")

    private fun storageChoices(): List<StorageChoice> {
        val choices = mutableListOf(StorageChoice("Internal Storage", listOf("/storage/emulated/0")))
        val sd = repo.sdPaths()
        if (sd.isNotEmpty()) choices.add(StorageChoice("SD Card", sd))
        val used = hashSetOf("Internal Storage", "SD Card")

        repo.usbVolumes().forEach { volume ->
            var name = volume.name; var n = 2
            while (!used.add(name)) name = "${volume.name} ${n++}"
            choices.add(StorageChoice(name, listOf(volume.path)))
        }
        return choices
    }
    private fun storageInfo(paths: List<String>): String {
        if (paths.isEmpty()) return ""
        var total = 0L; var free = 0L
        if (paths.size == 1 && paths[0] == "/storage/emulated/0" && Build.VERSION.SDK_INT >= 26) {

            runCatching {
                val stats = getSystemService(android.app.usage.StorageStatsManager::class.java)
                total = stats.getTotalBytes(java.util.UUID.fromString("41217664-9172-527a-b3d5-edabb50a7d69"))
                free = stats.getFreeBytes(java.util.UUID.fromString("41217664-9172-527a-b3d5-edabb50a7d69"))
            }
        }
        if (total <= 0L) {
            val seen = hashSetOf<Pair<Long, Long>>()
            paths.forEach { p -> runCatching {
                val st = android.os.StatFs(p)
                if (st.totalBytes > 0 && seen.add(st.totalBytes to st.availableBytes)) { total += st.totalBytes; free += st.availableBytes }
            } }
        }
        if (total <= 0L) return ""
        return ", ${android.text.format.Formatter.formatFileSize(this, total)} total, ${android.text.format.Formatter.formatFileSize(this, free)} free"
    }
    private fun pickStorage(title: String, onBack: (() -> Unit)?, showSpace: Boolean = false, picked: (String) -> Unit) {
        var choices = storageChoices()
        fun labels(list: List<StorageChoice>, space: Boolean = showSpace) = list.map { it.label + if (space) storageInfo(it.paths) else "" }
        val adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, labels(choices, false).toMutableList())
        val dialog = AlertDialog.Builder(this).setTitle(title).setAdapter(adapter) { d, which ->
            d.dismiss()
            val choice = choices.getOrNull(which) ?: return@setAdapter
            ApkTester.used(this, "$title > ${choice.label}")
            if (choice.paths.isEmpty()) Toast.makeText(this, choice.emptyMessage, Toast.LENGTH_LONG).show()
            else if (choice.paths.size == 1) picked(choice.paths[0])
            else choose("SD Cards", choice.paths, { pickStorage(title, onBack, showSpace, picked) }) { picked(choice.paths[it]) }
        }.create()
        dialog.setOnCancelListener { onBack?.invoke() }
        dialog.show()

        val infoCache = java.util.concurrent.ConcurrentHashMap<String, String>()
        fun fillInfo() {
            if (!showSpace) return
            choices.forEachIndexed { i, choice ->
                workers.submit {
                    val info = infoCache.getOrPut(choice.paths.joinToString("|")) { storageInfo(choice.paths) }
                    runOnUiThread {
                        if (dialog.isShowing && i < adapter.count && choices.getOrNull(i) === choice) {
                            val text = choice.label + info
                            if (adapter.getItem(i) != text) { adapter.remove(adapter.getItem(i)); adapter.insert(text, i) }
                        }
                    }
                }
            }
        }
        val refresh = object : Runnable {
            override fun run() {
                if (!dialog.isShowing || isDestroyed || isFinishing) return
                workers.submit {
                    val fresh = runCatching { storageChoices() }.getOrNull()
                    runOnUiThread {
                        if (dialog.isShowing && fresh != null) {
                            val shown = choices.map { it.label to it.paths }
                            if (shown != fresh.map { it.label to it.paths }) {
                                val grew = fresh.size != choices.size
                                choices = fresh; adapter.clear()
                                adapter.addAll(fresh.map { it.label + (infoCache[it.paths.joinToString("|")] ?: "") }); adapter.notifyDataSetChanged()
                                if (grew) dialog.listView?.announceForAccessibility("Storage list updated")
                                fillInfo()
                            }
                        }
                        if (dialog.isShowing) handler.postDelayed(this, 1500)
                    }
                }
            }
        }
        fillInfo()
        handler.postDelayed(refresh, 1500)
    }
    private var singleStorage = false
    private fun storageMenu() {
        val available = storageChoices()
        singleStorage = available.size == 1
        if (singleStorage) { typeMenu(available[0].paths[0]); return }
        pickStorage("Choose Your Storage", { scanReturn?.invoke() ?: home() }, true) { typeMenu(it) }
    }
    private fun typeMenu(path: String) {
        root = path
        choose("Choose Your Selection", listOf("Audio", "Video"), { if (singleStorage) (scanReturn?.invoke() ?: home()) else storageMenu() }) { index ->
            mediaType = if (index == 0) "audio" else "video"; root = path; modeMenu()
        }
    }
    private fun modeMenu() {
        choose("Select Mode", listOf("All Files", "Browse Folders", "Favorites"), { typeMenu(root) }) { i ->
            mode = arrayOf("all_files", "folders", "favorites")[i]
            query = ""; browseParents.clear(); multi = false; selected.clear(); waOrigin = null
            browsePath = root; browseScreen()
        }
    }
    private fun choose(title: String, options: List<String>, onBack: (() -> Unit)? = null, feature: String? = null, selected: (Int) -> Unit) {
        cancelPendingBrowseRowFocus("opened dialog: $title")
        val d = AlertDialog.Builder(this).setTitle(title).setItems(options.toTypedArray()) { dialog, i ->
            dialog.dismiss(); ApkTester.used(this, "${feature ?: title} > ${options[i]}"); selected(i)
        }.create()
        d.setOnCancelListener { onBack?.invoke() }
        d.show()
    }

    private fun toggle(col: LinearLayout, label: String, key: String, default: Boolean = true, changed: ((Boolean) -> Unit)? = null): Switch {
        val control = Switch(this).apply {
            id = View.generateViewId(); tag = "toggle:$key"
            text = label; textSize = 16f; minHeight = dp(58)
            isChecked = prefs.bool(key, default)
            setPadding(dp(8), dp(10), dp(8), dp(10))
        }
        col.addView(control, LinearLayout.LayoutParams(-1, -2))
        control.setOnCheckedChangeListener { _, checked ->
            prefs.put(key, checked)
            ApkTester.used(this, "Setting: $label ${if (checked) "On" else "Off"}")
            if (Build.VERSION.SDK_INT >= 30) control.stateDescription = if (checked) "On" else "Off"
            changed?.invoke(checked)
            control.announceForAccessibility("$label, ${if (checked) "On" else "Off"}")
        }
        return control
    }
    private fun retainUriGrant(uri: Uri, flags: Int) {
        runCatching {
            if (flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0) {
                if (flags and Intent.FLAG_GRANT_WRITE_URI_PERMISSION != 0)
                    contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                else contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
    }
    private fun chooseFolder(key: String = "") {
        folderRequestKey = key
        startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or Intent.FLAG_GRANT_PREFIX_URI_PERMISSION)
        }, OPEN_TREE)
    }
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if(requestCode==EDIT_CONSENT) {
            val run=permissionAction;permissionAction=null
            if(resultCode==RESULT_OK) run?.invoke() else service?.resume()
            return
        }
        if(requestCode==EDIT_DOCUMENT) {
            val old=permissionEntry;val run=permissionAction
            if(resultCode==RESULT_OK && data?.data!=null && old!=null) {
                val chosen=data.data!!;retainUriGrant(chosen,data.flags)
                val fresh=repo.entry(chosen)
                if(!repo.sameMutationTarget(old,fresh)) {
                    permissionAction=null;permissionEntry=null;service?.resume()
                    error(SecurityException("Cannot verify that this is the original file. No file was changed. Open the original from Swift Player's Scan or edit it in its source app."));return
                }
                if(data.flags and Intent.FLAG_GRANT_WRITE_URI_PERMISSION==0) { error(SecurityException("This provider supplied read-only access. Rename or delete must be done in its owner app."));return }
                editableOverrides[old.location]=fresh;permissionAction=null;permissionEntry=null;run?.invoke()
            } else { permissionAction=null;permissionEntry=null;service?.resume() }
            return
        }
        if (resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        retainUriGrant(uri, data.flags)
        if (requestCode == OPEN_TREE) {
            root = repo.treeRoot(uri); browsePath = root; mode = "folders"; query = ""; browseParents.clear()
            if (folderRequestKey.isNotEmpty()) prefs.put(folderRequestKey, root)
            browseScreen()
        }
    }
    private fun browseScreen() {
        prefs.put("folder", browsePath); prefs.put("root", root); prefs.put("mediaType", mediaType); prefs.put("mode", mode)
        makeScreen(when (mode) { "all_files" -> "All Files"; "favorites" -> "Favorites"; else -> "Browse Folders" }, "browse") { browseBack() }
        val pathLabel = if (browsePath.startsWith("content:")) Uri.decode(Uri.parse(browsePath).lastPathSegment ?: "Selected folder") else browsePath
        body.addView(text(pathLabel, 12f))
        val tools = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val search = EditText(this).apply {
            hint = "Search"; setSingleLine(true); setText(query); tag = "search-box"
            contentDescription = "Search media, including subfolders"
        }
        tools.addView(search, LinearLayout.LayoutParams(0, dp(52), 1f))
        tools.addView(button("Clear") { search.setText("") }, LinearLayout.LayoutParams(dp(76), dp(52))); body.addView(tools)
        val sortRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        sortRow.addView(button("Sort By: ${prefs.str("sort", "A-Z")}") { sortMenu() }, LinearLayout.LayoutParams(0,-2,1f))
        sortRow.addView(button("Rescan") { rescanNow() }, LinearLayout.LayoutParams(0,-2,1f))
        body.addView(sortRow)
        selectionText = text("Scanning…", 13f).apply {
            if (Build.VERSION.SDK_INT >= 19) accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        body.addView(selectionText)
        list = ListView(this).apply { isFastScrollEnabled = true; tag = "media-list" }
        body.addView(list, LinearLayout.LayoutParams(-1, 0, 1f))
        selectionBar = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; visibility = if (multi) View.VISIBLE else View.GONE }
        val row = LinearLayout(this)
        row.addView(button("Select All") {
            selected.addAll(entries.map { it.location }); updateRows(); speak("${selected.size} items selected")
        }, LinearLayout.LayoutParams(0, -2, 1f))
        selectionBar!!.addView(row)
        val actions = LinearLayout(this)
        shareSelectedButton = button("Share 0 items") { shareSelected() }
        deleteSelectedButton = button("Delete 0 items") { confirmDelete(entries.filter { it.location in selected }) }
        actions.addView(shareSelectedButton, LinearLayout.LayoutParams(0, -2, 1f))
        actions.addView(deleteSelectedButton, LinearLayout.LayoutParams(0, -2, 1f))
        selectionBar!!.addView(actions)
        val moveCopyRow = LinearLayout(this).apply { if (mediaType == "statuses") visibility = View.GONE }
        moveSelectedButton = button("Move 0 items") { transferSelected(true) }
        copySelectedButton = button("Copy 0 items") { transferSelected(false) }
        moveCopyRow.addView(moveSelectedButton, LinearLayout.LayoutParams(0, -2, 1f))
        moveCopyRow.addView(copySelectedButton, LinearLayout.LayoutParams(0, -2, 1f))
        selectionBar!!.addView(moveCopyRow); body.addView(selectionBar)
        list!!.setOnItemClickListener { _, _, position, _ ->
            val e = entries.getOrNull(position) ?: return@setOnItemClickListener
            focusMemory = "row:${e.location}"
            ApkTester.used(this, if (multi) "File list: select or unselect a file" else if (e.directory) "File list: open a folder" else "File list: play a file")
            if (multi) {
                val nowSelected = if (!selected.remove(e.location)) { selected.add(e.location); true } else false
                val targets = entries.filter { it.location in selected }
                updateRows()
                val msg = (if (nowSelected) "Selected, " else "Not selected, ") + e.name + (if (!e.directory && e.size > 0) ", ${MediaRepository.formatSize(e.size)}" else "") + ", ${targets.size} selected"
                handler.postDelayed({ speak(msg) }, 250)
            } else if (e.directory) {
                pendingRowFocus = null; pendingRowTopOffset = null
                pendingRestoreFirstPosition = null; pendingRestoreFirstTop = 0
                browseParents.add(browsePath); browsePath = e.location; query = ""; browseScreen()
            }
            else if (repo.isImage(e)) openImage(e)
            else {
                val queue = entries.filterNot { it.directory || repo.isImage(it) }
                play(queue, queue.indexOfFirst { it.location == e.location })
            }
        }
        list!!.setOnItemLongClickListener { _, view, position, _ ->
            val e = entries.getOrNull(position)
            if (e != null) {
                ApkTester.used(this, "File list: long press")
                if (prefs.bool("multiSelect")) {
                    multi = true; selected.add(e.location); updateRows()
                    val msg = "Selection mode enabled, 1 ${if (e.directory) "folder" else "file"} selected, ${e.name}" + (if (!e.directory && e.size > 0) ", ${MediaRepository.formatSize(e.size)}" else "")
                    handler.postDelayed({ speak(msg) }, 350)
                    (view as? CheckedTextView)?.isChecked = true
                } else {
                    workers.submit {
                        val size = sizeOf(e)
                        runOnUiThread {
                            if (!isFinishing && !isDestroyed && screen == "browse")
                                choose(if (size != null) "${e.name}, ${MediaRepository.formatSize(size)}" else e.name, listOf("Delete"), null, "File options") { confirmDelete(listOf(e)) }
                        }
                    }
                }
            }
            true
        }
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                query = s?.toString() ?: ""; liveSearch?.let(handler::removeCallbacks)
                liveSearch = Runnable { loadEntries() }; handler.postDelayed(liveSearch!!, 500)
            }
        })
        loadEntries()
    }
    private fun loadEntries() {
        val mine = ++scanGeneration; scanJob?.cancel(true)
        val path = browsePath; val type = mediaType; val search = query; val currentMode = mode
        selectionText?.text = "Scanning…"
        scanJob = workers.submit {
            runCatching {
                val raw = if (currentMode == "favorites") prefs.favorites().filter { e ->
                    val p = e.diskPath.ifEmpty { e.location }
                    val underRoot = if (root.startsWith("content:")) e.location.startsWith(root.substringBefore("/document/"))
                        else p.startsWith(root.trimEnd('/') + "/") || (e.diskPath.isEmpty() && e.location.startsWith("content:") && root == "/storage/emulated/0")
                    underRoot && repo.matches(e.name, type) && repo.exists(e)
                } else if (currentMode == "folders" && search.isBlank() && path == root) repo.list(path,type,false) else repo.list(path, type, currentMode == "all_files" || search.isNotBlank())
                repo.sorted(raw.filter { (search.isBlank() || it.name.contains(search, true)) && (currentMode != "all_files" || mediaType != "audio" || repo.allowedInAllFiles(it)) }, prefs.str("sort", "A-Z"))
            }.onSuccess { found -> runOnUiThread {
                if (screen == "browse" && mine == scanGeneration) {
                    entries = found
                    selected.retainAll(found.map { it.location }.toSet())
                    updateRows()
                    val currentFocus = focusMemory?.removePrefix("row:")?.takeIf { location -> found.any { it.location == location } }
                    lastBrowseState = captureBrowseReturnState(currentFocus)
                }
            } }.onFailure { e -> runOnUiThread {
                if (screen == "browse" && mine == scanGeneration) { entries = emptyList(); updateRows(); error(e) }
            } }
        }
    }
    private fun updateRows() {
        val lv = list ?: return
        val first = lv.firstVisiblePosition; val offset = lv.getChildAt(0)?.top ?: 0
        val adapter = rowAdapter ?: object : ArrayAdapter<MediaEntry>(this,
            android.R.layout.simple_list_item_multiple_choice, rowData) {
            override fun hasStableIds(): Boolean = true
            override fun getItemId(position: Int): Long = getItem(position)?.location?.hashCode()?.toLong() ?: position.toLong()

            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val view = super.getView(position, convertView, parent)
                val item = getItem(position) ?: return view
                val label = (if (item.directory) "Folder, " else "") + item.name +
                    (if (prefs.favorite(item)) ", favorite" else "")
                if (view is TextView) {
                    view.text = item.name
                    view.textSize = 16f; view.setTextColor(Color.rgb(26, 46, 58)); view.minHeight = dp(56)
                }
                if (view is CheckedTextView) {
                    view.isChecked = item.location in selected
                    view.setCheckMarkDrawable(if (multi) R.drawable.selection_check else 0)
                }
                view.accessibilityDelegate=object:View.AccessibilityDelegate() {
                    override fun onInitializeAccessibilityNodeInfo(host:View,info:AccessibilityNodeInfo) {
                        super.onInitializeAccessibilityNodeInfo(host,info)
                        info.className=if(multi) "android.widget.CheckBox" else "android.widget.Button"
                        info.isClickable=true;info.isLongClickable=true
                        info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_CLICK)
                        info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_LONG_CLICK)
                        if(Build.VERSION.SDK_INT>=28)info.isHeading=false
                        info.isCheckable=multi;info.isChecked=multi && item.location in selected
                    }
                }
                view.isClickable=true
                view.setOnClickListener { list?.performItemClick(view,position,getItemId(position)) }
                view.isLongClickable=true
                view.setOnLongClickListener { list?.onItemLongClickListener?.onItemLongClick(list,view,position,getItemId(position)) ?: false }
                view.tag = "row:" + item.location
                view.contentDescription = if (multi) (if (item.location in selected) "Selected, " else "Not selected, ") + label else label
                if (Build.VERSION.SDK_INT >= 30) view.stateDescription = when {
                    multi && item.location in selected -> "Selected"
                    multi -> "Not selected"
                    else -> null
                }
                return view
            }
        }.also { rowAdapter = it }
        var rebuilt = false
        if (rowData != entries) {
            rebuilt = true
            rowData.clear(); rowData.addAll(entries); adapter.notifyDataSetChanged()
        } else {
            for (i in 0 until lv.childCount) {
                val item = entries.getOrNull(lv.firstVisiblePosition + i) ?: continue
                val child = lv.getChildAt(i)
                if (child is CheckedTextView) {
                    child.isChecked = item.location in selected
                    child.setCheckMarkDrawable(if (multi) R.drawable.selection_check else 0)
                    child.contentDescription = (if (multi) { if (child.isChecked) "Selected, " else "Not selected, " } else "") + item.name
                    if (Build.VERSION.SDK_INT >= 30) child.stateDescription = if (multi) { if (child.isChecked) "Selected" else "Not selected" } else null
                }
            }
        }
        if (lv.adapter !== adapter) lv.adapter = adapter
        if (!multi || rebuilt) lv.setSelectionFromTop(first, offset)
        if (pendingRowFocus == null && pendingRestoreFirstPosition != null) {
            val restorePosition = pendingRestoreFirstPosition!!.coerceIn(0, (entries.size - 1).coerceAtLeast(0))
            lv.post {
                if (screen == "browse" && pendingRestoreFirstPosition != null) {
                    lv.setSelectionFromTop(restorePosition, pendingRestoreFirstTop)
                    pendingRestoreFirstPosition = null
                    pendingRestoreFirstTop = 0
                }
            }
        }
        pendingRowFocus?.let { wanted ->
            val focusLocation = wanted.removePrefix("row:")
            val isValidMediaRow = PlayerGestureLogic.isBrowseRowFocusTarget(screen, wanted) &&
                entries.any { it.location == focusLocation }
            if (!isValidMediaRow) {
                ApkTester.gesture(this, "BROWSE_ROW_FOCUS_SKIPPED",
                    "target=$focusLocation; reason=focus target is not a current Browse file/folder row")
                pendingRowFocus = null
                pendingRowTopOffset = null
                pendingRestoreFirstPosition = null
                pendingRestoreFirstTop = 0
            } else {
            val focusToken = ++focusRestoreGeneration
            handler.postDelayed({
                if (screen != "browse" || focusToken != focusRestoreGeneration || pendingRowFocus != wanted) return@postDelayed
                val at = entries.indexOfFirst { it.location == focusLocation }
                if (at >= 0) {
                    val top = pendingRowTopOffset
                    val isVisible = at >= lv.firstVisiblePosition && at <= lv.lastVisiblePosition
                    if (!isVisible || top != null) lv.setSelectionFromTop(at, top ?: dp(12))
                    lv.post {
                        if (screen != "browse" || focusToken != focusRestoreGeneration || pendingRowFocus != wanted) return@post
                        val relative = at - lv.firstVisiblePosition
                        val row = if (relative in 0 until lv.childCount) lv.getChildAt(relative) else null
                        if (row != null && row.tag?.toString() == wanted &&
                            PlayerGestureLogic.isBrowseRowFocusTarget(screen, row.tag?.toString())) {
                            val am = getSystemService(AccessibilityManager::class.java)
                            val focused = am?.isEnabled == true &&
                                row.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null)
                            ApkTester.gesture(this, "BROWSE_ROW_FOCUS_RESTORED",
                                "target=${wanted.removePrefix("row:")}; one-shot=true accessibilityFocusAccepted=$focused; no input-focus request")
                        } else {
                            ApkTester.gesture(this, "BROWSE_ROW_FOCUS_SKIPPED", "target=${wanted.removePrefix("row:")}; reason=row not attached after one layout pass")
                            pendingRestoreFirstPosition?.let { oldPosition ->
                                lv.setSelectionFromTop(oldPosition.coerceIn(0, (entries.size - 1).coerceAtLeast(0)), pendingRestoreFirstTop)
                            }
                        }
                        // Clear immediately: never pull focus back after the user moves to another control.
                        pendingRowFocus = null
                        pendingRowTopOffset = null
                        pendingRestoreFirstPosition = null
                        pendingRestoreFirstTop = 0
                    }
                } else {
                    ApkTester.gesture(this, "BROWSE_ROW_FOCUS_SKIPPED", "target=${wanted.removePrefix("row:")}; reason=row is absent from restored folder")
                    pendingRowFocus = null
                    pendingRowTopOffset = null
                    pendingRestoreFirstPosition?.let { oldPosition ->
                        lv.setSelectionFromTop(oldPosition.coerceIn(0, (entries.size - 1).coerceAtLeast(0)), pendingRestoreFirstTop)
                    }
                    pendingRestoreFirstPosition = null
                    pendingRestoreFirstTop = 0
                }
            }, 160L)
            }
        }
        val count = selected.size
        shareSelectedButton?.apply { text = "Share $count items"; contentDescription = text; visibility = if (entries.any { it.location in selected && it.directory }) View.GONE else View.VISIBLE }
        deleteSelectedButton?.apply { text = "Delete $count items"; contentDescription = text }
        moveSelectedButton?.apply { text = "Move $count items"; contentDescription = text }
        copySelectedButton?.apply { text = "Copy $count items"; contentDescription = text }
        selectionBar?.visibility = if (multi) View.VISIBLE else View.GONE
        if (!multi) selectionText?.text = if (entries.isEmpty()) "No files found" else "${entries.size} items"
        else {
            val targets = entries.filter { it.location in selected }
            selectionText?.text = "${targets.size} selected • Calculating size…"
            listOf(shareSelectedButton, deleteSelectedButton, moveSelectedButton, copySelectedButton).forEach { it?.contentDescription = "${it?.text}, calculating size" }
            val mine = ++statsGeneration; statsJob?.cancel(true)
            statsJob = workers.submit {
                var all = 0L; var filesOnly = 0L; var fileCount = 0; var folderCount = 0; var inside = 0; var interrupted = false
                for (t in targets) {
                    val size = sizeOf(t)
                    if (size == null) { interrupted = true; break }
                    all += size
                    if (t.directory) { folderCount++; inside += filesInside(t) } else { filesOnly += size; fileCount++ }
                }
                val totalFiles = fileCount + inside
                val summary = (if (folderCount > 0) "$folderCount folder${if (folderCount == 1) "" else "s"}, " else "") +
                    "$totalFiles file${if (totalFiles == 1) "" else "s"}" + (if (folderCount > 0) " in total" else "") + ", ${MediaRepository.formatSize(all)}"
                if (!interrupted) runOnUiThread {
                    if (mine == statsGeneration && multi && screen == "browse") {
                        selectionText?.text = "${targets.size} selected • $summary"
                        shareSelectedButton?.contentDescription = "${shareSelectedButton?.text}, $summary"
                        deleteSelectedButton?.contentDescription = "${deleteSelectedButton?.text}, $summary"
                        moveSelectedButton?.contentDescription = "${moveSelectedButton?.text}, $summary"
                        copySelectedButton?.contentDescription = "${copySelectedButton?.text}, $summary"
                    }
                }
            }
        }
    }
    private val insideCache = java.util.concurrent.ConcurrentHashMap<String, Int>()

    private fun filesInside(entry: MediaEntry): Int {
        if (!entry.directory) return 1
        insideCache[entry.location]?.let { return it }
        var n = 0
        fun walk(f: File, depth: Int) { if (depth > 64 || Thread.currentThread().isInterrupted) return; if (f.isDirectory) f.listFiles()?.forEach { walk(it, depth + 1) } else n++ }
        fun walkEntries(loc: String, depth: Int) { if (depth > 64 || Thread.currentThread().isInterrupted) return; runCatching { repo.children(loc) }.getOrDefault(emptyList()).forEach { if (it.directory) walkEntries(it.location, depth + 1) else n++ } }
        if (entry.location.startsWith("/")) walk(File(entry.location), 0) else walkEntries(entry.location, 0)
        if (!Thread.currentThread().isInterrupted) insideCache[entry.location] = n
        return n
    }

    private fun expandFolders(folders: List<MediaEntry>): List<Pair<MediaEntry, String>> {
        val out = mutableListOf<Pair<MediaEntry, String>>()
        fun walk(f: File, rel: String) {
            f.listFiles()?.sortedBy { it.name }?.forEach {
                if (it.isDirectory) walk(it, rel + "/" + it.name)
                else out.add(MediaEntry(it.path, it.name, false, it.length(), it.lastModified(), it.path) to rel)
            }
        }
        fun walkEntries(loc: String, rel: String, depth: Int) {
            if (depth > 64) return
            runCatching { repo.children(loc) }.getOrDefault(emptyList()).forEach { if (it.directory) walkEntries(it.location, rel + "/" + it.name, depth + 1) else out.add(it to rel) }
        }
        folders.forEach { if (it.location.startsWith("/")) walk(File(it.location), it.name) else walkEntries(it.location, it.name, 0) }
        return out
    }
    private val sizeCache = java.util.concurrent.ConcurrentHashMap<String, Long>()

    private fun sizeOf(entry: MediaEntry): Long? {
        if (!entry.directory) return entry.size.coerceAtLeast(0)
        sizeCache[entry.location]?.let { return it }
        val size = runCatching { repo.size(entry) }.getOrDefault(0)
        if (Thread.currentThread().isInterrupted) return null
        sizeCache[entry.location] = size
        return size
    }
    private fun rescanNow() {
        val path = browsePath; val type = mediaType
        workers.submit {
            runCatching { repo.rescan(path,type) { runOnUiThread {
                if (!isFinishing && !isDestroyed && screen == "browse" && browsePath == path) loadEntries()
            } } }.onFailure { e -> runOnUiThread { error(e) } }
        }
    }
    private fun sortMenu() {
        choose("Sort By", listOf("A-Z", "Z-A", "Newest First", "Oldest First")) { i ->
            prefs.put("sort", arrayOf("A-Z", "Z-A", "Newest", "Oldest")[i]); browseScreen()
        }
    }
    private fun browseBack() {
        if (multi) { multi = false; selected.clear(); updateRows(); speak("Selection cancelled"); return }
        if (query.isNotEmpty()) {
            pendingRowFocus = null; pendingRowTopOffset = null; pendingRestoreFirstPosition = null; pendingRestoreFirstTop = 0
            query = ""; browseScreen(); return
        }
        if (browseParents.isNotEmpty()) {
            val childFolder = browsePath
            browsePath = browseParents.removeAt(browseParents.lastIndex)
            focusMemory = "row:$childFolder"
            pendingRowFocus = focusMemory
            pendingRowTopOffset = null
            pendingRestoreFirstPosition = null
            pendingRestoreFirstTop = 0
            ApkTester.gesture(this, "BROWSE_BACK", "restoredParent=true focusChildRowRestored=true parentsRemaining=${browseParents.size}")
            browseScreen(); return
        }
        if (mode == "folders" && browsePath != root && !browsePath.startsWith("content:")) {
            val childFolder = browsePath
            val parent = File(browsePath).parent
            if (parent != null && parent.startsWith(root)) {
                browsePath = parent
                focusMemory = "row:$childFolder"
                pendingRowFocus = focusMemory
                pendingRowTopOffset = null
                pendingRestoreFirstPosition = null
                pendingRestoreFirstTop = 0
                ApkTester.gesture(this, "BROWSE_BACK", "restoredFilesystemParent=true focusChildRowRestored=true")
                browseScreen(); return
            }
        }
        waOrigin?.let { business ->
            home(); whatsAppCategories(business); return
        }
        modeMenu()
    }
    private fun withService(action: (PlaybackService) -> Unit) {
        service?.let(action) ?: run { pendingAction = { service?.let(action) } }
    }

    private fun captureBrowseReturnState(focusedLocation: String?): BrowseReturnState {
        val lv = list
        val first = lv?.firstVisiblePosition ?: 0
        val firstTop = lv?.getChildAt(0)?.top ?: 0
        val focusedIndex = focusedLocation?.let { location -> entries.indexOfFirst { it.location == location } } ?: -1
        val focusedTop = if (lv != null && focusedIndex >= first && focusedIndex <= lv.lastVisiblePosition) {
            lv.getChildAt(focusedIndex - first)?.top
        } else null
        return BrowseReturnState(
            root = root,
            path = browsePath,
            mediaType = mediaType,
            mode = mode,
            query = query,
            parents = browseParents.toList(),
            firstVisiblePosition = first,
            firstVisibleTop = firstTop,
            focusedLocation = focusedLocation,
            focusedRowTop = focusedTop
        )
    }

    private fun encodeBrowseReturnState(state: BrowseReturnState): String = JSONObject().apply {
        put("root", state.root)
        put("path", state.path)
        put("mediaType", state.mediaType)
        put("mode", state.mode)
        put("query", state.query)
        put("parents", JSONArray().apply { state.parents.forEach { put(it) } })
        put("firstVisiblePosition", state.firstVisiblePosition)
        put("firstVisibleTop", state.firstVisibleTop)
        put("focusedLocation", state.focusedLocation ?: JSONObject.NULL)
        put("focusedRowTop", state.focusedRowTop ?: JSONObject.NULL)
    }.toString()

    private fun decodeBrowseReturnState(raw: String): BrowseReturnState? = runCatching {
        val json = JSONObject(raw)
        val parentsJson = json.optJSONArray("parents") ?: JSONArray()
        BrowseReturnState(
            root = json.getString("root"),
            path = json.getString("path"),
            mediaType = json.optString("mediaType", "audio"),
            mode = json.optString("mode", "folders"),
            query = json.optString("query", ""),
            parents = (0 until parentsJson.length()).map { parentsJson.getString(it) },
            firstVisiblePosition = json.optInt("firstVisiblePosition", 0),
            firstVisibleTop = json.optInt("firstVisibleTop", 0),
            focusedLocation = json.optString("focusedLocation").takeIf { it.isNotBlank() && it != "null" },
            focusedRowTop = if (json.isNull("focusedRowTop")) null else json.optInt("focusedRowTop")
        )
    }.getOrNull()

    private fun play(items: List<MediaEntry>, index: Int, position: Int = 0) {
        if(exiting || isFinishing || isDestroyed)return
        if (items.isEmpty()) { speak("No media files"); return }
        ApkTester.expectPlaybackStart(this, "play selected media")
        tutorialPlayer?.pause(); runCatching { splashSound?.release() }; splashSound = null
        prefs.put("playSlot", if (externalMode) "ext_" else "")
        pendingTitle = items.getOrNull(index.coerceAtLeast(0))?.name.orEmpty()
        if (screen == "browse") {
            val startedItem = items.getOrNull(index.coerceAtLeast(0))
            val snapshot = captureBrowseReturnState(startedItem?.location ?: focusMemory?.removePrefix("row:"))
            playerBrowseReturnState = snapshot
            lastBrowseState = snapshot
            prefs.put("playerBrowseReturnState", encodeBrowseReturnState(snapshot))
            playerOriginKnown = true
            ApkTester.gesture(this, "PLAY_SOURCE_SAVED",
                "mode=${snapshot.mode} mediaType=${snapshot.mediaType} parentDepth=${snapshot.parents.size} " +
                    "hasFocus=${snapshot.focusedLocation != null} visiblePosition=${snapshot.firstVisiblePosition} " +
                    "visibleTop=${snapshot.firstVisibleTop} persisted=true")
        } else if (screen != "player") {
            // Do not reuse an old Browse folder when playback is resumed from Home or Open With.
            playerOriginKnown = false
            playerBrowseReturnState = null
            prefs.put("playerBrowseReturnState", "")
        }
        if (screen != "player") playerScreen()
        withService {
            it.pendingQueue = items
            val i = Intent(this, PlaybackService::class.java).setAction(PlaybackService.LOAD)
                .putExtra("index", index.coerceAtLeast(0)).putExtra("position", position)
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(i) else startService(i)
            playerScreen()
        }
    }
    private fun restore() {
        val items = MediaEntry.decode(prefs.str("queue", "[]"))
        if (items.isEmpty()) { speak("Nothing to resume"); return }
        externalMode = false
        root = prefs.str("root", "/storage/emulated/0"); browsePath = prefs.str("folder", root)
        mediaType = prefs.str("mediaType", "audio"); mode = prefs.str("mode", "folders")
        items.getOrNull(prefs.long("queueIndex").toInt())?.takeIf { it.location.startsWith("/") }?.let { File(it.location).parent?.let { p -> browsePath = p } }
        play(items, prefs.long("queueIndex").toInt(), prefs.long("lastPosition").coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
    }
    private fun playerScreen() {
        makeScreen(getString(R.string.app_name), "player") { playerBack() }
        videoSurface = null
        playerHasVideo = service?.current?.let(repo::isVideo) == true
        val col = scroll()
        titleRef = text(service?.current?.name ?: pendingTitle, 20f).apply { gravity = Gravity.CENTER }
        col.addView(titleRef)
        timeRef = text("00:00 / 00:00").apply { gravity = Gravity.CENTER }; col.addView(timeRef)
        if (playerHasVideo) {
            val surface = android.view.SurfaceView(this).apply { keepScreenOn = true; setBackgroundColor(Color.BLACK) }
            videoSurface = surface
            col.addView(surface, LinearLayout.LayoutParams(-1, dp(230)))
            surface.holder.addCallback(object : android.view.SurfaceHolder.Callback {
                override fun surfaceCreated(holder: android.view.SurfaceHolder) { service?.setSurface(holder) }
                override fun surfaceChanged(holder: android.view.SurfaceHolder, format: Int, width: Int, height: Int) {}
                override fun surfaceDestroyed(holder: android.view.SurfaceHolder) { service?.setSurface(null) }
            })
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        seekRef = SeekBar(this).apply {
            tag = "seek";contentDescription="Playback position";minimumHeight=dp(48)
            isFocusable=true
            setOnTouchListener { view,event ->
                when(event.actionMasked) {
                    android.view.MotionEvent.ACTION_DOWN -> { seeking=true;view.parent.requestDisallowInterceptTouchEvent(true) }
                    android.view.MotionEvent.ACTION_UP,android.view.MotionEvent.ACTION_CANCEL -> { seeking=false;view.parent.requestDisallowInterceptTouchEvent(false) }
                }
                false
            }
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                    if(fromUser) {
                        desiredSeek=progress;seekHoldUntil=android.os.SystemClock.elapsedRealtime()+1200
                        timeRef?.text="${time(progress)} / ${time(service?.duration ?: 0)}"
                        service?.seek(progress.toLong())
                    }
                }
                override fun onStartTrackingTouch(sb: SeekBar?) { seeking=true;sb?.parent?.requestDisallowInterceptTouchEvent(true) }
                override fun onStopTrackingTouch(sb: SeekBar?) { ApkTester.used(this@MainActivity,"Seek bar");service?.seek(sb?.progress?.toLong() ?: 0);seeking=false;sb?.parent?.requestDisallowInterceptTouchEvent(false) }
            })
        }
        col.addView(seekRef)
        if (prefs.bool("showSleep")) {
            sleepRef = button("Sleep Mode: OFF") {
                if (service?.sleepActive == true) { service?.setSleep(false); speak("Sleep mode off") }
                else if (prefs.long("sleepDuration") > 0) { service?.setSleep(true); speak("Sleep mode on") }
                else sleepDialog()
            }; col.addView(sleepRef)
        }
        if (prefs.bool("showSpeed")) {
            speedRef = button("Playback Speed: ${speedLabel(prefs.speed)}") { speedMenu() }
            col.addView(speedRef)
        }
        if (prefs.bool("showBoost")) {
            boostRef = button("Volume Boost: Normal") {
                if (!prefs.bool("boostWarningSeen", false)) {
                    AlertDialog.Builder(this).setTitle("Volume boost warning")
                        .setMessage("Boost stages add 12, 25 or 40 decibels of gain and can distort audio or become painfully loud. The 1.5x/2x/3x names are labels, not measured loudness multipliers. Lower the volume first, especially with headphones.")
                        .setPositiveButton("Enable") { _, _ -> prefs.put("boostWarningSeen", true); service?.cycleBoost();updatePlayer() }
                        .show()
                } else service?.cycleBoost();updatePlayer()
            }; col.addView(boostRef)
        }
        if (prefs.bool("showRepeatMedia", false)) {
            repeatRef = button("Repeat Media: ${if (prefs.bool("repeatMedia", false)) "ON" else "OFF"}") {
                val enabled = !prefs.bool("repeatMedia", false)
                prefs.put("repeatMedia", enabled)
                updatePlayer()
                speak(if (enabled) "Repeat media on" else "Repeat media off")
            }
            col.addView(repeatRef)
        }
        messageRef = text("", 13f).apply { accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE }
        col.addView(messageRef)

        val controls = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; tag = "bottom-controls" }
        fun small(shortText: String, description: String, action: () -> Unit) = button(description, true, action).apply {
            text = shortText; contentDescription = description; textSize = 12f; minHeight = dp(44); minimumHeight = dp(44); minWidth = 0; minimumWidth = 0
            setPadding(dp(2), 0, dp(2), 0); setSingleLine(true)
            controls.addView(this, LinearLayout.LayoutParams(0, -2, 1f))
        }
        if (!externalMode) small("Prev", "Previous") { service?.previous() }
        small("Rew", "Rewind ${prefs.ff / 1000} seconds") { service?.let { it.seek(it.position.toLong() - prefs.ff) } }
        playRef = small("Play", "Play") {
            if (service?.isPlaying != true) ApkTester.expectPlaybackStart(this, "player Play control")
            service?.toggle()
        }.also { b ->

            b.accessibilityDelegate = object : View.AccessibilityDelegate() {
                override fun sendAccessibilityEvent(host: View, eventType: Int) {
                    if (eventType == android.view.accessibility.AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED || eventType == android.view.accessibility.AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED) return
                    super.sendAccessibilityEvent(host, eventType)
                }
                override fun sendAccessibilityEventUnchecked(host: View, event: android.view.accessibility.AccessibilityEvent) {
                    if (event.eventType == android.view.accessibility.AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED || event.eventType == android.view.accessibility.AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED) return
                    super.sendAccessibilityEventUnchecked(host, event)
                }
            }
        }
        small("FF", "Fast Forward ${prefs.ff / 1000} seconds") { service?.let { it.seek(it.position.toLong() + prefs.ff) } }
        if (!externalMode) small("Next", "Next") { service?.next() }
        if (playerHasVideo) small("Full", "Enter Full Screen") { setVideoFullScreen(!fullScreenVideo) }
        small("More", "More Options") { moreOptions() }
        if (!externalMode) small("Exit", "Exit") { exitApp() }
        controls.tag = "player-controls"
        shell.addView(controls, LinearLayout.LayoutParams(-1, LinearLayout.LayoutParams.WRAP_CONTENT))
        bottomControls = controls
        applyGestureOnlyVisibility()
        refreshBuiltInTouchSurface()
        updatePlayer()
    }
    private fun applyGestureOnlyVisibility() {
        if (screen != "player") return
        val hidden = prefs.str("controlBy", "controls_gestures") == "gestures_only"
        val state = if (hidden) View.GONE else View.VISIBLE
        listOf<View?>(titleRef, timeRef, seekRef, sleepRef, speedRef, boostRef, repeatRef, messageRef, bottomControls, heading.parent as? View).forEach { it?.visibility = state }
        refreshBuiltInTouchSurface()
    }

    private fun readerTouchMode() = !prefs.bool("gestureNoReader", false) && getSystemService(AccessibilityManager::class.java)?.isTouchExplorationEnabled == true

    private fun cancelChildren(event: android.view.MotionEvent) {
        val cancel = android.view.MotionEvent.obtain(event)
        try {
            cancel.action = android.view.MotionEvent.ACTION_CANCEL
            super.dispatchTouchEvent(cancel)
        } finally {
            cancel.recycle()
        }
    }

    private fun handleTwoFingerTap(event: android.view.MotionEvent): Boolean {
        when (event.actionMasked) {
            android.view.MotionEvent.ACTION_POINTER_DOWN -> {
                if (event.pointerCount == 2) {
                    twoTapActive = true
                    twoSwipeActive = true
                    twoTapStartTime = event.eventTime
                    twoTapStartX = (event.getX(0) + event.getX(1)) / 2f
                    twoTapStartY = (event.getY(0) + event.getY(1)) / 2f
                } else { twoTapActive = false; twoSwipeActive = false }
            }
            android.view.MotionEvent.ACTION_MOVE -> {
                if (twoTapActive && event.pointerCount == 2) {
                    val x = (event.getX(0) + event.getX(1)) / 2f
                    val y = (event.getY(0) + event.getY(1)) / 2f
                    if (kotlin.math.abs(x - twoTapStartX) > dp(24) || kotlin.math.abs(y - twoTapStartY) > dp(24)) twoTapActive = false
                    val dx = x - twoTapStartX
                    val dy = y - twoTapStartY
                    if (twoSwipeActive && readerTouchMode() && kotlin.math.max(kotlin.math.abs(dx), kotlin.math.abs(dy)) >= dp(64)) {
                        twoSwipeActive = false
                        twoTapActive = false
                        gestureConsumed = true
                        cancelChildren(event)
                        performSwipe(dx, dy)
                        return true
                    }
                }
            }
            android.view.MotionEvent.ACTION_POINTER_UP -> {
                twoSwipeActive = false
                val tap = twoTapActive && event.pointerCount == 2 && event.eventTime - twoTapStartTime <= 350
                twoTapActive = false
                if (tap) {
                    val now = event.eventTime
                    val doTap = if (readerTouchMode()) {
                        val second = lastTwoTapTime != 0L && now - lastTwoTapTime <= 700
                        lastTwoTapTime = if (second) 0L else now
                        second
                    } else {
                        lastTwoTapTime = 0L
                        true
                    }
                    if (doTap) {
                        if (service?.isPlaying != true) ApkTester.expectPlaybackStart(this, "two-finger Play/Pause")
                        service?.toggle()
                        gestureConsumed = true
                        cancelChildren(event)
                        return true
                    }
                }
            }
            android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> { twoTapActive = false; twoSwipeActive = false }
        }
        return false
    }

    private fun oneFingerReaderGestureMode(): Boolean =
        prefs.bool("gestureNoReader", false) &&
            getSystemService(AccessibilityManager::class.java)?.isTouchExplorationEnabled == true

    private fun gestureSettingsSummary(): String {
        val accessibility = getSystemService(AccessibilityManager::class.java)
        val touchExploration = accessibility?.isTouchExplorationEnabled == true
        val enabled = accessibility?.isEnabled == true
        val control = prefs.str("controlBy", "controls_gestures")
        val nativeTouch = prefs.bool("autoTouchBypass", false)
        val oneFinger = prefs.bool("gestureNoReader", false)
        val expected = screen == "player" && hasWindowFocus() && touchExploration &&
            nativeTouch && control == "gestures_only" && oneFinger
        return "screen=$screen controlBy=$control gestureOnly=${control == "gestures_only"} " +
            "oneFingerSetting=$oneFinger nativeTouchSetting=$nativeTouch accessibilityEnabled=$enabled " +
            "touchExploration=$touchExploration oneFingerReaderMode=${oneFingerReaderGestureMode()} " +
            "surfaceActive=${(shell as? PlayerTouchShell)?.gestureSurfaceActive == true} expectedActive=$expected " +
            "externalMode=$externalMode speed=${speedLabel(prefs.speed)}"
    }

    private fun performSwipe(dx: Float, dy: Float, source: String = "touch") {
        val direction = PlayerGestureLogic.direction(dx, dy, dp(PlayerGestureLogic.SWIPE_THRESHOLD_DP).toFloat())
        if (direction == null) {
            ApkTester.gesture(this, "SWIPE_REJECTED",
                "source=$source dx=${dx.toInt()} dy=${dy.toInt()} reason=below ${PlayerGestureLogic.SWIPE_THRESHOLD_DP}dp threshold; ${gestureSettingsSummary()}")
            return
        }
        val serviceReady = service?.current != null
        val action = when (direction) {
            PlayerGestureDirection.RIGHT -> { service?.fastForward(); "Fast Forward" }
            PlayerGestureDirection.LEFT -> { service?.rewind(); "Rewind" }
            PlayerGestureDirection.UP -> if (externalMode) {
                getSystemService(AudioManager::class.java).adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, 0)
                "Volume Up"
            } else { service?.next(); "Next Track" }
            PlayerGestureDirection.DOWN -> if (externalMode) {
                getSystemService(AudioManager::class.java).adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, 0)
                "Volume Down"
            } else { service?.previous(); "Previous Track" }
        }
        if (source == "hover") lastHoverSwipeAt = android.os.SystemClock.uptimeMillis()
        ApkTester.gesture(this, "SWIPE_ACTION",
            "source=$source direction=$direction action=$action serviceReady=$serviceReady dx=${dx.toInt()} dy=${dy.toInt()}; ${gestureSettingsSummary()}")
    }

    private fun updateAdjustmentValues(
        axis: Int,
        dx: Float,
        dy: Float,
        startIndex: Int,
        startVolume: Int,
        previousSpeed: Float,
        previousVolume: Int,
        source: String
    ): Pair<Float, Int> {
        var nextSpeed = previousSpeed
        var nextVolume = previousVolume
        if (axis == 1) {
            val index = PlayerGestureLogic.speedPresetIndex(
                startIndex, dx, dp(48).toFloat(), speedPresets.size
            )
            val value = speedPresets[index]
            if (value != previousSpeed) {
                nextSpeed = value
                prefs.speed = value
                service?.setSpeed(value)
                ApkTester.gesture(this, "ADJUST_VALUE", "source=$source axis=SPEED value=${speedLabel(value)} dx=${dx.toInt()}")
            }
        } else if (axis == 2) {
            val audio = getSystemService(AudioManager::class.java)
            val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            val value = PlayerGestureLogic.volumeForDrag(startVolume, dy, dp(28).toFloat(), max)
            if (value != previousVolume) {
                nextVolume = value
                audio.setStreamVolume(AudioManager.STREAM_MUSIC, value, 0)
                ApkTester.gesture(this, "ADJUST_VALUE", "source=$source axis=VOLUME value=$value/$max dy=${dy.toInt()}")
            }
        }
        return nextSpeed to nextVolume
    }

    private fun announceAdjustment(axis: Int, source: String = "touch") {
        if (axis == 1) {
            val message = "Playback speed ${speedLabel(prefs.speed)}"
            speak(message)
            ApkTester.gesture(this, "ADJUST_RELEASE", "source=$source axis=SPEED final=${speedLabel(prefs.speed)} announcement=$message")
        } else if (axis == 2) {
            val audio = getSystemService(AudioManager::class.java)
            val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            val percent = audio.getStreamVolume(AudioManager.STREAM_MUSIC) * 100 / max
            val message = "Volume $percent percent"
            speak(message)
            ApkTester.gesture(this, "ADJUST_RELEASE", "source=$source axis=VOLUME final=$percent% announcement=$message")
        }
    }

    private fun startHoverAdjustment(dx: Float, dy: Float, elapsed: Long) {
        val axis = PlayerGestureLogic.adjustmentAxis(dx, dy)
        hoverAdjustmentAxis = if (axis == PlayerAdjustmentAxis.SPEED) 1 else 2
        hoverStartIndex = speedPresets.indices.minByOrNull { kotlin.math.abs(speedPresets[it] - prefs.speed) } ?: 2
        hoverLastSpeed = prefs.speed
        hoverStartVolume = getSystemService(AudioManager::class.java).getStreamVolume(AudioManager.STREAM_MUSIC)
        hoverLastVolume = hoverStartVolume
        hoverActionTaken = true
        suppressAccessibleClickUntil = android.os.SystemClock.uptimeMillis() + 700L
        ApkTester.gesture(this, "HOVER_ADJUST_START",
            "axis=$axis held=${elapsed}ms dx=${dx.toInt()} dy=${dy.toInt()} " +
                "startSpeed=${speedLabel(hoverLastSpeed)} startVolume=$hoverStartVolume; ${gestureSettingsSummary()}")
        val updated = updateAdjustmentValues(
            hoverAdjustmentAxis, dx, dy, hoverStartIndex, hoverStartVolume,
            hoverLastSpeed, hoverLastVolume, "hover"
        )
        hoverLastSpeed = updated.first
        hoverLastVolume = updated.second
    }

    private fun updateHoverAdjustment(dx: Float, dy: Float) {
        val updated = updateAdjustmentValues(
            hoverAdjustmentAxis, dx, dy, hoverStartIndex, hoverStartVolume,
            hoverLastSpeed, hoverLastVolume, "hover"
        )
        hoverLastSpeed = updated.first
        hoverLastVolume = updated.second
    }

    private fun handleAccessiblePlayerClick() {
        if (android.os.SystemClock.uptimeMillis() <= suppressAccessibleClickUntil) {
            suppressAccessibleClickUntil = 0L
            ApkTester.gesture(this, "ACCESSIBLE_CLICK_SUPPRESSED",
                "reason=double-tap-hold adjustment owns this interaction; ${gestureSettingsSummary()}")
            return
        }
        if (service?.isPlaying != true) ApkTester.expectPlaybackStart(this, "accessible Play/Pause")
        service?.toggle()
        ApkTester.gesture(this, "ACCESSIBLE_DOUBLE_TAP", "action=Play/Pause; ${gestureSettingsSummary()}")
    }

    /**
     * Jieshuo's double-tap-and-hold is exposed to apps as the accessibility LONG_CLICK
     * action. Arm the same continuous drag algorithm used by raw touch/hover, instead of
     * treating that gesture as the Play/Pause click.
     */
    private fun armAccessibilityHoldDrag(source: String) {
        if (!oneFingerReaderGestureMode() || screen != "player") {
            ApkTester.gesture(this, "ACCESSIBILITY_HOLD_DRAG_REJECTED",
                "source=$source reason=one-finger reader mode or Player surface is not active; ${gestureSettingsSummary()}")
            return
        }
        accessibilityLongDragArmed = true
        doubleTapHoldArmed = true
        val now = android.os.SystemClock.uptimeMillis()
        ApkTester.gesture(this, "ACCESSIBILITY_LONG_CLICK_RECEIVED",
            "source=$source; accessible node accepted LONG_CLICK; waiting for one-finger drag movement; ${gestureSettingsSummary()}")
        suppressAccessibleClickUntil = now + 2000L
        if (hoverTracking && hoverInputActive) {
            // Jieshuo is already delivering hover movement: keep this stream as owner.
            hoverLongDragArmed = true
            hoverDoubleTapCandidate = true
            hoverStartedAt = minOf(hoverStartedAt, now - PlayerGestureLogic.DOUBLE_TAP_HOLD_MS)
            touchGestureSuppressedByHover = true
        } else {
            // Do not fabricate a hover session. The first real HOVER_MOVE or raw MOVE
            // after LONG_CLICK will initialize and own the drag, avoiding double updates.
            hoverLongDragArmed = false
        }
        ApkTester.gesture(this, "ACCESSIBILITY_HOLD_DRAG_ARMED",
            "source=$source; wait for one-finger movement; right=speed up, left=speed down, up=volume up, down=volume down; ${gestureSettingsSummary()}")
    }

    private fun resetPlayerHoverTracking() {
        hoverTracking = false
        hoverActionTaken = false
        hoverDoubleTapCandidate = false
        hoverAdjustmentAxis = 0
        hoverLongDragArmed = false
        accessibilityLongDragArmed = false
        hoverInputActive = false
        hoverSuppressedByTouch = false
        touchGestureSuppressedByHover = false
    }

    private fun handlePlayerHover(event: android.view.MotionEvent) {
        val now = android.os.SystemClock.uptimeMillis()
        val previousHoverX = lastHoverX
        val previousHoverY = lastHoverY
        lastHoverX = event.x
        lastHoverY = event.y
        if (hoverSuppressedByTouch) {
            if (event.actionMasked == android.view.MotionEvent.ACTION_HOVER_EXIT) {
                hoverSuppressedByTouch = false
                hoverInputActive = false
            }
            ApkTester.gesture(this, "HOVER_SUPPRESSED",
                "reason=raw touch stream started first and owns this same gesture")
            return
        }
        when (event.actionMasked) {
            android.view.MotionEvent.ACTION_HOVER_ENTER -> {
                if (touchGestureInProgress) {
                    hoverSuppressedByTouch = true
                    hoverInputActive = false
                    hoverTracking = false
                    hoverActionTaken = true
                    ApkTester.gesture(this, "HOVER_SUPPRESSED",
                        "reason=raw touch DOWN arrived before HOVER_ENTER; raw touch owns this gesture")
                    return
                }
                hoverInputActive = true
                hoverTracking = true
                val forcedLongHold = accessibilityLongDragArmed
                val recentTouchAction = lastTouchGestureAt != 0L && now - lastTouchGestureAt in 0..500L
                hoverActionTaken = recentTouchAction
                hoverPendingLogged = false
                hoverAdjustmentAxis = 0
                hoverStartedAt = if (forcedLongHold) event.eventTime - PlayerGestureLogic.DOUBLE_TAP_HOLD_MS else event.eventTime
                hoverStartX = event.x
                hoverStartY = event.y
                hoverLongDragArmed = forcedLongHold
                val previousTapGap = if (lastTapUpTime > 0L) event.eventTime - lastTapUpTime else -1L
                hoverDoubleTapCandidate = forcedLongHold || (!recentTouchAction && oneFingerReaderGestureMode() && PlayerGestureLogic.isDoubleTapCandidate(
                    previousTapUpTime = lastTapUpTime,
                    currentDownTime = event.eventTime,
                    previousTapX = lastTapX,
                    previousTapY = lastTapY,
                    currentDownX = event.x,
                    currentDownY = event.y,
                    maxGapMs = PlayerGestureLogic.DOUBLE_TAP_WINDOW_MS,
                    maxDistancePx = dp(PlayerGestureLogic.DOUBLE_TAP_DISTANCE_DP).toFloat()
                ))
                lastTapUpTime = 0L
                if (touchGestureInProgress) {
                    touchGestureSuppressedByHover = true
                    ApkTester.gesture(this, "TOUCH_SUPPRESSED",
                        "reason=hover stream took ownership of the same screen-reader gesture")
                }
                if (recentTouchAction) {
                    ApkTester.gesture(this, "HOVER_SUPPRESSED",
                        "reason=matching raw-touch swipe/adjustment already executed within 500ms")
                }
                ApkTester.gesture(this, "HOVER_ENTER",
                    "doubleTapCandidate=$hoverDoubleTapCandidate previousTapGapMs=$previousTapGap recentTouchAction=$recentTouchAction " +
                        "x=${event.x.toInt()} y=${event.y.toInt()}; ${gestureSettingsSummary()}")
            }
            android.view.MotionEvent.ACTION_HOVER_MOVE -> {
                if (!hoverTracking) {
                    if (touchGestureInProgress) {
                        hoverSuppressedByTouch = true
                        hoverInputActive = false
                        ApkTester.gesture(this, "HOVER_SUPPRESSED",
                            "reason=raw touch stream was already active when HOVER_MOVE arrived")
                        return
                    }
                    hoverInputActive = true
                    hoverTracking = true
                    hoverPendingLogged = false
                    hoverAdjustmentAxis = 0
                    val forcedLongHold = accessibilityLongDragArmed
                    hoverStartedAt = if (forcedLongHold) event.eventTime - PlayerGestureLogic.DOUBLE_TAP_HOLD_MS else event.eventTime
                    hoverStartX = if (forcedLongHold && (previousHoverX != 0f || previousHoverY != 0f)) previousHoverX else event.x
                    hoverStartY = if (forcedLongHold && (previousHoverX != 0f || previousHoverY != 0f)) previousHoverY else event.y
                    hoverLongDragArmed = forcedLongHold
                    val previousTapGap = if (lastTapUpTime > 0L) event.eventTime - lastTapUpTime else -1L
                    val recentTouchAction = lastTouchGestureAt != 0L && now - lastTouchGestureAt in 0..500L
                    hoverActionTaken = recentTouchAction
                    hoverDoubleTapCandidate = forcedLongHold || (!recentTouchAction && oneFingerReaderGestureMode() &&
                        PlayerGestureLogic.isDoubleTapCandidate(
                            previousTapUpTime = lastTapUpTime,
                            currentDownTime = event.eventTime,
                            previousTapX = lastTapX,
                            previousTapY = lastTapY,
                            currentDownX = event.x,
                            currentDownY = event.y,
                            maxGapMs = PlayerGestureLogic.DOUBLE_TAP_WINDOW_MS,
                            maxDistancePx = dp(PlayerGestureLogic.DOUBLE_TAP_DISTANCE_DP).toFloat()
                        ))
                    lastTapUpTime = 0L
                    ApkTester.gesture(this, "HOVER_MOVE_WITHOUT_ENTER",
                        "trackingInitialized=true doubleTapCandidate=$hoverDoubleTapCandidate previousTapGapMs=$previousTapGap " +
                            "recentTouchAction=$recentTouchAction x=${event.x.toInt()} y=${event.y.toInt()}")
                }
                if (hoverInputActive) touchGestureSuppressedByHover = true
                val dx = event.x - hoverStartX
                val dy = event.y - hoverStartY
                val distance = maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy))
                val elapsed = event.eventTime - hoverStartedAt
                if (hoverAdjustmentAxis == 0 && hoverLongDragArmed &&
                    distance >= dp(PlayerGestureLogic.ADJUSTMENT_THRESHOLD_DP)) {
                    startHoverAdjustment(dx, dy, maxOf(elapsed, PlayerGestureLogic.DOUBLE_TAP_HOLD_MS))
                    hoverLongDragArmed = false
                    accessibilityLongDragArmed = false
                    ApkTester.gesture(this, "ACCESSIBILITY_HOLD_DRAG_STARTED", "source=hover dx=${dx.toInt()} dy=${dy.toInt()}; forced by LONG_CLICK action")
                }
                if (hoverAdjustmentAxis != 0) {
                    updateHoverAdjustment(dx, dy)
                } else {
                    if (hoverDoubleTapCandidate && PlayerGestureLogic.shouldCancelDoubleTapHoldForMovement(
                            doubleTapCandidate = true,
                            heldMs = elapsed,
                            distancePx = distance,
                            holdThresholdMs = PlayerGestureLogic.DOUBLE_TAP_HOLD_MS,
                            stationarySlopPx = dp(PlayerGestureLogic.DOUBLE_TAP_STATIONARY_SLOP_DP).toFloat()
                        )) {
                        hoverDoubleTapCandidate = false
                        ApkTester.gesture(this, "HOVER_ADJUST_HOLD_CANCELLED",
                            "reason=second tap moved before stationary hold elapsed=${elapsed}ms " +
                                "distance=${distance.toInt()}px; continuing as ordinary swipe")
                    }
                    val adjustmentReady = PlayerGestureLogic.shouldStartDoubleTapAdjustment(
                        oneFingerScreenReaderMode = true,
                        doubleTapCandidate = hoverDoubleTapCandidate,
                        heldMs = elapsed,
                        distancePx = distance,
                        holdThresholdMs = PlayerGestureLogic.DOUBLE_TAP_HOLD_MS,
                        movementThresholdPx = dp(PlayerGestureLogic.ADJUSTMENT_THRESHOLD_DP).toFloat()
                    )
                    if (adjustmentReady) {
                        startHoverAdjustment(dx, dy, elapsed)
                    } else if (!hoverDoubleTapCandidate && !hoverActionTaken &&
                        distance >= dp(PlayerGestureLogic.SWIPE_THRESHOLD_DP)) {
                        hoverActionTaken = true
                        lastHoverSwipeAt = now
                        lastHoverGestureAt = now
                        ApkTester.gesture(this, "HOVER_SWIPE_DETECTED",
                            "dx=${dx.toInt()} dy=${dy.toInt()} distance=${distance.toInt()}px pointerCount=${event.pointerCount}")
                        performSwipe(dx, dy, "hover")
                    } else if (!hoverActionTaken && !hoverPendingLogged &&
                        distance >= dp(PlayerGestureLogic.ADJUSTMENT_THRESHOLD_DP)) {
                        hoverPendingLogged = true
                        ApkTester.gesture(this, "HOVER_GESTURE_PENDING",
                            "reason=${if (hoverDoubleTapCandidate) "waiting for 350ms second-tap hold" else "waiting for 64dp swipe threshold"} " +
                                "elapsed=${elapsed}ms candidate=$hoverDoubleTapCandidate dx=${dx.toInt()} dy=${dy.toInt()}")
                    }
                }
            }
            android.view.MotionEvent.ACTION_HOVER_EXIT -> {
                if (hoverTracking) {
                    val dx = event.x - hoverStartX
                    val dy = event.y - hoverStartY
                    val distance = maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy))
                    val elapsed = event.eventTime - hoverStartedAt
                    if (hoverAdjustmentAxis == 0 && hoverLongDragArmed &&
                        distance >= dp(PlayerGestureLogic.ADJUSTMENT_THRESHOLD_DP)) {
                        startHoverAdjustment(dx, dy, maxOf(elapsed, PlayerGestureLogic.DOUBLE_TAP_HOLD_MS))
                        hoverLongDragArmed = false
                        accessibilityLongDragArmed = false
                    }
                    if (hoverAdjustmentAxis != 0) {
                        updateHoverAdjustment(dx, dy)
                        val axis = hoverAdjustmentAxis
                        hoverAdjustmentAxis = 0
                        announceAdjustment(axis, "hover")
                        suppressAccessibleClickUntil = now + 700L
                        lastHoverGestureAt = now
                    } else if (hoverDoubleTapCandidate &&
                        PlayerGestureLogic.shouldStartDoubleTapAdjustment(
                            oneFingerScreenReaderMode = true,
                            doubleTapCandidate = true,
                            heldMs = elapsed,
                            distancePx = distance,
                            holdThresholdMs = PlayerGestureLogic.DOUBLE_TAP_HOLD_MS,
                            movementThresholdPx = dp(PlayerGestureLogic.ADJUSTMENT_THRESHOLD_DP).toFloat()
                        )) {
                        startHoverAdjustment(dx, dy, elapsed)
                        updateHoverAdjustment(dx, dy)
                        val axis = hoverAdjustmentAxis
                        hoverAdjustmentAxis = 0
                        announceAdjustment(axis, "hover-exit")
                        suppressAccessibleClickUntil = now + 700L
                        lastHoverGestureAt = now
                        ApkTester.gesture(this, "HOVER_ADJUST_EXIT_FALLBACK",
                            "reason=movement was delivered only on HOVER_EXIT elapsed=${elapsed}ms dx=${dx.toInt()} dy=${dy.toInt()}")
                    } else if (!hoverActionTaken && !hoverDoubleTapCandidate &&
                        distance >= dp(PlayerGestureLogic.SWIPE_THRESHOLD_DP)) {
                        hoverActionTaken = true
                        lastHoverSwipeAt = now
                        lastHoverGestureAt = now
                        performSwipe(dx, dy, "hover-exit")
                        ApkTester.gesture(this, "HOVER_EXIT_SWIPE",
                            "elapsed=${elapsed}ms dx=${dx.toInt()} dy=${dy.toInt()} pointerCount=${event.pointerCount}")
                    } else if (hoverLongDragArmed) {
                        ApkTester.gesture(this, "ACCESSIBILITY_HOLD_DRAG_CANCELLED",
                            "source=hover reason=LONG_CLICK arrived but no drag movement reached ${PlayerGestureLogic.ADJUSTMENT_THRESHOLD_DP}dp")
                        hoverLongDragArmed = false
                        accessibilityLongDragArmed = false
                    } else if (!hoverActionTaken && !hoverDoubleTapCandidate && distance < dp(16) &&
                        elapsed <= PlayerGestureLogic.TAP_MAX_DURATION_MS) {
                        lastTapUpTime = event.eventTime
                        lastTapX = event.x
                        lastTapY = event.y
                        ApkTester.gesture(this, "HOVER_TAP_TRACKED",
                            "time=${event.eventTime} x=${event.x.toInt()} y=${event.y.toInt()}")
                    } else if (!hoverActionTaken && !hoverDoubleTapCandidate) {
                        ApkTester.gesture(this, "HOVER_EXIT_NO_ACTION",
                            "reason=below swipe threshold distance=${distance.toInt()}px threshold=${dp(PlayerGestureLogic.SWIPE_THRESHOLD_DP)}px " +
                                "elapsed=${elapsed}ms; ${gestureSettingsSummary()}")
                    }
                } else {
                    if (accessibilityLongDragArmed) {
                        ApkTester.gesture(this, "ACCESSIBILITY_HOLD_DRAG_CANCELLED",
                            "source=hover reason=LONG_CLICK arrived but no hover movement was forwarded")
                    } else {
                        ApkTester.gesture(this, "HOVER_EXIT_NO_TRACK", "reason=EXIT without ENTER or MOVE")
                    }
                    accessibilityLongDragArmed = false
                }
                hoverTracking = false
                hoverActionTaken = false
                hoverDoubleTapCandidate = false
                hoverPendingLogged = false
                hoverLongDragArmed = false
                accessibilityLongDragArmed = false
                hoverInputActive = false
            }
        }
    }

    private fun lockDrag(event: android.view.MotionEvent, dx: Float, dy: Float) {
        val axis = PlayerGestureLogic.adjustmentAxis(dx, dy)
        dragAxis = if (axis == PlayerAdjustmentAxis.SPEED) 1 else 2
        // Keep the original second-tap origin so the whole drag distance controls the value.
        dragStartIndex = speedPresets.indices.minByOrNull { kotlin.math.abs(speedPresets[it] - prefs.speed) } ?: 2
        dragLastSpeed = prefs.speed
        dragStartVolume = getSystemService(AudioManager::class.java).getStreamVolume(AudioManager.STREAM_MUSIC)
        dragLastVolume = dragStartVolume
        gestureConsumed = true
        suppressAccessibleClickUntil = android.os.SystemClock.uptimeMillis() + 700L
        lastTouchGestureAt = android.os.SystemClock.uptimeMillis()
        ApkTester.gesture(this, "ADJUST_START",
            "source=touch axis=$axis armedByDoubleTapHold=$doubleTapHoldArmed elapsed=${event.eventTime - dragStartTime}ms " +
                "dx=${dx.toInt()} dy=${dy.toInt()} startSpeed=${speedLabel(dragLastSpeed)} " +
                "startVolume=$dragStartVolume; ${gestureSettingsSummary()}")
        cancelChildren(event)
    }

    private fun handleDragAdjust(event: android.view.MotionEvent): Boolean {
        when (event.actionMasked) {
            android.view.MotionEvent.ACTION_MOVE -> {
                if (dragBlocked) {
                    ApkTester.gesture(this, "GESTURE_IGNORED", "reason=touch began on seek bar; ${gestureSettingsSummary()}")
                    return false
                }
                if (event.pointerCount != 1) {
                    ApkTester.gesture(this, "GESTURE_IGNORED", "reason=expected one pointer but received ${event.pointerCount}; ${gestureSettingsSummary()}")
                    return dragAxis != 0
                }
                gestureMoveCount++
                val dx = event.x - gestureDownX
                val dy = event.y - gestureDownY
                val dist = maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy))
                val elapsed = event.eventTime - dragStartTime
                if (dragAxis == 0) {
                    if (dragReader && accessibilityLongDragArmed &&
                        dist >= dp(PlayerGestureLogic.ADJUSTMENT_THRESHOLD_DP)) {
                        lockDrag(event, dx, dy)
                        accessibilityLongDragArmed = false
                        ApkTester.gesture(this, "ACCESSIBILITY_HOLD_DRAG_STARTED", "source=touch dx=${dx.toInt()} dy=${dy.toInt()}; forced by LONG_CLICK action")
                        return true
                    }
                    if (dragReader && PlayerGestureLogic.shouldCancelDoubleTapHoldForMovement(
                            doubleTapCandidate = doubleTapHoldArmed,
                            heldMs = elapsed,
                            distancePx = dist,
                            holdThresholdMs = PlayerGestureLogic.DOUBLE_TAP_HOLD_MS,
                            stationarySlopPx = dp(PlayerGestureLogic.DOUBLE_TAP_STATIONARY_SLOP_DP).toFloat()
                        )) {
                        doubleTapHoldArmed = false
                        ApkTester.gesture(this, "ADJUST_HOLD_CANCELLED",
                            "reason=second tap moved before stationary hold completed; continue as directional swipe " +
                                "elapsed=${elapsed}ms distance=${dist.toInt()}px slop=${dp(PlayerGestureLogic.DOUBLE_TAP_STATIONARY_SLOP_DP)}px")
                    }
                    if (dragReader) {
                        val adjustmentReady = PlayerGestureLogic.shouldStartDoubleTapAdjustment(
                            oneFingerScreenReaderMode = true,
                            doubleTapCandidate = doubleTapHoldArmed,
                            heldMs = elapsed,
                            distancePx = dist,
                            holdThresholdMs = PlayerGestureLogic.DOUBLE_TAP_HOLD_MS,
                            movementThresholdPx = dp(PlayerGestureLogic.ADJUSTMENT_THRESHOLD_DP).toFloat()
                        )
                        if (adjustmentReady) {
                            lockDrag(event, dx, dy)
                            return true
                        } else if (PlayerGestureLogic.shouldTreatAsDirectionalSwipe(
                                distancePx = dist,
                                swipeThresholdPx = dp(PlayerGestureLogic.SWIPE_THRESHOLD_DP).toFloat(),
                                doubleTapCandidate = doubleTapHoldArmed,
                                heldMs = elapsed,
                                holdThresholdMs = PlayerGestureLogic.DOUBLE_TAP_HOLD_MS
                            )) {
                            gestureConsumed = true
                            cancelChildren(event)
                            performSwipe(dx, dy, "touch-one-finger")
                            lastTouchGestureAt = android.os.SystemClock.uptimeMillis()
                            return true
                        } else if (dist >= dp(PlayerGestureLogic.ADJUSTMENT_THRESHOLD_DP) && !touchPendingLogged) {
                            touchPendingLogged = true
                            ApkTester.gesture(this, "GESTURE_PENDING",
                                "reason=${if (doubleTapHoldArmed) "waiting for 350ms second-tap hold" else "waiting for 64dp directional threshold"} " +
                                    "elapsed=${elapsed}ms doubleTapCandidate=$doubleTapHoldArmed dx=${dx.toInt()} dy=${dy.toInt()}")
                        }
                    } else if (!dragDecided) {
                        if (dist >= dp(16)) {
                            dragDecided = true
                            if (elapsed >= PlayerGestureLogic.NON_READER_ADJUST_HOLD_MS) lockDrag(event, dx, dy)
                        }
                    }
                    if (dragAxis == 0 && dragDecided && !dragReader && dist >= dp(PlayerGestureLogic.SWIPE_THRESHOLD_DP)) {
                        gestureConsumed = true
                        cancelChildren(event)
                        performSwipe(dx, dy, "touch")
                        lastTouchGestureAt = android.os.SystemClock.uptimeMillis()
                        return true
                    }
                    if (dragAxis == 0) return false
                }
                val updated = updateAdjustmentValues(
                    dragAxis, dx, dy, dragStartIndex, dragStartVolume,
                    dragLastSpeed, dragLastVolume, "touch"
                )
                dragLastSpeed = updated.first
                dragLastVolume = updated.second
                return true
            }
            android.view.MotionEvent.ACTION_UP -> {
                val axis = dragAxis
                if (axis != 0) {
                    dragAxis = 0
                    announceAdjustment(axis, "touch")
                    suppressAccessibleClickUntil = android.os.SystemClock.uptimeMillis() + 700L
                    lastTouchGestureAt = android.os.SystemClock.uptimeMillis()
                    doubleTapHoldArmed = false
                    accessibilityLongDragArmed = false
                    lastTapUpTime = 0L
                    return true
                }
                val dx = event.x - gestureDownX
                val dy = event.y - gestureDownY
                val distance = maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy))
                val elapsed = event.eventTime - dragStartTime
                if (dragReader && PlayerGestureLogic.shouldStartDoubleTapAdjustment(
                        oneFingerScreenReaderMode = true,
                        doubleTapCandidate = doubleTapHoldArmed,
                        heldMs = elapsed,
                        distancePx = distance,
                        holdThresholdMs = PlayerGestureLogic.DOUBLE_TAP_HOLD_MS,
                        movementThresholdPx = dp(PlayerGestureLogic.ADJUSTMENT_THRESHOLD_DP).toFloat()
                    )) {
                    lockDrag(event, dx, dy)
                    val updated = updateAdjustmentValues(
                        dragAxis, dx, dy, dragStartIndex, dragStartVolume,
                        dragLastSpeed, dragLastVolume, "touch-up-fallback"
                    )
                    dragLastSpeed = updated.first
                    dragLastVolume = updated.second
                    val adjustmentAxis = dragAxis
                    dragAxis = 0
                    announceAdjustment(adjustmentAxis, "touch-up-fallback")
                    suppressAccessibleClickUntil = android.os.SystemClock.uptimeMillis() + 700L
                    lastTouchGestureAt = android.os.SystemClock.uptimeMillis()
                    doubleTapHoldArmed = false
                    lastTapUpTime = 0L
                    return true
                }
                if (dragReader && PlayerGestureLogic.shouldTreatAsDirectionalSwipe(
                        distancePx = distance,
                        swipeThresholdPx = dp(PlayerGestureLogic.SWIPE_THRESHOLD_DP).toFloat(),
                        doubleTapCandidate = false,
                        heldMs = elapsed,
                        holdThresholdMs = PlayerGestureLogic.DOUBLE_TAP_HOLD_MS
                    )) {
                    gestureConsumed = true
                    performSwipe(dx, dy, "touch-one-finger-up")
                    lastTouchGestureAt = android.os.SystemClock.uptimeMillis()
                    ApkTester.gesture(this, "GESTURE_END", "result=directional-swipe dx=${dx.toInt()} dy=${dy.toInt()} elapsed=${elapsed}ms moves=$gestureMoveCount")
                    doubleTapHoldArmed = false
                    return true
                } else if (distance < dp(16) && elapsed <= PlayerGestureLogic.TAP_MAX_DURATION_MS) {
                    lastTapUpTime = event.eventTime
                    lastTapX = event.x
                    lastTapY = event.y
                    ApkTester.gesture(this, "TAP_TRACKED", "source=touch time=${event.eventTime} x=${event.x.toInt()} y=${event.y.toInt()} doubleTapHoldArmed=$doubleTapHoldArmed")
                } else if (distance < dp(PlayerGestureLogic.SWIPE_THRESHOLD_DP)) {
                    ApkTester.gesture(this, "GESTURE_IGNORED",
                        "reason=movement below swipe threshold and no completed adjustment dx=${dx.toInt()} dy=${dy.toInt()} " +
                            "distance=${distance.toInt()}px threshold=${dp(PlayerGestureLogic.SWIPE_THRESHOLD_DP)}px elapsed=${elapsed}ms")
                }
                doubleTapHoldArmed = false
                accessibilityLongDragArmed = false
                return false
            }
            android.view.MotionEvent.ACTION_CANCEL -> {
                ApkTester.gesture(this, "GESTURE_CANCEL", "axis=$dragAxis moves=$gestureMoveCount; ${gestureSettingsSummary()}")
                dragAxis = 0
                doubleTapHoldArmed = false
                accessibilityLongDragArmed = false
                lastTapUpTime = 0L
            }
        }
        return false
    }

    override fun dispatchTouchEvent(event: android.view.MotionEvent): Boolean {
        if (screen == "browse" && pendingRowFocus != null &&
            event.actionMasked == android.view.MotionEvent.ACTION_DOWN) {
            cancelPendingBrowseRowFocus("user started a new touch interaction in Browse")
        }
        if (screen == "player" && oneFingerReaderGestureMode() &&
            (hoverInputActive || touchGestureSuppressedByHover)) {
            if (event.actionMasked == android.view.MotionEvent.ACTION_DOWN) {
                touchGestureInProgress = true
                touchGestureSuppressedByHover = true
                ApkTester.gesture(this, "TOUCH_SUPPRESSED", "reason=Jieshuo hover stream is handling this same one-finger gesture")
            }
            if (event.actionMasked == android.view.MotionEvent.ACTION_UP ||
                event.actionMasked == android.view.MotionEvent.ACTION_CANCEL) {
                touchGestureInProgress = false
                touchGestureSuppressedByHover = false
                hoverSuppressedByTouch = false
                gestureConsumed = false
                dragAxis = 0
                doubleTapHoldArmed = false
            }
            return true
        }
        if (gestureConsumed && event.actionMasked != android.view.MotionEvent.ACTION_DOWN) {
            if (dragAxis != 0) handleDragAdjust(event)
            if (event.actionMasked == android.view.MotionEvent.ACTION_UP ||
                event.actionMasked == android.view.MotionEvent.ACTION_CANCEL) {
                gestureConsumed = false
                touchGestureInProgress = false
            }
            return true
        }
        if (screen == "player" && oneFingerReaderGestureMode() && accessibilityLongDragArmed &&
            event.actionMasked == android.view.MotionEvent.ACTION_MOVE && !touchGestureInProgress) {
            hoverSuppressedByTouch = true
            hoverInputActive = false
            hoverTracking = false
            hoverLongDragArmed = false
            touchGestureInProgress = true
            gestureDownX = lastHoverX.takeIf { it != 0f } ?: event.x
            gestureDownY = lastHoverY.takeIf { it != 0f } ?: event.y
            dragReader = true
            dragStartTime = event.eventTime - PlayerGestureLogic.DOUBLE_TAP_HOLD_MS
            dragStartIndex = speedPresets.indices.minByOrNull { kotlin.math.abs(speedPresets[it] - prefs.speed) } ?: 2
            dragStartVolume = getSystemService(AudioManager::class.java).getStreamVolume(AudioManager.STREAM_MUSIC)
            gestureMoveCount = 0
            gestureConsumed = false
            doubleTapHoldArmed = true
            ApkTester.gesture(this, "ACCESSIBILITY_HOLD_DRAG_MOVE_WITHOUT_DOWN",
                "source=touch initialized from LONG_CLICK; x=${gestureDownX.toInt()} y=${gestureDownY.toInt()}")
        }
        if (screen == "player" && prefs.str("controlBy", "controls_gestures") != "controls_only") {
            if (handleTwoFingerTap(event)) return true
            if (event.actionMasked == android.view.MotionEvent.ACTION_DOWN) {
                touchGestureInProgress = true
                gestureDownX = event.x
                gestureDownY = event.y
                gestureConsumed = false
                dragAxis = 0
                dragDecided = false
                touchPendingLogged = false
                dragReader = oneFingerReaderGestureMode()
                dragStartTime = event.eventTime
                gestureMoveCount = 0
                val previousTapGap = if (lastTapUpTime > 0L) event.eventTime - lastTapUpTime else -1L
                val previousTapDistance = if (lastTapUpTime > 0L)
                    kotlin.math.hypot((event.x - lastTapX).toDouble(), (event.y - lastTapY).toDouble()).toFloat()
                    else -1f
                doubleTapHoldArmed = dragReader && (accessibilityLongDragArmed || PlayerGestureLogic.isDoubleTapCandidate(
                    previousTapUpTime = lastTapUpTime,
                    currentDownTime = event.eventTime,
                    previousTapX = lastTapX,
                    previousTapY = lastTapY,
                    currentDownX = event.x,
                    currentDownY = event.y,
                    maxGapMs = PlayerGestureLogic.DOUBLE_TAP_WINDOW_MS,
                    maxDistancePx = dp(PlayerGestureLogic.DOUBLE_TAP_DISTANCE_DP).toFloat()
                ))
                lastTapUpTime = 0L
                dragBlocked = seekRef?.let { view ->
                    val rect = android.graphics.Rect()
                    view.visibility == View.VISIBLE && view.getGlobalVisibleRect(rect) &&
                        rect.contains(event.rawX.toInt(), event.rawY.toInt())
                } == true
                dragStartVolume = getSystemService(AudioManager::class.java).getStreamVolume(AudioManager.STREAM_MUSIC)
                val recentHoverGesture = lastHoverGestureAt != 0L &&
                    android.os.SystemClock.uptimeMillis() - lastHoverGestureAt in 0..500L
                ApkTester.gesture(this, "TOUCH_DOWN",
                    "x=${event.x.toInt()} y=${event.y.toInt()} downTime=${event.eventTime} action=${event.actionMasked} " +
                        "pointerCount=${event.pointerCount} oneFingerReaderMode=$dragReader " +
                        "doubleTapHoldArmed=$doubleTapHoldArmed previousTapGapMs=$previousTapGap " +
                        "previousTapDistancePx=${previousTapDistance.toInt()} recentHoverGesture=$recentHoverGesture " +
                        "source=${event.source} flags=${event.flags} metaState=${event.metaState} deviceId=${event.deviceId}; ${gestureSettingsSummary()}")
                if (recentHoverGesture) {
                    gestureConsumed = true
                    touchGestureSuppressedByHover = true
                    ApkTester.gesture(this, "TOUCH_SUPPRESSED",
                        "reason=matching hover gesture already handled within 500ms; duplicate touch path ignored")
                    return true
                }
            } else {
                val handled = handleDragAdjust(event)
                if (event.actionMasked == android.view.MotionEvent.ACTION_UP ||
                    event.actionMasked == android.view.MotionEvent.ACTION_CANCEL) touchGestureInProgress = false
                if (handled) return true
            }
            return super.dispatchTouchEvent(event)
        } else if (event.actionMasked == android.view.MotionEvent.ACTION_DOWN) {
            touchGestureInProgress = true
            gestureConsumed = false
            doubleTapHoldArmed = false
            dragAxis = 0
        }
        if (event.actionMasked == android.view.MotionEvent.ACTION_UP ||
            event.actionMasked == android.view.MotionEvent.ACTION_CANCEL) touchGestureInProgress = false
        return super.dispatchTouchEvent(event)
    }

    override fun dispatchGenericMotionEvent(event: android.view.MotionEvent): Boolean {
        if (screen == "browse" && event.actionMasked == android.view.MotionEvent.ACTION_HOVER_ENTER) {
            val lv = list
            if (lv != null) {
                var focusedRow: String? = null
                for (i in 0 until lv.childCount) {
                    val child = lv.getChildAt(i) ?: continue
                    val bounds = android.graphics.Rect()
                    if (child.getGlobalVisibleRect(bounds) && bounds.contains(event.rawX.toInt(), event.rawY.toInt())) {
                        val candidate = child.tag?.toString()
                        if (PlayerGestureLogic.isBrowseRowFocusTarget(screen, candidate)) focusedRow = candidate
                        break
                    }
                }
                // Remember the row the user actually explored. This only records state;
                // it never moves accessibility focus by itself.
                if (focusedRow != null) focusMemory = focusedRow
            }
            if (pendingRowFocus != null && !isHoverOverPendingBrowseRow(event)) {
                cancelPendingBrowseRowFocus("screen-reader focus moved away from the intended file/folder row")
            }
        }
        return super.dispatchGenericMotionEvent(event)
    }

    private fun setVideoFullScreen(enabled: Boolean) {
        val surface = videoSurface ?: return
        fullScreenVideo = enabled
        val column = surface.parent as? LinearLayout ?: return
        if (enabled) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            heading.parent.let { (it as? View)?.visibility = View.GONE }
            bottomControls?.visibility = View.GONE
            for (i in 0 until column.childCount) column.getChildAt(i).visibility = if (column.getChildAt(i) === surface) View.VISIBLE else View.GONE
            surface.layoutParams = LinearLayout.LayoutParams(-1, (body.height - body.paddingTop - body.paddingBottom).coerceAtLeast(dp(180)))
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        } else {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_VISIBLE
            (heading.parent as? View)?.visibility = View.VISIBLE
            bottomControls?.visibility = View.VISIBLE
            for (i in 0 until column.childCount) column.getChildAt(i).visibility = View.VISIBLE
            applyGestureOnlyVisibility()
            surface.layoutParams = LinearLayout.LayoutParams(-1, dp(230))
        }
    }
    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        if (fullScreenVideo) body.post {
            videoSurface?.layoutParams = LinearLayout.LayoutParams(-1, (body.height - body.paddingTop - body.paddingBottom).coerceAtLeast(dp(180)))
        }
    }
    private fun backToCaller() {
        if(exiting)return
        exiting=true;startupGeneration++;startupDone=null;pendingAction=null
        updates.detach()
        service?.let { it.onChange=null;it.pendingQueue=null;it.closePlayback() }
        stopService(Intent(this,PlaybackService::class.java))
        getSystemService(android.app.NotificationManager::class.java).cancel(PlaybackService.ID)
        exitWithCue { finish() }
    }
    private fun speedLabel(speed:Float):String=if(kotlin.math.abs(speed-1f)<0.001f)"Normal" else "${speed}x"
    private fun bindControl(control:Button?,label:String) {
        control ?: return
        if(control.text.toString()!=label)control.text=label
        if(control.contentDescription?.toString()!=label)control.contentDescription=label
    }
    private fun updatePlayer() {
        val s = service ?: return
        (s.current?.name ?: pendingTitle).let { name -> if (titleRef?.text?.toString() != name) titleRef?.text = name }
        val playLabel = if (s.isPlaying) "Pause" else "Play"
        playRef?.text = playLabel
        playRef?.contentDescription = playLabel
        val repeatLabel = "Repeat Media: ${if (prefs.bool("repeatMedia", false)) "ON" else "OFF"}"
        bindControl(repeatRef, repeatLabel)
        if (!seeking && android.os.SystemClock.elapsedRealtime()>seekHoldUntil) {
            seekRef?.max=s.duration
            seekRef?.progress=s.position
            timeRef?.text = "${time(s.position)} / ${time(s.duration)}"
        }
        seekRef?.isEnabled=s.canSeek
        sleepRef?.text = "Sleep Mode: ${if (s.sleepActive) "ON" else "OFF"}"
        bindControl(speedRef,"Playback Speed: ${speedLabel(s.speed)}")
        bindControl(boostRef,"Volume Boost: ${arrayOf("Normal", "1.5x", "2.0x", "3.0x")[s.boost]}")
        if (messageRef?.text?.toString() != s.message) messageRef?.text = s.message
    }
    private fun time(ms: Int): String {
        val seconds = (ms.coerceAtLeast(0) / 1000)
        return String.format(Locale.US, "%02d:%02d", seconds / 60, seconds % 60)
    }
    private fun playerBack() {
        service?.save()
        val playing = service?.current
        val savedBrowse = if (playerOriginKnown) playerBrowseReturnState ?: lastBrowseState
            ?: decodeBrowseReturnState(prefs.str("playerBrowseReturnState")) else null
        if (!externalMode && savedBrowse != null) {
            root = savedBrowse.root
            browsePath = savedBrowse.path
            mediaType = savedBrowse.mediaType
            mode = savedBrowse.mode
            query = savedBrowse.query
            browseParents.clear()
            browseParents.addAll(savedBrowse.parents)
            multi = false
            selected.clear()
            val currentLocation = playing?.location
            // Playback can move with Next/Previous. In this saved Browse session the active
            // queue belongs to the same source folder, so restore to the current item when
            // it is present there; otherwise fall back to the row originally played.
            val focusLocation = currentLocation ?: savedBrowse.focusedLocation
            focusMemory = focusLocation?.let { "row:$it" }
            pendingRowFocus = focusMemory
            pendingRowTopOffset = if (focusLocation == savedBrowse.focusedLocation) savedBrowse.focusedRowTop else null
            pendingRestoreFirstPosition = savedBrowse.firstVisiblePosition
            pendingRestoreFirstTop = savedBrowse.firstVisibleTop
            playerBrowseReturnState = null
            playerOriginKnown = false
            prefs.put("playerBrowseReturnState", "")
            ApkTester.gesture(this, "PLAYER_BACK_RESTORE",
                "mode=$mode mediaType=$mediaType parentDepth=${browseParents.size} focusRestored=${focusLocation != null} " +
                    "visiblePosition=${savedBrowse.firstVisiblePosition} visibleTop=${savedBrowse.firstVisibleTop} persistedSnapshotUsed=true")
            browseScreen()
            return
        }
        // Do not infer a return folder from the media file's disk parent: recursive
        // All Files results and document-provider URIs can point outside the active
        // browser context. The persisted browser path is the safe fallback.
        ApkTester.gesture(this, "PLAYER_BACK_NO_SNAPSHOT",
            "reason=no in-memory or serialized source-list snapshot; persistedFolderPresent=${prefs.str("folder").isNotEmpty()} " +
                "playingItemPresent=${playing != null}; restoring last saved browser folder")
        val folder = prefs.str("folder")
        if (folder.isNotEmpty()) {
            browsePath = folder; root = prefs.str("root", "/storage/emulated/0"); mediaType = prefs.str("mediaType", "audio"); mode = prefs.str("mode", "folders")
            query = ""; multi = false; selected.clear(); browseScreen()
        } else home()
    }
    private fun moreOptions() {
        val item = service?.current ?: return
        val status = mediaType == "statuses"
        val favorite = if (prefs.favorite(item)) "Remove from Favorite" else "Add to Favorite"
        val options = if (status) listOf("Share Status", "Save to Gallery")
        else if (externalMode) listOf("Share", favorite)
        else listOf("Share", "Delete", "Rename", favorite, "Move / Copy")
        choose(item.name, options, null, "More Options") { i ->
            when (options[i]) {
                "Share", "Share Status" -> if (status) statusShare(listOf(item)) else share(listOf(item))
                "Delete" -> confirmDelete(listOf(item))
                "Save to Gallery" -> saveGallery(listOf(item))
                favorite -> speak(if (prefs.toggleFavorite(item)) "Added to Favorites" else "Removed from Favorites")
                "Rename" -> rename(item)
                "Move / Copy" -> choose("Move or Copy", listOf("Move", "Copy"), null, "More Options > Move / Copy") { which ->
                    beginTransfer(listOf(item), which == 0, { playerScreen() })
                }
            }
        }
    }
    private fun openImage(item: MediaEntry) {
        choose(item.name, listOf("Open Image", "Share Status", "Save to Gallery", "Delete"), null, "Image options") { i ->
            when (i) {
                0 -> runCatching {
                    val uri = repo.shareUri(item)
                    startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, repo.mime(item.name)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
                }.onFailure(::error)
                1 -> statusShare(listOf(item))
                2 -> saveGallery(listOf(item))
                3 -> confirmDelete(listOf(item))
            }
        }
    }
    private fun shareSelected() {
        val chosen = entries.filter { it.location in selected && !it.directory }
        if (chosen.isEmpty()) { speak("Select files to share. Folders cannot be shared directly."); return }
        if (mediaType == "statuses") statusShare(chosen) else share(chosen)
    }
    private fun statusShare(items: List<MediaEntry>) {
        AlertDialog.Builder(this).setTitle("Share Status")
            .setMessage("Pick WhatsApp or WhatsApp Business, then choose My status inside that app. The app shares your media securely; publishing the status stays in your hands.")
            .setPositiveButton("WhatsApp") { _, _ -> share(items, "com.whatsapp") }
            .setNegativeButton("WhatsApp Business") { _, _ -> share(items, "com.whatsapp.w4b") }
            .show()
    }
    private fun share(items: List<MediaEntry>, pkg: String? = null) {
        if (items.isEmpty()) return
        runCatching {
            if (pkg != null) {
                @Suppress("DEPRECATION") try { packageManager.getPackageInfo(pkg, 0) } catch (e: PackageManager.NameNotFoundException) {
                    speak(if (pkg.endsWith("w4b")) "No WhatsApp Business Found" else "WhatsApp is not installed"); return
                }
            }
            val uris = ArrayList(items.map(repo::shareUri))
            val types = items.map { repo.mime(it.name) }.distinct()
            val major = types.map { it.substringBefore('/') }.distinct()
            val mime = if (types.size == 1) types[0] else if (major.size == 1) "${major[0]}/*" else "*/*"
            val i = Intent(if (uris.size == 1) Intent.ACTION_SEND else Intent.ACTION_SEND_MULTIPLE).apply {
                type = mime
                if (uris.size == 1) putExtra(Intent.EXTRA_STREAM, uris[0]) else putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                clipData = ClipData.newUri(contentResolver, items[0].name, uris[0]).apply { uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (pkg != null) setPackage(pkg)
            }
            if (pkg == null) startActivity(Intent.createChooser(i, "Share Files")) else {
                try { startActivity(i) } catch (e: ActivityNotFoundException) {
                    i.setPackage(null); startActivity(Intent.createChooser(i, "Share Files"))
                }
            }
        }.onFailure(::error)
    }
    private fun saveGallery(items: List<MediaEntry>) {
        workers.submit {
            var saved = 0; val errors = mutableListOf<String>()
            items.forEach { item -> runCatching { repo.saveGallery(item) }.onSuccess { saved++ }.onFailure { errors.add("${item.name}: ${it.message}") } }
            runOnUiThread {
                speak("$saved status(es) saved to Download/Saved Statuses")
                if (errors.isNotEmpty()) error(IllegalStateException(errors.joinToString("\n")))
            }
        }
    }
    private fun confirmDelete(items: List<MediaEntry>) {
        if (items.isEmpty()) { speak("No items selected"); return }
        val dialog = AlertDialog.Builder(this).setTitle("Confirm Deletion")
            .setMessage("Calculating size…").setPositiveButton("Yes", null).create()
        dialog.show()
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = false
        workers.submit {
            val size = items.sumOf { runCatching { repo.size(it) }.getOrDefault(0) }
            runOnUiThread {
                if (!dialog.isShowing || isFinishing || isDestroyed) return@runOnUiThread
                dialog.setMessage("Permanently delete ${items.size} selected item(s) (${MediaRepository.formatSize(size)})? Folder deletion includes every file and subfolder. This cannot be undone.")
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).apply {
                    isEnabled = true
                    setOnClickListener { dialog.dismiss(); deleteItems(items) }
                }
            }
        }
    }
    private fun deletionCompleted(removed:List<MediaEntry>,fromPlayer:Boolean) {
        sizeCache.clear()
        multi=false;selected.clear()
        if(removed.isNotEmpty()) {
            prefs.removeFavorites(removed.map { it.location })
            service?.removeDeleted(removed)
        }
        if(fromPlayer) { if(service?.current==null)pendingTitle="";updatePlayer() }
        else if(screen=="browse") {

            scanGeneration++;scanJob?.cancel(true)
            val gone=removed.map { it.location }.toSet()
            entries=entries.filterNot { it.location in gone }
            updateRows()
        }
    }
    private fun requestMutationAccess(item:MediaEntry,deleting:Boolean,problem:Throwable,resolved:MediaEntry=item,retry:()->Unit) {
        AppLog.record(this,if(deleting) "Delete permission" else "Rename permission",problem)
        if(problem !is SecurityException && problem !is IllegalStateException) {
            error(problem);return
        }
        if(editableOverrides.remove(item.location)!=null) {
            service?.resume();error(SecurityException("This provider did not allow editing the original file. Use its source app."));return
        }
        permissionEntry=item;permissionAction=retry
        try {
            if(Build.VERSION.SDK_INT==29 && problem is android.app.RecoverableSecurityException) {
                startIntentSenderForResult(problem.userAction.actionIntent.intentSender,EDIT_CONSENT,null,0,0,0);return
            }
            val uri=repo.mediaStoreUri(resolved)
            if(Build.VERSION.SDK_INT>=30 && uri!=null) {
                val consent=if(deleting)android.provider.MediaStore.createDeleteRequest(contentResolver,listOf(uri)) else android.provider.MediaStore.createWriteRequest(contentResolver,listOf(uri))
                if(deleting) {
                    val wasPlayer=screen=="player"
                    permissionAction={ repo.invalidate();deletionCompleted(listOf(item),wasPlayer) }
                } else editableOverrides[item.location]=item.copy(location=uri.toString())
                startIntentSenderForResult(consent.intentSender,EDIT_CONSENT,null,0,0,0);return
            }
        } catch(_:Exception) {  }

        runCatching {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                type=repo.mime(item.name);addCategory(Intent.CATEGORY_OPENABLE)
                if(android.provider.DocumentsContract.isDocumentUri(this@MainActivity,Uri.parse(item.location)))putExtra(android.provider.DocumentsContract.EXTRA_INITIAL_URI,Uri.parse(item.location))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
            },EDIT_DOCUMENT)
        }.onFailure(::error)
    }
    private fun deleteItems(items:List<MediaEntry>) {
        val fromPlayer=screen=="player"
        val currentRemoved=items.any { service?.contains(it)==true }
        if(currentRemoved)service?.suspendForDeletion()
        val folders=items.count { it.directory };val fileCount=items.size-folders
        val what=listOfNotNull(if(folders>0)"$folders folder${if(folders==1)"" else "s"}" else null,if(fileCount>0)"$fileCount file${if(fileCount==1)"" else "s"}" else null).joinToString(" and ")
        val col=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL;setPadding(dp(20),dp(16),dp(20),dp(16)) }
        val info=text("Deleting $what",16f)
        val bar=android.widget.ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal).apply { max=100;progress=0;contentDescription="Progress" }
        val percentView=text("0%",16f).apply { gravity=Gravity.CENTER }
        val cancelFlag=java.util.concurrent.atomic.AtomicBoolean(false)
        val cancel=button("Cancel",false) {}
        cancel.setOnClickListener { cancelFlag.set(true);cancel.isEnabled=false;cancel.text="Cancelling…" }
        col.addView(info);col.addView(bar);col.addView(percentView);col.addView(cancel)
        val dialog=AlertDialog.Builder(this).setView(col).create()
        dialog.setCanceledOnTouchOutside(false);dialog.setOnCancelListener { cancelFlag.set(true) }
        dialog.show();speak("Deleting $what")
        workers.submit {
            val removed=mutableListOf<MediaEntry>();var denied:Triple<MediaEntry,Throwable,MediaEntry>?=null
            val total=items.sumOf { runCatching { repo.countFiles(it) }.getOrDefault(1) }.coerceAtLeast(1)
            var done=0;var lastPercent=-1
            fun show() {
                val percent=(done*100/total).coerceIn(0,100)
                if(percent==lastPercent)return
                lastPercent=percent
                runOnUiThread { if(dialog.isShowing) { bar.progress=percent;percentView.text="$percent%" } }
            }
            for(item in items) {
                if(cancelFlag.get())break
                runOnUiThread { if(dialog.isShowing)info.text="Deleting ${item.name}" }
                val editable=editableOverrides[item.location] ?: runCatching { repo.resolveMutationEntry(repo.editableEntry(item)) }.getOrDefault(item)
                try {
                    val ok=repo.deleteWithProgress(editable,{ cancelFlag.get() }) { done++;show() }
                    if(ok)removed.add(item) else if(!cancelFlag.get() && denied==null)denied=Triple(item,SecurityException("Delete access required"),editable)
                } catch(e:Exception) { AppLog.record(this,"Delete",e);if(denied==null)denied=Triple(item,e,editable) }
            }
            repo.invalidate()
            val cancelled=cancelFlag.get()
            runOnUiThread {
                if(dialog.isShowing)dialog.dismiss()
                if(removed.isNotEmpty())deletionCompleted(removed,fromPlayer)
                if(cancelled)speak("Cancelled. ${removed.size} of ${items.size} item(s) deleted.")
                else if(removed.isNotEmpty())speak("${removed.size} item(s) deleted")
                val failure=denied
                if(failure!=null)requestMutationAccess(failure.first,true,failure.second,failure.third) { deleteItems(listOf(failure.first)) }
                else if(removed.isEmpty() && currentRemoved)service?.resume()
            }
        }
    }
    private fun performRename(item:MediaEntry,full:String,dialog:AlertDialog?=null) {
        workers.submit {
            val editable=editableOverrides[item.location] ?: runCatching { repo.resolveMutationEntry(repo.editableEntry(item)) }.getOrDefault(item)
            try {
                if(repo.duplicateExists(editable,full))throw DuplicateNameException()
                val replacement=repo.rename(editable,full)
                runOnUiThread {
                    dialog?.dismiss();prefs.renameFavorite(item.location,replacement)
                    service?.replaceEntry(item,replacement)
                    if(screen=="browse")loadEntries() else updatePlayer()
                }
            } catch(e:DuplicateNameException) {
                AppLog.record(this,"Rename",e)
                runOnUiThread { Toast.makeText(this,"Cannot rename this file. Already one file is present.",Toast.LENGTH_LONG).show() }
            } catch(e:Exception) {
                runOnUiThread { requestMutationAccess(item,false,e,editable) { performRename(item,full,dialog) } }
            }
        }
    }
    private fun rename(item:MediaEntry) {
        val f=File(item.name)
        val input=EditText(this).apply { setSingleLine(true);setText(f.nameWithoutExtension);selectAll();contentDescription="New file name without extension" }
        val d=AlertDialog.Builder(this).setTitle("Rename File").setView(input).setPositiveButton("Yes",null).create()
        d.setOnShowListener { d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val name=input.text.toString().trim()
            if(name.isBlank() || name.contains('/') || name.contains('\\'))input.error="Enter a valid file name"
            else performRename(item,name+(if(f.extension.isEmpty()) "" else ".${f.extension}"),d)
        } }
        d.show()
    }

    private fun transferSelected(move: Boolean) {
        val chosenFolders = entries.filter { it.location in selected && it.directory }
        val inFolders = expandFolders(chosenFolders)
        val chosen = entries.filter { it.location in selected && !it.directory } + inFolders.map { it.first }
        if (chosen.isEmpty()) { speak("Select files or folders with files to ${if (move) "move" else "copy"}."); return }
        beginTransfer(chosen, move, { browseScreen() }, inFolders.associate { it.first.location to it.second }, chosenFolders)
    }

    private var destRel = emptyMap<String, String>()
    private var destFolders = emptyList<MediaEntry>()
    private fun beginTransfer(items: List<MediaEntry>, move: Boolean, back: () -> Unit, rel: Map<String, String> = emptyMap(), folders: List<MediaEntry> = emptyList()) {
        val files = items.filterNot { it.directory }
        if (files.isEmpty()) { speak("Select files. Folders cannot be moved or copied directly."); return }
        destItems = files; destMove = move; destReturn = back; destRel = rel; destFolders = folders
        destType = if (files.any(repo::isVideo)) "video" else "audio"
        pickStorage(if (move) "Move To" else "Copy To", null) { path ->
            destRoot = path; destPath = path; destParents.clear(); destScreen()
        }
    }
    private fun destScreen() {
        val verb = if (destMove) "Move" else "Copy"
        makeScreen("$verb To", "dest") { destBack() }
        val path = destPath; val type = destType
        body.addView(text(path, 12f))
        val status = text("Scanning…", 13f).apply {
            if (Build.VERSION.SDK_INT >= 19) accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        body.addView(status)
        val folders = mutableListOf<MediaEntry>()
        val adapter = object : ArrayAdapter<MediaEntry>(this, android.R.layout.simple_list_item_1, folders) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val view = super.getView(position, convertView, parent)
                val item = getItem(position) ?: return view
                if (view is TextView) {
                    view.text = item.name; view.textSize = 16f; view.setTextColor(Color.rgb(26, 46, 58)); view.minHeight = dp(56)
                }
                view.contentDescription = "Folder, " + item.name
                view.tag = "row:" + item.location
                return view
            }
        }
        val lv = ListView(this).apply { isFastScrollEnabled = true; tag = "dest-list"; this.adapter = adapter }
        body.addView(lv, LinearLayout.LayoutParams(-1, 0, 1f))
        lv.setOnItemClickListener { _, _, position, _ ->
            val folder = folders.getOrNull(position) ?: return@setOnItemClickListener
            ApkTester.used(this, "$verb To: open a folder")
            destParents.add(destPath); destPath = folder.location; destScreen()
        }
        body.addView(button("$verb Here") { startTransfer() }.apply {
            contentDescription = "$verb Here, ${destItems.size} file${if (destItems.size == 1) "" else "s"} selected, ${MediaRepository.formatSize(destItems.sumOf { it.size.coerceAtLeast(0) })}"
        })
        workers.submit {
            runCatching { repo.sorted(repo.list(path, type, false).filter { it.directory }, prefs.str("sort", "A-Z")) }
                .onSuccess { found -> runOnUiThread {
                    if (screen == "dest" && destPath == path) {
                        folders.clear(); folders.addAll(found); adapter.notifyDataSetChanged()
                        status.text = if (found.isEmpty()) "No folders here" else "${found.size} folders"
                    }
                } }
                .onFailure { e -> runOnUiThread {
                    if (screen == "dest" && destPath == path) { status.text = "No folders here"; error(e) }
                } }
        }
    }
    private fun cleanEmptyDirs(d: File) {
        d.listFiles()?.filter { it.isDirectory }?.forEach { cleanEmptyDirs(it) }
        if (d.listFiles().isNullOrEmpty()) d.delete()
    }
    private fun hasAnyFile(loc: String): Boolean = repo.children(loc).any { !it.directory || hasAnyFile(it.location) }

    private fun removeEmptyFolder(f: MediaEntry) {
        if (f.location.startsWith("/")) cleanEmptyDirs(File(f.location))
        else runCatching { if (!hasAnyFile(f.location)) repo.delete(f) }
    }
    private fun destBack() {
        if (destParents.isNotEmpty()) { destPath = destParents.removeAt(destParents.lastIndex); destScreen() }
        else destReturn()
    }

    private fun startTransfer() {
        val files = destItems; val move = destMove; val folder = File(destPath)
        val label = if (move) "Moving" else "Copying"
        if (!destPath.startsWith("/") || !folder.isDirectory) { error(IllegalStateException("The destination folder is not available.")); return }
        if (!folder.canWrite()) {
            AppLog.record(this, "Move or Copy", SecurityException("No permission to write to this folder. All Files Access is needed."))
            AlertDialog.Builder(this).setTitle("Cannot write here")
                .setMessage("Android has not allowed Swift Player to write to this folder. Turn on All Files Access in Permission Manager, then try again.")
                .setPositiveButton("Permission Manager") { _, _ -> accessMenu() }.setNegativeButton("Close", null).show()
            return
        }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(16), dp(20), dp(16)) }
        val nameView = text(files.first().name, 16f).apply { contentDescription = "$label ${files.first().name}" }
        val bar = android.widget.ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply { max = 100; progress = 0; contentDescription = "Progress" }
        val percentView = text("0%", 16f).apply { gravity = Gravity.CENTER }
        val cancelFlag = java.util.concurrent.atomic.AtomicBoolean(false)
        val cancel = button("Cancel", false) {}
        cancel.setOnClickListener { cancelFlag.set(true); cancel.isEnabled = false; cancel.text = "Cancelling…" }
        val loose = files.count { destRel[it.location] == null }
        val summary = (if (destFolders.isNotEmpty()) (if (destFolders.size == 1) "$label folder ${destFolders[0].name}" else "$label ${destFolders.size} folders") +
            " with ${files.size - loose} file${if (files.size - loose == 1) "" else "s"} inside" + (if (loose > 0) ", and $loose more file${if (loose == 1) "" else "s"}" else "")
            else "$label ${files.size} file${if (files.size == 1) "" else "s"}") + ", ${MediaRepository.formatSize(files.sumOf { it.size.coerceAtLeast(0) })}"
        val summaryView = text(summary, 16f).apply { contentDescription = summary }
        col.addView(summaryView); col.addView(nameView); col.addView(bar); col.addView(percentView); col.addView(cancel)
        val dialog = AlertDialog.Builder(this).setView(col).create()
        dialog.setCanceledOnTouchOutside(false)
        dialog.setOnCancelListener { cancelFlag.set(true) }
        dialog.show()
        speak("$label ${files.size} file${if (files.size == 1) "" else "s"}")
        val wasFavorite = files.filter { prefs.favorite(it) }.map { it.location }.toSet()
        val playing = if (move) files.firstOrNull { service?.contains(it) == true } else null
        val resumeAt = if (playing != null) service?.position ?: 0 else 0
        val wasPlaying = playing != null && service?.isPlaying == true
        if (playing != null) service?.suspendForDeletion()
        val total = files.sumOf { it.size.coerceAtLeast(0) }
        transferWorker.submit {
            val done = mutableListOf<Pair<MediaEntry, MediaEntry>>()
            val leftovers = mutableListOf<MediaEntry>()
            val failures = mutableListOf<String>()
            var finishedBytes = 0L
            var lastPercent = -1
            fun show(percent: Int) {
                if (percent == lastPercent) return
                lastPercent = percent
                runOnUiThread { if (dialog.isShowing) { bar.progress = percent; percentView.text = "$percent% • ${MediaRepository.formatSize(total * percent / 100)} of ${MediaRepository.formatSize(total)}" } }
            }
            for ((index, item) in files.withIndex()) {
                if (cancelFlag.get()) break
                runOnUiThread { nameView.text = item.name; nameView.contentDescription = "$label ${item.name}" }
                try {
                    val itemFolder = destRel[item.location]?.let { File(folder, it).apply { mkdirs() } } ?: folder
                    val result = repo.transfer(item, itemFolder, move, { cancelFlag.get() }) { bytes ->
                        val percent = if (total > 0) ((finishedBytes + bytes.coerceAtMost(item.size)) * 100 / total).toInt()
                            else ((index + (if (item.size > 0) bytes.toDouble() / item.size else 0.0)) * 100 / files.size).toInt()
                        show(percent.coerceIn(0, 100))
                    }
                    finishedBytes += item.size.coerceAtLeast(0)
                    done.add(item to result.entry)
                    if (move && !result.sourceRemoved) leftovers.add(item)
                    show(if (total > 0) (finishedBytes * 100 / total).toInt().coerceIn(0, 100) else ((index + 1) * 100 / files.size))
                } catch (e: MediaRepository.TransferCancelledException) {
                    break
                } catch (e: Exception) {
                    AppLog.record(this, "Move or Copy", e)
                    failures.add("${item.name}: ${e.message ?: e.javaClass.simpleName}")
                }
            }
            runOnUiThread {
                if (dialog.isShowing) dialog.dismiss()
                if (isDestroyed || isFinishing) return@runOnUiThread
                repo.invalidate()
                if (move) {
                    done.forEach { (old, new) ->
                        prefs.removeFavorite(old.location)
                        if (old.location in wasFavorite) prefs.toggleFavorite(new)
                        if (playing != null && old.location == playing.location) service?.replaceEntryAt(old, new, resumeAt, wasPlaying)
                        else service?.replaceEntryAt(old, new, 0, false)
                    }
                    if (playing != null && done.none { it.first.location == playing.location }) service?.replaceEntryAt(playing, playing, resumeAt, wasPlaying)
                }
                if (move && failures.isEmpty() && !cancelFlag.get()) destFolders.forEach { removeEmptyFolder(it) }
                val past = if (move) "moved" else "copied"
                val where = if (destPath == destRoot) "the top folder" else folder.name
                speak(if (cancelFlag.get()) "Cancelled. ${done.size} of ${files.size} file(s) $past." else "${done.size} file(s) $past to $where")
                multi = false; selected.clear()
                destReturn()
                if (failures.isNotEmpty()) error(IllegalStateException(failures.joinToString("\n")))
                if (leftovers.isNotEmpty()) deleteItems(leftovers)
            }
        }
    }
    private fun settingsMenu() {
        makeScreen("Settings", "settings")
        val col = scroll()
        col.addView(button("Audio Settings") { audioSettings() })
        col.addView(button("WhatsApp Manager") { whatsAppManager() })
        toggle(col, "Multi-Select Mode", "multiSelect")
        col.addView(button("Permission Manager") { accessMenu() })
        toggle(col, "Check Automatic Update", "autoUpdate")
        val sounds=android.widget.CheckBox(this).apply {
            text="Startup sound while opening the app";tag="app-sounds"
            isChecked=prefs.bool("playAppSounds",true)
            setOnCheckedChangeListener { _,checked -> prefs.put("playAppSounds",checked) }
        }
        col.addView(sounds,LinearLayout.LayoutParams(-1,-2))
        col.addView(button("About") { about() })
    }
    private fun onOff(value: Boolean) = if (value) "ON" else "OFF"
    private fun openAppInfo() {
        runCatching { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))) }.onFailure(::error)
    }
    private fun controlModeLabel(): String = when (prefs.str("controlBy", "controls_gestures")) {
        "controls_only" -> "Show Controls"
        "gestures_only" -> "Hide Controls and Use Only with Gestures"
        else -> "Show Controls and Gestures"
    }
    private fun audioSettings() {
        makeScreen("Audio Settings", "audioSettings") { settingsMenu() }
        val col = scroll()
        col.addView(button("Fast Forward and Rewind: ${prefs.ff / 1000} Seconds") { durationMenu() }.apply { tag="duration-setting" })
        col.addView(button("Select Control By: ${controlModeLabel()}") {
            choose("Select Control By", listOf("Show Controls and Gestures", "Show Controls", "Hide Controls and Use Only with Gestures")) { index ->
                val mode = listOf("controls_gestures", "controls_only", "gestures_only")[index]
                prefs.put("controlBy", mode)
                audioSettings()
            }
        }.apply { tag = "control-by-setting" })
        toggle(col, "Use One Finger Gestures (Only for Jieshuo Screen Reader)", "gestureNoReader", false) {
            refreshBuiltInTouchSurface()
        }
        toggle(col, "Use Player's Own Touch System (Screen Reader Stays ON)", "autoTouchBypass", false) { enabled ->
            refreshBuiltInTouchSurface()
            if (enabled) {
                Toast.makeText(this, "Built-in player gestures enabled. No extra Accessibility permission is needed.", Toast.LENGTH_LONG).show()
            }
        }
        col.addView(text("With Gesture-Only, One Finger Gestures and the player's own touch system ON, Jieshuo stays ON. A normal one-finger swipe right=Fast Forward, left=Rewind, up=Next Track, down=Previous Track. For adjustment, double-tap and hold the second tap, then drag right=raise speed, left=lower speed, up=raise media volume, down=lower media volume; values follow finger movement and are announced on release. The player surface stays visually blank; a normal double-tap activates Play/Pause. Leaving the player or opening another window restores the normal screen-reader interface.", 13f))
        toggle(col, "Background Playback", "background")
        toggle(col, "Auto Play Next File", "autoPlay")
        col.addView(android.widget.CheckBox(this).apply {
            tag = "separate-history"; text = "Keep Open with history separate from Player history"; textSize = 16f; minHeight = dp(58)
            isChecked = prefs.bool("separateHistory", false)
            setOnCheckedChangeListener { _, checked -> prefs.put("separateHistory", checked); ApkTester.used(this@MainActivity, "Setting: Separate history ${if (checked) "On" else "Off"}") }
        }, LinearLayout.LayoutParams(-1, -2))
        col.addView(button("Playback Speed: ${speedLabel(prefs.speed)}") { speedMenu() }.apply { tag = "speed-setting" })
        toggle(col, "Use Default Playback Speed", "useDefaultSpeed", false)
        toggle(col, "Show Playback Speed on Player", "showSpeed")
        toggle(col, "Repeat Media", "showRepeatMedia", false) { enabled ->
            if (!enabled) prefs.put("repeatMedia", false)
            if (screen == "player") playerScreen()
        }
        col.addView(button("Set Sleep Timer Duration") { sleepDialog() })
        toggle(col, "Show Volume Boost on Player", "showBoost")
        toggle(col, "Show Sleep Timer on Player", "showSleep")
        val bypassRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; tag = "bypass-row" }
        val desc = text("Bypass Bluetooth",16f).apply { tag = "bypass-description" }
        val channel = button(PlayerAudioChannels.label(prefs.str("bypassChannel","auto"))) { }.apply { tag = "bypass-channel" }
        channel.setOnClickListener {
            choose("Audio Channel", PlayerAudioChannels.choices.map { it.second }) { i ->
                val key = PlayerAudioChannels.choices[i].first
                prefs.put("bypassChannel",key); channel.text = PlayerAudioChannels.label(key); channel.contentDescription = channel.text
                service?.reloadAudioChannel()
            }
        }
        val toggle = Switch(this).apply { tag = "toggle:bypass"; contentDescription = "Bypass Bluetooth"; isChecked = prefs.bool("bypass",false); minHeight = dp(58) }
        toggle.setOnCheckedChangeListener { _, enabled ->
            prefs.put("bypass",enabled)
            if (enabled && Build.VERSION.SDK_INT >= 31 && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED)
                requestPermissions(arrayOf(Manifest.permission.BLUETOOTH_CONNECT), REQUEST_PERMISSIONS)
            service?.reloadAudioChannel()
        }
        bypassRow.addView(desc, LinearLayout.LayoutParams(0,-2,1f))
        bypassRow.addView(toggle, LinearLayout.LayoutParams(-2,-2))
        bypassRow.addView(channel, LinearLayout.LayoutParams(0,-2,1f))
        col.addView(bypassRow)
        col.addView(text("Bluetooth Bypass keeps this player's media on the connected Bluetooth device when Android allows it. A screen reader controls its own speech output; select Phone speaker in its audio settings if available. This app cannot force another app's output.", 13f))
    }
    private fun whatsAppManager() {
        makeScreen("WhatsApp Manager", "whatsAppManager") { settingsMenu() }
        val col = scroll()
        toggle(col,"Show WhatsApp Media in Main Menu","showWhatsApp")
        toggle(col, "Show WhatsApp Official", "waOfficial")
        for ((name, key) in listOf("Audio" to "audio", "Video" to "video", "Voice Notes" to "voice", "Statuses" to "statuses"))
            toggle(col, "WhatsApp $name", "wa_official_$key")
        toggle(col, "Show WhatsApp Business", "waBusiness")
        for ((name, key) in listOf("Audio" to "audio", "Video" to "video", "Voice Notes" to "voice", "Statuses" to "statuses"))
            toggle(col, "WhatsApp Business $name", "wa_business_$key")
        toggle(col, "Show WhatsApp Voice Notes in All Files", "voiceNotesInAll")
        toggle(col, "Show Images in Status Folder", "statusImages")
        toggle(col, "Show Videos in Status Folder", "statusVideos")
    }
    private fun durationMenu() {
        val values=prefs.durations.toMutableList()
        val rows=mutableListOf<String>()
        fun refill() { rows.clear();rows.addAll(values.map { "${it/1000} Seconds" });rows.add("Add Custom Duration…") }
        refill()
        val adapter=ArrayAdapter(this,android.R.layout.simple_list_item_1,rows)
        val lv=ListView(this).apply { this.adapter=adapter }
        val d=AlertDialog.Builder(this).setTitle("FF/RW Duration • Long-press to delete").setView(lv).create()
        fun selected(duration:Long) {
            prefs.ff=duration
            (findTagged(shell,"duration-setting") as? Button)?.apply { text="Fast Forward and Rewind: ${duration/1000} Seconds";contentDescription=text }
        }
        lv.setOnItemClickListener { _,_,index,_->
            if(index==values.size) {
                val field=EditText(this).apply { hint="Seconds, e.g. 25";inputType=InputType.TYPE_CLASS_NUMBER }
                val add=AlertDialog.Builder(this).setTitle("Enter Custom Duration").setView(field).setPositiveButton("Set",null).create()
                add.setOnShowListener { add.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                    val seconds=field.text.toString().toLongOrNull()
                    if(seconds==null || seconds<=0 || seconds>Int.MAX_VALUE/1000)field.error="Enter a positive duration"
                    else {
                        if(!values.contains(seconds*1000))values.add(seconds*1000)
                        prefs.durations=values.toList();selected(seconds*1000);refill();adapter.notifyDataSetChanged()
                        add.getButton(AlertDialog.BUTTON_POSITIVE).announceForAccessibility("Set to $seconds seconds")
                    }
                } }
                add.show()
            } else { selected(values[index]);lv.getChildAt(index-lv.firstVisiblePosition)?.announceForAccessibility("${values[index]/1000} seconds selected") }
        }
        lv.setOnItemLongClickListener { _,_,index,_->
            if(index<values.size)AlertDialog.Builder(this).setTitle("Delete Duration?").setPositiveButton("Delete") { _,_->
                values.removeAt(index);prefs.durations=values.toList();selected(10000);refill();adapter.notifyDataSetChanged()
            }.show()
            true
        }
        d.show()
    }
    private fun speedMenu() {
        val values = floatArrayOf(0.5f, 0.8f, 1f, 1.25f, 1.5f, 1.75f, 2f, 2.5f, 2.75f, 3f, 3.5f, 3.75f, 4f)
        val labels = values.map { speedLabel(it)+(if(kotlin.math.abs(it-prefs.speed)<0.01f)" (Active)" else "") }
        choose("Playback Speed", labels) { i ->
            prefs.speed=values[i];service?.setSpeed(values[i])
            if (screen == "audioSettings") prefs.raw.edit().putFloat("defaultSpeed", values[i]).apply()
            bindControl(speedRef,"Playback Speed: ${speedLabel(values[i])}")
            speak("Playback speed ${speedLabel(values[i])}")
            if (screen == "audioSettings") (findTagged(shell, "speed-setting") as? Button)?.apply {
                text = "Playback Speed: ${speedLabel(values[i])}"; contentDescription = text
            } else updatePlayer()
        }
    }
    private fun sleepDialog() {
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(12), dp(20), dp(12)) }
        val fields = listOf("Hours", "Minutes", "Seconds").map { hint ->
            EditText(this).apply { this.hint = hint; contentDescription = hint; inputType = InputType.TYPE_CLASS_NUMBER; col.addView(this) }
        }
        val d = AlertDialog.Builder(this).setTitle("Sleep Timer Manager").setView(col).setPositiveButton("Set Timer", null).create()
        d.setOnShowListener {
            d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val values = fields.map { if (it.text.isBlank()) 0L else it.text.toString().toLongOrNull() ?: -1L }
                if (values.any { it < 0 || it > 1000000 }) { fields[0].error = "Invalid duration"; return@setOnClickListener }
                val total = (values[0] * 3600 + values[1] * 60 + values[2]) * 1000
                if (total <= 0) { fields[0].error = "Enter a positive duration"; return@setOnClickListener }
                prefs.put("sleepDuration", total); service?.setSleep(true); speak("Sleep timer on for ${total / 1000} seconds"); d.dismiss()
                if (screen == "player") updatePlayer()
            }
        }; d.show()
    }
    private fun whatsAppMenu() {
        if (screen == "browse") home()
        val apps = mutableListOf<Pair<String, Boolean>>()
        if (prefs.bool("waOfficial")) apps.add("WhatsApp" to false)
        if (prefs.bool("waBusiness")) apps.add("WhatsApp Business" to true)
        choose("WhatsApp Media", apps.map { it.first }) { whatsAppCategories(apps[it].second) }
    }
    private fun whatsAppCategories(business: Boolean) {
        if (screen == "browse") home()
        val prefix = if (business) "WhatsApp Business" else "WhatsApp"
        val setting = if (business) "business" else "official"
        val cats = listOf(Triple("Audio", "audio", 0), Triple("Voice Notes", "voice", 1), Triple("Video", "video", 2), Triple("Statuses", "statuses", 3))
            .filter { prefs.bool("wa_${setting}_${it.second}") }
        choose(prefix, cats.map { "$prefix ${it.first}" }, { whatsAppMenu() }) { i ->
            openWhatsAppCategory(business, cats[i].third, if (business) "com.whatsapp.w4b" else "com.whatsapp", prefix)
        }
    }

    private fun openWhatsAppCategory(business: Boolean, cat: Int, pkg: String, prefix: String) {
        waOrigin = business
        mediaType = when (cat) { 2 -> "video"; 3 -> "statuses"; else -> "audio" }
        val sub = when (cat) { 0 -> "$prefix Audio"; 1 -> "$prefix Voice Notes"; 2 -> "$prefix Video"; else -> ".Statuses" }
        val key = "wa_${if (business) 2 else 1}_$cat"
        val saved = prefs.str(key)
        val candidates = linkedSetOf<String>()
        if (saved.isNotBlank()) candidates.add(saved)
        candidates.add("/storage/emulated/0/Android/media/$pkg/$prefix/Media/$sub")
        candidates.add("/storage/emulated/0/$prefix/Media/$sub")
        candidates.add("/storage/emulated/0/Android/media/$pkg/$prefix/Media/$sub".replace(prefix, if (business) "WhatsApp Business" else "WhatsApp"))
        speak("Opening $sub")
        workers.submit {
            var chosen: String? = null
            for (candidate in candidates) {
                val found = runCatching { repo.list(candidate, mediaType, false) }.getOrDefault(emptyList())
                val folderExists = candidate.startsWith("content:") || File(candidate).isDirectory
                if (found.isNotEmpty() || folderExists) { chosen = candidate; break }
            }
            runOnUiThread {
                if (chosen != null) {
                    root = chosen!!; browsePath = chosen!!; mode = "folders"; query = ""; multi = false; selected.clear(); browseParents.clear()
                    prefs.put(key, chosen!!)
                    browseScreen()
                } else {
                    AlertDialog.Builder(this).setTitle("$sub folder")
                        .setMessage("This folder is not readable yet. WhatsApp Statuses are hidden and need All files access, or you can point the app at the folder once and it will be remembered.\n\nFor audio, voice notes and video, granting media access is normally enough.")
                        .setPositiveButton("Point to folder") { _, _ -> chooseFolder(key) }
                        .setNeutralButton("Access options") { _, _ -> accessMenu() }
                        .setNegativeButton("Close", null).show()
                }
            }
        }
    }
    private fun missingRuntimePermissions():List<String> {
        val p=if(Build.VERSION.SDK_INT>=33)listOf(Manifest.permission.READ_MEDIA_AUDIO,Manifest.permission.READ_MEDIA_VIDEO,Manifest.permission.READ_MEDIA_IMAGES,Manifest.permission.POST_NOTIFICATIONS)
            else if(Build.VERSION.SDK_INT<=29)listOf(Manifest.permission.READ_EXTERNAL_STORAGE,Manifest.permission.WRITE_EXTERNAL_STORAGE) else listOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        return p.filter { checkSelfPermission(it)!=PackageManager.PERMISSION_GRANTED }
    }
    private var allFilesAfterRuntime=false
    private fun askAllFilesAccess() {
        if(Build.VERSION.SDK_INT>=30 && !runCatching { Environment.isExternalStorageManager() }.getOrDefault(false))
            runCatching { startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,Uri.parse("package:$packageName"))) }.onFailure { runCatching { startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) } }
    }

    private fun askStartupPermissions() {
        if(prefs.bool("startupPermsAsked",false))return
        prefs.put("startupPermsAsked",true)
        val missing=missingRuntimePermissions()
        if(missing.isNotEmpty()) { allFilesAfterRuntime=true;requestPermissions(missing.toTypedArray(),REQUEST_PERMISSIONS) } else askAllFilesAccess()
    }
    private fun accessMenu() {
        val entries=mutableListOf("Allow Media / Notifications")
        if(Build.VERSION.SDK_INT>=30)entries.add("All Files Access: ${onOff(runCatching { Environment.isExternalStorageManager() }.getOrDefault(false))}")
        entries.add("App Info")
        val lv=ListView(this)
        lv.adapter=ArrayAdapter(this,android.R.layout.simple_list_item_1,entries)
        val d=AlertDialog.Builder(this).setTitle("Permission Manager").setView(lv).create()
        permissionDialog=d
        lv.setOnItemClickListener { _,view,index,_->
            view.isSelected=true
            when {
                index==0 -> {
                    val missing=missingRuntimePermissions()
                    if(missing.isNotEmpty())requestPermissions(missing.toTypedArray(),REQUEST_PERMISSIONS) else view.announceForAccessibility("Permissions already granted")
                }
                index==1 && Build.VERSION.SDK_INT>=30 -> runCatching { startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,Uri.parse("package:$packageName"))) }.onFailure { startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) }
                else -> openAppInfo()
            }
        }
        d.setOnDismissListener { if(permissionDialog===d)permissionDialog=null }
        d.show()
    }
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_PERMISSIONS) {
            if(allFilesAfterRuntime) { allFilesAfterRuntime=false;askAllFilesAccess() }
            speak(if (grantResults.all { it == PackageManager.PERMISSION_GRANTED }) "Permissions updated" else "Some permissions were not granted. Open with and folder grants still work.")
            if (screen == "browse") loadEntries()
        }
    }
    private fun about() {
        makeScreen("About", "about") { settingsMenu() }
        val col = scroll()
        col.addView(text(getString(R.string.app_name), 20f))
        fun detail(label:String,heading:Boolean=false) = text(label,if(heading)18f else 16f).apply {
            isFocusable=true;importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_YES
            setPadding(0,dp(8),0,dp(8));if(Build.VERSION.SDK_INT>=28)isAccessibilityHeading=heading
        }
        col.addView(detail("Swift Player makes local audio and video easier to browse and play with screen-reader-friendly controls. Scan internal storage or an SD card, organize favorites, or open supported files directly from another app."))
        col.addView(detail("Adjust playback speed and volume boost, use the sleep timer, and return to your last listening position. Use Permission Manager to review access and the tutorial to learn the controls. Updates are downloaded only when you choose Download."))
        col.addView(detail("Credit for App Development",true))
        col.addView(detail("Ahmad Ali: Came up with the idea for this application."))
        col.addView(detail("Ali Gujjar: Developed this application."))
        col.addView(detail("Azlan Tahir: Tested this application."))
        col.addView(button("APK Tester") { testerScreen() })
        col.addView(button("Delete Updated APK") {
            val status=updates.storedUpdateStatus()
            if(!updates.hasStoredUpdate()) AlertDialog.Builder(this).setMessage(status).setPositiveButton("OK",null).show()
            else AlertDialog.Builder(this).setTitle("Delete Updated APK").setMessage(status)
                .setPositiveButton("Delete") { _,_ -> AlertDialog.Builder(this).setMessage(updates.deleteStoredUpdate()).setPositiveButton("OK",null).show() }
                .setNegativeButton("Close",null).show()
        })
        col.addView(button("Check for update") { updates.check(true) })
        col.addView(button("Tutorial in MP3") { tutorialList() })
        col.addView(button("Contact us") { contactFeedback() })
    }
    private fun testerScreen() {
        makeScreen("APK Tester","tester") { about() }
        val col=scroll()
        val consent=android.widget.CheckBox(this).apply {
            text="Record my manual test";tag="tester-consent"
            isChecked=AppLog.enabled(this@MainActivity)
        }
        fun recordText()=if(ApkTester.hasRecords(this)) ApkTester.reportText(this) else "No error record"

        val record=text(recordText(),13f).apply { tag="tester-record";setTextIsSelectable(true) }
        val copyButton=button("Copy",false) {
            if(!ApkTester.hasRecords(this))speak("No error record") else copy(ApkTester.reportText(this))
        }.apply { tag="tester-copy" }
        val share=button("Share",false) {
            if(!ApkTester.hasRecords(this))speak("No error record") else sendToDeveloper(ApkTester.reportText(this))
        }.apply { tag="tester-share" }
        val clear=button("Clear",false) { ApkTester.clear(this);record.text=recordText();speak("Error record cleared") }.apply { tag="tester-clear" }
        val options=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL;tag="tester-options" }
        options.addView(copyButton,LinearLayout.LayoutParams(0,-2,1f));options.addView(share,LinearLayout.LayoutParams(0,-2,1f));options.addView(clear,LinearLayout.LayoutParams(0,-2,1f))
        fun sync(checked:Boolean) { options.visibility=if(checked)View.VISIBLE else View.GONE;record.visibility=if(checked)View.VISIBLE else View.GONE }
        sync(consent.isChecked)
        col.addView(consent);col.addView(record);col.addView(options)
        col.addView(text("Turn this on, then start playing a file or press Play. Recording begins only after playback actually starts. Opening screens or returning to the player after Clear will not create new records. Come back here to Copy, Share or Clear the record.",13f))
        consent.setOnCheckedChangeListener { _,checked -> AppLog.enable(this,checked);record.text=recordText();sync(checked) }
    }
    private fun contactFeedback() {
        val processor = if (Build.VERSION.SDK_INT >= 31) Build.SOC_MANUFACTURER + " " + Build.SOC_MODEL
            else listOf(Build.HARDWARE, Build.BOARD).distinct().joinToString(" / ")
        val message = "Name:\nDevice Brand/Company: ${Build.MANUFACTURER}\nDevice Model: ${Build.MODEL}\nAndroid Version: ${Build.VERSION.RELEASE}\nProcessor: $processor\n\nNote This device information is collected only for troubleshooting and resolving app issues and for no other purpose\n\nIssue or feedback:\n"
        runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://api.whatsapp.com/send?phone=923477583735&text=" + Uri.encode(message)))) }.onFailure { copy(message) }
    }
    private fun tutorialList() {
        choose("Tutorial in MP3", listOf("How to use Swift Player")) { tutorialDownload() }
    }
    private fun tutorialDownload() {
        stopTutorial()
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(16), dp(20), dp(16)) }
        col.addView(text("How to use Swift Player", 18f))
        val status = text("Ready to download this tutorial.", 14f); col.addView(status)
        val download = button("Download") {}; col.addView(download)
        val cancel = Button(this).apply { visibility = View.GONE }
        val play = button("Play") {}; play.visibility = View.GONE; col.addView(play)
        val times = text("00:00 / 00:00", 13f).apply { visibility = View.GONE }; col.addView(times)
        val seek = SeekBar(this).apply { visibility = View.GONE; contentDescription = "Tutorial playback position" }; col.addView(seek)
        val rewind = button("Rewind 10 seconds") { tutorialPlayer?.let { mp -> runCatching { mp.seekTo((mp.currentPosition - 10000).coerceAtLeast(0)) } } }.apply { visibility = View.GONE }; col.addView(rewind)
        val pause = button("Pause") { tutorialPlayer?.let { mp -> runCatching { if (mp.isPlaying) mp.pause() else mp.start() } } }.apply { visibility = View.GONE }; col.addView(pause)
        val forward = button("Fast Forward 10 seconds") { tutorialPlayer?.let { mp -> runCatching { mp.seekTo((mp.currentPosition + 10000).coerceAtMost(mp.duration)) } } }.apply { visibility = View.GONE }; col.addView(forward)

        val sv = ScrollView(this).apply { addView(col) }
        val dialog = AlertDialog.Builder(this).setView(sv).setCancelable(true).create()
        tutorialDialog = dialog; dialog.show()
        val local=PrivateDownloads.target(File(filesDir,"tutorial"),Uri.parse(TUTORIAL_URL).lastPathSegment!!)
        fun ready(label:String) {
            status.text=label;download.visibility=View.GONE;play.visibility=View.VISIBLE
        }
        if(local.isFile && local.length()>0)ready("Already downloaded.")
        download.setOnClickListener {
            download.visibility=View.GONE;status.text="Downloading in progress…"
            tutorialTransfer=workers.submit {
                var last=-1L
                runCatching { PrivateDownloads.fetch(TUTORIAL_URL,local,50L*1024*1024,progress={done,total ->
                    val percent=if(total>0)done*100/total else -1
                    if(percent!=last) { last=percent;handler.post { if(dialog.isShowing)status.text="Downloading in progress… $percent%" } }
                },validate={ file ->
                    val retriever=android.media.MediaMetadataRetriever()
                    try { retriever.setDataSource(file.absolutePath);check((retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0)>0) { "Invalid tutorial audio" } }
                    finally { retriever.release() }
                }) }.onSuccess { handler.post { if(dialog.isShowing)ready("Download Successfully") } }
                    .onFailure { e -> handler.post { if(dialog.isShowing) { status.text="Download failed: ${e.message}";download.text="Try Again";download.visibility=View.VISIBLE } } }
            }
        }
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) { if (fromUser) runCatching { tutorialPlayer?.seekTo(progress) } }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })
        play.setOnClickListener {
            if(!local.isFile)return@setOnClickListener
            service?.pause()
            tutorialPlayer?.release()
            val mp = MediaPlayer(); tutorialPlayer = mp
            try {
                mp.setAudioAttributes(android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_MEDIA).setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH).build())
                mp.setDataSource(local.absolutePath)
                mp.setOnPreparedListener {
                    if (tutorialPlayer !== it || !dialog.isShowing) return@setOnPreparedListener
                    play.visibility = View.GONE; cancel.visibility = View.GONE; download.visibility = View.GONE
                    listOf(times, seek, rewind, pause, forward).forEach { v -> v.visibility = View.VISIBLE }
                    it.start(); seek.max = it.duration
                    tutorialPlaybackTick = object : Runnable {
                        override fun run() {
                            if (tutorialPlayer == null || !dialog.isShowing) return
                            runCatching { seek.progress = mp.currentPosition; times.text = "${time(mp.currentPosition)} / ${time(mp.duration)}"; pause.text = if (mp.isPlaying) "Pause" else "Play" }
                            handler.postDelayed(this, 500)
                        }
                    }; handler.post(tutorialPlaybackTick!!)
                }
                mp.setOnErrorListener { _, what, extra -> status.text = "Tutorial playback error ($what/$extra)"; true }
                status.text = "How to use Swift Player"; mp.prepareAsync()
            } catch (e: Exception) { status.text = "Playback failed: ${e.message}" }
        }
        dialog.setOnDismissListener { stopTutorial() }
    }
    private fun stopTutorial() {
        tutorialTransfer?.cancel(true);tutorialTransfer=null
        tutorialPlaybackTick?.let(handler::removeCallbacks); tutorialPlaybackTick = null
        runCatching { tutorialPlayer?.release() }; tutorialPlayer = null
    }
    private fun announce(message: String) {
        val manager = getSystemService(AccessibilityManager::class.java)
        if (manager.isEnabled) shell.announceForAccessibility(message)

    }
    private fun speak(message: String) {
        if (isDestroyed || isFinishing) return
        announce(message)
        val manager = getSystemService(AccessibilityManager::class.java)
        if (!manager.isEnabled && prefs.bool("spokenFeedback") && speechReady)
            speech?.speak(message, TextToSpeech.QUEUE_FLUSH, null, "smart-player-message")
    }
    private fun copy(message: String) {
        getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Swift Player Error", message)); speak("Copied to clipboard")
    }
    private fun errorReport(e: Throwable): String {
        val chain = generateSequence(e) { it.cause?.takeIf { c -> c !== it } }.take(6).joinToString("\n") { "  ${it.javaClass.name}: ${it.message ?: "no message"}" }
        return "Swift Player error report\n" +
            "Time: ${java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US).format(java.util.Date())}\n" +
            "App: ${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})\n" +
            "Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})\n" +
            "Device: ${Build.MANUFACTURER} ${Build.MODEL}\n" +
            "Screen: $screen\n" +
            "Gesture settings and state: ${gestureSettingsSummary()}\n\n" +
            "Error: ${e.javaClass.name}: ${e.message ?: "Unknown error"}\n" +
            "Cause chain:\n$chain\n\n" +
            "Stack trace:\n${android.util.Log.getStackTraceString(e)}"
    }

    private fun sendToDeveloper(report: String) {
        getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Swift Player Error", report))
        val limit = 1500
        val text = if (report.length > limit) report.take(limit) + "\n…(full text is copied; paste it here)" else report
        runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://api.whatsapp.com/send?phone=923477583735&text=" + Uri.encode(text)))) }
            .onFailure { speak("Could not open WhatsApp. The error was copied instead.") }
    }
    private fun error(e: Throwable) {
        AppLog.record(this,"App operation",e)
        if (isFinishing || isDestroyed) return
        val report = errorReport(e)

        val field = EditText(this).apply { setText(report); setTextIsSelectable(true); contentDescription = "Error details" }
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        box.addView(ScrollView(this).apply { addView(field) }, LinearLayout.LayoutParams(-1, 0, 1f))
        val dialog = AlertDialog.Builder(this).setTitle("Problem").setView(box)
            .setNegativeButton("Copy Error", null).setPositiveButton("Share Error", null).show()
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener { copy(report) }
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener { sendToDeveloper(report) }
        box.addView(Button(this).apply { text = "Close"; isAllCaps = false; setOnClickListener { dialog.dismiss() } })
    }
    private var lastGestureSurfaceSignature = ""

    private fun refreshBuiltInTouchSurface(hasFocus: Boolean = hasWindowFocus()) {
        if (!::prefs.isInitialized || !::shell.isInitialized) return
        val touchShell = shell as? PlayerTouchShell ?: return
        val accessibility = getSystemService(AccessibilityManager::class.java)
        val touchExploration = accessibility?.isTouchExplorationEnabled == true
        val control = prefs.str("controlBy", "controls_gestures")
        val nativeTouch = prefs.bool("autoTouchBypass", false)
        val oneFinger = prefs.bool("gestureNoReader", false)
        val active = hasFocus && touchExploration && screen == "player" &&
            nativeTouch && control == "gestures_only" && oneFinger
        val blockers = buildList {
            if (!hasFocus) add("window does not have focus")
            if (!touchExploration) add("Android touch exploration is not enabled")
            if (screen != "player") add("current screen is $screen, not player")
            if (!nativeTouch) add("Use Player's Own Touch System is OFF")
            if (control != "gestures_only") add("Control By is $control, not gestures_only")
            if (!oneFinger) add("Use One Finger Gestures is OFF")
        }
        val signature = "active=$active blockers=${blockers.joinToString(";")}" +
            " touchExplore=$touchExploration screen=$screen control=$control native=$nativeTouch oneFinger=$oneFinger focus=$hasFocus"
        if (signature != lastGestureSurfaceSignature) {
            lastGestureSurfaceSignature = signature
            ApkTester.gesture(this, "SURFACE_STATE", "$signature; ${gestureSettingsSummary()}")
        }

        val wasActive = touchShell.gestureSurfaceActive
        touchShell.gestureSurfaceActive = active
        if (active) {
            touchShell.isFocusable = true
            // Do not mark this as a clickable Button: Jieshuo should announce a plain
            // gesture surface, not repeatedly say "Button". The actions remain exposed.
            touchShell.isClickable = false
            touchShell.isLongClickable = false
            touchShell.contentDescription = null
            touchShell.accessibilityDelegate = null
            if (::body.isInitialized) body.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            if (!wasActive) touchShell.post {
                if (touchShell.gestureSurfaceActive) {
                    touchShell.sendAccessibilityEvent(android.view.accessibility.AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED)
                }
            }
        } else {
            resetPlayerHoverTracking()
            touchGestureInProgress = false
            touchGestureSuppressedByHover = false
            gestureConsumed = false
            dragAxis = 0
            doubleTapHoldArmed = false
            touchShell.isClickable = false
            touchShell.isLongClickable = false
            touchShell.isFocusable = false
            touchShell.contentDescription = null
            touchShell.setOnClickListener(null)
            touchShell.setOnLongClickListener(null)
            touchShell.accessibilityDelegate = null
            touchShell.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
            if (::body.isInitialized) body.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
        }
        touchShell.invalidate()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus && screen == "browse") {
            cancelPendingBrowseRowFocus("Browse window lost focus to a dialog or another window")
        }
        if (::prefs.isInitialized) refreshBuiltInTouchSurface(hasFocus)
    }

    override fun onPause() {
        if (::prefs.isInitialized) refreshBuiltInTouchSurface(false)
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        if (::prefs.isInitialized) refreshBuiltInTouchSurface(hasWindowFocus())
        if (::prefs.isInitialized && screen == "browse") loadEntries()
        if (::updates.isInitialized) { updates.attach(); updates.installPendingIfPermitted() }
    }
    override fun onStop() {
        if (::prefs.isInitialized && !prefs.bool("background") && !isChangingConfigurations) service?.pause()
        if (tutorialPlayer != null) runCatching { tutorialPlayer?.pause() }
        service?.save(); if (::updates.isInitialized) updates.detach(); super.onStop()
    }

    @android.annotation.SuppressLint("GestureBackNavigation")
    @Deprecated("Legacy Android 8-12 back navigation")
    override fun onBackPressed() { navigateBack() }
    private fun navigateBack() {
        if(screen=="splash") {
            startupGeneration++;startupDone=null
            if(intent.action in listOf(Intent.ACTION_VIEW,Intent.ACTION_SEND,Intent.ACTION_SEND_MULTIPLE))backToCaller() else exitApp()
            return
        }
        if (screen == "player" && externalMode) backToCaller() else if (fullScreenVideo) setVideoFullScreen(false) else backAction()
    }
    override fun onDestroy() {
        if (::prefs.isInitialized) refreshBuiltInTouchSurface(false)
        service?.save(); service?.onChange = null; service?.setSurface(null)
        if (bound) { runCatching { unbindService(connected) }; bound = false }
        scanJob?.cancel(true); statsJob?.cancel(true); workers.shutdownNow(); transferWorker.shutdownNow()
        stopTutorial(); tutorialDialog?.dismiss(); handler.removeCallbacksAndMessages(null)
        runCatching { splashSound?.release() }; splashSound = null
        speech?.stop(); speech?.shutdown(); speech = null
        repo.close()
        if (::updates.isInitialized) updates.close()
        super.onDestroy()
    }
    companion object {
        const val EDIT_CONSENT=119
        const val EDIT_DOCUMENT=120
        const val OPEN_TREE = 111
        const val REQUEST_PERMISSIONS = 112
        const val TUTORIAL_URL = "https://raw.githubusercontent.com/ali71rb-star/-.-Swift-Player-created-by-A-brothers/main/How%20to%20use%20Swift%20Player%20created%20by%20A%20brothers.mp3"
    }
}
