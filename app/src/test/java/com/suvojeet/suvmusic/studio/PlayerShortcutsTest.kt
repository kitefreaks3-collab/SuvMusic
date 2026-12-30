package com.suvojeet.suvmusic.studio

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.suvojeet.suvmusic.core.model.Song
import com.suvojeet.suvmusic.core.model.SongSource
import com.suvojeet.suvmusic.ui.components.DominantColors
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class, qualifiers = "w360dp-h800dp-port-xxhdpi")
class PlayerShortcutsTest {
    @get:Rule val compose = createComposeRule()

    @Test fun fiveTargetsWithoutSidewaysScroll() {
        val visits = mutableListOf<StudioShortcut>()
        compose.setContent {
            MaterialTheme { Box(Modifier.width(312.dp)) { PlayerShortcuts(DominantColors()) { visits.add(it) } } }
        }
        for (item in StudioShortcut.entries) {
            compose.onNodeWithText(item.label).assertIsDisplayed().assertHasClickAction()
                .assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp).performClick()
        }
        compose.runOnIdle { assertEquals(StudioShortcut.entries.toList(), visits) }
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun allShortcutsLetTheArtworkShowThroughAsThePaletteChanges() {
        val light = Color(0xFFB7CEEF)
        val dark = Color(0xFF203354)
        val artwork = mutableStateOf(light)
        compose.setContent {
            val foreground = if (artwork.value == light) Color.Black else Color.White
            MaterialTheme {
                Box(Modifier.width(336.dp).background(artwork.value)) {
                    PlayerShortcuts(DominantColors(onBackground = foreground)) {}
                }
            }
        }
        for ((backdrop, foreground) in listOf(light to Color.Black, dark to Color.White)) {
            compose.runOnIdle { artwork.value = backdrop }
            val fill = foreground.copy(alpha = 0.08f).compositeOver(backdrop)
            for (item in StudioShortcut.entries) {
                val pixels = compose.onNodeWithText(item.label).captureToImage().toPixelMap()
                // The corner is outside the pill. Just inside its top edge there is only tint.
                assertPixel(item.label, backdrop, pixels[1, 1])
                assertPixel(item.label, fill, pixels[pixels.width / 2, pixels.height / 20])
            }
        }
    }

    private fun assertPixel(label: String, expected: Color, actual: Color) {
        val tolerance = 2f / 255f
        assertEquals(label, expected.red, actual.red, tolerance)
        assertEquals(label, expected.green, actual.green, tolerance)
        assertEquals(label, expected.blue, actual.blue, tolerance)
    }

    @Test fun compactPhoneOpensSoundAndCanStillSwitchToSing() {
        val track = Song("id","Test track","Artist","",5000L,null,SongSource.LOCAL)
        val destination = androidx.compose.runtime.mutableStateOf<StudioShortcut?>(null)
        compose.setContent {
            MaterialTheme {
                Box(Modifier.width(272.dp)) { PlayerShortcuts(DominantColors()) { destination.value = it } }
                destination.value?.let {
                    StudioShell(track, true, {}, {}, { destination.value = null }, {}, it.tab) { tab ->
                        Text("Page $tab")
                    }
                }
            }
        }
        for (label in listOf("AI Mix", "Blend", "Sing", "Notes", "Sound")) {
            compose.onNodeWithText(label).assertIsDisplayed().assertHasClickAction()
                .assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        }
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
