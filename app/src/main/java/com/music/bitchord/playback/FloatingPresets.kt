package com.music.bitchord.playback

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import org.json.JSONObject

private val builtIns = linkedMapOf(
    "Focus" to mapOf("style" to FOCUS, "after" to 0),
    "AMOLED" to mapOf("style" to GLASS, "surface" to 3, "border" to 0, "shadow" to 0),
    "Expanded Player" to mapOf("style" to MINI, "art" to 1, "progress" to 1),
    "Apple Music Glass" to mapOf("style" to GLASS),
    "Ambient Island" to mapOf("style" to ISLAND, "placement" to 2, "state" to 0, "tap" to 1, "opacity" to 100),
    "Liquid Glass" to mapOf("glass" to 1, "opacity" to 57, "profile" to 2, "border" to 32),
    "Everyday" to mapOf("style" to MINI, "art" to 1, "transport" to 1),
    "Gaming" to mapOf("style" to SUBTITLE, "profile" to 0, "after" to 0, "opacity" to 42),
    "Night" to mapOf("opacity" to 92, "tintColor" to 0x140f21, "activeColor" to 0xfbdccc),
    "Karaoke" to mapOf("style" to KARAOKE, "align" to 1, "size" to 24),
    "Minimal" to mapOf("style" to PILL, "size" to 17, "width" to 225),
    "Battery Saver" to mapOf("profile" to 0, "glass" to 2, "style" to SUBTITLE),
)

private val allowed = schema.keys - setOf("lockLyrics", "privacy", "lockPause", "pass", "auto", "paused", "language")
private fun encodePreset(values: Map<String, Int>) = JSONObject(values.filterKeys { it in allowed }).toString()
private fun decodePreset(text: String): Map<String, Int> {
    val json = JSONObject(text)
    require(json.length() in 1..allowed.size)
    return json.keys().asSequence().associateWith { key ->
        require(key in allowed)
        val opt = schema.getValue(key)
        val value = json.get(key)
        require(value is Int && value in opt.min..opt.max)
        value
    }
}

@Composable
internal fun Presets(values: Map<String, Int>, applyValues: (Map<String, Int>) -> Unit) {
    val context = LocalContext.current
    val store = remember { context.getSharedPreferences("lyric_presets", Context.MODE_PRIVATE) }
    val defaults = remember { schema.filterKeys { it in allowed }.mapValues { it.value.default } }
    var names by remember { mutableStateOf(store.all.keys.sorted()) }
    var name by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val resolver = context.contentResolver
    val read = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    requireNotNull(resolver.openInputStream(uri)).bufferedReader().use { reader ->
                        val buffer = java.nio.CharBuffer.allocate(16385)
                        while (buffer.hasRemaining()) {
                            if (reader.read(buffer) < 0) break
                        }
                        require(buffer.hasRemaining())
                        buffer.flip()
                        decodePreset(buffer.toString())
                    }
                }
            }
            result.onSuccess { applyValues(defaults + it); status = "Imported" }
                .onFailure { status = "Invalid preset or file larger than 16K characters" }
        }
    }
    val write = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            status = withContext(Dispatchers.IO) {
                runCatching {
                    requireNotNull(resolver.openOutputStream(uri)).bufferedWriter().use { it.write(encodePreset(values)) }
                    "Exported"
                }.getOrDefault("Could not save file")
            }
        }
    }
    for ((title, config) in builtIns) {
        TextButton(onClick = { applyValues(defaults + config); status = title }) { Text(title) }
    }
    HorizontalDivider()
    for (key in names) TextButton(onClick = {
        store.getString(key, null)?.let { json ->
            runCatching { decodePreset(json) }.onSuccess {
                selected = key
                name = key
                applyValues(defaults + it)
            }.onFailure { status = "Could not load preset" }
        }
    }) { Text(key) }
    OutlinedTextField(name, { name = it.take(48) }, singleLine = true, label = { Text("Preset name") })
    val target = name.trim()
    fun update() { names = store.all.keys.sorted(); status = "Saved" }
    Row(Modifier.horizontalScroll(rememberScrollState())) {
        TextButton(enabled = target.isNotEmpty() && (target !in names || target == selected), onClick = {
            store.edit().putString(target, encodePreset(values)).apply()
            selected = target
            update()
        }) { Text(if (selected.isNotEmpty() && selected != target) "Save copy" else "Save") }
        TextButton(enabled = selected.isNotEmpty() && target.isNotEmpty() && target !in names, onClick = {
            store.edit().putString(target, store.getString(selected, null)).remove(selected).apply()
            selected = target
            update()
        }) { Text("Rename") }
        TextButton(enabled = selected.isNotEmpty(), onClick = {
            store.edit().remove(selected).apply()
            selected = ""
            name = ""
            update()
        }) { Text("Delete") }
    }
    Row(Modifier.horizontalScroll(rememberScrollState())) {
        TextButton(onClick = { read.launch(arrayOf("application/json", "text/plain")) }) { Text("Import") }
        TextButton(onClick = { write.launch("BitChord-lyrics.json") }) { Text("Export") }
        TextButton(onClick = { applyValues(defaults) }) { Text("Reset appearance") }
    }
    Text(status, Modifier.padding(8.dp))
}
