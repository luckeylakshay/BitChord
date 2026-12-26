package com.music.bitchord.playback

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.media3.common.Player
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.settings.AppSettings

/** Only expanded by explicit request. Recycle rows and keep reading separate from seeking. */
internal class FlowTimeline(context: Context, private val player: () -> Player?) : LinearLayout(context) {
    private var rows: List<LyricLine> = emptyList()
    private var current = -1
    private var seek = false
    private var ink = -1
    private var accent = -1
    private val button = TextView(context)
    private val list = ListView(context)
    val browsing get() = list.visibility == VISIBLE
    private val density = resources.displayMetrics.density
    private val adapter = object : BaseAdapter() {
        override fun getCount() = rows.size
        override fun getItem(i: Int) = rows[i]
        override fun getItemId(i: Int) = i.toLong()
        override fun getView(i: Int, recycled: View?, parent: ViewGroup): View {
            val label = recycled as? TextView ?: TextView(context).apply {
                textSize = 16f
                minHeight = (44 * density).toInt()
                gravity = android.view.Gravity.CENTER_VERTICAL
            }
            label.text = rows[i].text.ifBlank { "♪" }
            label.setTextColor(if (current == i) accent else ink)
            label.alpha = if (current == i) 1f else .78f
            return label
        }
    }

    init {
        orientation = VERTICAL
        visibility = GONE
        list.visibility = GONE
        list.adapter = adapter
        list.divider = null
        list.setOnTouchListener { view, _ -> view.parent?.requestDisallowInterceptTouchEvent(true); false }
        list.setOnItemClickListener { _, _, index, _ ->
            val p = player()
            val line = rows.getOrNull(index)
            if (seek && line != null && !line.isGap && p != null && p.isCurrentMediaItemSeekable &&
                p.isCommandAvailable(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)) {
                p.seekTo((line.timeMs + AppSettings.lyricsOffsetMs.value).coerceAtLeast(0L))
                closeList()
            }
        }
        button.gravity = android.view.Gravity.CENTER
        button.setOnClickListener {
            if (browsing) closeList() else {
                list.visibility = VISIBLE
                list.setSelection((current - 1).coerceAtLeast(0))
                button.text = "Return to current"
            }
        }
        addView(button, LayoutParams.MATCH_PARENT, (44 * density).toInt())
        addView(list, LayoutParams.MATCH_PARENT, (152 * density).toInt())
    }

    fun colors(text: Int, active: Int) {
        ink = text
        accent = active
        button.setTextColor(active)
        list.invalidateViews()
    }
    private fun closeList() {
        list.visibility = GONE
        button.text = if (seek) "Timeline · tap a line to seek" else "Browse lyrics"
        (parent?.parent as? ScrollView)?.scrollTo(0, 0)
    }
    fun clearHistory() {
        rows = emptyList()
        visibility = GONE
        closeList()
        adapter.notifyDataSetChanged()
    }
    fun bind(lines: List<LyricLine>?, index: Int, look: Look) {
        if (lines == null || (lines.lastOrNull()?.timeMs ?: 0) <= 0) {
            if (visibility == VISIBLE) clearHistory()
            return
        }
        if (lines !== rows || seek != look.on("tapSeek")) {
            rows = lines
            seek = look.on("tapSeek")
            visibility = VISIBLE
            closeList()
            adapter.notifyDataSetChanged()
        }
        if (current != index) {
            current = index
            if (browsing) list.invalidateViews()
        }
    }
}
