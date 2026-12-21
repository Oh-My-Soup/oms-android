package dev.oms.remote.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Computer
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

/**
 * [initialPasteOpen] starts with the paste-a-link card expanded (previews and screenshots).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HomeScreenImpl(
    hosts: List<HostEntry>,
    activeHostId: String?,
    linkError: String?,
    notificationsBlocked: Boolean,
    onOpenHost: (HostEntry) -> Unit,
    onScanQr: () -> Unit,
    onPasteLink: (link: String, name: String) -> Unit,
    onRenameHost: (HostEntry, String) -> Unit,
    onDeleteHost: (HostEntry) -> Unit,
    onRequestNotifications: () -> Unit,
    onOpenDemo: () -> Unit,
    initialPasteOpen: Boolean = false,
    onOpenSettings: (() -> Unit)? = null,
) {
    val colors = OmsStyle.colors
    var renameTarget by remember { mutableStateOf<HostEntry?>(null) }
    var deleteTarget by remember { mutableStateOf<HostEntry?>(null) }
    var pasteOpen by rememberSaveable { mutableStateOf(initialPasteOpen) }
    LaunchedEffect(linkError) { if (linkError != null) pasteOpen = true }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = colors.page,
        contentColor = colors.text,
        topBar = {
            LargeTopAppBar(
                title = { BrandTitle() },
                actions = {
                    if (onOpenSettings != null) {
                        IconButton(onClick = onOpenSettings) {
                            Icon(Icons.Outlined.Settings, contentDescription = "Settings")
                        }
                    }
                },
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = colors.page,
                    scrolledContainerColor = colors.page,
                    titleContentColor = colors.text,
                    actionIconContentColor = colors.textMuted,
                    navigationIconContentColor = colors.text,
                ),
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onScanQr,
                icon = { Icon(Icons.Outlined.QrCodeScanner, contentDescription = null) },
                text = { Text("Scan QR", style = MaterialTheme.typography.labelLarge) },
                shape = CircleShape,
                containerColor = colors.text,
                contentColor = colors.onText,
                elevation = FloatingActionButtonDefaults.elevation(
                    defaultElevation = 2.dp,
                    pressedElevation = 2.dp,
                    focusedElevation = 2.dp,
                    hoveredElevation = 3.dp,
                ),
            )
        },
    ) { inner ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(inner)
                .consumeWindowInsets(inner)
                .imePadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (notificationsBlocked) {
                item(key = "notifications") { NotificationsBanner(onRequestNotifications) }
            }
            if (hosts.isEmpty()) {
                item(key = "empty") { EmptyHosts() }
            } else {
                item(key = "hosts-title") {
                    Text(
                        text = "Saved hosts",
                        style = OmsStyle.caption,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textFaint,
                        modifier = Modifier.padding(start = 4.dp, top = 6.dp, bottom = 2.dp),
                    )
                }
                items(hosts, key = { it.id }) { host ->
                    HostCard(
                        host = host,
                        active = host.id == activeHostId,
                        onOpen = { onOpenHost(host) },
                        onRename = { renameTarget = host },
                        onDelete = { deleteTarget = host },
                    )
                }
            }
            item(key = "paste") {
                PasteLinkSection(
                    expanded = pasteOpen,
                    onToggle = { pasteOpen = !pasteOpen },
                    linkError = linkError,
                    onPasteLink = onPasteLink,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            item(key = "demo") {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    TextButton(
                        onClick = onOpenDemo,
                        colors = ButtonDefaults.textButtonColors(contentColor = colors.textMuted),
                    ) { Text("Demo", style = MaterialTheme.typography.labelLarge) }
                }
            }
        }
    }

    renameTarget?.let { host ->
        RenameDialog(
            host = host,
            onDismiss = { renameTarget = null },
            onConfirm = { name ->
                onRenameHost(host, name)
                renameTarget = null
            },
        )
    }
    deleteTarget?.let { host ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            icon = { Icon(Icons.Outlined.Delete, contentDescription = null) },
            title = { Text("Delete “${host.name}”?") },
            text = { Text("The saved link is removed from this phone. To reconnect you'll need to scan the QR code again.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteHost(host)
                        deleteTarget = null
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = colors.danger),
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(
                    onClick = { deleteTarget = null },
                    colors = ButtonDefaults.textButtonColors(contentColor = colors.text),
                ) { Text("Cancel") }
            },
            containerColor = colors.elevated,
            iconContentColor = colors.danger,
            titleContentColor = colors.text,
            textContentColor = colors.textMuted,
        )
    }
}

/**
 * Accent dot + mono "oms remote". The large app bar composes the title twice (expanded with a
 * headline style, collapsed with a title style); pick the size from the provided style.
 */
@Composable
private fun BrandTitle() {
    val provided = LocalTextStyle.current.fontSize
    val large = provided.isSp && provided.value >= 24f
    val style = if (large) {
        TextStyle(fontFamily = MonoFamily, fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 28.sp)
    } else {
        MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFamily, fontWeight = FontWeight.SemiBold)
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (large) 10.dp else 8.dp),
    ) {
        Box(Modifier.size(8.dp).background(OmsStyle.colors.text, CircleShape))
        Text("oms remote", style = style, color = OmsStyle.colors.text, maxLines = 1)
    }
}

/** Filled monochrome pill colors (text fill, onText label). */
@Composable
private fun homePrimaryColors(): ButtonColors {
    val c = OmsStyle.colors
    return ButtonDefaults.buttonColors(
        containerColor = c.text,
        contentColor = c.onText,
        disabledContainerColor = c.raisedHigh,
        disabledContentColor = c.textDisabled,
    )
}

/** Filled field colors: [container] fill, no indicator line, text-colored cursor. */
@Composable
internal fun homeFieldColors(container: Color): TextFieldColors {
    val c = OmsStyle.colors
    return TextFieldDefaults.colors(
        focusedContainerColor = container,
        unfocusedContainerColor = container,
        disabledContainerColor = container,
        errorContainerColor = c.dangerSoft,
        focusedIndicatorColor = Color.Transparent,
        unfocusedIndicatorColor = Color.Transparent,
        disabledIndicatorColor = Color.Transparent,
        errorIndicatorColor = Color.Transparent,
        focusedTextColor = c.text,
        unfocusedTextColor = c.text,
        errorTextColor = c.text,
        focusedLabelColor = c.textMuted,
        unfocusedLabelColor = c.textFaint,
        errorLabelColor = c.danger,
        focusedPlaceholderColor = c.textFaint,
        unfocusedPlaceholderColor = c.textFaint,
        focusedTrailingIconColor = c.textMuted,
        unfocusedTrailingIconColor = c.textMuted,
        errorTrailingIconColor = c.textMuted,
        errorSupportingTextColor = c.danger,
        cursorColor = c.text,
        errorCursorColor = c.danger,
    )
}

/** An 8dp live dot whose alpha pulses (draw phase only). */
@Composable
private fun LiveDot(color: Color, size: androidx.compose.ui.unit.Dp = 7.dp) {
    val transition = rememberInfiniteTransition(label = "host-live")
    val alpha = transition.animateFloat(
        initialValue = 1f,
        targetValue = 0.35f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Reverse),
        label = "host-live-alpha",
    )
    Box(
        Modifier
            .size(size)
            .graphicsLayer { this.alpha = alpha.value }
            .background(color, CircleShape),
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HostCard(
    host: HostEntry,
    active: Boolean,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = OmsStyle.colors
    val haptics = LocalHapticFeedback.current
    var menuOpen by remember { mutableStateOf(false) }
    Surface(
        shape = OmsShapes.lg,
        color = colors.raised,
        contentColor = colors.text,
        border = if (active) BorderStroke(1.5.dp, colors.textFaint) else null,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(
                    onClickLabel = if (active) "Open session" else "Connect",
                    onLongClickLabel = "Host options",
                    onLongClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        menuOpen = true
                    },
                    onClick = onOpen,
                )
                .padding(start = 16.dp, top = 16.dp, bottom = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(if (active) colors.accentSoft else colors.raisedHigh, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Computer,
                    contentDescription = null,
                    tint = if (active) colors.onAccentSoft else colors.textMuted,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = host.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = host.relayHost,
                    style = OmsStyle.monoSmall,
                    color = colors.textFaint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    modifier = Modifier.padding(top = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AccessBadge(host.canWrite)
                    Text(
                        text = host.lastConnectedMs?.let { relativeTime(it) } ?: "never connected",
                        style = OmsStyle.caption,
                        color = colors.textFaint,
                        maxLines = 1,
                    )
                }
            }
            if (active) {
                Row(
                    modifier = Modifier
                        .background(colors.text, CircleShape)
                        .padding(start = 10.dp, end = 12.dp, top = 5.dp, bottom = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    LiveDot(colors.accent)
                    Text("Open", style = MaterialTheme.typography.labelLarge, color = colors.onText)
                }
            }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(
                        Icons.Filled.MoreVert,
                        contentDescription = "Options for ${host.name}",
                        tint = colors.textMuted,
                    )
                }
                DropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false },
                    shape = OmsShapes.md,
                    containerColor = colors.elevated,
                    tonalElevation = 0.dp,
                    shadowElevation = 6.dp,
                    border = BorderStroke(1.dp, colors.hairline),
                ) {
                    DropdownMenuItem(
                        text = { Text("Rename") },
                        leadingIcon = { Icon(Icons.Outlined.DriveFileRenameOutline, contentDescription = null) },
                        colors = MenuDefaults.itemColors(
                            textColor = colors.text,
                            leadingIconColor = colors.textMuted,
                        ),
                        onClick = {
                            menuOpen = false
                            onRename()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Delete") },
                        leadingIcon = { Icon(Icons.Outlined.Delete, contentDescription = null) },
                        colors = MenuDefaults.itemColors(
                            textColor = colors.danger,
                            leadingIconColor = colors.danger,
                        ),
                        onClick = {
                            menuOpen = false
                            onDelete()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun AccessBadge(canWrite: Boolean) {
    val colors = OmsStyle.colors
    val fg = if (canWrite) colors.onAccentSoft else colors.textMuted
    Row(
        modifier = Modifier
            .clip(OmsShapes.xs)
            .background(if (canWrite) colors.accentSoft else colors.raisedHigh)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            imageVector = if (canWrite) Icons.Outlined.Tune else Icons.Outlined.Visibility,
            contentDescription = null,
            tint = fg,
            modifier = Modifier.size(12.dp),
        )
        Text(
            text = if (canWrite) "control" else "view only",
            style = OmsStyle.caption,
            fontWeight = FontWeight.Medium,
            color = fg,
        )
    }
}

@Composable
private fun NotificationsBanner(onRequestNotifications: () -> Unit) {
    val colors = OmsStyle.colors
    Surface(
        shape = OmsShapes.lg,
        color = colors.warnSoft,
        contentColor = colors.onWarnSoft,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                Icons.Outlined.NotificationsOff,
                contentDescription = null,
                tint = colors.warn,
                modifier = Modifier.size(20.dp),
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Notifications are off", style = MaterialTheme.typography.titleSmall, color = colors.onWarnSoft)
                Text(
                    text = "Allow them to hear when the agent needs your approval or finishes a turn.",
                    style = OmsStyle.bodySmall,
                    color = colors.onWarnSoft,
                )
                Button(
                    onClick = onRequestNotifications,
                    modifier = Modifier.padding(top = 8.dp),
                    shape = CircleShape,
                    colors = homePrimaryColors(),
                ) { Text("Allow notifications", style = MaterialTheme.typography.labelLarge) }
            }
        }
    }
}

@Composable
private fun EmptyHosts() {
    val colors = OmsStyle.colors
    Surface(shape = OmsShapes.xl, color = colors.raised, contentColor = colors.text) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier.size(56.dp).background(colors.accentSoft, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Terminal,
                    contentDescription = null,
                    tint = colors.onAccentSoft,
                    modifier = Modifier.size(28.dp),
                )
            }
            Text(
                "Connect to oms",
                style = MaterialTheme.typography.titleLarge,
                color = colors.text,
                modifier = Modifier.padding(top = 4.dp),
            )
            Text(
                text = "Follow the transcript, send prompts and answer approvals from your phone.",
                style = OmsStyle.bodySmall,
                color = colors.textMuted,
                textAlign = TextAlign.Center,
            )
            Column(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                val code = SpanStyle(
                    fontFamily = MonoFamily,
                    fontSize = 13.sp,
                    background = colors.raisedHigh,
                    color = colors.text,
                )
                Step(1) {
                    Text(
                        text = buildAnnotatedString {
                            append("On your computer, run ")
                            withStyle(code) { append(" /collab ") }
                            append(" in oms.")
                        },
                        style = OmsStyle.bodySmall,
                        color = colors.text,
                    )
                }
                Step(2) {
                    Text(
                        text = "Tap Scan QR and point the camera at the QR code it prints.",
                        style = OmsStyle.bodySmall,
                        color = colors.text,
                    )
                }
                Step(3) {
                    Text(
                        text = "Works anywhere your phone can reach the relay, including over Tailscale. " +
                            "The relay only forwards encrypted traffic.",
                        style = OmsStyle.bodySmall,
                        color = colors.text,
                    )
                }
            }
        }
    }
}

@Composable
private fun Step(number: Int, content: @Composable () -> Unit) {
    val colors = OmsStyle.colors
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(
            modifier = Modifier
                .padding(top = 1.dp)
                .size(20.dp)
                .background(colors.raisedHigh, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text("$number", style = OmsStyle.caption, fontWeight = FontWeight.SemiBold, color = colors.textMuted)
        }
        Box(Modifier.weight(1f)) { content() }
    }
}

/** Fill for fields inside a `raised` card: `page` reads against `raised` in both themes. */
@Composable
@ReadOnlyComposable
private fun fieldOnRaised(): Color = OmsStyle.colors.page

/** Fill for a field inside an `elevated` dialog. */
@Composable
@ReadOnlyComposable
private fun fieldOnElevated(): Color {
    return OmsStyle.colors.raisedOnElevated
}

@Composable
private fun PasteLinkSection(
    expanded: Boolean,
    onToggle: () -> Unit,
    linkError: String?,
    onPasteLink: (link: String, name: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OmsStyle.colors
    var link by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val rotation by animateFloatAsState(if (expanded) 180f else 0f, label = "paste-chevron")
    val fieldColors = homeFieldColors(fieldOnRaised())
    Surface(
        modifier = modifier,
        shape = OmsShapes.lg,
        color = colors.raised,
        contentColor = colors.text,
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClickLabel = if (expanded) "Hide link field" else "Show link field", onClick = onToggle)
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    modifier = Modifier.size(40.dp).background(colors.raisedHigh, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Outlined.Link, contentDescription = null, tint = colors.textMuted, modifier = Modifier.size(20.dp))
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Paste a link", style = MaterialTheme.typography.titleSmall, color = colors.text)
                    Text(
                        text = "Use the link /collab prints when you can't scan.",
                        style = OmsStyle.caption,
                        color = colors.textMuted,
                    )
                }
                Icon(
                    imageVector = Icons.Outlined.ExpandMore,
                    contentDescription = null,
                    tint = colors.textFaint,
                    modifier = Modifier.rotate(rotation),
                )
            }
            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    TextField(
                        value = link,
                        onValueChange = { link = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Collab link") },
                        placeholder = { Text("https://… or room.secret", style = OmsStyle.mono) },
                        isError = linkError != null,
                        supportingText = linkError?.let { error -> { Text(error) } },
                        textStyle = OmsStyle.mono,
                        maxLines = 4,
                        shape = OmsShapes.md,
                        colors = fieldColors,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                        trailingIcon = {
                            IconButton(
                                onClick = {
                                    scope.launch {
                                        val clip = clipboard.getClipEntry()?.clipData
                                        val text = if (clip != null && clip.itemCount > 0) clip.getItemAt(0).text else null
                                        if (!text.isNullOrBlank()) link = text.toString().trim()
                                    }
                                },
                            ) {
                                Icon(Icons.Outlined.ContentPaste, contentDescription = "Paste from clipboard")
                            }
                        },
                    )
                    TextField(
                        value = name,
                        onValueChange = { name = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Name (optional)") },
                        placeholder = { Text("Work laptop") },
                        singleLine = true,
                        shape = OmsShapes.md,
                        colors = fieldColors,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    )
                    Row(Modifier.fillMaxWidth().padding(top = 2.dp), horizontalArrangement = Arrangement.End) {
                        Button(
                            onClick = { onPasteLink(link.trim(), name.trim()) },
                            enabled = link.isNotBlank(),
                            shape = CircleShape,
                            colors = homePrimaryColors(),
                            modifier = Modifier.heightIn(min = 44.dp),
                        ) {
                            Text("Connect", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RenameDialog(host: HostEntry, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    val colors = OmsStyle.colors
    var name by rememberSaveable(host.id) { mutableStateOf(host.name) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rename host") },
        text = {
            TextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Name") },
                singleLine = true,
                shape = OmsShapes.md,
                colors = homeFieldColors(fieldOnElevated()),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(name.trim()) },
                enabled = name.isNotBlank(),
                colors = ButtonDefaults.textButtonColors(contentColor = colors.text, disabledContentColor = colors.textDisabled),
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                colors = ButtonDefaults.textButtonColors(contentColor = colors.textMuted),
            ) { Text("Cancel") }
        },
        containerColor = colors.elevated,
        titleContentColor = colors.text,
        textContentColor = colors.textMuted,
    )
}
