package com.suvojeet.suvmusic.studio

import com.suvojeet.suvmusic.core.model.Playlist
import com.suvojeet.suvmusic.core.model.Song
import com.suvojeet.suvmusic.core.model.SongSource
import com.suvojeet.suvmusic.di.HiltKoinBridgeEntryPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.util.UUID

internal enum class Source(val label: String) {
    FOR_YOU("For you"), BLEND("Blend"), DISCOVER("Search"),
    COLLECTION("My music"), OFFLINE("Offline"), DAILY("Daily offline")
}
internal enum class Order(val label: String) {
    RELEVANCE("Best match"), MOST("Most played"), LEAST("Least played"), RECENT("Recent")
}
internal data class MixRequest(
    val prompt: String, val source: Source, val order: Order, val language: String,
    val boost: String, val omit: String, val count: Int, val friend: String, val ai: Boolean,
    val favourites: String = "", val round: Int = 0
)
internal data class Mix(
    val songs: List<Song>, val summary: String, val intro: String = "",
    val reasons: Map<String, String> = emptyMap()
)

private val Song.publicId get() = if (source in setOf(SongSource.YOUTUBE, SongSource.YOUTUBE_MUSIC)
    || originalSource in setOf(SongSource.YOUTUBE, SongSource.YOUTUBE_MUSIC)) id else ""

internal fun exchange(songs: List<Song>) = songs.take(50).joinToString("\n", prefix = "SuvMix/1\n") {
    MixRules.row(it.artist, it.title, it.publicId)
}

internal fun shareText(song: Song, ms: Long = 0L): String {
    val title = "${song.title} — ${song.artist}"
    val link = if (MixRules.validVideoId(song.publicId)) {
        "https://youtu.be/${song.id}?t=${ms.coerceAtLeast(0) / 1000}"
    } else "https://music.youtube.com/search?q=" + android.net.Uri.encode(title)
    return "$title\n$link"
}

internal class StudioMix(private val deps: HiltKoinBridgeEntryPoint) {
    suspend fun save(songs: List<Song>, name: String) {
        require(songs.isNotEmpty())
        deps.libraryRepository().savePlaylist(
            Playlist("local_q_" + UUID.randomUUID(), name.trim().take(80).ifEmpty { "Studio mix" },
                "You", songs.first().thumbnailUrl, songs)
        )
    }

    suspend fun make(request: MixRequest, queue: List<Song>, current: Song?): Mix = withContext(Dispatchers.IO) {
        val sessions = deps.sessionManager()
        val privateMode = sessions.isIncognitoModeEnabled()
        val history = if (privateMode) emptyList()
            else deps.listeningHistoryRepository().getRecentlyPlayed(500).first()
        val blocks = deps.dislikedItemDao()
        val library = MixLibrary(
            history, blocks.getAllDislikedSongIds().toSet(), blocks.getAllDislikedArtistNames().toSet(),
            if (privateMode) emptySet() else sessions.getPreferredLanguages(), current, privateMode
        )
        val source = request.source
        val offline = source == Source.OFFLINE || source == Source.DAILY
        val downloads = deps.downloadRepository().downloadedSongs.value
        val local = if (source == Source.DISCOVER) emptyList() else try {
            deps.localAudioRepository().getAllLocalSongs()
        } catch (_: SecurityException) { emptyList() }
        val onDevice = downloads + local
        val played = history.mapNotNull {
            val type = SongSource.entries.find { s -> s.name == it.source } ?: return@mapNotNull null
            if (type == SongSource.LOCAL || type == SongSource.DOWNLOADED) return@mapNotNull null
            Song(it.songId, it.songTitle, it.artist, it.album, it.duration, it.thumbnailUrl, type)
        }
        val online = !offline && deps.youTubeRepository().isOnline()
        val collection = if (offline || !online) onDevice else
            (onDevice + listOfNotNull(current) + queue + played).distinctBy { it.id }
        val wantDj = request.ai && !offline && request.prompt.isNotBlank()
        val plan = if (wantDj && online) optionalCall { DjPlan.generate(request.prompt, sessions) } else null
        val query = plan?.terms ?: request.prompt.trim()
        val search = listOf(request.language, request.boost, query).filter { it.isNotBlank() }.joinToString(" ")
        val useSearch = source == Source.DISCOVER || (source == Source.FOR_YOU && !privateMode)
        val catalogue = when {
            !online || !useSearch -> Catalogue()
            search.isNotBlank() -> searchCatalogue(search, request.prompt.trim()) {
                deps.youTubeRepository().searchOrNull(it)
            }
            source == Source.FOR_YOU -> {
                nowPlayingSuggestions(current, privateMode,
                    related = { song ->
                        if (song.source == SongSource.REMOTE)
                            deps.remoteAudioRepository().getRelatedSongs(song.id)
                        else deps.youTubeRepository().getRelatedSongs(song.id)
                    },
                    lookup = { deps.youTubeRepository().searchOrNull(it) })
            }
            else -> return@withContext Mix(emptyList(), "Enter a mood, genre or artist to search.")
        }
        currentCoroutineContext().ensureActive()
        val result = assembleMix(request, library, collection, catalogue, online, plan)
        if (wantDj && plan == null) result.copy(summary =
            "Cloud DJ unavailable. Used on-device matching. " + result.summary) else result
    }
}

// Keep cancellation visible when closing Studio or switching tracks.
private suspend fun <T> optionalCall(block: suspend () -> T): T? = try {
    withTimeoutOrNull(12_000L) { block() }
} catch (e: CancellationException) { throw e }
catch (_: Exception) { null }

internal data class Catalogue(val songs: List<Song> = emptyList(), val failed: Boolean = false)

internal suspend fun searchCatalogue(
    terms: String, original: String, lookup: suspend (String) -> List<Song>?
): Catalogue {
    val first = optionalCall { lookup(terms) }
    if (!first.isNullOrEmpty()) return Catalogue(first)
    // Retry only once. Remove optional AI expansion if it returned no matches.
    val fallback = if (original.isNotBlank() && !terms.endsWith(original, ignoreCase = true))
        original else "$terms songs"
    if (first == null) delay(350)
    val second = optionalCall { lookup(if (first == null) terms else fallback) }
    return Catalogue(second.orEmpty(), second == null)
}

// Only the current public track may seed discovery. Never send local file metadata,
// saved favourite artists, old plays, or a friend's shared tracks for this fallback.
internal suspend fun nowPlayingSuggestions(
    song: Song?, privateMode: Boolean, related: suspend (Song) -> List<Song>?,
    lookup: suspend (String) -> List<Song>?
): Catalogue {
    if (privateMode || song == null || song.isMembersOnly || song.source !in
        setOf(SongSource.YOUTUBE, SongSource.YOUTUBE_MUSIC, SongSource.REMOTE)) return Catalogue()
    if (song.source != SongSource.REMOTE && !MixRules.validVideoId(song.publicId)) return Catalogue()
    val relatedSongs = optionalCall { related(song) }
    if (relatedSongs.orEmpty().any { it.id != song.id && it.identity != song.identity && !it.isMembersOnly })
        return Catalogue(relatedSongs.orEmpty())
    val artist = artistKey(song.artist).take(100)
    if (artist.isBlank()) return Catalogue(failed = relatedSongs == null)
    val fallback = optionalCall { lookup("$artist songs") }
    return Catalogue(fallback.orEmpty(), failed = fallback == null)
}

// Published titles rarely contain a language tag. Never claim audio-language detection.
internal fun languageMatches(text: String, language: String): Boolean {
    if (language.isBlank() || text.contains(language, ignoreCase = true)) return true
    val range = when (language) {
        "Hindi" -> '\u0900'..'\u097f'
        "Bengali" -> '\u0980'..'\u09ff'
        "Punjabi" -> '\u0a00'..'\u0a7f'
        "Tamil" -> '\u0b80'..'\u0bff'
        "Telugu" -> '\u0c00'..'\u0c7f'
        "Malayalam" -> '\u0d00'..'\u0d7f'
        "Kannada" -> '\u0c80'..'\u0cff'
        else -> return false
    }
    return text.any { it in range }
}
