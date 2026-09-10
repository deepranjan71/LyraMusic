package com.deep.musicplayer

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

data class MoodProfile(
    val id: String,
    val name: String,
    val icon: String,
    val primaryQuery: String,
    val secondaryQuery: String,
    val gradientColors: List<Long>
)

object AIMoodRepository {

    val defaultMoods = listOf(
        MoodProfile(
            id = "chill",
            name = "Bollywood Chill",
            icon = "🧘",
            primaryQuery = "Top Bollywood Acoustic Hits",
            secondaryQuery = "Arijit Singh Chill Melodies",
            gradientColors = listOf(0xFF00B4DB, 0xFF0083B0)
        ),
        MoodProfile(
            id = "workout",
            name = "Workout Energy",
            icon = "⚡",
            primaryQuery = "Punjabi Fire Gym Hits",
            secondaryQuery = "Global Top 50 EDM",
            gradientColors = listOf(0xFFF7971E, 0xFFFFD200)
        ),
        MoodProfile(
            id = "drive",
            name = "Late Night Drive",
            icon = "🌙",
            primaryQuery = "Bollywood Late Night Drive Hits",
            secondaryQuery = "The Weeknd Taylor Swift Hits",
            gradientColors = listOf(0xFF2C3E50, 0xFF4CA1AF)
        ),
        MoodProfile(
            id = "romance",
            name = "Bollywood Romance",
            icon = "🌧️",
            primaryQuery = "Top Bollywood Romantic Hits",
            secondaryQuery = "Arijit Singh Shreya Ghoshal Hits",
            gradientColors = listOf(0xFFEE9CA7, 0xFFFFDDE1)
        ),
        MoodProfile(
            id = "focus",
            name = "Focus Beats",
            icon = "🎯",
            primaryQuery = "AR Rahman Instrumental Hits",
            secondaryQuery = "LoFi Bollywood Focus",
            gradientColors = listOf(0xFF11998E, 0xFF38EF7D)
        ),
        MoodProfile(
            id = "sad",
            name = "Emotional Hits",
            icon = "💔",
            primaryQuery = "Top Bollywood Sad Melodies",
            secondaryQuery = "Arijit Singh B Praak Hits",
            gradientColors = listOf(0xFF833AB4, 0xFFFD1D1D)
        ),
        MoodProfile(
            id = "party",
            name = "Party Anthems",
            icon = "🎉",
            primaryQuery = "Top Bollywood Party Hits 2025",
            secondaryQuery = "Badshah Honey Singh Hits",
            gradientColors = listOf(0xFFDA22FF, 0xFF9733EE)
        )
    )

    suspend fun generateMoodPlaylist(mood: MoodProfile): Album = coroutineScope {
        val req1 = async(Dispatchers.IO) { MusicRepository.search(mood.primaryQuery) }
        val req2 = async(Dispatchers.IO) { MusicRepository.search(mood.secondaryQuery) }

        val tracks1 = req1.await()
        val tracks2 = req2.await()

        val combinedTracks = (tracks1 + tracks2).distinctBy { it.id }.shuffled()
        val topTracks = if (combinedTracks.isNotEmpty()) combinedTracks.take(20) else emptyList()

        val cover = topTracks.firstOrNull()?.thumbnailUrl.orEmpty().ifBlank {
            "https://c.saavncdn.com/artists/Arijit_Singh_002_20230323062147_500x500.jpg"
        }

        Album(
            id = "ai_mood_${mood.id}",
            title = "${mood.icon} ${mood.name}",
            artist = "Bollywood & Global Hits Mix",
            coverUrl = cover,
            year = "2025",
            tracks = topTracks
        )
    }

    suspend fun generateCustomPromptPlaylist(prompt: String): Album = withContext(Dispatchers.IO) {
        val tracks = MusicRepository.search("$prompt Bollywood Hits")
        val cover = tracks.firstOrNull()?.thumbnailUrl.orEmpty().ifBlank {
            "https://c.saavncdn.com/artists/Justin_Bieber_500x500.jpg"
        }

        Album(
            id = "ai_prompt_${prompt.hashCode()}",
            title = "🤖 AI: ${prompt.take(20)}",
            artist = "AI Prompt Mix",
            coverUrl = cover,
            year = "2025",
            tracks = tracks
        )
    }
}