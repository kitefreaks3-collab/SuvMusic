package com.suvojeet.suvmusic.util

import com.suvojeet.suvmusic.core.model.Song
import java.text.Normalizer

// Keep all scripts and vowel signs. An ASCII-only key treated an entire set
// of songs written in Devanagari as just one track.
private val separators = Regex("""[^\p{L}\p{M}\p{N}]+""")

internal fun distinctRelatedSongs(candidates: List<Song>): List<Song> {
    fun key(text: String) = Normalizer.normalize(text, Normalizer.Form.NFKC)
        .lowercase().replace(separators, "")
    val ids = hashSetOf<String>()
    val names = hashSetOf<Pair<String, String>>()
    return candidates.filter { song ->
        val title = key(song.title)
        song.id.isNotBlank() && ids.add(song.id) &&
            (title.isBlank() || names.add(title to key(song.artist.removeSuffix(" - Topic"))))
    }
}
