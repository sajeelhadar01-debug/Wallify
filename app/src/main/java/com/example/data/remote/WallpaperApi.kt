package com.example.data.remote

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class WallhavenSearchResponse(
    @Json(name = "data") val data: List<WallhavenItem> = emptyList(),
    @Json(name = "meta") val meta: WallhavenMeta? = null,
)

@JsonClass(generateAdapter = true)
data class WallhavenMeta(
    @Json(name = "current_page") val currentPage: Int = 1,
    @Json(name = "last_page") val lastPage: Int = 1,
    @Json(name = "total") val total: Int = 0,
)

@JsonClass(generateAdapter = true)
data class WallhavenItem(
    @Json(name = "id") val id: String,
    @Json(name = "url") val url: String = "",
    @Json(name = "short_url") val shortUrl: String = "",
    @Json(name = "views") val views: Long = 0L,
    @Json(name = "favorites") val favorites: Long = 0L,
    @Json(name = "source") val source: String = "",
    @Json(name = "category") val category: String = "general",
    @Json(name = "dimension_x") val dimensionX: Int = 1080,
    @Json(name = "dimension_y") val dimensionY: Int = 1920,
    @Json(name = "resolution") val resolution: String = "1080x1920",
    @Json(name = "colors") val colors: List<String> = emptyList(),
    @Json(name = "path") val path: String,
    @Json(name = "thumbs") val thumbs: WallhavenThumbs,
)

@JsonClass(generateAdapter = true)
data class WallhavenThumbs(
    @Json(name = "large") val large: String,
    @Json(name = "original") val original: String = large,
    @Json(name = "small") val small: String = large,
)

interface WallhavenApi {
    @GET("search")
    suspend fun searchWallpapers(
        @Query("q") query: String? = null,
        @Query("categories") categories: String = "111",
        @Query("purity") purity: String = "100",
        @Query("sorting") sorting: String = "toplist",
        @Query("order") order: String = "desc",
        @Query("page") page: Int = 1,
        @Query("colors") colors: String? = null,
        @Query("seed") seed: String? = null,
    ): WallhavenSearchResponse
}

@JsonClass(generateAdapter = true)
data class PicsumPhoto(
    @Json(name = "id") val id: String,
    @Json(name = "author") val author: String = "Unsplash Creator",
    @Json(name = "width") val width: Int = 1080,
    @Json(name = "height") val height: Int = 1920,
    @Json(name = "url") val url: String = "",
    @Json(name = "download_url") val downloadUrl: String = "",
)

interface PicsumApi {
    @GET("v2/list")
    suspend fun listPhotos(
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 24,
    ): List<PicsumPhoto>
}

object NetworkClient {
    private val okHttpClient: OkHttpClient by lazy {
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        }
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val req = chain.request().newBuilder()
                    .header("User-Agent", "WallifyAndroid/1.0")
                    .build()
                chain.proceed(req)
            }
            .addInterceptor(logging)
            .build()
    }

    val wallhavenApi: WallhavenApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://wallhaven.cc/api/v1/")
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create())
            .build()
            .create(WallhavenApi::class.java)
    }

    val picsumApi: PicsumApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://picsum.photos/")
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create())
            .build()
            .create(PicsumApi::class.java)
    }

    val rawOkHttpClient: OkHttpClient get() = okHttpClient
}
