package com.shrey.reelvault.core

object Hashtags {
    // Letters (any script), digits, underscore. Stops at punctuation and emoji.
    private val tagRegex = Regex("""#([\p{L}\p{M}\p{N}_]+)""")

    /** Lower-cased, de-duplicated, in first-seen order. Pure-digit tags are skipped. */
    fun extract(caption: String?): List<String> {
        if (caption.isNullOrBlank()) return emptyList()
        return tagRegex.findAll(caption)
            .map { normalize(it.groupValues[1]) }
            .filter { it.isNotEmpty() && !it.all(Char::isDigit) }
            .distinct()
            .toList()
    }

    fun normalize(tag: String): String = tag.trim().removePrefix("#").lowercase()
}
