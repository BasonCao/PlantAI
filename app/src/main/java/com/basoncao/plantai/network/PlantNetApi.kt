package com.basoncao.plantai.network

import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.RequestBody
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Query
import retrofit2.http.Url
import java.util.concurrent.TimeUnit

@Serializable
data class PlantNetTaxon(
    val scientificNameWithoutAuthor: String = "",
    val scientificNameAuthorship: String = "",
    val scientificName: String = ""
)

@Serializable
data class PlantNetSpecies(
    val scientificNameWithoutAuthor: String = "",
    val scientificNameAuthorship: String = "",
    val genus: PlantNetTaxon = PlantNetTaxon(),
    val family: PlantNetTaxon = PlantNetTaxon(),
    val commonNames: List<String> = emptyList(),
    val scientificName: String = ""
)

@Serializable
data class PlantNetGbif(val id: String? = null)

@Serializable
data class PlantNetResult(
    val score: Double = 0.0,
    val species: PlantNetSpecies = PlantNetSpecies(),
    val gbif: PlantNetGbif? = null
)

@Serializable
data class PlantNetResponse(
    val results: List<PlantNetResult> = emptyList(),
    val bestMatch: String? = null,
    val version: String? = null,
    @SerialName("remainingIdentificationRequests")
    val remainingIdentificationRequests: Int? = null
)

interface PlantNetService {
    @Multipart
    @POST("v2/identify/all")
    suspend fun identify(
        @Query("api-key") apiKey: String,
        @Query("lang") lang: String,
        @Query("include-related-images") includeRelatedImages: Boolean,
        @Query("nb-results") nbResults: Int,
        @Part images: List<@JvmSuppressWildcards MultipartBody.Part>,
        @Part("organs") organs: List<@JvmSuppressWildcards RequestBody>
    ): Response<PlantNetResponse>

    /** Cloudflare Worker proxy holding the default key server-side. */
    @Multipart
    @POST
    suspend fun identifyViaProxy(
        @Url url: String,
        @Part images: List<@JvmSuppressWildcards MultipartBody.Part>,
        @Part("organs") organs: List<@JvmSuppressWildcards RequestBody>
    ): Response<PlantNetResponse>
}

object PlantNetClient {
    const val BASE_URL = "https://my-api.plantnet.org/"

    val service: PlantNetService by lazy {
        val json = Json { ignoreUnknownKeys = true }
        val client = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            // No logging interceptor: the API key travels in the query string.
            .build()
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(PlantNetService::class.java)
    }
}
