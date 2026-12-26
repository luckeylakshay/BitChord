package com.music.bitchord.playback

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.music.bitchord.ui.theme.BitChordTheme
import com.music.bitchord.data.settings.AppSettings

class FloatingSettings : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { BitChordTheme { Surface { Editor() } } }
    }

    @Composable
    private fun Editor() {
        val prefs = remember { lyricPrefs() }
        var values by remember { mutableStateOf(migrated(prefs.all)) }
        DisposableEffect(prefs) {
            val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
                values = migrated(prefs.all)
            }
            prefs.registerOnSharedPreferenceChangeListener(listener)
            onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
        }
        var tab by rememberSaveable { mutableStateOf("Appearance") }
        var land by rememberSaveable { mutableStateOf(false) }
        var sampleMode by rememberSaveable { mutableIntStateOf(0) }
        val long = sampleMode == 1
        val look = Look(values, land)
        val sample = remember {
            val bitmap = android.graphics.Bitmap.createBitmap(80, 80, android.graphics.Bitmap.Config.ARGB_8888)
            val cover = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.BL_TR,
                intArrayOf(0xff28134a.toInt(), 0xfff97a75.toInt(), 0xfff6b861.toInt()))
            cover.setBounds(0, 0, 80, 80)
            cover.draw(android.graphics.Canvas(bitmap))
            Cover(bitmap, 0xffe77858.toInt())
        }
        fun save(change: Map<String, Int>) {
            values = values + change
            prefs.store(change)
        }
        val calibration = calibration(look.prefix)
        val pages = sections + mapOf("Calibration" to calibration, "Presets" to emptyList())
        val options = pages[tab].orEmpty()
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Floating Studio", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                TextButton(onClick = { finish() }) { Text("Done") }
            }
            val shortScreen = LocalConfiguration.current.screenHeightDp < 520
            BoxWithConstraints(Modifier.fillMaxWidth().height(if (shortScreen) 96.dp else (LocalConfiguration.current.screenHeightDp * .40f).dp)
                .clip(RoundedCornerShape(22.dp)).background(Brush.linearGradient(
                    listOf(Color(0xff624889), Color(0xffdd8193), Color(0xff213653))))) {
                val area = place(look, maxWidth.value.toInt(), maxHeight.value.toInt(), 120, maxWidth.value.toInt()/2)
                Column(Modifier.offset(area.x.dp, area.y.dp).width(area.width.dp)
                    .heightIn(max = (maxHeight - area.y.dp).coerceAtLeast(1.dp)).verticalScroll(rememberScrollState())) {
                    val currentLook by rememberUpdatedState(look)
                    AndroidView(factory = { ctx ->
                        FloatingPanel(ctx, { _, _, _ -> }, { cmd ->
                            if (cmd in listOf("toggle","cycle")) save(mapOf("state" to (currentLook.state + 1) % 3))
                        }, { _, _ -> }, {})
                    }, modifier = Modifier.fillMaxWidth(), update = { panel ->
                        panel.artwork(sample)
                        panel.configure(look, "Afterglow", "Night Ferry", true)
                        panel.secondaryText(if (look["language"] == 2 && !look.small && !long) "Seguimos el agua a casa" else "")
                        panel.showFrame(FloatingFrame("Streetlights ripple in the rain",
                            if (long) "A little lantern in the window paints a silver ribbon all the way across the river" else if (sampleMode == 2) "पानी की लहरें • 月の光 • مرحبا" else "We follow the water home",
                            "Through the quiet city"))
                    })
                }
            }
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                TextButton(onClick = { sampleMode = (sampleMode + 1) % 3 }) { Text(listOf("Long sample", "Languages", "Short sample")[sampleMode]) }
                if (look.style == ISLAND) TextButton(onClick = { save(mapOf("state" to (look.state + 1) % 3)) }) {
                    Text(listOf("Compact", "Lyrics", "Expanded")[look.state])
                }
                TextButton(onClick = { land = !land }) { Text(if (land) "Landscape" else "Portrait") }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (page in pages.keys) FilterChip(tab == page, { tab = page }, { Text(page) })
            }
            key(tab, land) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    val hint = when (tab) {
                        "Calibration" -> "Choose Free for manual positioning. Camera alignment uses reported cutouts below the status bar. Preview uses a sample center camera."
                        "Glass & edges" -> "Native Blur needs Enhanced Visuals and system support. Preview always uses Soft Glass for blur."
                        "Lock screen" -> "Uses the existing media subtitle. Android controls visibility and artwork. Bluetooth devices may also see the subtitle."
                        "Smart behavior" -> "Fullscreen follows visible status insets when reported. Individual apps can hide overlays."
                        "Gestures" -> "Long press the player’s floating lyrics button to return here at any time."
                        "Performance" -> "Battery Saver skips animation and artwork. Enhanced Visuals enables supported blur and timed words."
                        else -> ""
                    }
                    if (hint.isNotBlank()) Text(hint, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 10.dp))
                    for (opt in options) key(opt.key) {
                        Setting(opt, look[opt.key], { values = values + (opt.key to it) }, { save(mapOf(opt.key to it)) })
                    }
                    if (tab == "Typography") {
                        val offset by AppSettings.lyricsOffsetMs.collectAsState()
                        var ms by remember(offset) { mutableIntStateOf(offset) }
                        Setting(Option("offset", "Timing offset · ms", 0, -5000, 5000), ms,
                            { ms = it }, { AppSettings.setLyricsOffsetMs(it) })
                    }
                    if (tab == "Presets") Presets(values, ::save)
                    else TextButton(onClick = { save(options.associate { it.key to it.default }) }) { Text("Reset section") }
                }
            }
        }
    }
}

@Composable
private fun Setting(opt: Option, value: Int, preview: (Int) -> Unit, save: (Int) -> Unit) {
    when {
        opt.choices.isNotEmpty() -> {
            Text(opt.label, style = MaterialTheme.typography.titleSmall)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                opt.choices.forEachIndexed { index, name ->
                    FilterChip(value == index, { save(index) }, { Text(name) })
                }
            }
        }
        opt.max == 1 -> Row(verticalAlignment = Alignment.CenterVertically) {
            Text(opt.label, Modifier.weight(1f))
            Switch(value == 1, { save(if (it) 1 else 0) })
        }
        opt.key.endsWith("Color") -> {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(opt.label, Modifier.weight(1f))
                Box(Modifier.size(24.dp).background(Color(value or android.graphics.Color.BLACK), RoundedCornerShape(8.dp)))
                TextButton(onClick = { save(0) }) { Text("Auto") }
            }
            for (shift in listOf(16, 8, 0)) Slider(
                value = ((value shr shift) and 255).toFloat(),
                onValueChange = { preview((value and (255 shl shift).inv()) or (it.toInt() shl shift)) },
                valueRange = 0f..255f, onValueChangeFinished = { save(value) })
        }
        else -> {
            Text(opt.label + "   " + value)
            Slider(value.toFloat(), { preview(it.toInt()) }, valueRange = opt.min.toFloat()..opt.max.toFloat(),
                onValueChangeFinished = { save(value) })
        }
    }
}
