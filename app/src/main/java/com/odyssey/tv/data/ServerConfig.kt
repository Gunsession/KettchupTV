package com.odyssey.tv.data

import android.content.Context
import com.google.gson.JsonParser
import com.odyssey.tv.BuildConfig
import com.odyssey.tv.update.Updater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/**
 * Where the gateway lives. Read from config.json on every launch, so moving the gateway
 * to a new host needs no new APK: edit config.json and every installed app switches over.
 * Our own server is read first (so the switch still works once the GitHub repo is private);
 * the GitHub copy is a fallback for as long as the repo stays public. The last value is
 * cached for offline starts; the address built into the APK is the final fallback.
 */
object ServerConfig {
    // Our server first; GitHub raw second. A planned move is announced by the current
    // server before it goes away, so a new host reaches every app without a new APK.
    private val CONFIG_URLS = listOf(
        Updater.HOSTED + "config.json",
        "https://raw.githubusercontent.com/${Updater.REPO}/main/config.json",
    )
    private const val PREF = "gateway_root"

    @Volatile var root: String = BuildConfig.GATEWAY_ROOT
        private set

    /** Bumps whenever [root] changes, so screens can reload against the new host. */
    private val _changes = MutableStateFlow(0)
    val changes: StateFlow<Int> = _changes

    fun init(context: Context) {
        prefs(context).getString(PREF, null)?.let(::normalise)?.let { root = it }
    }

    suspend fun refresh(context: Context) = withContext(Dispatchers.IO) {
        if (!BuildConfig.NO_LOGIN) return@withContext
        // Try each source in order; the first that answers with a usable address wins.
        val deviceKey = Session(context).deviceKey
        val fetched = CONFIG_URLS.firstNotNullOfOrNull { base ->
            runCatching {
                val conn = (URL("$base?t=${System.currentTimeMillis() / 60_000}").openConnection() as HttpURLConnection).apply {
                    connectTimeout = 10_000; readTimeout = 10_000; useCaches = false
                    // Our server may gate the file behind an approved device; GitHub must not see the key.
                    if (base.startsWith(Updater.HOSTED)) setRequestProperty("X-Device-Key", deviceKey)
                }
                conn.inputStream.bufferedReader().use { r ->
                    JsonParser.parseString(r.readText()).asJsonObject.get("gatewayBase")?.asString
                }.also { conn.disconnect() }
            }.getOrNull()?.let(::normalise)
        } ?: return@withContext
        if (fetched != root) {
            root = fetched
            prefs(context).edit().putString(PREF, fetched).apply()
            _changes.value++
        }
    }

    /** Rewrites a URL built against the APK's gateway address onto the current one. */
    fun rewrite(url: String): String {
        val built = BuildConfig.GATEWAY_ROOT
        return if (built.isNotEmpty() && root != built && url.startsWith(built)) root + url.removePrefix(built) else url
    }

    // Only http(s) roots are accepted, always ending in "/".
    private fun normalise(s: String): String? =
        s.trim().takeIf { it.startsWith("https://") || it.startsWith("http://") }?.trimEnd('/')?.plus("/")

    private fun prefs(c: Context) = c.getSharedPreferences("odyssey_server", Context.MODE_PRIVATE)
}
