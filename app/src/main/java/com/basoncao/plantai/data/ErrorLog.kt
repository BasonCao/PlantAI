package com.basoncao.plantai.data

import android.content.Context
import android.os.Build
import com.basoncao.plantai.BuildConfig
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Local-only error journal: crash stack traces + important non-crash
 * errors, stored in the app's private filesDir. Nothing is sent anywhere
 * automatically; the user shares it manually from Settings. Secrets are
 * sanitized before anything is written.
 */
object ErrorLog {
    private const val DIR_NAME = "error-logs"
    private const val EVENTS_FILE = "events.log"
    private const val CRASH_MARKER = "last-crash.txt"
    private const val EXPORT_FILE = "plantai-error-log.txt"
    private const val MAX_CRASH_FILES = 5
    private const val MAX_EVENTS_BYTES = 256 * 1024L
    private const val MAX_TOTAL_BYTES = 1024 * 1024L
    private const val MAX_MESSAGE_CHARS = 2_000

    @Volatile
    private var logDir: File? = null

    @Volatile
    private var installed = false

    /** True when a previous run crashed and the user has not cleared it. */
    @Volatile
    var hadCrashLastRun: Boolean = false
        private set

    fun init(context: Context) {
        val dir = File(context.applicationContext.filesDir, DIR_NAME)
        runCatching { dir.mkdirs() }
        logDir = dir
        hadCrashLastRun = File(dir, CRASH_MARKER).exists()
        if (installed) return
        installed = true
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching { writeCrash(thread, throwable) }
            // Never swallow the crash: hand it back to the system.
            if (previous != null) {
                previous.uncaughtException(thread, throwable)
            } else {
                android.os.Process.killProcess(android.os.Process.myPid())
            }
        }
    }

    private fun timestamp(): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())

    private fun writeCrash(thread: Thread, throwable: Throwable) {
        val dir = logDir ?: return
        val stack = StringWriter().also { writer ->
            throwable.printStackTrace(PrintWriter(writer))
        }.toString()
        val body = buildString {
            appendLine("=== PlantAI crash ===")
            appendLine("Thời gian: ${timestamp()}")
            appendLine(
                "Phiên bản: ${BuildConfig.VERSION_NAME} " +
                    "(versionCode ${BuildConfig.VERSION_CODE})"
            )
            appendLine(
                "Thiết bị: ${Build.MANUFACTURER} ${Build.MODEL}, " +
                    "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
            )
            appendLine("Luồng: ${thread.name}")
            appendLine(sanitize(stack))
        }
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        File(dir, "crash-$stamp.log").writeText(body)
        File(dir, CRASH_MARKER).writeText(timestamp())
        rotate(dir)
    }

    /** Records an important non-crash error, sanitized and size-capped. */
    fun logEvent(category: String, message: String) {
        val dir = logDir ?: return
        runCatching {
            val line = "[${timestamp()}] [$category] " +
                sanitize(message).take(MAX_MESSAGE_CHARS).replace('\n', ' ') + "\n"
            val events = File(dir, EVENTS_FILE)
            if (events.exists() && events.length() + line.length > MAX_EVENTS_BYTES) {
                // Keep the newest half so the journal stays bounded.
                val text = events.readText()
                events.writeText(text.takeLast((MAX_EVENTS_BYTES / 2).toInt()))
            }
            events.appendText(line)
            rotate(dir)
        }
    }

    /** Newest crash report plus recent events, for viewing/sharing. */
    fun readRecent(maxChars: Int = 60_000): String {
        val dir = logDir ?: return ""
        val parts = mutableListOf<String>()
        crashFiles(dir).firstOrNull()?.let { file ->
            runCatching { parts += file.readText() }
        }
        val events = File(dir, EVENTS_FILE)
        if (events.exists()) {
            runCatching {
                parts += "=== Lỗi gần đây ===\n" + events.readText().takeLast(20_000)
            }
        }
        return parts.joinToString("\n").takeLast(maxChars)
    }

    fun hasLogs(): Boolean {
        val dir = logDir ?: return false
        return crashFiles(dir).isNotEmpty() ||
            File(dir, EVENTS_FILE).let { it.exists() && it.length() > 0 }
    }

    /** Writes a combined export file inside the log dir for sharing. */
    fun exportFile(): File? {
        val dir = logDir ?: return null
        val content = readRecent()
        if (content.isBlank()) return null
        val file = File(dir, EXPORT_FILE)
        return runCatching {
            file.writeText(
                "Nhật ký lỗi PlantAI ${BuildConfig.VERSION_NAME} " +
                    "(versionCode ${BuildConfig.VERSION_CODE})\n" +
                    "Xuất lúc: ${timestamp()}\n\n" + content
            )
            file
        }.getOrNull()
    }

    fun clear() {
        val dir = logDir ?: return
        runCatching {
            dir.listFiles()?.forEach { it.delete() }
        }
        hadCrashLastRun = false
    }

    fun acknowledgeCrash() {
        val dir = logDir ?: return
        runCatching { File(dir, CRASH_MARKER).delete() }
        hadCrashLastRun = false
    }

    private fun crashFiles(dir: File): List<File> =
        dir.listFiles { file -> file.name.startsWith("crash-") }
            ?.sortedByDescending { it.lastModified() }
            ?: emptyList()

    private fun rotate(dir: File) {
        val crashes = crashFiles(dir).map {
            LogFileInfo(it.name, it.lastModified(), it.length())
        }
        val doomed = filesToDelete(crashes, MAX_CRASH_FILES, MAX_TOTAL_BYTES)
        doomed.forEach { name -> runCatching { File(dir, name).delete() } }
    }

    data class LogFileInfo(val name: String, val modified: Long, val size: Long)

    /** Pure rotation policy: keep newest [maxFiles] within [maxBytes]. */
    fun filesToDelete(
        files: List<LogFileInfo>,
        maxFiles: Int,
        maxBytes: Long
    ): List<String> {
        val sorted = files.sortedByDescending { it.modified }
        val doomed = mutableListOf<String>()
        var keptBytes = 0L
        sorted.forEachIndexed { index, file ->
            keptBytes += file.size
            if (index >= maxFiles || keptBytes > maxBytes) {
                doomed += file.name
                keptBytes -= file.size
            }
        }
        return doomed
    }

    /**
     * Removes anything that could be a credential before logging:
     * key/token query params, auth headers and long opaque tokens.
     */
    fun sanitize(text: String): String {
        var result = text
        result = result.replace(
            Regex(
                "(?i)(api[-_]?key|access[-_]?token|token|key|password|secret)" +
                    "(\\s*[:=]\\s*)[^\\s&,;\"']+"
            ),
            "$1$2[đã che]"
        )
        result = result.replace(
            Regex("(?i)(x-goog-api-key|authorization)(\\s*[:=]\\s*)\\S+"),
            "$1$2[đã che]"
        )
        result = result.replace(Regex("(?i)bearer\\s+\\S+"), "Bearer [đã che]")
        // Long opaque tokens (API keys, hashes) outside normal words.
        result = result.replace(
            Regex("\\b[A-Za-z0-9_\\-]{28,}\\b"),
            "[đã che]"
        )
        return result
    }
}
