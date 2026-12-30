package com.suvojeet.suvmusic.studio

import com.suvojeet.suvmusic.providers.lyrics.*
import com.suvojeet.suvmusic.util.LyricBreaks
import com.suvojeet.suvmusic.util.LyricsUtils
import org.junit.Assert.*
import org.junit.Test

class LyricBreaksTest {
    @Test fun plainAndCachedTags() {
        val sample = Lyrics(listOf(
            LyricsLine("Bright<br>Bridge<BR />Breeze&lt;br/&gt;ब्रेक"),
            LyricsLine("BR"), LyricsLine("Abracadabra&#60;br&#62;Last"), LyricsLine("BR Road")
        ), "Test")
        val fixed = LyricBreaks.clean(sample)
        assertEquals(listOf("Bright","Bridge","Breeze","ब्रेक","Abracadabra","Last","BR Road"), fixed.lines.map { it.text })
        assertEquals(fixed, LyricBreaks.clean(fixed))
        assertEquals("Test", fixed.sourceCredit)
    }

    @Test fun enhancedTimesSurvive() {
        val source = "[00:01.00]<00:01.00>One <00:01.50>Two<br />[00:02.30]Three<br>Four"
        val cues = LyricsUtils.parseLyrics(source)
        assertEquals(listOf(1000L, 2300L), cues.map { it.startTimeMs })
        assertEquals(listOf(1000L,1500L), cues.first().words!!.map { it.startTimeMs })
        assertEquals("Three Four", cues.last().text)
    }

    @Test fun bilingualAndWordTimingAreRetained() {
        val cue = LyricsLine("A&amp;lt;br&amp;gt;B", 1100, 2700,
            words = listOf(LyricsWord("A",1100,1500), LyricsWord("<br>",1500,1600), LyricsWord("B",1600,2700)),
            translation = "First[BR]Second")
        val fixed = LyricBreaks.clean(Lyrics(listOf(cue), null, true)).lines.single()
        assertEquals("A\nB", fixed.text)
        assertEquals("First\nSecond", fixed.translation)
        assertEquals(1600L, fixed.words!!.last().startTimeMs)
        assertEquals(2700L, fixed.endTimeMs)
    }
}
