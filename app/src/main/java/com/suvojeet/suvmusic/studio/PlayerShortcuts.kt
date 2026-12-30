package com.suvojeet.suvmusic.studio

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.suvojeet.suvmusic.ui.components.DominantColors
import com.suvojeet.suvmusic.ui.screens.player.components.playerChipSurface
import com.suvojeet.suvmusic.ui.screens.player.components.playerChipTint

enum class StudioShortcut(val label: String, val tab: Int) {
    MIX("AI Mix", 0), BLEND("Blend", 0), SING("Sing", 1), MOMENTS("Moments", 2), SOUND("Sound", 3)
}

/** A single, always visible row. No horizontal swipe competes with the player's gestures. */
@Composable
internal fun PlayerShortcuts(dominantColors: DominantColors, open: (StudioShortcut) -> Unit) {
    val tint = dominantColors.playerChipTint()
    BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        val compact = maxWidth < 304.dp || LocalDensity.current.fontScale > 1.15f
        // On narrow screens shrink the gaps first to preserve 48 dp tap targets.
        val count = StudioShortcut.entries.size
        val gap = ((maxWidth - 48.dp * count) / (count - 1)).coerceIn(0.dp, 8.dp)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StudioShortcut.entries.forEach { item ->
                val icon = when (item) {
                    StudioShortcut.MIX -> Icons.Filled.AutoAwesome
                    StudioShortcut.BLEND -> Icons.Filled.Group
                    StudioShortcut.SING -> Icons.Filled.Mic
                    StudioShortcut.MOMENTS -> Icons.Filled.Bookmarks
                    StudioShortcut.SOUND -> Icons.Filled.Tune
                }
                val label = if (compact && item == StudioShortcut.MOMENTS) "Notes" else item.label
                Column(
                    Modifier.weight(if (item == StudioShortcut.MOMENTS && !compact) 1.28f else 1f)
                        .playerChipSurface(dominantColors)
                        .clickable(role = Role.Button, onClickLabel = "Open " + item.label) { open(item) }
                        .heightIn(min = 48.dp).padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically)
                ) {
                    Icon(icon, null, tint = tint, modifier = Modifier.size(19.dp))
                    Text(label, color = tint, fontWeight = FontWeight.SemiBold, maxLines = 1,
                        style = MaterialTheme.typography.labelSmall, fontSize = 11.sp,
                        overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
