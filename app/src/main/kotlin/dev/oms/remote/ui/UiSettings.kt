package dev.oms.remote.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

enum class ThemeMode { System, Light, Dark }

/**
 * The phone's own preferences, as Compose state so screens update at once. The app shell loads
 * them at start and saves them through [persist]; the UI only reads and assigns.
 */
object UiSettings {
    var theme by mutableStateOf(ThemeMode.System)

    /** The relay used for short `room.key` links; blank means the default (`my.omp.sh`). */
    var myRelay by mutableStateOf("")

    /** Refuse links whose relay is not [myRelay]. */
    var onlyMyRelay by mutableStateOf(false)

    /** Saves the current values (set by the app shell). */
    var persist: () -> Unit = {}

    const val DEFAULT_RELAY = "my.omp.sh"

    /** [myRelay] or the default relay. */
    val effectiveRelay: String get() = myRelay.ifBlank { DEFAULT_RELAY }
}
