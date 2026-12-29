package com.suvojeet.suvmusic.studio

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.suvojeet.suvmusic.core.model.Song
import com.suvojeet.suvmusic.core.model.SongSource
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class, qualifiers = "w360dp-h800dp-port-xxhdpi")
class PlayerShortcutsTest {
    @get:Rule val compose = createComposeRule()

    @Test fun fiveTargetsWithoutSidewaysScroll() {
        val visits = mutableListOf<StudioShortcut>()
        compose.setContent {
            MaterialTheme { Box(Modifier.width(312.dp)) { PlayerShortcuts { visits.add(it) } } }
        }
        for (item in StudioShortcut.entries) {
            compose.onNodeWithText(item.label).assertIsDisplayed().assertHasClickAction()
                .assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp).performClick()
        }
        compose.runOnIdle { assertEquals(StudioShortcut.entries.toList(), visits) }
    }

    @Test fun compactPhoneOpensSoundAndCanStillSwitchToSing() {
        val track = Song("id","Test track","Artist","",5000L,null,SongSource.LOCAL)
        val destination = androidx.compose.runtime.mutableStateOf<StudioShortcut?>(null)
        compose.setContent {
            MaterialTheme {
                Box(Modifier.width(272.dp)) { PlayerShortcuts { destination.value = it } }
                destination.value?.let {
                    StudioShell(track, true, {}, {}, { destination.value = null }, {}, it.tab) { tab ->
                        Text("Page $tab")
                    }
                }
            }
        }
        compose.onNodeWithText("Notes").assertIsDisplayed()
        compose.onNodeWithText("Sound").assertIsDisplayed().performClick()
        compose.onNodeWithText("Page 3").assertIsDisplayed()
        // Both the shortcut behind the dialog and its navigation tab say Sing.
        val tab = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)
        compose.onNode(hasText("Sing") and tab).assertIsNotSelected().performClick()
        compose.onNode(hasText("Sing") and tab).assertIsSelected()
        compose.onNodeWithText("Page 1").assertIsDisplayed()
        compose.onNodeWithContentDescription("Close Studio").performClick()
        compose.onNodeWithText("Page 1").assertDoesNotExist()
    }
}
