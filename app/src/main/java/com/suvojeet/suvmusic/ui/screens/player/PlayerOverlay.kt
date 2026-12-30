package com.suvojeet.suvmusic.ui.screens.player

import com.suvojeet.suvmusic.player.RelatedPlaylist
import com.suvojeet.suvmusic.studio.StudioShortcut
import com.suvojeet.suvmusic.core.model.Song

/**
 * Represents the currently active overlay on the Player screen.
 * Only one overlay can be visible at a time, preventing sheet "pileups"
 * and simplifying back-press handling.
 */
sealed interface PlayerOverlay {
    data object None : PlayerOverlay
    data object Queue : PlayerOverlay
    data class Studio(val start: StudioShortcut = StudioShortcut.MIX) : PlayerOverlay
    data object Lyrics : PlayerOverlay
    data object Related : PlayerOverlay
    data class Actions(
        val targetSong: Song? = null,
        val fromQueue: Boolean = false,
        val related: RelatedPlaylist? = null
    ) : PlayerOverlay {
        val fromRelated: Boolean get() = related != null
    }
    data object SleepTimer : PlayerOverlay
    data object OutputDevice : PlayerOverlay
    data object PlaybackSpeed : PlayerOverlay
    data object ListenTogether : PlayerOverlay
    data object Equalizer : PlayerOverlay
}

/** The overflow menu floats above the same Related list, including on wide screens. */
internal val PlayerOverlay.isBrowsingRelated: Boolean
    get() = this is PlayerOverlay.Related || (this is PlayerOverlay.Actions && fromRelated)
