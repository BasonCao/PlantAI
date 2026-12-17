package com.basoncao.plantai.data

/**
 * Last-known health of one saved API key, shown in Settings so the
 * user can see which saved keys work and which are failing.
 *
 * Only the status kind and timestamp are persisted — never the key
 * value itself — so this is safe to keep in plain preferences, out
 * of the JSON backup and out of the error log.
 */
enum class KeyStatusKind {
    /** Saved but never used for a real API call yet. */
    UNUSED,

    /** Last real API call with this key succeeded. */
    OK,

    /** HTTP 429: free quota exhausted. */
    RATE_LIMITED,

    /** HTTP 400/401/403: key invalid or not allowed. */
    INVALID,

    /** No connection / timeout while using this key. */
    NETWORK,

    /** HTTP 5xx from the provider. */
    SERVER,

    /** Any other failure (model unavailable, unreadable reply, …). */
    OTHER
}

data class KeyStatus(
    val kind: KeyStatusKind = KeyStatusKind.UNUSED,
    /** Epoch millis of the last recorded attempt; null when unused. */
    val atMillis: Long? = null
)

/** Pure status logic, unit-tested without Android or network. */
object KeyStatusLogic {

    /** True for statuses the user should be warned about. */
    fun isError(kind: KeyStatusKind): Boolean =
        kind != KeyStatusKind.UNUSED && kind != KeyStatusKind.OK

    /**
     * Vietnamese label for one key, e.g. "Chưa dùng",
     * "Dùng tốt lần cuối lúc 14:05 17/12",
     * "Lỗi: hết hạn mức lúc 14:05 17/12".
     * [formatTime] renders epoch millis as "HH:mm dd/MM".
     */
    fun label(status: KeyStatus, formatTime: (Long) -> String): String {
        val at = status.atMillis?.let { " lúc " + formatTime(it) } ?: ""
        return when (status.kind) {
            KeyStatusKind.UNUSED -> "Chưa dùng"
            KeyStatusKind.OK -> "Dùng tốt lần cuối$at"
            KeyStatusKind.RATE_LIMITED -> "Lỗi: hết hạn mức$at"
            KeyStatusKind.INVALID -> "Lỗi: key không hợp lệ$at"
            KeyStatusKind.NETWORK -> "Lỗi: lỗi mạng$at"
            KeyStatusKind.SERVER -> "Lỗi: lỗi máy chủ$at"
            KeyStatusKind.OTHER -> "Lỗi: lỗi khác$at"
        }
    }

    /**
     * One-line summary for the API-key guide card, e.g.
     * "Đã lưu 3 key • có key lỗi". [emptyText] is shown when no key
     * is saved for the service.
     */
    fun summary(
        keyCount: Int,
        statuses: List<KeyStatus>,
        emptyText: String
    ): String {
        if (keyCount <= 0) return emptyText
        val base = "Đã lưu $keyCount key"
        return when {
            statuses.any { isError(it.kind) } -> "$base • có key lỗi"
            statuses.any { it.kind == KeyStatusKind.OK } ->
                "$base • dùng tốt"
            else -> base
        }
    }

    /** True when any saved key of the service is in an error state. */
    fun hasError(statuses: List<KeyStatus>): Boolean =
        statuses.any { isError(it.kind) }

    /**
     * Align a stored status list with the current key list: missing
     * entries (new keys, or statuses saved by an older app version)
     * become UNUSED, surplus entries (deleted keys) are dropped.
     */
    fun align(statuses: List<KeyStatus>, keyCount: Int): List<KeyStatus> =
        List(keyCount.coerceAtLeast(0)) { index ->
            statuses.getOrNull(index) ?: KeyStatus()
        }

    /** "KIND|millis" — contains no key material. */
    fun encode(status: KeyStatus): String =
        status.kind.name + "|" + (status.atMillis ?: 0L)

    fun decode(stored: String?): KeyStatus {
        if (stored.isNullOrBlank()) return KeyStatus()
        val parts = stored.split("|", limit = 2)
        val kind = runCatching { KeyStatusKind.valueOf(parts[0]) }
            .getOrDefault(KeyStatusKind.UNUSED)
        val at = parts.getOrNull(1)?.toLongOrNull()?.takeIf { it > 0L }
        return KeyStatus(kind, at)
    }

    fun encodeList(statuses: List<KeyStatus>): String =
        statuses.joinToString(";") { encode(it) }

    fun decodeList(stored: String?): List<KeyStatus> {
        if (stored.isNullOrBlank()) return emptyList()
        return stored.split(";").map { decode(it) }
    }
}
