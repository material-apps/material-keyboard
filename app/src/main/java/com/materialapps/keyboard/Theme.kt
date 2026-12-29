package com.materialapps.keyboard

import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import android.graphics.Color as AndroidColor
import android.graphics.drawable.ColorDrawable
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.materialapps.keyboard.keyboard.KeyboardTheme
import com.materialkolor.dynamiccolor.DynamicColor
import com.materialkolor.dynamiccolor.MaterialDynamicColors
import com.materialkolor.hct.Hct
import com.materialkolor.scheme.SchemeMonochrome
import com.materialkolor.scheme.SchemeTonalSpot

/** Theme mode preference: follow the system, force light, force dark, or force the true-black dark scheme. */
internal enum class ThemeMode(val key: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark"),
    BLACK("black");

    companion object {
        /** Parses the stored key; a missing or unknown key falls back to [SYSTEM]. */
        fun of(key: String?): ThemeMode = entries.firstOrNull { it.key == key } ?: SYSTEM
    }
}

/** Whether [mode] resolves to the dark scheme given the phone's current night setting. Black is dark. */
internal fun ThemeMode.resolvesDark(systemDark: Boolean): Boolean = when (this) {
    ThemeMode.SYSTEM -> systemDark
    ThemeMode.LIGHT -> false
    ThemeMode.DARK, ThemeMode.BLACK -> true
}

/**
 * Theme preferences (own "theme" SharedPreferences file so the keyboard's typing and setup stores
 * stay independent).
 */
internal object ThemePreferences {
    private const val FILE = "theme"
    // Shared with HexKeyboard: its listener hears the keyboard palette's inputs change.
    const val KEY_THEME = "theme_mode"
    const val KEY_DYNAMIC = "dynamic_color"
    const val KEY_SEED = "seed_color"
    const val KEY_KEYBOARD_THEME = "keyboard_theme"
    private const val KEY_TEXT_SCALE = "text_scale_percent"

    const val DEFAULT_SEED_COLOR = 0xFFFFC107.toInt()
    const val MONOCHROME_SEED_COLOR = 0xFF6F6B72.toInt()

    const val MIN_TEXT_SCALE = 85
    const val MAX_TEXT_SCALE = 130
    const val DEFAULT_TEXT_SCALE = 100
    const val TEXT_SCALE_STEP = 5

    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun themeMode(context: Context): ThemeMode =
        ThemeMode.of(prefs(context).getString(KEY_THEME, null))

    fun setThemeMode(context: Context, mode: ThemeMode) {
        prefs(context).edit().putString(KEY_THEME, mode.key).apply()
    }

    /** Dynamic color defaults to on; it only takes effect on Android 12+ (API 31). */
    fun dynamicColor(context: Context): Boolean =
        prefs(context).getBoolean(KEY_DYNAMIC, true)

    fun setDynamicColor(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_DYNAMIC, enabled).apply()
    }

    fun seedColor(context: Context): Int =
        prefs(context).getInt(KEY_SEED, DEFAULT_SEED_COLOR)

    fun setSeedColor(context: Context, color: Int) {
        prefs(context).edit().putInt(KEY_SEED, color).apply()
    }

    /** The keyboard's palette theme: [KeyboardTheme.App] (match the app's Material theme) by default, or
     * [KeyboardTheme.Light], [KeyboardTheme.Dark] and [KeyboardTheme.Black] for the keyboard's own neutral
     * colours independent of the app's Theme mode. Legacy "classic" parses as [KeyboardTheme.App]. */
    fun keyboardTheme(context: Context): KeyboardTheme =
        KeyboardTheme.of(prefs(context).getString(KEY_KEYBOARD_THEME, null))

    fun setKeyboardTheme(context: Context, theme: KeyboardTheme) {
        prefs(context).edit().putString(KEY_KEYBOARD_THEME, theme.key).apply()
    }

    fun textScalePercent(context: Context): Int =
        prefs(context).getInt(KEY_TEXT_SCALE, DEFAULT_TEXT_SCALE)
            .coerceIn(MIN_TEXT_SCALE, MAX_TEXT_SCALE)

    fun setTextScalePercent(context: Context, percent: Int) {
        prefs(context).edit().putInt(
            KEY_TEXT_SCALE,
            percent.coerceIn(MIN_TEXT_SCALE, MAX_TEXT_SCALE),
        ).apply()
    }

    const val STORE = FILE
}

internal data class HexThemeState(
    val mode: ThemeMode,
    val dynamicColor: Boolean,
    val seedColor: Int,
    val textScalePercent: Int,
    val keyboardTheme: KeyboardTheme,
) {
    companion object {
        fun load(context: Context) = HexThemeState(
            mode = ThemePreferences.themeMode(context),
            dynamicColor = ThemePreferences.dynamicColor(context),
            seedColor = ThemePreferences.seedColor(context),
            textScalePercent = ThemePreferences.textScalePercent(context),
            keyboardTheme = ThemePreferences.keyboardTheme(context),
        )
    }
}

/** The Material Color Utilities scheme for [seedArgb] at standard contrast 0.0: [SchemeTonalSpot] (the
 * default Material You variant) for every seed, or [SchemeMonochrome] for the collection's monochrome seed.
 * Shared by Compose's [schemeFromSeed] and the keyboard's Material You palette. */
internal fun materialScheme(seedArgb: Int, dark: Boolean) =
    if (seedArgb == ThemePreferences.MONOCHROME_SEED_COLOR) {
        SchemeMonochrome(Hct.fromInt(seedArgb), dark, 0.0)
    } else {
        SchemeTonalSpot(Hct.fromInt(seedArgb), dark, 0.0)
    }

/**
 * Builds the app scheme from a seed with the official Material Color Utilities HCT engine.
 *
 * [SchemeTonalSpot] is the default Material You variant: calm, low-chroma accents around the
 * seed hue. The monochrome seed (#6F6B72) uses [SchemeMonochrome], dropping chroma entirely.
 * Contrast level is the standard 0.0 required by STYLE.md. Dynamic Color comes from the
 * platform on Android 12+; this runs when Dynamic Color is off or unavailable.
 */
private fun schemeFromSeed(seed: Color, dark: Boolean): ColorScheme {
    val scheme = materialScheme(seed.toArgb(), dark)
    val colors = MaterialDynamicColors()
    fun role(color: DynamicColor): Color = Color(color.getArgb(scheme))

    return (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = role(colors.primary()),
        onPrimary = role(colors.onPrimary()),
        primaryContainer = role(colors.primaryContainer()),
        onPrimaryContainer = role(colors.onPrimaryContainer()),
        inversePrimary = role(colors.inversePrimary()),
        secondary = role(colors.secondary()),
        onSecondary = role(colors.onSecondary()),
        secondaryContainer = role(colors.secondaryContainer()),
        onSecondaryContainer = role(colors.onSecondaryContainer()),
        tertiary = role(colors.tertiary()),
        onTertiary = role(colors.onTertiary()),
        tertiaryContainer = role(colors.tertiaryContainer()),
        onTertiaryContainer = role(colors.onTertiaryContainer()),
        error = role(colors.error()),
        onError = role(colors.onError()),
        errorContainer = role(colors.errorContainer()),
        onErrorContainer = role(colors.onErrorContainer()),
        background = role(colors.background()),
        onBackground = role(colors.onBackground()),
        surface = role(colors.surface()),
        onSurface = role(colors.onSurface()),
        surfaceVariant = role(colors.surfaceVariant()),
        onSurfaceVariant = role(colors.onSurfaceVariant()),
        surfaceDim = role(colors.surfaceDim()),
        surfaceBright = role(colors.surfaceBright()),
        surfaceContainerLowest = role(colors.surfaceContainerLowest()),
        surfaceContainerLow = role(colors.surfaceContainerLow()),
        surfaceContainer = role(colors.surfaceContainer()),
        surfaceContainerHigh = role(colors.surfaceContainerHigh()),
        surfaceContainerHighest = role(colors.surfaceContainerHighest()),
        outline = role(colors.outline()),
        outlineVariant = role(colors.outlineVariant()),
        inverseSurface = role(colors.inverseSurface()),
        inverseOnSurface = role(colors.inverseOnSurface()),
        scrim = role(colors.scrim()),
        surfaceTint = role(colors.surfaceTint()),
        primaryFixed = role(colors.primaryFixed()),
        primaryFixedDim = role(colors.primaryFixedDim()),
        onPrimaryFixed = role(colors.onPrimaryFixed()),
        onPrimaryFixedVariant = role(colors.onPrimaryFixedVariant()),
        secondaryFixed = role(colors.secondaryFixed()),
        secondaryFixedDim = role(colors.secondaryFixedDim()),
        onSecondaryFixed = role(colors.onSecondaryFixed()),
        onSecondaryFixedVariant = role(colors.onSecondaryFixedVariant()),
        tertiaryFixed = role(colors.tertiaryFixed()),
        tertiaryFixedDim = role(colors.tertiaryFixedDim()),
        onTertiaryFixed = role(colors.onTertiaryFixed()),
        onTertiaryFixedVariant = role(colors.onTertiaryFixedVariant()),
    )
}

/**
 * True-black AMOLED variant of a dark scheme, mirroring Material Notes: the generated dark scheme
 * still supplies accent, container, error, outline, inverse and content roles, while the neutral
 * surfaces become true black and near-black tonal steps. Page background (`surfaceContainerLow`)
 * is true black; cards, sheets and bars keep subtle separation from the page.
 */
private fun ColorScheme.forBlackTheme(): ColorScheme = copy(
    background = Color(0xFF000000),
    surface = Color(0xFF000000),
    surfaceDim = Color(0xFF000000),
    surfaceContainerLowest = Color(0xFF050505),
    surfaceContainerLow = Color(0xFF000000),
    surfaceContainer = Color(0xFF101010),
    surfaceContainerHigh = Color(0xFF171717),
    surfaceContainerHighest = Color(0xFF1D1D1D),
    surfaceBright = Color(0xFF222222),
    surfaceVariant = Color(0xFF141414),
    surfaceTint = primary,
)

/** The scheme for the stored theme state: Dynamic Color on Android 12+ when enabled, otherwise the
 * seed scheme; [black] overlays the true-black surfaces on the dark scheme. */
private fun schemeFor(
    context: Context,
    dynamicColor: Boolean,
    seedColor: Int,
    dark: Boolean,
    black: Boolean,
): ColorScheme {
    val base = if (dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        schemeFromSeed(Color(seedColor), dark)
    }
    return if (black) base.forBlackTheme() else base
}

private fun systemNight(context: Context): Boolean =
    (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
        Configuration.UI_MODE_NIGHT_YES

/** Whether the stored Theme mode resolves to dark right now, given the phone's night setting. */
internal fun resolvedAppDark(context: Context): Boolean =
    ThemePreferences.themeMode(context).resolvesDark(systemNight(context))

/** Page colour for the window background before Compose draws its first frame. */
internal fun initialPageColorArgb(context: Context): Int {
    val mode = ThemePreferences.themeMode(context)
    return schemeFor(
        context,
        ThemePreferences.dynamicColor(context),
        ThemePreferences.seedColor(context),
        mode.resolvesDark(systemNight(context)),
        mode == ThemeMode.BLACK,
    ).surfaceContainerLow.toArgb()
}

/** Sets the Activity window background and system-bar polarity to the stored theme before the first
 * Compose frame, so a forced dark/black mode on a light phone does not flash the system palette. */
internal fun applyInitialWindowTheme(activity: ComponentActivity) {
    val dark = resolvedAppDark(activity)
    activity.window.setBackgroundDrawable(ColorDrawable(initialPageColorArgb(activity)))
    activity.enableEdgeToEdge(
        statusBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT) { dark },
        navigationBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT) { dark },
    )
}

/**
 * M3 Expressive shape scale. Material3 1.5 omits `none` and `full`; the collection extension
 * below exposes them until Material3 1.6 includes them natively.
 */
internal val hexShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    largeIncreased = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
    extraLargeIncreased = RoundedCornerShape(32.dp),
    extraExtraLarge = RoundedCornerShape(48.dp),
)

/** M3 shape token `full` (capsule) for Material3 1.5, which predates the slot. */
val Shapes.full: CornerBasedShape
    get() = CircleShape

/** M3 shape token `none` (0dp rectangle) for Material3 1.5, which predates the slot. */
val Shapes.none: CornerBasedShape
    get() = RoundedCornerShape(0.dp)

/** Bottom-sheet top corners use the 28dp extra-large step; the bottom edge stays flush. */
val Shapes.sheetTop: CornerBasedShape
    get() = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

/**
 * Collection-approved 18dp content card radius (`STYLE.md` §10): information cards such as
 * onboarding, privacy statements, documents and Words review messages. Settings use the 16dp
 * segmented [settingsTop]/[large]/[settingsBottom] cards instead.
 */
val Shapes.contentCard: CornerBasedShape
    get() = RoundedCornerShape(18.dp)

/** Segmented settings card top corners: 16dp outer step, square inner edge. */
val Shapes.settingsTop: CornerBasedShape
    get() = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)

/** Segmented settings card bottom corners: 16dp outer step, square inner edge. */
val Shapes.settingsBottom: CornerBasedShape
    get() = RoundedCornerShape(bottomStart = 16.dp, bottomEnd = 16.dp)

/** Centered content maximum width on large windows; compact windows fill the available width. */
internal val ContentMaxWidth: Dp = 720.dp

/**
 * App theme. Dynamic color follows the platform on Android 12+ when enabled; otherwise the
 * seed scheme. Text size is applied to Compose surfaces only (keyboard Views keep their own).
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun HexTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    var state by remember { mutableStateOf(HexThemeState.load(context)) }
    DisposableEffect(context) {
        val prefs = context.getSharedPreferences(ThemePreferences.STORE, Context.MODE_PRIVATE)
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            state = HexThemeState.load(context)
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    val dark = state.mode.resolvesDark(isSystemInDarkTheme())
    val black = state.mode == ThemeMode.BLACK

    val colorScheme: ColorScheme = remember(state.dynamicColor, state.seedColor, dark, black) {
        schemeFor(context, state.dynamicColor, state.seedColor, dark, black)
    }

    val activity = context as? ComponentActivity
    SideEffect {
        activity?.let { a ->
            // Keep the window behind Compose on the resolved page colour (true black in Black mode),
            // including while content animates or insets resize the window.
            a.window.setBackgroundDrawable(ColorDrawable(colorScheme.surfaceContainerLow.toArgb()))
            a.enableEdgeToEdge(
                statusBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT) { dark },
                navigationBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT) { dark },
            )
        }
    }

    val density = LocalDensity.current
    val scaledDensity = Density(
        density = density.density,
        fontScale = density.fontScale * (state.textScalePercent / 100f),
    )
    CompositionLocalProvider(LocalDensity provides scaledDensity) {
        MaterialExpressiveTheme(
            colorScheme = colorScheme,
            motionScheme = MotionScheme.expressive(),
            shapes = hexShapes,
            typography = hexTypography,
            content = content,
        )
    }
}

/** True when the active scheme is dark, covering seed, monochrome, and Dynamic Color schemes. */
@Composable
internal fun isHexDarkScheme(): Boolean =
    MaterialTheme.colorScheme.surface.luminance() < 0.5f

/** Page background: the low container tone in both themes (`STYLE.md` §10 approved surfaces). */
@Composable
internal fun keyboardPageColor(): Color = MaterialTheme.colorScheme.surfaceContainerLow

/** Card and sheet surface: high container tone in dark mode, lowest container tone in light. */
@Composable
internal fun keyboardCardColor(): Color = if (isHexDarkScheme()) {
    MaterialTheme.colorScheme.surfaceContainerHigh
} else {
    MaterialTheme.colorScheme.surfaceContainerLowest
}

/** Bottom-sheet surface matches cards so sheets sit one tonal step above the page. */
@Composable
internal fun keyboardSheetColor(): Color = if (isHexDarkScheme()) {
    MaterialTheme.colorScheme.surfaceContainerHigh
} else {
    MaterialTheme.colorScheme.surfaceContainerLowest
}

/** Top app bar surface: one step above the dark page, low container tone in light mode. */
@Composable
internal fun keyboardBarColor(): Color = if (isHexDarkScheme()) {
    MaterialTheme.colorScheme.surfaceContainer
} else {
    MaterialTheme.colorScheme.surfaceContainerLow
}

internal data class SeedColorOption(val color: Color, @StringRes val nameRes: Int)

/**
 * Seed presets in STYLE.md / Material Notes spectrum order: lime, yellow, amber, orange, cyan,
 * green, blue, teal, red, pink, purple, sepia, olive, ocean, rose, lavender, paper, moss, slate,
 * wisteria, sand, monochrome.
 */
internal val SeedColorOptions = listOf(
    SeedColorOption(Color(0xFFCDDC39), R.string.color_lime),
    SeedColorOption(Color(ThemePreferences.DEFAULT_SEED_COLOR), R.string.color_yellow),
    SeedColorOption(Color(0xFFFFB300), R.string.color_amber),
    SeedColorOption(Color(0xFFFB8C00), R.string.color_orange),
    SeedColorOption(Color(0xFF00BCD4), R.string.color_cyan),
    SeedColorOption(Color(0xFF4CAF50), R.string.color_green),
    SeedColorOption(Color(0xFF2196F3), R.string.color_blue),
    SeedColorOption(Color(0xFF009688), R.string.color_teal),
    SeedColorOption(Color(0xFFF44336), R.string.color_red),
    SeedColorOption(Color(0xFFE91E63), R.string.color_pink),
    SeedColorOption(Color(0xFF9C27B0), R.string.color_purple),
    SeedColorOption(Color(0xFF9C6644), R.string.color_sepia),
    SeedColorOption(Color(0xFF6B7F3C), R.string.color_olive),
    SeedColorOption(Color(0xFF2F6690), R.string.color_ocean),
    SeedColorOption(Color(0xFFA34462), R.string.color_rose),
    SeedColorOption(Color(0xFF7156A8), R.string.color_lavender),
    SeedColorOption(Color(0xFFC9A26B), R.string.color_paper),
    SeedColorOption(Color(0xFF8A9A5B), R.string.color_moss),
    SeedColorOption(Color(0xFF607D8B), R.string.color_slate),
    SeedColorOption(Color(0xFF9C8AC4), R.string.color_wisteria),
    SeedColorOption(Color(0xFFC2A878), R.string.color_sand),
    SeedColorOption(Color(ThemePreferences.MONOCHROME_SEED_COLOR), R.string.color_monochrome),
)

/** A circular seed swatch ringed with the outline-variant role. */
@Composable
internal fun SeedSwatch(color: Color, size: Dp) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(color, CircleShape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
    )
}
