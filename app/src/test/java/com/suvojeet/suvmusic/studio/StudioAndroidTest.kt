package com.suvojeet.suvmusic.studio

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.suvojeet.suvmusic.core.model.PlayerState
import com.suvojeet.suvmusic.core.model.Song
import com.suvojeet.suvmusic.core.model.SongSource
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Android 16 phone layout. Does not depend on a network, account or native decoder. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class, qualifiers = "w360dp-h800dp-port-xxhdpi")
class StudioAndroidTest {
    @get:Rule val compose = createComposeRule()

    @Test fun phoneEffectsAndShortcutOnNarrowScreen() {
        val enabled = androidx.compose.runtime.mutableStateOf(false)
        var opens = 0
        val installed = androidx.compose.runtime.mutableStateOf(true)
        compose.setContent {
            MaterialTheme {
                PhoneAudioControls(
                    enabled.value, { enabled.value = it }, hasDolbyLauncher = installed.value
                ) { opens++ }
            }
        }
        val toggle = compose.onNodeWithText("Use phone effects")
        toggle.assertIsOff().performClick()
        toggle.assertIsOn()
        compose.onNodeWithText("Open Dolby Atmos").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(1, opens); installed.value = false }
        compose.onNodeWithText("Open sound settings").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(2, opens) }
        toggle.performClick().assertIsOff()
        compose.onNodeWithText("Open sound settings").assertDoesNotExist()
    }

    @Test fun controlsAndTimestampNotes() {
        val song = Song("studio-test", "Track", "Artist", "", 180000L, null, SongSource.LOCAL)
        val player = MutableStateFlow(PlayerState(currentSong = song, currentPosition = 62000L))
        var plays = 0
        var next = 0
        var seek = -1L
        compose.setContent {
            MaterialTheme {
                StudioShell(song, false, { plays++ }, { next++ }, {}, {}) { tab ->
                    if (tab == 2) MomentsPage(player, { seek = it }, { false }, song)
                    else Text("Panel $tab")
                }
            }
        }
        compose.onNodeWithContentDescription("Play").performClick()
        compose.onNodeWithContentDescription("Next").performClick()
        compose.runOnIdle { assertEquals(1, plays); assertEquals(1, next) }
        compose.onNodeWithText("Sing").performClick()
        compose.onNodeWithText("Panel 1").assertExists()
        compose.onNodeWithText("Moments").performClick()
        compose.onNode(hasSetTextAction()).performScrollTo().performTextInput("Guitar cue")
        compose.onNodeWithText("Save note").performScrollTo().performClick()
        compose.onNodeWithText("Sound").performClick()
        compose.onNodeWithText("Panel 3").assertExists()
        compose.onNodeWithText("Moments").performClick()
        compose.onNodeWithText("Guitar cue").assertExists()
        compose.onNodeWithText("1:02").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(62000L, seek) }
        compose.onNodeWithContentDescription("Delete note").performScrollTo().performClick()
        compose.onNodeWithText("Guitar cue").assertDoesNotExist()
        compose.onNodeWithContentDescription("Delete note").assertDoesNotExist()
    }
}
