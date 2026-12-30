package com.suvojeet.suvmusic.studio

import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.verticalScroll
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

// Accept an optional SuvMix/1 paste from the earlier installation. Only
// distinct artist names are retained. No import reads another app's storage.
internal fun artistInput(raw: String, previous: String): String {
    if (!raw.trimStart().startsWith("SuvMix/1")) return raw.take(240)
    return MixRules.parse(raw.trimStart()).asSequence().map { it[0] }
        .filter { artistKey(it).isNotEmpty() }.distinctBy(::artistKey)
        .take(10).joinToString(", ").take(240).ifBlank { previous }
}

internal class MixEditor(start: StudioShortcut = StudioShortcut.MIX) {
    var prompt by mutableStateOf("")
    var friend by mutableStateOf("")
    var source by mutableStateOf(if (start == StudioShortcut.BLEND) Source.BLEND else Source.FOR_YOU)
    var favourites by mutableStateOf("")
    var round by mutableIntStateOf(0)
    var started = false
    var lastInput by mutableStateOf<MixRequest?>(null)
    var order by mutableStateOf(Order.RELEVANCE)
    var language by mutableStateOf("")
    var boost by mutableStateOf("")
    var omit by mutableStateOf("")
    var count by mutableIntStateOf(15)
    var expanded by mutableStateOf(false)
    var result by mutableStateOf<Mix?>(null)
    var title by mutableStateOf("Studio mix")

    fun request(ai: Boolean) = MixRequest(prompt, source, order, language, boost, omit, count, friend, ai, favourites, round)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MixPage(vm: PlayerViewModel, mixer: StudioMix, editor: MixEditor,
                     deps: HiltKoinBridgeEntryPoint, prefs: SessionManager) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val provider by prefs.selectedAiProviderFlow.collectAsStateWithLifecycle(initialValue = "")
    val filters = remember { context.getSharedPreferences("studio_filters", 0) }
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
    val incognito by prefs.incognitoModeEnabledFlow.collectAsStateWithLifecycle(initialValue = true)
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    var pending by remember(editor) { mutableStateOf<MixRequest?>(null) }
    val scroll = rememberScrollState()
    var showMoods by remember { mutableStateOf(false) }
    fun runMix(ai: Boolean) {
        focus.clearFocus()
        editor.expanded = false
        showMoods = false
        editor.round++
        editor.result = null
        pending = editor.request(ai)
    }
    LaunchedEffect(editor) {
        if (!editor.started) {
            editor.started = true
            editor.boost = filters.getString("boost", "").orEmpty()
            editor.omit = filters.getString("omit", "").orEmpty()
            if (!prefs.isIncognitoModeEnabled()) {
                editor.favourites = filters.getString("artists", "").orEmpty()
            }
            // Opening AI Mix is enough to get a preview. No cloud DJ request, autoplay or queue edit.
            if (editor.source == Source.FOR_YOU && editor.prompt.isEmpty()) runMix(false)
        }
    }
    LaunchedEffect(pending) {
        val request = pending ?: return@LaunchedEffect
        val state = vm.playerState.value
        val result = try {
            mixer.make(request, state.queue, state.currentSong)
        } catch (ex: CancellationException) { throw ex }
        catch (_: Exception) {
            Mix(emptyList(), "Unable to build this mix. Check music access or try again.")
        }
        if (pending == request) {
            pending = null
            if (request == editor.request(request.ai)) {
                editor.lastInput = request.copy(ai = false)
                editor.result = result
                editor.title = request.prompt.trim().take(64).ifBlank { "Studio · ${request.source.label}" }
                scroll.scrollTo(0)
            }
        }
    }
    val visible = editor.result?.takeIf { editor.lastInput == editor.request(false) }
    val offline = editor.source == Source.OFFLINE || editor.source == Source.DAILY
    val cloudReady = provider in setOf("OPENAI", "ANTHROPIC", "GEMINI")
    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (editor.source == Source.BLEND) "Blend" else "AI Mix",
                Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = { showMoods = !showMoods }) { Text("Moods") }
            TextButton(onClick = { editor.expanded = !editor.expanded }) {
                Icon(Icons.Default.Tune, null, Modifier.size(18.dp))
                Text(if (editor.expanded) " Close filters" else " Tune & filter")
            }
        }
        Choices(Source.entries.map { it.label }, editor.source.label) { name ->
            val source = Source.entries.first { it.label == name }
            if (source != editor.source) {
                pending = null
                editor.source = source
                editor.result = null
                editor.expanded = false
                if (source == Source.DAILY || source == Source.FOR_YOU) runMix(false)
            }
        }
        if (editor.source == Source.BLEND) {
            OutlinedTextField(editor.friend, { editor.friend = it.take(24000) }, Modifier.fillMaxWidth(),
                label = { Text("Paste a friend's SuvMix/1 list") }, maxLines = 3)
            if (visible == null) {
                Text("Ask your friend to open a mix and tap Share for Blend. Artist overlap and song matching stay on this phone.",
                    style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = {
                    val state = vm.playerState.value
                    val list = state.queue.ifEmpty { listOfNotNull(state.currentSong) }
                    if (list.isNotEmpty()) context.share(exchange(list))
                }) { Text("Share my queue for Blend") }
            }
        }
        if (editor.source == Source.DAILY) {
            Text("Today's picks from saved music. No new downloads.", style = MaterialTheme.typography.bodySmall)
        }
        OutlinedTextField(editor.prompt, { editor.prompt = it.take(240) }, Modifier.fillMaxWidth(),
            label = { Text("Mood, artist or occasion") }, placeholder = { Text("Padhai ke liye lo-fi") },
            maxLines = 2, trailingIcon = {
                IconButton(onClick = {
                    runCatching { voice.launch(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        .putExtra(RecognizerIntent.EXTRA_PROMPT, "Describe a mix or say play, pause, next or previous")) }
                        .onFailure { context.notice("No voice input app. Type a request instead.") }
                }) { Icon(Icons.Default.Mic, "Speak a request or playback command") }
            })
        if (showMoods || (visible == null && pending == null && editor.source != Source.BLEND) || visible?.songs?.isEmpty() == true) {
            Choices(listOf("Road trip", "Focus", "Gym", "Rainy night", "Romantic", "Retro", "Wedding", "Bhajan"), editor.prompt) {
                editor.prompt = if (editor.prompt == it) "" else it
            }
        }
        if (editor.expanded) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Your preferences", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = {
                    editor.prompt = ""; editor.omit = ""; editor.boost = ""; editor.language = ""
                    editor.order = Order.RELEVANCE; editor.count = 15
                    filters.edit().remove("omit").remove("boost").apply()
                }) { Text("Reset filters") }
            }
            if (!incognito) {
                OutlinedTextField(editor.favourites, {
                    editor.favourites = artistInput(it, editor.favourites)
                    filters.edit().putString("artists", editor.favourites).apply()
                }, Modifier.fillMaxWidth(), label = { Text("Favourite artists, comma separated") },
                    supportingText = { Text("Or paste Share for Blend from your earlier app. Only artist names are saved locally. Clear to forget.") })
            }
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
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { runMix(false) }, enabled = pending == null || editor.request(pending?.ai == true) != pending) {
                Text(when {
                    editor.source == Source.BLEND -> "Build Blend"
                    visible != null && visible.songs.isEmpty() -> "Try again"
                    visible != null && editor.source == Source.FOR_YOU -> "Refresh mix"
                    else -> "Build mix"
                })
            }
            if (!offline) OutlinedButton(onClick = { runMix(true) },
                enabled = pending == null && editor.prompt.isNotBlank() && cloudReady) { Text("AI DJ") }
            if (pending != null) TextButton({ pending = null }) { Text("Cancel") }
        }
        if (pending != null) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Text(if (pending?.ai == true) "Planning with your DJ…" else "Finding your picks…",
                style = MaterialTheme.typography.bodySmall)
        }
        if (visible == null || editor.expanded || visible.songs.isEmpty()) {
            if (!offline) Text(if (cloudReady) "AI DJ sends only the typed or spoken prompt to $provider. Provider fees may apply."
                else "AI Mix works without a key. For optional AI DJ, set a provider and key in Sound Tuner.",
                style = MaterialTheme.typography.bodySmall)
        }
        visible?.let { mix ->
            HorizontalDivider()
            Heading(if (editor.source == Source.BLEND) "Your Blend" else "Your mix", mix.summary)
            if (mix.songs.isEmpty() && editor.source == Source.COLLECTION && editor.prompt.isNotBlank()) {
                OutlinedButton(onClick = { editor.source = Source.DISCOVER; runMix(false) }) {
                    Text("Search online for this mood")
                }
            }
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
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                            mix.reasons[track.id]?.takeIf { it.isNotBlank() }?.let {
                                Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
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
