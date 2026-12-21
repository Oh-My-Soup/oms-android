package dev.oms.remote.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.StopCircle
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarVisuals
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.oms.remote.protocol.api.AgentCommand
import dev.oms.remote.protocol.api.AgentInfo
import dev.oms.remote.protocol.api.AgentTranscript
import dev.oms.remote.protocol.api.ConnectionStatus
import dev.oms.remote.protocol.api.ModelName
import dev.oms.remote.protocol.api.PendingRequest
import dev.oms.remote.protocol.api.Phase
import dev.oms.remote.protocol.api.RemoteActions
import dev.oms.remote.protocol.api.RequestKind
import dev.oms.remote.protocol.api.SessionHeaderInfo
import dev.oms.remote.protocol.api.SessionUiState
import dev.oms.remote.protocol.api.Toast
import dev.oms.remote.protocol.api.ToastLevel
import dev.oms.remote.protocol.api.TranscriptItem
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/** Bare commands that open the model/thinking picker on the computer; the app opens its own sheet instead. */
private val PickerCommands = setOf("/model", "/models", "/switch", "/effort")

/** Commands a subagent's chat runs on that agent (oh-my-soup hosts with per-agent model control; older ones take only /btw). */
private val AgentPanelCommands = setOf("btw", "model", "models", "switch", "effort")

/** Characters of the prompt the rewind confirmation quotes. */
private const val RewindPreviewChars = 160

/** Pause after the last keystroke before asking the host for argument completions. */
private const val CompletionDebounceMs = 150L

/** How long a just-answered ask step stays on screen while the host sends the next one. */
private const val FollowUpHoldMs = 1_200L

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SessionScreenImpl(
    state: SessionUiState,
    actions: RemoteActions,
    onBack: () -> Unit,
    onDisconnect: () -> Unit,
    onRescan: () -> Unit,
) {
    val header = rememberEqual(state.header)
    val connection = rememberEqual(state.connection)
    val pending = rememberEqual(state.pending)
    val agents = rememberEqual(state.agents)
    val phase = connection.phase
    val live = phase == Phase.Live
    val writable = live && !state.readOnly
    val isStreaming = header?.isStreaming == true

    val snackbarHostState = remember { SnackbarHostState() }
    ToastEffect(state.toasts, snackbarHostState, actions)

    var showAgents by rememberSaveable { mutableStateOf(false) }
    var showCommands by rememberSaveable { mutableStateOf(false) }
    var showModels by rememberSaveable { mutableStateOf(false) }
    // The model sheet for the focused subagent: picks go to that agent only.
    var showAgentModels by rememberSaveable { mutableStateOf(false) }
    // The prompt whose "Rewind to here" waits for confirmation.
    var confirmRewind by remember { mutableStateOf<TranscriptItem.User?>(null) }

    // The subagent whose chat is open (null = Main). Its transcript streams in while it is focused.
    var focusId by rememberSaveable { mutableStateOf<String?>(null) }
    val focused = focusId?.let { id -> agents.firstOrNull { it.id == id && it.kind != "main" } }
    LaunchedEffect(focusId, agents) {
        // The agent list is known and the focused agent left it: back to Main.
        if (focusId != null && agents.isNotEmpty() && focused == null) focusId = null
    }
    DisposableEffect(focusId) {
        actions.watchAgent(focusId)
        onDispose { actions.watchAgent(null) }
    }
    BackHandler(enabled = focusId != null) { focusId = null }
    val focusAgent: (String?) -> Unit = { id ->
        focusId = id
        showAgents = false
    }

    // One draft for Main, one per subagent.
    var mainDraft by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue("")) }
    val agentDrafts = remember { mutableStateMapOf<String, TextFieldValue>() }
    val draftValue = focusId?.let { agentDrafts[it] } ?: if (focusId == null) mainDraft else TextFieldValue("")
    val setDraftValue: (TextFieldValue) -> Unit = { v ->
        val id = focusId
        if (id != null) agentDrafts[id] = v else mainDraft = v
    }
    val draft = draftValue.text
    val setDraft: (String) -> Unit = { setDraftValue(TextFieldValue(it, selection = TextRange(it.length))) }
    val controls = state.controls
    val commands = rememberEqual(state.commands)
    val isCommandDraft = controls.commands && draft.trimStart().startsWith("/")
    var composerFocused by remember { mutableStateOf(false) }
    // The host completes a command's argument (`/switch @sm` → model selectors) from its own completers.
    LaunchedEffect(draft, isCommandDraft) {
        if (!isCommandDraft) return@LaunchedEffect
        delay(CompletionDebounceMs)
        actions.complete(draft)
    }
    val completions = state.completions
    val inAgent = focusId != null
    val suggestions = remember(draft, commands, controls.commands, completions, inAgent) {
        val hostCompletions = completions?.takeIf { it.text == draft }?.items.orEmpty()
        when {
            !controls.commands -> emptyList()
            // A subagent's chat runs /btw and the agent's own /model, /switch and /effort.
            inAgent && hostCompletions.isNotEmpty() && draft.substringBefore(' ').removePrefix("/") in AgentPanelCommands ->
                argumentSuggestions(draft, hostCompletions)
            inAgent -> commands?.let { all -> slashSuggestions(draft, all.filter { it.name in AgentPanelCommands }) }.orEmpty()
            hostCompletions.isNotEmpty() -> argumentSuggestions(draft, hostCompletions)
            commands != null -> slashSuggestions(draft, commands)
            else -> emptyList()
        }
    }
    // A finished rewind hands back the prompt it went past, to edit and send again.
    val rewound = state.rewoundPrompt
    LaunchedEffect(rewound?.id) {
        if (rewound == null) return@LaunchedEffect
        setDraft(rewound.text)
        actions.consumeRewoundPrompt(rewound.id)
    }
    val latestRun = state.commandRuns.lastOrNull()
    val runCommand: (String) -> Unit = { text ->
        if (controls.modelPicker && text.trim() in PickerCommands) {
            // On the computer these open a picker; here the native sheet is that picker.
            showModels = true
            setDraft("")
        } else {
            actions.runCommand(text)
            setDraft("")
        }
    }
    // reqId of the request the user chose to put aside to type a message instead.
    var composeForReq by rememberSaveable { mutableStateOf<Long?>(null) }

    // A just-answered ask step, shown disabled until the host's follow-up request arrives.
    var answered by remember { mutableStateOf<PendingRequest?>(null) }
    var answeredUntil by remember { mutableLongStateOf(0L) }
    LaunchedEffect(answeredUntil) {
        val wait = answeredUntil - System.currentTimeMillis()
        if (wait > 0) delay(wait)
        answered = null
    }

    val respond: (PendingRequest, String?) -> Unit = { request, value ->
        actions.respond(request.reqId, value)
        val expectsFollowUp = !request.isApproval && value != PendingRequest.CHAT &&
            !(request.kind == RequestKind.Select && value == null)
        if (expectsFollowUp) {
            answered = optimisticToggle(request, value)
            answeredUntil = System.currentTimeMillis() + FollowUpHoldMs
        } else {
            answered = null
        }
    }

    val firstRequest = pending.firstOrNull()
    val ghost = if (firstRequest == null) answered else null
    val panelRequest = firstRequest ?: ghost
    // A request that comes to the head of the queue while the user is typing waits behind a notice
    // instead of taking the composer (and the keyboard) away; "Review" brings it up. Decided here,
    // in composition, so the panel never replaces the field for even one frame.
    var headReqId by rememberSaveable { mutableStateOf<Long?>(null) }
    if (firstRequest?.reqId != headReqId) {
        if (firstRequest != null && (composerFocused || draft.isNotBlank())) composeForReq = firstRequest.reqId
        headReqId = firstRequest?.reqId
    }
    val composing = firstRequest != null && composeForReq == firstRequest.reqId

    val subagents = agents.count { it.kind != "main" }
    val runningSubagents = agents.count { it.kind != "main" && it.status == "running" }
    val lastItem = state.items.lastOrNull()
    val showWorking = isStreaming && !(lastItem is TranscriptItem.Assistant && lastItem.streaming)
    val agentLinks = remember(agents) { agentLinksOf(agents) { id -> focusId = id } }

    // The focused subagent's chat.
    val agentTx = state.agentTranscript?.takeIf { it.agentId == focusId }
    val agentRunning = focused?.status == "running"
    val agentLast = agentTx?.items?.lastOrNull()
    val agentWorking = agentRunning && !(agentLast is TranscriptItem.Assistant && agentLast.streaming)
    // The composer's model chip: "Claude Opus 4.5 · high".
    val modelLabel = header?.let { h ->
        ModelName.short(h.modelName ?: h.modelId)?.let { name ->
            listOfNotNull(name, h.thinkingLevel?.takeIf { it.isNotBlank() }).joinToString(" · ")
        }
    }

    Scaffold(
        topBar = {
            if (focusId != null) {
                AgentTopBar(
                    agentId = focusId!!,
                    agent = focused,
                    connection = connection,
                    controlsEnabled = writable,
                    runningSubagents = runningSubagents,
                    subagents = subagents,
                    onMain = { focusId = null },
                    onAgents = { showAgents = true },
                    onCommand = { command -> focused?.let { actions.agentCommand(it.id, command, null) } },
                    onAskAside = if (writable && controls.commands) ({ setDraft("/btw ") }) else null,
                )
            } else {
                SessionTopBar(
                    header = header,
                    hostLabel = state.hostLabel,
                    connection = connection,
                    readOnly = state.readOnly,
                    runningSubagents = runningSubagents,
                    subagents = subagents,
                    onBack = onBack,
                    onAgents = { showAgents = true },
                    onDisconnect = onDisconnect,
                    onModels = if (writable) ({ showModels = true }) else null,
                    onCommands = if (writable && controls.commands) ({ showCommands = true }) else null,
                )
            }
        },
        containerColor = OmsStyle.colors.page,
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal),
    ) { inner ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(inner)
                .consumeWindowInsets(inner)
                .imePadding(),
        ) {
            ConnectionBanner(connection, onRetry = actions::reconnectNow, onRescan = onRescan)
            BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
                // The panel draws its own margins and nav-bar inset inside this cap.
                val panelMax = maxHeight * 0.7f
                // The transcript sits above the floating composer, which has no background of its own:
                // the page color runs under both, and the transcript fades out at its bottom edge.
                Column(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxWidth().weight(1f)) {
                        CompositionLocalProvider(LocalAgentLinks provides agentLinks) {
                            // Keyed so each chat keeps its own scroll position and follow state.
                            key(focusId) {
                                if (focusId == null) {
                                    Transcript(
                                        items = state.items,
                                        hasOlder = state.hasOlder,
                                        loadingOlder = state.loadingOlder,
                                        showWorking = showWorking,
                                        aborting = header?.isAborting == true,
                                        phase = phase,
                                        onLoadOlder = actions::loadOlder,
                                        modifier = Modifier.fillMaxSize(),
                                        onRewind = if (writable && controls.rewind) ({ confirmRewind = it }) else null,
                                        isStreaming = isStreaming,
                                    )
                                } else {
                                    Transcript(
                                        items = agentTx?.items.orEmpty(),
                                        hasOlder = false,
                                        loadingOlder = false,
                                        showWorking = agentWorking,
                                        aborting = false,
                                        phase = phase,
                                        onLoadOlder = {},
                                        modifier = Modifier.fillMaxSize(),
                                        isStreaming = agentRunning,
                                        empty = { AgentChatEmpty(focused?.displayName ?: "This agent", agentTx, focused?.hasSessionFile) },
                                    )
                                }
                            }
                        }
                        ToastHost(snackbarHostState, Modifier.align(Alignment.BottomCenter))
                    }
                    when {
                        state.readOnly -> ReadOnlyFooter()
                        panelRequest != null && !composing -> PendingPanel(
                            request = panelRequest,
                            total = pending.size.coerceAtLeast(1),
                            enabled = live,
                            waiting = ghost != null,
                            isStreaming = isStreaming,
                            onRespond = respond,
                            onStop = actions::abort,
                            onWriteInstead = { composeForReq = firstRequest?.reqId },
                            modifier = Modifier.heightIn(max = panelMax),
                        )
                        focusId != null -> {
                            val agentId = focusId!!
                            val name = focused?.displayName ?: "agent"
                            Composer(
                                value = draftValue,
                                onValueChange = setDraftValue,
                                phase = phase,
                                canSend = writable && focused != null,
                                isStreaming = agentRunning,
                                isAborting = false,
                                queuedCount = 0,
                                pendingNotice = when {
                                    firstRequest == null -> null
                                    firstRequest.isApproval -> PendingNotice.ApprovalElsewhere
                                    else -> PendingNotice.Question
                                },
                                onBackToRequest = { composeForReq = null },
                                onSend = {
                                    val text = draft.trim()
                                    when {
                                        text.isEmpty() -> Unit
                                        isCommandDraft && controls.modelPicker && text in PickerCommands -> showAgentModels = true
                                        isCommandDraft -> {
                                            actions.runAgentCommand(agentId, text)
                                            setDraft("")
                                        }
                                        else -> {
                                            actions.agentCommand(agentId, AgentCommand.Chat, text)
                                            setDraft("")
                                        }
                                    }
                                },
                                onStop = { actions.agentCommand(agentId, AgentCommand.Kill, null) },
                                suggestions = suggestions,
                                onPickSuggestion = { setDraft(it.insert) },
                                commandsUnsupported = live && !controls.commands && draft.trimStart().startsWith("/"),
                                isCommand = isCommandDraft,
                                run = latestRun,
                                onDismissRun = { latestRun?.let { actions.dismissCommandRun(it.id) } },
                                onCancelRun = { latestRun?.let { actions.cancelCommandRun(it.id) } },
                                modelLabel = focused?.progress?.model?.let(::shortModelName),
                                onOpenModels = if (writable && controls.modelPicker && focused != null) ({ showAgentModels = true }) else null,
                                targetName = name,
                                targetRevives = focused?.status == "parked" || focused?.status == "aborted",
                                onFocusChanged = { composerFocused = it },
                            )
                        }
                        else -> Composer(
                            value = draftValue,
                            onValueChange = setDraftValue,
                            phase = phase,
                            canSend = writable,
                            isStreaming = isStreaming,
                            isAborting = header?.isAborting == true,
                            queuedCount = header?.queuedCount ?: 0,
                            pendingNotice = when {
                                firstRequest == null -> null
                                firstRequest.isApproval -> PendingNotice.Approval
                                else -> PendingNotice.Question
                            },
                            onBackToRequest = { composeForReq = null },
                            onSend = {
                                val text = draft.trim()
                                when {
                                    text.isEmpty() -> Unit
                                    isCommandDraft -> runCommand(text)
                                    else -> {
                                        actions.sendPrompt(text)
                                        setDraft("")
                                    }
                                }
                            },
                            onStop = actions::abort,
                            suggestions = suggestions,
                            onPickSuggestion = { setDraft(it.insert) },
                            commandsUnsupported = live && !controls.commands && draft.trimStart().startsWith("/"),
                            onOpenCommands = if (controls.commands) ({ showCommands = true }) else null,
                            isCommand = isCommandDraft,
                            run = latestRun,
                            onDismissRun = { latestRun?.let { actions.dismissCommandRun(it.id) } },
                            onCancelRun = { latestRun?.let { actions.cancelCommandRun(it.id) } },
                            modelLabel = modelLabel,
                            onOpenModels = if (writable && controls.modelPicker) ({ showModels = true }) else null,
                            onFocusChanged = { composerFocused = it },
                        )
                    }
                }
            }
        }
    }

    if (showCommands) {
        CommandPaletteSheet(
            commands = commands,
            onDismiss = { showCommands = false },
            onPick = { command ->
                showCommands = false
                when {
                    controls.modelPicker && "/${command.name}" in PickerCommands -> showModels = true
                    command.takesArgs -> setDraft("/${command.name} ")
                    else -> runCommand("/${command.name}")
                }
            },
        )
    }

    if (showModels) {
        ModelSheet(
            supported = controls.modelPicker,
            commandsAvailable = controls.commands,
            catalog = state.models,
            loading = state.loadingModels,
            currentModelName = header?.modelName ?: header?.modelId,
            currentThinking = header?.thinkingLevel,
            onLoad = actions::loadModels,
            onDismiss = { showModels = false },
            onPickModel = { model ->
                showModels = false
                actions.setModel(model.provider, model.id)
            },
            onPickThinking = actions::setThinking,
            onSearch = actions::searchModels,
        )
    }

    val agentForModels = focused
    if (showAgentModels && agentForModels != null) {
        ModelSheet(
            supported = controls.modelPicker,
            commandsAvailable = controls.commands,
            catalog = state.models,
            loading = state.loadingModels,
            currentModelName = agentForModels.progress?.model?.let(::shortModelName),
            currentThinking = null,
            onLoad = actions::loadModels,
            onDismiss = { showAgentModels = false },
            onPickModel = { model ->
                showAgentModels = false
                actions.runAgentCommand(agentForModels.id, "/switch ${model.selector ?: model.key}")
            },
            onPickThinking = { level -> actions.runAgentCommand(agentForModels.id, "/effort ${level.trim()}") },
            onSearch = actions::searchModels,
        )
    } else if (showAgentModels) {
        showAgentModels = false
    }

    confirmRewind?.let { prompt ->
        RewindDialog(
            prompt = prompt,
            busy = isStreaming,
            onConfirm = {
                confirmRewind = null
                actions.rewind(prompt.key)
            },
            onDismiss = { confirmRewind = null },
        )
    }

    if (showAgents) {
        AgentsSheet(
            agents = agents,
            focusedId = focusId,
            mainBusy = isStreaming,
            onDismiss = { showAgents = false },
            onFocus = focusAgent,
        )
    }
}

/** Confirmation for "Rewind to here": the computer's session goes back to before [prompt]. */
@Composable
private fun RewindDialog(prompt: TranscriptItem.User, busy: Boolean, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rewind to here?") },
        text = {
            Text(
                if (busy) {
                    "The agent is still working. Stop it first, then rewind."
                } else {
                    "The session on the computer goes back to before this prompt. The later turns stay there as a " +
                        "branch, and the prompt comes back in your composer to edit and send again.\n\n" +
                        "\u201c${prompt.text.take(RewindPreviewChars)}${if (prompt.text.length > RewindPreviewChars) "\u2026" else ""}\u201d"
                },
            )
        },
        confirmButton = { TextButton(onClick = onConfirm, enabled = !busy) { Text("Rewind") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** For a multi-select toggle, flip the option locally so the waiting panel already shows the new check. */
private fun optimisticToggle(request: PendingRequest, value: String?): PendingRequest {
    if (request.selectionMarker != "checkbox" || value == null) return request
    val index = request.options.indexOfFirst { it.label == value }
    if (index < 0 || index >= request.markableCount) return request
    val checked = if (index in request.checkedIndices) request.checkedIndices - index else request.checkedIndices + index
    return request.copy(checkedIndices = checked)
}

// ---------------------------------------------------------------------------------------------
// Top bar
// ---------------------------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SessionTopBar(
    header: SessionHeaderInfo?,
    hostLabel: String,
    connection: ConnectionStatus,
    readOnly: Boolean,
    runningSubagents: Int,
    subagents: Int,
    onBack: () -> Unit,
    onAgents: () -> Unit,
    onDisconnect: () -> Unit,
    onModels: (() -> Unit)?,
    onCommands: (() -> Unit)?,
) {
    val colors = OmsStyle.colors
    TopAppBar(
        title = {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ConnectionDot(connection.phase)
                    Box(Modifier.width(8.dp))
                    Text(
                        text = header?.title ?: hostLabel,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                HeaderSubtitle(
                    header,
                    hostLabel,
                    connection.phase,
                    // The model lives in the composer's chip; only a view-only link, which has no composer, shows it here.
                    showModel = readOnly,
                    modifier = if (onModels != null && header != null) Modifier.clickable(onClick = onModels) else Modifier,
                )
            }
        },
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
        },
        actions = {
            if (readOnly) ReadOnlyBadge()
            AgentsPill(runningSubagents, subagents, onAgents)
            Box {
                var menuOpen by remember { mutableStateOf(false) }
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Filled.MoreVert, contentDescription = "More options")
                }
                val itemColors = MenuDefaults.itemColors(textColor = colors.text, leadingIconColor = colors.textMuted)
                DropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false },
                    shape = OmsShapes.md,
                    containerColor = colors.elevated,
                    tonalElevation = 0.dp,
                    border = BorderStroke(1.dp, colors.hairline),
                ) {
                    if (onModels != null) {
                        DropdownMenuItem(
                            text = { Text("Model & thinking") },
                            leadingIcon = { Icon(Icons.Outlined.Psychology, contentDescription = null) },
                            colors = itemColors,
                            onClick = {
                                menuOpen = false
                                onModels()
                            },
                        )
                    }
                    if (onCommands != null) {
                        DropdownMenuItem(
                            text = { Text("Commands") },
                            leadingIcon = { Text("/", style = OmsStyle.mono, fontWeight = FontWeight.Bold) },
                            colors = itemColors,
                            onClick = {
                                menuOpen = false
                                onCommands()
                            },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(if (subagents > 0) "Agents ($subagents)" else "Agents") },
                        leadingIcon = { Icon(Icons.Outlined.AccountTree, contentDescription = null) },
                        colors = itemColors,
                        onClick = {
                            menuOpen = false
                            onAgents()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Disconnect") },
                        leadingIcon = { Icon(Icons.AutoMirrored.Outlined.Logout, contentDescription = null) },
                        colors = itemColors,
                        onClick = {
                            menuOpen = false
                            onDisconnect()
                        },
                    )
                }
            }
        },
        expandedHeight = 56.dp,
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = colors.page,
            scrolledContainerColor = colors.page,
            navigationIconContentColor = colors.text,
            titleContentColor = colors.text,
            actionIconContentColor = colors.text,
        ),
    )
}

/** "collab-web · ◔ 42%": the working directory and the context meter (plus the model on view-only links). */
@Composable
private fun HeaderSubtitle(
    header: SessionHeaderInfo?,
    hostLabel: String,
    phase: Phase,
    showModel: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = OmsStyle.colors
    Row(
        modifier = modifier.padding(start = 16.dp, top = 1.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        val text = when {
            header == null -> if (phase == Phase.Connecting) "Connecting…" else hostLabel
            else -> listOfNotNull(
                // With the model alongside, keep only the last folder so the model still fits.
                header.cwd?.takeIf { it.isNotBlank() }?.let { shortenPath(it, maxLen = if (showModel) 16 else 24) },
                if (showModel) ModelName.short(header.modelName ?: header.modelId) else null,
                if (showModel) header.thinkingLevel?.takeIf { it.isNotBlank() } else null,
            ).joinToString(" · ").ifEmpty { hostLabel }
        }
        Text(
            text = text,
            style = OmsStyle.caption,
            color = colors.textFaint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        val percent = header?.contextPercent
        if (percent != null) {
            Text("·", style = OmsStyle.caption, color = colors.textFaint)
            ContextMeter(percent)
        }
    }
}

@Composable
private fun ContextMeter(percent: Double) {
    val colors = OmsStyle.colors
    val color = when {
        percent >= 90 -> colors.danger
        percent >= 75 -> colors.warn
        else -> colors.textMuted
    }
    val rounded = percent.roundToInt().coerceIn(0, 100)
    Row(
        modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = "Context $rounded percent used" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        CircularProgressIndicator(
            progress = { (percent / 100.0).toFloat().coerceIn(0f, 1f) },
            modifier = Modifier.size(10.dp),
            color = color,
            strokeWidth = 1.75.dp,
            trackColor = colors.divider,
            gapSize = 0.dp,
        )
        Text("$rounded%", style = OmsStyle.caption, color = if (percent >= 75) color else colors.textFaint)
    }
}

@Composable
private fun ConnectionDot(phase: Phase) {
    val colors = OmsStyle.colors
    val color = when (phase) {
        Phase.Live -> colors.accent
        Phase.Connecting, Phase.Reconnecting -> colors.warn
        Phase.Ended, Phase.Failed -> colors.danger
    }
    val label = when (phase) {
        Phase.Live -> "Connected"
        Phase.Connecting -> "Connecting"
        Phase.Reconnecting -> "Reconnecting"
        Phase.Ended -> "Session ended"
        Phase.Failed -> "Connection failed"
    }
    val dot = Modifier
        .semantics { contentDescription = label }
        .size(8.dp)
    if (phase == Phase.Connecting || phase == Phase.Reconnecting) {
        // Only animate while pulsing so a live session schedules no frames.
        val transition = rememberInfiniteTransition(label = "dot")
        val alpha = transition.animateFloat(
            initialValue = 1f,
            targetValue = 0.3f,
            animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
            label = "dot-alpha",
        )
        Box(dot.graphicsLayer { this.alpha = alpha.value }.background(color, CircleShape))
    } else {
        Box(dot.background(color, CircleShape))
    }
}

/** An outlined eye pill; the footer card under the transcript spells out what view-only means. */
@Composable
private fun ReadOnlyBadge() {
    val colors = OmsStyle.colors
    Surface(
        shape = CircleShape,
        color = Color.Transparent,
        contentColor = colors.textMuted,
        border = BorderStroke(1.dp, colors.hairline),
        modifier = Modifier
            .padding(end = 6.dp)
            .semantics { contentDescription = "View only" },
    ) {
        Box(Modifier.height(28.dp).padding(horizontal = 9.dp), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Visibility, contentDescription = null, modifier = Modifier.size(15.dp))
        }
    }
}

/**
 * The agents pill, always in the header: a live dot and the running count while subagents work,
 * otherwise the total. Opens the agents hub.
 */
@Composable
private fun AgentsPill(running: Int, total: Int, onClick: () -> Unit) {
    val colors = OmsStyle.colors
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = Color.Transparent,
        contentColor = colors.text,
        border = BorderStroke(1.dp, colors.hairline),
        modifier = Modifier
            .padding(end = 2.dp)
            .semantics {
                contentDescription = when {
                    running > 0 -> "$running of $total subagents running. Show agents"
                    else -> "Agents. Show agents"
                }
            },
    ) {
        Row(
            modifier = Modifier.height(30.dp).padding(start = 10.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (running > 0) {
                StatusDot(color = OmsStyle.status.live, pulsing = true)
            } else {
                Icon(Icons.Outlined.AccountTree, contentDescription = null, modifier = Modifier.size(14.dp), tint = colors.textMuted)
            }
            Text(
                if (running > 0) "$running" else if (total > 0) "$total" else "Agents",
                style = OmsStyle.label,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

/** The header of a subagent's chat: "Main / Name", what it is, and its controls. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AgentTopBar(
    agentId: String,
    agent: AgentInfo?,
    connection: ConnectionStatus,
    controlsEnabled: Boolean,
    runningSubagents: Int,
    subagents: Int,
    onMain: () -> Unit,
    onAgents: () -> Unit,
    onCommand: (AgentCommand) -> Unit,
    onAskAside: (() -> Unit)?,
) {
    val colors = OmsStyle.colors
    val status = agent?.status
    TopAppBar(
        title = {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusDot(
                        color = if (connection.phase == Phase.Live && status != null) agentStatusColor(status) else colors.textFaint,
                        pulsing = status == "running",
                    )
                    Box(Modifier.width(8.dp))
                    Text(
                        "Main",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textFaint,
                        maxLines = 1,
                        modifier = Modifier.clickable(onClickLabel = "Back to Main", onClick = onMain),
                    )
                    Text(" / ", style = MaterialTheme.typography.titleMedium, color = colors.textDisabled)
                    Text(
                        agent?.displayName ?: agentId,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = agent?.let { a ->
                        listOfNotNull(agentMeta(a).ifBlank { null }, a.progress?.model?.let(::shortModelName)).joinToString(" · ")
                    } ?: "not in the agent list",
                    style = OmsStyle.caption,
                    color = colors.textFaint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 16.dp, top = 1.dp),
                )
            }
        },
        navigationIcon = {
            IconButton(onClick = onMain) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to Main")
            }
        },
        actions = {
            AgentsPill(runningSubagents, subagents, onAgents)
            Box {
                var menuOpen by remember { mutableStateOf(false) }
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Filled.MoreVert, contentDescription = "Agent options")
                }
                val itemColors = MenuDefaults.itemColors(textColor = colors.text, leadingIconColor = colors.textMuted)
                DropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false },
                    shape = OmsShapes.md,
                    containerColor = colors.elevated,
                    tonalElevation = 0.dp,
                    border = BorderStroke(1.dp, colors.hairline),
                ) {
                    if (onAskAside != null) {
                        DropdownMenuItem(
                            text = { Text("Ask on the side (/btw)") },
                            leadingIcon = { Text("/", style = OmsStyle.mono, fontWeight = FontWeight.Bold) },
                            colors = itemColors,
                            onClick = {
                                menuOpen = false
                                onAskAside()
                            },
                        )
                    }
                    if (status == "running" || status == "idle") {
                        DropdownMenuItem(
                            text = { Text("Stop this agent") },
                            leadingIcon = { Icon(Icons.Outlined.StopCircle, contentDescription = null) },
                            enabled = controlsEnabled,
                            colors = MenuDefaults.itemColors(textColor = colors.danger, leadingIconColor = colors.danger),
                            onClick = {
                                menuOpen = false
                                onCommand(AgentCommand.Kill)
                            },
                        )
                    }
                    if (status == "parked" || status == "aborted") {
                        DropdownMenuItem(
                            text = { Text("Revive") },
                            leadingIcon = { Icon(Icons.Outlined.Replay, contentDescription = null) },
                            enabled = controlsEnabled,
                            colors = itemColors,
                            onClick = {
                                menuOpen = false
                                onCommand(AgentCommand.Revive)
                            },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Back to Main") },
                        leadingIcon = { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null) },
                        colors = itemColors,
                        onClick = {
                            menuOpen = false
                            onMain()
                        },
                    )
                }
            }
        },
        expandedHeight = 56.dp,
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = colors.page,
            scrolledContainerColor = colors.page,
            navigationIconContentColor = colors.text,
            titleContentColor = colors.text,
            actionIconContentColor = colors.text,
        ),
    )
}

/** A subagent's chat before it has lines: loading, unreadable, or not started. */
@Composable
private fun AgentChatEmpty(name: String, transcript: AgentTranscript?, hasSessionFile: Boolean?) {
    val colors = OmsStyle.colors
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when {
            hasSessionFile != false && (transcript == null || (transcript.loading && transcript.error == null)) -> {
                CircularProgressIndicator(Modifier.size(20.dp), color = colors.textMuted, strokeWidth = 2.dp)
                Text("Reading $name's chat…", style = OmsStyle.bodySmall, color = colors.textMuted)
            }
            hasSessionFile == false -> {
                Text("$name has no transcript yet", style = OmsStyle.label, fontWeight = FontWeight.SemiBold, color = colors.text)
                Text("It shows up once the agent starts writing.", style = OmsStyle.caption, color = colors.textMuted)
            }
            transcript?.error != null -> {
                Text("Can't read $name's chat", style = OmsStyle.label, fontWeight = FontWeight.SemiBold, color = colors.text)
                Text(transcript.error.orEmpty(), style = OmsStyle.caption, color = colors.textMuted)
            }
            else -> Text("No messages yet", style = OmsStyle.bodySmall, color = colors.textMuted)
        }
    }
}

/** "anthropic/claude-sonnet-4-5" → "claude-sonnet-4-5". */
private fun shortModelName(model: String): String = ModelName.short(model) ?: model

// ---------------------------------------------------------------------------------------------
// Connection banner
// ---------------------------------------------------------------------------------------------

@Composable
private fun rememberSecondsUntil(targetMs: Long?): Long? {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(targetMs) {
        while (targetMs != null) {
            now = System.currentTimeMillis()
            if (now >= targetMs) break
            delay(250)
        }
    }
    return targetMs?.let { ((it - now).coerceAtLeast(0) + 999) / 1000 }
}

/** A floating rounded card under the top bar: warn while reconnecting, danger once the room is gone. */
@Composable
private fun BannerCard(container: Color, content: Color, body: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 2.dp, bottom = 6.dp),
        shape = OmsShapes.md,
        color = container,
        contentColor = content,
        content = body,
    )
}

@Composable
private fun ConnectionBanner(connection: ConnectionStatus, onRetry: () -> Unit, onRescan: () -> Unit) {
    val colors = OmsStyle.colors
    Box(Modifier.fillMaxWidth().animateContentSize()) {
        when (connection.phase) {
            Phase.Live -> Unit
            Phase.Connecting -> LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().height(2.dp),
                color = colors.textMuted,
                trackColor = colors.divider,
                gapSize = 0.dp,
            )
            Phase.Reconnecting -> {
                val seconds = rememberSecondsUntil(connection.nextRetryAtMs)
                BannerCard(colors.warnSoft, colors.onWarnSoft) {
                    Row(
                        modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        SpinningSyncIcon(colors.warn)
                        Text(
                            text = buildString {
                                append("Reconnecting")
                                if (seconds != null && seconds > 0) append(" in ${seconds}s") else append("…")
                                if (connection.attempt > 0) append(" · attempt ${connection.attempt}")
                            },
                            style = OmsStyle.label,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            onClick = onRetry,
                            colors = ButtonDefaults.textButtonColors(contentColor = colors.onWarnSoft),
                        ) { Text("Retry now", style = OmsStyle.label, fontWeight = FontWeight.SemiBold) }
                    }
                }
            }
            Phase.Ended, Phase.Failed -> BannerCard(colors.dangerSoft, colors.onDangerSoft) {
                Row(
                    modifier = Modifier.padding(start = 14.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = if (connection.phase == Phase.Ended) Icons.Outlined.LinkOff else Icons.Outlined.ErrorOutline,
                        contentDescription = null,
                        tint = colors.danger,
                        modifier = Modifier.size(20.dp),
                    )
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = if (connection.phase == Phase.Ended) "Session ended" else "Connection failed",
                            style = OmsStyle.label,
                            fontWeight = FontWeight.SemiBold,
                        )
                        val message = connection.message
                        if (!message.isNullOrBlank()) {
                            Text(message, style = OmsStyle.caption, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Button(
                        onClick = onRescan,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = colors.text, contentColor = colors.onText),
                        contentPadding = PaddingValues(start = 12.dp, end = 14.dp),
                        modifier = Modifier.height(36.dp),
                    ) {
                        Icon(Icons.Outlined.QrCodeScanner, contentDescription = null, modifier = Modifier.size(16.dp))
                        Box(Modifier.width(6.dp))
                        Text("Scan new link", style = OmsStyle.label, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

/** The reconnect icon turns while the banner is up (draw-phase rotation, no recomposition per frame). */
@Composable
private fun SpinningSyncIcon(tint: Color) {
    val transition = rememberInfiniteTransition(label = "sync")
    val turn = transition.animateFloat(
        initialValue = 0f,
        targetValue = -360f,
        animationSpec = infiniteRepeatable(tween(1_600, easing = LinearEasing)),
        label = "sync-turn",
    )
    Icon(
        Icons.Outlined.Sync,
        contentDescription = null,
        tint = tint,
        modifier = Modifier.size(18.dp).graphicsLayer { rotationZ = turn.value },
    )
}

// ---------------------------------------------------------------------------------------------
// Toasts
// ---------------------------------------------------------------------------------------------

private class ToastVisuals(override val message: String, val level: ToastLevel) : SnackbarVisuals {
    override val actionLabel: String? get() = null
    override val withDismissAction: Boolean get() = true
    override val duration: SnackbarDuration
        get() = if (level == ToastLevel.Error) SnackbarDuration.Long else SnackbarDuration.Short
}

/** Shows the newest toast; older ones are dropped. Each toast is dismissed once shown or superseded. */
@Composable
private fun ToastEffect(toasts: List<Toast>, host: SnackbarHostState, actions: RemoteActions) {
    val newest = toasts.lastOrNull()
    LaunchedEffect(newest?.id) {
        if (newest == null) return@LaunchedEffect
        toasts.forEach { if (it.id != newest.id) actions.dismissToast(it.id) }
        try {
            host.showSnackbar(ToastVisuals(newest.text, newest.level))
        } finally {
            actions.dismissToast(newest.id)
        }
    }
}

/** Toasts float just above the composer, inset like it. */
@Composable
private fun ToastHost(host: SnackbarHostState, modifier: Modifier = Modifier) {
    val colors = OmsStyle.colors
    SnackbarHost(host, modifier) { data ->
        val level = (data.visuals as? ToastVisuals)?.level ?: ToastLevel.Info
        val container = when (level) {
            ToastLevel.Error -> colors.dangerSoft
            ToastLevel.Warning -> colors.warnSoft
            ToastLevel.Info -> colors.toast
        }
        val content = when (level) {
            ToastLevel.Error -> colors.onDangerSoft
            ToastLevel.Warning -> colors.onWarnSoft
            ToastLevel.Info -> colors.onToast
        }
        Snackbar(
            snackbarData = data,
            shape = OmsShapes.md,
            containerColor = container,
            contentColor = content,
            dismissActionContentColor = content.copy(alpha = 0.7f),
        )
    }
}
