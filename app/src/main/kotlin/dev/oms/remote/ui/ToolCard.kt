package dev.oms.remote.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.oms.remote.protocol.api.ToolCallView
import dev.oms.remote.protocol.api.ToolStatus

/*
 * Tool calls render as quiet one-line "steps" on a thin timeline instead of bordered cards:
 * [16dp icon column] 10dp [name + summary, one line] [intent caption]. Tapping a step reveals
 * its arguments and output inline. Within an assistant message, runs of three or more finished
 * steps fold into one "Used N tools" row.
 */

private const val CollapsedLines = 12
private const val ExpandedLines = 400
private const val CollapsedLineChars = 400
private const val ExpandedLineChars = 4_000
private const val ExpandedMaxChars = 80_000

/** Width of the leading icon column; the timeline runs through its center. */
internal val StepIconColumn = 16.dp

/** Gap between the icon column and the step text. */
private val StepIconGap = 10.dp

/** Start inset of text and details under a step (aligned with the step title). */
internal val StepTextInset = StepIconColumn + StepIconGap

private val StepPadV = 8.dp
private val StepLineHeight = 20.dp
private val StepIconSize = 16.dp
private val StepMinHeight = 36.dp

/** Folding a run of finished tools needs at least this many steps. */
private const val GroupMinSize = 3

/** Expand/collapse motion shared by steps, groups and thinking (no bounce, M3 stiffness). */
internal val ExpandEnter: EnterTransition = expandVertically(spring(1f, 1400f)) + fadeIn(spring(1f, 1600f))
internal val ExpandExit: ExitTransition = shrinkVertically(spring(1f, 1400f)) + fadeOut(spring(1f, 3800f))

/** One display row of a tool run: a single step or a folded group of finished steps. */
@Immutable
internal sealed interface ToolStepPlan {
    data class Single(val call: ToolCallView) : ToolStepPlan
    data class Group(val calls: List<ToolCallView>) : ToolStepPlan
}

/**
 * Folds runs of [GroupMinSize]+ consecutive finished calls into groups. Running calls always stay
 * individual; with [keepOpen] (the live tail of a streaming message) nothing is folded.
 */
internal fun planToolSteps(
    calls: List<ToolCallView>,
    keepOpen: Boolean,
    /** Calls that stay unfolded, like running ones: `task` calls with live agent rows under them. */
    pinned: Set<String> = emptySet(),
): List<ToolStepPlan> {
    if (keepOpen || calls.size < GroupMinSize) return calls.map { ToolStepPlan.Single(it) }
    val out = ArrayList<ToolStepPlan>()
    val run = ArrayList<ToolCallView>()
    fun flush() {
        if (run.size >= GroupMinSize) {
            out += ToolStepPlan.Group(run.toList())
        } else {
            run.forEach { out += ToolStepPlan.Single(it) }
        }
        run.clear()
    }
    for (call in calls) {
        if (call.status == ToolStatus.Running || call.toolCallId in pinned) {
            flush()
            out += ToolStepPlan.Single(call)
        } else {
            run += call
        }
    }
    flush()
    return out
}

/**
 * A run of consecutive tool calls inside one assistant message, drawn as steps on one timeline.
 * [live] marks the run as the still-streaming tail of its message (kept unfolded).
 * [initiallyExpanded] opens folded groups on first show (previews and screenshots).
 */
@Composable
internal fun ToolSteps(
    calls: List<ToolCallView>,
    modifier: Modifier = Modifier,
    live: Boolean = false,
    initiallyExpanded: Boolean = false,
) {
    val links = LocalAgentLinks.current
    val pinned = remember(calls, links) {
        links?.byToolCall?.keys?.let { ids -> calls.mapNotNull { c -> c.toolCallId.takeIf { it in ids } }.toSet() }.orEmpty()
    }
    val plan = remember(calls, live, pinned) { planToolSteps(calls, live, pinned) }
    Column(modifier.fillMaxWidth()) {
        plan.forEachIndexed { index, step ->
            val top = index > 0
            val bottom = index < plan.lastIndex
            when (step) {
                is ToolStepPlan.Single -> key(step.call.toolCallId) {
                    ToolStep(step.call, connectTop = top, connectBottom = bottom)
                }
                is ToolStepPlan.Group -> key("group:" + step.calls.first().toolCallId) {
                    ToolGroup(step.calls, connectTop = top, connectBottom = bottom, initiallyExpanded = initiallyExpanded)
                }
            }
        }
    }
}

/** One tool call as a standalone step row (orphan results and active tools outside a message). */
@Composable
internal fun ToolCard(call: ToolCallView, modifier: Modifier = Modifier, initiallyExpanded: Boolean = false) {
    ToolStep(call, connectTop = false, connectBottom = false, modifier = modifier, initiallyExpanded = initiallyExpanded)
}

/** Draws the step timeline through the icon column, broken by a 2dp gap around the icon. */
private fun Modifier.stepTimeline(top: Boolean, bottom: Boolean, color: Color): Modifier =
    if (!top && !bottom) {
        this
    } else {
        drawBehind {
            val center = (StepIconColumn / 2).toPx()
            val x = if (layoutDirection == LayoutDirection.Rtl) size.width - center else center
            val stroke = 1.dp.toPx()
            val iconTop = (StepPadV + (StepLineHeight - StepIconSize) / 2).toPx()
            val iconBottom = iconTop + StepIconSize.toPx()
            val gap = 2.dp.toPx()
            if (top) drawLine(color, Offset(x, 0f), Offset(x, iconTop - gap), stroke)
            if (bottom) drawLine(color, Offset(x, iconBottom + gap), Offset(x, size.height), stroke)
        }
    }

/**
 * Shared step row: icon column, a one-line [title] (ellipsized), an optional [caption] line and
 * an optional [trailing] slot. The whole row toggles on click.
 */
@Composable
private fun StepRow(
    title: AnnotatedString,
    onClick: () -> Unit,
    clickLabel: String,
    leading: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    caption: String? = null,
    shimmer: Boolean = false,
    afterTitle: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val colors = OmsStyle.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = StepMinHeight)
            .clip(OmsShapes.sm)
            .clickable(onClickLabel = clickLabel, role = Role.Button, onClick = onClick)
            .padding(top = StepPadV, bottom = StepPadV, end = 4.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier.width(StepIconColumn).height(StepLineHeight),
            contentAlignment = Alignment.Center,
        ) { leading() }
        Spacer(Modifier.width(StepIconGap))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    style = OmsStyle.label,
                    color = colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false).liveShimmer(shimmer),
                )
                afterTitle?.invoke()
            }
            if (!caption.isNullOrBlank()) {
                Text(
                    text = caption,
                    style = OmsStyle.caption,
                    color = colors.textFaint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            Box(Modifier.height(StepLineHeight), contentAlignment = Alignment.Center) { trailing() }
        }
    }
}

@Composable
private fun stepTitle(name: String, detail: String): AnnotatedString {
    val colors = OmsStyle.colors
    val mono = OmsStyle.monoSmall
    return remember(name, detail, colors) {
        buildAnnotatedString {
            withStyle(SpanStyle(fontWeight = FontWeight.Medium, color = colors.textMuted)) { append(name) }
            if (detail.isNotBlank()) {
                append("  ")
                withStyle(
                    SpanStyle(
                        fontFamily = mono.fontFamily,
                        fontSize = mono.fontSize,
                        color = colors.textFaint,
                    ),
                ) { append(detail) }
            }
        }
    }
}

@Composable
private fun FailedTag(text: String) {
    val danger = OmsStyle.colors.danger
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = Icons.Outlined.ErrorOutline,
            contentDescription = null,
            tint = danger,
            modifier = Modifier.size(12.dp),
        )
        Spacer(Modifier.width(4.dp))
        Text(text, style = OmsStyle.caption, color = danger, maxLines = 1)
    }
}

@Composable
private fun ToolStep(
    call: ToolCallView,
    connectTop: Boolean,
    connectBottom: Boolean,
    modifier: Modifier = Modifier,
    initiallyExpanded: Boolean = false,
) {
    var expanded by rememberSaveable(call.toolCallId) { mutableStateOf(initiallyExpanded) }
    val colors = OmsStyle.colors
    val running = call.status == ToolStatus.Running
    val failed = call.status == ToolStatus.Error
    val summary = remember(call.summary) { call.summary.lineSequence().firstOrNull().orEmpty().trim() }
    Column(modifier.fillMaxWidth().stepTimeline(connectTop, connectBottom, colors.divider)) {
        StepRow(
            title = stepTitle(call.name, summary),
            onClick = { expanded = !expanded },
            clickLabel = if (expanded) "Collapse tool call" else "Expand tool call",
            caption = call.intent,
            shimmer = running,
            modifier = Modifier.semantics {
                when (call.status) {
                    ToolStatus.Running -> stateDescription = "Running"
                    ToolStatus.Done -> stateDescription = "Done"
                    ToolStatus.Error -> stateDescription = "Failed"
                    ToolStatus.Unknown -> Unit
                }
            },
            leading = {
                if (running) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp).semantics { contentDescription = "Running" },
                        color = colors.textMuted,
                        strokeWidth = 1.5.dp,
                    )
                } else {
                    Icon(
                        imageVector = toolIcon(call.name),
                        contentDescription = null,
                        tint = colors.textFaint,
                        modifier = Modifier.size(StepIconSize),
                    )
                }
            },
            trailing = if (failed) ({ FailedTag("failed") }) else null,
        )
        AnimatedVisibility(visible = expanded, enter = ExpandEnter, exit = ExpandExit) {
            ToolDetails(call, Modifier.padding(start = StepTextInset, bottom = 10.dp))
        }
        // The subagents this call started, live; each opens its own chat.
        val links = LocalAgentLinks.current
        val started = links?.byToolCall?.get(call.toolCallId).orEmpty()
        if (links != null && started.isNotEmpty()) {
            Column(Modifier.padding(start = StepTextInset - 4.dp, bottom = 4.dp)) {
                started.forEach { agent ->
                    key(agent.id) { TaskAgentRow(agent, onOpen = { links.onOpen(agent.id) }) }
                }
            }
        }
    }
}

/** "Used N tools" summary row; tap to reveal the individual steps (each still expandable). */
@Composable
private fun ToolGroup(
    calls: List<ToolCallView>,
    connectTop: Boolean,
    connectBottom: Boolean,
    initiallyExpanded: Boolean,
) {
    var expanded by rememberSaveable(calls.first().toolCallId) { mutableStateOf(initiallyExpanded) }
    val visible = remember { MutableTransitionState(expanded) }
    val colors = OmsStyle.colors
    val chevronTurn = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
    val names = remember(calls) { toolNamesSummary(calls.map { it.name }) }
    val failures = remember(calls) { calls.count { it.status == ToolStatus.Error } }
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 90f else 0f,
        animationSpec = spring(1f, Spring.StiffnessMedium),
        label = "group-chevron",
    )
    Column(Modifier.fillMaxWidth()) {
        StepRow(
            title = stepTitle("Used ${pluralize(calls.size, "tool")}", names),
            onClick = {
                expanded = !expanded
                visible.targetState = expanded
            },
            clickLabel = if (expanded) "Collapse tool steps" else "Expand tool steps",
            // The connector into the first step stays while the steps animate out.
            modifier = Modifier.stepTimeline(
                top = connectTop,
                bottom = connectBottom || visible.currentState || visible.targetState,
                color = colors.divider,
            ),
            leading = {
                Icon(
                    imageVector = Icons.Outlined.Layers,
                    contentDescription = null,
                    tint = colors.textFaint,
                    modifier = Modifier.size(StepIconSize),
                )
            },
            afterTitle = {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                    contentDescription = null,
                    tint = colors.textFaint,
                    modifier = Modifier
                        .padding(start = 2.dp)
                        .size(16.dp)
                        .graphicsLayer { rotationZ = rotation * chevronTurn },
                )
            },
            trailing = if (failures > 0) ({ FailedTag("$failures failed") }) else null,
        )
        AnimatedVisibility(visibleState = visible, enter = ExpandEnter, exit = ExpandExit) {
            Column(Modifier.fillMaxWidth()) {
                calls.forEachIndexed { index, call ->
                    key(call.toolCallId) {
                        ToolStep(
                            call = call,
                            connectTop = true,
                            connectBottom = index < calls.lastIndex || connectBottom,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun ToolStatusIndicator(status: ToolStatus, size: Dp = 18.dp) {
    val colors = OmsStyle.colors
    when (status) {
        ToolStatus.Running -> CircularProgressIndicator(
            modifier = Modifier.size(size).semantics { contentDescription = "Running" },
            color = colors.textMuted,
            strokeWidth = 1.5.dp,
        )
        ToolStatus.Done -> Icon(
            imageVector = Icons.Filled.CheckCircle,
            contentDescription = "Done",
            tint = colors.accent,
            modifier = Modifier.size(size),
        )
        ToolStatus.Error -> Icon(
            imageVector = Icons.Filled.Cancel,
            contentDescription = "Failed",
            tint = colors.danger,
            modifier = Modifier.size(size),
        )
        ToolStatus.Unknown -> Unit
    }
}

@Composable
private fun ToolDetails(call: ToolCallView, modifier: Modifier = Modifier) {
    val colors = OmsStyle.colors
    Column(
        modifier = modifier.fillMaxWidth().padding(top = 2.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        val args = call.argsJson.trim()
        if (args.isNotEmpty() && args != "{}") {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SectionLabel("Arguments")
                MonoBlock(args)
            }
        }
        val output = call.output
        when {
            call.resultMissing -> Text(
                text = "Result not on this page",
                style = OmsStyle.caption,
                fontStyle = FontStyle.Italic,
                color = colors.textFaint,
            )
            output != null -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SectionLabel(
                    when (call.status) {
                        ToolStatus.Error -> "Error"
                        ToolStatus.Running -> "Output (live)"
                        else -> "Output"
                    },
                )
                if (output.isBlank()) {
                    Text(text = "(no output)", style = OmsStyle.mono, color = colors.textFaint)
                } else {
                    MonoBlock(output, isError = call.status == ToolStatus.Error)
                }
            }
            call.status == ToolStatus.Running -> Text(
                text = "Waiting for output…",
                style = OmsStyle.caption,
                color = colors.textFaint,
            )
        }
        if (call.imageCount > 0) ImagesLabel(call.imageCount)
    }
}

/** Small section heading inside tool details ("Arguments", "Output"). */
@Composable
internal fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = OmsStyle.caption,
        color = OmsStyle.colors.textFaint,
        modifier = modifier,
    )
}

@Composable
internal fun ImagesLabel(count: Int, modifier: Modifier = Modifier, color: Color = OmsStyle.colors.textMuted) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            imageVector = Icons.Outlined.Image,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(14.dp),
        )
        Text(pluralize(count, "image"), style = OmsStyle.caption, color = color)
    }
}

/**
 * Monospace text block that scrolls horizontally (no soft wrap). Shows the first
 * [CollapsedLines] lines with a "Show more" toggle; very large text is clipped.
 */
@Composable
internal fun MonoBlock(text: String, isError: Boolean = false, modifier: Modifier = Modifier) {
    var showAll by rememberSaveable { mutableStateOf(false) }
    val cleaned = remember(text) { cleanTerminalText(text.trimEnd()) }
    val collapsed = remember(cleaned) { clipText(cleaned, CollapsedLines, CollapsedLineChars, Int.MAX_VALUE) }
    val shown = if (showAll) {
        remember(cleaned) { clipText(cleaned, ExpandedLines, ExpandedLineChars, ExpandedMaxChars) }
    } else {
        collapsed
    }
    val colors = OmsStyle.colors
    Column(
        modifier
            .fillMaxWidth()
            .clip(OmsShapes.md)
            .background(colors.sunken)
            .border(1.dp, colors.hairline, OmsShapes.md),
    ) {
        SelectionContainer {
            Box(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                Text(
                    text = shown.text,
                    style = OmsStyle.mono,
                    color = if (isError) colors.danger else colors.text,
                    softWrap = false,
                )
            }
        }
        if (showAll && shown.hiddenLines > 0) {
            Text(
                text = "… ${pluralize(shown.hiddenLines, "more line")} not shown",
                style = OmsStyle.caption,
                color = colors.textFaint,
                modifier = Modifier.padding(horizontal = 12.dp),
            )
        }
        if (collapsed.truncated) {
            TextButton(
                onClick = { showAll = !showAll },
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                modifier = Modifier.heightIn(min = 36.dp),
            ) {
                Text(
                    text = when {
                        showAll -> "Show less"
                        collapsed.hiddenLines > 0 -> "Show more (${pluralize(collapsed.hiddenLines, "line")})"
                        else -> "Show more"
                    },
                    style = OmsStyle.label,
                    fontWeight = FontWeight.Medium,
                    color = colors.textMuted,
                )
            }
        }
    }
}

/** Monospace box with its own vertical and horizontal scroll, capped at [maxHeight] (approval bodies). */
@Composable
internal fun ScrollableMonoBox(text: String, maxHeight: Dp, modifier: Modifier = Modifier) {
    val cleaned = remember(text) {
        clipText(cleanTerminalText(text), ExpandedLines, ExpandedLineChars, ExpandedMaxChars).text
    }
    val colors = OmsStyle.colors
    Box(
        modifier
            .fillMaxWidth()
            .clip(OmsShapes.md)
            .background(colors.sunken)
            .border(1.dp, colors.hairline, OmsShapes.md),
    ) {
        SelectionContainer {
            Box(
                Modifier
                    .heightIn(max = maxHeight)
                    .verticalScroll(rememberScrollState())
                    .horizontalScroll(rememberScrollState())
                    .padding(12.dp),
            ) {
                Text(
                    text = cleaned,
                    style = OmsStyle.mono,
                    color = colors.text,
                    softWrap = false,
                )
            }
        }
    }
}
