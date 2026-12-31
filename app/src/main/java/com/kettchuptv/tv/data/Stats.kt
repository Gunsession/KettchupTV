package com.kettchuptv.tv.data

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

data class TitleStats(val views: Int = 0, val watching: Int = 0)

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
    private val type = object : TypeToken<Map<String, TitleStats>>() {}.type

    fun init(h: Map<String, String>) { headers = h }

    fun movieKey(id: String) = "movie:$id"
    fun seriesKey(id: String) = "series:$id"

    private fun request(url: String) = Request.Builder().url(url).apply { headers.forEach { (k, v) -> header(k, v) } }.build()

    suspend fun refresh() = withContext(Dispatchers.IO) {
        val root = ServerConfig.root.ifEmpty { return@withContext }
        runCatching {
            http.newCall(request(root + "stats/titles")).execute().use { r ->
                if (r.isSuccessful) _titles.value = gson.fromJson(r.body!!.string(), type)
            }
        }
    }

    /** [action] is play, ping or stop; [mediaId] is the movie or episode id Nova knows. */
    suspend fun report(action: String, mediaId: String, titleKey: String, title: String, positionMs: Long = 0, durationMs: Long = 0) =
        withContext(Dispatchers.IO) {
            val root = ServerConfig.root.ifEmpty { return@withContext }
            val url = (root + "stb/v2/Video/Watching").toHttpUrlOrNull()?.newBuilder()
                ?.addQueryParameter("action", action)
                ?.addQueryParameter("movie_id", mediaId)
                ?.addQueryParameter("title_key", titleKey)
                ?.addQueryParameter("title", title)
                ?.apply {
                    if (action == "stop") {
                        addQueryParameter("resume", (positionMs / 1000).toString())
                        addQueryParameter("movie_duration", (durationMs / 1000).toString())
                    }
                }?.build() ?: return@withContext
            runCatching { http.newCall(request(url.toString())).execute().close() }
        }
}
