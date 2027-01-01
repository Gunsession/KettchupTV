package com.kettchuptv.tv.data

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** A title saved to My List. */
data class SavedTitle(
    val id: String,
    val title: String,
    val image: String? = null,
    val isSeries: Boolean = false,
    val savedAt: Long = System.currentTimeMillis(),
)

/** Progress through one movie or episode. */
data class WatchEntry(
    /** "movie:<id>" or "episode:<id>". */
    val key: String,
    /** Movie id, or the series id for an episode: what Continue Watching opens. */
    val titleId: String,
    val isSeries: Boolean,
    val title: String,
    val subtitle: String? = null,
    val image: String? = null,
    val episodeId: String? = null,
    val position: Long = 0,
    val duration: Long = 0,
    val updatedAt: Long = System.currentTimeMillis(),
) {
    val fraction: Float get() = if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
}

/**
 * Continue Watching and My List, kept on this device only. Every staff phone shares
 * one Kettchup account, so Nova's own history would mix everyone's viewing together.
 */
object Library {
    private const val MIN_RESUME_MS = 30_000L
    private const val MAX_WATCHING = 30
    private val gson = Gson()
    private lateinit var prefs: SharedPreferences

    private val _myList = MutableStateFlow<List<SavedTitle>>(emptyList())
    val myList: StateFlow<List<SavedTitle>> = _myList

    private val _watching = MutableStateFlow<List<WatchEntry>>(emptyList())
    /** In-progress items, most recently watched first. */
    val watching: StateFlow<List<WatchEntry>> = _watching

    fun init(context: Context) {
        prefs = context.getSharedPreferences("kettchup_library", Context.MODE_PRIVATE)
        _myList.value = load("my_list")
        _watching.value = load("watching")
    }

    // --- My List -------------------------------------------------------------

    /** Cover art this device has shown, for the loading screen. */
    private val posterSet = LinkedHashSet<String>()
    fun posters(): List<String> {
        if (posterSet.isEmpty() && ::prefs.isInitialized) posterSet += prefs.getStringSet("posters", emptySet()).orEmpty()
        return posterSet.toList() + _watching.value.mapNotNull { it.image } + _myList.value.mapNotNull { it.image }
    }
    fun notePoster(url: String?) {
        if (url.isNullOrBlank() || !::prefs.isInitialized || !posterSet.add(url)) return
        if (posterSet.size > 60) posterSet.remove(posterSet.first())
        if (posterSet.size % 10 == 0) prefs.edit().putStringSet("posters", posterSet.toSet()).apply()
    }

    fun inList(id: String) = _myList.value.any { it.id == id }

    fun toggle(t: SavedTitle) {
        _myList.value = if (inList(t.id)) _myList.value.filterNot { it.id == t.id } else listOf(t) + _myList.value
        save("my_list", _myList.value)
    }

    // --- Continue Watching ---------------------------------------------------

    /** Records what is about to play, so it can show in Continue Watching. */
    fun started(entry: WatchEntry) {
        val old = _watching.value.firstOrNull { it.key == entry.key }
        val e = entry.copy(position = old?.position ?: 0, duration = old?.duration ?: 0, updatedAt = System.currentTimeMillis())
        // One row per series: a new episode replaces the previous one.
        _watching.value = (listOf(e) + _watching.value.filterNot { it.key == e.key || (e.isSeries && it.isSeries && it.titleId == e.titleId) })
            .take(MAX_WATCHING)
        save("watching", _watching.value)
    }

    fun progress(key: String, position: Long, duration: Long) {
        if (key.isBlank() || duration <= 0) return
        val current = _watching.value.firstOrNull { it.key == key } ?: return
        // Close to the end counts as finished and leaves the row.
        val finished = position >= duration * 0.95 || duration - position < 120_000L
        _watching.value = if (finished) _watching.value.filterNot { it.key == key }
        else listOf(current.copy(position = position, duration = duration, updatedAt = System.currentTimeMillis())) +
            _watching.value.filterNot { it.key == key }
        save("watching", _watching.value)
    }

    /** Where to start [key] from, or 0 to start at the beginning. */
    fun resumeAt(key: String): Long =
        _watching.value.firstOrNull { it.key == key }?.position?.takeIf { it >= MIN_RESUME_MS } ?: 0L

    fun entry(key: String): WatchEntry? = _watching.value.firstOrNull { it.key == key }

    /** The episode of [seriesId] most recently in progress. */
    fun seriesEntry(seriesId: String): WatchEntry? = _watching.value.firstOrNull { it.isSeries && it.titleId == seriesId }

    fun forget(key: String) {
        _watching.value = _watching.value.filterNot { it.key == key }
        save("watching", _watching.value)
    }

    private inline fun <reified T> load(name: String): List<T> =
        runCatching { gson.fromJson<List<T>>(prefs.getString(name, null) ?: return emptyList(), object : TypeToken<List<T>>() {}.type) }
            .getOrNull().orEmpty()

    private fun save(name: String, value: Any) = prefs.edit().putString(name, gson.toJson(value)).apply()

    fun movieKey(id: String) = "movie:$id"
    fun episodeKey(id: String) = "episode:$id"
}

/** 1:05:09 or 12:34. */
fun clockOf(ms: Long): String {
    val s = ms / 1000
    val h = s / 3600; val m = (s % 3600) / 60; val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}
