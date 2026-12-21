package dev.oms.remote

import dev.oms.remote.ui.UiSettings

/**
 * Applies the relay settings to links being added: short `room.key` links go to "your relay"
 * instead of the default one, and "only join my relay" refuses links that point elsewhere.
 */
internal object RelayPolicy {
    /** A bare `room.key` / `room#key` token, not part of a URL path or host. */
    private val SHORT_LINK = Regex("(?<![A-Za-z0-9_./#:-])([A-Za-z0-9_-]{10,64})[#.]([A-Za-z0-9_-]{43,64})(?![A-Za-z0-9_.#/-])")
    private val SCHEME = Regex("^([A-Za-z][A-Za-z0-9+.-]*)://")

    /** "relay.example.com", "https://relay.example.com/x/" → "wss://relay.example.com/x"; null when blank. */
    fun normalize(relay: String): String? {
        val text = relay.trim().trimEnd('/')
        if (text.isEmpty()) return null
        val scheme = SCHEME.find(text)?.groupValues?.get(1)?.lowercase()
        val rest = if (scheme != null) text.substring(scheme.length + 3) else text
        val ws = when (scheme) {
            null, "wss", "https" -> "wss"
            "ws", "http" -> "ws"
            else -> return null
        }
        if (rest.isBlank()) return null
        return "$ws://$rest"
    }

    /** The `host[:port]` of a ws(s)/http(s) URL, lowercased. */
    fun hostOf(url: String): String {
        val rest = SCHEME.find(url)?.let { url.substring(it.value.length) } ?: url
        return rest.substringBefore('/').substringBefore('#').substringBefore('?').substringAfterLast('@').lowercase()
    }

    /** With "your relay" set, rewrites bare short links in [text] to full links on it. */
    fun expandShortLink(text: String): String {
        val base = normalize(UiSettings.myRelay) ?: return text
        return SHORT_LINK.replace(text) { m -> "$base/r/${m.groupValues[1]}.${m.groupValues[2]}" }
    }

    /** Why a link to [roomUrl] is refused, or null when it is allowed. */
    fun refusal(roomUrl: String): String? {
        if (!UiSettings.onlyMyRelay) return null
        val mine = hostOf(normalize(UiSettings.effectiveRelay) ?: return null)
        val theirs = hostOf(roomUrl)
        return if (theirs == mine) null else "This link uses $theirs. Settings only allow your relay ($mine)."
    }
}
