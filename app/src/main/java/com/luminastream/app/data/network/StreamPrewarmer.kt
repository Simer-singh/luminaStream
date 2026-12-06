package com.luminastream.app.data.network

import com.luminastream.app.data.model.StreamSource
import com.luminastream.app.data.model.StreamTransport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Warms DNS, TCP, and TLS sockets in the background for the top direct stream
 * so ExoPlayer can fetch the first video segment immediately when Play is tapped.
 */
class StreamPrewarmer(private val streamingClient: OkHttpClient) {

    suspend fun prewarm(source: StreamSource) = withContext(Dispatchers.IO) {
        if (source.transport == StreamTransport.P2P_MAGNET) return@withContext
        val url = source.url?.takeIf { it.startsWith("http://") || it.startsWith("https://") } ?: return@withContext
        runCatching {
            val reqBuilder = Request.Builder()
                .url(url)
                .head()
                .header("User-Agent", "LuminaStream/1.0 (Android)")
            source.headers.forEach { (k, v) -> reqBuilder.header(k, v) }
            streamingClient.newCall(reqBuilder.build()).execute().use { /* socket kept warm in pool */ }
        }
    }
}
