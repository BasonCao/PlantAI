package com.basoncao.plantai.network

import kotlinx.coroutines.CancellationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

data class PlantCandidate(
    val scientificName: String,
    val commonName: String?,
    val family: String?,
    val genus: String?,
    val score: Double,
    val gbifId: String?
)

sealed interface IdentifyOutcome {
    data class Success(
        val candidates: List<PlantCandidate>,
        val remainingRequests: Int?,
        val candidatesJson: String
    ) : IdentifyOutcome

    data class Failure(val kind: Kind, val message: String) : IdentifyOutcome

    enum class Kind {
        NO_KEY, OFFLINE, TIMEOUT, RATE_LIMITED, INVALID_KEY, NOT_PLANT, BAD_REQUEST, SERVER, UNKNOWN
    }
}

class PlantNetRepository(
    private val service: PlantNetService = PlantNetClient.service
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun identify(
        apiKey: String?,
        proxyUrl: String?,
        imageFile: File,
        organ: String
    ): IdentifyOutcome {
        val useProxy = apiKey.isNullOrBlank()
        if (useProxy && proxyUrl.isNullOrBlank()) {
            return IdentifyOutcome.Failure(
                IdentifyOutcome.Kind.NO_KEY,
                "Máy chủ nhận diện mặc định chưa sẵn sàng, hãy nhập key riêng trong Settings để nhận diện trực tuyến."
            )
        }
        return try {
            val imagePart = MultipartBody.Part.createFormData(
                "images", imageFile.name,
                imageFile.asRequestBody("image/jpeg".toMediaType())
            )
            val organPart = organ.toRequestBody("text/plain".toMediaType())
            val response = if (useProxy) {
                service.identifyViaProxy(
                    url = proxyUrl!!.trim(),
                    images = listOf(imagePart),
                    organs = listOf(organPart)
                )
            } else {
                service.identify(
                    apiKey = apiKey!!,
                    lang = "en",
                    includeRelatedImages = false,
                    nbResults = 5,
                    images = listOf(imagePart),
                    organs = listOf(organPart)
                )
            }
            when {
                response.isSuccessful -> {
                    val body = response.body()
                    val candidates = body?.results.orEmpty().map { result ->
                        PlantCandidate(
                            scientificName = result.species.scientificNameWithoutAuthor
                                .ifBlank { result.species.scientificName },
                            commonName = result.species.commonNames.firstOrNull(),
                            family = result.species.family.scientificNameWithoutAuthor
                                .ifBlank { null },
                            genus = result.species.genus.scientificNameWithoutAuthor
                                .ifBlank { null },
                            score = result.score,
                            gbifId = result.gbif?.id
                        )
                    }
                    if (candidates.isEmpty()) {
                        IdentifyOutcome.Failure(
                            IdentifyOutcome.Kind.NOT_PLANT,
                            "Pl@ntNet không tìm thấy loài cây phù hợp. Hãy chụp rõ hơn một bộ phận của cây."
                        )
                    } else {
                        IdentifyOutcome.Success(
                            candidates = candidates,
                            remainingRequests = body?.remainingIdentificationRequests,
                            candidatesJson = json.encodeToString(body?.results.orEmpty())
                        )
                    }
                }
                response.code() == 429 -> IdentifyOutcome.Failure(
                    IdentifyOutcome.Kind.RATE_LIMITED,
                    "Đã hết lượt nhận diện Pl@ntNet hôm nay (HTTP 429). Hãy thử lại sau 00:00 UTC."
                )
                response.code() == 401 || response.code() == 403 -> IdentifyOutcome.Failure(
                    IdentifyOutcome.Kind.INVALID_KEY,
                    "API key Pl@ntNet không hợp lệ hoặc bị giới hạn (HTTP ${response.code()}). Kiểm tra lại key trong Settings."
                )
                response.code() == 404 -> IdentifyOutcome.Failure(
                    IdentifyOutcome.Kind.NOT_PLANT,
                    "Ảnh không được nhận diện là cây. Hãy chụp gần và rõ lá, hoa hoặc quả."
                )
                response.code() == 400 -> IdentifyOutcome.Failure(
                    IdentifyOutcome.Kind.BAD_REQUEST,
                    "Ảnh hoặc yêu cầu không hợp lệ (HTTP 400). Hãy thử ảnh JPEG/PNG rõ nét khác."
                )
                else -> IdentifyOutcome.Failure(
                    IdentifyOutcome.Kind.SERVER,
                    "Máy chủ Pl@ntNet trả lỗi HTTP ${response.code()}. Hãy thử lại sau."
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: UnknownHostException) {
            IdentifyOutcome.Failure(
                IdentifyOutcome.Kind.OFFLINE,
                "Không có kết nối mạng. Nhận diện trực tuyến cần Internet."
            )
        } catch (e: SocketTimeoutException) {
            IdentifyOutcome.Failure(
                IdentifyOutcome.Kind.TIMEOUT,
                "Kết nối tới Pl@ntNet quá lâu (timeout). Kiểm tra mạng rồi thử lại."
            )
        } catch (e: IOException) {
            IdentifyOutcome.Failure(
                IdentifyOutcome.Kind.OFFLINE,
                "Lỗi mạng khi gọi Pl@ntNet: ${e.message ?: "không rõ nguyên nhân"}"
            )
        } catch (e: Exception) {
            IdentifyOutcome.Failure(
                IdentifyOutcome.Kind.UNKNOWN,
                "Không nhận diện được: ${e.message ?: e.javaClass.simpleName}"
            )
        }
    }
}
