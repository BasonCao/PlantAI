package com.basoncao.plantai.feature.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.basoncao.plantai.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * In-app self-update from GitHub Releases of BasonCao/PlantAI.
 *
 * Flow: GET /repos/BasonCao/PlantAI/releases?per_page=10 (no key needed;
 * the /releases/latest endpoint skips pre-releases, and PlantAI alphas are
 * published as pre-releases) -> pick the newest non-draft release with an
 * .apk asset -> compare its tag with [BuildConfig.VERSION_NAME] -> download the
 * .apk asset into cache -> verify SHA-256 when the release ships a
 * checksum asset -> hand the file to the system installer via FileProvider.
 *
 * Android only installs the update over the existing app when the new APK
 * is signed with the SAME fixed key and has a HIGHER versionCode; that is
 * why debug and release builds share one signing key (see README).
 */
object AppVersion {
    private data class Parsed(
        val core: List<Int>,
        val preRank: Int,
        val preNumber: Int
    )

    private fun parse(raw: String): Parsed? {
        val cleaned = raw.trim().removePrefix("v").removePrefix("V")
        if (cleaned.isBlank()) return null
        val corePart = cleaned.substringBefore('-')
        val prePart = cleaned.substringAfter('-', "")
        val core = corePart.split('.').map { it.toIntOrNull() ?: return null }
        if (core.isEmpty()) return null
        val preLabel = prePart.takeWhile { it.isLetter() }.lowercase()
        val preNumber = prePart.dropWhile { it.isLetter() }.toIntOrNull() ?: 0
        val rank = when (preLabel) {
            "" -> 3
            "alpha" -> 0
            "beta" -> 1
            "rc" -> 2
            else -> 0
        }
        return Parsed(core, rank, preNumber)
    }

    /** True when [candidate] (a release tag) is newer than [current]. */
    fun isNewer(candidate: String, current: String): Boolean {
        val next = parse(candidate) ?: return false
        val now = parse(current) ?: return false
        val size = maxOf(next.core.size, now.core.size)
        for (i in 0 until size) {
            val a = next.core.getOrElse(i) { 0 }
            val b = now.core.getOrElse(i) { 0 }
            if (a != b) return a > b
        }
        if (next.preRank != now.preRank) return next.preRank > now.preRank
        return next.preNumber > now.preNumber
    }
}

data class ReleaseInfo(
    val tag: String,
    val name: String,
    val notes: String,
    val apkUrl: String,
    val apkName: String,
    val apkSizeBytes: Long,
    val checksumUrl: String?
)

/** One GitHub release reduced to the fields update selection needs. */
data class ReleaseCandidate(
    val tag: String,
    val name: String,
    val notes: String,
    val draft: Boolean,
    val apkUrl: String?,
    val apkName: String,
    val apkSizeBytes: Long,
    val checksumUrl: String?
)

/**
 * Pure selection logic (unit-tested): newest non-draft release that ships an
 * .apk, pre-releases included; null when none is newer than [currentVersion].
 */
object ReleaseSelector {
    fun select(candidates: List<ReleaseCandidate>, currentVersion: String): ReleaseInfo? {
        val best = candidates
            .filter { !it.draft && it.tag.isNotBlank() && !it.apkUrl.isNullOrBlank() }
            .maxWithOrNull { a, b ->
                when {
                    AppVersion.isNewer(a.tag, b.tag) -> 1
                    AppVersion.isNewer(b.tag, a.tag) -> -1
                    else -> 0
                }
            } ?: return null
        if (!AppVersion.isNewer(best.tag, currentVersion)) return null
        return ReleaseInfo(
            tag = best.tag,
            name = best.name.ifBlank { best.tag },
            notes = best.notes,
            apkUrl = best.apkUrl.orEmpty(),
            apkName = best.apkName,
            apkSizeBytes = best.apkSizeBytes,
            checksumUrl = best.checksumUrl
        )
    }
}

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data class UpToDate(val latestTag: String) : UpdateState
    data class Available(val release: ReleaseInfo) : UpdateState
    data class Downloading(val release: ReleaseInfo, val progress: Float) : UpdateState
    data class ReadyToInstall(
        val release: ReleaseInfo,
        val file: File,
        val checksumVerified: Boolean
    ) : UpdateState

    data class NeedsInstallPermission(
        val release: ReleaseInfo,
        val file: File,
        val checksumVerified: Boolean
    ) : UpdateState

    data class Error(val message: String) : UpdateState
}

class AppUpdater(private val context: Context) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    val currentVersion: String get() = BuildConfig.VERSION_NAME

    suspend fun checkLatest(): Result<ReleaseInfo?> = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url(RELEASES_URL)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "PlantAI/${BuildConfig.VERSION_NAME}")
                .build()
            client.newCall(request).execute().use { response ->
                when {
                    response.code == 404 -> throw IOException(
                        "Chưa có bản phát hành (GitHub Release) nào để cập nhật."
                    )
                    response.code == 403 || response.code == 429 -> throw IOException(
                        "GitHub đang giới hạn lượt kiểm tra cập nhật, hãy thử lại sau."
                    )
                    !response.isSuccessful -> throw IOException(
                        "Không kiểm tra được cập nhật (mã ${response.code})."
                    )
                }
                val body = response.body?.string()
                    ?: throw IOException("GitHub trả về dữ liệu trống.")
                val releases = JSONArray(body)
                val candidates = buildList {
                    for (r in 0 until releases.length()) {
                        val json = releases.optJSONObject(r) ?: continue
                        var apkUrl: String? = null
                        var apkName = ""
                        var apkSize = 0L
                        var checksumUrl: String? = null
                        val assets = json.optJSONArray("assets")
                        if (assets != null) {
                            for (i in 0 until assets.length()) {
                                val asset = assets.optJSONObject(i) ?: continue
                                val name = asset.optString("name")
                                val url = asset.optString("browser_download_url")
                                when {
                                    name.endsWith(".apk", ignoreCase = true) -> {
                                        apkUrl = url
                                        apkName = name
                                        apkSize = asset.optLong("size")
                                    }
                                    name.contains("sha256", ignoreCase = true) ||
                                        name.endsWith(".sha256", ignoreCase = true) -> {
                                        checksumUrl = url
                                    }
                                }
                            }
                        }
                        add(
                            ReleaseCandidate(
                                tag = json.optString("tag_name"),
                                name = json.optString("name"),
                                notes = json.optString("body"),
                                draft = json.optBoolean("draft"),
                                apkUrl = apkUrl,
                                apkName = apkName,
                                apkSizeBytes = apkSize,
                                checksumUrl = checksumUrl
                            )
                        )
                    }
                }
                ReleaseSelector.select(candidates, currentVersion)
            }
        }.recoverCatching { error ->
            throw IOException(
                when (error) {
                    is IOException -> error.message
                        ?: "Không kết nối được tới GitHub. Kiểm tra mạng rồi thử lại."
                    else -> "Không kiểm tra được cập nhật: ${error.message ?: "lỗi không rõ"}"
                }
            )
        }
    }

    /**
     * Downloads the APK into cache/updates and verifies SHA-256 when the
     * release provides a checksum asset. Returns the file and whether the
     * checksum was actually verified.
     */
    suspend fun download(
        release: ReleaseInfo,
        onProgress: (Float) -> Unit
    ): Result<Pair<File, Boolean>> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            val target = File(dir, "PlantAI-${release.tag}.apk")
            val partial = File(dir, target.name + ".part")
            val request = Request.Builder()
                .url(release.apkUrl)
                .header("User-Agent", "PlantAI/${BuildConfig.VERSION_NAME}")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("Tải bản cập nhật thất bại (mã ${response.code}).")
                }
                val body = response.body
                    ?: throw IOException("Máy chủ không trả file cập nhật.")
                val total = body.contentLength().takeIf { it > 0 }
                    ?: release.apkSizeBytes.takeIf { it > 0 }
                var downloaded = 0L
                body.byteStream().use { input ->
                    partial.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            if (total != null) {
                                onProgress((downloaded.toFloat() / total).coerceIn(0f, 1f))
                            }
                        }
                    }
                }
            }
            if (partial.length() == 0L) {
                partial.delete()
                throw IOException("File cập nhật tải về bị trống.")
            }
            var verified = false
            val checksumUrl = release.checksumUrl
            if (!checksumUrl.isNullOrBlank()) {
                val expected = fetchExpectedSha256(checksumUrl, release.apkName)
                if (expected != null) {
                    val actual = sha256Hex(partial)
                    if (!actual.equals(expected, ignoreCase = true)) {
                        partial.delete()
                        throw IOException(
                            "File cập nhật không khớp mã SHA-256 của bản phát hành, " +
                                "đã hủy cài đặt để bảo đảm an toàn."
                        )
                    }
                    verified = true
                }
            }
            if (target.exists()) target.delete()
            if (!partial.renameTo(target)) {
                partial.copyTo(target, overwrite = true)
                partial.delete()
            }
            onProgress(1f)
            target to verified
        }
    }

    private fun fetchExpectedSha256(url: String, apkName: String): String? {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "PlantAI/${BuildConfig.VERSION_NAME}")
            .build()
        return runCatching {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val text = response.body?.string().orEmpty()
                // Supports both "<hash>  <file>" lines and a bare hash file.
                val lines = text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }
                val matching = lines.firstOrNull { it.contains(apkName) }
                    ?: lines.firstOrNull()
                matching?.split(Regex("\\s+"))?.firstOrNull()
                    ?.takeIf { it.matches(Regex("[0-9a-fA-F]{64}")) }
            }
        }.getOrNull()
    }

    private fun sha256Hex(file: File): String {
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

    fun canInstallPackages(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            context.packageManager.canRequestPackageInstalls()

    /** Opens the system installer for the downloaded APK. */
    fun install(file: File) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    /** Opens Android settings so the user can allow installs from PlantAI. */
    fun openInstallPermissionSettings() {
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
            .onFailure {
                context.startActivity(
                    Intent(Settings.ACTION_SECURITY_SETTINGS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
    }

    companion object {
        const val RELEASES_URL =
            "https://api.github.com/repos/BasonCao/PlantAI/releases?per_page=10"
    }
}
