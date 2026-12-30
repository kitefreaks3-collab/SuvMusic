package com.suvojeet.suvmusic.ui.screens.player.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.suvojeet.suvmusic.core.model.Song
import com.suvojeet.suvmusic.ui.components.DominantColors
import com.suvojeet.suvmusic.player.RelatedPlaylist
import com.suvojeet.suvmusic.ui.theme.SquircleShape

/**
 * One visit owns one list. A new track clears and refetches recommendations in
 * the background. Keep the first populated list and its selection until exit,
 * including while a row's menu is open. Reopening uses the latest results.
 */
@Composable
internal fun RelatedBrowser(
    relatedSongs: List<Song>,
    isLoading: Boolean,
    onAddToQueue: (List<Song>) -> Unit,
    onAddToPlaylist: (List<Song>) -> Unit,
    onPlay: (RelatedPlaylist) -> Unit,
    onMoreClick: (RelatedPlaylist) -> Unit,
    onClose: () -> Unit,
    dominantColors: DominantColors,
    isDarkTheme: Boolean,
    miniPlayer: @Composable () -> Unit = {}
) {
    var snapshot by remember { mutableStateOf<List<Song>?>(null) }
    val rows = snapshot ?: relatedSongs
    if (snapshot == null && rows.isNotEmpty()) {
        SideEffect { snapshot = rows.toList() }
    }
    var selected by remember { mutableStateOf(emptySet<Int>()) }
    fun addSelection(add: (List<Song>) -> Unit) {
        add(selected.sorted().mapNotNull { rows.getOrNull(it) })
        selected = emptySet()
    }

    RelatedSheet(
        isVisible = true, relatedSongs = rows, isLoading = isLoading && rows.isEmpty(),
        selectedIndices = selected,
        onToggleSelection = { index ->
            selected = if (index in selected) selected - index else selected + index
        },
        onSelectAll = {
            selected = if (selected.size == rows.size) emptySet() else rows.indices.toSet()
        },
        onClearSelection = { selected = emptySet() },
        onAddSelectedToQueue = { addSelection(onAddToQueue) },
        onAddSelectedToPlaylist = { addSelection(onAddToPlaylist) },
        onPlay = onPlay, onMoreClick = onMoreClick, onClose = onClose,
        dominantColors = dominantColors, isDarkTheme = isDarkTheme, miniPlayer = miniPlayer
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun RelatedSheet(
    isVisible: Boolean,
    relatedSongs: List<Song>,
    isLoading: Boolean,
    selectedIndices: Set<Int>,
    onToggleSelection: (Int) -> Unit,
    onSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
    onAddSelectedToQueue: () -> Unit,
    onAddSelectedToPlaylist: () -> Unit,
    onPlay: (RelatedPlaylist) -> Unit,
    onMoreClick: (RelatedPlaylist) -> Unit,
    onClose: () -> Unit,
    dominantColors: DominantColors,
    isDarkTheme: Boolean = androidx.compose.foundation.isSystemInDarkTheme(),
    miniPlayer: @Composable () -> Unit = {}
) {
    if (!isVisible) return
    
    val isSelectionMode = selectedIndices.isNotEmpty()
    val haptic = LocalHapticFeedback.current
    
    val backgroundColor = if (isDarkTheme) Color.Black else MaterialTheme.colorScheme.surface
    val contentColor = if (isDarkTheme) Color.White else Color.Black
    val secondaryContentColor = contentColor.copy(alpha = 0.6f)
    val glassArtwork = com.suvojeet.suvmusic.ui.components.glass.LocalGlassArtwork.current

    // A surface also prevents taps on empty space reaching the player behind us.
    Surface(modifier = Modifier.fillMaxSize(), color = backgroundColor) {
        // Related songs sit inside the player, so they get the player's own frosted
        // backdrop rather than a flat panel; without artwork it stays a plain tinted
        // surface.
        if (!glassArtwork?.artworkUrl.isNullOrBlank()) {
            com.suvojeet.suvmusic.ui.components.glass.ArtworkBlurBackdrop(
                artworkUrl = glassArtwork!!.artworkUrl,
                isDarkTheme = isDarkTheme,
                dominantColors = dominantColors,
                modifier = Modifier.fillMaxSize(),
                scrimAlpha = if (isDarkTheme) 0.72f else 0.60f
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                dominantColors.primary.copy(alpha = if (isDarkTheme) 0.15f else 0.1f),
                                backgroundColor
                            )
                        )
                    )
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Refined Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (isSelectionMode) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onClearSelection) {
                            Icon(Icons.Default.Close, "Close", tint = contentColor)
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            "${selectedIndices.size} Selected",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = contentColor
                        )
                    }
                    Row {
                        IconButton(onClick = onSelectAll) {
                            Icon(Icons.Default.SelectAll, "Select all", tint = contentColor)
                        }
                        IconButton(onClick = onAddSelectedToPlaylist) {
                            Icon(Icons.AutoMirrored.Filled.PlaylistAdd, "Add selection to playlist", tint = contentColor)
                        }
                        IconButton(onClick = onAddSelectedToQueue) {
                            Icon(Icons.Default.Add, "Add selection to queue", tint = contentColor)
                        }
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onClose) {
                            Icon(Icons.Default.KeyboardArrowDown, "Close", tint = contentColor, modifier = Modifier.size(32.dp))
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            "Related",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = contentColor
                        )
                    }
                }
            }

            if (isLoading && relatedSongs.isEmpty()) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = dominantColors.accent, strokeWidth = 3.dp, modifier = Modifier.size(40.dp))
                        Spacer(modifier = Modifier.height(16.dp))
                        Text("Finding similar music...", style = MaterialTheme.typography.bodyMedium, color = secondaryContentColor)
                    }
                }
            } else if (relatedSongs.isEmpty()) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text("No related songs found", color = secondaryContentColor.copy(alpha = 0.5f))
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    if (!isSelectionMode) {
                        item(key = "related_playback") {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = { RelatedPlaylist.from(relatedSongs)?.let(onPlay) },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = contentColor, contentColor = backgroundColor
                                    ),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                                ) {
                                    Icon(Icons.Default.PlayArrow, null, Modifier.size(20.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Play all")
                                }
                                FilledTonalButton(
                                    onClick = { RelatedPlaylist.shuffled(relatedSongs)?.let(onPlay) },
                                    enabled = relatedSongs.size > 1,
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = contentColor.copy(alpha = 0.12f),
                                        contentColor = contentColor
                                    ),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                                ) {
                                    Icon(Icons.Default.Shuffle, null, Modifier.size(20.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Shuffle play")
                                }
                            }
                        }
                    }
                    item(key = "related_title") {
                        Text(
                            "RECOMMENDATIONS",
                            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.sp, fontWeight = FontWeight.Bold),
                            color = secondaryContentColor,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
                        )
                    }
                    itemsIndexed(relatedSongs, key = { index, song -> "related_song_${index}_${song.id}" }) { index, song ->
                        ModernRelatedListItem(
                            song = song,
                            isSelected = selectedIndices.contains(index),
                            isSelectionMode = isSelectionMode,
                            onClick = {
                                if (isSelectionMode) {
                                    onToggleSelection(index)
                                } else {
                                    RelatedPlaylist.from(relatedSongs, index)?.let(onPlay)
                                }
                            },
                            onLongClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onToggleSelection(index)
                            },
                            onMoreClick = { RelatedPlaylist.from(relatedSongs, index)?.let(onMoreClick) },
                            dominantColors = dominantColors,
                            contentColor = contentColor,
                            secondaryContentColor = secondaryContentColor
                        )
                    }
                }
            }
            // Outside the scrollable area, above the device navigation inset.
            miniPlayer()
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ModernRelatedListItem(
    song: Song,
    isSelected: Boolean,
    isSelectionMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onMoreClick: () -> Unit,
    dominantColors: DominantColors,
    contentColor: Color,
    secondaryContentColor: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 2.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (isSelected) dominantColors.accent.copy(alpha = 0.15f) else Color.Transparent)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(contentAlignment = Alignment.Center) {
            AsyncImage(
                model = song.thumbnailUrl,
                contentDescription = null,
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(4.dp)),
                contentScale = ContentScale.Crop
            )
            
            if (isSelected) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.Black.copy(alpha = 0.4f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.Check,
                        contentDescription = "Selected",
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(16.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = song.title,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = song.artist,
                style = MaterialTheme.typography.bodySmall,
                color = secondaryContentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (isSelectionMode) {
            Checkbox(
                checked = isSelected,
                onCheckedChange = { onClick() },
                colors = CheckboxDefaults.colors(checkedColor = dominantColors.accent),
                modifier = Modifier.scale(0.85f)
            )
        } else {
            IconButton(onClick = onMoreClick) {
                Icon(
                    Icons.Default.MoreVert,
                    contentDescription = "More options for ${song.title}",
                    tint = secondaryContentColor.copy(alpha = 0.5f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
