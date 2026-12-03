package com.miopet.app.core

/** Voice note files are named "<created ms>_<duration ms>.m4a" so no database is needed. */
object VoiceNoteName {
    const val EXT = "m4a"
    const val MAX_MS = 5 * 60 * 1000L
    const val MIN_MS = 800L

    fun make(createdMs: Long, durationMs: Long): String = "${createdMs}_${durationMs}.$EXT"

    /** Returns (createdMs, durationMs) or null when the name is not one of ours (for example a half-finished recording). */
    fun parse(name: String): Pair<Long, Long>? {
        if (!name.endsWith(".$EXT")) return null
        val parts = name.removeSuffix(".$EXT").split("_")
        if (parts.size != 2) return null
        val created = parts[0].toLongOrNull() ?: return null
        val dur = parts[1].toLongOrNull() ?: return null
        return created to dur
    }

    /** 0:07, 1:05, 12:30 */
    fun duration(ms: Long): String {
        val total = (ms.coerceAtLeast(0) + 500) / 1000
        return "${total / 60}:${(total % 60).toString().padStart(2, '0')}"
    }

    fun safeId(petId: String): String = petId.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "pet" }
}
