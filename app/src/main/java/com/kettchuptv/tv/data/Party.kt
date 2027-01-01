package com.kettchuptv.tv.data

import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

data class PartyState(val pos: Long = 0, val playing: Boolean = true, val ageMs: Long = 0)
data class PartyEvent(val seq: Long = 0, val who: String = "", val type: String = "", val text: String = "")
data class PartyView(
    val id: String = "", val host: String = "", val isHost: Boolean = false, val state: PartyState = PartyState(),
    val members: List<String> = emptyList(), val events: List<PartyEvent> = emptyList(), val seq: Long = 0,
    val me: String = "", val voice: List<VoiceMember> = emptyList(), val voiceAvailable: Boolean = false, val signals: List<VoiceSignal> = emptyList(),
)
data class VoiceMember(val code: String = "", val name: String = "")
data class VoiceSignal(val from: String = "", val data: String = "")
data class TurnCreds(val urls: List<String> = emptyList(), val username: String = "", val credential: String = "")

/** Watch parties through the gateway. Positions are milliseconds. */
object Party {
    private var headers: Map<String, String> = emptyMap()
    private val gson = Gson()
    private val http = OkHttpClient.Builder().connectTimeout(8, TimeUnit.SECONDS).readTimeout(8, TimeUnit.SECONDS).build()
    fun init(h: Map<String, String>) { headers = h }

    /** Body, or null; [ended] is true when the server says the party is gone. */
    private fun call(path: String, body: Any? = null): Pair<Int, String?> {
        val root = ServerConfig.root.ifEmpty { return 0 to null }
        val b = Request.Builder().url(root + "party/" + path)
        headers.forEach { (k, v) -> b.header(k, v) }
        if (body != null) b.post(gson.toJson(body).toRequestBody("application/json".toMediaType()))
        return http.newCall(b.build()).execute().use { r -> r.code to r.body?.string() }
    }

    suspend fun start(v: LiveViewer, posMs: Long): String? = withContext(Dispatchers.IO) {
        runCatching {
            val (code, s) = call("start", mapOf("url" to v.url, "key" to v.key, "titleKey" to v.titleKey, "title" to v.title, "sub" to v.sub, "image" to v.image, "pos" to posMs))
            if (code == 200) gson.fromJson(s, Map::class.java)["id"] as? String else null
        }.getOrNull()
    }

    /** null = couldn't reach the server this time; ended = the party is over. */
    /** Set after a 429: the caller waits a few seconds before polling again. */
    @Volatile var backOff = false
    suspend fun get(id: String, since: Long): Pair<PartyView?, Boolean> = withContext(Dispatchers.IO) {
        runCatching {
            val (code, s) = call("get?id=$id&since=$since")
            backOff = code == 429
            when (code) { 200 -> gson.fromJson(s, PartyView::class.java) to false; 404 -> null to true; else -> null to false }
        }.getOrDefault(null to false)
    }

    suspend fun state(id: String, posMs: Long, playing: Boolean) = withContext(Dispatchers.IO) {
        runCatching { call("state", mapOf("id" to id, "pos" to posMs, "playing" to playing)) }
    }

    suspend fun say(id: String, type: String, text: String) = withContext(Dispatchers.IO) {
        runCatching { call("say", mapOf("id" to id, "type" to type, "text" to text)) }
    }

    /** Joins or leaves the party's voice chat. Returns the server's error code, or null when it worked. */
    suspend fun voice(id: String, on: Boolean): String? = withContext(Dispatchers.IO) {
        runCatching { val (c, b) = call("voice", mapOf("id" to id, "on" to on)); if (c == 200) null else (gson.fromJson(b, Map::class.java)["error"] as? String ?: "error") }.getOrDefault("offline")
    }
    /** True when delivered; false on 429 or no connection (the caller retries). */
    suspend fun signal(id: String, to: String, data: String): Boolean = withContext(Dispatchers.IO) { runCatching { call("signal", mapOf("id" to id, "to" to to, "data" to data)).first == 200 }.getOrDefault(false) }
    suspend fun turn(id: String): TurnCreds? = withContext(Dispatchers.IO) {
        runCatching { val (c, b) = call("turn", mapOf("id" to id)); if (c == 200) gson.fromJson(b, TurnCreds::class.java) else null }.getOrNull()
    }

    suspend fun leave(id: String) = withContext(Dispatchers.IO) { runCatching { call("leave", mapOf("id" to id)) } }
}
