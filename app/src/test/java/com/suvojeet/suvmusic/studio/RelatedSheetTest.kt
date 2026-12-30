package com.suvojeet.suvmusic.studio

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.suvojeet.suvmusic.core.model.Song
import com.suvojeet.suvmusic.core.model.SongSource
import com.suvojeet.suvmusic.player.RelatedPlaylist
import com.suvojeet.suvmusic.ui.components.DominantColors
import com.suvojeet.suvmusic.ui.components.SongActionsSheet
import com.suvojeet.suvmusic.ui.screens.player.components.RelatedSheet
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class, qualifiers = "w360dp-h800dp-port-xxhdpi")
class RelatedSheetTest {
    @get:Rule val compose = createComposeRule()

    private val rows = List(6) { Song("s$it", "Track $it", "Band", "", 80000L, null, SongSource.LOCAL) }
    private val recommendations = mutableStateOf(rows)
    private val selected = mutableStateOf<Set<Int>>(emptySet())
    private val menu = mutableStateOf<RelatedPlaylist?>(null)
    private var played: RelatedPlaylist? = null

    private fun show() {
        compose.setContent {
            MaterialTheme {
                Box(Modifier.width(320.dp)) {
                    RelatedSheet(
                        isVisible = true, relatedSongs = recommendations.value, isLoading = false,
                        selectedIndices = selected.value,
                        onToggleSelection = { selected.value = setOf(it) },
                        onSelectAll = { selected.value = recommendations.value.indices.toSet() },
                        onClearSelection = { selected.value = emptySet() },
                        onAddSelectedToQueue = {}, onAddSelectedToPlaylist = {},
                        onPlay = { played = it }, onMoreClick = { menu.value = it },
                        onClose = {}, dominantColors = DominantColors()
                    )
                }
                menu.value?.let { list ->
                    SongActionsSheet(
                        song = list.song, isVisible = true, onDismiss = { menu.value = null },
                        onPlayFromHere = { played = list },
                        onShuffleFromHere = { played = list.shuffledFromHere() }
                    )
                }
            }
        }
    }

    @Test fun compactHeaderAndRowUseTheDisplayedQueue() {
        show()
        compose.onNodeWithText("Play all").assertIsDisplayed().assertHeightIsAtLeast(48.dp).performClick()
        compose.runOnIdle {
            assertEquals(rows, played?.songs)
            assertEquals(0, played?.startIndex)
            played = null
        }
        compose.onNodeWithText("Shuffle play").assertIsDisplayed().assertHeightIsAtLeast(48.dp).performClick()
        compose.runOnIdle {
            assertEquals(rows.toSet(), played?.songs?.toSet())
            assertEquals(0, played?.startIndex)
        }
        compose.onNodeWithText("Track 2").performClick()
        compose.runOnIdle {
            assertEquals(2, played?.startIndex)
            assertEquals(rows, played?.songs)
        }
    }

    @Test fun realOverflowActionsUseSnapshotEvenIfListChanged() {
        show()
        compose.onNodeWithContentDescription("More options for Track 2").performClick()
        compose.onNodeWithText("Start Radio").assertExists()
        compose.runOnIdle { recommendations.value = rows.reversed() }
        compose.onNodeWithText("Play from here").performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(rows, played?.songs)
            assertEquals(2, played?.startIndex)
            played = null
        }
        compose.onNodeWithContentDescription("More options for Track 4").performClick()
        compose.onNodeWithText("Shuffle from here").performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(rows[4], played?.song)
            assertEquals(rows.toSet(), played?.songs?.toSet())
            assertEquals(0, played?.startIndex)
        }
    }

    @Test fun longPressStillSelectsAndEmptyOrSingleRowIsSafe() {
        show()
        compose.onNodeWithText("Track 1").performTouchInput { longClick() }
        compose.onNodeWithText("1 Selected").assertExists()
        compose.onNodeWithText("Play all").assertDoesNotExist()
        compose.onNodeWithText("Shuffle play").assertDoesNotExist()
        compose.onNodeWithContentDescription("Add selection to playlist").assertHasClickAction()
        compose.onNodeWithContentDescription("Add selection to queue").assertHasClickAction()
        compose.onNodeWithContentDescription("Close").performClick()
        compose.runOnIdle {
            assertNull(played)
            recommendations.value = rows.take(1)
        }
        compose.onNodeWithText("Shuffle play").assertIsNotEnabled()
        compose.onNodeWithText("Play all").performClick()
        compose.runOnIdle {
            assertEquals(rows.take(1), played?.songs)
            recommendations.value = emptyList()
        }
        compose.onNodeWithText("No related songs found").assertIsDisplayed()
        compose.onNodeWithText("Play all").assertDoesNotExist()
        compose.onNodeWithText("Shuffle play").assertDoesNotExist()
    }
}
