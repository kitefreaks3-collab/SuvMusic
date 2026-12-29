package com.suvojeet.suvmusic.studio

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.suvojeet.suvmusic.core.model.AudioQuality
import com.suvojeet.suvmusic.data.SessionManager
import com.suvojeet.suvmusic.ui.viewmodel.PlayerViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
private fun Toggle(label: String, flow: Flow<Boolean>, update: suspend (Boolean) -> Unit) {
    val value by flow.collectAsStateWithLifecycle(initialValue = false)
    val scope = rememberCoroutineScope()
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(checked = value, onCheckedChange = { scope.launch { update(it) } })
    }
}

@Composable
internal fun SoundPage(vm: PlayerViewModel, settings: SessionManager, openEq: () -> Unit, openDevices: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val phone by settings.phoneEffectsFlow.collectAsStateWithLifecycle(initialValue = settings.isEdgeNeo)
    val wifi by settings.wifiAudioQualityFlow.collectAsStateWithLifecycle(initialValue = AudioQuality.HIGH)
    val mobile by settings.mobileAudioQualityFlow.collectAsStateWithLifecycle(initialValue = AudioQuality.AUTO)
    val fade by settings.crossfadeMsFlow.collectAsStateWithLifecycle(initialValue = 0)
    var drag by remember { mutableStateOf<Float?>(null) }
    val state by vm.playbackInfo.collectAsStateWithLifecycle()
    val format by remember(vm) { vm.playerState.map { it.audioFormatDisplay }.distinctUntilChanged() }
        .collectAsStateWithLifecycle(initialValue = "Unknown")
    val selectFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.playFromLocalUri(context, uri)
    }
    val options = AudioQuality.entries.map { it.name }
    ColumnPage {
        Heading(if (settings.isEdgeNeo) "Edge 50 Neo" else "Playback profile",
            "Current source · $format. Quality choices apply to new streams. Your source and device determine the actual output.")
        PhoneAudioCard(phone, { scope.launch { settings.setPhoneEffects(it) } })
        Row {
            if (!phone) TextButton(openEq) { Text("Equalizer") }
            TextButton(onClick = {
                val shown = android.os.Build.VERSION.SDK_INT >= 34 && runCatching {
                    android.media.MediaRouter2.getInstance(context).showSystemOutputSwitcher()
                }.getOrDefault(false)
                if (!shown) openDevices()
            }) { Text("Output") }
            TextButton({ selectFile.launch(arrayOf("audio/*")) }) { Text("Open audio") }
        }
        Text("Wi-Fi")
        Choices(options, wifi.name) { scope.launch { settings.setWifiAudioQuality(AudioQuality.valueOf(it)) } }
        Text("Mobile data")
        Choices(options, mobile.name) { scope.launch { settings.setMobileAudioQuality(AudioQuality.valueOf(it)) } }
        HorizontalDivider()
        Heading("Transitions", "Fade out and in between tracks. Set zero to disable.")
        Text("Crossfade · ${((drag ?: fade.toFloat()) / 1000).roundToInt()} s")
        Slider(value = drag ?: fade.toFloat(), onValueChange = { drag = it }, steps = 11,
            valueRange = 0f..12000f, onValueChangeFinished = {
                val ms = (drag ?: fade.toFloat()).roundToInt()
                scope.launch { settings.setCrossfadeMs(ms); drag = null }
            })
        Toggle("AutoMix queue", settings.automixEnabledFlow, settings::setAutomix)
        Tempo(vm, state.currentSong?.id.orEmpty(), state.playbackSpeed, state.pitch)
        Heading("Practice speed")
        Choices(listOf("0.75", "0.9", "1.0", "1.1", "1.25"), state.playbackSpeed.toString()) {
            vm.setPlaybackParameters(it.toFloat(), state.pitch)
        }
        Heading("Pitch")
        Choices(listOf("0.8", "0.9", "1.0", "1.1", "1.2"), state.pitch.toString()) {
            vm.setPlaybackParameters(state.playbackSpeed, it.toFloat())
        }
        OutlinedButton({ vm.setPlaybackParameters(1f, 1f) }) { Text("Reset speed and pitch") }
        HorizontalDivider()
        Heading("Listening controls", "Keep haptics and animated artwork off to save battery. DJ introductions follow the Bluetooth-only setting.")
        if (!phone) Toggle("Spatial audio (Audio AR)", settings.audioArEnabledFlow, settings::setAudioArEnabled)
        Toggle("Music haptics", settings.musicHapticsEnabledFlow, settings::setMusicHapticsEnabled)
        Toggle("Animated player background", settings.playerAnimatedBackgroundFlow, settings::setPlayerAnimatedBackground)
        Toggle("Announce each track", settings.speakSongDetailsEnabledFlow, settings::setSpeakSongDetailsEnabled)
        Toggle("Speak only on Bluetooth", settings.announceBluetoothOnlyFlow, settings::setAnnounceBluetoothOnly)
        HorizontalDivider()
        FileTools()
    }
}
