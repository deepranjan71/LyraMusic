package com.deep.musicplayer

import com.deep.musicplayer.data.innertube.ParsedArtistPage
import java.util.concurrent.ConcurrentHashMap

/**
 * In-memory cache for Artist Pages & Catalog details.
 * Prevents loading spinners when navigating back to or re-opening an artist page.
 */
object ArtistPageCache {
    private val pageCache = ConcurrentHashMap<String, ParsedArtistPage>()
    private val catalogCache = ConcurrentHashMap<String, ArtistCatalog>()

    private fun normalizeKey(name: String): String =
        name.lowercase().trim().replace(Regex("[^a-z0-9]"), "")

    fun getPage(artistName: String): ParsedArtistPage? {
        val key = normalizeKey(artistName)
        return if (key.isNotBlank()) pageCache[key] else null
    }

    fun putPage(artistName: String, page: ParsedArtistPage) {
        val key = normalizeKey(artistName)
        if (key.isNotBlank() && (page.topSongs.isNotEmpty() || page.albums.isNotEmpty())) {
            pageCache[key] = page
        }
    }

    fun getCatalog(artistName: String): ArtistCatalog? {
        val key = normalizeKey(artistName)
        return if (key.isNotBlank()) catalogCache[key] else null
    }

    fun putCatalog(artistName: String, catalog: ArtistCatalog) {
        val key = normalizeKey(artistName)
        if (key.isNotBlank() && (catalog.topSongs.isNotEmpty() || catalog.albums.isNotEmpty())) {
            catalogCache[key] = catalog
        }
    }

    fun clear() {
        pageCache.clear()
        catalogCache.clear()
    }
}
