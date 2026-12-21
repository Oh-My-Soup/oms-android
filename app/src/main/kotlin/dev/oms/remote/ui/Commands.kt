package dev.oms.remote.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.oms.remote.protocol.api.CommandInfo
import dev.oms.remote.protocol.api.CommandRun
import dev.oms.remote.protocol.api.CommandRunStatus
import dev.oms.remote.protocol.api.CompletionItem
import dev.oms.remote.protocol.api.ModelCatalog
import dev.oms.remote.protocol.api.ModelInfo
import dev.oms.remote.protocol.api.SubcommandInfo
import kotlinx.coroutines.delay

// ---------------------------------------------------------------------------------------------
// Slash completion
// ---------------------------------------------------------------------------------------------

/** A completion row: tapping it replaces the draft with [insert]. */
internal data class SlashSuggestion(val insert: String, val label: String, val hint: String?, val description: String?)

private const val MaxSuggestions = 8

/**
 * Completions for a draft that starts with `/`: command names (and aliases) while the first word
 * is typed, then that command's subcommands. Empty when nothing matches or the draft is not a command.
 */
internal fun slashSuggestions(draft: String, commands: List<CommandInfo>): List<SlashSuggestion> {
    if (!draft.startsWith("/")) return emptyList()
    val body = draft.drop(1)
    val space = body.indexOf(' ')
    if (space < 0) {
        val prefix = body.lowercase()
        val matches = commands.filter { command ->
            command.name.lowercase().startsWith(prefix) || command.aliases.any { it.lowercase().startsWith(prefix) }
        }
        // An exact, argument-free command needs no completion: the user can just send it.
        if (matches.size == 1 && matches[0].name == body && !matches[0].takesArgs) return emptyList()
        return matches
            .sortedBy { if (it.name.lowercase().startsWith(prefix)) 0 else 1 }
            .take(MaxSuggestions)
            .map { SlashSuggestion("/${it.name}${if (it.takesArgs) " " else ""}", "/${it.name}", it.hint, it.description) }
    }
    val name = body.substring(0, space)
    val command = commands.firstOrNull { it.name == name || name in it.aliases } ?: return emptyList()
    val rest = body.substring(space + 1)
    if (rest.contains(' ')) return emptyList()
    val subs: List<SubcommandInfo> = command.subcommands.filter { it.name.startsWith(rest, ignoreCase = true) }
    if (subs.size == 1 && subs[0].name == rest) return emptyList()
    return subs.take(MaxSuggestions).map { sub ->
        SlashSuggestion("/${command.name} ${sub.name} ", sub.name, sub.usage, sub.description)
    }
}

/** Rows for the host's argument completions of [draft]: each replaces everything after the command name and its space. */
internal fun argumentSuggestions(draft: String, items: List<CompletionItem>): List<SlashSuggestion> {
    val head = draft.substring(0, draft.indexOf(' ') + 1)
    // The draft already is the only completion: nothing left to offer.
    if (items.size == 1 && head + items[0].value == draft) return emptyList()
    // Rows are keyed by what they insert, so two completions with the same value show once.
    return items.map { SlashSuggestion(head + it.value, it.label, null, it.description) }
        .distinctBy { it.insert }
        .take(MaxSuggestions)
}

/** A card above the composer: elevated fill, hairline border, large radius. */
@Composable
private fun ComposerCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val colors = OmsStyle.colors
    Surface(
        shape = OmsShapes.lg,
        color = colors.elevated,
        contentColor = colors.text,
        border = BorderStroke(1.dp, colors.hairline),
        modifier = modifier.fillMaxWidth(),
        content = content,
    )
}

/** The completion list shown above the composer's text field. */
@Composable
internal fun SlashSuggestionList(
    suggestions: List<SlashSuggestion>,
    onPick: (SlashSuggestion) -> Unit,
    modifier: Modifier = Modifier,
) {
    ComposerCard(modifier) {
        LazyColumn(Modifier.heightIn(max = 260.dp), contentPadding = PaddingValues(vertical = 6.dp)) {
            items(suggestions, key = { it.insert }) { suggestion ->
                CommandLikeRow(
                    name = suggestion.label,
                    hint = suggestion.hint,
                    description = suggestion.description,
                    onClick = { onPick(suggestion) },
                )
            }
        }
    }
}

/** Shown under a `/` draft when the host cannot run commands from guests. */
@Composable
internal fun CommandsUnsupportedHint() {
    val colors = OmsStyle.colors
    ComposerCard {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(Icons.Outlined.Info, contentDescription = null, tint = colors.textFaint, modifier = Modifier.size(18.dp))
            Text(
                "This oms can't run commands from the phone, so this is sent to the model as a message. " +
                    "Update oms on the computer to use commands.",
                style = OmsStyle.caption,
                color = colors.textMuted,
            )
        }
    }
}

/** One command, subcommand or completion: mono name, mono hint, a caption description. */
@Composable
private fun CommandLikeRow(
    name: String,
    hint: String?,
    description: String?,
    onClick: () -> Unit,
    tag: String? = null,
) {
    val colors = OmsStyle.colors
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                name,
                style = OmsStyle.mono,
                fontWeight = FontWeight.SemiBold,
                color = colors.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (!hint.isNullOrBlank()) {
                Text(hint, style = OmsStyle.monoSmall, color = colors.textFaint, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (tag != null) Tag(tag, accent = false)
        }
        if (!description.isNullOrBlank()) {
            Text(
                description,
                style = OmsStyle.caption,
                color = colors.textMuted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Sheet chrome
// ---------------------------------------------------------------------------------------------

/** The bottom sheet both pickers use: elevated container, sheet radius, the app's scrim and handle. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CommandsSheetFrame(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val colors = OmsStyle.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = OmsShapes.sheet,
        containerColor = colors.elevated,
        contentColor = colors.text,
        tonalElevation = 0.dp,
        scrimColor = colors.scrim,
        dragHandle = { SheetDragHandle() },
        content = content,
    )
}

@Composable
private fun SheetHeader(title: String, subtitle: String? = null) {
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 4.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge, color = OmsStyle.colors.text)
        if (subtitle != null) {
            Text(
                subtitle,
                style = OmsStyle.caption,
                color = OmsStyle.colors.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

@Composable
private fun SheetSectionLabel(text: String) {
    Text(
        text,
        style = OmsStyle.caption,
        fontWeight = FontWeight.SemiBold,
        color = OmsStyle.colors.textFaint,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 6.dp),
    )
}

@Composable
private fun SheetLoading() {
    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(Modifier.size(28.dp), color = OmsStyle.colors.textMuted, strokeWidth = 2.5.dp)
    }
}

@Composable
private fun SheetEmptyText(text: String) {
    Text(
        text,
        style = OmsStyle.bodySmall,
        color = OmsStyle.colors.textMuted,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 24.dp),
    )
}

/** A small tag: accent for model roles, neutral for command sources. */
@Composable
private fun Tag(text: String, accent: Boolean) {
    val colors = OmsStyle.colors
    Text(
        text,
        style = OmsStyle.caption,
        fontWeight = FontWeight.Medium,
        color = if (accent) colors.onAccentSoft else colors.textMuted,
        maxLines = 1,
        modifier = Modifier
            .background(if (accent) colors.accentSoft else colors.raisedHigh, OmsShapes.xs)
            .padding(horizontal = 6.dp, vertical = 1.dp),
    )
}

/** A filled pill search field. */
@Composable
private fun SearchField(value: String, onValueChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier) {
    val colors = OmsStyle.colors
    val style = MaterialTheme.typography.bodyLarge
    // Sheets are elevated surfaces.
    val fill = colors.raisedOnElevated
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth().height(44.dp),
        singleLine = true,
        textStyle = style.copy(color = colors.text),
        cursorBrush = SolidColor(colors.text),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, imeAction = ImeAction.Search),
        decorationBox = { inner ->
            Row(
                Modifier
                    .fillMaxSize()
                    .background(fill, CircleShape)
                    .padding(start = 14.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.Search, contentDescription = null, tint = colors.textFaint, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) {
                        Text(placeholder, style = style, color = colors.textFaint, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    inner()
                }
                if (value.isNotEmpty()) {
                    Box(
                        Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .clickable(role = Role.Button, onClick = { onValueChange("") })
                            .semantics { contentDescription = "Clear search" },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = null, tint = colors.textFaint, modifier = Modifier.size(16.dp))
                    }
                } else {
                    Spacer(Modifier.width(10.dp))
                }
            }
        },
    )
}

// ---------------------------------------------------------------------------------------------
// Command palette
// ---------------------------------------------------------------------------------------------

@Composable
internal fun CommandPaletteSheet(
    commands: List<CommandInfo>?,
    onDismiss: () -> Unit,
    onPick: (CommandInfo) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    CommandsSheetFrame(onDismiss) {
        CommandPaletteContent(commands, query, { query = it }, onPick)
    }
}

/** The command palette's body (header, search, rows), separate from the sheet so it can be shown anywhere. */
@Composable
internal fun CommandPaletteContent(
    commands: List<CommandInfo>?,
    query: String,
    onQueryChange: (String) -> Unit,
    onPick: (CommandInfo) -> Unit,
    modifier: Modifier = Modifier,
) {
    val filtered = remember(commands, query) {
        val q = query.trim().removePrefix("/").lowercase()
        commands.orEmpty().filter { command ->
            q.isEmpty() || command.name.lowercase().contains(q) || command.aliases.any { it.lowercase().contains(q) } ||
                command.description?.lowercase()?.contains(q) == true
        }
    }
    Column(modifier) {
        SheetHeader("Commands")
        SearchField(query, onQueryChange, "Search commands", Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 6.dp))
        if (commands == null) {
            SheetLoading()
        } else {
            LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                items(filtered, key = { it.name }) { command ->
                    CommandLikeRow(
                        name = "/${command.name}",
                        hint = command.hint,
                        description = command.description,
                        onClick = { onPick(command) },
                        tag = command.source.takeIf { it != "builtin" },
                    )
                }
                if (filtered.isEmpty()) {
                    item(key = "__empty") { SheetEmptyText("No command matches \"$query\".") }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Command results
// ---------------------------------------------------------------------------------------------

/** How long a successful run without output stays visible. */
private const val QuietRunMs = 2_500L

/** The latest command/model/thinking request and the host's answer, above the composer. */
@Composable
internal fun CommandRunCard(run: CommandRun, onDismiss: () -> Unit, onCancel: () -> Unit) {
    val colors = OmsStyle.colors
    var expanded by remember(run.id) { mutableStateOf(false) }
    val quiet = run.status == CommandRunStatus.Done && run.output == null && run.error == null
    LaunchedEffect(run.id, quiet) {
        if (quiet) {
            delay(QuietRunMs)
            onDismiss()
        }
    }
    val failed = run.status == CommandRunStatus.Failed
    ComposerCard {
        Column(Modifier.padding(start = 14.dp, end = 4.dp, top = 2.dp, bottom = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(18.dp), contentAlignment = Alignment.Center) {
                    when (run.status) {
                        CommandRunStatus.Running ->
                            CircularProgressIndicator(Modifier.size(15.dp), strokeWidth = 1.75.dp, color = colors.textMuted)
                        CommandRunStatus.Done ->
                            Icon(Icons.Outlined.CheckCircle, contentDescription = "Done", Modifier.size(18.dp), tint = colors.accent)
                        CommandRunStatus.Failed ->
                            Icon(Icons.Outlined.ErrorOutline, contentDescription = "Failed", Modifier.size(18.dp), tint = colors.danger)
                    }
                }
                Text(
                    run.label,
                    style = OmsStyle.mono,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (run.status != CommandRunStatus.Running) {
                    IconButton(onClick = onDismiss, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Filled.Close, contentDescription = "Dismiss", tint = colors.textFaint, modifier = Modifier.size(18.dp))
                    }
                } else {
                    // Stops a command still producing output (a streaming /btw answer); others finish anyway.
                    IconButton(onClick = onCancel, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Filled.Stop, contentDescription = "Stop", tint = colors.textMuted, modifier = Modifier.size(18.dp))
                    }
                }
            }
            val body = listOfNotNull(run.error, run.output).joinToString("\n\n")
            // The body lines up with the label, past the status icon.
            val bodyStart = 28.dp
            if (body.isNotBlank()) {
                // A one-line message wraps; a multi-line report keeps its columns and scrolls sideways.
                val report = body.contains('\n')
                Box(
                    Modifier
                        .padding(start = bodyStart, end = 10.dp)
                        .heightIn(max = if (expanded) 360.dp else 120.dp)
                        .verticalScroll(rememberScrollState())
                        .then(if (report) Modifier.horizontalScroll(rememberScrollState()) else Modifier)
                        .clickable { expanded = !expanded },
                ) {
                    Text(body, style = OmsStyle.monoSmall, color = if (failed) colors.danger else colors.textMuted, softWrap = !report)
                }
            } else if (run.status == CommandRunStatus.Running) {
                Text(
                    "Running on the computer…",
                    style = OmsStyle.caption,
                    color = colors.textFaint,
                    modifier = Modifier.padding(start = bodyStart),
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Model & thinking
// ---------------------------------------------------------------------------------------------

@Composable
internal fun ModelSheet(
    supported: Boolean,
    /** Without the picker, the host still takes `/switch` and `/effort` typed as commands. */
    commandsAvailable: Boolean,
    catalog: ModelCatalog?,
    loading: Boolean,
    currentModelName: String?,
    currentThinking: String?,
    onLoad: () -> Unit,
    onDismiss: () -> Unit,
    onPickModel: (ModelInfo) -> Unit,
    onPickThinking: (String) -> Unit,
    /** Sends the search to the host for a [ModelCatalog.searchOnHost] catalog. */
    onSearch: (String) -> Unit = {},
) {
    LaunchedEffect(Unit) { if (supported) onLoad() }
    var query by rememberSaveable { mutableStateOf("") }
    val searchOnHost = catalog?.searchOnHost == true
    LaunchedEffect(query, searchOnHost) {
        if (!searchOnHost) return@LaunchedEffect
        delay(ModelSearchDebounceMs)
        onSearch(query)
    }
    CommandsSheetFrame(onDismiss) {
        ModelSheetContent(
            supported = supported,
            commandsAvailable = commandsAvailable,
            catalog = catalog,
            loading = loading,
            currentModelName = currentModelName,
            currentThinking = currentThinking,
            query = query,
            onQueryChange = { query = it },
            onLoad = onLoad,
            onPickModel = onPickModel,
            onPickThinking = onPickThinking,
        )
    }
}

/** The model sheet's body: header, thinking levels, search and the model list. */
@Composable
internal fun ModelSheetContent(
    supported: Boolean,
    commandsAvailable: Boolean,
    catalog: ModelCatalog?,
    loading: Boolean,
    currentModelName: String?,
    currentThinking: String?,
    query: String,
    onQueryChange: (String) -> Unit,
    onLoad: () -> Unit,
    onPickModel: (ModelInfo) -> Unit,
    onPickThinking: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OmsStyle.colors
    Column(modifier) {
        SheetHeader(
            "Model & thinking",
            subtitle = currentModelName?.let { "Now: $it${currentThinking?.let { level -> " · thinking $level" } ?: ""}" },
        )
        when {
            !supported -> Text(
                if (commandsAvailable) {
                    "This oms doesn't let the phone switch models or thinking. Update oms on the computer to use this."
                } else {
                    "This oms can't switch models from the phone. Update oms on the computer to use this."
                },
                style = OmsStyle.bodySmall,
                color = colors.textMuted,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
            )
            catalog == null -> Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                if (loading) {
                    CircularProgressIndicator(Modifier.size(28.dp), color = colors.textMuted, strokeWidth = 2.5.dp)
                } else {
                    TextButton(onClick = onLoad, colors = ButtonDefaults.textButtonColors(contentColor = colors.text)) {
                        Text("Load models")
                    }
                }
            }
            else -> ModelCatalogList(catalog, currentThinking, query, onQueryChange, onPickModel, onPickThinking)
        }
    }
}

@Composable
private fun ModelCatalogList(
    catalog: ModelCatalog,
    currentThinking: String?,
    query: String,
    onQueryChange: (String) -> Unit,
    onPickModel: (ModelInfo) -> Unit,
    onPickThinking: (String) -> Unit,
) {
    val thinking = catalog.thinkingLevel ?: currentThinking
    if (catalog.thinkingLevels.isNotEmpty()) {
        SheetSectionLabel("Thinking")
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            for (level in catalog.thinkingLevels) {
                ThinkingPill(level, selected = level == thinking, onClick = { if (level != thinking) onPickThinking(level) })
            }
        }
    }
    SearchField(query, onQueryChange, "Search models", Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 2.dp))
    val q = query.trim().lowercase()
    val matches = remember(catalog, q) {
        // A host-searched catalog already holds the host's matches for the query, best first.
        if (catalog.searchOnHost) {
            catalog.models
        } else {
            catalog.models.filter { q.isEmpty() || it.name.lowercase().contains(q) || it.key.lowercase().contains(q) }
        }
    }
    val byKey = remember(catalog) { catalog.models.associateBy { it.key } }
    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
        val roles = catalog.roles.filter { role ->
            q.isEmpty() || role.role.contains(q) || role.key.lowercase().contains(q) ||
                byKey[role.key]?.name?.lowercase()?.contains(q) == true
        }
        if (roles.isNotEmpty()) {
            item(key = "__roles") { SheetSectionLabel("Roles") }
            items(roles, key = { "role:${it.role}" }) { role ->
                val model = byKey[role.key] ?: ModelInfo(role.provider, role.id, role.id, reasoning = false)
                ModelRow(model, current = model.key == catalog.currentKey, role = role.role, onClick = { onPickModel(model) })
            }
        }
        if (catalog.searchOnHost) {
            if (matches.isNotEmpty()) item(key = "__ranked") { SheetSectionLabel(if (q.isEmpty()) "Models" else "Matches") }
            items(matches, key = { "ranked:${it.key}" }) { model ->
                ModelRow(model, current = model.key == catalog.currentKey, onClick = { onPickModel(model) })
            }
        }
        val scoped = if (catalog.searchOnHost) emptyList() else matches.filter { it.scoped }
        if (scoped.isNotEmpty()) {
            item(key = "__scoped") { SheetSectionLabel("Enabled models") }
            items(scoped, key = { "scoped:${it.key}" }) { model ->
                ModelRow(model, current = model.key == catalog.currentKey, onClick = { onPickModel(model) })
            }
        }
        val byProvider = if (catalog.searchOnHost) emptyMap() else matches.groupBy { it.provider }.toSortedMap()
        for ((provider, models) in byProvider) {
            item(key = "__provider:$provider") { SheetSectionLabel(provider) }
            items(models, key = { "all:${it.key}" }) { model ->
                ModelRow(model, current = model.key == catalog.currentKey, onClick = { onPickModel(model) })
            }
        }
        if (matches.isEmpty() && roles.isEmpty()) {
            item(key = "__empty") {
                SheetEmptyText(
                    if (catalog.models.isEmpty()) "The computer reported no available models." else "No model matches \"$query\".",
                )
            }
        }
    }
}

/** Pause after the last keystroke before sending a model search to the host. */
private const val ModelSearchDebounceMs = 200L

/** A thinking level: filled monochrome when selected, hairline-outlined otherwise. */
@Composable
private fun ThinkingPill(level: String, selected: Boolean, onClick: () -> Unit) {
    val colors = OmsStyle.colors
    Surface(
        selected = selected,
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) colors.text else Color.Transparent,
        contentColor = if (selected) colors.onText else colors.textMuted,
        border = if (selected) null else BorderStroke(1.dp, colors.hairline),
    ) {
        Box(Modifier.height(32.dp).padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
            Text(level, style = OmsStyle.label, fontWeight = FontWeight.Medium, maxLines = 1)
        }
    }
}

@Composable
private fun ModelRow(model: ModelInfo, current: Boolean, onClick: () -> Unit, role: String? = null) {
    val colors = OmsStyle.colors
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (role != null) Tag(role, accent = true)
                Text(
                    model.name,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (current) FontWeight.SemiBold else null,
                    color = colors.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (model.scoped && role == null) {
                    Icon(Icons.Outlined.Star, contentDescription = "Enabled", modifier = Modifier.size(14.dp), tint = colors.textFaint)
                }
            }
            val facts = listOfNotNull(
                model.key,
                model.contextWindow?.let { "${formatTokens(it)} ctx" },
                if (model.reasoning) "thinking" else null,
            ).joinToString(" · ")
            Text(facts, style = OmsStyle.monoSmall, color = colors.textFaint, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (current) Icon(Icons.Filled.Check, contentDescription = "Current model", tint = colors.text, modifier = Modifier.size(20.dp))
    }
}
