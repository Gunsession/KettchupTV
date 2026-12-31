package com.kettchuptv.tv.data

import com.google.gson.Gson
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.reflect.TypeToken
import com.kettchuptv.tv.BuildConfig
import com.kettchuptv.tv.data.model.Channel
import com.kettchuptv.tv.data.model.MenuItem
import com.kettchuptv.tv.data.model.Movie
import com.kettchuptv.tv.data.model.Programme
import com.kettchuptv.tv.data.model.Radio
import com.kettchuptv.tv.data.model.Series
import com.kettchuptv.tv.data.model.SportsEvent
import com.kettchuptv.tv.data.model.VodCategory

sealed interface LoginResult {
    data object Ok : LoginResult
    data object DeviceLimit : LoginResult
    data class Error(val message: String) : LoginResult
}

/**
 * [account] is the /mobile/v2 base (ConnectMobile: login, sports, radio);
 * [content] is the /stb/v2 base (channels, EPG, VOD), matching the 1.x app.
 */
class Repository(private val account: NovaApi, private val content: NovaApi, val session: Session, cacheDir: java.io.File) {
    private val gson = Gson()
    /** Every title, for search. */
    val catalog = Catalog(this, java.io.File(cacheDir, "catalog.json"))
    var menu: List<MenuItem> = emptyList()
        private set

    suspend fun login(email: String, password: String, forceLogout: Boolean = false): LoginResult {
        val hash = Session.md5(password)
        val body = envelope("login") {
            addProperty("email", email)
            addProperty("password", hash)
            addProperty("token", "")
            addProperty("forceLogout", forceLogout)
            addProperty("device", "Android_TV")
        }
        val res = runCatching { account.connect(body).asJsonObject }
            .getOrElse { return LoginResult.Error("Can't reach the server. Check your connection.") }
        val status = res.str("status") ?: return LoginResult.Error("Unexpected server response.")
        return when {
            status.equals("ok", ignoreCase = true) -> {
                session.save(email, hash)
                menu = res.get("main_menu_items")?.takeIf { it.isJsonArray }?.let { parse(it.asJsonArray) } ?: emptyList()
                LoginResult.Ok
            }
            status.contains("max", ignoreCase = true) -> LoginResult.DeviceLimit
            else -> LoginResult.Error(status)
        }
    }

    suspend fun logout() {
        runCatching {
            account.connect(envelope("logOut") {
                addProperty("email", session.email)
                addProperty("password", session.passwordHash)
            })
        }
        session.clear()
    }

    suspend fun channels(): List<Channel> {
        val res = content.channels(session.authQuery())
        return res.findArray("tv_channel")?.let { parse(it) } ?: emptyList()
    }

    /** Programmes from 24 h ago to 4 h ahead, grouped by channel id. */
    suspend fun epg(now: Long = System.currentTimeMillis()): Map<String, List<Programme>> {
        val q = session.authQuery() + mapOf("start" to "${now - 86_400_000}", "end" to "${now + 14_400_000}")
        val programmes: List<Programme> = content.epg(q).findArray("programs")?.let { parse(it) } ?: emptyList()
        return programmes.groupBy { it.channelId ?: "" }
    }

    suspend fun categories(): List<VodCategory> =
        content.categories(session.authQuery() + ("type" to "svod")).findArray("vod_categories")?.let { parse(it) } ?: emptyList()

    suspend fun movies(categoryId: String): List<Movie> =
        content.movies(session.authQuery() + ("category_id" to categoryId)).findArray("movies")?.let { parse(it) } ?: emptyList()

    suspend fun movie(id: String): Movie? {
        val root = content.movieDetails(session.authQuery() + ("movie_id" to id)) as? JsonObject ?: return null
        val res = root.obj("response") ?: root
        // movie_info arrives as a one-element array.
        val info = res.get("movie_info")?.let { if (it.isJsonArray) it.asJsonArray.firstOrNull() else it }
            ?: res.obj("movieDetail") ?: return null
        return gson.fromJson(info, Movie::class.java)
    }

    suspend fun sports(): List<SportsEvent> = parse(boxData("programmeList"))

    suspend fun radios(): List<Radio> =
        parse<Radio>(boxData("radioProgrammeList")).sortedBy { it.position?.toIntOrNull() ?: Int.MAX_VALUE }

    /** All titles flagged as series across the VOD categories. */
    suspend fun seriesTitles(): List<Movie> = coroutineScope {
        categories().filter { it.name.contains("series", true) }
            .map { async { runCatching { movies(it.id) }.getOrDefault(emptyList()) } }
            .awaitAll().flatten()
            .filter { it.isSeries.equals("true", true) || it.isSeries == "1" }
            .distinctBy { it.id }
    }

    /** The first [count] categories that actually hold titles, fetched in parallel. */
    suspend fun homeRows(count: Int = 8): List<Pair<VodCategory, List<Movie>>> = coroutineScope {
        categories().take(count + 4)
            .map { c -> async { c to runCatching { movies(c.id) }.getOrDefault(emptyList()) } }
            .awaitAll().filter { it.second.isNotEmpty() }.take(count)
    }

    suspend fun series(id: String): Series? {
        val res = content.seriesDetails(session.authQuery() + ("seriesid" to id)) as? JsonObject ?: return null
        val response = res.obj("response") ?: res
        response.obj("account")?.let { acc ->
            if (acc.get("status")?.asString != "200") throw IllegalStateException(acc.str("message") ?: "Not available")
        }
        return response.obj("series")?.let { gson.fromJson(it, Series::class.java) }
    }

    /** ConnectMobile actions that return {status:"ok", data:[...]}. */
    private suspend fun boxData(action: String): JsonArray {
        val res = account.connect(envelope(action) {
            addProperty("email", session.email)
            addProperty("password", session.passwordHash)
        }).asJsonObject
        if (res.str("status")?.equals("ok", true) != true) throw IllegalStateException(res.str("status") ?: "error")
        return res.get("data")?.takeIf { it.isJsonArray }?.asJsonArray ?: JsonArray()
    }

    private fun envelope(action: String, fill: JsonObject.() -> Unit) = JsonObject().apply {
        addProperty("mode", "boxes")
        addProperty("action", action)
        add("postData", JsonObject().apply {
            addProperty("apiToken", BuildConfig.API_TOKEN)
            addProperty("uuid", session.deviceId)
            fill()
        })
    }

    private inline fun <reified T> parse(arr: JsonArray): List<T> =
        gson.fromJson(arr, object : TypeToken<List<T>>() {}.type)
}

private fun JsonObject.str(key: String) = get(key)?.takeIf { it.isJsonPrimitive }?.asString
private fun JsonObject.obj(key: String) = get(key)?.takeIf { it.isJsonObject }?.asJsonObject

/** Response shapes vary by endpoint: find [key] at the top level or up to two levels down. */
private fun JsonElement.findArray(key: String, depth: Int = 0): JsonArray? {
    if (isJsonArray) return asJsonArray
    if (!isJsonObject || depth > 2) return null
    val o = asJsonObject
    o.get(key)?.let { v ->
        if (v.isJsonArray) return v.asJsonArray
        // e.g. "vod_categories": { "vod_category": [ ... ] }
        if (v.isJsonObject) v.asJsonObject.entrySet().firstOrNull { it.value.isJsonArray }?.let { return it.value.asJsonArray }
    }
    for ((_, v) in o.entrySet()) if (v.isJsonObject) v.findArray(key, depth + 1)?.let { return it }
    return null
}
