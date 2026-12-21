package dev.oms.remote.protocol.api

import dev.oms.remote.protocol.HostGlyphTable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * Cleans text the host wrote before a phone shows it. The protocol module applies it to everything
 * it puts in [SessionUiState]; the app only needs it for text it builds itself (the demo).
 */
object HostText {
    private val glyphMap: Map<Int, String> by lazy {
        val map = HashMap<Int, String>(8192)
        val preset = HostGlyphTable.PRESET
        for (i in preset.indices step 2) map[preset[i].toInt(16)] = preset[i + 1]
        val catalog = HostGlyphTable.CATALOG
        for (i in catalog.indices step 2) {
            for (code in catalog[i + 1].split(' ')) map.putIfAbsent(code.toInt(16), catalog[i])
        }
        map
    }

    /**
     * [text] with the Nerd Fonts icons oms draws replaced by what it draws without that font: the
     * glyph of its `unicode` symbol preset for the same symbol (`✔`, `⚠`, `🧠`), or, for a
     * session title card's icon, an emoji of the same picture (`nf-md-bug` → 🐛). Any other
     * private-use character is removed, with the space after it when it started a line.
     */
    fun glyphs(text: String): String {
        if (text.none(::mayBePrivate)) return text
        val out = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            val code = text.codePointAt(i)
            val next = i + Character.charCount(code)
            if (!isPrivateUse(code)) {
                out.appendCodePoint(code)
            } else {
                val replacement = glyphMap[code]
                if (replacement != null) {
                    out.append(replacement)
                } else {
                    val lineStart = out.isEmpty() || out.last() == '\n' || out.last() == ' '
                    val atEnd = next == text.length || text[next] == '\n'
                    if (lineStart && next < text.length && text[next] == ' ') {
                        i = next + 1
                        continue
                    }
                    if (atEnd && out.isNotEmpty() && out.last() == ' ') out.setLength(out.length - 1)
                }
            }
            i = next
        }
        return out.toString()
    }

    private fun mayBePrivate(c: Char): Boolean = c in '\uE000'..'\uF8FF' || c in '\uDB80'..'\uDBFF'

    /** The Basic Multilingual Plane's private use area and planes 15 and 16. */
    private fun isPrivateUse(code: Int): Boolean = code in 0xE000..0xF8FF || code in 0xF0000..0x10FFFF

    /**
     * The human message of a provider error, on one line. `402 {"error":{"message":"Insufficient
     * balance","request_id":"…"}}`, `402 Insufficient Balance (request_id: …) (type=…)` and
     * `overloaded_error: Overloaded` read `Insufficient balance`, `Insufficient Balance` and
     * `Overloaded`: JSON bodies give their message, and status codes, request ids, `key=value`
     * diagnostics and error-type tags are dropped. A plain message comes back as it was.
     */
    fun errorSummary(raw: String): String {
        var text = raw.trim()
        if (text.isEmpty()) return ""
        text = replaceJson(text)
        text = REQUEST_ID_GROUP.replace(text, "")
        text = REQUEST_ID.replace(text, "")
        text = REQUEST_TOKEN.replace(text, "")
        text = KEY_VALUE_GROUP.replace(text, "")
        text = CODE_GROUP.replace(text) { if (ERROR_CODE.containsMatchIn(it.groupValues[1])) "" else it.value }
        text = STATUS_GROUP.replace(text, "")
        text = RETRY_AFTER.replace(text, "")
        text = STATUS.replace(text, "$1")
        text = ERROR_TYPE.replace(text, "$1")
        // Some providers repeat the message on a second line.
        text = text.lines().map(String::trim).filter(String::isNotEmpty).distinct().joinToString(" ")
        text = text.replace(WHITESPACE, " ").replace(SPACE_BEFORE_PUNCTUATION, "$1").trim().trimEnd(':', ',', ';', '-').trim()
        if (text.isEmpty()) text = raw.trim().lineSequence().first().trim()
        // What was left after cutting a prefix starts the sentence now.
        if (text != raw.trim() && text.first().isLowerCase()) text = text.replaceFirstChar(Char::uppercaseChar)
        return if (text.length > MAX_ERROR) text.take(MAX_ERROR - 1).trimEnd() + "…" else text
    }

    /** Each JSON object or array in [text] replaced by its message (none: dropped); at most a few. */
    private fun replaceJson(text: String): String {
        var out = text
        var from = 0
        repeat(MAX_JSON) {
            val start = out.indexOfAny(charArrayOf('{', '['), from)
            if (start < 0) return out
            val end = jsonEnd(out, start)
            val element = if (end < 0) null else runCatching { Json.parseToJsonElement(out.substring(start, end + 1)) }.getOrNull()
            if (element == null) {
                from = start + 1
                return@repeat
            }
            val message = jsonMessage(element, 0)?.let(::errorSummary).orEmpty()
            out = out.substring(0, start) + message + out.substring(end + 1)
            from = start + message.length
        }
        return out
    }

    /** Index of the bracket closing the one at [start], skipping strings; -1 when unbalanced. */
    private fun jsonEnd(text: String, start: Int): Int {
        var depth = 0
        var inString = false
        var i = start
        while (i < text.length) {
            val c = text[i]
            if (inString) {
                if (c == '\\') i++ else if (c == '"') inString = false
            } else {
                when (c) {
                    '"' -> inString = true
                    '{', '[' -> depth++
                    '}', ']' -> if (--depth == 0) return i
                }
            }
            i++
        }
        return -1
    }

    /** `error.message`, `message`, `detail`, … of an error body, nested errors first. */
    private fun jsonMessage(element: JsonElement, depth: Int): String? {
        if (depth > 4) return null
        return when (element) {
            is JsonArray -> element.firstNotNullOfOrNull { jsonMessage(it, depth + 1) }
            is JsonPrimitive -> element.takeIf { it.isString }?.content?.takeIf(String::isNotBlank)
            is JsonObject -> {
                (element["error"] as? JsonObject)?.let { jsonMessage(it, depth + 1) }?.let { return it }
                (element["errors"] as? JsonArray)?.let { jsonMessage(it, depth + 1) }?.let { return it }
                MESSAGE_KEYS.firstNotNullOfOrNull { key ->
                    (element[key] as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf(String::isNotBlank)
                }
            }
        }
    }

    private const val MAX_ERROR = 300
    private const val MAX_JSON = 4
    private val MESSAGE_KEYS = listOf("message", "detail", "error_description", "error", "errorMessage", "msg", "title", "description")

    /** `(request_id: …)`, `[request id=…]`, `(trace-id …)`. */
    private val REQUEST_ID_GROUP = Regex("""\s*[(\[]\s*(?:request|req|trace)[ _-]?id\b[^)\]]*[)\]]""", RegexOption.IGNORE_CASE)

    /** A bare `request_id: …` / `Request ID: …`, with the separator before it. */
    private val REQUEST_ID = Regex("""[,;.]?\s*\b(?:request|req|trace)[ _-]?id\s*[:=]\s*["']?[\w.-]+["']?""", RegexOption.IGNORE_CASE)

    /** Anthropic-style request tokens (`req_011CW…`). */
    private val REQUEST_TOKEN = Regex("""\s*\breq_[A-Za-z0-9]{8,}\b""")

    /** `(type=insufficient_balance_error param=…)`, `(current=15000, limit=15000)`. */
    private val KEY_VALUE_GROUP = Regex("""\s*\([^()]*=[^()]*\)""")

    /** `(server_error)`, `(getaddrinfo ENOTFOUND)`: identifier tokens only; dropped when one is an error code. */
    private val CODE_GROUP = Regex("""\s*\(\s*([A-Za-z0-9_.:-]+(?:\s+[A-Za-z0-9_.:-]+)*)\s*\)""")

    /** A `snake_case` identifier or an errno name (`ENOTFOUND`). */
    private val ERROR_CODE = Regex("""\w_\w|\bE[A-Z]{4,}\b""")

    /** `(429)` after `… API error`. */
    private val STATUS_GROUP = Regex("""\s*\(\s*(?:HTTP\s+)?[45]\d\d\s*\)""")

    /** `retry-after-ms=36514600`, `retry_after=30`. */
    private val RETRY_AFTER = Regex("""[,;]?\s*\bretry[-_]after(?:[-_]ms)?\s*[=:]\s*\d+\w*""", RegexOption.IGNORE_CASE)

    /** An HTTP error status at the start or after a `prefix: `. */
    private val STATUS = Regex("""(^|:\s+)(?:HTTP\s+)?[45]\d\d(?:\s*:)?\s+(?=\S)""")

    /** `overloaded_error: `, `invalid_request_error: `, `ECONNRESET: ` at the start or after a `prefix: `. */
    private val ERROR_TYPE = Regex("""(^|:\s+)(?:[a-z]+(?:_[a-z]+)*_error|E[A-Z]{3,}[A-Z_]*):\s+""")

    private val WHITESPACE = Regex("""\s+""")
    private val SPACE_BEFORE_PUNCTUATION = Regex("""\s+([.,;:!?])""")
}
