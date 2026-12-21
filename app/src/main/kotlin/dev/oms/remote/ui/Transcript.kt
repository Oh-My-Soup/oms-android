package dev.oms.remote.ui

import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.CallSplit
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mikepenz.markdown.compose.components.markdownComponents
import com.mikepenz.markdown.compose.elements.MarkdownCodeBlock
import com.mikepenz.markdown.compose.elements.MarkdownCodeFence
import com.mikepenz.markdown.compose.extendedspans.ExtendedSpans
import com.mikepenz.markdown.compose.extendedspans.RoundedCornerSpanPainter
import com.mikepenz.markdown.m3.Markdown
import com.mikepenz.markdown.m3.markdownColor
import com.mikepenz.markdown.m3.markdownTypography
import com.mikepenz.markdown.model.markdownExtendedSpans
import com.mikepenz.markdown.model.markdownPadding
import com.mikepenz.markdown.model.rememberMarkdownState
import dev.oms.remote.protocol.api.AssistantBlock
import dev.oms.remote.protocol.api.MarkerKind
import dev.oms.remote.protocol.api.Phase
import dev.oms.remote.protocol.api.ToolCallView
import dev.oms.remote.protocol.api.TranscriptItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.max

private const val OlderKey = "__older__"
private const val WorkingKey = "__working__"

/** Gap between transcript rows. */
private val ItemGap = 16.dp

/** Edge fades drawn over the list: content fades out under the top bar and the composer. */
private val TopFade = 12.dp
private val BottomFade = 20.dp

private fun contentTypeOf(item: TranscriptItem): String = when (item) {
    is TranscriptItem.User -> "user"
    is TranscriptItem.Assistant -> "assistant"
    is TranscriptItem.Tool -> "tool"
    is TranscriptItem.Custom -> "custom"
    is TranscriptItem.Marker -> "marker"
}

private data class EndProbe(val count: Int, val lastIndex: Int, val lastEnd: Int, val viewportEnd: Int)

/** Scrolls so the end of the last item sits at the bottom of the viewport. */
private suspend fun LazyListState.snapToEnd() {
    val count = layoutInfo.totalItemsCount
    if (count == 0) return
    if (layoutInfo.visibleItemsInfo.lastOrNull()?.index != count - 1) scrollToItem(count - 1)
    val info = layoutInfo
    val last = info.visibleItemsInfo.lastOrNull() ?: return
    if (last.index != count - 1) return
    val overflow = last.offset + last.size - (info.viewportEndOffset - info.afterContentPadding)
    if (overflow > 0) scrollBy(overflow.toFloat())
}

/**
 * The transcript. Sticks to the bottom while the user is at the bottom; once they scroll up it
 * stays put and offers a "jump to latest" button.
 */
@Composable
internal fun Transcript(
    items: List<TranscriptItem>,
    hasOlder: Boolean,
    loadingOlder: Boolean,
    showWorking: Boolean,
    aborting: Boolean,
    phase: Phase,
    onLoadOlder: () -> Unit,
    modifier: Modifier = Modifier,
    /** Offers "Rewind to here" on each prompt; null when this guest cannot rewind the host. */
    onRewind: ((TranscriptItem.User) -> Unit)? = null,
    /** The agent is working: the jump-to-latest button wears a rotating ring. */
    isStreaming: Boolean = false,
    /** Shown instead of the default empty state when there are no items (a subagent's chat). */
    empty: (@Composable () -> Unit)? = null,
) {
    val extraTop = if (hasOlder) 1 else 0
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = (items.size + extraTop - 1).coerceAtLeast(0))
    val scope = rememberCoroutineScope()
    var follow by rememberSaveable { mutableStateOf(true) }

    // Only user gestures (drag/fling) dispatch nested scroll, so programmatic scrolls never flip [follow].
    val followConnection = remember(listState) {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (consumed.y > 0.5f) {
                    follow = false
                } else if ((consumed.y < 0f || available.y < 0f) && !listState.canScrollForward) {
                    follow = true
                }
                return Offset.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (!listState.canScrollForward) follow = true
                return Velocity.Zero
            }
        }
    }

    LaunchedEffect(listState) {
        snapshotFlow {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()
            EndProbe(
                count = info.totalItemsCount,
                lastIndex = last?.index ?: -1,
                lastEnd = (last?.offset ?: 0) + (last?.size ?: 0),
                viewportEnd = info.viewportEndOffset,
            )
        }.collect {
            if (!follow) return@collect
            try {
                listState.snapToEnd()
            } catch (e: CancellationException) {
                // A user gesture interrupted the scroll (MutatorMutex); keep collecting unless we were cancelled.
                currentCoroutineContext().ensureActive()
            }
        }
    }

    // When the working row (re)appears its timer starts from zero; kept here so it survives the
    // row scrolling out of the list's composition.
    val workingSince = remember(showWorking) { SystemClock.elapsedRealtime() }
    val page = OmsStyle.colors.page

    Box(modifier) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(followConnection)
                .edgeFades(page),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = TopFade, bottom = BottomFade + 4.dp),
            verticalArrangement = Arrangement.spacedBy(ItemGap),
        ) {
            if (hasOlder) {
                item(key = OlderKey, contentType = "older") { LoadOlderRow(loadingOlder, onLoadOlder) }
            }
            items(items, key = { it.key }, contentType = { contentTypeOf(it) }) { item ->
                TranscriptRow(rememberEqual(item), onRewind)
            }
            if (showWorking) {
                item(key = WorkingKey, contentType = "working") { WorkingRow(aborting, workingSince) }
            }
        }

        if (items.isEmpty() && !hasOlder && !showWorking) {
            if (empty != null) {
                Box(Modifier.align(Alignment.Center).padding(32.dp)) { empty() }
            } else {
                EmptyTranscript(phase, Modifier.align(Alignment.Center).padding(32.dp))
            }
        }

        val showJump by remember { derivedStateOf { !follow && listState.canScrollForward } }
        val jumpSpring = spring<Float>(dampingRatio = 1f, stiffness = 1500f)
        AnimatedVisibility(
            visible = showJump,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp),
            enter = fadeIn(jumpSpring) + scaleIn(jumpSpring, initialScale = 0.6f),
            exit = fadeOut(jumpSpring) + scaleOut(jumpSpring, targetScale = 0.6f),
        ) {
            JumpToLatestButton(
                streaming = isStreaming,
                onClick = {
                    scope.launch {
                        val count = listState.layoutInfo.totalItemsCount
                        if (count > 0) listState.animateScrollToItem(count - 1)
                        follow = true
                        listState.snapToEnd()
                    }
                },
            )
        }
    }
}

/** Page-colored gradients over the first [TopFade] and last [BottomFade] of the list (draw phase only). */
private fun Modifier.edgeFades(page: Color): Modifier = drawWithCache {
    val top = TopFade.toPx()
    val bottom = BottomFade.toPx()
    val topBrush = Brush.verticalGradient(listOf(page, page.copy(alpha = 0f)), startY = 0f, endY = top)
    val bottomBrush = Brush.verticalGradient(
        listOf(page.copy(alpha = 0f), page),
        startY = size.height - bottom,
        endY = size.height,
    )
    onDrawWithContent {
        drawContent()
        drawRect(topBrush, size = Size(size.width, top))
        drawRect(bottomBrush, topLeft = Offset(0f, size.height - bottom), size = Size(size.width, bottom))
    }
}

@Composable
private fun TranscriptRow(item: TranscriptItem, onRewind: ((TranscriptItem.User) -> Unit)?) {
    when (item) {
        is TranscriptItem.User -> UserBubble(item, onRewind?.let { rewind -> { rewind(item) } })
        is TranscriptItem.Assistant -> AssistantMessage(item)
        is TranscriptItem.Tool -> ToolCard(item.call)
        is TranscriptItem.Custom -> NoticeRow(item)
        is TranscriptItem.Marker -> MarkerRow(item)
    }
}

// ---------------------------------------------------------------------------------------------
// Motion helpers
// ---------------------------------------------------------------------------------------------

/**
 * Sweeps a highlight band across the glyphs (SrcAtop) every 1.5s while [active]. The band is
 * drawn in the draw phase, so the text never recomposes per frame.
 */
@Composable
internal fun Modifier.liveShimmer(active: Boolean = true): Modifier {
    if (!active) return this
    val transition = rememberInfiniteTransition(label = "shimmer")
    val progress = transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            keyframes {
                durationMillis = 1500
                0f at 0 using LinearEasing
                1f at 1300
            },
        ),
        label = "shimmer-progress",
    )
    return shimmerBand({ progress.value }, OmsStyle.colors.text)
}

/** Draws the shimmer band at [progress] (0..1 across the content) over the glyphs only. */
internal fun Modifier.shimmerBand(progress: () -> Float, highlight: Color): Modifier = this
    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    .drawWithContent {
        drawContent()
        val band = max(size.width * 0.6f, 56.dp.toPx())
        val x = -band + progress() * (size.width + band)
        drawRect(
            brush = Brush.horizontalGradient(
                colors = listOf(Color.Transparent, highlight, Color.Transparent),
                startX = x,
                endX = x + band,
            ),
            blendMode = BlendMode.SrcAtop,
        )
    }

/** Alpha that breathes between 1 and [low] (read it in the draw phase). */
@Composable
private fun rememberPulse(low: Float = 0.35f, periodMs: Int = 900): State<Float> {
    val transition = rememberInfiniteTransition(label = "pulse")
    return transition.animateFloat(
        initialValue = 1f,
        targetValue = low,
        animationSpec = infiniteRepeatable(tween(periodMs), RepeatMode.Reverse),
        label = "pulse-alpha",
    )
}

@Composable
private fun PulsingDot(size: Dp, color: Color, modifier: Modifier = Modifier) {
    val alpha = rememberPulse()
    Box(
        modifier
            .size(size)
            .graphicsLayer { this.alpha = alpha.value }
            .background(color, CircleShape),
    )
}

// ---------------------------------------------------------------------------------------------
// User prompt
// ---------------------------------------------------------------------------------------------

@Composable
private fun UserBubble(item: TranscriptItem.User, onRewind: (() -> Unit)?) {
    val colors = OmsStyle.colors
    Column(
        modifier = Modifier.fillMaxWidth().padding(start = 48.dp),
        horizontalAlignment = Alignment.End,
    ) {
        Column(
            modifier = Modifier
                .clip(OmsShapes.userBubble)
                .background(colors.raised)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (item.text.isNotBlank()) {
                SelectionContainer { Text(item.text, style = OmsStyle.body, color = colors.text) }
            }
            if (item.imageCount > 0) ImagesLabel(item.imageCount, color = colors.textMuted)
        }
        val from = item.from
        if (from != null || onRewind != null) UserMeta(from, onRewind)
    }
}

/** Under the bubble: the guest's name and the rewind action. */
@Composable
private fun UserMeta(from: String?, onRewind: (() -> Unit)?) {
    val colors = OmsStyle.colors
    Row(
        modifier = Modifier.padding(top = if (onRewind == null) 6.dp else 0.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (from != null) {
            Icon(
                imageVector = Icons.Outlined.PersonOutline,
                contentDescription = null,
                tint = colors.textFaint,
                modifier = Modifier.size(12.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = from,
                style = OmsStyle.caption,
                color = colors.textFaint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 200.dp).padding(end = if (onRewind == null) 4.dp else 0.dp),
            )
        }
        if (onRewind != null) {
            // An icon, not a long press: the bubble's text is selectable. Nudged so the glyph lines
            // up with the bubble's edge while the touch box stays 32dp.
            IconButton(onClick = onRewind, modifier = Modifier.size(32.dp).offset(x = 8.dp)) {
                Icon(
                    imageVector = Icons.Outlined.History,
                    contentDescription = "Rewind to here",
                    tint = colors.textFaint,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Assistant message
// ---------------------------------------------------------------------------------------------

/** Display pieces of an assistant message: prose, thinking, and runs of consecutive tool calls. */
private sealed interface Segment {
    val key: String

    data class Prose(override val key: String, val markdown: String) : Segment
    data class Thought(override val key: String, val block: AssistantBlock.Thinking, val live: Boolean) : Segment
    data class Tools(override val key: String, val calls: List<ToolCallView>, val live: Boolean) : Segment
}

private fun segmentsOf(item: TranscriptItem.Assistant): List<Segment> {
    val blocks = item.blocks
    val out = ArrayList<Segment>()
    var run: ArrayList<ToolCallView>? = null
    fun flush(endsAtTail: Boolean) {
        val calls = run ?: return
        out += Segment.Tools("tools-" + calls.first().toolCallId, calls, live = item.streaming && endsAtTail)
        run = null
    }
    blocks.forEachIndexed { index, block ->
        when (block) {
            is AssistantBlock.Tool -> (run ?: ArrayList<ToolCallView>().also { run = it }).add(block.call)
            is AssistantBlock.Text -> {
                flush(false)
                if (block.markdown.isNotBlank()) out += Segment.Prose("text-$index", block.markdown)
            }
            is AssistantBlock.Thinking -> {
                flush(false)
                out += Segment.Thought("thinking-$index", block, live = item.streaming && index == blocks.lastIndex)
            }
        }
    }
    flush(true)
    return out
}

@Composable
private fun AssistantMessage(item: TranscriptItem.Assistant) {
    val segments = remember(item) { segmentsOf(item) }
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        for (segment in segments) {
            key(segment.key) {
                when (segment) {
                    is Segment.Prose -> MarkdownText(segment.markdown)
                    is Segment.Thought -> ThinkingBlock(segment.block, live = segment.live)
                    is Segment.Tools -> ToolSteps(segment.calls, live = segment.live)
                }
            }
        }
        val stop = item.stopReason
        if (stop == "error" || stop == "aborted") StopReasonRow(stop, item.errorMessage, item.errorDetail)
        val last = item.blocks.lastOrNull()
        if (item.streaming && (last == null || last is AssistantBlock.Text)) StreamingCaret()
    }
}

private val OmsMarkdownComponents = markdownComponents(
    codeFence = { model ->
        MarkdownCodeFence(model.content, model.node, style = model.typography.code) { code, language, style ->
            CodeBlock(code, language, style)
        }
    },
    codeBlock = { model ->
        MarkdownCodeBlock(model.content, model.node, style = model.typography.code) { code, language, style ->
            CodeBlock(code, language, style)
        }
    },
)

/** Fenced/indented code inside assistant Markdown: sunken fill, hairline border, no wrap. */
@Composable
private fun CodeBlock(code: String, language: String?, style: TextStyle) {
    val colors = OmsStyle.colors
    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(OmsShapes.md)
            .background(colors.sunken)
            .border(1.dp, colors.hairline, OmsShapes.md),
    ) {
        if (!language.isNullOrBlank()) {
            Text(
                text = language,
                style = OmsStyle.caption,
                color = colors.textFaint,
                modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp),
            )
        }
        Box(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(
                    start = 12.dp,
                    end = 12.dp,
                    top = if (language.isNullOrBlank()) 10.dp else 4.dp,
                    bottom = 10.dp,
                ),
        ) {
            Text(text = code.trimEnd('\n'), style = style.copy(color = colors.text), softWrap = false)
        }
    }
}

/** Assistant Markdown, parsed synchronously on first show so list items don't jump. */
@Composable
internal fun MarkdownText(markdown: String, modifier: Modifier = Modifier) {
    val colors = OmsStyle.colors
    val state = rememberMarkdownState(content = markdown, retainState = true, immediate = true)
    val body = OmsStyle.body.copy(color = colors.text)
    val heading = body.copy(fontWeight = FontWeight.SemiBold)
    val mdColors = markdownColor(
        text = colors.text,
        codeBackground = colors.sunken,
        inlineCodeBackground = colors.raised,
        dividerColor = colors.divider,
        tableBackground = colors.sunken,
    )
    val typography = markdownTypography(
        h1 = heading.copy(fontSize = 20.sp, lineHeight = 28.sp),
        h2 = heading.copy(fontSize = 18.sp, lineHeight = 26.sp),
        h3 = heading.copy(fontSize = 16.sp, lineHeight = 24.sp),
        h4 = heading.copy(fontSize = 16.sp, lineHeight = 24.sp),
        h5 = heading.copy(fontSize = 15.sp, lineHeight = 22.sp),
        h6 = heading.copy(fontSize = 15.sp, lineHeight = 22.sp, color = colors.textMuted),
        text = body,
        code = OmsStyle.mono.copy(color = colors.text),
        inlineCode = body.copy(fontFamily = MonoFamily, fontSize = 13.5.sp),
        quote = body.copy(color = colors.textMuted),
        paragraph = body,
        ordered = body,
        bullet = body,
        list = body,
        textLink = TextLinkStyles(style = SpanStyle(color = colors.text, textDecoration = TextDecoration.Underline)),
        table = OmsStyle.bodySmall.copy(color = colors.text),
    )
    val padding = markdownPadding(block = 5.dp, listItemTop = 2.dp, listItemBottom = 2.dp)
    // Rounded inline-code backgrounds instead of the default square span background.
    val extendedSpans = markdownExtendedSpans { remember { ExtendedSpans(RoundedCornerSpanPainter()) } }
    SelectionContainer(modifier) {
        Markdown(
            markdownState = state,
            colors = mdColors,
            typography = typography,
            modifier = Modifier.fillMaxWidth(),
            padding = padding,
            extendedSpans = extendedSpans,
            components = OmsMarkdownComponents,
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Thinking
// ---------------------------------------------------------------------------------------------

/** The thinking timeline: a 1dp rule through the center of the 16dp icon column. */
private fun Modifier.thinkingRule(color: Color): Modifier = drawBehind {
    val center = (StepIconColumn / 2).toPx()
    val x = if (layoutDirection == LayoutDirection.Rtl) size.width - center else center
    drawLine(color, Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
}

/**
 * A thinking block: a one-line header ("Thinking" with a shimmer while live, "Thought" when done)
 * that expands into the full text on a timeline. While thinking streams and the block is
 * collapsed, a 4-line window shows the newest lines.
 */
@Composable
internal fun ThinkingBlock(
    block: AssistantBlock.Thinking,
    live: Boolean,
    modifier: Modifier = Modifier,
    initiallyExpanded: Boolean = false,
) {
    var expanded by rememberSaveable { mutableStateOf(initiallyExpanded) }
    val canExpand = !block.redacted && block.text.isNotBlank()
    val colors = OmsStyle.colors
    val rotation by animateFloatAsState(
        targetValue = if (expanded && canExpand) 90f else 0f,
        animationSpec = spring(1f, Spring.StiffnessMedium),
        label = "thinking-chevron",
    )
    // The auto-mirrored chevron points left in RTL; turn it the other way so it still ends up pointing down.
    val chevronTurn = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
    Column(modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 40.dp)
                .clip(OmsShapes.sm)
                .then(
                    if (canExpand) {
                        Modifier.clickable(
                            onClickLabel = if (expanded) "Collapse thinking" else "Expand thinking",
                            role = Role.Button,
                        ) { expanded = !expanded }
                    } else {
                        Modifier
                    },
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.width(StepIconColumn), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Outlined.Psychology,
                    contentDescription = null,
                    tint = colors.textFaint,
                    modifier = Modifier.size(14.dp),
                )
            }
            Spacer(Modifier.width(StepTextInset - StepIconColumn))
            Text(
                text = when {
                    live -> "Thinking"
                    block.redacted -> "Thinking · redacted"
                    else -> "Thought"
                },
                style = OmsStyle.label,
                color = colors.textMuted,
                maxLines = 1,
                modifier = Modifier.liveShimmer(live),
            )
            if (canExpand) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                    contentDescription = null,
                    tint = colors.textFaint,
                    modifier = Modifier
                        .padding(start = 2.dp)
                        .size(16.dp)
                        .graphicsLayer { rotationZ = rotation * chevronTurn },
                )
            }
        }
        AnimatedVisibility(
            visible = live && canExpand && !expanded,
            enter = fadeIn(tween(200)),
            exit = shrinkVertically(spring(1f, 1400f)) + fadeOut(spring(1f, 3800f)),
        ) {
            ThinkingPreview(block.text)
        }
        AnimatedVisibility(visible = expanded && canExpand, enter = ExpandEnter, exit = ExpandExit) {
            SelectionContainer {
                Text(
                    text = block.text,
                    style = OmsStyle.bodySmall,
                    color = colors.textMuted,
                    modifier = Modifier
                        .fillMaxWidth()
                        .thinkingRule(colors.divider)
                        .padding(start = StepTextInset, bottom = 6.dp),
                )
            }
        }
    }
}

/** A fixed 4-line window over the tail of streaming thinking text; follows the newest line. */
@Composable
private fun ThinkingPreview(text: String) {
    val colors = OmsStyle.colors
    val style = OmsStyle.bodySmall
    val window = with(LocalDensity.current) { style.lineHeight.toDp() } * 4
    val scroll = rememberScrollState()
    LaunchedEffect(scroll) {
        var first = true
        snapshotFlow { scroll.maxValue }.collectLatest { maxValue ->
            if (maxValue == Int.MAX_VALUE || maxValue <= 0) return@collectLatest
            if (first) {
                scroll.scrollTo(maxValue)
                first = false
            } else {
                scroll.animateScrollTo(maxValue, spring(1f, Spring.StiffnessLow))
            }
        }
    }
    val page = colors.page
    Box(
        Modifier
            .fillMaxWidth()
            .thinkingRule(colors.divider)
            .padding(start = StepTextInset, bottom = 6.dp),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .heightIn(max = window)
                .drawWithCache {
                    val fade = 16.dp.toPx()
                    val brush = Brush.verticalGradient(listOf(page, page.copy(alpha = 0f)), endY = fade)
                    onDrawWithContent {
                        drawContent()
                        if (scroll.value > 0) drawRect(brush, size = Size(size.width, fade))
                    }
                }
                .verticalScroll(scroll, enabled = false),
        ) {
            Text(text = text, style = style, color = colors.textMuted)
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Status rows
// ---------------------------------------------------------------------------------------------

/**
 * "Error" or "Aborted" with the error's human message. When the host's text said more (status,
 * JSON body, request id), tapping the row shows it in full.
 */
@Composable
private fun StopReasonRow(reason: String, message: String?, detail: String?) {
    var showDetail by rememberSaveable { mutableStateOf(false) }
    val colors = OmsStyle.colors
    val aborted = reason == "aborted"
    val tint = if (aborted) colors.textMuted else colors.danger
    val rotation by animateFloatAsState(
        targetValue = if (showDetail) 90f else 0f,
        animationSpec = spring(1f, Spring.StiffnessMedium),
        label = "error-chevron",
    )
    val chevronTurn = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .clip(OmsShapes.sm)
                .then(
                    if (detail != null) {
                        Modifier.clickable(
                            onClickLabel = if (showDetail) "Hide the full error" else "Show the full error",
                            role = Role.Button,
                        ) { showDetail = !showDetail }
                    } else {
                        Modifier
                    },
                ),
            verticalAlignment = Alignment.Top,
        ) {
            Box(Modifier.width(StepIconColumn).height(20.dp), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (aborted) Icons.Outlined.Cancel else Icons.Outlined.ErrorOutline,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(14.dp),
                )
            }
            Spacer(Modifier.width(StepTextInset - StepIconColumn))
            Text(
                text = if (aborted) "Aborted" else "Error",
                style = OmsStyle.label,
                fontWeight = FontWeight.Medium,
                color = tint,
                modifier = Modifier.alignByBaseline(),
            )
            if (!message.isNullOrBlank()) {
                Spacer(Modifier.width(8.dp))
                Text(
                    text = message,
                    style = OmsStyle.caption,
                    color = colors.textMuted,
                    modifier = Modifier.weight(1f, fill = false).alignByBaseline(),
                )
            }
            if (detail != null) {
                Box(Modifier.height(20.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                        contentDescription = null,
                        tint = colors.textFaint,
                        modifier = Modifier
                            .padding(start = 2.dp)
                            .size(16.dp)
                            .graphicsLayer { rotationZ = rotation * chevronTurn },
                    )
                }
            }
        }
        if (detail != null) {
            AnimatedVisibility(visible = showDetail, enter = ExpandEnter, exit = ExpandExit) {
                SelectionContainer {
                    Text(
                        text = detail,
                        style = OmsStyle.monoSmall,
                        color = colors.textFaint,
                        modifier = Modifier.fillMaxWidth().padding(start = StepTextInset, top = 4.dp, bottom = 4.dp),
                    )
                }
            }
        }
    }
}

/** A small dot that breathes after the streaming text. */
@Composable
private fun StreamingCaret() {
    PulsingDot(
        size = 7.dp,
        color = OmsStyle.colors.textMuted,
        modifier = Modifier
            .padding(start = 1.dp, top = 2.dp, bottom = 2.dp)
            .semantics { contentDescription = "Agent is writing" },
    )
}

/** Characters of a notice's text shown when expanded; the rest is counted, not drawn. */
private const val NoticeMaxLines = 400
private const val NoticeMaxLineChars = 4_000
private const val NoticeMaxChars = 40_000

private fun noticeIcon(source: String): ImageVector = when {
    source == "async-result" -> Icons.Outlined.TaskAlt
    source == "launch-completion" || source == "async-notify" -> Icons.Outlined.Terminal
    source == "irc" || source.startsWith("irc:") -> Icons.Outlined.ChatBubbleOutline
    source == "skill-prompt" -> Icons.Outlined.AutoAwesome
    source == "advisor" -> Icons.Outlined.Visibility
    source == "lsp-late-diagnostic" -> Icons.Outlined.ErrorOutline
    source == "synthetic" -> Icons.Outlined.SmartToy
    else -> Icons.Outlined.Info
}

/**
 * Text oms injected for the model (a system notice or reminder, a background job's report, an
 * agent's message): one muted line, label then summary, that expands into the whole text on a
 * timeline like thinking.
 */
@Composable
private fun NoticeRow(item: TranscriptItem.Custom) {
    var expanded by rememberSaveable(item.key) { mutableStateOf(false) }
    val canExpand = item.text.isNotBlank()
    val colors = OmsStyle.colors
    val rotation by animateFloatAsState(
        targetValue = if (expanded && canExpand) 90f else 0f,
        animationSpec = spring(1f, Spring.StiffnessMedium),
        label = "notice-chevron",
    )
    val chevronTurn = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
    val line = remember(item.label, item.summary, colors) {
        buildAnnotatedString {
            withStyle(SpanStyle(fontWeight = FontWeight.Medium, color = colors.textMuted)) { append(item.label) }
            val summary = item.summary
            if (!summary.isNullOrBlank() && summary != item.label) {
                withStyle(SpanStyle(color = colors.textFaint)) { append(" · $summary") }
            }
        }
    }
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 36.dp)
                .clip(OmsShapes.sm)
                .then(
                    if (canExpand) {
                        Modifier.clickable(
                            onClickLabel = if (expanded) "Collapse ${item.label}" else "Expand ${item.label}",
                            role = Role.Button,
                        ) { expanded = !expanded }
                    } else {
                        Modifier
                    },
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.width(StepIconColumn), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = noticeIcon(item.customType),
                    contentDescription = null,
                    tint = colors.textFaint,
                    modifier = Modifier.size(14.dp),
                )
            }
            Spacer(Modifier.width(StepTextInset - StepIconColumn))
            Text(
                text = line,
                style = OmsStyle.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (canExpand) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                    contentDescription = null,
                    tint = colors.textFaint,
                    modifier = Modifier
                        .padding(start = 2.dp)
                        .size(16.dp)
                        .graphicsLayer { rotationZ = rotation * chevronTurn },
                )
            }
        }
        AnimatedVisibility(visible = expanded && canExpand, enter = ExpandEnter, exit = ExpandExit) {
            val shown = remember(item.text) { clipText(item.text.trim(), NoticeMaxLines, NoticeMaxLineChars, NoticeMaxChars) }
            Column(
                Modifier
                    .fillMaxWidth()
                    .thinkingRule(colors.divider)
                    .padding(start = StepTextInset, bottom = 6.dp),
            ) {
                SelectionContainer {
                    Text(text = shown.text, style = OmsStyle.bodySmall, color = colors.textMuted)
                }
                if (shown.hiddenLines > 0) {
                    Text(
                        text = "… ${pluralize(shown.hiddenLines, "more line")} not shown",
                        style = OmsStyle.caption,
                        color = colors.textFaint,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }
    }
}

private fun markerIcon(kind: MarkerKind): ImageVector = when (kind) {
    MarkerKind.Compaction -> Icons.Outlined.Compress
    MarkerKind.BranchSummary -> Icons.AutoMirrored.Outlined.CallSplit
    MarkerKind.ModelChange -> Icons.Outlined.SwapHoriz
    MarkerKind.ThinkingChange -> Icons.Outlined.Psychology
}

@Composable
private fun MarkerRow(item: TranscriptItem.Marker) {
    val colors = OmsStyle.colors
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f).height(1.dp).background(colors.divider))
        Row(
            modifier = Modifier.padding(horizontal = 10.dp).widthIn(max = 280.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                imageVector = markerIcon(item.kind),
                contentDescription = null,
                tint = colors.textFaint,
                modifier = Modifier.size(12.dp),
            )
            Text(
                text = item.text,
                style = OmsStyle.caption,
                color = colors.textFaint,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(Modifier.weight(1f).height(1.dp).background(colors.divider))
    }
}

/** "Working · 12s": pulsing accent dot, shimmering label and a timer started at [sinceMs]. */
@Composable
internal fun WorkingRow(aborting: Boolean, sinceMs: Long, modifier: Modifier = Modifier) {
    val colors = OmsStyle.colors
    Row(
        modifier = modifier.heightIn(min = 36.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(StepIconColumn), contentAlignment = Alignment.Center) {
            PulsingDot(size = 8.dp, color = colors.accent)
        }
        Spacer(Modifier.width(StepTextInset - StepIconColumn))
        Text(
            text = if (aborting) "Stopping…" else "Working",
            style = OmsStyle.label,
            color = colors.textMuted,
            modifier = Modifier.liveShimmer(),
        )
        ElapsedLabel(sinceMs)
    }
}

/** Ticks once a second while composed (the effect stops when the row leaves). */
@Composable
private fun ElapsedLabel(sinceMs: Long) {
    var elapsedMs by remember(sinceMs) { mutableLongStateOf(SystemClock.elapsedRealtime() - sinceMs) }
    LaunchedEffect(sinceMs) {
        while (true) {
            elapsedMs = SystemClock.elapsedRealtime() - sinceMs
            delay(1_000 - elapsedMs.coerceAtLeast(0) % 1_000)
        }
    }
    Text(
        text = " · " + formatElapsed(elapsedMs / 1_000),
        style = OmsStyle.caption,
        color = OmsStyle.colors.textFaint,
        maxLines = 1,
    )
}

@Composable
private fun LoadOlderRow(loading: Boolean, onLoadOlder: () -> Unit) {
    val colors = OmsStyle.colors
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier
                    .padding(12.dp)
                    .size(20.dp)
                    .semantics { contentDescription = "Loading older messages" },
                color = colors.textFaint,
                strokeWidth = 1.5.dp,
            )
        } else {
            TextButton(onClick = onLoadOlder) {
                Icon(
                    imageVector = Icons.Outlined.History,
                    contentDescription = null,
                    tint = colors.textMuted,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text("Load older", style = OmsStyle.label, fontWeight = FontWeight.Medium, color = colors.textMuted)
            }
        }
    }
}

/** 48dp icon in a raised circle, a title and a muted body: shared by the empty states. */
@Composable
private fun EmptyState(
    title: String,
    body: String?,
    modifier: Modifier = Modifier,
    icon: @Composable () -> Unit,
) {
    val colors = OmsStyle.colors
    Column(
        modifier = modifier.widthIn(max = 320.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(48.dp).clip(CircleShape).background(colors.raised),
            contentAlignment = Alignment.Center,
        ) { icon() }
        Spacer(Modifier.height(14.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = colors.text,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        if (body != null) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = body,
                style = OmsStyle.bodySmall,
                color = colors.textMuted,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun EmptyTranscript(phase: Phase, modifier: Modifier = Modifier) {
    val colors = OmsStyle.colors
    when (phase) {
        Phase.Connecting, Phase.Reconnecting -> EmptyState(
            title = if (phase == Phase.Connecting) "Joining session…" else "Reconnecting…",
            body = null,
            modifier = modifier,
        ) {
            CircularProgressIndicator(modifier = Modifier.size(20.dp), color = colors.textMuted, strokeWidth = 2.dp)
        }
        Phase.Live -> EmptyState(
            title = "No messages yet",
            body = "Send a prompt to get the agent started.",
            modifier = modifier,
        ) {
            Icon(
                imageVector = Icons.Outlined.ChatBubbleOutline,
                contentDescription = null,
                tint = colors.textMuted,
                modifier = Modifier.size(22.dp),
            )
        }
        Phase.Ended, Phase.Failed -> EmptyState(
            title = "Session unavailable",
            body = "This session is no longer available.",
            modifier = modifier,
        ) {
            Icon(
                imageVector = Icons.Outlined.LinkOff,
                contentDescription = null,
                tint = colors.textMuted,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Jump to latest
// ---------------------------------------------------------------------------------------------

/** 36dp floating circle; while [streaming] a sweep-gradient accent ring rotates around it. */
@Composable
internal fun JumpToLatestButton(streaming: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = OmsStyle.colors
    val ringAlpha by animateFloatAsState(
        targetValue = if (streaming) 1f else 0f,
        animationSpec = tween(200),
        label = "jump-ring",
    )
    Surface(
        onClick = onClick,
        modifier = modifier.size(36.dp),
        shape = CircleShape,
        color = colors.elevated,
        contentColor = colors.text,
        border = BorderStroke(1.dp, colors.hairline),
        shadowElevation = 3.dp,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Outlined.ArrowDownward,
                contentDescription = "Jump to latest",
                modifier = Modifier.size(18.dp),
            )
            if (ringAlpha > 0f) StreamingRing(alpha = { ringAlpha }, color = colors.textMuted, Modifier.matchParentSize())
        }
    }
}

@Composable
private fun StreamingRing(alpha: () -> Float, color: Color, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "ring")
    val angle = transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(2000, easing = LinearEasing)),
        label = "ring-angle",
    )
    val brush = remember(color) {
        Brush.sweepGradient(listOf(color.copy(alpha = 0f), color.copy(alpha = 0.7f), color))
    }
    Spacer(
        modifier.drawBehind {
            val stroke = 1.5.dp.toPx()
            rotate(angle.value) {
                drawCircle(
                    brush = brush,
                    radius = size.minDimension / 2 - stroke / 2,
                    alpha = alpha(),
                    style = Stroke(width = stroke),
                )
            }
        },
    )
}
