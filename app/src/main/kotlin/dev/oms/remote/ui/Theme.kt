package dev.oms.remote.ui

import android.app.Activity
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * Theme ("Sober"): a fixed neutral palette (no wallpaper-based dynamic color). Greys carry the
 * hierarchy and colour only marks state: [OmsColors.accent] is the live green of dots and running
 * spinners, never a decoration. Primary actions are monochrome: filled with
 * the text color, like the send button. Material's scheme is derived from [OmsColors] so stock
 * components (sheets, dialogs, chips, checkboxes) match the custom ones.
 *
 * Surfaces step up from the page: page -> raised (composer, user bubble, inline code) ->
 * sunken (code and tool output) -> elevated (sheets, the pending card, menus). In dark, raised and
 * elevated are close, so controls on an elevated surface use [OmsColors.raisedOnElevated]. Borders
 * are 1dp hairlines rather than shadows.
 */

/** The app's semantic color tokens. Read them through [OmsStyle.colors]. */
@Immutable
internal data class OmsColors(
    /** Page background behind the transcript and lists. */
    val page: Color,
    /** Filled controls on the page: composer, user bubble, inline code, host rows. */
    val raised: Color,
    /** A step above [raised]: pressed/selected rows, chips inside raised surfaces. */
    val raisedHigh: Color,
    /** Code blocks and tool output. */
    val sunken: Color,
    /** Sheets, the pending-request card, menus, dialogs. */
    val elevated: Color,
    /** Filled controls (fields, option rows) placed on an [elevated] surface. */
    val raisedOnElevated: Color,
    /** Primary text. Also the fill of primary (monochrome) buttons. */
    val text: Color,
    /** Secondary text: captions, tool targets, thinking text. */
    val textMuted: Color,
    /** Tertiary text: timestamps, tool-step labels, placeholders. */
    val textFaint: Color,
    /** Disabled text and inactive decoration (drag handle, timeline rule). */
    val textDisabled: Color,
    /** 1dp borders around raised and elevated surfaces. */
    val hairline: Color,
    /** Dividers and the step-timeline rule. */
    val divider: Color,
    /** Text/icons on a [text]-filled (primary) control. */
    val onText: Color,
    /** oms green: live dot, links, selection, running accents. */
    val accent: Color,
    /** Tinted container for selected chips and accent badges. */
    val accentSoft: Color,
    /** Content on [accentSoft]. */
    val onAccentSoft: Color,
    val warn: Color,
    val warnSoft: Color,
    val onWarnSoft: Color,
    val danger: Color,
    val dangerSoft: Color,
    val onDangerSoft: Color,
    /** Snackbar / toast container and its content. */
    val toast: Color,
    val onToast: Color,
    /** Scrim behind sheets and dialogs. */
    val scrim: Color,
)

// Sober: neutral greys carry the hierarchy (opaque versions of black/white at 88/68/56 % on the page);
// colour is reserved for state: live green, warn amber, danger red.
private val LightOms = OmsColors(
    page = Color(0xFFFFFFFF),
    raised = Color(0xFFF4F4F5),
    raisedHigh = Color(0xFFEAEAEC),
    sunken = Color(0xFFF7F7F8),
    elevated = Color(0xFFFFFFFF),
    raisedOnElevated = Color(0xFFF4F4F5),
    text = Color(0xFF1F1F1F),
    textMuted = Color(0xFF525252),
    textFaint = Color(0xFF707070),
    textDisabled = Color(0xFFADADAD),
    hairline = Color(0xFFE0E0E0),
    divider = Color(0xFFE6E6E6),
    onText = Color(0xFFFFFFFF),
    accent = Color(0xFF1F9D55),
    accentSoft = Color(0xFFEDEDEF),
    onAccentSoft = Color(0xFF1F1F1F),
    warn = Color(0xFFB86200),
    warnSoft = Color(0xFFFBF0E1),
    onWarnSoft = Color(0xFF6B3A06),
    danger = Color(0xFFC92A2A),
    dangerSoft = Color(0xFFFBEBEB),
    onDangerSoft = Color(0xFF8A1C1C),
    toast = Color(0xFF1F1F21),
    onToast = Color(0xFFF2F2F3),
    scrim = Color(0x52000000),
)

private val DarkOms = OmsColors(
    page = Color(0xFF111111),
    raised = Color(0xFF1D1D1F),
    raisedHigh = Color(0xFF2A2A2C),
    sunken = Color(0xFF171718),
    elevated = Color(0xFF262628),
    raisedOnElevated = Color(0xFF303032),
    text = Color(0xFFE3E3E3),
    textMuted = Color(0xFFB3B3B3),
    textFaint = Color(0xFF929292),
    textDisabled = Color(0xFF5A5A5C),
    hairline = Color(0xFF2F2F31),
    divider = Color(0xFF2C2C2E),
    onText = Color(0xFF111111),
    accent = Color(0xFF3CCF7D),
    accentSoft = Color(0xFF2A2A2C),
    onAccentSoft = Color(0xFFE3E3E3),
    warn = Color(0xFFF0A43A),
    warnSoft = Color(0xFF34280F),
    onWarnSoft = Color(0xFFFBDCA0),
    danger = Color(0xFFFF6B6B),
    dangerSoft = Color(0xFF3A1A1B),
    onDangerSoft = Color(0xFFFFC9C9),
    toast = Color(0xFFEDEDEF),
    onToast = Color(0xFF151517),
    scrim = Color(0x8C000000),
)

private fun schemeFor(c: OmsColors, dark: Boolean): ColorScheme {
    val base = if (dark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = c.text,
        onPrimary = c.onText,
        primaryContainer = c.raised,
        onPrimaryContainer = c.text,
        inversePrimary = c.accent,
        secondary = c.textMuted,
        onSecondary = c.page,
        secondaryContainer = c.accentSoft,
        onSecondaryContainer = c.onAccentSoft,
        tertiary = c.accent,
        onTertiary = c.page,
        tertiaryContainer = c.accentSoft,
        onTertiaryContainer = c.onAccentSoft,
        background = c.page,
        onBackground = c.text,
        surface = c.page,
        onSurface = c.text,
        surfaceVariant = c.raised,
        onSurfaceVariant = c.textMuted,
        surfaceTint = Color.Transparent,
        inverseSurface = c.toast,
        inverseOnSurface = c.onToast,
        error = c.danger,
        onError = c.page,
        errorContainer = c.dangerSoft,
        onErrorContainer = c.onDangerSoft,
        outline = c.textDisabled,
        outlineVariant = c.hairline,
        scrim = Color.Black,
        surfaceBright = c.elevated,
        surfaceDim = c.page,
        surfaceContainerLowest = c.page,
        surfaceContainerLow = c.elevated,
        surfaceContainer = c.raised,
        surfaceContainerHigh = c.raisedHigh,
        surfaceContainerHighest = c.raisedHigh,
    )
}

private val LightScheme = schemeFor(LightOms, dark = false)
private val DarkScheme = schemeFor(DarkOms, dark = true)

/** Semantic status colors (kept as their own type: many screens use them). */
@Immutable
internal data class StatusColors(
    /** Connected / done / running agent. */
    val live: Color,
    /** Reconnecting / near context limit. */
    val warn: Color,
    val warnContainer: Color,
    val onWarnContainer: Color,
    /** Parked agents and other inactive states. */
    val parked: Color,
)

private fun statusFor(c: OmsColors) = StatusColors(
    live = c.accent,
    warn = c.warn,
    warnContainer = c.warnSoft,
    onWarnContainer = c.onWarnSoft,
    parked = c.textFaint,
)

private val LightStatus = statusFor(LightOms)
private val DarkStatus = statusFor(DarkOms)

internal val LocalStatusColors = staticCompositionLocalOf { LightStatus }
internal val LocalOmsColors = staticCompositionLocalOf { LightOms }

/** Corner radii. Pills use CircleShape. */
internal object OmsRadius {
    /** Badges, small tags. */
    val xs = 6.dp
    /** Inline chips, tool icons. */
    val sm = 10.dp
    /** Code blocks, tool output, option rows. */
    val md = 14.dp
    /** Cards: host rows, agent cards, command output. */
    val lg = 20.dp
    /** The composer and the pending-request card. */
    val xl = 26.dp
    /** Sheet top corners. */
    val sheet = 28.dp
}

internal object OmsShapes {
    val xs = RoundedCornerShape(OmsRadius.xs)
    val sm = RoundedCornerShape(OmsRadius.sm)
    val md = RoundedCornerShape(OmsRadius.md)
    val lg = RoundedCornerShape(OmsRadius.lg)
    val xl = RoundedCornerShape(OmsRadius.xl)
    val sheet = RoundedCornerShape(topStart = OmsRadius.sheet, topEnd = OmsRadius.sheet)

    /** User bubble: rounded, with a small tail corner at the bottom end. */
    val userBubble = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomEnd = 6.dp, bottomStart = 20.dp)
}

/** Monospace family for code, paths and tool output. */
internal val MonoFamily: FontFamily = FontFamily.Monospace

private val BaseType = Typography()

/** Material type scale without the default tracking on body/label text, and firmer titles. */
private val OmsTypography = Typography(
    displayLarge = BaseType.displayLarge,
    displayMedium = BaseType.displayMedium,
    displaySmall = BaseType.displaySmall,
    headlineLarge = BaseType.headlineLarge.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.4).sp),
    headlineMedium = BaseType.headlineMedium.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.3).sp),
    headlineSmall = BaseType.headlineSmall.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp),
    titleLarge = BaseType.titleLarge.copy(fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 26.sp),
    titleMedium = BaseType.titleMedium.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp),
    titleSmall = BaseType.titleSmall.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp),
    bodyLarge = BaseType.bodyLarge.copy(letterSpacing = 0.sp),
    bodyMedium = BaseType.bodyMedium.copy(letterSpacing = 0.sp),
    bodySmall = BaseType.bodySmall.copy(letterSpacing = 0.sp),
    labelLarge = BaseType.labelLarge.copy(letterSpacing = 0.sp),
    labelMedium = BaseType.labelMedium.copy(letterSpacing = 0.sp),
    labelSmall = BaseType.labelSmall.copy(letterSpacing = 0.2.sp),
)

private val OmsMaterialShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(OmsRadius.lg),
    extraLarge = RoundedCornerShape(OmsRadius.sheet),
)

/** Theme extras: semantic colors, status colors and the app's text styles. */
internal object OmsStyle {
    val colors: OmsColors
        @Composable @ReadOnlyComposable get() = LocalOmsColors.current

    val status: StatusColors
        @Composable @ReadOnlyComposable get() = LocalStatusColors.current

    /** Transcript prose: assistant markdown and user prompts. */
    val body: TextStyle
        @Composable @ReadOnlyComposable get() = MaterialTheme.typography.bodyLarge.copy(
            fontSize = 16.sp,
            lineHeight = 25.sp,
            letterSpacing = 0.sp,
        )

    /** Thinking text and other secondary prose. */
    val bodySmall: TextStyle
        @Composable @ReadOnlyComposable get() = MaterialTheme.typography.bodyMedium.copy(
            fontSize = 14.sp,
            lineHeight = 22.sp,
            letterSpacing = 0.sp,
        )

    /** One-line labels: tool-step titles, group headers, thinking header. */
    val label: TextStyle
        @Composable @ReadOnlyComposable get() = MaterialTheme.typography.bodyMedium.copy(
            fontSize = 14.sp,
            lineHeight = 20.sp,
            letterSpacing = 0.sp,
        )

    /** Small captions: timestamps, hints, tool intents. */
    val caption: TextStyle
        @Composable @ReadOnlyComposable get() = MaterialTheme.typography.bodySmall.copy(
            fontSize = 12.sp,
            lineHeight = 16.sp,
            letterSpacing = 0.sp,
        )

    /** Code blocks, tool output, args JSON, approval bodies. */
    val mono: TextStyle
        @Composable @ReadOnlyComposable get() = MaterialTheme.typography.bodySmall.copy(
            fontFamily = MonoFamily,
            fontSize = 12.5.sp,
            lineHeight = 19.sp,
            letterSpacing = 0.sp,
        )

    /** One-line paths and commands next to labels. */
    val monoSmall: TextStyle
        @Composable @ReadOnlyComposable get() = MaterialTheme.typography.bodySmall.copy(
            fontFamily = MonoFamily,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            letterSpacing = 0.sp,
        )
}

@Composable
internal fun OmsThemeImpl(content: @Composable () -> Unit) {
    val dark = when (UiSettings.theme) {
        ThemeMode.Light -> false
        ThemeMode.Dark -> true
        ThemeMode.System -> isSystemInDarkTheme()
    }
    val colors = if (dark) DarkOms else LightOms
    val selection = TextSelectionColors(handleColor = colors.text, backgroundColor = colors.text.copy(alpha = 0.18f))
    // The bar icons follow the app's theme, which can differ from the phone's (Settings → Theme).
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
    CompositionLocalProvider(
        LocalOmsColors provides colors,
        LocalStatusColors provides if (dark) DarkStatus else LightStatus,
    ) {
        MaterialTheme(
            colorScheme = if (dark) DarkScheme else LightScheme,
            typography = OmsTypography,
            shapes = OmsMaterialShapes,
        ) {
            CompositionLocalProvider(LocalTextSelectionColors provides selection, content = content)
        }
    }
}
