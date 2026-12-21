package com.nakibul.hassan.reelsblocker.core.model

/**
 * YouTube channels the user blocks by name (ADR-073). YouTube's accessibility tree carries a
 * channel's display name but not its @handle, so names are what the blocker can match.
 */
object BlockedChannels {
    /** More than enough for a personal list; keeps each evaluation's text searches bounded. */
    const val MAX_CHANNELS = 50

    /** Longer than any real channel name (YouTube allows 100 characters). */
    const val MAX_NAME_LENGTH = 100

    private val SPACES = Regex("\\s+")

    /**
     * The name as stored and matched: trimmed, inner whitespace collapsed, and a leading "@" dropped
     * because people often type the handle, which usually equals the name. Null when nothing is left
     * or the name is too long.
     */
    fun normalize(raw: String): String? {
        val name = raw.trim().removePrefix("@").trim().replace(SPACES, " ")
        return name.takeIf { it.isNotEmpty() && it.length <= MAX_NAME_LENGTH }
    }

    /** [list] plus [raw], unless it's invalid, already there (ignoring case) or the list is full. */
    fun add(
        list: List<String>,
        raw: String
    ): List<String> {
        val name = normalize(raw) ?: return list
        if (list.size >= MAX_CHANNELS || list.any { it.equals(name, ignoreCase = true) }) return list
        return list + name
    }
}
