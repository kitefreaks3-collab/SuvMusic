package com.suvojeet.suvmusic.studio

import com.suvojeet.suvmusic.core.data.local.entity.ListeningHistory
import com.suvojeet.suvmusic.core.model.Song
import com.suvojeet.suvmusic.core.model.SongSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

/** Deterministic fixtures and fake metadata only. These tests never call a music service or AI provider. */
class MixRankingTest {
    private val base = MixRequest("", Source.FOR_YOU, Order.RELEVANCE, "", "", "", 15, "", false)
    private val now = 1_797_000_000_000L
    private fun track(id: String, artist: String = "Artist $id", title: String = "Track $id") =
        Song(id, title, artist, "", 150000, null, SongSource.LOCAL)
    private fun signal(song: Song, liked: Boolean = true, plays: Int = 6, skips: Int = 0,
                       completion: Float = 89f, last: Long = now - 86400000) =
        ListeningHistory(song.id, song.title, song.artist, null, playCount = plays, skipCount = skips,
            completionRate = completion, isLiked = liked, lastPlayed = last)
    private fun build(items: List<Song>, library: MixLibrary = MixLibrary(), request: MixRequest = base,
                      remote: List<Song> = emptyList(), day: Long = 4000L) =
        assembleMix(request, library, items, Catalogue(remote), now = now, day = day)

    @Test fun rankingChangesWhenListenerChanges() {
        val a = track("1", "Aster")
        val b = track("2", "Birch")
        val tracks = listOf(track("3", a.artist), track("4", b.artist))
        for (x in listOf(a,b)) {
            val ranked = build(tracks, MixLibrary(history = listOf(signal(x))))
            assertEquals(x.artist, ranked.songs.first().artist)
            assertEquals("An artist you play", ranked.reasons[ranked.songs.first().id])
        }
    }

    @Test fun genreAffinityTransfersToUnfamiliarArtists() {
        val fav = track("1","North","Jazz club")
        val profile = MixLibrary(history = listOf(signal(fav)))
        val result = build(listOf(track("2","South","Metal"),track("3","East","Jazz")), profile)
        assertEquals("3", result.songs.first().id)
        assertEquals("Similar style", result.reasons["3"])
    }

    @Test fun negativeFeedbackAndDuplicatesAcrossSources() {
        val skipped = track("skip")
        val disliked = track("block", "No")
        val a = track("1", "Echo")
        val library = MixLibrary(listOf(signal(skipped, false, 5, 4),signal(disliked)), setOf(disliked.id), setOf("Avoid"))
        val input = listOf(skipped, disliked, track("other","avoid"), a, a.copy(id="mirror",artist="Echo - Topic"),
            disliked.copy(id="otherSource"), a.copy(title="ID duplicate"), track("VIP").copy(isMembersOnly=true))
        assertEquals(listOf(a), build(input,library).songs)
    }

    @Test fun incognitoIgnoresHistoryAndSavedSeeds() {
        val songs = listOf(track("alpha"),track("beta"),track("gamma"))
        val a = MixLibrary(listOf(signal(songs[2])), incognito = true)
        val b = MixLibrary(listOf(signal(songs[0])), incognito = true)
        assertEquals(build(songs,a,base.copy(favourites=songs[2].artist)),build(songs,b))
    }

    @Test fun newInstallUsesNowPlayingAndManualSeed() {
        val seed = track("seed","Silver")
        val current = MixLibrary(current=seed)
        val next = track("1","Silver")
        val stranger = track("2","River")
        val list = listOf(seed, stranger, next)
        assertEquals(next,build(list,current).songs.first())
        assertFalse(seed in build(list,current).songs)
        assertEquals(stranger,build(list,request=base.copy(favourites="River")).songs.first())
    }

    @Test fun moodResultsCanHaveUntaggedTitles() {
        val song = track("1","Atlas","Eastbound")
        val trip = base.copy(prompt="Road trip")
        assertEquals(listOf(song),build(emptyList(),request=trip,remote=listOf(song)).songs)
        assertTrue(build(emptyList(),request=trip.copy(omit="Atlas"),remote=listOf(song)).songs.isEmpty())
        val fromLocal = assembleMix(trip,MixLibrary(),listOf(track("2","North","Highway")),Catalogue(failed=true))
        assertEquals(1,fromLocal.songs.size)
        assertTrue(fromLocal.summary.contains("unavailable"))
    }

    @Test fun boundedRetryOnTransientFailure() = runBlocking {
        val queries = mutableListOf<String>()
        val result = searchCatalogue("road trip","road trip") {
            queries.add(it)
            if (queries.size == 1) null else listOf(track("a"))
        }
        assertEquals(listOf("road trip","road trip"),queries)
        assertFalse(result.failed)
        assertEquals(1,result.songs.size)
    }

    @Test fun emptyResultGetsBroaderQueryAndCancellationPropagates() = runBlocking {
        val queries = mutableListOf<String>()
        val result = searchCatalogue("journey pop","road trip") { queries.add(it); emptyList() }
        assertEquals(listOf("journey pop","road trip"), queries)
        assertFalse(result.failed)
        try {
            searchCatalogue("x", "x") { throw CancellationException("closed") }
            fail("Cancellation was swallowed")
        } catch (_: CancellationException) { }
    }

    @Test fun offlineNeverTakesCloudResultsAndDailyIsStable() {
        val tracks = (1..60).map { track(it.toString()) }
        val daily = base.copy(source=Source.DAILY)
        val a = build(tracks,request=daily,remote=listOf(track("online")))
        val b = build(tracks,request=daily.copy(round=23))
        assertEquals(a,b)
        assertTrue(a.songs.all { it in tracks })
        assertNotEquals(a.songs,build(tracks,request=daily,day=4001L).songs)
        val empty = assembleMix(base.copy(source=Source.DISCOVER),MixLibrary(),tracks,online=false)
        assertTrue(empty.songs.isEmpty())
        assertTrue(empty.summary.contains("connection"))
    }

    @Test fun blendBalancesAndNeverUsesBlockedOrDuplicatedFriendTracks() {
        val own = listOf(track("A","Echo"),track("B","Home"),track("C","Own"))
        val friend = "SuvMix/1\nEcho\tOther\tabcdefghijk\nNorth\tNight\t12345678901\nSkip\tAvoid\t11111111111\nEcho\tOther\tabcdefghijk"
        val blend = base.copy(source=Source.BLEND,friend=friend,count=4,omit="Skip")
        val result = build(own,request=blend)
        assertEquals(4,result.songs.size)
        assertEquals(2,result.songs.count { it in own })
        assertEquals(4,result.songs.map { it.id }.distinct().size)
        assertFalse(result.songs.any { it.artist=="Skip" })
        assertTrue(result.summary.contains("33% artist overlap"))
        assertTrue(build(own,request=blend.copy(count=2)).summary.contains("33% artist overlap"))
        assertTrue(build(own,request=blend.copy(friend="bad data")).songs.isEmpty())
        assertTrue(build(own,request=blend.copy(friend="SuvMix/1\nLocal\tOnly\t-")).songs.isEmpty())
    }

    @Test fun blendHonoursArtistMoodAndExclusionsOnBothSides() {
        val request = base.copy(source=Source.BLEND,friend=
            "SuvMix/1\nGuest\tDrive\t11111111111\nSecond\tPiano\t22222222222",prompt="Road trip")
        val own = listOf(track("me","Solo","Highway"))
        val result = build(own,request=request)
        assertEquals(listOf("me","11111111111"),result.songs.map { it.id })
        assertTrue(build(own,request=request.copy(omit="Guest")).songs.isEmpty())
    }

    @Test fun aiTermsAndIntroductionSurviveBlend() {
        val request = base.copy(source=Source.BLEND,friend="SuvMix/1\nOther\tStudy\t11111111111",
            prompt="padhai",ai=true)
        val mix = assembleMix(request,MixLibrary(),listOf(track("me","Solo","Piano")),
            plan=DjPlan("study","Your study session"))
        assertEquals(2,mix.songs.size)
        assertEquals("Your study session",mix.intro)
    }

    @Test fun relatedFallbackOnlyUsesAPublicNowPlayingArtist() = runBlocking {
        val lookups = mutableListOf<String>()
        val played = track("abcdefghijk","Silver").copy(source=SongSource.YOUTUBE)
        val next = track("next","Silver")
        suspend fun get(current: Song?, incognito: Boolean = false) =
            nowPlayingSuggestions(current,incognito,{ lookups.add(it.id); listOf(it) },
                { lookups.add(it); listOf(next) })
        get(null)
        get(played, true)
        get(played.copy(source=SongSource.LOCAL))
        get(played.copy(source=SongSource.DOWNLOADED))
        get(played.copy(isMembersOnly=true))
        assertTrue(lookups.isEmpty())
        assertEquals(listOf(next),get(played).songs)
        assertEquals(listOf("abcdefghijk","silver songs"),lookups)
        val related = nowPlayingSuggestions(played,false,{ listOf(next) },{ error("unexpected lookup") })
        assertEquals(listOf(next),related.songs)
    }

    @Test fun manualSeedCanReadOnlyArtistsFromPriorApp() {
        val shared = "SuvMix/1\nBirch\tTrack A\tabcdefghijk\nBirch - Topic\tTrack B\t-\nEcho\tSong C\t-\nUnknown\tTrack D\t-"
        assertEquals("Birch, Echo",artistInput(shared,""))
        assertEquals("Old choice",artistInput("SuvMix/1\nbad","Old choice"))
        assertEquals("",artistInput("","Old choice"))
        assertEquals("E, F",artistInput("E, F",""))
    }

    @Test fun preserveBothListenersWhenCloudTermsMissTheGuest() {
        val request = base.copy(source=Source.BLEND,friend="SuvMix/1\nGuest\tDrive\t11111111111\nOther\tDrive\t22222222222",
            prompt="Road trip",ai=true,count=2)
        val result = assembleMix(request,MixLibrary(), listOf(track("me","Solar","Highway Metal")),
            plan=DjPlan("metal","Original intro"))
        assertEquals(2,result.songs.size)
        assertEquals("me",result.songs.first().id)
        assertTrue(result.songs.last().artist in listOf("Guest","Other"))
        assertTrue(result.summary.contains("1 from friend"))
    }

    @Test fun relatedSongsRetainIndianLanguagesAndDifferentVowels() {
        val a = track("1","कलाकार","कल")
        val b = track("2","कलाकार","काल")
        val c = track("3","শিল্পী","মেঘ")
        val rows = listOf(a,b,c,a.copy(id="4",artist="कलाकार - Topic"),c.copy(title="alt"))
        val unique = com.suvojeet.suvmusic.util.distinctRelatedSongs(rows)
        assertEquals(listOf(a,b,c),unique)
        assertEquals(3,build(emptyList(),remote=unique).songs.size)
    }

    @Test fun generatedBlendsRepresentBothSidesWithoutRepeats() {
        repeat(100) { seed ->
            val random = Random(seed)
            val size = random.nextInt(2,24)
            val own = List(size) { track("own$it", "Artist " + random.nextInt(6),"Home $it") }
            val guest = List(size) {
                track("g" + it.toString().padStart(10,'0'), "Artist " + random.nextInt(6),"Guest $it")
                    .copy(source = SongSource.YOUTUBE)
            }
            val request = base.copy(source=Source.BLEND,count=size,friend=exchange(guest + guest),round=seed)
            val mix = build(own,request=request)
            assertEquals(size,mix.songs.size)
            assertEquals(size,mix.songs.map { it.identity }.distinct().size)
            assertEquals(size / 2,mix.songs.count { it.source == SongSource.YOUTUBE })
            assertEquals((size + 1) / 2,mix.songs.count { it in own })
            val excluded = mix.songs.last().id
            assertFalse(build(own,MixLibrary(disliked=setOf(excluded)),request).songs.any { it.id == excluded })
        }
    }

    @Test fun generatedLibrariesRespectLimitsFiltersAndDeterminism() {
        repeat(120) { n ->
            val random = Random(n)
            val input = List(random.nextInt(1,90)) { track(random.nextInt(40).toString(), "Band ${random.nextInt(6)}") }
            val request = base.copy(omit="Band 2",count=random.nextInt(1,26),round=n)
            val lib = MixLibrary(disliked=setOf("5","17"),blockedArtists=setOf("Band 3"))
            val output = build(input,lib,request).songs
            assertEquals(output,build(input,lib,request).songs)
            assertTrue(output.size <= request.count)
            assertEquals(output.size,output.map { it.id }.distinct().size)
            assertEquals(output.size,output.map { it.identity }.distinct().size)
            assertTrue(output.none { it.id in lib.disliked || it.artist == "Band 2" || it.artist == "Band 3" })
        }
    }
}
