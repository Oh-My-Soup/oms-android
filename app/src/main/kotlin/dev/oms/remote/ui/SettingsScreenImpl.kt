package dev.oms.remote.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.oms.remote.RelayPolicy

/** The phone's settings: theme, the relay for short links, notifications, about. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsScreenImpl(
    notificationsBlocked: Boolean,
    onRequestNotifications: () -> Unit,
    onBack: () -> Unit,
) {
    val colors = OmsStyle.colors
    androidx.compose.material3.Scaffold(
        containerColor = colors.page,
        contentColor = colors.text,
        topBar = {
            TopAppBar(
                title = { Text("Settings", style = androidx.compose.material3.MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = colors.page,
                    scrolledContainerColor = colors.page,
                    titleContentColor = colors.text,
                    navigationIconContentColor = colors.text,
                ),
            )
        },
        contentWindowInsets = WindowInsets(0),
    ) { inner ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(inner)
                .consumeWindowInsets(inner)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SectionTitle("Appearance")
            SettingsCard {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Theme", style = OmsStyle.label, fontWeight = FontWeight.Medium, color = colors.text)
                    ThemePicker(UiSettings.theme) {
                        UiSettings.theme = it
                        UiSettings.persist()
                    }
                }
            }

            SectionTitle("Relay")
            SettingsCard { RelaySettings() }

            SectionTitle("Notifications")
            SettingsCard {
                Row(
                    Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                        Text("Approvals and finished turns", style = OmsStyle.label, fontWeight = FontWeight.Medium, color = colors.text)
                        Text(
                            if (notificationsBlocked) "Blocked. You won't hear when the computer needs you." else "On",
                            style = OmsStyle.caption,
                            color = if (notificationsBlocked) colors.warn else colors.textMuted,
                        )
                    }
                    TextButton(
                        onClick = onRequestNotifications,
                        colors = ButtonDefaults.textButtonColors(contentColor = colors.text),
                    ) { Text(if (notificationsBlocked) "Turn on" else "System settings", style = OmsStyle.label) }
                }
            }

            SectionTitle("About")
            SettingsCard {
                val context = LocalContext.current
                val version = remember {
                    runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull()
                }
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("oms remote ${version.orEmpty()}", style = OmsStyle.label, fontWeight = FontWeight.Medium, color = colors.text)
                    Text(
                        "Collab protocol v5 · end-to-end encrypted. The relay only forwards sealed frames.",
                        style = OmsStyle.caption,
                        color = colors.textMuted,
                    )
                }
            }
        }
    }
}

@Composable
private fun RelaySettings() {
    val colors = OmsStyle.colors
    val relay = UiSettings.myRelay
    val invalid = relay.isNotBlank() && RelayPolicy.normalize(relay) == null
    Column(Modifier.padding(top = 14.dp, bottom = 6.dp)) {
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Your relay", style = OmsStyle.label, fontWeight = FontWeight.Medium, color = colors.text)
            TextField(
                value = relay,
                onValueChange = {
                    UiSettings.myRelay = it.trim()
                    UiSettings.persist()
                },
                placeholder = { Text(UiSettings.DEFAULT_RELAY, style = OmsStyle.body) },
                singleLine = true,
                isError = invalid,
                textStyle = OmsStyle.body,
                shape = OmsShapes.md,
                colors = homeFieldColors(colors.page),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done, autoCorrectEnabled = false),
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                text = when {
                    invalid -> "Use a host like relay.example.com, or a wss:// address."
                    relay.isBlank() -> "Short links (room.key) open on ${UiSettings.DEFAULT_RELAY}. Set your own server here."
                    else -> "Short links (room.key) open on ${RelayPolicy.normalize(relay)}."
                },
                style = OmsStyle.caption,
                color = if (invalid) colors.danger else colors.textMuted,
            )
        }
        HorizontalDivider(Modifier.padding(top = 14.dp), color = colors.divider)
        val only = UiSettings.onlyMyRelay
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .toggleable(value = only, role = Role.Switch) {
                    UiSettings.onlyMyRelay = it
                    UiSettings.persist()
                }
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text("Only join my relay", style = OmsStyle.label, fontWeight = FontWeight.Medium, color = colors.text)
                Text(
                    "Links that point to another relay are refused, so every session goes through your server.",
                    style = OmsStyle.caption,
                    color = colors.textMuted,
                )
            }
            Switch(
                checked = only,
                onCheckedChange = null,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = colors.onText,
                    checkedTrackColor = colors.text,
                    checkedBorderColor = colors.text,
                    uncheckedThumbColor = colors.textFaint,
                    uncheckedTrackColor = colors.raisedHigh,
                    uncheckedBorderColor = colors.hairline,
                ),
            )
        }
    }
}

/** System / Light / Dark as one row of pills. */
@Composable
private fun ThemePicker(current: ThemeMode, onPick: (ThemeMode) -> Unit) {
    val colors = OmsStyle.colors
    Row(
        Modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ThemeMode.entries.forEach { mode ->
            val selected = mode == current
            Surface(
                shape = CircleShape,
                color = if (selected) colors.text else Color.Transparent,
                contentColor = if (selected) colors.onText else colors.textMuted,
                border = if (selected) null else BorderStroke(1.dp, colors.hairline),
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .selectable(selected = selected, role = Role.RadioButton) { onPick(mode) },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(mode.name, style = OmsStyle.label, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = OmsStyle.caption,
        fontWeight = FontWeight.SemiBold,
        color = OmsStyle.colors.textFaint,
        modifier = Modifier.padding(start = 4.dp, top = 14.dp, bottom = 2.dp),
    )
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    Surface(
        shape = OmsShapes.lg,
        color = OmsStyle.colors.raised,
        contentColor = OmsStyle.colors.text,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            content()
            Spacer(Modifier.height(0.dp))
        }
    }
}
