package dev.oms.remote.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SubdirectoryArrowRight
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.oms.remote.protocol.api.CommandRun
import dev.oms.remote.protocol.api.Phase

/** What the composer warns about when the user chose to type instead of answering a pending request. */
internal enum class PendingNotice {
    /** Sending a prompt to Main denies the approval. */
    Approval,

    /** The question stays open. */
    Question,

    /** An approval waits while the user writes to a subagent (which does not answer it). */
    ApprovalElsewhere,
}

/**
 * The composer's one trailing button. While the agent works it is Stop; as soon as there is text it
 * becomes Send, which steers the running turn; clearing the text makes it Stop again.
 */
private enum class ComposerAction { Send, Stop }

/** Cross-fade between the send/stop states. */
private const val ActionFadeMs = 150

/**
 * The floating composer: a rounded field-over-toolbar card with the cards that belong to it
 * (command output, pending warning, slash completions, the steer hint) stacked above it. The
 * area around the card is transparent so the transcript's page color shows through.
 */
@Composable
internal fun Composer(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    phase: Phase,
    canSend: Boolean,
    isStreaming: Boolean,
    isAborting: Boolean,
    queuedCount: Int,
    pendingNotice: PendingNotice?,
    onBackToRequest: () -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
    /** Completions for a `/` draft; empty when none apply. */
    suggestions: List<SlashSuggestion> = emptyList(),
    onPickSuggestion: (SlashSuggestion) -> Unit = {},
    /** The draft is a `/` command but the host cannot run commands from guests. */
    commandsUnsupported: Boolean = false,
    /** Shows the `/` button that opens the command palette. */
    onOpenCommands: (() -> Unit)? = null,
    /** The draft runs as a command when sent. */
    isCommand: Boolean = false,
    run: CommandRun? = null,
    onDismissRun: () -> Unit = {},
    onCancelRun: () -> Unit = {},
    /** The session model (and thinking level) for the toolbar chip; the chip is hidden when null. */
    modelLabel: String? = null,
    /** Opens the model & thinking sheet; when null the chip only shows the model. */
    onOpenModels: (() -> Unit)? = null,
    /** A subagent the message goes to instead of the main session ("Goes to X only"); null for Main. */
    targetName: String? = null,
    /** Sending to [targetName] wakes it up first (it is parked or stopped). */
    targetRevives: Boolean = false,
    /** The field gained or lost focus (an approval arriving mid-typing waits instead of taking over). */
    onFocusChanged: (Boolean) -> Unit = {},
) {
    val colors = OmsStyle.colors
    val haptics = LocalHapticFeedback.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 8.dp)
            .animateContentSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (run != null) {
            CommandRunCard(run, onDismiss = onDismissRun, onCancel = onCancelRun)
        }
        if (pendingNotice != null) {
            PendingWarning(pendingNotice, onBackToRequest)
        }
        if (suggestions.isNotEmpty()) {
            SlashSuggestionList(suggestions, onPickSuggestion)
        } else if (commandsUnsupported) {
            CommandsUnsupportedHint()
        }
        if (targetName == null && (isStreaming || queuedCount > 0)) {
            SteerHint(isStreaming && value.text.isNotBlank(), queuedCount)
        }
        Surface(
            shape = OmsShapes.xl,
            color = colors.raised,
            contentColor = colors.text,
            border = BorderStroke(1.dp, colors.hairline),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column {
                if (targetName != null) TargetLine(targetName, targetRevives)
                ComposerField(
                    value = value,
                    onValueChange = onValueChange,
                    placeholder = when (phase) {
                        Phase.Connecting -> "Connecting…"
                        Phase.Reconnecting -> "Reconnecting…"
                        Phase.Ended, Phase.Failed -> "Disconnected"
                        Phase.Live -> "${if (isStreaming) "Steer" else "Message"} ${targetName ?: "oms"}…"
                    },
                    isCommand = isCommand,
                    onFocusChanged = onFocusChanged,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 6.dp, end = 6.dp, bottom = 6.dp)
                        .height(48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (onOpenCommands != null) {
                        CircleButton(
                            onClick = onOpenCommands,
                            enabled = canSend,
                            fill = Color.Transparent,
                            border = colors.hairline,
                            contentDescription = "Commands",
                        ) {
                            Text(
                                "/",
                                style = OmsStyle.mono,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (canSend) colors.textMuted else colors.textDisabled,
                            )
                        }
                    }
                    Box(Modifier.weight(1f).padding(start = if (onOpenCommands != null) 2.dp else 6.dp, end = 4.dp)) {
                        if (modelLabel != null) ModelChip(modelLabel, onOpenModels)
                    }
                    val hasDraft = value.text.isNotBlank()
                    val mode = if (isStreaming && !hasDraft) ComposerAction.Stop else ComposerAction.Send
                    AnimatedContent(
                        targetState = mode,
                        transitionSpec = {
                            (fadeIn(tween(ActionFadeMs)) + scaleIn(tween(ActionFadeMs), initialScale = 0.85f))
                                .togetherWith(fadeOut(tween(ActionFadeMs)))
                                .using(SizeTransform(clip = false))
                        },
                        contentAlignment = Alignment.CenterEnd,
                        label = "composer-action",
                    ) { action ->
                        when (action) {
                            ComposerAction.Stop -> StopButton(
                                enabled = canSend && !isAborting,
                                aborting = isAborting,
                                label = if (targetName != null) "Stop $targetName" else "Stop agent",
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.Reject)
                                    onStop()
                                },
                            )
                            ComposerAction.Send -> SendButton(
                                enabled = canSend && hasDraft,
                                isCommand = isCommand,
                                steers = isStreaming,
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                                    onSend()
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ComposerField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    placeholder: String,
    isCommand: Boolean,
    onFocusChanged: (Boolean) -> Unit,
) {
    val colors = OmsStyle.colors
    // Commands switch to monospace at nearly the same size, so the field does not jump when "/" is typed.
    val style = if (isCommand) OmsStyle.body.copy(fontFamily = MonoFamily, fontSize = 15.sp) else OmsStyle.body
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .onFocusChanged { onFocusChanged(it.isFocused) }
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 2.dp),
        textStyle = style.copy(color = colors.text),
        cursorBrush = SolidColor(colors.text),
        maxLines = 6,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        decorationBox = { inner ->
            Box {
                if (value.text.isEmpty()) {
                    Text(
                        placeholder,
                        style = OmsStyle.body,
                        color = colors.textFaint,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                inner()
            }
        },
    )
}

/** A 36dp circle inside a 48dp touch box. */
@Composable
private fun CircleButton(
    onClick: () -> Unit,
    enabled: Boolean,
    fill: Color,
    border: Color?,
    contentDescription: String,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(36.dp)
            .clip(CircleShape)
            .background(fill)
            .then(if (border != null) Modifier.border(1.dp, border, CircleShape) else Modifier)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
        content = content,
    )
}

/** "↳ Goes to MobileRepro only": the message skips Main and reaches this subagent. */
@Composable
private fun TargetLine(name: String, revives: Boolean) {
    val colors = OmsStyle.colors
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            Icons.Filled.SubdirectoryArrowRight,
            contentDescription = null,
            tint = colors.textFaint,
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = if (revives) "Revives and goes to $name only" else "Goes to $name only",
            style = OmsStyle.caption,
            color = colors.textFaint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SendButton(enabled: Boolean, isCommand: Boolean, steers: Boolean, onClick: () -> Unit) {
    val colors = OmsStyle.colors
    val fill by animateColorAsState(if (enabled) colors.text else colors.raisedHigh, tween(ActionFadeMs), label = "send-fill")
    val tint by animateColorAsState(if (enabled) colors.onText else colors.textDisabled, tween(ActionFadeMs), label = "send-tint")
    CircleButton(
        onClick = onClick,
        enabled = enabled,
        fill = fill,
        border = null,
        contentDescription = when {
            isCommand -> "Run command"
            steers -> "Send now"
            else -> "Send"
        },
    ) {
        Icon(
            imageVector = if (isCommand) Icons.Filled.PlayArrow else Icons.Filled.ArrowUpward,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(20.dp),
        )
    }
}

/** Stop: the composer's only button while the agent works and the field is empty. */
@Composable
private fun StopButton(enabled: Boolean, aborting: Boolean, label: String, onClick: () -> Unit) {
    val colors = OmsStyle.colors
    val active = enabled || aborting
    val fill = if (active) colors.text else colors.raisedHigh
    val tint = if (active) colors.onText else colors.textDisabled
    CircleButton(
        onClick = onClick,
        enabled = enabled,
        fill = fill,
        border = null,
        contentDescription = label,
    ) {
        if (aborting) {
            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = tint)
        } else {
            Box(Modifier.size(12.dp).background(tint, RoundedCornerShape(3.dp)))
        }
    }
}

/** The model (and thinking level) in a quiet outlined pill; opens the model sheet when [onClick] is set. */
@Composable
private fun ModelChip(label: String, onClick: (() -> Unit)?) {
    val colors = OmsStyle.colors
    val content: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .height(32.dp)
                .padding(start = 12.dp, end = if (onClick != null) 8.dp else 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                label,
                style = OmsStyle.caption,
                fontWeight = FontWeight.Medium,
                color = colors.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (onClick != null) {
                Icon(
                    Icons.Filled.KeyboardArrowDown,
                    contentDescription = null,
                    tint = colors.textFaint,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
    val border = BorderStroke(1.dp, colors.hairline)
    if (onClick != null) {
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = Color.Transparent,
            border = border,
            modifier = Modifier.semantics { contentDescription = "Model $label. Change model and thinking" },
            content = content,
        )
    } else {
        Surface(
            shape = CircleShape,
            color = Color.Transparent,
            border = border,
            modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = "Model $label" },
            content = content,
        )
    }
}

/** While a draft is typed mid-turn: what Send does now, and how many prompts wait in the host's queue. */
@Composable
private fun SteerHint(isStreaming: Boolean, queuedCount: Int) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = if (isStreaming) "Send steers the current turn" else "",
            style = OmsStyle.caption,
            color = OmsStyle.colors.textFaint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (queuedCount > 0) QueuedBadge(queuedCount)
    }
}

@Composable
private fun PendingWarning(notice: PendingNotice, onBackToRequest: () -> Unit) {
    val colors = OmsStyle.colors
    val approval = notice != PendingNotice.Question
    Surface(
        shape = OmsShapes.lg,
        color = colors.elevated,
        contentColor = colors.text,
        border = BorderStroke(1.dp, colors.hairline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = if (approval) Icons.Outlined.WarningAmber else Icons.Outlined.Info,
                contentDescription = null,
                tint = if (approval) colors.warn else colors.textMuted,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = when (notice) {
                    PendingNotice.Approval -> "An approval is waiting. Sending this denies it."
                    PendingNotice.ApprovalElsewhere -> "An approval is waiting for you."
                    PendingNotice.Question -> "The question stays open; your message is delivered after it is answered."
                },
                style = OmsStyle.caption,
                color = colors.textMuted,
                modifier = Modifier.weight(1f).padding(vertical = 8.dp),
            )
            TextButton(
                onClick = onBackToRequest,
                colors = ButtonDefaults.textButtonColors(contentColor = colors.text),
            ) {
                Text(if (approval) "Review" else "Answer", style = OmsStyle.label, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
internal fun QueuedBadge(count: Int) {
    val colors = OmsStyle.colors
    Surface(
        shape = CircleShape,
        color = colors.accentSoft,
        contentColor = colors.onAccentSoft,
    ) {
        Text(
            text = "$count queued",
            style = OmsStyle.caption,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
        )
    }
}

/** Replaces the composer for view-only links: the same floating card, with an explanation. */
@Composable
internal fun ReadOnlyFooter(modifier: Modifier = Modifier) {
    val colors = OmsStyle.colors
    Box(
        modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 8.dp),
    ) {
        Surface(
            shape = OmsShapes.xl,
            color = colors.raised,
            contentColor = colors.text,
            border = BorderStroke(1.dp, colors.hairline),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Icon(Icons.Outlined.Visibility, contentDescription = null, tint = colors.textMuted, modifier = Modifier.size(20.dp))
                Column {
                    Text("View only", style = OmsStyle.label, fontWeight = FontWeight.SemiBold, color = colors.text)
                    Spacer(Modifier.size(2.dp))
                    Text(
                        text = "You can follow along, but this link can't send prompts or answer requests.",
                        style = OmsStyle.caption,
                        color = colors.textMuted,
                    )
                }
            }
        }
    }
}
