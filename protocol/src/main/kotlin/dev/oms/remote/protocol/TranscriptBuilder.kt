package dev.oms.remote.protocol

import dev.oms.remote.protocol.api.AssistantBlock
import dev.oms.remote.protocol.api.HostText
import dev.oms.remote.protocol.api.MarkerKind
import dev.oms.remote.protocol.api.ModelName
import dev.oms.remote.protocol.api.TranscriptItem
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** The in-flight assistant message (spec 6). [key] stays constant for one streamed message. */
internal data class StreamGhost(val key: String, val message: JsonObject, val done: Boolean)

/**
 * Turns session entries plus live state into [TranscriptItem]s following collab-web's
 * `Transcript.tsx` (spec 8). Committed rows and the live tail are built separately so a stream
 * delta only rebuilds the tail.
 */
internal class TranscriptBuilder {
    class Committed(
        val items: List<TranscriptItem>,
        /** toolCallId → toolResult message, for results in the window. */
        val results: Map<String, JsonObject>,
        /** Ids of tool calls in committed assistant messages. */
        val callIds: Set<String>,
    )

    private val tools = ToolViews()

    fun committed(entries: List<JsonObject>, active: Map<String, ActiveTool>, working: Boolean): Committed {
        val results = HashMap<String, JsonObject>()
        val callIds = HashSet<String>()
        var lastAssistant = -1
        entries.forEachIndexed { index, entry ->
            val message = entry.entryMessage() ?: return@forEachIndexed
            when (message.str("role")) {
                "toolResult" -> message.str("toolCallId")?.let { results[it] = message }
                "assistant" -> {
                    lastAssistant = index
                    callIds.addAll(message.toolCallIds())
                }
            }
        }
        val items = ArrayList<TranscriptItem>(entries.size)
        entries.forEachIndexed { index, entry ->
            // Calls of the newest assistant message may still be about to run while the agent works.
            val expectRun = working && index == lastAssistant
            entryItems(entry, results, callIds, active, expectRun, items)
        }
        return Committed(items, results, callIds)
    }

    /** The stream ghost followed by active tools no loaded call refers to. */
    fun live(committed: Committed, ghost: StreamGhost?, active: Map<String, ActiveTool>, working: Boolean): List<TranscriptItem> {
        val items = ArrayList<TranscriptItem>()
        val ghostCalls = ghost?.message?.toolCallIds()?.toSet().orEmpty()
        if (ghost != null) {
            val message = ghost.message
            val error = if (ghost.done) message.str("errorMessage") else null
            items += TranscriptItem.Assistant(
                key = ghost.key,
                blocks = blocks(message, committed.results, active, expectRun = !ghost.done || working, committed = false),
                streaming = true,
                stopReason = if (ghost.done) message.str("stopReason") else null,
                errorMessage = error?.let(::errorMessage),
                errorDetail = error?.let(::errorDetail),
            )
        }
        for (tool in active.values) {
            if (tool.toolCallId in committed.callIds || tool.toolCallId in ghostCalls) continue
            items += TranscriptItem.Tool(
                key = "tool:${tool.toolCallId}",
                call = tools.view(tool.toolCallId, tool.toolName, tool.args, tool.intent, null, tool, expectRun = true, committed = false),
            )
        }
        return items
    }

    private fun entryItems(
        entry: JsonObject,
        results: Map<String, JsonObject>,
        callIds: Set<String>,
        active: Map<String, ActiveTool>,
        expectRun: Boolean,
        out: MutableList<TranscriptItem>,
    ) {
        val key = entry.entryId()
        when (entry.str("type")) {
            "message" -> {
                val message = entry.obj("message") ?: return
                if (message.str("role") == "user") {
                    promptItems(key, message, out)
                } else {
                    messageItem(key, message, results, callIds, active, expectRun)?.let(out::add)
                }
            }
            "custom_message" -> customItems(key, entry, out)
            else -> markerItem(key, entry)?.let(out::add)
        }
    }

    private fun markerItem(key: String, entry: JsonObject): TranscriptItem? = when (entry.str("type")) {
        "compaction" -> TranscriptItem.Marker(
            key,
            MarkerKind.Compaction,
            "context compacted · ${formatTokens(entry.long("tokensBefore"))} tokens",
        )
        "branch_summary" -> TranscriptItem.Marker(key, MarkerKind.BranchSummary, "branch summary")
        "model_change" -> TranscriptItem.Marker(key, MarkerKind.ModelChange, "model → ${ModelName.short(entry.str("model")).orEmpty()}")
        "thinking_level_change" -> TranscriptItem.Marker(
            key,
            MarkerKind.ThinkingChange,
            "thinking → ${entry.str("thinkingLevel") ?: "off"}",
        )
        else -> null
    }

    private fun messageItem(
        key: String,
        message: JsonObject,
        results: Map<String, JsonObject>,
        callIds: Set<String>,
        active: Map<String, ActiveTool>,
        expectRun: Boolean,
    ): TranscriptItem? = when (message.str("role")) {
        "assistant" -> {
            val stopReason = message.str("stopReason")
            val failed = stopReason == "error" || stopReason == "aborted"
            val blocks = blocks(message, results, active, expectRun = expectRun && !failed, committed = true)
            val error = message.str("errorMessage")
            if (blocks.isEmpty() && !failed) {
                null
            } else {
                TranscriptItem.Assistant(
                    key,
                    blocks,
                    stopReason = stopReason,
                    errorMessage = error?.let(::errorMessage),
                    errorDetail = error?.let(::errorDetail),
                )
            }
        }
        "toolResult" -> {
            if (message.str("toolCallId") in callIds) null else TranscriptItem.Tool(key, tools.orphanResult(message))
        }
        else -> null
    }

    /**
     * A prompt row, unless oms wrote it: a parent agent's message (`parentIrc`) or a `synthetic`
     * prompt becomes a notice, and harness blocks in a prompt become notices after what the user
     * typed, which stays as it was.
     */
    private fun promptItems(key: String, message: JsonObject, out: MutableList<TranscriptItem>) {
        val content = message["content"]
        val text = Content.text(content, PARAGRAPH)
        val images = Content.imageCount(content)
        val parent = message.obj("parentIrc")
        val parentBody = parent?.str("body")
        if (parentBody != null) {
            val from = parent.str("from")?.takeIf(String::isNotBlank)
            val body = HostText.glyphs(parentBody)
            val label = from?.let { "Message from $it" } ?: "Agent message"
            out += TranscriptItem.Custom(key, "irc", body, label = HostText.glyphs(label), summary = InjectedText.summary(body))
            return
        }
        if (message.bool("synthetic") == true) {
            val body = HostText.glyphs(InjectedText.unwrap(text))
            out += TranscriptItem.Custom(key, SYNTHETIC, body, label = "Synthetic input", summary = InjectedText.summary(body))
            return
        }
        val split = InjectedText.split(text)
        if (split.text.isNotBlank() || images > 0 || split.blocks.isEmpty()) {
            out += TranscriptItem.User(key = key, text = HostText.glyphs(split.text), imageCount = images)
        }
        split.blocks.forEachIndexed { index, block -> out += InjectedText.blockNotice("$key:$index", block) }
    }

    private fun customItems(key: String, entry: JsonObject, out: MutableList<TranscriptItem>) {
        val content = entry["content"]
        val customType = entry.str("customType").orEmpty()
        val details = entry.obj("details")
        if (customType == COLLAB_PROMPT) {
            out += TranscriptItem.User(
                key = key,
                text = HostText.glyphs(Content.text(content, PARAGRAPH)),
                imageCount = Content.imageCount(content),
                from = details?.str("from") ?: "guest",
            )
            return
        }
        if (entry.bool("display") != true) return
        val text = Content.text(content, PARAGRAPH)
        // A skill the user invoked: their draft as a prompt, the skill's text behind a notice.
        val draft = if (customType == InjectedText.SKILL_PROMPT) InjectedText.skillDraft(details) else null
        if (draft != null) {
            out += TranscriptItem.User(key = key, text = HostText.glyphs(draft), imageCount = Content.imageCount(content))
            out += InjectedText.customNotice("$key:skill", customType, text, details)
            return
        }
        out += InjectedText.customNotice(key, customType, text, details)
    }

    /** The human message of a failed turn's error. */
    private fun errorMessage(raw: String): String = HostText.glyphs(HostText.errorSummary(raw))

    /** The host's full error text, when [errorMessage] cut it down. */
    private fun errorDetail(raw: String): String? =
        raw.trim().takeIf { it.isNotEmpty() && HostText.errorSummary(it) != it }?.let(HostText::glyphs)

    private fun blocks(
        message: JsonObject,
        results: Map<String, JsonObject>,
        active: Map<String, ActiveTool>,
        expectRun: Boolean,
        committed: Boolean,
    ): List<AssistantBlock> {
        val content = message.arr("content") ?: return emptyList()
        val blocks = ArrayList<AssistantBlock>(content.size)
        for (element in content) {
            if (element is JsonPrimitive) {
                // Elision marker left by host-side shrinking (spec 9.2).
                if (element.isString) blocks += AssistantBlock.Text(HostText.glyphs(element.content))
                continue
            }
            val block = element as? JsonObject ?: continue
            when (block.str("type")) {
                "text" -> block.str("text")?.takeIf(String::isNotBlank)?.let { blocks += AssistantBlock.Text(HostText.glyphs(it)) }
                "thinking" -> block.str("thinking")?.takeIf(String::isNotBlank)?.let { blocks += AssistantBlock.Thinking(HostText.glyphs(it)) }
                "redactedThinking" -> blocks += AssistantBlock.Thinking("", redacted = true)
                "toolCall" -> {
                    val id = block.str("id") ?: continue
                    blocks += AssistantBlock.Tool(
                        tools.view(
                            toolCallId = id,
                            name = block.str("name") ?: "tool",
                            args = block["arguments"],
                            blockIntent = block.str("intent"),
                            result = results[id],
                            active = active[id],
                            expectRun = expectRun,
                            committed = committed,
                        ),
                    )
                }
            }
        }
        return blocks
    }

    private companion object {
        const val COLLAB_PROMPT = "collab-prompt"
        const val SYNTHETIC = "synthetic"
        const val PARAGRAPH = "\n\n"
    }
}
