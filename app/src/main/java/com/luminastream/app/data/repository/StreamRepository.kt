package com.luminastream.app.data.repository

import com.luminastream.app.data.model.InstalledAddon
import com.luminastream.app.data.model.MediaItem
import com.luminastream.app.data.model.MediaType
import com.luminastream.app.data.model.StreamSource
import com.luminastream.app.data.model.StreamTransport
import com.luminastream.app.data.network.BuiltInOpenCinema
import com.luminastream.app.data.network.StremioAddonClient
import com.luminastream.app.data.network.TmdbClient
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

data class HomeCatalogData(
    val featured: List<MediaItem> = emptyList(),
    val trendingMovies: List<MediaItem> = emptyList(),
    val trendingSeries: List<MediaItem> = emptyList(),
    val openCinema: List<MediaItem> = BuiltInOpenCinema.catalog()
)

class StreamRepository(
    private val stremioClient: StremioAddonClient,
    private val tmdbClient: TmdbClient
) {
    suspend fun loadHomeCatalog(
        addons: List<InstalledAddon>,
        tmdbApiKey: String
    ): HomeCatalogData = coroutineScope {
        val enabledCatalogAddons = addons.filter { it.enabled && it.resources.contains("catalog") && !it.manifestUrl.startsWith("local://") }
        val primaryAddon = enabledCatalogAddons.firstOrNull()

        val moviesDeferred = async {
            val tmdb = if (tmdbApiKey.isNotBlank()) tmdbClient.fetchTrending(tmdbApiKey, MediaType.MOVIE) else emptyList()
            if (tmdb.isNotEmpty()) tmdb
            else if (primaryAddon != null) stremioClient.fetchCatalog(primaryAddon, MediaType.MOVIE, "top")
            else emptyList()
        }

        val seriesDeferred = async {
            val tmdb = if (tmdbApiKey.isNotBlank()) tmdbClient.fetchTrending(tmdbApiKey, MediaType.SERIES) else emptyList()
            if (tmdb.isNotEmpty()) tmdb
            else if (primaryAddon != null) stremioClient.fetchCatalog(primaryAddon, MediaType.SERIES, "top")
            else emptyList()
        }

        val movies = moviesDeferred.await()
        val series = seriesDeferred.await()
        val openCinema = BuiltInOpenCinema.catalog()
        val featured = (movies.take(4) + series.take(2) + openCinema.take(2)).distinctBy { it.id }

        HomeCatalogData(
            featured = featured,
            trendingMovies = movies,
            trendingSeries = series,
            openCinema = openCinema
        )
    }

    suspend fun search(
        query: String,
        addons: List<InstalledAddon>,
        tmdbApiKey: String
    ): List<MediaItem> = coroutineScope {
        if (query.isBlank()) return@coroutineScope emptyList()
        val results = mutableListOf<MediaItem>()

        val tmdbJob = async { tmdbClient.searchMulti(tmdbApiKey, query) }
        val openJob = async { BuiltInOpenCinema.catalog(query) }
        val catalogAddons = addons.filter { it.enabled && it.resources.contains("catalog") && !it.manifestUrl.startsWith("local://") }.take(2)

        val addonJobs = catalogAddons.flatMap { addon ->
            listOf(
                async { stremioClient.fetchCatalog(addon, MediaType.MOVIE, "top", query) },
                async { stremioClient.fetchCatalog(addon, MediaType.SERIES, "top", query) }
            )
        }

        results += openJob.await()
        results += tmdbJob.await()
        addonJobs.awaitAll().forEach { results += it }
        results.distinctBy { "${it.type}_${it.id}" }
    }

    suspend fun loadDetails(
        item: MediaItem,
        addons: List<InstalledAddon>,
        tmdbApiKey: String
    ): MediaItem {
        if (item.id.startsWith("open_")) {
            return BuiltInOpenCinema.findById(item.id) ?: item
        }
        if (item.tmdbId != null && tmdbApiKey.isNotBlank()) {
            val tmdbDetailed = tmdbClient.fetchDetails(tmdbApiKey, item.type, item.tmdbId)
            if (tmdbDetailed != null) return tmdbDetailed
        }
        val metaAddon = addons.firstOrNull { it.enabled && it.resources.contains("meta") && !it.manifestUrl.startsWith("local://") }
        if (metaAddon != null) {
            val fetched = stremioClient.fetchMeta(metaAddon, item.type, item.stremioId)
            if (fetched != null) return fetched
        }
        return item
    }

    suspend fun fetchStreams(
        type: MediaType,
        stremioId: String,
        addons: List<InstalledAddon>,
        preferDirectHttps: Boolean
    ): List<StreamSource> = coroutineScope {
        val streamAddons = addons.filter { it.enabled && it.resources.contains("stream") }
        val all = streamAddons.map { addon ->
            async { stremioClient.fetchStreams(addon, type, stremioId) }
        }.awaitAll().flatten()

        if (preferDirectHttps) {
            all.sortedBy { source ->
                when (source.transport) {
                    StreamTransport.HTTPS_DIRECT -> 0
                    StreamTransport.HLS_OR_DASH -> 1
                    StreamTransport.P2P_MAGNET -> 2
                }
            }
        } else {
            all
        }
    }

    suspend fun installAddon(manifestUrl: String): Result<InstalledAddon> {
        return stremioClient.fetchManifest(manifestUrl)
    }
}
