package com.music.bitchord.playback

import android.content.Context
import android.content.res.ColorStateList
import android.view.MotionEvent
import android.widget.*
import androidx.media3.common.Player

internal fun seekTarget(duration: Long, fraction: Int): Long? =
    if (duration <= 0) null else (duration * (fraction.coerceIn(0, 10000) / 10000.0)).toLong()

internal class FlowProgress(context: Context) : LinearLayout(context), SeekBar.OnSeekBarChangeListener {
    var player: (() -> Player?)? = null
    private val bar = SeekBar(context)
    private val clocks = TextView(context)
    private var duration = 0L
    private var item: String? = null
    private var cancelled = false
    var tracking = false
        private set
    private val tick = Runnable { sync() }
    private fun dp(n: Int) = (resources.displayMetrics.density * n).toInt()

    init {
        orientation = VERTICAL
        bar.max = 10000
        bar.contentDescription = "Seek in track"
        bar.setOnSeekBarChangeListener(this)
        addView(bar, LayoutParams.MATCH_PARENT, dp(44))
        clocks.textSize = 12f
        clocks.gravity = android.view.Gravity.CENTER
        addView(clocks)
    }

    fun style(look: Look, color: Int) {
        visibility = if (look.showProgress) VISIBLE else GONE
        bar.progressTintList = ColorStateList.valueOf(color)
        bar.thumbTintList = bar.progressTintList
        bar.progressBackgroundTintList = ColorStateList.valueOf((color and 0xffffff) or 0x48000000)
        clocks.setTextColor(color)
        clocks.visibility = if (look.playerForm) VISIBLE else GONE
        sync()
    }

    fun sync() {
        removeCallbacks(tick)
        if (visibility != VISIBLE || tracking) return
        val p = player?.invoke()
        if (p != null && !isShown) return
        duration = p?.duration ?: if (player == null) 195000L else 0L
        item = p?.currentMediaItem?.mediaId
        bar.isEnabled = duration > 0 && (p == null || (p.isCurrentMediaItemSeekable &&
            p.isCommandAvailable(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)))
        val pos = p?.currentPosition ?: 69000L
        bar.progress = if (duration > 0) (pos.toDouble() / duration * 10000).toInt() else 0
        display(pos)
        if (duration > 0 && p?.isPlaying == true) postDelayed(tick, 1000)
    }

    private fun display(ms: Long) {
        if (clocks.visibility != VISIBLE) return
        fun time(value: Long) = "${value / 60000}:${(value / 1000 % 60).toString().padStart(2,'0')}"
        val label = if (duration > 0) time(ms.coerceIn(0, duration)) + "     /     " + time(duration) else "—"
        if (clocks.text != label) clocks.text = label
    }

    override fun dispatchTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_DOWN) {
            cancelled = false
            parent.requestDisallowInterceptTouchEvent(true)
        }
        if (e.actionMasked == MotionEvent.ACTION_CANCEL) cancelled = true
        return super.dispatchTouchEvent(e)
    }
    override fun onStartTrackingTouch(b: SeekBar) { tracking = true; removeCallbacks(tick) }
    override fun onProgressChanged(b: SeekBar, value: Int, user: Boolean) {
        if (user) seekTarget(duration, value)?.let(::display)
    }
    override fun onStopTrackingTouch(b: SeekBar) {
        tracking = false
        val p = player?.invoke()
        if (!cancelled && p != null && p.currentMediaItem?.mediaId == item &&
            p.isCurrentMediaItemSeekable && p.isCommandAvailable(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)) {
            seekTarget(p.duration, b.progress)?.let { p.seekTo(it) }
        }
        sync()
    }
    override fun onDetachedFromWindow() {
        removeCallbacks(tick)
        tracking = false
        super.onDetachedFromWindow()
    }
}
