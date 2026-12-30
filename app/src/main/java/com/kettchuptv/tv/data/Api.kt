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
        fun create(baseUrl: String): NovaApi = Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(
                OkHttpClient.Builder()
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
