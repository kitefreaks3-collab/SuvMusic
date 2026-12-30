package com.suvojeet.suvmusic.studio

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import java.io.File

/** User chooses both endpoints. No account credentials or broad storage access. */
@Composable
internal fun FileTools() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selected by remember { mutableStateOf<Uri?>(null) }
    var name by remember { mutableStateOf("") }
    var choice by remember { mutableStateOf("Centre") }
    var progress by remember { mutableIntStateOf(-1) }
    var message by remember { mutableStateOf("") }
    var job by remember { mutableStateOf<Job?>(null) }
    val options = mapOf("Centre" to WaveLab.Part.CENTRE, "Bass" to WaveLab.Part.BASS,
        "Attacks" to WaveLab.Part.ATTACKS, "Backing" to WaveLab.Part.BACKING)
    val input = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { file ->
        if (file != null) {
            selected = file
            name = "Audio file"
            message = ""
            scope.launch {
                val title = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.query(file, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                            if (it.moveToFirst()) it.getString(0) else null
                        }
                    }.getOrNull()
                }
                if (selected == file && !title.isNullOrBlank()) name = title.take(140).replace('/', '_')
            }
        }
    }
    fun save(destination: Uri?, part: WaveLab.Part?) {
        val file = selected ?: return
        if (destination == null) return
        if (file == destination) { message = "Choose a new file for the export."; return }
        job = scope.launch {
            try {
                progress = 0
                message = "Preparing audio… Stay on this tab."
                fileExport(context.applicationContext, file, destination, part) { n ->
                    progress = n
                }
                message = "Saved. Open the file in your chosen folder."
            } catch (e: CancellationException) {
                message = "Cancelled. The destination may be empty or incomplete."
                throw e
            } catch (_: Exception) {
                message = if (part == null) "Unable to copy. Check access, storage and connection."
                    else "Check free space and use a standard 16-bit stereo PCM WAV, 8–96 kHz, up to 256 MiB."
            } finally { progress = -1 }
        }
    }
    val stem = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("audio/wav")) { dest ->
        save(dest, options.getValue(choice))
    }
    val copy = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { dest ->
        save(dest, null)
    }
    Heading("Files & cloud", "Select audio to copy it, or a 16-bit stereo PCM WAV to separate the centre, bass, attacks or backing.")
    OutlinedButton(onClick = { input.launch(arrayOf("audio/*")) }, enabled = progress < 0) {
        Text(if (selected == null) "Select audio file" else "Select another file")
    }
    if (selected != null) {
        Text(name)
        OutlinedButton({ copy.launch(name) }, enabled = progress < 0) { Text("Save a copy") }
        Heading("Separate a WAV", "Export an estimated part from a stereo 16-bit PCM WAV. The centre includes voices and instruments. Attacks highlight percussion. Parts can bleed into each other.")
        Choices(options.keys.toList(), choice) { if (progress < 0) choice = it }
        Button({
            stem.launch(name.substringBeforeLast('.').take(90) + "-" + choice.lowercase() + ".wav")
        }, enabled = progress < 0) { Text("Export $choice") }
    }
    if (progress >= 0) {
        if (progress == 0 || progress == 100) LinearProgressIndicator(Modifier.fillMaxWidth())
        else LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
        TextButton({ job?.cancel() }) { Text("Cancel") }
    }
    if (message.isNotBlank()) Text(message, style = MaterialTheme.typography.bodyMedium)
    Spacer(Modifier.height(6.dp))
}

private suspend fun fileExport(
    app: Context, input: Uri, output: Uri, part: WaveLab.Part?, report: (Int) -> Unit
) = withContext(Dispatchers.IO) {
    val resolver = app.contentResolver
    val work = coroutineContext
    val temp = if (part != null) File.createTempFile("stem-", ".wav", app.cacheDir) else null
    try {
        if (part != null && temp != null) {
            checkNotNull(resolver.openInputStream(input)).buffered().use { source ->
                temp.outputStream().buffered().use { sink ->
                    var last = -1
                    WaveLab().export(source, sink, part) { n ->
                        work.ensureActive()
                        if (last != n) {
                            last = n
                            launch(Dispatchers.Main) { report(n) }
                        }
                    }
                }
            }
        }
        ensureActive()
        (temp?.inputStream() ?: checkNotNull(resolver.openInputStream(input))).use { source ->
            checkNotNull(resolver.openOutputStream(output, "w")).use { sink ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    ensureActive()
                    val read = source.read(buffer)
                    if (read < 0) break
                    if (read > 0) sink.write(buffer, 0, read)
                }
            }
        }
    } finally { temp?.delete() }
}
