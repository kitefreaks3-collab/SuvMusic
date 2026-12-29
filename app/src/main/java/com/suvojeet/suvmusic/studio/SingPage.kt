package com.suvojeet.suvmusic.studio

import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import com.suvojeet.suvmusic.core.model.Song
import com.suvojeet.suvmusic.player.SpatialAudioProcessor
import com.suvojeet.suvmusic.providers.lyrics.LyricsLine
import com.suvojeet.suvmusic.ui.viewmodel.PlayerViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private val languages = mapOf("Hindi" to "hi", "English" to "en", "Bengali" to "bn",
    "Tamil" to "ta", "Telugu" to "te", "Urdu" to "ur", "Korean" to "ko", "Japanese" to "ja",
    "Spanish" to "es", "French" to "fr")

private suspend fun translate(lines: List<LyricsLine>, from: String, to: String): List<String> {
    val client = Translation.getClient(TranslatorOptions.Builder()
        .setSourceLanguage(languages.getValue(from)).setTargetLanguage(languages.getValue(to)).build())
    try {
        client.downloadModelIfNeeded(DownloadConditions.Builder().requireWifi().build()).await()
        val seen = mutableMapOf<String, String>()
        return lines.take(600).map { line ->
            val text = line.text.trim().take(700)
            if (text.isBlank()) "" else seen.getOrPut(text) { client.translate(text).await() }
        }
    } finally { client.close() }
}

// Item 0 is the controls, item 1 the pinned toolbar. Keep the highlighted line below it.
private fun androidx.compose.foundation.lazy.LazyListState.stickyHeight() =
    layoutInfo.visibleItemsInfo.firstOrNull { it.index == 1 }?.size ?: 0

@Composable
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
internal fun SingPage(vm: PlayerViewModel, song: Song, dsp: SpatialAudioProcessor) {
    val lyrics by vm.lyricsState.collectAsStateWithLifecycle()
    val pending by vm.isFetchingLyrics.collectAsStateWithLifecycle()
    val lines = lyrics?.lines.orEmpty()
    var reduction by remember(song.id) { mutableFloatStateOf(0f) }
    var duet by remember { mutableStateOf(false) }
    var follow by remember { mutableStateOf(true) }
    var mode by remember(song.id) { mutableStateOf("Original") }
    var from by remember { mutableStateOf("Hindi") }
    var to by remember { mutableStateOf("English") }
    var translating by remember(song.id, from, to, mode) { mutableStateOf(false) }
    var extra by remember(lines, from, to, mode) { mutableStateOf(emptyList<String>()) }
    var message by remember(lines, from, to, mode) { mutableStateOf("") }
    DisposableEffect(song.id, dsp) { onDispose { dsp.setCenterReduction(0) } }
    LaunchedEffect(reduction, song.id) { dsp.setCenterReduction(reduction.roundToInt()) }
    LaunchedEffect(lines, mode, from, to, translating) {
        if (lines.isEmpty()) return@LaunchedEffect
        if (mode == "Translate" && !translating) { extra = emptyList(); message = ""; return@LaunchedEffect }
        try {
            if (mode == "Roman" && Build.VERSION.SDK_INT >= 29) {
                extra = withContext(Dispatchers.Default) {
                    val roman = android.icu.text.Transliterator.getInstance("Any-Latin")
                    lines.take(600).map { roman.transliterate(it.text.take(700)) }
                }
            } else if (mode == "Translate" && translating) {
                message = "Preparing on-device translation over Wi-Fi…"
                extra = translate(lines, from, to)
                message = "Translated by Google · automatic translations can contain errors."
            }
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { message = "Unavailable. Check Wi-Fi, model support or original lyrics." }
    }
    val timed = lyrics?.isSynced == true
    val active by remember(lines, timed) {
        vm.playerState.map { p ->
            if (timed) lines.indexOfLast { it.startTimeMs <= p.currentPosition } else -1
        }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = -1)
    val scroll = rememberLazyListState()
    val scope = rememberCoroutineScope()
    LaunchedEffect(active, follow, lines) {
        if (follow && active >= 0 && active in lines.indices) {
            // Leave the controls reachable until the singer scrolls to the lyrics.
            if (scroll.firstVisibleItemIndex >= 1) scroll.animateScrollToItem(active + 2, -scroll.stickyHeight())
        }
    }
    LazyColumn(Modifier.fillMaxSize(), state = scroll, contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Heading("Vocal reduction · ${reduction.roundToInt()}%",
                    "Reduces centred sounds on stereo tracks, including some instruments. Resets when you leave Sing.")
                Slider(reduction, { reduction = it }, valueRange = 0f..100f)
                Choices(listOf("Original", "Light", "Strong"), when (reduction.roundToInt()) {
                    0 -> "Original"; 45 -> "Light"; 90 -> "Strong"; else -> ""
                }) { reduction = when (it) { "Light" -> 45f; "Strong" -> 90f; else -> 0f } }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FilterChip(duet, { duet = !duet }, label = { Text("Duet · A / B") })
                    Spacer(Modifier.width(8.dp))
                    FilterChip(follow, { follow = !follow }, label = { Text("Follow") }, enabled = timed)
                }
                Choices(if (Build.VERSION.SDK_INT >= 29) listOf("Original","Roman","Translate") else listOf("Original","Translate"), mode) { mode = it }
                if (mode == "Translate") {
                    Heading("From $from to $to", "First use downloads language models over Wi-Fi. Up to 600 lines per song.")
                    Choices(languages.keys.toList(), from) { from = it }
                    Choices(languages.keys.toList(), to) { to = it }
                    Button(onClick = { translating = !translating }, enabled = from != to && lines.isNotEmpty()) {
                        Text(if (translating) "Stop translation" else "Translate on device")
                    }
                }
                if (message.isNotBlank()) Text(message)
                if (lines.isEmpty()) Text(if (pending) "Looking for lyrics…" else "No lyrics available. Try another source or import an LRC file in Lyrics.")
                else if (timed) {
                    FilledTonalButton(onClick = {
                        follow = true
                        scope.launch { scroll.animateScrollToItem(active.coerceAtLeast(0) + 2, -scroll.stickyHeight()) }
                    }) { Text("Follow current line") }
                    Text("Tap a line to seek. Choose Browse to scroll freely.", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        stickyHeader {
            Surface(color = MaterialTheme.colorScheme.surface) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    TextButton({
                        follow = false
                        scope.launch { scroll.animateScrollToItem(0) }
                    }) { Text("Controls") }
                    Spacer(Modifier.weight(1f))
                    TextButton({ follow = !follow }, enabled = timed) { Text(if (follow) "Browse" else "Follow") }
                    if (reduction > 0) TextButton({ reduction = 0f }) { Text("Restore vocals") }
                }
            }
        }
        itemsIndexed(lines) { i, line ->
            val right = duet && i % 2 == 1
            val align = if (right) TextAlign.End else TextAlign.Start
            val highlight = i == active
            val start = if (!duet) "" else if (right) "B   " else "A   "
            Column(Modifier.fillMaxWidth().clickable(enabled = timed) { vm.seekTo(line.startTimeMs.coerceAtLeast(0)) }
                .padding(vertical = 8.dp)) {
                Text(start + line.text, Modifier.fillMaxWidth(), textAlign = align,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = if (highlight) FontWeight.Bold else FontWeight.Normal,
                    color = if (highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                val secondary = extra.getOrNull(i) ?: line.translation
                if (!secondary.isNullOrBlank() && secondary != line.text) Text(secondary,
                    Modifier.fillMaxWidth(), textAlign = align, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
