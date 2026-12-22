package com.basoncao.plantai.ai

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/** Pure SHA-256 helper, unit-tested without Android. */
object Sha256 {
    fun hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it) }

    fun hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun matches(file: File, expectedHex: String): Boolean =
        expectedHex.isNotBlank() && hex(file).equals(expectedHex.trim(), ignoreCase = true)
}

@Serializable
data class ModelManifestEntry(
    val id: String,
    val name: String = "",
    val version: String = "",
    /** e.g. "disease-triage" or "identification". */
    val task: String = "",
    val url: String = "",
    val sha256: String = "",
    val sizeBytes: Long = 0,
    val license: String = "",
    val licenseUrl: String = "",
    val minAppVersion: String = "",
    val labels: List<String> = emptyList()
)

@Serializable
data class ModelManifest(val models: List<ModelManifestEntry> = emptyList())

/**
 * Default open model, verified 2026-12-17: AgriVision MobileNetV2 INT8
 * (peachbotAI/agrivision-mobilenetv2-edge-tpu on Hugging Face), Apache-2.0,
 * trained on PlantVillage (CC0-1.0). Binary screening only: healthy vs
 * problem — it does NOT name a specific disease. Downloaded from the
 * original source; SHA-256 pinned below and checked after download.
 */
object DefaultModels {
    val diseaseScreening = ModelManifestEntry(
        id = "agrivision-plant-health",
        name = "Sàng lọc sức khỏe lá (AgriVision MobileNetV2)",
        version = "1.0",
        task = "disease-triage",
        url = "https://huggingface.co/peachbotAI/agrivision-mobilenetv2-edge-tpu/resolve/main/plant_health_int8.tflite",
        sha256 = "ad0122076ef8a3244e3cbb55e72812f839dae3ddaff7eb46f72262e3644fd1bb",
        sizeBytes = 627400,
        license = "Apache-2.0 (dữ liệu PlantVillage CC0-1.0)",
        licenseUrl = "https://huggingface.co/peachbotAI/agrivision-mobilenetv2-edge-tpu",
        labels = listOf("healthy", "problem")
    )
}

data class InstalledModel(
    val entry: ModelManifestEntry,
    val file: File,
    val sizeBytes: Long
)

sealed interface ModelOutcome<out T> {
    data class Success<T>(val value: T) : ModelOutcome<T>
    data class Failure(val message: String) : ModelOutcome<Nothing>
}

/**
 * Downloads optional LiteRT models on demand from a user-configured
 * manifest. No model weights are bundled in the APK, and a download is
 * only kept after its SHA-256 matches the manifest.
 */
class ModelManager(context: Context) {
    private val appContext = context.applicationContext
    private val json = Json { ignoreUnknownKeys = true }
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build()

    private val modelsDir: File
        get() = File(appContext.filesDir, "models").apply { mkdirs() }

    fun installedModels(): List<InstalledModel> =
        modelsDir.listFiles { file -> file.name.endsWith(".json") }
            .orEmpty()
            .mapNotNull { sidecar ->
                runCatching {
                    val entry = json.decodeFromString<ModelManifestEntry>(sidecar.readText())
                    val modelFile = File(modelsDir, modelFileName(entry))
                    if (modelFile.exists()) {
                        InstalledModel(entry, modelFile, modelFile.length())
                    } else null
                }.getOrNull()
            }
            .sortedBy { it.entry.id }

    fun installedForTask(task: String): InstalledModel? =
        installedModels().firstOrNull { it.entry.task == task }

    fun totalSizeBytes(): Long = installedModels().sumOf { it.sizeBytes }

    suspend fun fetchManifest(url: String): ModelOutcome<List<ModelManifestEntry>> =
        withContext(Dispatchers.IO) {
            if (url.isBlank()) {
                return@withContext ModelOutcome.Failure(
                    "Chưa cấu hình địa chỉ tệp manifest mô hình. Hãy nhập địa chỉ trong Cài đặt."
                )
            }
            runCatching {
                val request = Request.Builder().url(url.trim()).build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        return@withContext ModelOutcome.Failure(
                            "Tải tệp manifest thất bại: HTTP ${response.code}."
                        )
                    }
                    val body = response.body?.string()
                        ?: return@withContext ModelOutcome.Failure("Manifest rỗng.")
                    val manifest = json.decodeFromString<ModelManifest>(body)
                    ModelOutcome.Success(manifest.models)
                }
            }.getOrElse { error ->
                ModelOutcome.Failure(
                    "Không tải được tệp manifest: ${error.message ?: error.javaClass.simpleName}"
                )
            }
        }

    suspend fun download(
        entry: ModelManifestEntry,
        onProgress: (downloaded: Long, total: Long) -> Unit = { _, _ -> }
    ): ModelOutcome<InstalledModel> = withContext(Dispatchers.IO) {
        if (entry.url.isBlank() || entry.sha256.isBlank()) {
            return@withContext ModelOutcome.Failure(
                "Tệp manifest thiếu địa chỉ hoặc SHA-256 cho mô hình ${entry.id}; không tải mô hình không kiểm chứng được."
            )
        }
        runCatching {
            val request = Request.Builder().url(entry.url).build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext ModelOutcome.Failure(
                        "Tải mô hình thất bại: HTTP ${response.code}."
                    )
                }
                val body = response.body
                    ?: return@withContext ModelOutcome.Failure("Máy chủ không trả dữ liệu mô hình.")
                val total = body.contentLength().takeIf { it > 0 } ?: entry.sizeBytes
                val temp = File(modelsDir, modelFileName(entry) + ".part")
                var downloaded = 0L
                body.byteStream().use { input ->
                    temp.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            onProgress(downloaded, total)
                        }
                    }
                }
                if (!Sha256.matches(temp, entry.sha256)) {
                    temp.delete()
                    return@withContext ModelOutcome.Failure(
                        "SHA-256 của mô hình tải về không khớp tệp manifest. Đã xóa tệp và không cài mô hình."
                    )
                }
                val dest = File(modelsDir, modelFileName(entry))
                if (dest.exists()) dest.delete()
                if (!temp.renameTo(dest)) {
                    temp.copyTo(dest, overwrite = true)
                    temp.delete()
                }
                File(modelsDir, sidecarName(entry))
                    .writeText(json.encodeToString(entry))
                ModelOutcome.Success(InstalledModel(entry, dest, dest.length()))
            }
        }.getOrElse { error ->
            ModelOutcome.Failure(
                "Không tải được mô hình: ${error.message ?: error.javaClass.simpleName}"
            )
        }
    }

    fun delete(model: InstalledModel) {
        model.file.delete()
        File(modelsDir, sidecarName(model.entry)).delete()
    }

    private fun modelFileName(entry: ModelManifestEntry): String =
        "${entry.id}-${entry.version}.tflite".replace(Regex("[^A-Za-z0-9._-]"), "_")

    private fun sidecarName(entry: ModelManifestEntry): String =
        "${entry.id}-${entry.version}.json".replace(Regex("[^A-Za-z0-9._-]"), "_")
}
