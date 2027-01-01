package com.kettchuptv.tv

import com.kettchuptv.tv.data.ServerConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/** Whether the Odyssey server answers, checked every 30 s (every 10 s while it's down). */
object ServerHealth {
    private val _down = MutableStateFlow(false)
    val down: StateFlow<Boolean> = _down
    private val http = OkHttpClient.Builder().connectTimeout(8, TimeUnit.SECONDS).readTimeout(8, TimeUnit.SECONDS).build()
    private var started = false

    fun start() {
        if (started) return
        started = true
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            delay(3_000)
            var fails = 0
            while (true) {
                val root = ServerConfig.root
                val ok = root.isEmpty() || runCatching { http.newCall(Request.Builder().url(root + "health").build()).execute().use { it.isSuccessful } }.getOrDefault(false)
                fails = if (ok) 0 else fails + 1
                _down.value = fails >= 2   // two misses in a row, so one slow answer doesn't flash the banner
                delay(if (_down.value) 10_000 else 30_000)
            }
        }
    }
}
