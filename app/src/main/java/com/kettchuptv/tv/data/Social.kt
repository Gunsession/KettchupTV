package com.kettchuptv.tv.data

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

data class Person(val code: String = "", val name: String = "", val watching: String = "")

data class Invite(
    val id: String = "", val from: String = "", val fromCode: String = "", val titleKey: String = "", val key: String = "",
    val title: String = "", val sub: String = "", val image: String = "", val url: String = "",
    val pos: Long = 0, val dur: Long = 0, val ageSec: Long = 0, val live: Boolean = false, val party: String = "",
) {
    /** As a viewer to join: follows the sender's position while they're still watching. */
    fun asViewer() = LiveViewer(fromCode, false, titleKey, title, key, url, image, sub, from, "online", pos, dur, if (live) ageSec else 0)
}

/** Watch-together invites between Odyssey devices, through the gateway. */
object Social {
    private var headers: Map<String, String> = emptyMap()
    private val gson = Gson()
    private val http = OkHttpClient.Builder().connectTimeout(10, TimeUnit.SECONDS).readTimeout(10, TimeUnit.SECONDS).build()
    private val _invites = MutableStateFlow<List<Invite>>(emptyList())
    val invites: StateFlow<List<Invite>> = _invites

    fun init(h: Map<String, String>) { headers = h }

    /** online: others see what you watch and can join. private: listed, nothing shown, no joining. offline: hidden, no invites. */
    private lateinit var prefs: android.content.SharedPreferences
    private val _status = MutableStateFlow("online")
    val status: StateFlow<String> = _status
    fun initStatus(context: android.content.Context) {
        prefs = context.getSharedPreferences("odyssey_social", android.content.Context.MODE_PRIVATE)
        _status.value = prefs.getString("status", "online") ?: "online"
    }
    /** Saves [s] here and tells the gateway; also called at start so the gateway always matches. */
    suspend fun setStatus(s: String = _status.value): Boolean = withContext(Dispatchers.IO) {
        _status.value = s
        if (::prefs.isInitialized) prefs.edit().putString("status", s).apply()
        runCatching { call("presence", mapOf("status" to s)) != null }.getOrDefault(false)
    }

    private fun call(path: String, body: Any? = null): String? {
        val root = ServerConfig.root.ifEmpty { return null }
        val b = Request.Builder().url(root + "social/" + path)
        headers.forEach { (k, v) -> b.header(k, v) }
        if (body != null) b.post(gson.toJson(body).toRequestBody("application/json".toMediaType()))
        return http.newCall(b.build()).execute().use { r -> if (r.isSuccessful) r.body!!.string() else null }
    }

    suspend fun people(): List<Person> = withContext(Dispatchers.IO) {
        runCatching { call("people")?.let { gson.fromJson<List<Person>>(it, object : TypeToken<List<Person>>() {}.type) } }.getOrNull().orEmpty()
    }

    suspend fun refreshInvites() = withContext(Dispatchers.IO) {
        runCatching { call("invites")?.let { _invites.value = gson.fromJson(it, object : TypeToken<List<Invite>>() {}.type) } }
    }

    /** [to] is device codes, or null for everyone. Returns how many got it, or null on failure. */
    suspend fun invite(to: List<String>?, v: LiveViewer, party: String? = null): Int? = withContext(Dispatchers.IO) {
        val body = mapOf("to" to (to ?: "all"), "titleKey" to v.titleKey, "key" to v.key, "title" to v.title, "sub" to v.sub,
            "image" to v.image, "url" to v.url, "pos" to v.pos, "dur" to v.dur, "party" to party.orEmpty())
        runCatching { call("invite", body)?.let { (gson.fromJson(it, Map::class.java)["sent"] as? Double)?.toInt() } }.getOrNull()
    }

    /** The admins' current announcement, once per announcement. */
    suspend fun unseenAnnouncement(): Announcement? = withContext(Dispatchers.IO) {
        val a = runCatching { call("announcement")?.let { gson.fromJson(it, Announcement::class.java) } }.getOrNull() ?: return@withContext null
        if (a.id.isBlank() || (::prefs.isInitialized && prefs.getString("announceSeen", "") == a.id)) null else a
    }
    fun markSeen(a: Announcement) { if (::prefs.isInitialized) prefs.edit().putString("announceSeen", a.id).apply() }

    suspend fun sendCrash(text: String): Boolean = withContext(Dispatchers.IO) { runCatching { call("crash", mapOf("text" to text)) != null }.getOrDefault(false) }

    suspend fun dismiss(id: String) = withContext(Dispatchers.IO) {
        _invites.value = _invites.value.filterNot { it.id == id }
        runCatching { call("dismiss", mapOf("id" to id)) }
    }
}
