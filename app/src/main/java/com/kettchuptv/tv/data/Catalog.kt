package com.kettchuptv.tv.data

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.kettchuptv.tv.data.model.Movie
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.text.Normalizer
import java.util.concurrent.atomic.AtomicInteger

/**
 * Every title across all VOD categories, for search. Nova has no search endpoint, so
 * the catalogue is fetched once (8 categories at a time) and kept on disk for 6 hours.
 */
class Catalog(private val repo: Repository, private val file: File) {
    private data class Snapshot(val savedAt: Long = 0, val titles: List<Movie> = emptyList())

    private val gson = Gson()
    private val lock = Mutex()
    @Volatile private var cached: List<Movie>? = null
    // Normalised titles, built once per catalogue so typing stays fast over ~10k titles.
    @Volatile private var index: Pair<List<Movie>, List<String>>? = null

    suspend fun all(onProgress: (Float) -> Unit = {}): List<Movie> = lock.withLock {
        cached?.let { return it }
        readDisk()?.let { cached = it; return it }
        val categories = repo.categories()
        val gate = Semaphore(8)
        val done = AtomicInteger()
        val titles = coroutineScope {
            categories.map { c ->
                async {
                    gate.withPermit { runCatching { repo.movies(c.id) }.getOrDefault(emptyList()) }
                        .also { onProgress(done.incrementAndGet().toFloat() / categories.size) }
                }
            }.awaitAll()
        }.flatten().filter { it.id.isNotBlank() && it.title.isNotBlank() }.distinctBy { it.id }
        if (titles.isNotEmpty()) { cached = titles; writeDisk(titles) }
        titles
    }

    /** Drops the cached catalogue so the next load fetches fresh titles. */
    suspend fun forget() = lock.withLock { cached = null; index = null; withContext(Dispatchers.IO) { file.delete() } }

    /** Titles matching every word of [query]; exact and prefix matches first. */
    fun search(titles: List<Movie>, query: String): List<Movie> {
        val q = norm(query)
        if (q.isBlank()) return emptyList()
        val words = q.split(' ')
        val names = index?.takeIf { it.first === titles }?.second
            ?: titles.map { norm(it.title) }.also { index = titles to it }
        return titles.asSequence()
            .mapIndexed { i, m -> m to names[i] }
            .filter { (_, t) -> words.all { w -> t.contains(w) } }
            .sortedWith(compareBy<Pair<Movie, String>>({ (_, t) ->
                when {
                    t == q -> 0
                    t.startsWith(q) -> 1
                    t.split(' ').any { it.startsWith(words.first()) } -> 2
                    else -> 3
                }
            }, { it.second }))
            .map { it.first }
            .take(120)
            .toList()
    }

    private suspend fun readDisk(): List<Movie>? = withContext(Dispatchers.IO) {
        runCatching {
            val s = gson.fromJson(file.readText(), Snapshot::class.java)
            s.titles.takeIf { it.isNotEmpty() && System.currentTimeMillis() - s.savedAt < 6 * 3_600_000L }
        }.getOrNull()
    }

    private suspend fun writeDisk(titles: List<Movie>) = withContext(Dispatchers.IO) {
        runCatching { file.writeText(gson.toJson(Snapshot(System.currentTimeMillis(), titles))) }
    }

    private fun norm(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
        .lowercase()
        .replace(Regex("[^a-z0-9]+"), " ")
        .trim()

    companion object {
        // Nova's tags mix TMDB movie and TV genres; fold them into one list.
        private val alias = mapOf(
            "action & adventure" to listOf("Action", "Adventure"),
            "sci-fi & fantasy" to listOf("Sci-Fi", "Fantasy"),
            "science fiction" to listOf("Sci-Fi"),
            "war & politics" to listOf("War"),
            "musical" to listOf("Music"),
            "kids" to listOf("Family"),
        )
        private val dropped = setOf("news", "talk", "soap")

        fun genresOf(m: Movie): Set<String> = m.genre.orEmpty().split(',', '/', '|')
            .map { it.trim() }.filter { it.isNotEmpty() && it.lowercase() !in dropped }
            .flatMap { alias[it.lowercase()] ?: listOf(it.split(' ').joinToString(" ") { w -> w.replaceFirstChar(Char::uppercase) }) }
            .toSet()

        /** Family-friendly by its genre tags: what a kids-mode device can see. */
        fun kidsOk(m: com.kettchuptv.tv.data.model.Movie): Boolean = genresOf(m).any { it == "Family" || it == "Animation" }

        fun isSeries(m: Movie) = m.isSeries.equals("true", true) || m.isSeries == "1"
    }
}
