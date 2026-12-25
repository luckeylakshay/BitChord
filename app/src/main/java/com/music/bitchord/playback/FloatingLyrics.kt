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
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.music.bitchord.data.lyrics.LyricLine
import kotlinx.coroutines.flow.MutableStateFlow

internal object FloatingLyrics {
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
    IconButton(onClick = {
        when {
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
    }) {
        Icon(Icons.Rounded.PictureInPictureAlt,
            if (enabled) "Hide floating lyrics" else "Show floating lyrics",
            tint = if (enabled) Color(0xFFFF7291) else Color.White)
    }
}

internal class FloatingLyricsWindow(private val context: Context) {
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
    private val prefs = context.getSharedPreferences("floating_lyrics", Context.MODE_PRIVATE)
    val visible get() = attached
    private var xFraction = prefs.getFloat("x", .5f)
    private var yFraction = prefs.getFloat("y", .22f)
    private var widthDp = prefs.getFloat("width", 330f)
    private var queued = false
    private var panelWidth = 0
    private var panelHeight = 0
    private val panel: FloatingPanel by lazy {
        FloatingPanel(windowContext, ::move, ::scale) { requestLayout() }
    }
    private val root by lazy {
        object : android.widget.ScrollView(windowContext) {
            override fun onMeasure(w: Int, h: Int) {
                val limit = (panel.dp(resources.configuration.screenHeightDp) - panel.dp(76)).coerceAtLeast(1)
                super.onMeasure(w, MeasureSpec.makeMeasureSpec(minOf(MeasureSpec.getSize(h), limit), MeasureSpec.AT_MOST))
            }
            override fun onInterceptTouchEvent(ev: android.view.MotionEvent): Boolean =
                ev.pointerCount == 1 && ev.y > panel.dp(44) && super.onInterceptTouchEvent(ev)
        }.apply {
            addView(panel)
            addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> requestPlacement() }
        }
    }
    private fun requestPlacement() = requestLayout()
    private val params = WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_SECURE,
        PixelFormat.TRANSLUCENT
    ).apply { gravity = Gravity.TOP or Gravity.LEFT }

    private fun move(dx: Float, dy: Float, save: Boolean) {
        if (!attached) return
        xFraction = dragFraction(xFraction, dx, panelWidth)
        yFraction = dragFraction(yFraction, dy, panelHeight)
        requestLayout()
        if (save) prefs.edit().putFloat("x", xFraction).putFloat("y", yFraction).apply()
    }

    private fun scale(factor: Float, save: Boolean) {
        widthDp = (widthDp * factor).coerceIn(190f, windowContext.resources.configuration.screenWidthDp.coerceAtLeast(190).toFloat())
        requestLayout()
        if (save) prefs.edit().putFloat("width", widthDp).apply()
    }

    private val placement = Runnable {
        queued = false
        if (attached) layout()
    }

    private fun requestLayout() {
        if (attached && !queued) {
            queued = true
            root.postOnAnimation(placement)
        }
    }

    private fun layout() {
        val config = windowContext.resources.configuration
        val width = panel.dp(config.screenWidthDp)
        val height = panel.dp(config.screenHeightDp)
        val target = minOf(panel.dp(widthDp.roundToInt()), (width - panel.dp(16)).coerceAtLeast(1))
        panelWidth = (width - target).coerceAtLeast(1)
        panelHeight = (height - root.height - panel.dp(24)).coerceAtLeast(1)
        val x = (xFraction * panelWidth).roundToInt()
        val y = (yFraction * panelHeight).roundToInt()
        if (params.width == target && params.x == x && params.y == y) return
        params.width = target
        params.x = x
        params.y = y
        if (attached) {
            try {
                wm.updateViewLayout(root, params)
            } catch (_: RuntimeException) {
                FloatingLyrics.enabled.value = false
                hide()
            }
        }
    }

    fun render(playing: Boolean, lines: List<LyricLine>?, position: Long, loading: Boolean, index: Int) {
        if (disposed) return
        when (overlayAction(playing, power.isInteractive, lock.isKeyguardLocked, Settings.canDrawOverlays(context))) {
            OverlayAction.DISABLE -> {
                FloatingLyrics.enabled.value = false
                return hide()
            }
            OverlayAction.HIDE -> return hide()
            OverlayAction.SHOW -> Unit
        }
        panel.showFrame(floatingFrame(lines, position, loading, index))
        if (!attached) {
            try {
                layout()
                wm.addView(root, params)
                attached = true
            } catch (_: RuntimeException) {
                FloatingLyrics.enabled.value = false
            }
        }
    }

    fun hide() {
        if (attached) {
            attached = false
            root.removeCallbacks(placement)
            queued = false
            panel.reset()
            runCatching { wm.removeViewImmediate(root) }
        }
    }

    fun dispose() {
        disposed = true
        hide()
        FloatingLyrics.enabled.value = false
    }
}
