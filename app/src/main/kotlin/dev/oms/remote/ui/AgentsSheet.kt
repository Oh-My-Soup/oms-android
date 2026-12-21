package dev.oms.remote.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.oms.remote.protocol.api.AgentInfo

private val StatusOrder = mapOf("running" to 0, "idle" to 1, "parked" to 2, "aborted" to 3)

@Composable
internal fun agentStatusColor(status: String): Color = when (status) {
    "running" -> OmsStyle.status.live
    "idle" -> OmsStyle.colors.textMuted
    "aborted" -> OmsStyle.colors.danger
    else -> OmsStyle.status.parked
}

/** Who opens an agent from where: the hub and the task cards both focus one by id (null = Main). */
@Immutable
internal class AgentLinks(
    /** Subagents by the `task` tool call that started them ([AgentProgressInfo.parentToolCallId]). */
    val byToolCall: Map<String, List<AgentInfo>>,
    val onOpen: (String) -> Unit,
)

/** Provided by the session screen; read by tool steps to list the agents a `task` call started. */
internal val LocalAgentLinks = compositionLocalOf<AgentLinks?> { null }

internal fun agentLinksOf(agents: List<AgentInfo>, onOpen: (String) -> Unit): AgentLinks = AgentLinks(
    byToolCall = agents
        .filter { it.kind != "main" && it.progress?.parentToolCallId != null }
        .groupBy { it.progress!!.parentToolCallId!! },
    onOpen = onOpen,
)

/** "scout · running · 2m · 14k tok": the line under an agent's name. */
internal fun agentMeta(agent: AgentInfo, nowMs: Long = System.currentTimeMillis()): String {
    val p = agent.progress
    return listOfNotNull(
        p?.agentType?.takeIf { it.isNotBlank() },
        agent.status,
        p?.durationMs?.takeIf { it > 0 }?.let(::formatDuration)
            ?: agent.lastActivityMs?.let { relativeTime(it, nowMs) },
        p?.tokens?.takeIf { it > 0 }?.let { "${formatTokens(it)} tok" },
    ).joinToString(" · ")
}

/**
 * The agents hub: Main first, then every subagent with what it is doing. A row opens that agent's
 * chat ([onFocus]); null focuses Main again.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AgentsSheet(
    agents: List<AgentInfo>,
    focusedId: String?,
    mainBusy: Boolean,
    onDismiss: () -> Unit,
    onFocus: (String?) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val colors = OmsStyle.colors
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = OmsShapes.sheet,
        containerColor = colors.elevated,
        contentColor = colors.text,
        tonalElevation = 0.dp,
        scrimColor = colors.scrim,
        dragHandle = { SheetDragHandle() },
    ) {
        AgentsList(agents, focusedId, mainBusy, onFocus)
    }
}

/** The drag handle of every sheet: a 36×4 pill in `textDisabled` with 10dp vertical padding. */
@Composable
internal fun SheetDragHandle(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .padding(vertical = 10.dp)
            .semantics { contentDescription = "Drag handle" },
    ) {
        Box(
            Modifier
                .size(width = 36.dp, height = 4.dp)
                .background(OmsStyle.colors.textDisabled, CircleShape),
        )
    }
}

/** Sheet body; separate from [AgentsSheet] so it can be previewed. */
@Composable
internal fun AgentsList(
    agents: List<AgentInfo>,
    focusedId: String?,
    mainBusy: Boolean,
    onFocus: (String?) -> Unit,
) {
    val colors = OmsStyle.colors
    val subs = remember(agents) {
        agents.filter { it.kind != "main" }.sortedWith(
            compareBy<AgentInfo> { StatusOrder[it.status] ?: 9 }.thenByDescending { it.lastActivityMs ?: 0L },
        )
    }
    val running = subs.count { it.status == "running" }
    LazyColumn(
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 0.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        item(key = "__header") {
            Column(
                modifier = Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text("Agents", style = MaterialTheme.typography.titleLarge, color = colors.text)
                Text(
                    text = when {
                        subs.isEmpty() -> "No subagents yet"
                        running > 0 -> "$running running · ${subs.size} total"
                        else -> pluralize(subs.size, "subagent")
                    },
                    style = OmsStyle.caption,
                    color = colors.textMuted,
                )
            }
        }
        item(key = "__main") {
            HubRow(
                name = "Main",
                meta = if (mainBusy) "this session · working" else "this session",
                detail = null,
                status = if (mainBusy) "running" else "idle",
                selected = focusedId == null,
                onClick = { onFocus(null) },
            )
        }
        if (subs.isNotEmpty()) {
            item(key = "__subs") {
                Text(
                    "Subagents",
                    style = OmsStyle.caption,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textFaint,
                    modifier = Modifier.padding(start = 8.dp, top = 12.dp, bottom = 4.dp),
                )
            }
        }
        items(subs, key = { it.id }) { agent ->
            val a = rememberEqual(agent)
            val p = a.progress
            val doing = when {
                a.status == "running" && !p?.currentTool.isNullOrBlank() ->
                    listOfNotNull(p?.currentTool, p?.lastIntent?.takeIf { it.isNotBlank() }).joinToString(" · ")
                else -> p?.task?.takeIf { it.isNotBlank() } ?: p?.lastIntent
            }
            HubRow(
                name = a.displayName,
                meta = agentMeta(a),
                detail = doing,
                status = a.status,
                selected = focusedId == a.id,
                onClick = { onFocus(a.id) },
            )
        }
    }
}

@Composable
private fun HubRow(
    name: String,
    meta: String,
    detail: String?,
    status: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = OmsStyle.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(OmsShapes.md)
            .background(if (selected) agentCardFill() else Color.Transparent)
            .clickable(onClickLabel = "Open $name", role = Role.Button, onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(start = 12.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        StatusDot(
            color = agentStatusColor(status),
            pulsing = status == "running",
            modifier = Modifier.semantics { contentDescription = "Status $status" },
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    name,
                    style = OmsStyle.label,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (selected) {
                    Text("viewing", style = OmsStyle.caption, color = colors.textFaint)
                }
            }
            Text(meta, style = OmsStyle.caption, color = colors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!detail.isNullOrBlank()) {
                Text(
                    cleanTerminalText(detail),
                    style = OmsStyle.caption,
                    color = colors.textFaint,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.liveShimmer(status == "running"),
                )
            }
        }
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = colors.textFaint,
            modifier = Modifier.size(20.dp),
        )
    }
}

/** One subagent under the `task` card that started it: dot, name, what it does now; opens its chat. */
@Composable
internal fun TaskAgentRow(agent: AgentInfo, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val colors = OmsStyle.colors
    val p = agent.progress
    val running = agent.status == "running"
    val doing = when {
        running && !p?.currentTool.isNullOrBlank() -> listOfNotNull(p?.currentTool, p?.lastIntent).joinToString(" · ")
        running -> "working"
        else -> agentMeta(agent)
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(OmsShapes.sm)
            .clickable(onClickLabel = "Open ${agent.displayName}", role = Role.Button, onClick = onOpen)
            .heightIn(min = 40.dp)
            .padding(start = 4.dp, end = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        StatusDot(color = agentStatusColor(agent.status), pulsing = running)
        Text(
            agent.displayName,
            style = OmsStyle.label,
            fontWeight = FontWeight.Medium,
            color = colors.text,
            maxLines = 1,
        )
        Text(
            cleanTerminalText(doing),
            style = OmsStyle.caption,
            color = colors.textFaint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).liveShimmer(running),
        )
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = colors.textFaint,
            modifier = Modifier.size(18.dp),
        )
    }
}

/** An 8dp status dot; a running agent's dot pulses (alpha only, in the draw phase). */
@Composable
internal fun StatusDot(color: Color, pulsing: Boolean, modifier: Modifier = Modifier) {
    val alpha = if (pulsing) {
        val transition = rememberInfiniteTransition(label = "agent-dot")
        transition.animateFloat(
            initialValue = 1f,
            targetValue = 0.35f,
            animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Reverse),
            label = "agent-dot-alpha",
        )
    } else {
        null
    }
    Box(
        modifier
            .size(8.dp)
            .graphicsLayer { this.alpha = alpha?.value ?: 1f }
            .background(color, CircleShape),
    )
}

/** The selected row's fill on the `elevated` sheet. */
@Composable
@ReadOnlyComposable
private fun agentCardFill(): Color = OmsStyle.colors.raisedOnElevated
