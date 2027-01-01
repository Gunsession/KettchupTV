package com.kettchuptv.tv.data

import com.google.gson.Gson
import com.google.gson.JsonObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

data class PendingDevice(val code: String = "", val name: String = "", val ip: String = "", val version: String = "", val firstSeen: String = "", val lastSeen: String = "")
data class ApprovedDevice(val code: String = "", val label: String = "", val name: String = "", val admin: Boolean = false, val approvedAt: String = "",
                          val ip: String = "", val version: String = "", val lastSeen: String = "", val watching: String = "", val kids: Boolean = false)
data class UsageRow(val code: String = "", val name: String = "", val plays: Int = 0, val minutes: Int = 0, val lastSeen: String = "", val idle: Boolean = false)
data class TopTitle(val titleKey: String = "", val title: String = "", val views: Int = 0, val watching: Int = 0)
data class Announcement(val id: String = "", val text: String = "", val by: String = "", val ts: String = "")
data class CrashReport(val ts: String = "", val code: String = "", val name: String = "", val version: String = "", val text: String = "")
data class Dashboard(val devices: List<UsageRow> = emptyList(), val hoursUtc: List<Int> = emptyList(), val top: List<TopTitle> = emptyList(),
                     val announcement: Announcement? = null, val crashes: List<CrashReport> = emptyList())
data class DeviceList(val self: String = "", val pending: List<PendingDevice> = emptyList(), val approved: List<ApprovedDevice> = emptyList())

/**
 * Gateway admin API. Only devices the gateway marks as admin get anything back;
 * the Admin tab stays hidden everywhere else.
 */
object AdminApi {
    private val _isAdmin = MutableStateFlow(false)
    val isAdmin: StateFlow<Boolean> = _isAdmin
    private val _isKids = MutableStateFlow(false)
    /** Kids mode: an admin set this device to family titles only. */
    val isKids: StateFlow<Boolean> = _isKids
    private var headers: Map<String, String> = emptyMap()
    private val gson = Gson()
    private val http = OkHttpClient.Builder().connectTimeout(10, TimeUnit.SECONDS).readTimeout(10, TimeUnit.SECONDS).build()

    fun init(h: Map<String, String>) { headers = h }

    private suspend fun call(path: String, body: Map<String, String>? = null): String = withContext(Dispatchers.IO) {
        val root = ServerConfig.root
        require(root.isNotEmpty()) { "No gateway" }
        val b = Request.Builder().url(root + "admin/" + path)
        headers.forEach { (k, v) -> b.header(k, v) }
        if (body != null) b.post(gson.toJson(body).toRequestBody("application/json".toMediaType()))
        http.newCall(b.build()).execute().use { r ->
            val text = r.body?.string().orEmpty()
            if (!r.isSuccessful) {
                val err = runCatching { gson.fromJson(text, JsonObject::class.java).get("error").asString }.getOrDefault("HTTP ${r.code}")
                throw IllegalStateException(err)
            }
            text
        }
    }

    suspend fun refreshRole() {
        runCatching { gson.fromJson(call("me"), JsonObject::class.java) }.getOrNull()?.let { me ->
            _isAdmin.value = me.get("admin")?.asBoolean ?: false
            _isKids.value = me.get("kids")?.asBoolean ?: false
        }
    }

    suspend fun devices(): DeviceList = gson.fromJson(call("devices"), DeviceList::class.java)
    suspend fun approve(code: String, label: String = ""): DeviceList = gson.fromJson(call("approve", mapOf("code" to code, "label" to label)), DeviceList::class.java)
    suspend fun deny(code: String): DeviceList = gson.fromJson(call("deny", mapOf("code" to code)), DeviceList::class.java)
    suspend fun revoke(code: String): DeviceList = gson.fromJson(call("revoke", mapOf("code" to code)), DeviceList::class.java)
    suspend fun setAdmin(code: String, on: Boolean): DeviceList = gson.fromJson(call("admin", mapOf("code" to code, "admin" to on.toString())), DeviceList::class.java)
    suspend fun setKids(code: String, on: Boolean): DeviceList = gson.fromJson(call("kids", mapOf("code" to code, "kids" to on.toString())), DeviceList::class.java)
    suspend fun dashboard(): Dashboard = gson.fromJson(call("dashboard"), Dashboard::class.java)
    suspend fun announce(text: String) { call("announce", mapOf("text" to text)) }
    suspend fun rename(code: String, label: String): DeviceList = gson.fromJson(call("rename", mapOf("code" to code, "label" to label)), DeviceList::class.java)
}
