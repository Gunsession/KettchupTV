package com.kettchuptv.tv.data

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.QueryMap
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Set when the gateway says this device is not approved yet (HTTP 403
 * device_not_approved); cleared by the next successful call.
 */
object DeviceGate {
    private val _blocked = MutableStateFlow(false)
    val blocked: StateFlow<Boolean> = _blocked
    internal fun set(v: Boolean) { if (_blocked.value != v) _blocked.value = v }
}

/** Nova UI API, as used by the original 1.x app. */
interface NovaApi {
    @POST("ConnectMobile") suspend fun connect(@Body body: JsonObject): JsonElement
    @GET("Channels") suspend fun channels(@QueryMap q: Map<String, String>): JsonElement
    @GET("Epg") suspend fun epg(@QueryMap q: Map<String, String>): JsonElement
    @GET("Video/Categories") suspend fun categories(@QueryMap q: Map<String, String>): JsonElement
    @GET("Video/Movies") suspend fun movies(@QueryMap q: Map<String, String>): JsonElement
    @GET("Video/MovieDetails") suspend fun movieDetails(@QueryMap q: Map<String, String>): JsonElement
    @GET("Video/SeriesDetails") suspend fun seriesDetails(@QueryMap q: Map<String, String>): JsonElement
    @GET("Video/Watching") suspend fun watching(@QueryMap q: Map<String, String>): JsonElement

    companion object {
        // 15 s, not the 10 000 s the 1.x app used by mistake.
        fun create(baseUrl: String, headers: Map<String, String> = emptyMap()): NovaApi = Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(
                OkHttpClient.Builder()
                    .addInterceptor { chain ->
                        val original = chain.request()
                        val req = original.newBuilder()
                            .url(ServerConfig.rewrite(original.url.toString()))
                            .apply { headers.forEach { (k, v) -> header(k, v) } }
                            .build()
                        val res = chain.proceed(req)
                        when {
                            res.code == 403 && res.peekBody(4096).string().contains("device_not_approved") -> DeviceGate.set(true)
                            res.isSuccessful -> DeviceGate.set(false)
                        }
                        res
                    }
                    .connectTimeout(15, TimeUnit.SECONDS)
                    .readTimeout(15, TimeUnit.SECONDS)
                    .writeTimeout(15, TimeUnit.SECONDS)
                    .build()
            )
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(NovaApi::class.java)
    }
}
