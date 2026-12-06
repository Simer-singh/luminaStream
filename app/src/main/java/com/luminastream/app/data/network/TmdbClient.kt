package com.luminastream.app.data.network

import com.luminastream.app.data.model.EpisodeItem
import com.luminastream.app.data.model.MediaItem
import com.luminastream.app.data.model.MediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder

class TmdbClient(
    private val httpClient: OkHttpClient,
    private val json: Json,
    private val lowRamImages: Boolean = false
) {
    private val baseUrl = "https://api.themoviedb.org/3"
    private val posterBase = if (lowRamImages) "https://image.tmdb.org/t/p/w342" else "https://image.tmdb.org/t/p/w500"
    private val backdropBase = if (lowRamImages) "https://image.tmdb.org/t/p/w780" else "https://image.tmdb.org/t/p/w1280"

    suspend fun fetchTrending(apiKey: String, type: MediaType): List<MediaItem> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) return@withContext emptyList()
        val endpoint = if (type == MediaType.MOVIE) "trending/movie/week" else "trending/tv/week"
        runCatching {
            val body = get("$baseUrl/$endpoint?api_key=$apiKey")
            val results = json.parseToJsonElement(body).jsonObject["results"]?.jsonArray ?: JsonArray(emptyList())
            results.mapNotNull { parseItem(it.jsonObject, type) }
        }.getOrDefault(emptyList())
    }

    suspend fun searchMulti(apiKey: String, query: String): List<MediaItem> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank() || query.isBlank()) return@withContext emptyList()
        runCatching {
            val encoded = URLEncoder.encode(query.trim(), "UTF-8")
            val body = get("$baseUrl/search/multi?api_key=$apiKey&query=$encoded")
            val results = json.parseToJsonElement(body).jsonObject["results"]?.jsonArray ?: JsonArray(emptyList())
            results.mapNotNull { el ->
                val obj = el.jsonObject
                val mediaType = obj["media_type"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                when (mediaType) {
                    "movie" -> parseItem(obj, MediaType.MOVIE)
                    "tv" -> parseItem(obj, MediaType.SERIES)
                    else -> null
                }
            }
        }.getOrDefault(emptyList())
    }

    suspend fun fetchDetails(apiKey: String, type: MediaType, tmdbId: Int): MediaItem? = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) return@withContext null
        val path = if (type == MediaType.MOVIE) "movie/$tmdbId" else "tv/$tmdbId"
        runCatching {
            val body = get("$baseUrl/$path?api_key=$apiKey&append_to_response=external_ids")
            val obj = json.parseToJsonElement(body).jsonObject
            val imdbId = obj["external_ids"]?.jsonObject?.get("imdb_id")?.jsonPrimitive?.contentOrNull
                ?: obj["imdb_id"]?.jsonPrimitive?.contentOrNull
            val baseItem = parseItem(obj, type, imdbIdOverride = imdbId) ?: return@runCatching null

            val episodes = if (type == MediaType.SERIES) {
                val seasonCount = (obj["number_of_seasons"]?.jsonPrimitive?.intOrNull ?: 1).coerceAtMost(5)
                val allEps = mutableListOf<EpisodeItem>()
                for (s in 1..seasonCount) {
                    val seasonBody = runCatching { get("$baseUrl/tv/$tmdbId/season/$s?api_key=$apiKey") }.getOrNull()
                    if (seasonBody != null) {
                        val sObj = json.parseToJsonElement(seasonBody).jsonObject
                        val eps = sObj["episodes"]?.jsonArray ?: JsonArray(emptyList())
                        eps.forEach { epEl ->
                            val ep = epEl.jsonObject
                            val epNum = ep["episode_number"]?.jsonPrimitive?.intOrNull ?: 1
                            val epId = "${imdbId ?: "tmdb:$tmdbId"}:$s:$epNum"
                            val still = ep["still_path"]?.jsonPrimitive?.contentOrNull?.let { "$posterBase$it" }.orEmpty()
                            allEps += EpisodeItem(
                                id = epId,
                                season = s,
                                episode = epNum,
                                title = ep["name"]?.jsonPrimitive?.contentOrNull ?: "Episode $epNum",
                                overview = ep["overview"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                                thumbnailUrl = still,
                                released = ep["air_date"]?.jsonPrimitive?.contentOrNull.orEmpty()
                            )
                        }
                    }
                }
                allEps
            } else {
                emptyList()
            }

            val genres = obj["genres"]?.jsonArray?.mapNotNull {
                it.jsonObject["name"]?.jsonPrimitive?.contentOrNull
            } ?: emptyList()

            val runtimeMinutes = obj["runtime"]?.jsonPrimitive?.intOrNull
            baseItem.copy(
                imdbId = imdbId,
                genres = genres,
                runtime = runtimeMinutes?.let { "$it min" }.orEmpty(),
                episodes = episodes
            )
        }.getOrNull()
    }

    private fun parseItem(obj: JsonObject, type: MediaType, imdbIdOverride: String? = null): MediaItem? {
        val tmdbId = obj["id"]?.jsonPrimitive?.intOrNull ?: return null
        val title = obj["title"]?.jsonPrimitive?.contentOrNull
            ?: obj["name"]?.jsonPrimitive?.contentOrNull ?: return null
        val posterPath = obj["poster_path"]?.jsonPrimitive?.contentOrNull
        val backdropPath = obj["backdrop_path"]?.jsonPrimitive?.contentOrNull
        val date = obj["release_date"]?.jsonPrimitive?.contentOrNull
            ?: obj["first_air_date"]?.jsonPrimitive?.contentOrNull.orEmpty()

        return MediaItem(
            id = imdbIdOverride ?: "tmdb:$tmdbId",
            title = title,
            type = type,
            posterUrl = posterPath?.let { "$posterBase$it" }.orEmpty(),
            backdropUrl = backdropPath?.let { "$backdropBase$it" } ?: posterPath?.let { "$posterBase$it" }.orEmpty(),
            overview = obj["overview"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            year = date.take(4),
            rating = obj["vote_average"]?.jsonPrimitive?.doubleOrNull ?: 0.0,
            tmdbId = tmdbId,
            imdbId = imdbIdOverride
        )
    }

    private fun get(url: String): String {
        val req = Request.Builder().url(url).build()
        httpClient.newCall(req).execute().use { res ->
            if (!res.isSuccessful) throw IllegalStateException("TMDB HTTP ${res.code}")
            return res.body?.string().orEmpty()
        }
    }
}
