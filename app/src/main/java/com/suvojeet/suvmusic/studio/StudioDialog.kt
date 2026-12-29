package com.suvojeet.suvmusic.studio

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.suvojeet.suvmusic.core.model.Song
import com.suvojeet.suvmusic.data.SessionManager
import com.suvojeet.suvmusic.di.bridge
import com.suvojeet.suvmusic.ui.viewmodel.PlayerViewModel

internal fun Context.notice(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

internal fun Context.share(text: String) {
    val intent = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    runCatching { startActivity(Intent.createChooser(intent, "Share from SuvMusic")) }
        .onFailure { notice("No sharing app available") }
}

@Composable
internal fun Heading(title: String, hint: String = "") {
    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    if (hint.isNotBlank()) Text(hint, style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Choices(options: List<String>, selected: String, empty: String = "All", change: (String) -> Unit) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (option in options) FilterChip(selected = selected == option, onClick = { change(option) },
            label = { Text(option.ifBlank { empty }) })
    }
}

@Composable
internal fun ColumnPage(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
}

@Composable
internal fun StudioDialog(
    vm: PlayerViewModel, song: Song, settings: SessionManager, start: StudioShortcut,
    close: () -> Unit, openRoom: () -> Unit, openEq: () -> Unit, openDevices: () -> Unit
) {
    val context = LocalContext.current
    val deps = remember { bridge(context.applicationContext) }
    val state by vm.playbackInfo.collectAsStateWithLifecycle()
    val mixer = remember { StudioMix(deps) }
    val mixState = remember(start) { MixEditor().apply { if (start == StudioShortcut.BLEND) source = Source.BLEND } }
    StudioShell(song, state.isPlaying, vm::togglePlayPause, vm::seekToNext, close, openRoom, start.tab) { tab ->
        when (tab) {
            0 -> MixPage(vm, mixer, mixState, deps, settings)
            1 -> SingPage(vm, song, deps.spatialAudioProcessor())
            2 -> MomentsPage(vm.playerState, vm::seekTo, { vm.listenTogetherManager.isInRoom }, song)
            3 -> SoundPage(vm, settings, openEq, openDevices)
        }
    }
}

@Composable
internal fun StudioShell(
    song: Song, playing: Boolean, playPause: () -> Unit, next: () -> Unit,
    close: () -> Unit, openRoom: () -> Unit, initialTab: Int = 0, page: @Composable (Int) -> Unit
) {
    var tab by rememberSaveable(initialTab) { mutableIntStateOf(initialTab) }
    val labels = listOf("Mix", "Sing", "Moments", "Sound")
    val icons = listOf(Icons.Default.AutoAwesome, Icons.Default.Mic, Icons.Default.Bookmarks, Icons.Default.Tune)
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.safeDrawingPadding().imePadding().fillMaxSize().widthIn(max = 720.dp)) {
                Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Music Studio", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold)
                    IconButton(onClick = openRoom) { Icon(Icons.Default.Group, "Listen together") }
                    IconButton(onClick = close) { Icon(Icons.Default.Close, "Close Studio") }
                }
                Surface(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
                    Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        AsyncImage(model = song.thumbnailUrl, contentDescription = null, contentScale = ContentScale.Crop,
                            modifier = Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)))
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Text(song.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold)
                            Text(song.artist, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        FilledIconButton(onClick = playPause) {
                            Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                                if (playing) "Pause" else "Play")
                        }
                        IconButton(onClick = next) { Icon(Icons.Default.SkipNext, "Next") }
                    }
                }
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    page(tab)
                }
                NavigationBar(windowInsets = WindowInsets(0,0,0,0)) {
                    labels.forEachIndexed { index, label ->
                        NavigationBarItem(selected = tab == index, onClick = { tab = index },
                            icon = { Icon(icons[index], null) }, label = { Text(label, maxLines = 1) })
                    }
                }
            }
        }
    }
}
