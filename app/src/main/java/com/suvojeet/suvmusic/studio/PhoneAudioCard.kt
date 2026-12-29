package com.suvojeet.suvmusic.studio

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

private const val MOTO_AUDIO = "com.motorola.dolby.dolbyui"

private fun Context.dolbyLauncher(): Intent? =
    runCatching { packageManager.getLaunchIntentForPackage(MOTO_AUDIO) }.getOrNull()

/** A launcher can disappear after the screen is opened, or be hidden by the OEM. */
internal fun openAudioSettings(dolby: Intent?, launch: (Intent) -> Unit): Boolean {
    if (dolby != null && runCatching { launch(dolby) }.isSuccess) return true
    return runCatching { launch(Intent(Settings.ACTION_SOUND_SETTINGS)) }.isSuccess
}

@Composable
internal fun PhoneAudioCard(enabled: Boolean, onToggle: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val dolby = remember(context) { context.dolbyLauncher() }
    PhoneAudioControls(enabled, onToggle, modifier, dolby != null) {
        if (!openAudioSettings(dolby) { context.startActivity(it) }) {
            context.notice("Open Sound & vibration in your phone settings.")
        }
    }
}

@Composable
internal fun PhoneAudioControls(
    enabled: Boolean, onToggle: (Boolean) -> Unit, modifier: Modifier = Modifier,
    hasDolbyLauncher: Boolean, onOpen: () -> Unit
) {
    Card(modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .toggleable(enabled, role = Role.Switch, onValueChange = onToggle),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Use phone effects", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Switch(checked = enabled, onCheckedChange = null)
            }
            Text(
                if (enabled) "Choose Dolby Atmos in your phone’s sound settings. SuvMusic pauses EQ, spatial audio, volume effects and audio offload. Your presets stay saved."
                else "Turn on to use your phone’s sound processing without layering SuvMusic effects.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (enabled) {
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = onOpen) {
                    Text(if (hasDolbyLauncher) "Open Dolby Atmos" else "Open sound settings")
                }
            }
        }
    }
}
