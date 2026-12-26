package com.music.bitchord.playback

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.view.Display
import android.view.WindowManager
import android.view.Gravity
import kotlin.math.roundToInt
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material3.Icon
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.music.bitchord.data.lyrics.LyricLine
import kotlinx.coroutines.flow.MutableStateFlow

internal object FloatingLyrics {
    var snoozed = false
    val enabled = MutableStateFlow(false)
}

@Composable
internal fun FloatingLyricsButton() {
    val context = LocalContext.current
    val enabled by FloatingLyrics.enabled.collectAsState()
    fun message(text: String) = Toast.makeText(context, text, Toast.LENGTH_LONG).show()
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        FloatingLyrics.enabled.value = Settings.canDrawOverlays(context)
        if (!FloatingLyrics.enabled.value) message("Allow display over other apps to use floating lyrics")
    }
    Box(Modifier.size(44.dp).combinedClickable(
        onLongClickLabel = "Floating lyrics settings",
        onLongClick = { context.startActivity(Intent(context, FloatingSettings::class.java)) },
        onClick = {
        val settings = context.lyricPrefs()
        when {
            settings.getInt("pass", 0) == 1 -> settings.store(mapOf("pass" to 0))
            enabled -> FloatingLyrics.enabled.value = false
            Settings.canDrawOverlays(context) -> FloatingLyrics.enabled.value = true
            else -> {
                message("Choose BitChord and allow display over other apps")
                val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + context.packageName))
                runCatching { permission.launch(intent) }.onFailure {
                    runCatching { permission.launch(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)) }
                        .onFailure { message("Overlay settings unavailable on this device") }
                }
            }
        }
    }), contentAlignment = Alignment.Center) {
        Icon(Icons.Rounded.PictureInPictureAlt,
            if (enabled) "Hide floating lyrics" else "Show floating lyrics",
            tint = if (enabled) Color(0xFFFF7291) else Color.White)
    }
}

internal class FloatingLyricsWindow(private val context: Context, private val refresh: () -> Unit, private val player: () -> androidx.media3.common.Player?, private val transport: (String) -> Unit) {
    private val windowContext by lazy {
        if (Build.VERSION.SDK_INT >= 30) {
            val display = (context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager)
                .getDisplay(Display.DEFAULT_DISPLAY)
            context.createDisplayContext(display)
                .createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null)
        } else context
    }
    private val wm by lazy { windowContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager }
    private val lock = context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
    private val power = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    private var disposed = false
    private var attached = false
    private val language = FloatingLanguage(refresh)
    private val art = FloatingArt(context) { image ->
        panel.artwork(image)
        if (attached) panel.configure(look, title, artist, playing)
    }
    private val wake = Runnable { FloatingLyrics.snoozed = false; if (!disposed) refresh() }
    private val prefs = context.lyricPrefs()
    private var saved = migrated(prefs.all)
    private var look = Look(saved)
    private var queued = false
    private var dirty = true
    private var title = ""
    private var artist = ""
    private var playing = false
    private var cameraX: Int? = null
    private var fullscreen = false
    private var availableWidth = 1
    private var availableHeight = 1
    private var w = 1
    private var h = 1
    private var line = ""
    private var dragging = false
    private var dragX = 0f
    private var dragY = 0f
    private var zoom = 1f
    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    private val reload = Runnable {
        if (!disposed) {
            saved = migrated(prefs.all)
            dirty = true
            refresh()
        }
    }
    private val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        main.removeCallbacks(reload)
        main.post(reload)
    }
    private val ops = context.getSystemService(Context.APP_OPS_SERVICE) as android.app.AppOpsManager
    private val permission = android.app.AppOpsManager.OnOpChangedListener { _, pkg ->
        if (pkg == context.packageName) main.post {
            if (!disposed && !Settings.canDrawOverlays(context)) {
                FloatingLyrics.enabled.value = false
                hide()
            }
        }
    }
    init {
        prefs.registerOnSharedPreferenceChangeListener(listener)
        runCatching { ops.startWatchingMode(android.app.AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW, context.packageName, permission) }
    }
    val visible get() = attached && root.visibility == android.view.View.VISIBLE
    var screenOff = false
    val interactive get() = !screenOff && power.isInteractive
    val locked get() = lock.isKeyguardLocked || !interactive
    val auto get() = saved["auto"] == 1
    val needsLock get() = saved["lockLyrics"] == 1 && saved["privacy"] != 1
    fun allowLock(playing: Boolean) = lookForMedia.lockAllowed(playing)
    private val lookForMedia get() = if (look.values === saved) look else Look(saved)
    val wordTiming get() = look.style == KARAOKE || look["profile"] == 2

    private val panel: FloatingPanel by lazy {
        FloatingPanel(windowContext, ::move, ::command, ::scale) { requestLayout() }.also { it.progress.player = player }
    }

    private val root: android.widget.ScrollView by lazy {
        object : android.widget.ScrollView(windowContext) {
            override fun onMeasure(wSpec: Int, hSpec: Int) {
                val limit = panel.dp(place(look, w, h, 0, cameraX).maxHeight)
                panel.capHeight(limit)
                val size = MeasureSpec.getSize(hSpec)
                super.onMeasure(wSpec, MeasureSpec.makeMeasureSpec(if (size > 0) minOf(size, limit) else limit, MeasureSpec.AT_MOST))
            }
            override fun onInterceptTouchEvent(ev: android.view.MotionEvent): Boolean {
                if (panel.timeline.browsing && ev.y + scrollY in panel.timeline.top.toFloat()..panel.timeline.bottom.toFloat()) return false
                if (ev.actionMasked == android.view.MotionEvent.ACTION_DOWN) super.onInterceptTouchEvent(ev)
                return ev.pointerCount == 1 && ev.y > panel.dp(36) &&
                    (canScrollVertically(-1) || canScrollVertically(1)) && super.onInterceptTouchEvent(ev)
            }
            override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
                super.onConfigurationChanged(newConfig)
                scheduleRefresh()
            }
        }.apply {
            addView(panel)
            addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> requestPlacement() }
            setOnApplyWindowInsetsListener { view, insets ->
                val full = Build.VERSION.SDK_INT >= 30 && !insets.isVisible(android.view.WindowInsets.Type.statusBars())
                if (fullscreen != full) { fullscreen = full; scheduleRefresh() }
                view.onApplyWindowInsets(insets)
            }
        }
    }
    private fun scheduleRefresh() {
        main.removeCallbacks(reload)
        main.post(reload)
    }
    private fun requestPlacement() = requestLayout()
    private val params = WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
        PixelFormat.TRANSLUCENT
    ).apply {
        gravity = Gravity.TOP or Gravity.LEFT
        if (Build.VERSION.SDK_INT >= 30) {
            setFitInsetsTypes(android.view.WindowInsets.Type.systemBars() or android.view.WindowInsets.Type.displayCutout())
            setFitInsetsIgnoringVisibility(true)
        } else if (Build.VERSION.SDK_INT >= 28) layoutInDisplayCutoutMode =
            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_NEVER
    }

    private fun measureArea() {
        val density = windowContext.resources.displayMetrics.density
        if (Build.VERSION.SDK_INT >= 30) {
            val metrics = wm.currentWindowMetrics
            val insets = metrics.windowInsets
            val safe = insets.getInsetsIgnoringVisibility(android.view.WindowInsets.Type.systemBars() or android.view.WindowInsets.Type.displayCutout())
            w = ((metrics.bounds.width() - safe.left - safe.right) / density).toInt()
            h = ((metrics.bounds.height() - safe.top - safe.bottom) / density).toInt()
            cameraX = insets.displayCutout?.boundingRects?.firstOrNull { it.top <= 0 }
                ?.let { ((it.centerX() - safe.left) / density).toInt() }
        } else {
            w = windowContext.resources.configuration.screenWidthDp
            h = windowContext.resources.configuration.screenHeightDp
        }
        w = w.coerceAtLeast(1)
        h = h.coerceAtLeast(1)
    }

    private fun move(dx: Float, dy: Float, save: Boolean) {
        if (!attached) return
        val p = look.prefix
        if (!dragging && !save) {
            dragging = true
            dragX = (params.x - panel.dp(look.dim("edge"))).toFloat()
            dragY = (params.y - panel.dp(look.dim("edge"))).toFloat()
        }
        dragX = dragFraction(dragX / availableWidth, dx, availableWidth) * availableWidth
        dragY = dragFraction(dragY / availableHeight, dy, availableHeight) * availableHeight
        val snap = panel.dp(look["snap"])
        fun percent(v: Float, bound: Int): Int = when {
            save && v < snap -> 0
            save && bound - v < snap -> 100
            else -> (100 * v / bound).roundToInt()
        }
        val x = percent(dragX, availableWidth)
        val y = percent(dragY, availableHeight)
        val values = mapOf(p+"left" to x, p+"top" to y, p+"placement" to 3)
        look = look.copy(values = look.values + values)
        if (save) {
            dragging = false
            if (look.on("haptic") && snap > 0 && (x == 0 || x == 100 || y == 0 || y == 100))
                root.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
            prefs.store(values)
            dragX = 0f
            dragY = 0f
        }
        requestLayout()
    }

    private var morph: android.animation.ValueAnimator? = null
    private var animatedWidth: Int? = null
    private fun stopMorph() {
        morph?.cancel()
        morph = null
        animatedWidth = null
    }

    private fun morphWidth(from: Int, to: Int) {
        stopMorph()
        if (!attached || !look.animated || look["motion"] != 4 ||
            !android.animation.ValueAnimator.areAnimatorsEnabled() || from == to) return
        morph = android.animation.ValueAnimator.ofInt(from, to).apply {
            duration = look["duration"].toLong()
            addUpdateListener {
                animatedWidth = if (it.animatedFraction >= 1f) null else it.animatedValue as Int
                requestLayout()
            }
            start()
        }
    }

    private fun scale(factor: Float, save: Boolean) {
        stopMorph()
        val key = look.widthKey
        val opt = schema.getValue(key)
        zoom *= factor
        val width = (minOf(saved.getValue(key), w) * zoom).roundToInt().coerceIn(opt.min, minOf(w, opt.max).coerceAtLeast(opt.min))
        val values = mutableMapOf(key to width)
        if (look.on("scaleText")) values["size"] = (saved.getValue("size") * zoom).roundToInt().coerceIn(12, 40)
        look = look.copy(values = look.values + values)
        if (save) { prefs.store(values); zoom = 1f }
        requestLayout()
    }

    private val placement = Runnable {
        queued = false
        if (attached) {
            if (zoom != 1f && look.on("scaleText")) panel.scaleText(look["size"])
            layout()
        }
    }

    private fun requestLayout() {
        if (attached && !queued) {
            queued = true
            root.postOnAnimation(placement)
        }
    }

    private var dialog: android.app.Dialog? = null
    private var watchingBlur = false
    private val blurChanged = java.util.function.Consumer<Boolean> { enabled ->
        if (Build.VERSION.SDK_INT >= 31 && attached) {
            dialog?.window?.setBackgroundBlurRadius(panel.dp(look.blur(enabled)))
        }
    }

    private fun attach() {
        if (Build.VERSION.SDK_INT >= 31 && look.blur(true) > 0) {
            // A platform Window is needed for cross-window blur. No pixels are captured.
            val host = android.app.Dialog(windowContext, android.R.style.Theme_Translucent_NoTitleBar)
            val win = requireNotNull(host.window)
            win.setType(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY)
            win.setBackgroundDrawable(android.graphics.drawable.GradientDrawable().apply {
                setColor(0x01000000)
                cornerRadius = panel.dp(if (look.small) 90 else look.dim("radius")).toFloat()
            })
            host.setContentView(root)
            win.attributes = params
            dialog = host
            try {
                host.show()
                wm.addCrossWindowBlurEnabledListener(blurChanged)
                watchingBlur = true
                win.setBackgroundBlurRadius(panel.dp(look.blur(wm.isCrossWindowBlurEnabled)))
                return
            } catch (_: RuntimeException) {
                detachDialog()
            }
        }
        wm.addView(root, params)
    }

    private fun detachDialog() {
        if (Build.VERSION.SDK_INT >= 31 && watchingBlur) {
            runCatching { wm.removeCrossWindowBlurEnabledListener(blurChanged) }
            watchingBlur = false
        }
        runCatching { dialog?.dismiss() }
        (root.parent as? android.view.ViewGroup)?.removeView(root)
        dialog = null
    }

    private var attributesDirty = false
    private fun layout() {
        val density = windowContext.resources.displayMetrics.density
        val sized = animatedWidth?.let { look.copy(values = look.values + (look.widthKey to it)) } ?: look
        val area = place(sized, w, h, (root.height / density).roundToInt(), cameraX)
        val target = panel.dp(area.width)
        availableWidth = (panel.dp(w - look.dim("edge") * 2) - target).coerceAtLeast(1)
        availableHeight = (panel.dp(h - look.dim("edge") * 2) - root.height).coerceAtLeast(1)
        val x = panel.dp(area.x)
        val y = panel.dp(area.y)
        if (!attributesDirty && params.width == target && params.x == x && params.y == y) return
        attributesDirty = false
        params.width = target
        params.x = x
        params.y = y
        if (attached) {
            try {
                val win = dialog?.window
                if (win == null) wm.updateViewLayout(root, params) else win.attributes = params
            } catch (_: RuntimeException) {
                FloatingLyrics.enabled.value = false
                hide()
            }
        }
    }

    private fun command(cmd: String) {
        when (cmd) {
            "close" -> FloatingLyrics.enabled.value = false
            "material" -> prefs.store(mapOf("surface" to (look["surface"] + 1) % 5))
            "style" -> prefs.store(mapOf("style" to (look.style + 1) % 8))
            "lock" -> prefs.store(mapOf("locked" to 1 - look["locked"]))
            "smaller", "larger" -> prefs.store(mapOf("size" to (look["size"] + if (cmd == "larger") 2 else -2).coerceIn(12, 40)))
            "less", "more" -> prefs.store(mapOf("opacity" to (look["opacity"] + if (cmd == "more") 10 else -10).coerceIn(10, 100)))
            "snooze" -> {
                FloatingLyrics.snoozed = true
                hide()
                main.removeCallbacks(wake)
                main.postDelayed(wake, 60_000L)
            }
            "settings" -> context.startActivity(Intent(context, FloatingSettings::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "cycle", "toggle", "collapse" -> {
                if (look.style == ISLAND) prefs.store(mapOf("state" to when {
                    cmd == "cycle" -> (look.state + 1) % 3
                    cmd == "collapse" || look.expanded -> 0
                    else -> 2
                })) else prefs.store(mapOf("style" to if (look.style == MINI) GLASS else MINI))
            }
            else -> transport(cmd)
        }
    }

    fun render(active: Boolean, lines: List<LyricLine>?, position: Long, loading: Boolean, index: Int,
               song: String, performer: String, image: String?, trackId: String) {
        if (disposed) return
        if (FloatingLyrics.snoozed) return hide()
        when (overlayAction(active || saved["paused"] == 1, interactive, lock.isKeyguardLocked,
            attached || Settings.canDrawOverlays(context))) {
            OverlayAction.HIDE -> return hide()
            OverlayAction.DISABLE -> {
                FloatingLyrics.enabled.value = false
                return hide()
            }
            OverlayAction.SHOW -> Unit
        }
        if (!attached || dirty) measureArea()
        val gap = index < 0 || lines?.getOrNull(index)?.isGap == true
        if (wasGap && !gap && saved["autoExpand"] == 1 && saved["style"] == ISLAND && saved["state"] == 0) {
            prefs.store(mapOf("state" to 1))
        }
        if (dirty && attached && Build.VERSION.SDK_INT >= 31 && (dialog != null) != (Look(saved).blur(true) > 0)) hide()
        if (dirty || !attached || title != song || artist != performer || playing != active ||
            (saved["instrument"] == 1 && gap != wasGap)) {
            dirty = false
            title = song
            artist = performer
            playing = active
            wasGap = gap
            val land = windowContext.resources.configuration.orientation == 2
            val behavior = if (land && saved["land"] != 0) saved["land"] else if (fullscreen) saved["full"] else 0
            val previousLook = look
            look = Look(saved, land)
            val pass = look.on("pass")
            val untouchable = pass || behavior == 3
            params.flags = if (untouchable) params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                else params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
            params.alpha = when {
                behavior == 3 -> 0f
                !pass -> 1f
                Build.VERSION.SDK_INT >= 31 -> minOf(.75f, context.getSystemService(android.hardware.input.InputManager::class.java)?.maximumObscuringOpacityForTouch ?: 0f)
                else -> .75f
            }
            attributesDirty = true
            root.visibility = if (behavior == 3) android.view.View.INVISIBLE else android.view.View.VISIBLE
            if (behavior == 1 || (gap && look.on("instrument"))) look = look.copy(values = saved + ("style" to PILL))
            else if (behavior == 2) look = look.copy(values = saved + ("style" to SUBTITLE))
            if (previousLook.style != look.style || previousLook.state != look.state) {
                morphWidth(previousLook[previousLook.widthKey], look[look.widthKey])
            }
            panel.configure(look, title, artist, playing)
            if (Build.VERSION.SDK_INT >= 31 && dialog != null) blurChanged.accept(wm.isCrossWindowBlurEnabled)
        }
        if (attached) art.show(image?.takeIf { visible && ((look["profile"] != 0 && look.on("art")) || look.album) }, look["profile"] == 0)
        val frame = floatingFrame(lines, position, loading, index, wordTiming)
        if (line != frame.current) {
            line = frame.current
            if (!panel.timeline.browsing) root.scrollTo(0, 0)
        }
        panel.timeline.bind(if (look.playerForm && look.on("history")) lines else null, index, look)
        panel.showFrame(frame)
        if (attached && look.showProgress && (progressTrack != trackId || progressLine != index)) panel.progress.sync()
        progressTrack = trackId
        progressLine = index
        panel.secondaryText(language.text(trackId, lines,
            if (look.small || root.visibility != android.view.View.VISIBLE) 0 else look["language"], index))
        if (!attached) {
            try {
                layout()
                attach()
                attached = true
                panel.progress.sync()
                art.show(image?.takeIf { visible && ((look["profile"] != 0 && look.on("art")) || look.album) }, look["profile"] == 0)
            } catch (_: RuntimeException) {
                FloatingLyrics.enabled.value = false
            }
        }
    }
    private var previousForm = GLASS
    private var progressTrack = ""
    private var progressLine = -2
    private var wasGap = false

    fun hide() {
        if (attached) {
            attached = false
            dragging = false
            zoom = 1f
            stopMorph()
            root.removeCallbacks(placement)
            queued = false
            panel.reset()
            language.clear()
            art.show(null)
            if (dialog != null) detachDialog() else runCatching { wm.removeViewImmediate(root) }
        }
    }

    fun dispose() {
        disposed = true
        art.dispose()
        language.dispose()
        FloatingLyrics.snoozed = false
        prefs.unregisterOnSharedPreferenceChangeListener(listener)
        runCatching { ops.stopWatchingMode(permission) }
        main.removeCallbacksAndMessages(null)
        hide()
        FloatingLyrics.enabled.value = false
    }
}
