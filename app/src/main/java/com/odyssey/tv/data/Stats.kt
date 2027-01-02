package com.odyssey.tv.data

import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

data class TitleStats(val views: Int = 0, val watching: Int = 0)

/** Someone watching right now. [pos] is seconds, [ageSec] how long ago they reported it. */
data class LiveViewer(
    val code: String = "", val self: Boolean = false, val titleKey: String = "", val title: String = "", val key: String = "",
    val url: String = "", val image: String = "", val sub: String = "", val who: String = "", val status: String = "online", val pos: Long = 0, val dur: Long = 0, val ageSec: Long = 0,
) {
    /** Where they are now, assuming they kept playing. */
    val nowMs: Long get() = ((pos + ageSec) * 1000).let { if (dur > 0) it.coerceAtMost(dur * 1000) else it }
    val isSeries: Boolean get() = titleKey.startsWith("series:")
}

/**
 * Views and "watching now" across everyone using the gateway. The player reports
 * play / ping / stop (Nova gets play and stop, as with the original app); screens read [titles].
 */
object Stats {
    private val _titles = MutableStateFlow<Map<String, TitleStats>>(emptyMap())
    val titles: StateFlow<Map<String, TitleStats>> = _titles
    private var headers: Map<String, String> = emptyMap()
    private val gson = Gson()
    private val http = OkHttpClient.Builder().connectTimeout(10, TimeUnit.SECONDS).readTimeout(10, TimeUnit.SECONDS).build()

    fun init(h: Map<String, String>) { headers = h }

    private val _live = MutableStateFlow<List<LiveViewer>>(emptyList())
    val live: StateFlow<List<LiveViewer>> = _live

    suspend fun refreshLive() = withContext(Dispatchers.IO) {
        val root = ServerConfig.root.ifEmpty { return@withContext }
        runCatching {
            http.newCall(request(root + "stats/live")).execute().use { r ->
                // Parse each element with the concrete class so obfuscation can never turn
                // the list into LinkedTreeMap values (which would throw ClassCastException).
                if (r.isSuccessful) _live.value = gson.fromJson(r.body!!.string(), JsonArray::class.java)
                    .mapNotNull { runCatching { gson.fromJson(it, LiveViewer::class.java) }.getOrNull() }
                    .filter { it.url.isNotBlank() }
            }
        }
    }

    fun movieKey(id: String) = "movie:$id"
    fun seriesKey(id: String) = "series:$id"

    private fun request(url: String) = Request.Builder().url(url).apply { headers.forEach { (k, v) -> header(k, v) } }.build()

    suspend fun refresh() = withContext(Dispatchers.IO) {
        val root = ServerConfig.root.ifEmpty { return@withContext }
        runCatching {
            http.newCall(request(root + "stats/titles")).execute().use { r ->
                // Build the map from a JsonObject and parse each value with the concrete
                // class, so obfuscation can't leave LinkedTreeMap values (ClassCastException).
                if (r.isSuccessful) _titles.value = gson.fromJson(r.body!!.string(), JsonObject::class.java)
                    .entrySet().associate { (k, v) -> k to gson.fromJson(v, TitleStats::class.java) }
            }
        }
    }

    /** [action] is play, ping or stop; [mediaId] is the movie or episode id Nova knows. */
    suspend fun report(action: String, mediaId: String, titleKey: String, title: String, positionMs: Long = 0, durationMs: Long = 0,
               mediaKey: String = "", streamUrl: String = "", image: String? = null, sub: String? = null) =
        withContext(Dispatchers.IO) {
            val root = ServerConfig.root.ifEmpty { return@withContext }
            val url = (root + "stb/v2/Video/Watching").toHttpUrlOrNull()?.newBuilder()
                ?.addQueryParameter("action", action)
                ?.addQueryParameter("movie_id", mediaId)
                ?.addQueryParameter("title_key", titleKey)
                ?.addQueryParameter("title", title)
                ?.apply {
                    // Position goes with every report so others can join; the gateway sends Nova only what it had before.
                    addQueryParameter("resume", (positionMs / 1000).toString())
                    addQueryParameter("movie_duration", (durationMs / 1000).toString())
                    if (mediaKey.isNotBlank()) addQueryParameter("media_key", mediaKey)
                    if (streamUrl.isNotBlank()) addQueryParameter("url", streamUrl)
                    image?.takeIf { it.isNotBlank() }?.let { addQueryParameter("image", it) }
                    sub?.takeIf { it.isNotBlank() }?.let { addQueryParameter("sub", it) }
                }?.build() ?: return@withContext
            runCatching { http.newCall(request(url.toString())).execute().close() }
        }
}
