package com.miopet.app.core

/** Joins spoken text onto what is already typed in a field. */
object Dictation {
    fun append(current: String, spoken: String): String {
        val s = spoken.trim()
        if (s.isEmpty()) return current
        val c = current.trimEnd()
        if (c.isEmpty()) return s.replaceFirstChar { it.uppercase() }
        return "$c $s"
    }
}
