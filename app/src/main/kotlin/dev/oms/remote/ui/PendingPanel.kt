package dev.oms.remote.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.GppMaybe
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import dev.oms.remote.protocol.api.PendingRequest
import dev.oms.remote.protocol.api.RequestKind
import dev.oms.remote.protocol.api.RequestOption

private val Sentinels = setOf(PendingRequest.OTHER, PendingRequest.CHAT, PendingRequest.NEXT)

/** A question mirrored from the `ask` tool (cancelling it aborts the agent's turn). */
internal val PendingRequest.isAskQuestion: Boolean
    get() = !isApproval && kind == RequestKind.Select &&
        (selectionMarker != null || options.any { it.label in Sentinels })

/** Horizontal inset of the card's content; footer text buttons sit [FooterInset] in so their labels align. */
private val CardInset = 16.dp
private val FooterInset = 8.dp

/**
 * Replaces the composer while a host dialog is pending. Shows the first request of the queue.
 * [waiting] renders a just-answered request disabled while the host sends its follow-up step.
 *
 * Drawn as a floating card (radius xl, `elevated`, hairline, soft shadow) above the nav bar; the
 * area around it stays transparent so the transcript shows through.
 */
@Composable
internal fun PendingPanel(
    request: PendingRequest,
    total: Int,
    enabled: Boolean,
    waiting: Boolean,
    isStreaming: Boolean,
    onRespond: (PendingRequest, String?) -> Unit,
    onStop: () -> Unit,
    onWriteInstead: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var confirmCancel by remember(request.reqId) { mutableStateOf(false) }
    val active = enabled && !waiting
    val colors = OmsStyle.colors
    Box(
        modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 8.dp),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(
                    elevation = 14.dp,
                    shape = OmsShapes.xl,
                    ambientColor = Color.Black.copy(alpha = 0.10f),
                    spotColor = Color.Black.copy(alpha = 0.18f),
                ),
            shape = OmsShapes.xl,
            color = colors.elevated,
            contentColor = colors.text,
            border = BorderStroke(1.dp, colors.hairline),
        ) {
            Column(
                Modifier
                    .padding(top = CardInset, bottom = 6.dp)
                    .animateContentSize(),
            ) {
                PanelHeader(request, total, waiting, Modifier.padding(horizontal = CardInset))
                Spacer(Modifier.size(12.dp))
                val scroll = rememberScrollState()
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .scrollEdgeFades(scroll, colors.elevated)
                        .verticalScroll(scroll)
                        .padding(horizontal = CardInset),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    when {
                        request.isApproval -> ApprovalBody(request, active, onRespond)
                        request.kind == RequestKind.Editor -> EditorBody(request, active, onRespond)
                        else -> SelectBody(request, active, onRespond)
                    }
                    if (!enabled && !waiting) {
                        Text(
                            text = "Reconnect to answer.",
                            style = OmsStyle.caption,
                            fontWeight = FontWeight.Medium,
                            color = colors.danger,
                        )
                    }
                }
                PanelFooter(
                    request = request,
                    enabled = enabled,
                    active = active,
                    waiting = waiting,
                    isStreaming = isStreaming,
                    onStop = onStop,
                    onWriteInstead = onWriteInstead,
                    onCancel = { if (request.isAskQuestion) confirmCancel = true else onRespond(request, null) },
                )
            }
        }
    }

    if (confirmCancel) {
        CancelAskDialog(
            hasChat = request.options.any { it.label == PendingRequest.CHAT },
            onDismiss = { confirmCancel = false },
            onChat = {
                confirmCancel = false
                onRespond(request, PendingRequest.CHAT)
            },
            onConfirm = {
                confirmCancel = false
                onRespond(request, null)
            },
        )
    }
}

/** 16dp fades at the clipped edges of a scrolled body, drawn over it (draw phase only). */
private fun Modifier.scrollEdgeFades(scroll: ScrollState, color: Color): Modifier = drawWithContent {
    drawContent()
    val fade = 16.dp.toPx().coerceAtMost(size.height / 3f)
    if (scroll.canScrollBackward) {
        drawRect(
            brush = Brush.verticalGradient(listOf(color, color.copy(alpha = 0f)), startY = 0f, endY = fade),
            size = Size(size.width, fade),
        )
    }
    if (scroll.canScrollForward) {
        drawRect(
            brush = Brush.verticalGradient(
                listOf(color.copy(alpha = 0f), color),
                startY = size.height - fade,
                endY = size.height,
            ),
            topLeft = Offset(0f, size.height - fade),
            size = Size(size.width, fade),
        )
    }
}

/** A filled control inside the `elevated` card. */
@Composable
@ReadOnlyComposable
private fun panelFill(): Color {
    return OmsStyle.colors.raisedOnElevated
}

/** Filled monochrome pill colors (text fill, onText label), like the send button. */
@Composable
private fun panelPrimaryColors(): ButtonColors {
    val c = OmsStyle.colors
    return ButtonDefaults.buttonColors(
        containerColor = c.text,
        contentColor = c.onText,
        disabledContainerColor = c.raisedHigh,
        disabledContentColor = c.textDisabled,
    )
}

@Composable
private fun panelOutlinedColors(content: Color = OmsStyle.colors.text): ButtonColors =
    ButtonDefaults.outlinedButtonColors(contentColor = content, disabledContentColor = OmsStyle.colors.textDisabled)

@Composable
private fun PanelHeader(request: PendingRequest, total: Int, waiting: Boolean, modifier: Modifier = Modifier) {
    val colors = OmsStyle.colors
    val tint = if (request.isApproval) colors.warn else colors.textMuted
    Row(
        modifier = modifier.fillMaxWidth().heightIn(min = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = when {
                request.isApproval -> Icons.Outlined.GppMaybe
                request.kind == RequestKind.Editor -> Icons.Outlined.EditNote
                else -> Icons.AutoMirrored.Outlined.HelpOutline
            },
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = when {
                request.isApproval -> "Approval needed"
                request.kind == RequestKind.Editor -> "Your answer"
                request.isAskQuestion -> "Question"
                else -> "Choose an option"
            },
            style = OmsStyle.label,
            fontWeight = FontWeight.SemiBold,
            color = tint,
            modifier = Modifier.weight(1f),
        )
        if (waiting) {
            Text("Sending…", style = OmsStyle.caption, color = colors.textFaint)
            CircularProgressIndicator(
                modifier = Modifier.size(14.dp),
                strokeWidth = 1.5.dp,
                color = colors.textMuted,
                trackColor = Color.Transparent,
            )
        } else if (total > 1) {
            Text(
                text = "1 of $total",
                style = OmsStyle.caption,
                fontWeight = FontWeight.Medium,
                color = colors.textMuted,
                modifier = Modifier
                    .background(panelFill(), CircleShape)
                    .padding(horizontal = 9.dp, vertical = 3.dp),
            )
        }
    }
}

@Composable
private fun PanelFooter(
    request: PendingRequest,
    enabled: Boolean,
    active: Boolean,
    waiting: Boolean,
    isStreaming: Boolean,
    onStop: () -> Unit,
    onWriteInstead: () -> Unit,
    onCancel: () -> Unit,
) {
    val colors = OmsStyle.colors
    val padding = PaddingValues(horizontal = CardInset - FooterInset, vertical = 8.dp)
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = FooterInset, end = FooterInset, top = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(
            onClick = onWriteInstead,
            enabled = !waiting,
            contentPadding = padding,
            colors = ButtonDefaults.textButtonColors(contentColor = colors.textMuted, disabledContentColor = colors.textDisabled),
        ) {
            Icon(Icons.Outlined.Keyboard, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Write a message", style = MaterialTheme.typography.labelLarge)
        }
        Spacer(Modifier.weight(1f))
        if (isStreaming) {
            TextButton(
                onClick = onStop,
                enabled = enabled,
                contentPadding = padding,
                colors = ButtonDefaults.textButtonColors(contentColor = colors.danger, disabledContentColor = colors.textDisabled),
            ) { Text("Stop", style = MaterialTheme.typography.labelLarge) }
        }
        if (request.kind == RequestKind.Select && !request.isApproval) {
            TextButton(
                onClick = onCancel,
                enabled = active,
                contentPadding = padding,
                colors = ButtonDefaults.textButtonColors(contentColor = colors.text, disabledContentColor = colors.textDisabled),
            ) { Text("Cancel", style = MaterialTheme.typography.labelLarge) }
        }
    }
}

@Composable
private fun ApprovalBody(
    request: PendingRequest,
    enabled: Boolean,
    onRespond: (PendingRequest, String?) -> Unit,
) {
    val tool = request.approvalTool.orEmpty().ifBlank { "tool" }
    val detail = request.title.substringAfter('\n', "").trim('\n')
    Text(
        text = buildAnnotatedString {
            append("Allow ")
            withStyle(SpanStyle(fontFamily = MonoFamily, fontWeight = FontWeight.SemiBold)) { append(tool) }
            append("?")
        },
        style = MaterialTheme.typography.titleMedium,
        color = OmsStyle.colors.text,
    )
    if (detail.isNotBlank()) ScrollableMonoBox(detail, maxHeight = 220.dp)
    // Approve first, Deny last, anything else (e.g. "for this session") in between, in host order.
    val ordered = remember(request.options) {
        val labels = request.options.map { it.label }
        labels.filter { it == request.approveOnceLabel } +
            labels.filter { it != request.approveOnceLabel && it != request.denyLabel } +
            labels.filter { it == request.denyLabel }
    }
    Column(
        modifier = Modifier.padding(top = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ordered.forEach { label -> ApprovalButton(label, request, enabled, onRespond) }
    }
}

@Composable
private fun ApprovalButton(
    label: String,
    request: PendingRequest,
    enabled: Boolean,
    onRespond: (PendingRequest, String?) -> Unit,
) {
    val colors = OmsStyle.colors
    val modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
    val onClick = { onRespond(request, label) }
    when (label) {
        request.approveOnceLabel -> Button(
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            shape = CircleShape,
            colors = panelPrimaryColors(),
        ) {
            Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            ButtonLabel(label)
        }
        request.denyLabel -> OutlinedButton(
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            shape = CircleShape,
            colors = panelOutlinedColors(colors.danger),
            border = BorderStroke(1.dp, if (enabled) colors.danger.copy(alpha = 0.5f) else colors.hairline),
        ) {
            Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            ButtonLabel(label)
        }
        else -> OutlinedButton(
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            shape = CircleShape,
            colors = panelOutlinedColors(),
            border = BorderStroke(1.dp, panelBorder()),
        ) {
            ButtonLabel(label)
        }
    }
}

/** Outline of secondary pills on the elevated card. */
@Composable
@ReadOnlyComposable
private fun panelBorder(): Color = OmsStyle.colors.hairline

@Composable
private fun ButtonLabel(text: String) {
    Text(text = text, style = MaterialTheme.typography.labelLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SelectBody(
    request: PendingRequest,
    enabled: Boolean,
    onRespond: (PendingRequest, String?) -> Unit,
) {
    val colors = OmsStyle.colors
    val marker = request.selectionMarker
    val markable = if (marker == null) 0 else request.markableCount.coerceIn(0, request.options.size)
    val indexed = request.options.withIndex().toList()
    val isAction = { index: Int, label: String -> label in Sentinels || (marker != null && index >= markable) }
    val rows = indexed.filter { !isAction(it.index, it.value.label) }
    val actions = indexed.filter { isAction(it.index, it.value.label) }
    val next = actions.filter { it.value.label == PendingRequest.NEXT }
    val secondary = actions.filter { it.value.label != PendingRequest.NEXT }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(request.title, style = MaterialTheme.typography.titleMedium, color = colors.text)
        if (marker == "checkbox") {
            Text(
                text = "Tap options to toggle them, then continue.",
                style = OmsStyle.caption,
                color = colors.textMuted,
            )
        }
    }
    if (rows.isNotEmpty()) {
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            rows.forEach { (index, option) ->
                OptionRow(
                    option = option,
                    marker = if (index < markable) marker else null,
                    checked = index in request.checkedIndices,
                    highlighted = marker != "checkbox" && index == request.initialIndex && request.checkedIndices.isEmpty(),
                    enabled = enabled,
                    onClick = { onRespond(request, option.label) },
                )
            }
        }
    }
    next.forEach { (_, option) ->
        SentinelButton(option.label, enabled, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            onRespond(request, option.label)
        }
    }
    if (secondary.isNotEmpty()) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            secondary.forEach { (_, option) ->
                SentinelButton(option.label, enabled) { onRespond(request, option.label) }
            }
        }
    }
}

@Composable
private fun OptionRow(
    option: RequestOption,
    marker: String?,
    checked: Boolean,
    highlighted: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val colors = OmsStyle.colors
    val interaction = when (marker) {
        "checkbox" -> Modifier.toggleable(
            value = checked,
            enabled = enabled,
            role = Role.Checkbox,
            onValueChange = { onClick() },
        )
        "radio" -> Modifier.selectable(selected = checked, enabled = enabled, role = Role.RadioButton, onClick = onClick)
        else -> Modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(OmsShapes.md)
            .background(panelFill())
            .then(if (highlighted) Modifier.border(1.dp, colors.text, OmsShapes.md) else Modifier)
            .then(interaction)
            .heightIn(min = 52.dp)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .alpha(if (enabled) 1f else 0.6f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        when (marker) {
            "radio" -> OptionMarker(checked = checked, shape = CircleShape)
            "checkbox" -> OptionMarker(checked = checked, shape = RoundedCornerShape(6.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(option.label, style = MaterialTheme.typography.bodyLarge, color = colors.text)
            val description = option.description
            if (!description.isNullOrBlank()) {
                Text(description, style = OmsStyle.caption, color = colors.textMuted)
            }
        }
    }
}

/** 20dp radio (circle) or checkbox (rounded square): filled `text` with an `onText` check when on. */
@Composable
private fun OptionMarker(checked: Boolean, shape: androidx.compose.ui.graphics.Shape) {
    val colors = OmsStyle.colors
    val fill by animateColorAsState(
        targetValue = if (checked) colors.text else Color.Transparent,
        animationSpec = tween(150),
        label = "option-marker",
    )
    Box(
        modifier = Modifier
            .size(20.dp)
            .clip(shape)
            .background(fill)
            .then(if (checked) Modifier else Modifier.border(1.5.dp, colors.textDisabled, shape)),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) {
            Icon(Icons.Filled.Check, contentDescription = null, tint = colors.onText, modifier = Modifier.size(14.dp))
        }
    }
}

@Composable
private fun SentinelButton(label: String, enabled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val colors = OmsStyle.colors
    when (label) {
        PendingRequest.NEXT -> Button(
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            shape = CircleShape,
            colors = panelPrimaryColors(),
        ) { ButtonLabel(label) }
        PendingRequest.OTHER -> OutlinedButton(
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            shape = CircleShape,
            colors = panelOutlinedColors(),
            border = BorderStroke(1.dp, panelBorder()),
            contentPadding = PaddingValues(start = 14.dp, end = 18.dp, top = 8.dp, bottom = 8.dp),
        ) {
            Icon(Icons.Outlined.EditNote, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            ButtonLabel(label)
        }
        PendingRequest.CHAT -> TextButton(
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            colors = ButtonDefaults.textButtonColors(contentColor = colors.textMuted, disabledContentColor = colors.textDisabled),
            contentPadding = PaddingValues(start = 10.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
        ) {
            Icon(Icons.AutoMirrored.Outlined.Chat, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            ButtonLabel(label)
        }
        else -> OutlinedButton(
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            shape = CircleShape,
            colors = panelOutlinedColors(),
            border = BorderStroke(1.dp, panelBorder()),
        ) { ButtonLabel(label) }
    }
}

@Composable
private fun EditorBody(
    request: PendingRequest,
    enabled: Boolean,
    onRespond: (PendingRequest, String?) -> Unit,
) {
    val colors = OmsStyle.colors
    var text by rememberSaveable(request.reqId) { mutableStateOf(request.prefill.orEmpty()) }
    val fill = panelFill()
    Text(request.title, style = MaterialTheme.typography.titleMedium, color = colors.text)
    TextField(
        value = text,
        onValueChange = { text = it },
        modifier = Modifier.fillMaxWidth(),
        enabled = enabled,
        minLines = 3,
        maxLines = 8,
        textStyle = OmsStyle.body,
        shape = OmsShapes.md,
        placeholder = { Text("Type your answer", style = OmsStyle.body) },
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = fill,
            unfocusedContainerColor = fill,
            disabledContainerColor = fill,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            disabledIndicatorColor = Color.Transparent,
            focusedTextColor = colors.text,
            unfocusedTextColor = colors.text,
            disabledTextColor = colors.textMuted,
            focusedPlaceholderColor = colors.textFaint,
            unfocusedPlaceholderColor = colors.textFaint,
            disabledPlaceholderColor = colors.textDisabled,
            cursorColor = colors.text,
        ),
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
    ) {
        TextButton(
            onClick = { onRespond(request, null) },
            enabled = enabled,
            colors = ButtonDefaults.textButtonColors(contentColor = colors.textMuted, disabledContentColor = colors.textDisabled),
        ) { Text("Cancel", style = MaterialTheme.typography.labelLarge) }
        Button(
            onClick = { onRespond(request, text) },
            enabled = enabled,
            shape = CircleShape,
            colors = panelPrimaryColors(),
            modifier = Modifier.heightIn(min = 44.dp),
        ) { Text("Submit", style = MaterialTheme.typography.labelLarge) }
    }
}

@Composable
private fun CancelAskDialog(
    hasChat: Boolean,
    onDismiss: () -> Unit,
    onChat: () -> Unit,
    onConfirm: () -> Unit,
) {
    val colors = OmsStyle.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.WarningAmber, contentDescription = null) },
        title = { Text("Cancel this question?") },
        text = {
            Text(
                if (hasChat) {
                    "Cancelling aborts the agent's current turn. To skip the question and keep the agent " +
                        "running, choose “Chat about this” instead."
                } else {
                    "Cancelling aborts the agent's current turn."
                },
            )
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                colors = ButtonDefaults.textButtonColors(contentColor = colors.danger),
            ) { Text("Cancel and abort") }
        },
        dismissButton = {
            Row {
                if (hasChat) {
                    TextButton(
                        onClick = onChat,
                        colors = ButtonDefaults.textButtonColors(contentColor = colors.text),
                    ) { Text("Chat about this") }
                }
                TextButton(
                    onClick = onDismiss,
                    colors = ButtonDefaults.textButtonColors(contentColor = colors.text),
                ) { Text("Keep") }
            }
        },
        containerColor = colors.elevated,
        iconContentColor = colors.warn,
        titleContentColor = colors.text,
        textContentColor = colors.textMuted,
    )
}
