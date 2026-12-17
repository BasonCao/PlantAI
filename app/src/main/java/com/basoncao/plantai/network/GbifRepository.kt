package com.basoncao.plantai.network

import kotlinx.coroutines.CancellationException
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

sealed interface GbifOutcome<out T> {
    data class Success<T>(val value: T) : GbifOutcome<T>
    data class Failure(val message: String) : GbifOutcome<Nothing>
}

data class SpeciesDetail(
    val species: GbifSpecies,
    val synonyms: List<GbifSpecies>,
    val vernacularNames: List<GbifVernacularName>
)

class GbifRepository(private val service: GbifService = GbifClient.service) {

    suspend fun search(query: String): GbifOutcome<List<GbifSpecies>> = call {
        val response = service.search(query.trim())
        if (!response.isSuccessful) throw HttpException(response.code())
        response.body()?.results.orEmpty()
            .filter { it.displayName.isNotBlank() }
    }

    suspend fun detail(key: Long): GbifOutcome<SpeciesDetail> = call {
        val speciesResponse = service.species(key)
        if (!speciesResponse.isSuccessful) throw HttpException(speciesResponse.code())
        val species = speciesResponse.body() ?: throw HttpException(404)
        val synonyms = runCatching {
            service.synonyms(key).body()?.results.orEmpty()
        }.getOrDefault(emptyList())
        val vernacular = runCatching {
            service.vernacularNames(key).body()?.results.orEmpty()
        }.getOrDefault(emptyList())
        SpeciesDetail(species, synonyms, vernacular)
    }

    suspend fun match(name: String): GbifOutcome<GbifSpecies> = call {
        val response = service.match(name)
        if (!response.isSuccessful) throw HttpException(response.code())
        response.body() ?: throw HttpException(404)
    }

    private class HttpException(val code: Int) : Exception("HTTP $code")

    private suspend fun <T> call(block: suspend () -> T): GbifOutcome<T> = try {
        GbifOutcome.Success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: HttpException) {
        GbifOutcome.Failure(
            when (e.code) {
                429 -> "GBIF đang giới hạn tần suất (HTTP 429). Hãy thử lại sau ít phút."
                404 -> "GBIF không tìm thấy loài này."
                else -> "GBIF trả lỗi HTTP ${e.code}."
            }
        )
    } catch (e: UnknownHostException) {
        GbifOutcome.Failure("Không có kết nối mạng. Bách khoa trực tuyến cần Internet.")
    } catch (e: SocketTimeoutException) {
        GbifOutcome.Failure("Kết nối tới GBIF quá lâu (timeout). Hãy thử lại.")
    } catch (e: IOException) {
        GbifOutcome.Failure("Lỗi mạng khi gọi GBIF: ${e.message ?: "không rõ nguyên nhân"}")
    } catch (e: Exception) {
        GbifOutcome.Failure("Không tra cứu được GBIF: ${e.message ?: e.javaClass.simpleName}")
    }
}
