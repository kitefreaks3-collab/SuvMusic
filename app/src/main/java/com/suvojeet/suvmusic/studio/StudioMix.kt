package com.suvojeet.suvmusic.studio

import com.suvojeet.suvmusic.core.model.Playlist
import com.suvojeet.suvmusic.core.model.Song
import com.suvojeet.suvmusic.core.model.SongSource
import com.suvojeet.suvmusic.di.HiltKoinBridgeEntryPoint
import com.suvojeet.suvmusic.recommendation.GenreTaxonomy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.util.UUID

internal enum class Source(val label: String) {
    COLLECTION("My music"), OFFLINE("Offline"), DISCOVER("Search"), BLEND("Blend"), DAILY("Daily offline")
}
internal enum class Order(val label: String) {
    RELEVANCE("Best match"), MOST("Most played"), LEAST("Least played"), RECENT("Recent")
}
internal data class MixRequest(
    val prompt: String, val source: Source, val order: Order, val language: String,
    val boost: String, val omit: String, val count: Int, val friend: String, val ai: Boolean
)
internal data class Mix(val songs: List<Song>, val summary: String, val intro: String = "")

private val Song.identity get() = MixRules.key(artist) + "|" + MixRules.key(title)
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

    suspend fun make(request: MixRequest, queue: List<Song>): Mix = withContext(Dispatchers.IO) {
        val sessions = deps.sessionManager()
        val history = if (sessions.isIncognitoModeEnabled()) emptyList()
            else deps.listeningHistoryRepository().getRecentlyPlayed(500).first()
        val byId = history.associateBy { it.songId }
        val downloads = deps.downloadRepository().downloadedSongs.value
        val local = if (request.source == Source.DISCOVER) emptyList() else try {
            deps.localAudioRepository().getAllLocalSongs()
        } catch (_: SecurityException) { emptyList() }
        val played = history.mapNotNull {
            val type = SongSource.entries.find { s -> s.name == it.source } ?: return@mapNotNull null
            if (type == SongSource.LOCAL || type == SongSource.DOWNLOADED) return@mapNotNull null
            Song(it.songId, it.songTitle, it.artist, it.album, it.duration, it.thumbnailUrl, type)
        }
        val collection = (downloads + local + queue + played).distinctBy { it.id }
        val plan = if (request.ai) DjPlan.generate(request.prompt, sessions) else null
        val query = plan?.terms ?: request.prompt
        val isOnline = request.source == Source.DISCOVER
        val candidates = when (request.source) {
            Source.OFFLINE, Source.DAILY -> downloads + local
            Source.DISCOVER -> {
                val terms = listOf(request.language, request.boost, query).joinToString(" ").trim()
                if (terms.isEmpty()) return@withContext Mix(emptyList(), "Enter a mood, genre or artist to search.")
                deps.youTubeRepository().search(terms)
            }
            else -> collection
        }
        val rules = MixRules.Query(query, request.omit)
        val boost = MixRules.key(request.boost)
        val daily = request.source == Source.DAILY
        val seed = java.time.LocalDate.now().toEpochDay()
        val library = candidates.asSequence().filter { it.id.isNotBlank() && !it.isMembersOnly }
            .distinctBy { it.identity }
            .mapNotNull { song ->
                val tags = "${song.artist} ${song.title} ${song.album}"
                val genre = if (boost.isEmpty() && request.omit.isBlank()) "" else
                    GenreTaxonomy.topGenres(GenreTaxonomy.inferGenreVector(song.title, song.artist))
                        .joinToString(" ") { it.first }
                val text = "$tags $genre"
                val rank = rules.score(text)
                if (rank < 0 || (!isOnline && rank == 0)) return@mapNotNull null
                if (!isOnline && !languageMatches(tags, request.language)) return@mapNotNull null
                val bonus = if (boost.isNotEmpty() && " $boost " in " ${MixRules.key(text)} ") 50 else 0
                val stats = byId[song.id]
                val priority = when (request.order) {
                    Order.MOST -> stats?.playCount?.toLong() ?: 0L
                    Order.LEAST -> -(stats?.playCount?.toLong() ?: 0L)
                    Order.RECENT -> stats?.lastPlayed ?: 0L
                    Order.RELEVANCE -> if (!daily) (rank + bonus).toLong() else {
                        // Deterministic within a day. Mix favourites and rediscoveries.
                        val roll = kotlin.random.Random(seed xor song.id.hashCode().toLong()).nextInt(100)
                        val affinity = (stats?.playCount ?: 0).coerceIn(0, 10) * 2 +
                            (if (stats?.isLiked == true) 20 else 0)
                        (roll + affinity + bonus + rank).toLong()
                    }
                }
                song to priority
            }.sortedByDescending { it.second }.take(request.count).map { it.first }.toList()
        if (request.source == Source.BLEND) {
            val rows = MixRules.parse(request.friend)
            if (rows.isEmpty()) return@withContext Mix(emptyList(), "Paste a SuvMix/1 list from a friend.")
            val available = collection.associateBy { it.identity }
            val friends = rows.mapNotNull { (artist, title, id) ->
                available[MixRules.key(artist) + "|" + MixRules.key(title)]
                    ?: if (id == "-") null else Song.fromYouTube(id, title, artist, "", 0L, null)
            }.filter { rules.score("${it.artist} ${it.title} ${it.album}") >= 0 && languageMatches("${it.artist} ${it.title} ${it.album}", request.language) }
            val match = MixRules.match(library.map { it.artist }, rows.map { it[0] })
            val songs = (friends + library).associateBy { it.identity }
            val merged = MixRules.blend(library.map { it.identity }, friends.map { it.identity }, request.count)
            return@withContext Mix(merged.mapNotNull { songs[it] },
                "$match% artist overlap · ${friends.size} of ${rows.size} friend tracks usable")
        }
        val label = when {
            library.isEmpty() && isOnline -> "No results. Check the connection or change the search."
            library.isEmpty() -> "No matches. Clear filters or add tracks to your queue or downloads."
            else -> "${library.size} tracks · ${request.source.label}" +
                if (plan != null) " · ${plan.terms}" else ""
        }
        Mix(library, label, plan?.intro.orEmpty())
    }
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
