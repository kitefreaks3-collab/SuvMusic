package com.suvojeet.suvmusic.studio

import com.suvojeet.suvmusic.core.data.local.entity.ListeningHistory
import com.suvojeet.suvmusic.core.model.Song
import com.suvojeet.suvmusic.recommendation.GenreTaxonomy
import kotlin.math.ln
import kotlin.math.sqrt
import kotlin.random.Random

// All learning and scoring run on the device. No track list is put in a DJ prompt.
internal data class MixLibrary(
    val history: List<ListeningHistory> = emptyList(),
    val disliked: Set<String> = emptySet(),
    val blockedArtists: Set<String> = emptySet(),
    val preferredLanguages: Set<String> = emptySet(),
    val current: Song? = null,
    val incognito: Boolean = false
)

internal fun artistKey(name: String) = MixRules.key(name.removeSuffix(" - Topic"))
    .takeUnless { it in setOf("unknown", "unknown artist", "various artists") }.orEmpty()

internal fun fingerprint(artist: String, title: String) = artistKey(artist) + "|" + MixRules.key(title)
internal val Song.identity get() = fingerprint(artist, title)

private fun features(title: String, artist: String) = GenreTaxonomy.inferGenreVector(title, artist)

private fun ListeningHistory.positiveWeight(now: Long): Double {
    val plays = playCount.coerceAtLeast(0)
    val skips = skipCount.coerceIn(0, plays)
    val days = (now - lastPlayed).coerceAtLeast(0) / 86400000.0
    val finished = completionRate.coerceIn(0f, 100f) / 100.0
    val listened = ln(1.0 + plays - skips) * (0.4 + 1.6 * finished)
    val negative = if (plays > 0) 2.5 * skips / plays else 0.0
    return (if (isLiked) 5.0 else 0.0) + (listened - negative) / (1.0 + days / 45.0)
}

private class Profile {
    private val artists = mutableMapOf<String, Double>()
    private val genres = DoubleArray(GenreTaxonomy.GENRE_COUNT)
    private var norm = 0.0

    fun observe(artist: String, title: String, weight: Double) {
        val key = artistKey(artist)
        if (key.isNotEmpty()) artists[key] = (artists[key] ?: 0.0) + weight
        val vector = features(title, artist)
        for (i in genres.indices) genres[i] += weight * vector[i]
    }

    fun finish() { norm = sqrt(genres.sumOf { it * it }) }

    fun artist(key: String): Double {
        val value = artists[key] ?: return 0.0
        return value / (2.0 + kotlin.math.abs(value))
    }

    // Cosine similarity to a signed genre centroid. Unknown genre is neutral.
    fun similarity(vector: FloatArray): Double {
        if (norm == 0.0) return 0.0
        var dot = 0.0
        var length = 0.0
        for (i in genres.indices) {
            dot += vector[i] * genres[i]
            length += vector[i] * vector[i]
        }
        return if (length == 0.0) 0.0 else dot / (norm * sqrt(length))
    }
}

internal data class Pick(val song: Song, val priority: Double, val reason: String, val artist: String)

/** One profile snapshot per build, before the display limit or any ordering is applied. */
internal class TasteRanking(
    private val request: MixRequest,
    private val library: MixLibrary,
    query: String,
    private val now: Long,
    private val day: Long,
    private val friends: List<Array<String>> = emptyList()
) {
    private val history = if (library.incognito) emptyList() else library.history
    private val byId = history.associateBy { it.songId }
    private val byName = history.associateBy { fingerprint(it.artist, it.songTitle) }
    private val bannedArtists = library.blockedArtists.map(::artistKey).filter(String::isNotBlank).toSet()
    private val bannedNames = history.filter { it.songId in library.disliked }
        .map { fingerprint(it.artist, it.songTitle) }.toSet()
    private val personal = Profile()
    private val guest = Profile()
    private val rules = MixRules.Query(query, request.omit)
    private val boost = MixRules.key(request.boost)
    private val current = library.current
    private val currentArtist = current?.let { artistKey(it.artist) }
    private val isBlend = request.source == Source.BLEND
    private val isAuto = request.source == Source.FOR_YOU
    private val languageHints = if (library.incognito) emptySet() else library.preferredLanguages
    private val artistSeeds = if (library.incognito) emptySet() else request.favourites
        .split(',', ';', '\n').map(::artistKey).filter(String::isNotBlank).toSet()

    init {
        for (h in history) {
            if (h.songId in library.disliked || artistKey(h.artist) in bannedArtists) continue
            personal.observe(h.artist, h.songTitle, h.positiveWeight(now))
        }
        if (current != null && current.id !in library.disliked && currentArtist !in bannedArtists)
            personal.observe(current.artist, current.title, if (history.isEmpty()) 2.0 else 0.7)
        for (artist in artistSeeds) personal.observe(artist, "", 6.0)
        for ((artist, title, _) in friends) guest.observe(artist, title, 2.0)
        personal.finish()
        guest.finish()
    }

    fun rank(
        candidates: List<Song>,
        fromCatalogue: Set<String> = emptySet(),
        fromFriend: Boolean = false
    ): List<Pick> {
        val seenIds = hashSetOf<String>()
        val seenNames = hashSetOf<String>()
        val ranked = candidates.mapNotNull { song ->
            if (song.id.isBlank() || song.title.isBlank() || song.isMembersOnly || song.id in library.disliked)
                return@mapNotNull null
            val artist = artistKey(song.artist)
            val name = song.identity
            if (artist in bannedArtists || name in bannedNames || song.id in seenIds || name in seenNames)
                return@mapNotNull null
            val stats = byId[song.id] ?: byName[name]
            if (stats != null && !stats.isLiked && stats.playCount >= 3 && stats.skipCount > stats.playCount / 2)
                return@mapNotNull null
            val remote = song.id in fromCatalogue
            val tags = "${song.artist} ${song.title} ${song.album}"
            val vector = features(song.title, song.artist)
            val genres = GenreTaxonomy.topGenres(vector).joinToString(" ") { it.first }
            val text = "$tags $genres"
            val match = rules.score(text)
            // Catalogue songs have already matched the search. Local metadata must
            // match the request. Hard exclusions apply to both sides of a Blend.
            if (match < 0 || (match == 0 && !remote)) return@mapNotNull null
            if (!languageMatches(tags, request.language) && !remote) return@mapNotNull null
            if (isAuto && (current?.id == song.id || current?.identity == name)) return@mapNotNull null
            seenIds.add(song.id)
            seenNames.add(name)
            val artistFit = personal.artist(artist)
            val genreFit = personal.similarity(vector)
            val otherFit = if (isBlend) guest.artist(artist) * 15 + guest.similarity(vector) * 6 else 0.0
            val genreBoost = if (boost.isNotBlank() && " $boost " in " ${MixRules.key(text)} ") 36 else 0
            val language = if (languageHints.any { it.isNotBlank() && languageMatches(tags, it) }) 4 else 0
            val familiar = stats?.positiveWeight(now)?.coerceIn(-3.0, 5.0) ?: 0.0
            val newFind = isAuto && remote && stats == null
            val fresh = when {
                newFind -> 11
                stats != null && stats.lastPlayed > 0 && now - stats.lastPlayed in 0L..3_600_000L -> -9
                else -> 0
            }
            val score = match * 3.0 + genreBoost + language + artistFit * 25 + genreFit * 12 +
                familiar * 3 + otherFit + fresh
            val rotation = when {
                request.source == Source.DAILY -> 38
                isAuto || isBlend -> 7
                else -> 0
            }
            val seed = day * 1_000_003 + song.id.hashCode().toLong() * 31 +
                if (request.source == Source.DAILY) 0 else request.round
            val priority = when (request.order) {
                Order.MOST -> (stats?.playCount ?: 0).toDouble()
                Order.LEAST -> -(stats?.playCount ?: 0).toDouble()
                Order.RECENT -> (stats?.lastPlayed ?: 0L).toDouble()
                Order.RELEVANCE -> score + if (rotation > 0) Random(seed).nextDouble() * rotation else 0.0
            }
            val reason = when {
                isBlend && artistFit > 0 && guest.artist(artist) > 0 -> "Shared artist"
                fromFriend -> "From your friend"
                artist in artistSeeds -> "Your chosen artist"
                stats?.isLiked == true -> "Liked by you"
                artist == currentArtist && artist.isNotEmpty() -> "Same artist as now playing"
                artistFit > 0.2 -> "An artist you play"
                genreFit > 0.35 -> "Similar style"
                newFind -> "New suggestion"
                stats != null && stats.playCount > 1 -> "On repeat"
                isBlend -> "Your music"
                else -> ""
            }
            Pick(song, priority, reason, artist)
        }.sortedByDescending { it.priority }
        if (request.order != Order.RELEVANCE) return ranked.take(request.count)
        // Keep a strong first pick, then give other artists space. A single-artist
        // request can still fill all slots, even in a very small library.
        val counts = hashMapOf<String, Int>()
        val picked = hashSetOf<String>()
        val result = ArrayList<Pick>()
        while (result.size < request.count && result.size < ranked.size) {
            val last = result.lastOrNull()?.artist
            val next = ranked.asSequence().filter { it.song.id !in picked }.maxByOrNull {
                val penalty = if (it.artist.isEmpty()) 0 else
                    (counts[it.artist] ?: 0) * 9 + if (it.artist == last) 15 else 0
                it.priority - penalty
            } ?: break
            picked.add(next.song.id)
            counts[next.artist] = (counts[next.artist] ?: 0) + 1
            result.add(next)
        }
        return result
    }
}
