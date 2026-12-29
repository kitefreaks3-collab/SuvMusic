package com.suvojeet.suvmusic.studio

import android.content.Intent
import android.speech.RecognizerIntent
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.suvojeet.suvmusic.core.model.Song
import com.suvojeet.suvmusic.data.SessionManager
import com.suvojeet.suvmusic.di.HiltKoinBridgeEntryPoint
import com.suvojeet.suvmusic.recommendation.GenreTaxonomy
import com.suvojeet.suvmusic.ui.viewmodel.PlayerViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal class MixEditor {
    var prompt by mutableStateOf("")
    var friend by mutableStateOf("")
    var source by mutableStateOf(Source.COLLECTION)
    var order by mutableStateOf(Order.RELEVANCE)
    var language by mutableStateOf("")
    var boost by mutableStateOf("")
    var omit by mutableStateOf("")
    var count by mutableIntStateOf(15)
    var expanded by mutableStateOf(false)
    var result by mutableStateOf<Mix?>(null)
    var title by mutableStateOf("Studio mix")
    var busy by mutableStateOf(false)

    fun request(ai: Boolean) = MixRequest(prompt, source, order, language, boost, omit, count, friend, ai)
}

@Composable
internal fun MixPage(vm: PlayerViewModel, mixer: StudioMix, editor: MixEditor,
                     deps: HiltKoinBridgeEntryPoint, prefs: SessionManager) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val provider by prefs.selectedAiProviderFlow.collectAsStateWithLifecycle(initialValue = "")
    val filters = remember { context.getSharedPreferences("studio_filters", 0) }
    LaunchedEffect(editor) {
        editor.boost = filters.getString("boost", "").orEmpty()
        editor.omit = filters.getString("omit", "").orEmpty()
    }
    val voice = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (!spoken.isNullOrBlank()) {
            when (MixRules.key(spoken)) {
                "next", "skip", "agla", "agla gaana" -> vm.seekToNext()
                "pause", "ruko" -> vm.pause()
                "play", "resume", "chalao" -> vm.play()
                "previous", "pichla" -> vm.seekToPrevious()
                else -> editor.prompt = spoken.take(240)
            }
        }
    }
    fun runMix(ai: Boolean) {
        if (editor.busy) return
        val request = editor.request(ai)
        val queue = vm.playerState.value.queue.ifEmpty { listOfNotNull(vm.playerState.value.currentSong) }
        scope.launch {
            editor.busy = true
            editor.result = null
            try {
                editor.result = mixer.make(request, queue)
                editor.title = request.prompt.trim().take(64).ifBlank { "Studio · ${request.source.label}" }
            } catch (ex: CancellationException) { throw ex }
            catch (_: Exception) {
                context.notice(if (ai) "Check AI settings, key and connection, or use Build mix."
                    else "Mix unavailable. Check network or media access.")
            } finally { editor.busy = false }
        }
    }
    ColumnPage {
        Heading("Build a mix", "My music uses your queue, recent history and local files. Swipe for more sources.")
        Choices(Source.entries.map { it.label }, editor.source.label) { name ->
            editor.source = Source.entries.first { it.label == name }
        }
        if (editor.source == Source.DAILY) {
            Text("Today’s rotation of files already on your phone. Uses favourites and play counts with Best match.", style = MaterialTheme.typography.bodySmall)
        }
        if (editor.source == Source.BLEND) {
            OutlinedTextField(editor.friend, { editor.friend = it.take(24000) }, Modifier.fillMaxWidth(),
                label = { Text("Paste a friend's SuvMix/1 list") }, maxLines = 3)
            Text("Overlap compares artists. Tracks without a video ID need a local match.",
                style = MaterialTheme.typography.bodySmall)
        }
        OutlinedTextField(editor.prompt, { editor.prompt = it.take(240) }, Modifier.fillMaxWidth(),
            label = { Text("Mood, artist or occasion") }, placeholder = { Text("Padhai ke liye lo-fi") },
            maxLines = 3, trailingIcon = {
                IconButton(onClick = {
                    runCatching { voice.launch(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        .putExtra(RecognizerIntent.EXTRA_PROMPT, "Describe a mix or say play, pause, next or previous")) }
                        .onFailure { context.notice("No voice input app. Type a request instead.") }
                }) { Icon(Icons.Default.Mic, "Speak a request or playback command") }
            })
        Choices(listOf("Focus", "Gym", "Rainy night", "Road trip", "Romantic", "Retro", "Wedding", "Bhajan"), editor.prompt) {
            editor.prompt = if (editor.prompt == it) "" else it
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { editor.expanded = !editor.expanded }) {
                Icon(Icons.Default.Tune, null)
                Text(if (editor.expanded) " Hide filters" else " Tune & filter")
            }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = {
                editor.prompt = ""; editor.omit = ""; editor.boost = ""; editor.language = ""
                editor.order = Order.RELEVANCE; editor.count = 15
                filters.edit().clear().apply()
            }) { Text("Reset filters") }
        }
        if (editor.expanded) {
            Heading("Boost a genre", "Boost and exclusions also tune new radio and autoplay suggestions on this phone.")
            Choices(listOf("") + GenreTaxonomy.GENRES.toList(), editor.boost, "None") {
                editor.boost = it
                filters.edit().putString("boost", it).apply()
            }
            OutlinedTextField(editor.omit, {
                editor.omit = it.take(160)
                filters.edit().putString("omit", editor.omit).apply()
            }, Modifier.fillMaxWidth(), label = { Text("Exclude artists or genres, comma separated") })
            Heading("Language", "Based on title, album, artist and script. Romanised titles can be missed.")
            Choices(listOf("", "Hindi", "Bengali", "Punjabi", "Bhojpuri", "Tamil", "Telugu", "Kannada", "Malayalam"), editor.language) {
                editor.language = it
            }
            Heading("Order and size")
            Choices(Order.entries.map { it.label }, editor.order.label) { name ->
                editor.order = Order.entries.first { it.label == name }
            }
            Choices(listOf("5", "10", "15", "25", "50"), editor.count.toString()) { editor.count = it.toInt() }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { runMix(false) }, enabled = !editor.busy, modifier = Modifier.weight(1f)) { Text("Build mix") }
            OutlinedButton(onClick = {
                if (provider == "CHAT_PROXY" || provider.isBlank()) {
                    context.notice("Select OpenAI, Gemini or Anthropic in AI settings first.")
                } else runMix(true)
            }, enabled = !editor.busy && editor.prompt.isNotBlank(), modifier = Modifier.weight(1f)) { Text("AI DJ") }
        }
        Text(if (provider == "CHAT_PROXY" || provider.isBlank()) "AI DJ requires a direct provider and your key in AI settings. Build mix works without it."
            else "AI DJ sends only this prompt to $provider. Your provider may charge for requests.",
            style = MaterialTheme.typography.bodySmall)
        if (editor.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        editor.result?.let { mix ->
            HorizontalDivider()
            Heading("Your mix", mix.summary)
            if (mix.intro.isNotBlank()) Text(mix.intro, style = MaterialTheme.typography.bodyMedium)
            if (mix.songs.isNotEmpty()) {
                fun play(index: Int) {
                    if (vm.listenTogetherManager.isInRoom) {
                        context.notice("Use Add to queue in a room.")
                        return
                    }
                    val song = mix.songs[index]
                    deps.musicPlayer().prepareStudioIntro(song.id, if (index == 0) mix.intro else "")
                    vm.playSong(song, mix.songs, index)
                }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { play(0) }) { Text(if (mix.intro.isBlank()) "Play mix" else "Play with intro") }
                    OutlinedButton(onClick = { vm.addToQueue(mix.songs); context.notice("Sent to queue") }) { Text("Add to queue") }
                    OutlinedButton(onClick = { context.share(exchange(mix.songs)) }) { Text("Share for Blend") }
                    OutlinedButton(onClick = {
                        context.share(mix.songs.joinToString("\n\n") { shareText(it) })
                    }) { Text("Share links") }
                    ExportPlaylist(mix.songs)
                    OfflineButton(mix.songs, deps)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(editor.title, { editor.title = it.take(80) }, Modifier.weight(1f),
                        label = { Text("Local playlist name") }, singleLine = true)
                    TextButton(onClick = {
                        scope.launch {
                            try { mixer.save(mix.songs, editor.title); context.notice("Saved to Library") }
                            catch (e: CancellationException) { throw e }
                            catch (_: Exception) { context.notice("Could not save playlist") }
                        }
                    }) { Text("Save") }
                }
                mix.songs.forEachIndexed { i, track ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { play(i) }) { Icon(Icons.Default.PlayArrow, "Play ${track.title}") }
                        Column(Modifier.weight(1f)) {
                            Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(track.artist, style = MaterialTheme.typography.bodySmall,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        IconButton(onClick = {
                            editor.result = mix.copy(songs = mix.songs.filterIndexed { n, _ -> n != i }, summary = "Edited · ${mix.songs.size - 1} tracks")
                        }) { Icon(Icons.Default.Close, "Remove from mix") }
                    }
                }
            }
        }
    }
}

@Composable
private fun OfflineButton(tracks: List<Song>, deps: HiltKoinBridgeEntryPoint) {
    val context = LocalContext.current
    val repository = remember { deps.downloadRepository() }
    val files by repository.downloadedSongs.collectAsStateWithLifecycle()
    val queued by repository.queueState.collectAsStateWithLifecycle()
    val inFlight by repository.downloadingIds.collectAsStateWithLifecycle()
    val eligible = remember(tracks, files, queued, inFlight) {
        val skip = (files + queued).map { it.id }.toSet() + inFlight
        tracks.distinctBy { it.id }.filter {
            it.id !in skip && !it.isMembersOnly && it.localUri.isNullOrBlank() &&
                it.source != com.suvojeet.suvmusic.core.model.SongSource.LOCAL &&
                it.source != com.suvojeet.suvmusic.core.model.SongSource.DOWNLOADED
        }
    }
    var confirm by remember(tracks) { mutableStateOf(false) }
    if (eligible.isNotEmpty()) {
        OutlinedButton({ confirm = true }) { Text("Keep offline · ${eligible.size}") }
        if (confirm) AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Save ${eligible.size} tracks offline?") },
            text = { Text("Use only for tracks you have permission to download. This uses data and storage. Existing files are skipped. Follow progress in Downloads.") },
            confirmButton = {
                TextButton({
                    confirm = false
                    runCatching { repository.downloadSongs(eligible) }
                        .onFailure { context.notice("Couldn't start. Check Downloads.") }
                }) { Text("Download") }
            },
            dismissButton = { TextButton({ confirm = false }) { Text("Cancel") } }
        )
    } else LaunchedEffect(Unit) { confirm = false }
}
