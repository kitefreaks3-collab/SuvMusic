package com.suvojeet.suvmusic.studio

import android.content.ContentResolver
import android.net.Uri
import android.os.SystemClock
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.suvojeet.suvmusic.core.model.Song
import com.suvojeet.suvmusic.core.model.SongSource
import com.suvojeet.suvmusic.ui.viewmodel.PlayerViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

private fun ContentResolver.filename(uri: Uri): String? {
    if (uri.scheme == "file") return uri.lastPathSegment
    if (uri.scheme == null) return File(uri.toString()).name
    if (uri.scheme != "content") return null
    return query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
        if (it.moveToFirst()) it.getString(0) else null
    }
}

internal fun playlistEntry(song: Song, filename: String): String? {
    if (filename.isBlank() || filename == ".." || filename == "." ||
        filename.any { it.isISOControl() || it in "/\\:" }) return null
    val label = "${song.artist} - ${song.title}".filterNot { it.isISOControl() }
    return "#EXTINF:${song.duration.coerceAtLeast(0) / 1000},$label\n./$filename\n"
}

/** Relative file names travel between desktop DJ tools without exposing Android paths. */
@Composable
internal fun ExportPlaylist(songs: List<Song>) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf(emptyList<Song>()) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("audio/x-mpegurl")) { destination ->
        if (destination != null && pending.isNotEmpty()) scope.launch {
            try {
                val count = withContext(Dispatchers.IO) {
                    val resolver = context.contentResolver
                    val entries = pending.mapNotNull { track ->
                        val name = runCatching { resolver.filename(Uri.parse(track.localUri ?: "")) }.getOrNull()
                        name?.let { playlistEntry(track, it) }
                    }
                    require(entries.isNotEmpty())
                    checkNotNull(resolver.openOutputStream(destination)).bufferedWriter().use { out ->
                        out.write("#EXTM3U\n")
                        entries.forEach { out.write(it) }
                    }
                    entries.size
                }
                context.notice("Exported $count tracks. Put the M3U8 beside the audio files.")
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { context.notice("Could not export. Check local file access.") }
        }
    }
    val local = songs.filter { it.source == SongSource.LOCAL || it.source == SongSource.DOWNLOADED }
    if (local.isNotEmpty()) OutlinedButton(onClick = { pending = local; save.launch("Studio-mix.m3u8") }) {
        Text("DJ export · ${local.size} local")
    }
}

@Composable
internal fun Tempo(vm: PlayerViewModel, id: String, speed: Float, pitch: Float) {
    var taps by remember(id) { mutableStateOf(emptyList<Long>()) }
    var reference by remember { mutableIntStateOf(0) }
    val tempo = taps.zipWithNext { a, b -> b - a }.sorted().let {
        if (it.size < 3) 0 else (60000.0 / it[it.size / 2]).roundToInt()
    }
    val ratio = if (tempo == 0) 0f else speed * reference / tempo
    Heading("Tap tempo", "Tap four or more beats. Keep the BPM, skip to the next track and tap again to match its speed.")
    Row(verticalAlignment = Alignment.CenterVertically) {
        Button(onClick = {
            val now = SystemClock.elapsedRealtime()
            val interval = now - (taps.lastOrNull() ?: 0L)
            if (interval > 2000 || taps.isEmpty()) taps = listOf(now)
            else if (interval >= 180) taps = (taps + now).takeLast(9)
        }) { Text(if (tempo > 0) "$tempo BPM" else "Tap · ${taps.size}") }
        TextButton(onClick = { reference = tempo }, enabled = tempo > 0) { Text("Keep BPM") }
        TextButton(onClick = { taps = emptyList(); reference = 0 }) { Text("Clear") }
    }
    if (reference > 0) {
        OutlinedButton(onClick = { vm.setPlaybackParameters(ratio, pitch); taps = emptyList() },
            enabled = ratio in 0.7f..1.4f && !vm.listenTogetherManager.isInRoom) {
            Text("Match $reference BPM")
        }
    }
}
