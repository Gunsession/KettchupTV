package com.kettchuptv.tv.offline

import android.content.Context
import android.content.SharedPreferences
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadHelper
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadService
import com.google.gson.Gson
import com.kettchuptv.tv.data.ServerConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** What a download is, kept inside the download itself. */
data class DownloadMeta(
    val key: String, val titleId: String, val isSeries: Boolean, val title: String,
    val sub: String? = null, val image: String? = null, val downloadedAt: Long = System.currentTimeMillis(),
)

data class OfflineItem(val meta: DownloadMeta, val state: Int, val percent: Float, val bytes: Long) {
    val done get() = state == Download.STATE_COMPLETED
    val active get() = state == Download.STATE_QUEUED || state == Download.STATE_DOWNLOADING || state == Download.STATE_RESTARTING
    val failed get() = state == Download.STATE_FAILED
    val expiresAt get() = meta.downloadedAt + Downloads.VALID_MS
}

/**
 * Offline viewing, on loan. Downloads live in the app's private storage (encrypted by Android) as
 * cache chunks only this app can read (no file another app or a PC can open or share).
 * Each one lasts [VALID_MS]; the device must reach the server every [CHECKIN_MS] to keep
 * playing them, and a device whose access is removed loses all of them at its next check-in.
 */
@UnstableApi
object Downloads {
    const val VALID_MS = 7L * 24 * 3600_000
    const val CHECKIN_MS = 3L * 24 * 3600_000
    const val MAX = 15

    lateinit var manager: DownloadManager; private set
    private lateinit var cache: SimpleCache
    private lateinit var prefs: SharedPreferences
    private var headers: Map<String, String> = emptyMap()
    private val http = DefaultHttpDataSource.Factory()
    private val gson = Gson()
    private val _items = MutableStateFlow<List<OfflineItem>>(emptyList())
    val items: StateFlow<List<OfflineItem>> = _items
    private val _locked = MutableStateFlow(false)
    /** True when this device hasn't reached the server for too long: downloads won't play until it does. */
    val locked: StateFlow<Boolean> = _locked

    fun init(context: Context, h: Map<String, String>) {
        headers = h
        prefs = context.getSharedPreferences("odyssey_offline", Context.MODE_PRIVATE)
        val db = StandaloneDatabaseProvider(context)
        cache = SimpleCache(File(context.filesDir, "offline"), NoOpCacheEvictor(), db)
        manager = DownloadManager(context, db, cache, http, Executors.newFixedThreadPool(2)).apply {
            maxParallelDownloads = 2
            addListener(object : DownloadManager.Listener {
                override fun onDownloadChanged(m: DownloadManager, d: Download, e: Exception?) = refresh()
                override fun onDownloadRemoved(m: DownloadManager, d: Download) = refresh()
                override fun onInitialized(m: DownloadManager) = refresh()
            })
        }
        if (!prefs.contains("lastCheck")) prefs.edit().putLong("lastCheck", System.currentTimeMillis()).apply()
        refresh()
    }

    /** Re-reads every download (and its progress). Cheap; call every second while something is downloading. */
    fun refresh() {
        if (!::manager.isInitialized) return
        val out = mutableListOf<OfflineItem>()
        runCatching {
            manager.downloadIndex.getDownloads().use { c ->
                while (c.moveToNext()) {
                    val d = c.download
                    val meta = runCatching { gson.fromJson(String(d.request.data), DownloadMeta::class.java) }.getOrNull() ?: continue
                    out += OfflineItem(meta, d.state, d.percentDownloaded.coerceAtLeast(0f), d.bytesDownloaded)
                }
            }
        }
        _items.value = out.sortedByDescending { it.meta.downloadedAt }
        _locked.value = System.currentTimeMillis() - prefs.getLong("lastCheck", 0) > CHECKIN_MS
    }

    fun item(key: String) = _items.value.firstOrNull { it.meta.key == key }

    /** Downloaded, in date and checked in: play from the device. */
    fun playable(key: String) = item(key)?.let { it.done && System.currentTimeMillis() < it.expiresAt && !_locked.value } == true

    /** Reads only what's on the device: nothing is fetched or written while playing a download. */
    fun sourceFactory(): CacheDataSource.Factory = CacheDataSource.Factory().setCache(cache).setCacheWriteDataSinkFactory(null)

    fun mediaItem(key: String): MediaItem? = manager.downloadIndex.getDownload(key)?.request?.toMediaItem()

    /** Works out the best quality and queues the download. Throws with a readable message on failure. */
    suspend fun start(context: Context, meta: DownloadMeta, url: String) {
        if (_items.value.count { !it.failed } >= MAX) throw IOException("You can keep up to $MAX downloads. Remove one first.")
        if (_locked.value) throw IOException("Connect to the internet first so Odyssey can check this device.")
        val item = MediaItem.Builder().setUri(url).setMimeType(MimeTypes.APPLICATION_M3U8).build()
        val helper = withContext(Dispatchers.Main) { DownloadHelper.forMediaItem(context, item, DefaultRenderersFactory(context), http) }
        try {
            suspendCancellableCoroutine { cont ->
                helper.prepare(object : DownloadHelper.Callback {
                    override fun onPrepared(h: DownloadHelper) { cont.resume(Unit) }
                    override fun onPrepareError(h: DownloadHelper, e: IOException) { cont.resumeWithException(IOException("Couldn't start this download.", e)) }
                })
            }
            // DownloadHelper's default picks the best video the device can play, plus audio and subtitles.
            val req = helper.getDownloadRequest(meta.key, gson.toJson(meta.copy(downloadedAt = System.currentTimeMillis())).toByteArray())
            DownloadService.sendAddDownload(context, OdysseyDownloadService::class.java, req, false)
        } finally { helper.release() }
    }

    fun remove(context: Context, key: String) = DownloadService.sendRemoveDownload(context, OdysseyDownloadService::class.java, key, false)

    private fun removeAll(context: Context) = DownloadService.sendRemoveAllDownloads(context, OdysseyDownloadService::class.java, false)

    /**
     * Run at start and now and then: drops expired downloads, and asks the server whether this
     * device is still allowed. Allowed → downloads stay playable for another [CHECKIN_MS];
     * refused → every download is deleted.
     */
    suspend fun checkIn(context: Context) = withContext(Dispatchers.IO) {
        if (!::manager.isInitialized) return@withContext
        val now = System.currentTimeMillis()
        _items.value.filter { now >= it.expiresAt }.forEach { remove(context, it.meta.key) }
        val root = ServerConfig.root.ifEmpty { return@withContext }
        val code = runCatching {
            val b = Request.Builder().url(root + "social/presence"); headers.forEach { (k, v) -> b.header(k, v) }
            OkHttpClient.Builder().connectTimeout(10, TimeUnit.SECONDS).readTimeout(10, TimeUnit.SECONDS).build()
                .newCall(b.build()).execute().use { it.code }
        }.getOrNull()
        when (code) {
            200 -> prefs.edit().putLong("lastCheck", now).apply()
            401, 403 -> removeAll(context)
        }
        withContext(Dispatchers.Main) { refresh() }
    }
}
