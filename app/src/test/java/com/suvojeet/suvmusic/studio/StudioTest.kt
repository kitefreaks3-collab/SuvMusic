package com.suvojeet.suvmusic.studio

import org.junit.Test
import org.junit.Assert.*
import com.suvojeet.suvmusic.core.model.Song
import com.suvojeet.suvmusic.core.model.SongSource

class StudioTest {
    @Test fun portableLocalPlaylist() {
        val item = Song("1", "Cue\nOne", "Band", "", 71000L, null, SongSource.LOCAL, localUri = "content://private")
        assertEquals("#EXTINF:71,Band - CueOne\n./One.flac\n", playlistEntry(item, "One.flac"))
        assertNull(playlistEntry(item, "../secret"))
        assertNull(playlistEntry(item, "file:\n#music"))
        assertFalse(exchange(listOf(item)).contains("private"))
    }

    @Test fun metadataLanguage() {
        assertTrue(languageMatches("गाना", "Hindi"))
        assertTrue(languageMatches("রাত", "Bengali"))
        assertTrue(languageMatches("Bhojpuri Hits", "Bhojpuri"))
        assertFalse(languageMatches("গান", "Tamil"))
    }

    @Test fun waveLab() = WaveChecks.main(emptyArray())
    @Test fun centreReducer() = CenterChecks.main(emptyArray())
    @Test fun mixes() = MixChecks.main(emptyArray())
}
