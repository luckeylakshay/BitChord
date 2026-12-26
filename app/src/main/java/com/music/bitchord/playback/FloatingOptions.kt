package com.music.bitchord.playback

import android.content.Context
import android.content.SharedPreferences
import kotlin.math.roundToInt

internal const val GLASS = 0
internal const val ISLAND = 1
internal const val SUBTITLE = 2
internal const val MINI = 3
internal const val PILL = 4
internal const val KARAOKE = 5
internal const val FOCUS = 7
internal const val CLEAR = 6

internal data class Option(
    val key: String, val label: String, val default: Int,
    val min: Int = 0, val max: Int = 1, val choices: List<String> = emptyList(),
)
private fun pick(key: String, label: String, initial: Int, vararg choices: String) =
    Option(key, label, initial, 0, choices.lastIndex, choices.toList())

internal val sections = linkedMapOf(
    "Appearance" to listOf(
        pick("style", "Style", 0, "Apple Music Glass", "Ambient Island", "Glass Subtitle", "Expanded Player", "Minimal Pill", "Karaoke", "Transparent Text", "Focus"),
        pick("theme", "Theme", 1, "Automatic", "Dark", "Light", "Follow BitChord"),
        pick("surface", "Material", 0, "Midnight", "Album Glass", "Pearl", "AMOLED Black", "Transparent"),
        Option("info", "Song and artist", 0), Option("art", "Album cover", 0),
        Option("albumTint", "Match album palette", 1),
        Option("indicator", "Playback indicator", 1), Option("compactText", "Lyrics in compact island", 1),
    ),
    "Playback controls" to listOf(
        pick("progress", "Interactive progress", 1, "Off", "Expanded only", "All except compact"),
        Option("transport", "Show controls on other cards", 0),
        Option("history", "Lyrics timeline in expanded player", 0),
        Option("tapSeek", "Tap timeline lines to seek", 0),
        Option("buttons", "Expanded player controls", 1),
    ),
    "Typography" to listOf(
        pick("language", "Second line via BitChord’s Google provider (sends lyrics)", 0, "Off", "Romanized", "Translated"),
        Option("secondary", "Second line size · sp", 16, 10, 32),
        Option("size", "Text size · sp", 20, 12, 40),
        pick("face", "Typeface", 0, "Sans", "Serif", "Monospace", "Rounded"),
        Option("bold", "Bold active line", 1),
        pick("align", "Alignment", 0, "Start", "Center", "End"),
        Option("spacing", "Line spacing", 2, 0, 14), Option("tracking", "Letter spacing", 0, 0, 12),
        Option("dim", "Context opacity", 55, 10, 100),
        Option("before", "Previous line", 1), Option("after", "Next line", 1),
        Option("shadowText", "Text shadow", 1),
        Option("activeColor", "Active color", 0, 0, 0xffffff),
        Option("inactiveColor", "Context color", 0, 0, 0xffffff),
    ),
    "Glass & edges" to listOf(
        pick("glass", "Material", 0, "Soft Glass", "Native Blur", "Solid"),
        Option("opacity", "Background opacity", 80, 10, 100),
        Option("blur", "Blur radius", 18, 0, 40),
        Option("tintColor", "Background tint", 0, 0, 0xffffff),
        Option("borderColor", "Edge color", 0, 0, 0xffffff),
        Option("border", "Edge strength", 18, 0, 100), Option("stroke", "Edge width", 1, 0, 4),
        Option("padding", "Padding", 15, 6, 30), Option("shadow", "Elevation", 5, 0, 16),
    ),
    "Gestures" to listOf(
        Option("locked", "Lock position", 0), Option("pinch", "Pinch to resize", 1),
        Option("scaleText", "Scale text with pinch", 0),
        Option("snap", "Snap distance · dp", 12, 0, 60), Option("haptic", "Haptic on snap", 0),
        pick("tap", "Single tap", 0, "Controls", "Cycle island", "Play or pause", "Disabled"),
        pick("double", "Double tap", 0, "Compact or expand", "Controls", "Play or pause", "Disabled"),
        pick("hold", "Long press", 0, "Quick settings", "Full settings", "Disabled"),
        Option("swipe", "Fling horizontally to skip", 0),
        Option("pass", "Touch-through · unlock via tile or player", 0),
    ),
    "Smart behavior" to listOf(
        Option("auto", "Enable on playback start", 0), Option("paused", "Keep lyrics while paused", 0),
        Option("adaptive", "Adaptive height", 1),
        Option("collapse", "Collapse after inactivity · seconds (0 off)", 0, 0, 60),
        Option("autoExpand", "Expand island as lyrics begin", 0),
        Option("instrument", "Minimize during instrumental gaps", 0),
        pick("land", "Landscape", 0, "Keep", "Pill", "Subtitle", "Hide"),
        pick("full", "Fullscreen when detected", 0, "Keep", "Pill", "Subtitle", "Hide"),
    ),
    "Lock screen" to listOf(
        Option("lockLyrics", "Show lyrics on lock screen", 1),
        Option("lockPause", "Keep lyric while paused", 0),
        Option("privacy", "Hide lyrics when locked", 0),
    ),
    "Performance" to listOf(
        pick("profile", "Profile", 1, "Battery Saver", "Balanced", "Enhanced Visuals"),
        pick("motion", "Animation", 1, "Instant", "Fade", "Slide", "Scale", "Morph"),
        Option("duration", "Duration · ms", 180, 50, 450), Option("reduced", "Reduce motion", 0),
    ),
)
internal fun calibration(prefix: String) = listOf(
    pick(prefix+"placement", "Placement", 2, "Automatic", "Notch aligned", "Detached", "Free", "Bottom"),
    Option(prefix+"left", "Horizontal position %", 50, 0, 100),
    Option(prefix+"top", "Vertical position %", 22, 0, 100),
    Option(prefix+"width", "Window width · dp", 330, 150, 800),
    Option(prefix+"height", "Minimum height · dp", 48, 36, 300),
    Option(prefix+"pillWidth", "Island width · dp", 205, 120, 560),
    Option(prefix+"expanded", "Expanded width · dp", 350, 160, 800),
    Option(prefix+"expandedHeight", "Expanded minimum height", 130, 60, 440),
    Option(prefix+"camera", "Camera alignment offset", 0, -120, 120),
    Option(prefix+"clearance", "Camera clearance", 4, 0, 50),
    Option(prefix+"gap", "Status bar gap", 8, 0, 120),
    Option(prefix+"edge", "Screen edge spacing", 8, 0, 48),
    Option(prefix+"radius", "Corner radius", 26, 0, 70),
)
internal val schema = (sections.values.flatten() + calibration("") + calibration("L") +
    Option("state", "Island state", 1, 0, 2)).associateBy { it.key }

internal fun migrated(values: Map<String, *>): Map<String, Int> {
    val out = schema.mapValues { (key, opt) ->
        ((values[key] as? Number)?.toInt() ?: opt.default).coerceIn(opt.min, opt.max)
    }.toMutableMap()
    if ("left" !in values) {
        for ((src, dest) in listOf("x" to "left", "y" to "top")) {
            (values[src] as? Float)?.let { out[dest] = (it * 100).roundToInt().coerceIn(0, 100) }
        }
        if (values["compact"] == true) out["style"] = PILL
    }
    return out
}

internal fun Context.lyricPrefs(): SharedPreferences {
    val prefs = getSharedPreferences("floating_lyrics", Context.MODE_PRIVATE)
    if (!prefs.contains("left")) {
        val lock = if (com.music.bitchord.data.settings.AppSettings.syncedLyrics.value) 1 else 0
        prefs.store(migrated(prefs.all) + ("lockLyrics" to lock))
    }
    return prefs
}
internal fun SharedPreferences.store(values: Map<String, Int>) {
    val edit = edit()
    values.forEach { (k, v) -> if (k in schema) edit.putInt(k, v) }
    edit.apply()
}

internal data class Look(val values: Map<String, Int>, val landscape: Boolean = false) {
    operator fun get(k: String) = values[k] ?: schema.getValue(k).default
    fun on(k: String) = get(k) == 1
    val prefix get() = if (landscape) "L" else ""
    fun dim(k: String) = get(prefix+k)
    val style get() = get("style")
    val state get() = get("state")
    val small get() = style == PILL || (style == ISLAND && state == 0)
    val expanded get() = style == ISLAND && state == 2
    val widthKey get() = prefix + when {
        style == ISLAND && small -> "pillWidth"
        playerForm -> "expanded"
        else -> "width"
    }
    val playerForm get() = style == MINI || expanded
    val showProgress get() = !small && (get("progress") == 2 || (playerForm && get("progress") == 1))
    val album get() = get("surface") == 1 || (get("surface") == 0 && on("albumTint"))
    val animated get() = get("profile") != 0 && !on("reduced") && get("motion") != 0
    fun blur(available: Boolean) = if (available && get("profile") == 2 &&
        get("glass") == 1 && style != CLEAR && get("surface") < 3) get("blur") else 0
    fun lockAllowed(playing: Boolean) = on("lockLyrics") && !on("privacy") && (playing || on("lockPause"))
}

internal data class Placement(val x: Int, val y: Int, val width: Int, val maxHeight: Int)

internal fun place(look: Look, w: Int, h: Int, content: Int, cameraX: Int?): Placement {
    val edge = minOf(look.dim("edge"), w / 4, h / 4)
    val width = look[look.widthKey].coerceIn(1, (w - 2 * edge).coerceAtLeast(1))
    val anchored = look.style == ISLAND && look.dim("placement") != 3
    val gap = if (anchored) look.dim("gap") + look.dim("clearance") else 0
    val top = minOf(edge + gap, h / 3)
    val freeX = (w - width - 2 * edge).coerceAtLeast(0)
    val freeY = (h - top - edge - content).coerceAtLeast(0)
    val x = when {
        anchored && look.dim("placement") <= 1 && cameraX != null ->
            (cameraX + look.dim("camera") - width / 2).coerceIn(edge, edge + freeX)
        else -> edge + freeX * look.dim("left") / 100
    }
    val y = when {
        anchored && look.dim("placement") == 4 -> top + freeY
        anchored -> top
        look.style == SUBTITLE && look.dim("placement") != 3 -> top + freeY
        else -> top + freeY * look.dim("top") / 100
    }
    return Placement(x, y, width, (h - top - edge).coerceAtLeast(1))
}
