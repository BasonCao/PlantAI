package com.basoncao.plantai.ui.components

/**
 * Namespaced, duplicate-proof keys for lazy lists.
 *
 * A single LazyColumn often hosts several sections whose rows come from
 * different tables (e.g. Home shows garden plants and recent
 * identifications, both with auto-increment ids starting at 1). Using the
 * raw id as the item key makes those sections collide — Compose throws
 * `IllegalArgumentException: Key "1" was already used` and the app exits.
 *
 * Every lazy item key in the app therefore goes through [unique]: the
 * section namespace keeps sections apart, and repeated identities inside
 * one section (duplicate scientific names, duplicate GBIF ids) get an
 * occurrence suffix instead of crashing.
 */
object LazyKeys {

    /**
     * Builds one unique key per identity, in order. The first occurrence
     * of an identity is `"$section-$identity"`, later duplicates append
     * `#2`, `#3`, … so keys stay stable for the common no-duplicate case.
     */
    fun unique(section: String, identities: List<Any?>): List<String> {
        val seen = HashMap<String, Int>()
        return identities.map { identity ->
            val base = "$section-${identity?.toString()?.takeIf { it.isNotBlank() } ?: "null"}"
            val occurrence = (seen[base] ?: 0) + 1
            seen[base] = occurrence
            if (occurrence == 1) base else "$base#$occurrence"
        }
    }
}
