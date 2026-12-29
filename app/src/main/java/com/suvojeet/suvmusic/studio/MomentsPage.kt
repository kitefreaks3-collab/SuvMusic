package com.suvojeet.suvmusic.studio

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.suvojeet.suvmusic.core.model.Song
import com.suvojeet.suvmusic.core.model.PlayerState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private data class Moment(val ms: Long, val body: String)
private fun readNotes(value: String): List<Moment> = runCatching {
    val rows = JSONArray(value)
    List(rows.length().coerceAtMost(100)) {
        val row = rows.getJSONObject(it)
        Moment(row.getLong("ms"), row.getString("body"))
    }
}.getOrDefault(emptyList())

@Composable
internal fun MomentsPage(
    playerState: StateFlow<PlayerState>, seek: (Long) -> Unit, inRoom: () -> Boolean, song: Song
) = key(song.id) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("studio_notes", Context.MODE_PRIVATE) }
    val id = "notes:${song.id}"
    var notes by remember { mutableStateOf(readNotes(prefs.getString(id, "[]") ?: "[]")) }
    var draft by remember { mutableStateOf("") }
    var mark by remember { mutableStateOf<Long?>(null) }
    var start by remember { mutableStateOf<Long?>(null) }
    var end by remember { mutableStateOf<Long?>(null) }
    var booklet by remember { mutableStateOf(prefs.getString("pdf:${song.id}", null)) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                prefs.edit().putString("pdf:${song.id}", uri.toString()).apply()
                booklet = uri.toString()
            }.onFailure { context.notice("Choose a PDF with persistent read access") }
        }
    }
    val second by remember(playerState) { playerState.map { it.currentPosition / 1000 }.distinctUntilChanged() }
        .collectAsStateWithLifecycle(initialValue = playerState.value.currentPosition / 1000)
    fun now() = playerState.value.currentPosition.coerceAtLeast(0)
    fun store(list: List<Moment>) {
        notes = list.sortedBy { it.ms }
        val rows = JSONArray()
        notes.forEach { rows.put(JSONObject().put("ms", it.ms).put("body", it.body)) }
        prefs.edit().putString(id, rows.toString()).apply()
    }
    LaunchedEffect(start, end) {
        val a = start ?: return@LaunchedEffect
        val b = end ?: return@LaunchedEffect
        playerState.collect { p ->
            if (p.currentSong?.id == song.id && p.isPlaying && p.currentPosition >= b && !inRoom()) {
                seek(a)
                kotlinx.coroutines.delay(400)
            }
        }
    }
    ColumnPage {
        Heading("Practice loop · ${MixRules.clock(second * 1000)}", "Set two points at least one second apart. Looping ends when you leave Moments.")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = { start = now(); end = null }, enabled = !inRoom()) {
                Text(start?.let { "A  " + MixRules.clock(it) } ?: "Set A")
            }
            OutlinedButton(onClick = {
                val ms = now()
                if (ms - (start ?: ms) >= 1000) end = ms else context.notice("B must be at least one second after A")
            }, enabled = start != null) { Text(end?.let { "B  " + MixRules.clock(it) } ?: "Set B") }
            TextButton({ start = null; end = null }) { Text("Clear") }
        }
        HorizontalDivider()
        Heading("Timestamp notes", "Private on this device. Tap a timestamp to jump back.")
        OutlinedTextField(draft, { if (mark == null) mark = now(); draft = it.take(400) },
            Modifier.fillMaxWidth(), label = { Text("Note at " + MixRules.clock(mark ?: second * 1000)) }, maxLines = 4)
        Row {
            TextButton({ mark = now() }) { Text("Mark now") }
            Spacer(Modifier.weight(1f))
            Button(onClick = {
                store(notes + Moment(mark ?: now(), draft.trim()))
                draft = ""; mark = null
            }, enabled = draft.isNotBlank() && notes.size < 100) { Text("Save note") }
        }
        notes.forEachIndexed { index, n ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton({ seek(n.ms) }) { Text(MixRules.clock(n.ms)) }
                Text(n.body, Modifier.weight(1f))
                IconButton({ context.share("${MixRules.clock(n.ms)} · ${n.body}\n" + shareText(song,n.ms)) }) {
                    Icon(Icons.Default.Share, "Share note")
                }
                IconButton({ store(notes.filterIndexed { i, _ -> i != index }) }) { Icon(Icons.Default.Delete, "Delete note") }
            }
        }
        HorizontalDivider()
        Heading("Track booklet", "Attach your own PDF from the phone or a connected cloud drive.")
        Row {
            OutlinedButton({ picker.launch(arrayOf("application/pdf")) }) { Text(if (booklet == null) "Attach PDF" else "Replace PDF") }
            booklet?.let { document ->
                TextButton({
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW)
                        .setDataAndType(Uri.parse(document), "application/pdf").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)) }
                        .onFailure { context.notice("Install a PDF viewer or attach the document again") }
                }) { Text("Open") }
                TextButton({ prefs.edit().remove("pdf:${song.id}").apply(); booklet = null }) { Text("Detach") }
            }
        }
        Heading("Caller tune", "Jio customers can use MyJio to preview and set available songs.")
        OutlinedButton({
            val myJio = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage("com.jio.myjio")
            runCatching { context.startActivity(myJio) }.onFailure {
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(
                        "https://www.jio.com/help/faq/mobile/services/jiotunes/how-do-i-activate-jiotunes-on-my-smartphone/")))
                }.onFailure { context.notice("Install MyJio or use JioSaavn to set a caller tune") }
            }
        }) { Text("Open MyJio or activation guide") }
        Heading("Find this recording", "Search by title and artist. Results can vary by service.")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val query = Uri.encode(song.title + " " + song.artist)
            mapOf("Spotify" to "https://open.spotify.com/search/$query", "Apple Music" to "https://music.apple.com/in/search?term=$query",
                "YouTube Music" to "https://music.youtube.com/search?q=$query", "SoundCloud" to "https://soundcloud.com/search/sounds?q=$query").forEach { (name, url) ->
                OutlinedButton({ runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                    .onFailure { context.notice("No browser available") } }) { Text(name) }
            }
        }
    }
}
