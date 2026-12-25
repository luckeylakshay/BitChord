package com.music.bitchord.playback

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.roundToInt

/** A small platform view owned only by the service window. */
@SuppressLint("ViewConstructor", "SetTextI18n", "ClickableViewAccessibility")
internal class FloatingPanel(
    context: Context,
    private val move: (Float, Float, Boolean) -> Unit,
    private val scaleWindow: (Float, Boolean) -> Unit,
    private val resize: () -> Unit,
) : LinearLayout(context) {
    private val prefs = context.getSharedPreferences("floating_lyrics", Context.MODE_PRIVATE)
    private var compact = prefs.getBoolean("compact", false)
    private var size = prefs.getInt("size", 20).coerceIn(14, 30)
    private var panelOpacity = prefs.getInt("opacity", 80).coerceIn(30, 100)
    private val previous = lyric(false)
    private val current = lyric(true)
    private val next = lyric(false)
    private val controls = LinearLayout(context)
    private val mode = control("", "") {
        compact = !compact
        prefs.edit().putBoolean("compact", compact).apply()
        applyStyle()
    }
    private var last: FloatingFrame? = null

    fun dp(value: Int) = (value * resources.displayMetrics.density).roundToInt()

    private fun lyric(active: Boolean) = TextView(context).apply {
        setTextColor(if (active) Color.WHITE else 0x99FFFFFF.toInt())
        typeface = Typeface.create("sans-serif", if (active) Typeface.BOLD else Typeface.NORMAL)
        if (!active) ellipsize = TextUtils.TruncateAt.END
        includeFontPadding = false
        gravity = Gravity.CENTER_VERTICAL
    }

    private fun control(label: String, description: String, click: () -> Unit) = TextView(context).apply {
        text = label
        contentDescription = description
        gravity = Gravity.CENTER
        textSize = 18f
        setTextColor(Color.WHITE)
        isFocusable = true
        setOnClickListener { click() }
        setBackgroundResource(android.R.drawable.list_selector_background)
    }

    init {
        orientation = VERTICAL
        setPadding(dp(14), 0, dp(14), dp(12))
        elevation = dp(6).toFloat()
        val header = LinearLayout(context)
        val handle = TextView(context).apply {
            text = "♫   LYRICS"
            contentDescription = "Drag to move floating lyrics"
            textSize = 11f
            letterSpacing = 0.12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(0xFFFF93AB.toInt())
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(handle, LayoutParams(0, dp(44), 1f))
        header.addView(control("Aa", "Font and opacity") {
            controls.visibility = if (controls.visibility == VISIBLE) GONE else VISIBLE
            resize()
        }, dp(44), dp(44))
        header.addView(mode, dp(44), dp(44))
        header.addView(control("×", "Close floating lyrics") {
            FloatingLyrics.enabled.value = false
        }.apply { textSize = 25f }, dp(44), dp(44))
        addView(header, LayoutParams.MATCH_PARENT, dp(44))
        for (line in listOf(previous, current, next)) {
            addView(line, LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
            line.setOnTouchListener(drag)
        }
        handle.setOnTouchListener(drag)
        controls.visibility = GONE
        fun adjust(label: String, description: String, font: Int = 0, alpha: Int = 0) {
            controls.addView(control(label, description) {
                size = (size + font).coerceIn(14, 30)
                panelOpacity = (panelOpacity + alpha).coerceIn(30, 100)
                prefs.edit().putInt("size", size).putInt("opacity", panelOpacity).apply()
                applyStyle()
            }, LayoutParams(0, dp(44), 1f))
        }
        adjust("A−", "Smaller text", font = -2)
        adjust("A+", "Larger text", font = 2)
        adjust("◐−", "Decrease opacity", alpha = -10)
        adjust("◐+", "Increase opacity", alpha = 10)
        addView(controls, LayoutParams.MATCH_PARENT, dp(44))
        applyStyle()
    }

    private fun applyStyle() {
        background = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(0xFF502538.toInt(), 0xFF241D32.toInt(), 0xFF151622.toInt())
        ).apply {
            cornerRadius = dp(24).toFloat()
            setStroke(dp(1), 0x36FFFFFF)
            alpha = panelOpacity * 255 / 100
        }
        mode.text = if (compact) "↕" else "−"
        mode.contentDescription = if (compact) "Expand lyrics" else "Compact lyrics"
        current.textSize = size.toFloat()
        current.maxLines = Int.MAX_VALUE
        current.setPadding(0, dp(3), 0, dp(5))
        for (line in listOf(previous, next)) {
            line.visibility = if (compact) GONE else VISIBLE
            line.textSize = size * 0.77f
            line.maxLines = 1
        }
        resize()
    }

    fun showFrame(frame: FloatingFrame) {
        if (frame == last) return
        previous.text = frame.previous
        current.text = frame.current
        next.text = frame.next
        if (last != null && isAttachedToWindow) {
            current.animate().cancel()
            current.alpha = 0.55f
            current.translationY = dp(5).toFloat()
            current.animate().alpha(1f).translationY(0f).setDuration(190).start()
        }
        last = frame
    }

    fun reset() {
        current.animate().cancel()
        current.alpha = 1f
        current.translationY = 0f
        last = null
    }

    private val scale = android.view.ScaleGestureDetector(context,
        object : android.view.ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: android.view.ScaleGestureDetector): Boolean {
                scaleWindow(detector.scaleFactor, false)
                return true
            }
            override fun onScaleEnd(detector: android.view.ScaleGestureDetector) = scaleWindow(1f, true)
        }).apply { isQuickScaleEnabled = false }
    private var multi = false
    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) multi = false
        if (event.pointerCount > 1 && !multi) {
            multi = true
            val cancel = MotionEvent.obtain(event)
            cancel.action = MotionEvent.ACTION_CANCEL
            super.dispatchTouchEvent(cancel)
            cancel.recycle()
        }
        scale.onTouchEvent(event)
        return multi || super.dispatchTouchEvent(event)
    }

    private var xTouch = 0f
    private var yTouch = 0f
    private fun handleDrag(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                xTouch = event.rawX
                yTouch = event.rawY
            }
            MotionEvent.ACTION_MOVE -> {
                move(event.rawX - xTouch, event.rawY - yTouch, false)
                xTouch = event.rawX
                yTouch = event.rawY
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> move(0f, 0f, true)
            else -> return false
        }
        return true
    }
    private val drag get() = View.OnTouchListener { _, event -> handleDrag(event) }
}
