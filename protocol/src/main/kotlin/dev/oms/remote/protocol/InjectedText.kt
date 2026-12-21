package dev.oms.remote.protocol

import dev.oms.remote.protocol.api.HostText
import dev.oms.remote.protocol.api.TranscriptItem
import kotlinx.serialization.json.JsonObject

/**
 * Text oms put into the conversation for the model rather than the user: harness blocks
 * (`<system-notice>`, `<system-reminder>`, `<irc>`, … as `escapeHarnessTags` names them in
 * `packages/coding-agent/src/session/harness-tags.ts`) and displayed custom messages. Each becomes
 * a [TranscriptItem.Custom] the app shows as one line that expands to the whole text.
 */
internal object InjectedText {
    /** A harness block; [lead] is a `[Wait interrupted by message]`-style line oms put right before it. */
    data class Block(val tag: String, val attrs: Map<String, String>, val body: String, val lead: String? = null)

    /** Prompt text without its harness blocks, and the blocks in order. */
    data class Split(val text: String, val blocks: List<Block>)

    /** Splits the harness blocks out of [text]; an opening tag without its closing tag stays text. */
    fun split(text: String): Split {
        if ('<' !in text) return Split(text, emptyList())
        val blocks = ArrayList<Block>()
        val rest = StringBuilder()
        var from = 0
        var search = 0
        while (true) {
            val open = OPEN_TAG.find(text, search) ?: break
            val tag = open.groupValues[1]
            val close = closingTag(text, tag, open.range.last + 1)
            if (close == null) {
                search = open.range.last + 1
                continue
            }
            var before = text.substring(from, open.range.first)
            var lead: String? = null
            LEAD_LINE.find(before)?.let { match ->
                lead = match.groupValues[1]
                before = before.substring(0, match.range.first)
            }
            rest.append(before)
            blocks += Block(tag.lowercase(), attributes(open.groupValues[2]), text.substring(open.range.last + 1, close.first).trim('\n', '\r'), lead)
            from = close.last + 1
            search = from
        }
        if (blocks.isEmpty()) return Split(text, emptyList())
        rest.append(text, from, text.length)
        return Split(rest.toString().replace(BLANK_LINES, "\n\n").trim(), blocks)
    }

    /** [text] without one harness envelope around all of it (oms's `stripSystemWrapperTags`, plus `<irc>`). */
    fun unwrap(text: String): String {
        val trimmed = text.trim()
        val open = OPEN_TAG.find(trimmed)?.takeIf { it.range.first == 0 } ?: return text
        val close = closingTag(trimmed, open.groupValues[1], open.range.last + 1) ?: return text
        if (close.last != trimmed.lastIndex) return text
        return trimmed.substring(open.range.last + 1, close.first).trim()
    }

    /** The first line worth reading as a one-line summary: no tags, fences or Markdown marks; null when none. */
    fun summary(text: String): String? {
        for (raw in text.lineSequence()) {
            val line = raw.trim()
            if (line.isEmpty() || TAG_LINE.matches(line) || RULE_LINE.matches(line)) continue
            val plain = line.replace(MARKDOWN_LEAD, "").replace("**", "").replace("__", "").replace("`", "").trim()
            if (plain.isEmpty()) continue
            return if (plain.length > MAX_SUMMARY) plain.take(MAX_SUMMARY - 1).trimEnd() + "…" else plain
        }
        return null
    }

    /** "System reminder" for `system-reminder`, "Message from Main" for `<irc from="parent" agent="Main">`. */
    fun blockLabel(block: Block): String = when (block.tag) {
        IRC -> (block.attrs["agent"] ?: block.attrs["from"])?.let { "Message from $it" } ?: "Agent message"
        else -> humanize(block.tag)
    }

    /** A harness block of a prompt as a notice row. */
    fun blockNotice(key: String, block: Block): TranscriptItem.Custom {
        val body = HostText.glyphs(block.body)
        return TranscriptItem.Custom(key, block.tag, body, label = HostText.glyphs(blockLabel(block)), summary = summary(body))
    }

    /** A notice row with the label, summary and full text oms's own transcript shows for a displayed custom message. */
    fun customNotice(key: String, customType: String, content: String, details: JsonObject?): TranscriptItem.Custom {
        val body = HostText.glyphs(unwrap(content))
        val face = when {
            customType == ASYNC_RESULT -> asyncResult(details)
            customType == LAUNCH_COMPLETION -> launchCompletion(details)
            customType.startsWith("irc:") -> irc(details)
            customType == ADVISOR -> advisor(details)
            customType == SKILL_PROMPT -> Face("Skill", details?.str("name"))
            else -> null
        }
        val text = face?.text?.let(HostText::glyphs) ?: body
        return TranscriptItem.Custom(
            key = key,
            customType = customType,
            text = text,
            label = HostText.glyphs(face?.label ?: KNOWN_TYPES[customType] ?: humanize(customType)),
            summary = face?.summary?.let { summary(HostText.glyphs(it)) }
                ?: summary(if (customType == SKILL_PROMPT) SKILL_LEAD.replace(text, "") else text),
        )
    }

    /** The draft a skill invocation was typed as (`/skill:name args`), or null without the details to rebuild it. */
    fun skillDraft(details: JsonObject?): String? {
        details ?: return null
        details.str("prompt")?.takeIf(String::isNotBlank)?.let { return it }
        val name = details.str("name")?.takeIf(String::isNotBlank) ?: return null
        return "/skill:$name ${details.str("args").orEmpty()}".trim()
    }

    private class Face(val label: String, val summary: String?, val text: String? = null)

    /** `async-result`: one row per finished job (`AsyncResultBlock` in oms's `async-cards.tsx`). */
    private fun asyncResult(details: JsonObject?): Face? {
        val jobs = details?.arr("jobs")?.mapNotNull { it as? JsonObject }?.takeIf { it.isNotEmpty() }
            ?: details?.takeIf { it.str("jobId") != null }?.let(::listOf)
            ?: return null
        if (jobs.size > 1) {
            val failed = jobs.count { it.str("status") == "failed" }
            val label = "${jobs.size} background jobs finished" + if (failed > 0) " · $failed failed" else ""
            return Face(label, jobs.mapNotNull(::jobName).joinToString(", "))
        }
        val job = jobs.single()
        val label = when (job.str("status")) {
            "failed" -> "Background job failed"
            "cancelled" -> "Background job cancelled"
            else -> "Background job completed"
        }
        return Face(label, listOfNotNull(jobName(job), job.long("durationMs")?.let(::duration)).joinToString(" · "))
    }

    private fun jobName(job: JsonObject): String? =
        (job.str("intent") ?: job.str("label"))?.let(::summary) ?: job.str("jobId")

    /** `launch-completion`: one row per exited supervised process. */
    private fun launchCompletion(details: JsonObject?): Face? {
        val daemon = details?.arr("daemons")?.firstOrNull() as? JsonObject ?: return null
        val exit = daemon.long("exitCode")
        val failed = daemon.str("state") == "failed" || (exit != null && exit != 0L)
        val started = daemon.long("startedAt")
        val exited = daemon.long("exitedAt")
        val facts = listOfNotNull(
            daemon.str("key") ?: daemon.str("name"),
            exit?.let { "exit $it" },
            if (started != null && exited != null) duration(exited - started) else null,
        )
        return Face(if (failed) "Supervised process failed" else "Supervised process completed", facts.joinToString(" · "))
    }

    /** `irc:*`: the sender and the message itself, without the reply instructions around it. */
    private fun irc(details: JsonObject?): Face {
        val from = details?.str("fromLabel")?.takeIf(String::isNotBlank) ?: details?.str("from")
        val message = details?.str("message") ?: details?.str("body")
        return Face(from?.let { "Message from $it" } ?: "Agent message", message, message)
    }

    /** `advisor`: its notes (`details.notes[].note`), not the model-facing `<advisory>` wrapper. */
    private fun advisor(details: JsonObject?): Face? {
        val notes = details?.arr("notes")?.mapNotNull { (it as? JsonObject)?.str("note") }?.takeIf { it.isNotEmpty() } ?: return null
        return Face("Advisor", notes.first(), notes.joinToString("\n\n"))
    }

    private fun duration(ms: Long): String {
        val s = (ms / 1000).coerceAtLeast(0)
        return when {
            s < 60 -> "${s}s"
            s < 3600 -> "${s / 60}m ${s % 60}s"
            else -> "${s / 3600}h ${(s % 3600) / 60}m"
        }
    }

    /** `system-reminder` → "System reminder", `goal-budget-limit` → "Goal budget limit". */
    fun humanize(name: String): String =
        name.replace(SEPARATORS, " ").trim().replaceFirstChar(Char::uppercaseChar).ifEmpty { "Note" }

    private fun closingTag(text: String, tag: String, from: Int): IntRange? {
        val closing = Regex("""</\s*${Regex.escape(tag)}\s*>""", RegexOption.IGNORE_CASE)
        val opening = Regex("""<${Regex.escape(tag)}(?=[\s>])""", RegexOption.IGNORE_CASE)
        var depth = 1
        var at = from
        while (true) {
            val close = closing.find(text, at) ?: return null
            // A nested block of the same tag closes first.
            depth += opening.findAll(text.substring(at, close.range.first)).count()
            if (--depth == 0) return close.range
            at = close.range.last + 1
        }
    }

    private fun attributes(text: String): Map<String, String> =
        ATTRIBUTE.findAll(text).associate { it.groupValues[1].lowercase() to (it.groupValues[2].ifEmpty { it.groupValues[3] }) }

    private const val IRC = "irc"
    private const val ASYNC_RESULT = "async-result"
    private const val LAUNCH_COMPLETION = "launch-completion"
    private const val ADVISOR = "advisor"
    const val SKILL_PROMPT = "skill-prompt"
    private const val MAX_SUMMARY = 200

    /** Names oms's own transcript gives these types (`async-cards.tsx`, `notices.tsx`, `frame.tsx`). */
    private val KNOWN_TYPES = mapOf(
        ASYNC_RESULT to "Background job",
        LAUNCH_COMPLETION to "Supervised process",
        "async-notify" to "Background job output",
        "lsp-late-diagnostic" to "Late diagnostics",
        "handoff" to "Handoff",
        "tan-result" to "Tangent result",
        "background-tan-dispatch" to "Tangent",
        "live-delegation" to "Delegated to agent",
        "collab-entry-too-large" to "Entry omitted",
    )

    /** An opening harness tag: `irc` or `system-*`, with optional attributes. */
    private val OPEN_TAG = Regex("""<(irc|system-[a-z][a-z-]*)((?:\s+[\w-]+(?:\s*=\s*(?:"[^"]*"|'[^']*'))?)*)\s*>""", RegexOption.IGNORE_CASE)
    private val ATTRIBUTE = Regex("""([\w-]+)\s*=\s*(?:"([^"]*)"|'([^']*)')""")

    /** A bracketed line right before a block, such as `[Wait interrupted by message]`. */
    private val LEAD_LINE = Regex("""(?:^|\n)[ \t]*(\[[^\]\n]{1,100}])\s*$""")
    private val BLANK_LINES = Regex("""\n[ \t]*\n(?:[ \t]*\n)+""")
    private val TAG_LINE = Regex("""</?[A-Za-z][\w-]*(?:\s[^>]*)?/?>""")
    private val RULE_LINE = Regex("""(?:```|~~~)\S*|[-*_=]{3,}""")
    private val MARKDOWN_LEAD = Regex("""^(?:#{1,6}\s+|>\s*|[-*+]\s+|\d+[.)]\s+)+""")
    private val SEPARATORS = Regex("""[-_:]+""")

    /** The `[IMPORTANT: User invoked the "x" skill; …]` line that heads a skill prompt. */
    private val SKILL_LEAD = Regex("""^\s*\[[^\]\n]*]\s*""")
}
