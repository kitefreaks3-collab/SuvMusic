package com.suvojeet.suvmusic.player

import com.suvojeet.suvmusic.core.model.PlayerState
import com.suvojeet.suvmusic.core.model.RepeatMode
import com.suvojeet.suvmusic.core.model.Song
import kotlin.random.Random

/**
 * A snapshot of the visible recommendations. Retain earlier rows for Previous
 * and capture the row number so a refresh cannot change a pending menu action.
 */
class RelatedPlaylist private constructor(val songs: List<Song>, val startIndex: Int) {
    val song: Song get() = songs[startIndex]

    /** Play this row first, then every other row once, including rows above it. */
    fun shuffledFromHere(random: Random = Random.Default): RelatedPlaylist {
        val rest = songs.toMutableList()
        val first = rest.removeAt(startIndex)
        rest.shuffle(random)
        rest.add(0, first)
        return RelatedPlaylist(rest, 0)
    }

    // Order is explicit even for a shuffled list. Media3 must not shuffle it twice.
    internal fun initialState(previous: PlayerState): PlayerState = previous.copy(
        queue = songs, currentIndex = startIndex, currentSong = song,
        currentPosition = 0L, bufferedPercentage = 0, isLoading = true, error = null,
        shuffleEnabled = false, isRadioMode = false, isAutoplayEnabled = false,
        repeatMode = if (previous.repeatMode == RepeatMode.ONE) RepeatMode.OFF else previous.repeatMode
    )

    companion object {
        fun from(songs: List<Song>, index: Int = 0): RelatedPlaylist? =
            if (index in songs.indices) RelatedPlaylist(songs.toList(), index) else null

        fun shuffled(songs: List<Song>, random: Random = Random.Default): RelatedPlaylist? =
            if (songs.isEmpty()) null else RelatedPlaylist(songs.shuffled(random), 0)
    }
}
