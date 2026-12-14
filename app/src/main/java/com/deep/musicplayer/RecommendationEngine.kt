package com.deep.musicplayer

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlin.random.Random

object RecommendationEngine {

    suspend fun getPersonalizedSuggestions(): List<Track> = coroutineScope {
        val recentTracks: List<Track> = RecentlyPlayedManager.recentlyPlayedTracks.toList()
        val likedTracksList: List<Track> = LikedSongsManager.likedTracks.value

        val taste = TasteProfileManager.snapshot()
        val recentIds = recentTracks.map { it.id }.toSet()
        val likedIds = likedTracksList.map { it.id }.toSet()
        val hiddenArtists = taste.hiddenArtists
        val artistScores = mutableMapOf<String, Double>()
        taste.tracks.forEach { entry ->
            val artist = entry.track.artist.trim()
            if (artist.isNotBlank() && artist != "Unknown Artist" && artist != "Various Artists" &&
                artist.lowercase() !in hiddenArtists && entry.track.id !in taste.dislikedTrackIds
            ) {
                val score = (entry.listenedMs / 30_000.0).coerceAtMost(20.0) +
                    entry.searchSelections * 3.0 +
                    entry.completedCount * 5.0 -
                    entry.skippedCount * 5.0 +
                    (if (entry.track.id in recentIds) 1.0 else 0.0) +
                    (if (entry.track.id in likedIds) 6.0 else 0.0)
                artistScores[artist] = (artistScores[artist] ?: 0.0) + score.coerceAtLeast(0.0)
            }
        }
        (recentTracks + likedTracksList).forEach { track ->
            if (track.artist.isNotBlank() && track.artist != "Unknown Artist" &&
                track.artist != "Various Artists" && track.artist.lowercase() !in hiddenArtists
            ) {
                artistScores[track.artist] = (artistScores[track.artist] ?: 0.0) + 1.0
            }
        }
        val userArtists = artistScores.entries
            .sortedByDescending { it.value }
            .map { it.key }
            .take(3)
        val searchSeeds = taste.searches
            .sortedWith(compareByDescending<TasteSearch> { it.count }.thenByDescending { it.lastSearchedAt })
            .map { it.query }
            .take(2)

        if (userArtists.isEmpty() && searchSeeds.isEmpty()) {
            return@coroutineScope ContentSanitizer.filterSafeTracks(MusicRepository.getTrendingTracks())
                .filter { it.id !in taste.dislikedTrackIds && it.artist.trim().lowercase() !in hiddenArtists }
                .take(20)
        }

        val suggestedTracks = mutableListOf<Track>()

        val deferreds = userArtists.map { artist ->
            async(Dispatchers.IO) {
                MusicRepository.search("$artist Hits")
            }
        } + searchSeeds.map { query ->
            async(Dispatchers.IO) { MusicRepository.search(query) }
        }

        val results = deferreds.awaitAll()
        results.forEach { trackList ->
            suggestedTracks.addAll(trackList)
        }

        val trackProfiles = taste.tracks.associateBy { it.track.id }
        val tieBreakers = suggestedTracks.associate { it.id to Random.nextDouble(0.0, 0.1) }
        val ranked = ContentSanitizer.filterSafeTracks(suggestedTracks)
            .filter { it.id !in taste.dislikedTrackIds && it.artist.trim().lowercase() !in hiddenArtists }
            .distinctBy { it.id }
            .sortedByDescending { track ->
                val profile = trackProfiles[track.id]
                (artistScores[track.artist] ?: 0.0) -
                    (profile?.skippedCount ?: 0) * 8.0 +
                    (profile?.completedCount ?: 0) * 8.0 +
                    (if (track.id in likedIds) 10.0 else 0.0) +
                    (tieBreakers[track.id] ?: 0.0)
            }
        val result = mutableListOf<Track>()
        val resultArtistCounts = mutableMapOf<String, Int>()
        ranked.forEach { track ->
            val count = resultArtistCounts[track.artist] ?: 0
            if (count < 4) {
                result += track
                resultArtistCounts[track.artist] = count + 1
            }
        }
        result.take(20)
    }

    suspend fun generateArtistRadio(artistName: String): List<Track> = coroutineScope {
        val reqCatalog = async(Dispatchers.IO) { MusicRepository.getArtistCatalog(artistName) }
        val catalog = reqCatalog.await()

        val radioTracks = mutableListOf<Track>()
        radioTracks.addAll(catalog.topSongs)

        if (catalog.similarArtists.isNotEmpty()) {
            val similarDeferreds = catalog.similarArtists.take(4).map { simArtist ->
                async(Dispatchers.IO) {
                    MusicRepository.search("${simArtist.name} Hits")
                }
            }
            val simResults = similarDeferreds.awaitAll()
            simResults.forEach { list ->
                radioTracks.addAll(list.take(5))
            }
        }

        ContentSanitizer.filterSafeTracks(radioTracks.distinctBy { it.id }).shuffled()
    }
}
