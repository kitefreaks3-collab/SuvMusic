package com.suvojeet.suvmusic.studio

import com.suvojeet.suvmusic.core.model.PlayerState
import com.suvojeet.suvmusic.core.model.RepeatMode
import com.suvojeet.suvmusic.core.model.Song
import com.suvojeet.suvmusic.core.model.SongSource
import com.suvojeet.suvmusic.player.RelatedPlaylist
import com.suvojeet.suvmusic.ui.screens.player.PlayerOverlay
import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class RelatedPlaylistTest {
    private val rows = List(11) {
        Song("row-$it", "Track $it", "Artist", "", 100000, null, SongSource.LOCAL)
    }

    @Test fun selectedSongKeepsEarlierAndFollowingRows() {
        for (i in rows.indices) {
            val selection = requireNotNull(RelatedPlaylist.from(rows, i))
            val state = selection.initialState(PlayerState())
            assertEquals(rows, state.queue)
            assertEquals(i, state.currentIndex)
            assertEquals(rows[i], state.currentSong)
            assertEquals(rows.getOrNull(i + 1), state.queue.getOrNull(state.currentIndex + 1))
            assertEquals(i > 0, state.hasPrevious)
            assertEquals(i != rows.lastIndex, state.hasNext)
        }
    }

    @Test fun sheetSelectionSurvivesRecommendationRefresh() {
        val visible = rows.toMutableList()
        val snapshot = requireNotNull(RelatedPlaylist.from(visible, 2))
        val overlay = PlayerOverlay.Actions(snapshot.song, related = snapshot)
        visible.clear()
        assertEquals(rows, overlay.related?.songs)
        assertEquals(rows[2], overlay.targetSong)
        assertTrue(overlay.fromRelated)
        assertFalse(PlayerOverlay.Actions(rows[2], fromQueue = true).fromRelated)
    }

    @Test fun newRelatedListOverridesPreviousRadioAndRepeatOne() {
        val old = PlayerState(
            queue = rows.reversed(), currentIndex = 1, currentPosition = 78400,
            shuffleEnabled = true, isRadioMode = true, isAutoplayEnabled = true,
            repeatMode = RepeatMode.ONE, error = "previous"
        )
        val pick = requireNotNull(RelatedPlaylist.from(rows.take(1)))
        val state = pick.initialState(old)
        assertFalse(state.isAutoplayEnabled || state.isRadioMode || state.shuffleEnabled || state.hasNext)
        assertEquals(RepeatMode.OFF, state.repeatMode)
        assertEquals(0L, state.currentPosition)
        assertNull(state.error)
        assertEquals(RepeatMode.ALL, pick.initialState(old.copy(repeatMode = RepeatMode.ALL)).repeatMode)
    }

    @Test fun shuffleCoversEachRowExactlyOnceAndCanPinAnyFirstSong() {
        val orders = mutableSetOf<List<Song>>()
        for (seed in 0 until 160) {
            val random = Random(seed)
            val shuffled = requireNotNull(RelatedPlaylist.shuffled(rows, random))
            assertEquals(0, shuffled.startIndex)
            assertEquals(rows.size, shuffled.songs.size)
            assertEquals(rows.toSet(), shuffled.songs.toSet())
            orders.add(shuffled.songs)
            val index = seed % rows.size
            val pinned = requireNotNull(RelatedPlaylist.from(rows, index)).shuffledFromHere(random)
            assertEquals(0, pinned.startIndex)
            assertEquals(rows[index], pinned.song)
            assertEquals(rows.size, pinned.songs.size)
            assertEquals(rows.toSet(), pinned.songs.toSet())
        }
        assertTrue(orders.size > 1)
    }

    @Test fun repeatedIdsUseRowIndexWithoutDroppingAnyOccurrences() {
        val repeated = listOf(rows[0], rows[1], rows[0].copy(title = "Other version"))
        val selected = requireNotNull(RelatedPlaylist.from(repeated, 2))
        val mixed = selected.shuffledFromHere(Random(40))
        assertEquals(repeated[2], mixed.song)
        assertEquals(repeated.take(2).toSet(), mixed.songs.drop(1).toSet())
    }

    @Test fun emptyStaleAndSingleSongSelectionsAreSafe() {
        assertNull(RelatedPlaylist.from(emptyList()))
        assertNull(RelatedPlaylist.shuffled(emptyList()))
        assertNull(RelatedPlaylist.from(rows, -1))
        assertNull(RelatedPlaylist.from(rows, rows.size))
        assertEquals(rows.take(1), RelatedPlaylist.shuffled(rows.take(1))?.songs)
        assertEquals(rows.take(1), RelatedPlaylist.from(rows.take(1))?.shuffledFromHere()?.songs)
    }
}
