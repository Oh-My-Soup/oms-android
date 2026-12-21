package dev.oms.remote.protocol.api

/** Model names short enough for a phone's top bar and transcript. */
object ModelName {
    /**
     * "anthropic/claude-sonnet-4-5" → "Sonnet 4.5", "claude-opus-4-5-20251101" → "Opus 4.5",
     * "Claude Haiku 4.5" → "Haiku 4.5"; any other id only loses its provider ("openai/gpt-5.1" →
     * "gpt-5.1"). Null for a missing or blank name.
     */
    fun short(raw: String?): String? {
        val name = raw?.trim()?.takeIf { it.isNotEmpty() }?.substringAfterLast('/') ?: return null
        if (name.startsWith("Claude ")) return name.removePrefix("Claude ")
        if (!name.lowercase().startsWith("claude-")) return name
        val parts = name.drop(7).split('-').toMutableList()
        // A release date at the end: "-20251101".
        if (parts.size > 1 && parts.last().length == 8 && parts.last().all(Char::isDigit)) parts.removeAt(parts.lastIndex)
        val family = parts.first()
        if (family.isEmpty() || !family.all(Char::isLetter)) return name
        val version = parts.drop(1)
        if (version.isEmpty() || !version.all { v -> v.isNotEmpty() && v.all(Char::isDigit) }) return name
        return family.replaceFirstChar(Char::uppercaseChar) + " " + version.joinToString(".")
    }
}
