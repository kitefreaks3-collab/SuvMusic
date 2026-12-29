package com.suvojeet.suvmusic.util

import com.suvojeet.suvmusic.providers.lyrics.Lyrics
import com.suvojeet.suvmusic.providers.lyrics.LyricsLine

/** Decode line separators only. Full HTML parsers also eat enhanced LRC word times. */
internal object LyricBreaks {
    private const val LT = """(?:<|&(?:amp;)?(?:lt|#0*60|#x0*3c);)"""
    private const val GT = """(?:>|&(?:amp;)?(?:gt|#0*62|#x0*3e);)"""
    private val tag = Regex("""(?:$LT\s*/?\s*br\s*/?\s*$GT|\[\s*br\s*/?\s*])""", RegexOption.IGNORE_CASE)
    private val nextCue = Regex("""\n[ \t]*(?=\[\d{1,3}:\d\d(?:[.:]\d{1,3})?])""")
    private val orphan = Regex("""(?i)^br\s*/?$""")

    private fun splitTags(text: String) = tag.replace(text, "\n")

    // A line containing two time codes joined with BR has two independently seekable cues.
    // Without a second time code, the second phrase belongs to the same cue.
    fun beforeParse(source: String): String {
        if (!source.contains("br", ignoreCase = true)) return source
        return source.lineSequence().joinToString("\n") { row ->
            val decoded = splitTags(row)
            if (row.trimStart().startsWith("[") && row.contains(':')) {
                nextCue.replace(decoded, "\r").replace('\n', ' ').replace('\r', '\n')
            } else decoded
        }
    }

    fun clean(lyrics: Lyrics): Lyrics {
        val cleaned = buildList<LyricsLine> {
            for (line in lyrics.lines) {
                val text = splitTags(line.text)
                val translation = line.translation?.let(::splitTags)?.trim()
                if (orphan.matches(text.trim()) || (text.isBlank() && line.text.isNotBlank())) continue
                if (!lyrics.isSynced && line.words.isNullOrEmpty() && '\n' in text) {
                    val translated = translation?.lines()
                    text.lines().forEachIndexed { i, part ->
                        if (part.isNotBlank()) add(line.copy(text = part.trim(), translation = translated?.getOrNull(i)))
                    }
                } else {
                    val words = line.words?.mapNotNull { word ->
                        val value = splitTags(word.text)
                        if (value.isBlank() && word.text.isNotBlank()) null
                        else if (value == word.text) word else word.copy(text = value)
                    }?.ifEmpty { null }
                    add(line.copy(text = text.trim(), translation = translation, words = words))
                }
            }
        }
        return lyrics.copy(lines = cleaned)
    }
}
