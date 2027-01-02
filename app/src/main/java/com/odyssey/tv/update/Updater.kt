package com.odyssey.tv.update

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.google.gson.JsonParser
import com.odyssey.tv.BuildConfig
import com.odyssey.tv.data.ServerConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Self-update from GitHub Releases. Publish a release tagged vX.Y.Z with an asset named
 * [APK_NAME]; installed apps offer it on next launch. Android always asks the user to confirm.
 */
object Updater {
    const val REPO = "Gunsession/Odyssey"
    const val APK_NAME = "Odyssey.apk"
    /** Where the app is hosted: staff install from here and updates come from here. */
    const val HOSTED = "https://odyssey.novocommunications.net/app/"

    /** This install's device key, set at startup. Sent on requests to our own host only
     *  (so /app can sit behind an approved-device gate) — never to GitHub or anywhere else. */
    @Volatile var deviceKey: String = ""

    private fun hostOf(u: String): String? = runCatching { java.net.URI(u).host }.getOrNull()
    /** True only when [u] is on our hosting server or the current gateway host. */
    private fun isOurHost(u: String): Boolean {
        val h = hostOf(u) ?: return false
        return h.equals(hostOf(HOSTED), true) || h.equals(hostOf(ServerConfig.root), true)
    }
    private fun Request.Builder.deviceKeyIfOurs(url: String): Request.Builder =
        if (deviceKey.isNotEmpty() && isOurHost(url)) header("X-Device-Key", deviceKey) else this

    data class Release(val version: String, val apkUrl: String, val notes: String)

    private val http = OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).build()

    /** Set by Settings' "Check for updates"; UpdatePrompt shows it right away. */
    val offer = kotlinx.coroutines.flow.MutableStateFlow<Release?>(null)

    /** The latest release if it is newer than this build, otherwise null. Never throws. */
    suspend fun check(): Release? = checkNow().getOrNull()

    /** Like [check], but a failure (no connection, GitHub down) comes back as a failure. */
    suspend fun checkNow(): Result<Release?> = withContext(Dispatchers.IO) {
        // Our own server first (latest.json next to Odyssey.apk); GitHub only as a fallback.
        runCatching { checkHosted() }.recoverCatching { checkGitHub() }
    }

    private fun checkHosted(): Release? {
        val req = Request.Builder().url(HOSTED + "latest.json").deviceKeyIfOurs(HOSTED + "latest.json").build()
        http.newCall(req).execute().use { res ->
            check(res.isSuccessful) { "HTTP ${res.code}" }
            val o = JsonParser.parseString(res.body!!.string()).asJsonObject
            val version = o.get("version").asString
            if (!isNewer(version, BuildConfig.VERSION_NAME)) return null
            return Release(version, o.get("url")?.asString ?: (HOSTED + APK_NAME), o.get("notes")?.asString.orEmpty())
        }
    }

    private fun checkGitHub(): Release? {
        val req = Request.Builder().url("https://api.github.com/repos/$REPO/releases/latest")
            .header("Accept", "application/vnd.github+json").build()
        http.newCall(req).execute().use { res ->
            check(res.isSuccessful) { "HTTP ${res.code}" }
            val o = JsonParser.parseString(res.body!!.string()).asJsonObject
            val version = o.get("tag_name").asString.removePrefix("v")
            if (!isNewer(version, BuildConfig.VERSION_NAME)) return null
            val asset = o.getAsJsonArray("assets").map { it.asJsonObject }
                .firstOrNull { it.get("name").asString.endsWith(".apk") } ?: return null
            return Release(version, asset.get("browser_download_url").asString, o.get("body")?.takeIf { !it.isJsonNull }?.asString.orEmpty())
        }
    }

    /** How far a download has got. [bytesPerSec] is averaged over the last couple of seconds. */
    data class Progress(val done: Long, val total: Long?, val bytesPerSec: Double) {
        val fraction: Float? get() = total?.let { done.toFloat() / it }
        val secondsLeft: Long? get() = total?.takeIf { bytesPerSec > 0 }?.let { ((it - done) / bytesPerSec).toLong() }
    }

    /** Downloads into the app's private cache, reporting progress, speed and time left. */
    suspend fun download(context: Context, r: Release, onProgress: (Progress) -> Unit): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "updates").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
        val out = File(dir, "odyssey-${r.version}.apk")
        http.newCall(Request.Builder().url(r.apkUrl).deviceKeyIfOurs(r.apkUrl).build()).execute().use { res ->
            check(res.isSuccessful) { "Download failed (${res.code})" }
            val body = res.body!!
            val total = body.contentLength().takeIf { it > 0 }
            body.byteStream().use { input ->
                out.outputStream().use { output ->
                    val buf = ByteArray(64 * 1024)
                    var done = 0L
                    var markAt = System.nanoTime(); var markBytes = 0L; var speed = 0.0; var lastReport = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        output.write(buf, 0, n)
                        done += n
                        // Fraction of bytes received; the 1.x app had this maths wrong.
                        val now = System.nanoTime()
                        val dt = (now - markAt) / 1e9
                        if (dt >= 1.0) {
                            val inst = (done - markBytes) / dt
                            speed = if (speed == 0.0) inst else speed * .6 + inst * .4
                            markAt = now; markBytes = done
                        }
                        if (now - lastReport > 200_000_000L || done == total) { lastReport = now; onProgress(Progress(done, total, speed)) }
                    }
                }
            }
        }
        out
    }

    /** True when Android will let us show the install prompt. */
    fun canInstall(context: Context) =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

    /** Opens the "allow this app to install apps" setting (Android 8+), needed once. */
    fun openInstallPermission(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try { context.startActivity(intent) } catch (_: ActivityNotFoundException) {
                context.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
    }

    fun install(context: Context, apk: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", apk)
        context.startActivity(
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    /** Numeric compare of dotted versions: 2.10.0 > 2.9.1. */
    fun isNewer(candidate: String, current: String): Boolean {
        val a = candidate.split('.', '-').map { it.toIntOrNull() ?: 0 }
        val b = current.split('.', '-').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(a.size, b.size)) {
            val d = a.getOrElse(i) { 0 } - b.getOrElse(i) { 0 }
            if (d != 0) return d > 0
        }
        return false
    }
}
