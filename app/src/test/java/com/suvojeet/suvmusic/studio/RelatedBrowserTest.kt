package com.suvojeet.suvmusic.studio

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.suvojeet.suvmusic.core.model.Song
import com.suvojeet.suvmusic.core.model.SongSource
import com.suvojeet.suvmusic.data.SessionManager
import com.suvojeet.suvmusic.player.RelatedPlaylist
import com.suvojeet.suvmusic.ui.components.DominantColors
import com.suvojeet.suvmusic.ui.components.SongActionsSheet
import com.suvojeet.suvmusic.ui.components.player.CollapsedMiniPlayer
import com.suvojeet.suvmusic.ui.components.player.MiniPlayerHeight
import com.suvojeet.suvmusic.ui.screens.player.PlayerOverlay
import com.suvojeet.suvmusic.ui.screens.player.isBrowsingRelated
import com.suvojeet.suvmusic.ui.screens.player.components.RelatedBrowser
import org.junit.After
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.compose.KoinIsolatedContext
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class, qualifiers = "w360dp-h800dp-port-xxhdpi")
class RelatedBrowserTest {
    @get:Rule val compose = createComposeRule()
    private val tracks = List(24) { Song("r$it", "Song $it", "Artist", "", 80000L, null, SongSource.LOCAL) }
    private val fresh = tracks[0].copy(id = "fresh", title = "New recommendation")
    private val recommendations = mutableStateOf(tracks)
    private val overlay = mutableStateOf<PlayerOverlay>(PlayerOverlay.Related)
    private val playing = mutableStateOf(true)
    private val current = mutableStateOf(tracks[0].copy(title = "Original song"))
    private var started: RelatedPlaylist? = null
    private var selected = emptyList<Song>()

    // Compose can cache a global default scope between Robolectric tests.
    // Give each composition its own app and real artwork preferences.
    private val playerSettings = koinApplication {
        modules(module { single { SessionManager(RuntimeEnvironment.getApplication()) } })
    }

    @After fun releasePlayerSettings() {
        playerSettings.close()
    }

    private fun play(list: RelatedPlaylist) {
        started = list
        current.value = list.song
        // A track change clears recommendations before the new request returns.
        recommendations.value = emptyList()
    }

    private fun show() {
        compose.setContent {
            MaterialTheme {
                Box(Modifier.width(320.dp)) {
                    if (overlay.value.isBrowsingRelated) {
                        RelatedBrowser(
                            relatedSongs = recommendations.value, isLoading = recommendations.value.isEmpty(),
                            onAddToQueue = { selected = it }, onAddToPlaylist = { selected = it },
                            onPlay = ::play,
                            onMoreClick = { overlay.value = PlayerOverlay.Actions(it.song, related = it) },
                            onClose = { fail("Playing music must not dismiss the list") },
                            dominantColors = DominantColors(), isDarkTheme = false
                        ) {
                            KoinIsolatedContext(playerSettings) {
                                CollapsedMiniPlayer(
                                    song = current.value, isPlaying = playing.value,
                                    dominantColors = DominantColors(), progressProvider = { 0.25f },
                                    onPlayPause = { playing.value = !playing.value },
                                    onNext = { current.value = tracks[4] },
                                    onClose = { fail("Unexpected stop") },
                                    onTap = { overlay.value = PlayerOverlay.None },
                                    modifier = Modifier.height(MiniPlayerHeight).testTag("mini")
                                )
                            }
                        }
                    } else {
                        Text("Full player")
                    }
                }
                (overlay.value as? PlayerOverlay.Actions)?.related?.let { list ->
                    SongActionsSheet(
                        song = list.song, isVisible = true,
                        onDismiss = { overlay.value = PlayerOverlay.Related },
                        onPlayFromHere = { play(list) },
                        onShuffleFromHere = { play(list.shuffledFromHere()) }
                    )
                }
            }
        }
    }

    private fun checkBar() {
        compose.onNodeWithText("Related").assertIsDisplayed()
        compose.onNodeWithText("Full player").assertDoesNotExist()
        compose.onNodeWithTag("mini").assertIsDisplayed().assertHeightIsAtLeast(64.dp)
    }

    @Test fun playPauseAndNextKeepListUntilExplicitExpansionAndReopenRefreshes() {
        recommendations.value = emptyList()
        show()
        compose.onNodeWithText("Finding similar music...").assertIsDisplayed()
        compose.runOnIdle { recommendations.value = tracks }
        compose.onNodeWithText("Song 3").performClick()
        checkBar()
        compose.runOnIdle {
            assertEquals(tracks[3], started?.song)
            recommendations.value = listOf(fresh)
        }
        compose.onNodeWithText(fresh.title).assertDoesNotExist()
        compose.onNodeWithContentDescription("Pause").performClick()
        compose.onNodeWithContentDescription("Play").performClick()
        compose.onNodeWithContentDescription("Next").performClick()
        checkBar()
        compose.onNodeWithTag("mini").assertTextContains("Song 4").performClick()
        compose.onNodeWithText("Full player").assertIsDisplayed()
        compose.runOnIdle { overlay.value = PlayerOverlay.Related }
        compose.onNodeWithText(fresh.title).assertIsDisplayed()
    }

    @Test fun menuKeepsLastRowsInPlaceAndAbovePlayerDuringShuffleAndRefresh() {
        show()
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(tracks.size + 1)
        val last = compose.onNodeWithContentDescription("More options for Song 23")
        val bar = compose.onNodeWithTag("mini")
        val before = last.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue(before.bottom <= bar.fetchSemanticsNode().boundsInRoot.top)
        for (action in listOf("Play from here", "Shuffle from here")) {
            last.performClick()
            compose.onNodeWithText(action).performScrollTo().performClick()
            compose.runOnIdle {
                assertEquals(tracks.last(), started?.song)
                assertEquals(tracks.toSet(), started?.songs?.toSet())
                recommendations.value = listOf(fresh)
            }
            checkBar()
            assertEquals(before, last.assertIsDisplayed().fetchSemanticsNode().boundsInRoot)
        }
    }

    @Test fun headerActionsAndSelectAllUseVisibleRowsAfterTrackChange() {
        show()
        for (label in listOf("Play all", "Shuffle play")) {
            compose.onNodeWithText(label).performClick()
            compose.runOnIdle {
                assertEquals(tracks.toSet(), started?.songs?.toSet())
                recommendations.value = listOf(fresh)
            }
            checkBar()
        }
        compose.onNode(hasText("Song 1") and hasAnyAncestor(hasScrollToIndexAction()))
            .performTouchInput { longClick() }
        compose.onNodeWithContentDescription("Select all").performClick()
        compose.onNodeWithContentDescription("Add selection to queue").performClick()
        compose.runOnIdle { assertEquals(tracks, selected) }
        checkBar()
    }
}
