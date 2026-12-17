package com.basoncao.plantai.network

import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

@Serializable
data class GbifSpecies(
    val key: Long? = null,
    val usageKey: Long? = null,
    val scientificName: String = "",
    val canonicalName: String = "",
    val rank: String = "",
    val taxonomicStatus: String = "",
    val synonym: Boolean = false,
    val acceptedKey: Long? = null,
    val kingdom: String = "",
    val phylum: String = "",
    val `class`: String = "",
    val order: String = "",
    val family: String = "",
    val genus: String = "",
    val species: String = "",
    val authorship: String = "",
    val vernacularNames: List<GbifVernacularName> = emptyList()
) {
    val id: Long? get() = key ?: usageKey
    val displayName: String
        get() = canonicalName.ifBlank { scientificName }
}

@Serializable
data class GbifVernacularName(
    val vernacularName: String = "",
    val language: String = ""
)

@Serializable
data class GbifVernacularResponse(
    val count: Int = 0,
    val results: List<GbifVernacularName> = emptyList()
)

@Serializable
data class GbifSearchResponse(
    val count: Int = 0,
    val results: List<GbifSpecies> = emptyList()
)

interface GbifService {
    @GET("species/search")
    suspend fun search(
        @Query("q") query: String,
        @Query("rank") rank: String = "SPECIES",
        @Query("status") status: String = "ACCEPTED",
        // Pin the GBIF Backbone checklist so keys are stable and
        // results are not duplicated across checklists.
        @Query("datasetKey") datasetKey: String =
            "d7dddbf4-2cf0-4f39-9b2a-bb099caae36c",
        @Query("limit") limit: Int = 20
    ): Response<GbifSearchResponse>

    @GET("species/match")
    suspend fun match(@Query("name") name: String): Response<GbifSpecies>

    @GET("species/{key}")
    suspend fun species(@Path("key") key: Long): Response<GbifSpecies>

    @GET("species/{key}/synonyms")
    suspend fun synonyms(
        @Path("key") key: Long,
        @Query("limit") limit: Int = 50
    ): Response<GbifSearchResponse>

    @GET("species/{key}/vernacularNames")
    suspend fun vernacularNames(
        @Path("key") key: Long,
        @Query("limit") limit: Int = 50
    ): Response<GbifVernacularResponse>
}

object GbifClient {
    const val BASE_URL = "https://api.gbif.org/v1/"

    val service: GbifService by lazy {
        val json = Json { ignoreUnknownKeys = true }
        val client = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                chain.proceed(
                    chain.request().newBuilder()
                        .header("User-Agent", "PlantAI/1.0 (https://github.com/BasonCao/PlantAI)")
                        .build()
                )
            }
            .build()
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(GbifService::class.java)
    }
}
