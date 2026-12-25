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
    private val action: (String) -> Unit,
    private val scaleWindow: (Float, Boolean) -> Unit,
    private val resize: () -> Unit,
) : LinearLayout(context) {
    private var look = Look(emptyMap())
    private val previous = lyric()
    private val current = lyric()
    private val next = lyric()
    private val caption = lyric()
    private val toolbar = LinearLayout(context)
    private val transport = LinearLayout(context)
    private var last: FloatingFrame? = null
    private var ink = Color.WHITE
    private var accent = 0xffff96ad.toInt()
    private val hideTools = Runnable { toolbar.visibility = GONE }
    private val collapse = Runnable { action("collapse") }

    fun dp(value: Int) = (value * resources.displayMetrics.density).roundToInt()
    private fun lyric() = TextView(context).apply {
        setTextIsSelectable(false)
        textDirection = View.TEXT_DIRECTION_FIRST_STRONG
        setOnTouchListener { _, event -> gestures.onTouchEvent(event); true }
    }

    private fun control(row: LinearLayout, label: String, description: String, command: String) {
        row.addView(TextView(context).apply {
            text = label
            contentDescription = description
            gravity = Gravity.CENTER
            textSize = 18f
            setOnClickListener { action(command) }
            setBackgroundResource(android.R.drawable.list_selector_background)
        }, LayoutParams(0, dp(44), 1f))
    }

    init {
        orientation = VERTICAL
        control(toolbar, "Aa", "Appearance settings", "settings")
        control(toolbar, "↕", "Compact or expand", "toggle")
        control(toolbar, "×", "Close floating lyrics", "close")
        addView(toolbar)
        toolbar.visibility = GONE
        addView(caption)
        addView(previous)
        addView(current)
        addView(next)
        control(transport, "◀", "Previous song", "prev")
        control(transport, "Ⅱ", "Play or pause", "play")
        control(transport, "▶", "Next song", "next")
        addView(transport)
        setOnTouchListener { _, e -> gestures.onTouchEvent(e); true }
    }

    fun configure(style: Look, title: String, artist: String, playing: Boolean) {
        look = style
        val night = resources.configuration.uiMode and 48 == 32
        val dark = style["theme"] == 1 || (style["theme"] == 0 && night)
        fun color(key: String, fallback: Int) = if (style[key] == 0) fallback else style[key] or Color.BLACK
        ink = color("activeColor", if (dark) Color.WHITE else 0xff191626.toInt())
        val muted = color("inactiveColor", ink)
        val clear = style.style == CLEAR
        val mini = style.style == MINI
        val island = style.style == ISLAND
        val card = style.style == GLASS || style.expanded || style.style == KARAOKE
        val pad = dp(style["padding"])
        val vertical = if (style.small) pad / 2 else pad
        setPadding(pad, vertical, pad, vertical)
        val solid = style["glass"] == 2
        val base = color("tintColor", when {
            !dark -> 0xfff4eff8.toInt()
            island -> Color.BLACK
            else -> 0xff211e2d.toInt()
        })
        val highlight = androidx.core.graphics.ColorUtils.blendARGB(base, if (dark) 0xffa97999.toInt() else Color.WHITE, .22f)
        background = if (clear) null else GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            if (solid || island) intArrayOf(base, base) else intArrayOf(highlight, base)
        ).apply {
            cornerRadius = dp(if (style.small) 90 else style.dim("radius")).toFloat()
            setStroke(dp(style["stroke"]), androidx.core.graphics.ColorUtils.setAlphaComponent(
                color("borderColor", Color.WHITE), style["border"] * 255 / 100))
            alpha = if (solid) 255 else style["opacity"] * 255 / 100
        }
        elevation = if (clear) 0f else dp(style["shadow"]).toFloat()
        minimumHeight = dp(style.dim(if (style.expanded) "expandedHeight" else "height"))
        val family = listOf("sans-serif", "serif", "monospace", "sans-serif-rounded")[style["face"]]
        for (line in listOf(previous, current, next, caption)) {
            val active = line === current
            line.setTextColor(if (active) ink else muted)
            line.alpha = if (active) 1f else style["dim"] / 100f
            line.textSize = style["size"] * (if (active) 1f else .76f)
            line.typeface = Typeface.create(family, if (active && style.on("bold")) Typeface.BOLD else Typeface.NORMAL)
            line.gravity = when (style["align"]) {
                1 -> Gravity.CENTER
                2 -> Gravity.END
                else -> Gravity.START
            }
            line.letterSpacing = style["tracking"] / 100f
            line.setLineSpacing(dp(style["spacing"]).toFloat(), 1f)
            if (style.on("shadowText")) line.setShadowLayer(if (clear) 6f else 2f, 0f, 1f, 0x88000000.toInt())
            else line.setShadowLayer(0f, 0f, 0f, 0)
            if (!active) {
                line.maxLines = 1
                line.ellipsize = TextUtils.TruncateAt.END
            }
        }
        current.minLines = if (style.on("adaptive")) 1 else 3
        current.setPadding(0, if (card) dp(5) else 0, 0, if (card) dp(5) else 0)
        previous.visibility = if (card && style.on("before")) VISIBLE else GONE
        next.visibility = if (!style.small && !clear && !mini && style.on("after")) VISIBLE else GONE
        val titleOnly = island && style.small && !style.on("compactText")
        current.visibility = if (titleOnly) GONE else VISIBLE
        caption.visibility = if (titleOnly || mini || (style.on("info") && !style.small)) VISIBLE else GONE
        caption.text = (if (style.on("indicator") && playing) "♫  " else "") + listOf(title, artist).filter { it.isNotBlank() }.joinToString("  ·  ")
        transport.visibility = if (style.on("transport") && !style.small) VISIBLE else GONE
        (transport.getChildAt(1) as TextView).text = if (playing) "Ⅱ" else "▷"
        for (row in listOf(transport, toolbar)) for (i in 0 until row.childCount) {
            (row.getChildAt(i) as TextView).setTextColor(ink)
        }
        removeCallbacks(collapse)
        if (style.expanded && style["collapse"] > 0 && isAttachedToWindow) postDelayed(collapse, style["collapse"] * 1000L)
        resize()
    }

    fun showFrame(frame: FloatingFrame) {
        if (frame == last) return
        val changed = last?.current != frame.current
        if (previous.text != frame.previous) previous.text = frame.previous
        if (changed || last?.highlighted != frame.highlighted) {
            current.text = if (frame.highlighted == 0) frame.current else android.text.SpannableString(frame.current).apply {
                setSpan(android.text.style.ForegroundColorSpan(accent), 0, frame.highlighted, 33)
            }
        }
        if (next.text != frame.next) next.text = frame.next
        if (changed && last != null && isAttachedToWindow && look.animated &&
            android.animation.ValueAnimator.areAnimatorsEnabled()) {
            current.animate().cancel()
            current.alpha = .60f
            if (look["motion"] == 2) current.translationY = dp(4).toFloat()
            if (look["motion"] >= 3) { current.scaleX = .96f; current.scaleY = .96f }
            current.animate().alpha(1f).translationY(0f).scaleX(1f).scaleY(1f)
                .setDuration(look["duration"].toLong()).start()
        }
        last = frame
    }

    fun reset() {
        current.animate().cancel()
        current.alpha = 1f
        current.translationY = 0f
        current.scaleX = 1f
        current.scaleY = 1f
        removeCallbacks(hideTools)
        removeCallbacks(collapse)
        toolbar.visibility = GONE
        last = null
    }

    private fun tools() {
        toolbar.visibility = if (toolbar.visibility == VISIBLE) GONE else VISIBLE
        removeCallbacks(hideTools)
        postDelayed(hideTools, 6500)
    }

    private val gestures by lazy {
        android.view.GestureDetector(context, object : android.view.GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent) = true
            override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                when (look["tap"]) {
                    0 -> tools()
                    1 -> action("cycle")
                    2 -> action("play")
                }
                return true
            }
            override fun onDoubleTap(e: MotionEvent): Boolean {
                when (look["double"]) {
                    0 -> action("toggle")
                    1 -> tools()
                    2 -> action("play")
                }
                return true
            }
            override fun onLongPress(e: MotionEvent) {
                when (look["hold"]) {
                    0 -> tools()
                    1 -> action("settings")
                }
            }
            override fun onFling(e1: MotionEvent?, e2: MotionEvent, velocityX: Float, velocityY: Float): Boolean {
                if (!look.on("swipe") || kotlin.math.abs(velocityX) < dp(1200) ||
                    kotlin.math.abs(velocityX) < kotlin.math.abs(velocityY)) return false
                action(if (velocityX > 0) "prev" else "next")
                return true
            }
        })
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
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            multi = false
            xTouch = event.rawX
            yTouch = event.rawY
            dragging = false
        }
        if (event.pointerCount > 1 && !multi) {
            multi = true
            val cancel = MotionEvent.obtain(event)
            cancel.action = MotionEvent.ACTION_CANCEL
            super.dispatchTouchEvent(cancel)
            cancel.recycle()
        }
        if (look.on("pinch")) scale.onTouchEvent(event)
        if (!multi && !look.on("locked")) {
            val dx = event.rawX - xTouch
            val dy = event.rawY - yTouch
            if (event.actionMasked == MotionEvent.ACTION_MOVE &&
                (dragging || dx * dx + dy * dy > slop * slop)) {
                dragging = true
                move(dx, dy, false)
                xTouch = event.rawX
                yTouch = event.rawY
            }
            if (dragging && event.actionMasked == MotionEvent.ACTION_UP) move(0f, 0f, true)
        }
        return multi || super.dispatchTouchEvent(event)
    }

    private var xTouch = 0f
    private var yTouch = 0f
    private var dragging = false
    private val slop = android.view.ViewConfiguration.get(context).scaledTouchSlop
}
