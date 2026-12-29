package com.suvojeet.suvmusic.studio

import com.suvojeet.suvmusic.core.model.Song
import java.time.LocalDate

/** Pure ranking boundary. All catalogue, history and provider responses are injectable in tests. */
internal fun assembleMix(
    request: MixRequest,
    library: MixLibrary,
    collection: List<Song>,
    catalogue: Catalogue = Catalogue(),
    online: Boolean = true,
    plan: DjPlan? = null,
    now: Long = System.currentTimeMillis(),
    day: Long = LocalDate.now().toEpochDay()
): Mix {
    val source = request.source
    val isBlend = source == Source.BLEND
    val rows = if (isBlend) MixRules.parse(request.friend.trimStart()).distinctBy { fingerprint(it[0], it[1]) }
        else emptyList()
    if (isBlend && rows.isEmpty()) return Mix(emptyList(),
        "Paste your friend's full Share for Blend list, starting with SuvMix/1.")
    val search = source == Source.DISCOVER
    if (search && !online) return Mix(emptyList(), "No connection. Choose Offline for songs saved on your phone.")
    val remote = if (search || source == Source.FOR_YOU) catalogue.songs else emptyList()
    val candidates = if (search) remote else collection + remote
    val remoteIds = remote.mapTo(hashSetOf()) { it.id }
    val query = plan?.terms ?: request.prompt
    fun ranker(text: String) = TasteRanking(request, library, text, now, day, rows)
    var engine = ranker(query)
    var picks = engine.rank(candidates, remoteIds)
    // An AI-generated term may be absent from local metadata. Try the original
    // request before reporting no matches. Never drop the user's exclusions.
    if (picks.isEmpty() && plan != null && query != request.prompt) {
        engine = ranker(request.prompt)
        picks = engine.rank(candidates, remoteIds)
    }
    fun mix(list: List<Pick>, info: String) = Mix(
        list.map { it.song }, info, if (list.isEmpty()) "" else plan?.intro.orEmpty(),
        list.associate { it.song.id to it.reason }
    )
    if (isBlend) {
        val byName = collection.associateBy { it.identity }
        val byId = collection.associateBy { it.id }
        val available = rows.mapNotNull { (artist, title, id) ->
            byName[fingerprint(artist, title)] ?: if (id == "-") null
            else byId[id] ?: if (!online) null else Song.fromYouTube(id, title, artist, "", 0L, null)
        }
        var other = engine.rank(available, fromFriend = true)
        if (other.isEmpty() && plan != null && query != request.prompt) {
            // An overly narrow provider suggestion can match only one listener.
            // Re-score both sides with the original mood before giving up.
            val original = ranker(request.prompt)
            other = original.rank(available, fromFriend = true)
            picks = original.rank(candidates)
        }
        if (other.isEmpty()) return Mix(emptyList(),
            "No playable friend tracks match. Check filters, connection and local files.")
        if (picks.isEmpty()) return Mix(emptyList(),
            "No matches on your side. Add music or change the mood and filters.")
        // Compare the actual inputs, never a top-N preview truncated by the size slider.
        val myArtists = collection.filter { it.id !in library.disliked && !it.isMembersOnly }
            .map { artistKey(it.artist) } - library.blockedArtists.map(::artistKey).toSet()
        val overlap = MixRules.match(myArtists, rows.map { artistKey(it[0]) })
        val lookup = (other + picks).associateBy { it.song.identity }
        val names = MixRules.blend(picks.map { it.song.identity }, other.map { it.song.identity }, request.count * 2)
        val combined = names.mapNotNull(lookup::get).distinctBy { it.song.id }.take(request.count)
        val friendNames = other.mapTo(hashSetOf()) { it.song.identity }
        val fromFriend = combined.count { it.song.identity in friendNames }
        return mix(combined, "${combined.size} tracks · $overlap% artist overlap · $fromFriend from friend’s list")
    }
    val detail = when {
        picks.isEmpty() && search && catalogue.failed -> "Search unavailable. Retry or switch to My music."
        picks.isEmpty() && search && remote.isEmpty() -> "No catalogue matches. Try another mood or artist."
        picks.isEmpty() && !online -> "No matching files on this phone. Check music access or downloads."
        picks.isEmpty() && source == Source.FOR_YOU && catalogue.failed -> "Search unavailable. No matches in My music."
        picks.isEmpty() -> "No other matches. Try Search or reset filters."
        library.incognito -> "Incognito · history excluded"
        source == Source.FOR_YOU && !online -> "Offline · saved tracks only"
        source == Source.FOR_YOU && catalogue.failed -> "Search unavailable · matched your music"
        source == Source.FOR_YOU && library.history.isEmpty() -> "Based on now playing and your music. Like songs to tailor future mixes."
        source == Source.FOR_YOU -> "Ranked from your likes, listening and skips"
        else -> source.label
    }
    return mix(picks, if (picks.isEmpty()) detail else "${picks.size} tracks · $detail")
}
