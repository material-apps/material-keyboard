@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
)

package com.materialapps.keyboard

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Build
import android.provider.Settings
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import com.materialapps.keyboard.keyboard.ActionBarMode
import com.materialapps.keyboard.keyboard.KeyboardTheme
import com.materialapps.keyboard.keyboard.KeyColor
import com.materialapps.keyboard.keyboard.ClipboardHistory
import com.materialapps.keyboard.keyboard.HoldDelay
import com.materialapps.keyboard.keyboard.HoldSpace
import com.materialapps.keyboard.keyboard.KeyboardHeight
import com.materialapps.keyboard.typing.AdaptiveTouchModel
import com.materialapps.keyboard.typing.AdaptiveTouchStore
import com.materialapps.keyboard.typing.ClipboardRetention
import com.materialapps.keyboard.typing.PackInfo
import com.materialapps.keyboard.typing.PackInstallState
import com.materialapps.keyboard.typing.Spoken
import com.materialapps.keyboard.typing.TypingPackInstaller
import com.materialapps.keyboard.typing.TypingPacks
import com.materialapps.keyboard.typing.TypingPreferences
import com.materialapps.keyboard.typing.resolveLayout
import com.materialapps.keyboard.typing.systemLocales
import com.materialapps.keyboard.words.ImportedWordsRows
import com.materialapps.keyboard.words.WordsActivity

private enum class Page(val title: Int) {
    Home(R.string.app_name), Keyboard(R.string.settings_keyboard), KeyboardLanguages(R.string.settings_keyboard_languages),
    Languages(R.string.settings_languages),
    AppLanguage(R.string.settings_app_language),
    Privacy(R.string.settings_privacy), Labs(R.string.settings_labs),
    Policy(R.string.settings_privacy_policy), Licences(R.string.settings_licences), Licence(R.string.settings_licences),
    Theme(R.string.settings_theme), About(R.string.about);
    val parent get() = when (this) {
        KeyboardLanguages -> Keyboard
        Policy, Licences -> Privacy
        Licence -> Licences
        else -> Home
    }
}

/** A Settings › Keyboard › Height step's name, as Gboard names its keyboard heights. */
internal val KeyboardHeight.label get() = when (this) {
    KeyboardHeight.ExtraShort -> R.string.keyboard_height_extra_short
    KeyboardHeight.Short -> R.string.keyboard_height_short
    KeyboardHeight.MidShort -> R.string.keyboard_height_mid_short
    KeyboardHeight.Normal -> R.string.keyboard_height_normal
    KeyboardHeight.MidTall -> R.string.keyboard_height_mid_tall
    KeyboardHeight.Tall -> R.string.keyboard_height_tall
    KeyboardHeight.ExtraTall -> R.string.keyboard_height_extra_tall
}

/** A Labs › Keyboard › Hold delay step's name. */
internal val HoldDelay.label get() = when (this) {
    HoldDelay.VeryShort -> R.string.hold_delay_very_short
    HoldDelay.Short -> R.string.hold_delay_short
    HoldDelay.Default -> R.string.hold_delay_default
    HoldDelay.Long -> R.string.hold_delay_long
}

/** A Labs › Keyboard › Clipboard history › Keep for choice's name. */
internal val ClipboardRetention.label get() = when (this) {
    ClipboardRetention.OneHour -> R.string.settings_clipboard_retention_hour
    ClipboardRetention.OneDay -> R.string.settings_clipboard_retention_day
    ClipboardRetention.SevenDays -> R.string.settings_clipboard_retention_week
    ClipboardRetention.Never -> R.string.settings_clipboard_retention_never
}

/** A Labs › Keyboard › Hold space choice's name. */
internal val HoldSpace.label get() = when (this) {
    HoldSpace.Languages -> R.string.hold_space_languages
    HoldSpace.Cursor -> R.string.hold_space_cursor_choice
}

/** A Labs › Keyboard › Hold space choice's line under its name. */
private val HoldSpace.detail get() = when (this) {
    HoldSpace.Languages -> R.string.hold_space_languages_detail
    HoldSpace.Cursor -> R.string.hold_space_cursor_detail_choice
}

/** Licence files the credits name, in the order they appear in assets/licenses. */
private fun licenceFiles(context: Context) =
    context.assets.list("licenses").orEmpty().filter { it != "credits.txt" }.sorted()

/** Known licence files' readable titles; anything else keeps its file name. */
private fun licenceTitleRes(file: String) = when (file) {
    "OFL-1.1.txt" -> R.string.licence_title_ofl
    "apache-2.0.txt" -> R.string.licence_title_apache
    "cc-by-4.0.txt" -> R.string.licence_title_cc_by_4
    "cc0-1.0.txt" -> R.string.licence_title_cc0
    "google-books-cc-by-3.0.txt" -> R.string.licence_title_google_books
    "lucide.txt" -> R.string.licence_title_lucide
    "mpl-1.1.txt" -> R.string.licence_title_mpl
    "rla-LICENSE.md" -> R.string.licence_title_rla_license
    "rla-README_hunspell_es.txt" -> R.string.licence_title_rla_readme
    "scowl.txt" -> R.string.licence_title_scowl
    "unicode.txt" -> R.string.licence_title_unicode
    else -> null
}

@Composable
private fun licenceTitle(file: String): String =
    licenceTitleRes(file)?.let { stringResource(it) } ?: file

private data class ChoiceOption<T>(val value: T, val label: String, val detail: String? = null)

/** The shared choice selection sheet: stock ModalBottomSheet, no drag handle, stock rows. */
@Composable
private fun <T> ChoiceSheet(
    title: String,
    options: List<ChoiceOption<T>>,
    selected: T,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = MaterialTheme.shapes.sheetTop,
        containerColor = keyboardSheetColor(),
        dragHandle = null,
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 8.dp),
            )
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 440.dp)
                    .verticalScroll(rememberScrollState())
                    .selectableGroup(),
            ) {
                options.forEach { option ->
                    val chosen = option.value == selected
                    val detail = option.detail
                    val supporting: (@Composable () -> Unit)? = if (detail != null) {
                        { Text(detail) }
                    } else {
                        null
                    }
                    ListItem(
                        modifier = Modifier.selectable(
                            selected = chosen,
                            role = Role.RadioButton,
                        ) {
                            onSelect(option.value)
                        },
                        headlineContent = {
                            Text(
                                text = option.label,
                                style = if (chosen) {
                                    MaterialTheme.typography.bodyLargeEmphasized
                                } else {
                                    MaterialTheme.typography.bodyLarge
                                },
                            )
                        },
                        supportingContent = supporting,
                        trailingContent = { RadioButton(selected = chosen, onClick = null) },
                    )
                }
            }
        }
    }
}

private enum class CardPosition { Single, Top, Middle, Bottom }

private fun cardPosition(index: Int, count: Int): CardPosition = when {
    count <= 1 -> CardPosition.Single
    index <= 0 -> CardPosition.Top
    index >= count - 1 -> CardPosition.Bottom
    else -> CardPosition.Middle
}

/** Segmented settings card (STYLE.md §10): 16dp outer corners and 4dp gaps between cards. */
@Composable
private fun SettingsCard(
    position: CardPosition = CardPosition.Single,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = when (position) {
        CardPosition.Single -> MaterialTheme.shapes.large
        CardPosition.Top -> MaterialTheme.shapes.settingsTop
        CardPosition.Middle -> MaterialTheme.shapes.none
        CardPosition.Bottom -> MaterialTheme.shapes.settingsBottom
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = shape,
        color = keyboardCardColor(),
    ) {
        Column(Modifier.fillMaxWidth(), content = content)
    }
}

/** Collection-approved 18dp content card for information and documents. */
@Composable
private fun ContentCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.contentCard,
        color = keyboardCardColor(),
    ) {
        Column(Modifier.fillMaxWidth(), content = content)
    }
}

@Composable
private fun SettingsSection(
    title: String,
    supporting: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(
            modifier = Modifier.padding(horizontal = 4.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.semantics { heading() },
            )
            if (supporting != null) {
                Text(
                    text = supporting,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            content = content,
        )
    }
}

@Composable
private fun Chevron() {
    Icon(
        painter = painterResource(R.drawable.ic_chevron_right),
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun ExternalIcon() {
    Icon(
        painter = painterResource(R.drawable.ic_open_in_new),
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(20.dp),
    )
}

@Composable
private fun ValueTrailing(value: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 160.dp),
        )
        Chevron()
    }
}

@Composable
private fun ClickableRow(
    title: String,
    supporting: String? = null,
    value: String? = null,
    external: Boolean = false,
    chevron: Boolean = true,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val supportingContent: (@Composable () -> Unit)? = if (supporting != null) {
        { Text(supporting) }
    } else {
        null
    }
    val trailingContent: (@Composable () -> Unit)? = when {
        value != null -> { { ValueTrailing(value) } }
        external -> { { ExternalIcon() } }
        chevron -> { { Chevron() } }
        else -> null
    }
    ListItem(
        modifier = Modifier
            .alpha(if (enabled) 1f else 0.38f)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        headlineContent = { Text(title) },
        supportingContent = supportingContent,
        trailingContent = trailingContent,
    )
}

@Composable
private fun SwitchRow(
    title: String,
    supporting: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    ListItem(
        modifier = Modifier.toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange),
        headlineContent = { Text(title) },
        supportingContent = { Text(supporting) },
        trailingContent = { Switch(checked = checked, onCheckedChange = null) },
    )
}

@Composable
private fun SettingsScaffold(
    title: String,
    onBack: (() -> Unit)?,
    content: @Composable ColumnScope.() -> Unit,
) {
    Scaffold(
        containerColor = keyboardPageColor(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = title,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack) {
                            Icon(
                                painter = painterResource(R.drawable.ic_back),
                                contentDescription = stringResource(R.string.back),
                            )
                        }
                    } else {
                        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                            Icon(
                                painter = painterResource(R.drawable.ic_keyboard),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = keyboardBarColor()),
            )
        },
    ) { inner ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(inner)
                .consumeWindowInsets(inner)
                .imePadding(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = ContentMaxWidth)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp),
                content = content,
            )
        }
    }
}

@Composable
internal fun HexSettings(setup: Setup, typing: TypingPreferences,
                         setupPage: (Int) -> Unit,
                         systemSettings: () -> Unit, startPage: String? = null) {
    var page by rememberSaveable {
        mutableStateOf(when (startPage) {
            MainActivity.PAGE_KEYBOARD -> Page.Keyboard
            MainActivity.PAGE_LANGUAGES -> Page.Languages
            else -> Page.Home
        })
    }
    // Page names, oldest first, so Back follows the path taken (About → Licences → Licence and so on).
    var history by rememberSaveable { mutableStateOf("") }
    var forward by rememberSaveable { mutableStateOf(true) }
    var licence by rememberSaveable { mutableStateOf("") }
    var practice by remember { mutableStateOf("") }
    var sheet by rememberSaveable { mutableStateOf("") }
    val context = LocalContext.current
    // The activity and the IME write the same preferences.
    // Observe them even while trying the keyboard inside this page.
    var revision by remember { mutableIntStateOf(0) }
    DisposableEffect(context) {
        val stores = listOf("speech", "typing", AdaptiveTouchStore.FILE, ThemePreferences.STORE)
            .map { context.getSharedPreferences(it, Context.MODE_PRIVATE) }
        val changed = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> revision++ }
        stores.forEach { it.registerOnSharedPreferenceChangeListener(changed) }
        onDispose { stores.forEach { it.unregisterOnSharedPreferenceChangeListener(changed) } }
    }
    var packRevision by remember { mutableIntStateOf(0) }
    DisposableEffect(Unit) {
        val listener: (String, PackInstallState) -> Unit = { _, state ->
            if (state !is PackInstallState.Downloading) packRevision++
        }
        TypingPackInstaller.addListener(listener)
        onDispose { TypingPackInstaller.removeListener(listener) }
    }
    val availableLayouts = remember(revision, packRevision) {
        Spoken.available().filter { TypingPacks.available(context, it) }
    }
    val enabledLayouts = remember(revision, packRevision, availableLayouts) {
        typing.effectiveEnabledLayouts(availableLayouts)
    }
    val enabledAvailable = remember(enabledLayouts, availableLayouts) {
        availableLayouts.filter { it in enabledLayouts }
    }
    val automatic = remember(revision, packRevision, LocalConfiguration.current, enabledLayouts, availableLayouts) {
        resolveLayout(systemLocales(context).map { it.language }, null, enabledLayouts) { it in availableLayouts }
    }
    // The active pinned language, only when the resolver can actually pick it (enabled and available).
    val selectedLayout = remember(revision, packRevision, enabledAvailable) {
        typing.layout?.takeIf { it in enabledAvailable }
    }
    val height = remember(revision) { typing.height }
    val emojiSuggestions = remember(revision) { typing.emojiSuggestions }
    val emojiSearch = remember(revision) { typing.emojiSearch }
    val emojiFavourites = remember(revision) { typing.emojiFavourites }
    val keyboardTools = remember(revision) { typing.keyboardTools }
    val toolsBetweenWords = remember(revision) { typing.toolsBetweenWords }
    val clipboardHistory = remember(revision) { typing.clipboardHistory }
    val clipboardRetention = remember(revision) { typing.clipboardRetention }
    val offerCopied = remember(revision) { typing.offerCopied }
    val smartQuotes = remember(revision) { typing.smartQuotes }
    val swipeDeleteLetters = remember(revision) { typing.swipeDeleteLetters }
    val holdSpace = remember(revision) { typing.holdSpace }
    val marksTakeFixSpace = remember(revision) { typing.marksTakeFixSpace }
    val marksKeepSpace = remember(revision) { typing.marksKeepSpace }
    val holdClick = remember(revision) { typing.holdClick }
    val slideTicks = remember(revision) { typing.slideTicks }
    val closingQuoteTakesSpace = remember(revision) { typing.closingQuoteTakesSpace }
    val swiftKeyLayout = remember(revision) { typing.swiftKeyLayout }
    val compactGerman = remember(revision) { typing.compactGerman }
    val learnWords = remember(revision) { typing.learnWords }
    val adaptiveTouch = remember(revision) { typing.adaptiveTouch }
    val fastTaps = remember(revision) { typing.fastTaps }
    val letterSpaces = remember(revision) { typing.letterSpaces }
    val shiftedWords = remember(revision) { typing.shiftedWords }
    // Labs › Keyboard › Adaptive touch: how far it has learned (labelled taps on one key plane, and whether any reads your
    // own centres), and whether the phone keeps averages, which Reset touch learning removes even with the lab off.
    val touchStatus = remember(revision, adaptiveTouch) {
        if (adaptiveTouch) AdaptiveTouchStore.get(context).let { it.taps to it.anyActive } else null
    }
    val touchStored = remember(revision) { AdaptiveTouchStore.stored(context) }
    var resettingTouch by remember { mutableStateOf(false) }
    val passwordManager = remember(revision) { typing.passwordManagerSuggestions }
    val volumeInMenu = remember(revision) { typing.volumeInMenu }
    val keyColors = remember(revision) { typing.keyColors }
    val keyColor = remember(revision) { typing.keyColor }
    val hardwareKeyboard = remember(revision) { typing.hardwareKeyboard }
    val holdDelay = remember(revision) { typing.holdDelay }
    val testOnHome = remember(revision) { typing.testKeyboardOnHome }
    // A hidden field or leaving Labs shows the saved line again, never an unsaved draft.
    LaunchedEffect(page) { if (page != Page.Labs) resettingTouch = false }
    val autoCapitalize = remember(revision) { typing.autoCapitalize }
    val autocorrect = remember(revision) { typing.autocorrect }
    val swearWords = remember(revision) { typing.suggestSwearWords }
    val spatial = remember(revision) { typing.spatial }
    val swipe = remember(revision) { typing.swipe }
    val suggestions = remember(revision) { typing.suggestions }
    val doubleSpacePeriod = remember(revision) { typing.doubleSpacePeriod }
    val popups = remember(revision) { typing.popups }
    val haptics = remember(revision) { typing.haptics }
    val letterSymbols = remember(revision) { typing.letterSymbols }
    val numberRow = remember(revision) { typing.numberRow }
    val actionBarLeft = remember(revision) { typing.actionBarLeft }
    val actionBarMode = remember(revision) { typing.actionBarMode }
    val oneHanded = remember(revision) { typing.oneHanded }
    val oneHandedLeft = remember(revision) { typing.oneHandedLeft }
    val localCurrency = remember(revision) { typing.localCurrency }
    val appLanguageTag = remember(revision) { AppLocale.selectedTag(context) }
    val themeMode = remember(revision) { ThemePreferences.themeMode(context) }
    val dynamicColor = remember(revision) { ThemePreferences.dynamicColor(context) }
    val seedColor = remember(revision) { ThemePreferences.seedColor(context) }
    val textScalePercent = remember(revision) { ThemePreferences.textScalePercent(context) }
    val keyboardTheme = remember(revision) { ThemePreferences.keyboardTheme(context) }
    fun open(next: Page) {
        forward = true
        history = if (history.isEmpty()) page.name else history + "," + page.name
        page = next
    }
    fun back() {
        forward = false
        val parts = history.split(",").filter { it.isNotEmpty() }
        if (parts.isNotEmpty()) {
            history = parts.dropLast(1).joinToString(",")
            page = Page.valueOf(parts.last())
        } else {
            page = page.parent
        }
    }
    BackHandler(page != Page.Home) { back() }

    val motion = MaterialTheme.motionScheme
    val spatialSpec = motion.defaultSpatialSpec<Float>()
    val effectsSpec = motion.fastEffectsSpec<Float>()

    Surface(Modifier.fillMaxSize(), color = keyboardPageColor()) {
        AnimatedContent(
            targetState = page,
            transitionSpec = {
                if (forward) {
                    (fadeIn(effectsSpec) + scaleIn(spatialSpec, initialScale = 0.94f)) togetherWith
                        (fadeOut(effectsSpec) + scaleOut(spatialSpec, targetScale = 0.98f))
                } else {
                    (fadeIn(effectsSpec) + scaleIn(spatialSpec, initialScale = 0.98f)) togetherWith
                        (fadeOut(effectsSpec) + scaleOut(spatialSpec, targetScale = 0.94f))
                }
            },
            label = "settingsPage",
            modifier = Modifier.fillMaxSize(),
        ) { currentPage ->
            val title = if (currentPage == Page.Licence) licenceTitle(licence) else stringResource(currentPage.title)
            val onBack: (() -> Unit)? = if (currentPage != Page.Home) {
                { back() }
            } else {
                null
            }
            SettingsScaffold(title = title, onBack = onBack) {
                when (currentPage) {
                    Page.Home -> {
                        val steps = if (setup.chosen) 0 else 1
                        val status = when {
                            steps > 0 -> pluralStringResource(R.plurals.home_finish_setup, steps, steps)
                            else -> stringResource(R.string.home_ready)
                        }
                        SettingsCard {
                            ListItem(
                                modifier = if (steps > 0) {
                                    Modifier.clickable(role = Role.Button) { setupPage(1) }
                                } else {
                                    Modifier
                                },
                                leadingContent = {
                                    Icon(
                                        painter = painterResource(
                                            if (steps == 0) R.drawable.ic_check else R.drawable.ic_keyboard,
                                        ),
                                        contentDescription = null,
                                        tint = if (steps == 0) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    )
                                },
                                headlineContent = {
                                    Text(
                                        text = status,
                                        style = if (steps == 0) {
                                            MaterialTheme.typography.bodyLargeEmphasized
                                        } else {
                                            MaterialTheme.typography.bodyLarge
                                        },
                                    )
                                },
                                trailingContent = if (steps > 0) {
                                    { Chevron() }
                                } else {
                                    null
                                },
                            )
                        }
                        val destinations = listOf<Pair<Page, Int?>>(
                            Page.Keyboard to null,
                            Page.Languages to R.string.settings_languages_detail,
                            Page.AppLanguage to languageNameRes(appLanguageTag),
                            Page.Theme to null,
                            Page.Privacy to null,
                            Page.Labs to null,
                            Page.About to null,
                        )
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            destinations.forEachIndexed { index, (dest, note) ->
                                val supporting: (@Composable () -> Unit)? = if (note != null) {
                                    { Text(stringResource(note)) }
                                } else {
                                    null
                                }
                                SettingsCard(position = cardPosition(index, destinations.size)) {
                                    ListItem(
                                        modifier = Modifier.clickable(role = Role.Button) { open(dest) },
                                        headlineContent = { Text(stringResource(dest.title)) },
                                        supportingContent = supporting,
                                        trailingContent = { Chevron() },
                                    )
                                }
                            }
                        }
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            SettingsCard(position = CardPosition.Top) {
                                ClickableRow(
                                    title = stringResource(R.string.home_keyboard_settings),
                                    external = true,
                                    onClick = systemSettings,
                                )
                            }
                            SettingsCard(position = CardPosition.Bottom) {
                                ClickableRow(
                                    title = stringResource(R.string.home_run_setup),
                                    onClick = { setupPage(1) },
                                )
                            }
                        }
                        if (testOnHome) {
                            PracticeField(practice) { practice = it }
                        }
                    }
                    Page.Keyboard -> {
                        val layoutNote = if (selectedLayout == null) {
                            stringResource(R.string.settings_layout_follows, automatic.label)
                        } else {
                            null
                        }
                        val layoutValue = selectedLayout?.label ?: stringResource(R.string.settings_automatic)
                        val layoutSupporting: (@Composable () -> Unit)? = if (layoutNote != null) {
                            { Text(layoutNote) }
                        } else {
                            null
                        }
                        SettingsSection(title = stringResource(R.string.settings_section_layout)) {
                            SettingsCard(position = CardPosition.Top) {
                                ListItem(
                                    modifier = Modifier.clickable(role = Role.Button) { open(Page.KeyboardLanguages) },
                                    headlineContent = { Text(stringResource(R.string.settings_keyboard_layout)) },
                                    supportingContent = layoutSupporting,
                                    trailingContent = { ValueTrailing(layoutValue) },
                                )
                            }
                            SettingsCard(position = CardPosition.Middle) {
                                ClickableRow(
                                    title = stringResource(R.string.settings_languages),
                                    supporting = stringResource(R.string.settings_languages_detail),
                                    onClick = { open(Page.Languages) },
                                )
                            }
                            SettingsCard(position = CardPosition.Middle) {
                                ClickableRow(
                                    title = stringResource(R.string.settings_keyboard_height),
                                    value = stringResource(height.label),
                                    onClick = { sheet = "height" },
                                )
                            }
                            SettingsCard(position = CardPosition.Middle) {
                                SwitchRow(
                                    title = stringResource(R.string.number_row),
                                    supporting = stringResource(R.string.number_row_detail),
                                    checked = numberRow,
                                    onCheckedChange = { typing.numberRow = it },
                                )
                            }
                            SettingsCard(position = CardPosition.Middle) {
                                ClickableRow(
                                    title = stringResource(R.string.settings_action_bar_mode),
                                    value = stringResource(actionBarModeLabel(actionBarMode)),
                                    onClick = { sheet = "actionBarMode" },
                                )
                            }
                            SettingsCard(position = CardPosition.Middle) {
                                SwitchRow(
                                    title = stringResource(R.string.settings_expand_left),
                                    supporting = stringResource(R.string.settings_expand_left_detail),
                                    checked = actionBarLeft,
                                    onCheckedChange = { typing.actionBarLeft = it },
                                )
                            }
                            SettingsCard(position = CardPosition.Middle) {
                                SwitchRow(
                                    title = stringResource(R.string.settings_one_handed),
                                    supporting = stringResource(R.string.settings_one_handed_detail),
                                    checked = oneHanded,
                                    onCheckedChange = { typing.oneHanded = it },
                                )
                            }
                            SettingsCard(position = CardPosition.Bottom) {
                                ClickableRow(
                                    title = stringResource(R.string.settings_one_handed_side),
                                    value = stringResource(
                                        if (oneHandedLeft) R.string.settings_one_handed_side_left
                                        else R.string.settings_one_handed_side_right,
                                    ),
                                    enabled = oneHanded,
                                    onClick = { sheet = "oneHandedSide" },
                                )
                            }
                        }
                        SettingsSection(title = stringResource(R.string.settings_section_typing)) {
                            val typingCount = 9 + if (autocorrect) 1 else 0 + if (clipboardHistory) 1 else 0
                            var typingIndex = 0
                            SettingsCard(position = cardPosition(typingIndex++, typingCount)) {
                                SwitchRow(
                                    title = stringResource(R.string.settings_auto_capitalisation),
                                    supporting = stringResource(R.string.settings_auto_capitalisation_detail),
                                    checked = autoCapitalize,
                                    onCheckedChange = { typing.autoCapitalize = it },
                                )
                            }
                            SettingsCard(position = cardPosition(typingIndex++, typingCount)) {
                                SwitchRow(
                                    title = stringResource(R.string.settings_autocorrect),
                                    supporting = stringResource(R.string.settings_autocorrect_detail),
                                    checked = autocorrect,
                                    onCheckedChange = { typing.autocorrect = it },
                                )
                            }
                            // Shown under Autocorrect while it is on, as on iPhone (it was alone on an Experiments page, on by default).
                            if (autocorrect) {
                                SettingsCard(position = cardPosition(typingIndex++, typingCount)) {
                                    SwitchRow(
                                        title = stringResource(R.string.settings_spatial),
                                        supporting = stringResource(R.string.settings_spatial_detail),
                                        checked = spatial,
                                        onCheckedChange = { typing.spatial = it },
                                    )
                                }
                            }
                            SettingsCard(position = cardPosition(typingIndex++, typingCount)) {
                                SwitchRow(
                                    title = stringResource(R.string.settings_swipe),
                                    supporting = stringResource(R.string.settings_swipe_detail),
                                    checked = swipe,
                                    onCheckedChange = { typing.swipe = it },
                                )
                            }
                            SettingsCard(position = cardPosition(typingIndex++, typingCount)) {
                                SwitchRow(
                                    title = stringResource(R.string.settings_suggestions),
                                    supporting = stringResource(R.string.settings_suggestions_detail),
                                    checked = suggestions,
                                    onCheckedChange = { typing.suggestions = it },
                                )
                            }
                            SettingsCard(position = cardPosition(typingIndex++, typingCount)) {
                                SwitchRow(
                                    title = stringResource(R.string.settings_double_space_period),
                                    supporting = stringResource(R.string.settings_double_space_period_detail),
                                    checked = doubleSpacePeriod,
                                    onCheckedChange = { typing.doubleSpacePeriod = it },
                                )
                            }
                            SettingsCard(position = cardPosition(typingIndex++, typingCount)) {
                                SwitchRow(
                                    title = stringResource(R.string.settings_swear_words),
                                    supporting = stringResource(R.string.settings_swear_words_detail),
                                    checked = swearWords,
                                    onCheckedChange = { typing.suggestSwearWords = it },
                                )
                            }
                            SettingsCard(position = cardPosition(typingIndex++, typingCount)) {
                                ClickableRow(
                                    title = stringResource(R.string.settings_personal_dictionary),
                                    supporting = stringResource(R.string.settings_personal_dictionary_detail),
                                    external = true,
                                    onClick = {
                                        try { context.startActivity(Intent(Settings.ACTION_USER_DICTIONARY_SETTINGS)) }
                                        catch (_: android.content.ActivityNotFoundException) {}
                                    },
                                )
                            }
                            SettingsCard(position = cardPosition(typingIndex++, typingCount)) {
                                ClickableRow(
                                    title = stringResource(R.string.settings_words),
                                    supporting = stringResource(R.string.settings_words_detail),
                                    onClick = { context.startActivity(Intent(context, WordsActivity::class.java)) },
                                )
                            }
                            SettingsCard(position = cardPosition(typingIndex++, typingCount)) {
                                // Keyboard › Clipboard history: off deletes every kept text at once, as its line says.
                                SwitchRow(
                                    title = stringResource(R.string.clipboard_history),
                                    supporting = stringResource(R.string.clipboard_history_detail),
                                    checked = clipboardHistory,
                                    onCheckedChange = {
                                        typing.clipboardHistory = it
                                        if (it) ClipboardHistory.begin(context) else ClipboardHistory.deleteAll(context)
                                    },
                                )
                            }
                            if (clipboardHistory) {
                                SettingsCard(position = cardPosition(typingIndex++, typingCount)) {
                                    // Keyboard › Clipboard history › Keep copied items for: how long unpinned copies stay.
                                    ClickableRow(
                                        title = stringResource(R.string.settings_clipboard_retention),
                                        value = stringResource(clipboardRetention.label),
                                        onClick = { sheet = "clipboardRetention" },
                                    )
                                }
                            }
                        }
                        SettingsSection(title = stringResource(R.string.settings_section_keys)) {
                            val keysCount = 9
                            var keysIndex = 0
                            SettingsCard(position = cardPosition(keysIndex++, keysCount)) {
                                SwitchRow(
                                    title = stringResource(R.string.settings_popups),
                                    supporting = stringResource(R.string.settings_popups_detail),
                                    checked = popups,
                                    onCheckedChange = { typing.popups = it },
                                )
                            }
                            SettingsCard(position = cardPosition(keysIndex++, keysCount)) {
                                SwitchRow(
                                    title = stringResource(R.string.settings_haptics),
                                    supporting = stringResource(R.string.settings_haptics_detail),
                                    checked = haptics,
                                    onCheckedChange = { typing.haptics = it },
                                )
                            }
                            SettingsCard(position = cardPosition(keysIndex++, keysCount)) {
                                KeyClickRows(typing, revision)
                            }
                            SettingsCard(position = cardPosition(keysIndex++, keysCount)) {
                                KeyVibrationRows(typing, revision)
                            }
                            SettingsCard(position = cardPosition(keysIndex++, keysCount)) {
                                ClickableRow(
                                    title = stringResource(R.string.hold_delay),
                                    supporting = stringResource(R.string.hold_delay_detail),
                                    value = stringResource(holdDelay.label),
                                    onClick = { sheet = "holdDelay" },
                                )
                            }
                            SettingsCard(position = cardPosition(keysIndex++, keysCount)) {
                                SwitchRow(
                                    title = stringResource(R.string.keyboard_tools),
                                    supporting = stringResource(R.string.keyboard_tools_detail),
                                    checked = keyboardTools,
                                    onCheckedChange = { typing.keyboardTools = it },
                                )
                            }
                            SettingsCard(position = cardPosition(keysIndex++, keysCount)) {
                                SwitchRow(
                                    title = stringResource(R.string.emoji_suggestions),
                                    supporting = stringResource(R.string.emoji_suggestions_detail),
                                    checked = emojiSuggestions,
                                    onCheckedChange = { typing.emojiSuggestions = it },
                                )
                            }
                            SettingsCard(position = cardPosition(keysIndex++, keysCount)) {
                                SwitchRow(
                                    title = stringResource(R.string.emoji_search),
                                    supporting = stringResource(R.string.emoji_search_detail),
                                    checked = emojiSearch,
                                    onCheckedChange = { typing.emojiSearch = it },
                                )
                            }
                            SettingsCard(position = cardPosition(keysIndex++, keysCount)) {
                                SwitchRow(
                                    title = stringResource(R.string.emoji_favourites),
                                    supporting = stringResource(R.string.emoji_favourites_detail),
                                    checked = emojiFavourites,
                                    onCheckedChange = { typing.emojiFavourites = it },
                                )
                            }
                        }
                        // With Labs › Keyboard › Test keyboard on Home, the field is on Home instead.
                        if (!testOnHome) {
                            PracticeField(practice) { practice = it }
                        }
                    }
                    Page.KeyboardLanguages -> {
                        SettingsSection(title = stringResource(R.string.settings_active_language)) {
                            val options: List<Spoken?> = listOf<Spoken?>(null) + enabledAvailable
                            options.forEachIndexed { index, option ->
                                val chosen = selectedLayout == option
                                val supporting: (@Composable () -> Unit)? = if (option == null) {
                                    { Text(stringResource(R.string.settings_layout_follows, automatic.label)) }
                                } else {
                                    null
                                }
                                SettingsCard(position = cardPosition(index, options.size)) {
                                    ListItem(
                                        modifier = Modifier.selectable(
                                            selected = chosen,
                                            role = Role.RadioButton,
                                        ) {
                                            if (!chosen) typing.selectLayout(option, availableLayouts)
                                        },
                                        headlineContent = {
                                            Text(
                                                text = option?.label ?: stringResource(R.string.settings_automatic),
                                                style = if (chosen) {
                                                    MaterialTheme.typography.bodyLargeEmphasized
                                                } else {
                                                    MaterialTheme.typography.bodyLarge
                                                },
                                            )
                                        },
                                        supportingContent = supporting,
                                        trailingContent = { RadioButton(selected = chosen, onClick = null) },
                                    )
                                }
                            }
                        }
                        SettingsSection(
                            title = stringResource(R.string.settings_enabled_languages),
                            supporting = stringResource(R.string.settings_enabled_languages_detail),
                        ) {
                            availableLayouts.forEachIndexed { index, language ->
                                val checked = language in enabledAvailable
                                val lastEnabled = checked && enabledAvailable.size <= 1
                                val supporting: (@Composable () -> Unit)? = if (lastEnabled) {
                                    { Text(stringResource(R.string.settings_last_language_hint)) }
                                } else {
                                    null
                                }
                                SettingsCard(position = cardPosition(index, availableLayouts.size)) {
                                    ListItem(
                                        modifier = Modifier.toggleable(
                                            value = checked,
                                            enabled = !lastEnabled,
                                            role = Role.Checkbox,
                                        ) {
                                            if (checked) {
                                                typing.removeEnabledLayout(language, availableLayouts)
                                                if (typing.layout == language) typing.layout = null
                                            } else {
                                                typing.addEnabledLayout(language, availableLayouts)
                                            }
                                        },
                                        headlineContent = {
                                            Text(
                                                text = language.label,
                                                color = if (lastEnabled) {
                                                    MaterialTheme.colorScheme.outline
                                                } else {
                                                    MaterialTheme.colorScheme.onSurface
                                                },
                                            )
                                        },
                                        supportingContent = supporting,
                                        trailingContent = {
                                            Checkbox(checked = checked, onCheckedChange = null, enabled = !lastEnabled)
                                        },
                                    )
                                }
                            }
                        }
                        SettingsCard {
                            ClickableRow(
                                title = stringResource(R.string.settings_languages),
                                supporting = stringResource(R.string.settings_languages_detail),
                                onClick = { open(Page.Languages) },
                            )
                        }
                    }
                    Page.Languages -> {
                        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            Text(
                                text = stringResource(R.string.languages_intro),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 4.dp),
                            )
                            SettingsCard {
                                ListItem(
                                    headlineContent = { Text(Spoken.English.label) },
                                    supportingContent = { Text(stringResource(R.string.languages_english_builtin)) },
                                )
                            }
                            val packs = remember { TypingPacks.all(context) }
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                packs.forEachIndexed { index, pack ->
                                    SettingsCard(position = cardPosition(index, packs.size)) {
                                        LanguagePackRow(pack)
                                    }
                                }
                            }
                        }
                    }
                    Page.Theme -> ThemePage(
                        themeMode = themeMode,
                        dynamicColor = dynamicColor,
                        seedColor = seedColor,
                        textScalePercent = textScalePercent,
                        keyboardTheme = keyboardTheme,
                        keyColors = keyColors,
                        keyColor = keyColor,
                        onThemeMode = { sheet = "theme" },
                        onDynamicColor = { ThemePreferences.setDynamicColor(context, it) },
                        onSeedColor = {
                            ThemePreferences.setSeedColor(context, it.toArgb())
                            ThemePreferences.setDynamicColor(context, false)
                        },
                        onKeyboardTheme = { sheet = "keyboardTheme" },
                        onKeyColors = { typing.keyColors = it },
                        onKeyColor = { sheet = "keyColor" },
                        onTextScale = { ThemePreferences.setTextScalePercent(context, it) },
                    )
                    Page.Privacy -> {
                        PrivacyStatement()
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            SettingsCard(position = CardPosition.Top) {
                                ClickableRow(
                                    title = stringResource(R.string.settings_privacy_policy),
                                    onClick = { open(Page.Policy) },
                                )
                            }
                            SettingsCard(position = CardPosition.Bottom) {
                                ClickableRow(
                                    title = stringResource(R.string.settings_licences),
                                    onClick = { open(Page.Licences) },
                                )
                            }
                        }
                    }
                    Page.Labs -> {
                        SettingsSection(title = stringResource(R.string.labs_keyboard)) {
                            SettingsCard {
                                // Labs › Keyboard › Hardware keyboard: off, Android hides the input view with a
                                // physical keyboard attached and no key of it is read.
                                SwitchRow(
                                    title = stringResource(R.string.hardware_keyboard),
                                    supporting = stringResource(R.string.hardware_keyboard_detail),
                                    checked = hardwareKeyboard,
                                    onCheckedChange = { typing.hardwareKeyboard = it },
                                )
                                HorizontalDivider(Modifier.padding(start = 16.dp))
                                SwitchRow(
                                    title = stringResource(R.string.letter_symbols),
                                    supporting = stringResource(R.string.letter_symbols_detail),
                                    checked = letterSymbols,
                                    onCheckedChange = { typing.letterSymbols = it },
                                )
                                HorizontalDivider(Modifier.padding(start = 16.dp))
                                SwitchRow(
                                    title = stringResource(R.string.local_currency),
                                    supporting = stringResource(R.string.local_currency_detail),
                                    checked = localCurrency,
                                    onCheckedChange = { typing.localCurrency = it },
                                )
                                HorizontalDivider(Modifier.padding(start = 16.dp))
                                SwitchRow(
                                    title = stringResource(R.string.swiftkey_layout),
                                    supporting = stringResource(R.string.swiftkey_layout_detail),
                                    checked = swiftKeyLayout,
                                    onCheckedChange = { typing.swiftKeyLayout = it },
                                )
                                HorizontalDivider(Modifier.padding(start = 16.dp))
                                SwitchRow(
                                    title = stringResource(R.string.compact_german),
                                    supporting = stringResource(R.string.compact_german_detail),
                                    checked = compactGerman,
                                    onCheckedChange = { typing.compactGerman = it },
                                )
                            }
                        }
                        SettingsSection(title = stringResource(R.string.settings_section_typing)) {
                            SettingsCard {
                                SwitchRow(
                                    title = stringResource(R.string.smart_quotes),
                                    supporting = stringResource(R.string.smart_quotes_detail),
                                    checked = smartQuotes,
                                    onCheckedChange = { typing.smartQuotes = it },
                                )
                                HorizontalDivider(Modifier.padding(start = 16.dp))
                                SwitchRow(
                                    title = stringResource(R.string.swipe_delete_letters),
                                    supporting = stringResource(R.string.swipe_delete_letters_detail),
                                    checked = swipeDeleteLetters,
                                    onCheckedChange = { typing.swipeDeleteLetters = it },
                                )
                                HorizontalDivider(Modifier.padding(start = 16.dp))
                                DeleteWordsRows(typing, revision)
                                HorizontalDivider(Modifier.padding(start = 16.dp))
                                // Labs › Keyboard › Hold space: Change language is what a hold has always done, so it is the lab off.
                                ClickableRow(
                                    title = stringResource(R.string.hold_space),
                                    supporting = stringResource(R.string.hold_space_detail),
                                    value = stringResource(holdSpace.label),
                                    onClick = { sheet = "holdSpace" },
                                )
                                HorizontalDivider(Modifier.padding(start = 16.dp))
                                ImportedWordsRows(typing, revision)
                                HorizontalDivider(Modifier.padding(start = 16.dp))
                                SwitchRow(
                                    title = stringResource(R.string.marks_take_fix_space),
                                    supporting = stringResource(R.string.marks_take_fix_space_detail),
                                    checked = marksTakeFixSpace,
                                    onCheckedChange = { typing.marksTakeFixSpace = it },
                                )
                                HorizontalDivider(Modifier.padding(start = 16.dp))
                                SwitchRow(
                                    title = stringResource(R.string.marks_keep_space),
                                    supporting = stringResource(R.string.marks_keep_space_detail),
                                    checked = marksKeepSpace,
                                    onCheckedChange = { typing.marksKeepSpace = it },
                                )
                                HorizontalDivider(Modifier.padding(start = 16.dp))
                                SwitchRow(
                                    title = stringResource(R.string.closing_quote_takes_space),
                                    supporting = stringResource(R.string.closing_quote_takes_space_detail),
                                    checked = closingQuoteTakesSpace,
                                    onCheckedChange = { typing.closingQuoteTakesSpace = it },
                                )
                                HorizontalDivider(Modifier.padding(start = 16.dp))
                                SwitchRow(
                                    title = stringResource(R.string.learn_words),
                                    supporting = stringResource(R.string.learn_words_detail),
                                    checked = learnWords,
                                    onCheckedChange = { typing.learnWords = it },
                                )
                                HorizontalDivider(Modifier.padding(start = 16.dp))
                                // Labs › Keyboard › Looser fast taps: off, every tap is read with the same spread, nothing is tuned,
                                // and what it tuned is forgotten.
                                SwitchRow(
                                    title = stringResource(R.string.fast_taps),
                                    supporting = stringResource(R.string.fast_taps_detail),
                                    checked = fastTaps,
                                    onCheckedChange = {
                                        typing.fastTaps = it
                                        if (!it) typing.forgetFastTapsGain()
                                    },
                                )
                                HorizontalDivider(Modifier.padding(start = 16.dp))
                                SwitchRow(
                                    title = stringResource(R.string.letter_spaces),
                                    supporting = stringResource(R.string.letter_spaces_detail),
                                    checked = letterSpaces,
                                    onCheckedChange = { typing.letterSpaces = it },
                                )
                                HorizontalDivider(Modifier.padding(start = 16.dp))
                                SwitchRow(
                                    title = stringResource(R.string.shifted_words),
                                    supporting = stringResource(R.string.shifted_words_detail),
                                    checked = shiftedWords,
                                    onCheckedChange = { typing.shiftedWords = it },
                                )
                                HorizontalDivider(Modifier.padding(start = 16.dp))
                                // Labs › Keyboard › Adaptive touch: off, the keys read the drawn centres and learn nothing;
                                // what was learned stays on the phone until Reset touch learning or Delete what Hex learned.
                                SwitchRow(
                                    title = stringResource(R.string.adaptive_touch),
                                    supporting = stringResource(R.string.adaptive_touch_detail),
                                    checked = adaptiveTouch,
                                    onCheckedChange = { typing.adaptiveTouch = it },
                                )
                                touchStatus?.let { (taps, active) ->
                                    Text(
                                        text = if (active) {
                                            stringResource(R.string.adaptive_touch_active)
                                        } else {
                                            stringResource(
                                                R.string.adaptive_touch_learning,
                                                minOf(taps, AdaptiveTouchModel.ACTIVE_TAPS),
                                                AdaptiveTouchModel.ACTIVE_TAPS,
                                            )
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                                    )
                                }
                                if (adaptiveTouch || touchStored) {
                                    HorizontalDivider(Modifier.padding(start = 16.dp))
                                    ClickableRow(
                                        title = stringResource(R.string.adaptive_touch_reset),
                                        chevron = false,
                                        onClick = { resettingTouch = true },
                                    )
                                }
                            }
                        }
                        SettingsSection(title = stringResource(R.string.settings_section_keys)) {
                            SettingsCard {
                                SwitchRow(
                                    title = stringResource(R.string.hold_click),
                                    supporting = stringResource(R.string.hold_click_detail),
                                    checked = holdClick,
                                    onCheckedChange = { typing.holdClick = it },
                                )
                                HorizontalDivider(Modifier.padding(start = 16.dp))
                                SwitchRow(
                                    title = stringResource(R.string.slide_ticks),
                                    supporting = stringResource(R.string.slide_ticks_detail),
                                    checked = slideTicks,
                                    onCheckedChange = { typing.slideTicks = it },
                                )
                            }
                        }
                        SettingsSection(title = stringResource(R.string.labs_section_menu)) {
                            SettingsCard {
                                // Labs › Keyboard › Keyboard tools between words: needs Keyboard tools; off, the strip is as before.
                                SwitchRow(
                                    title = stringResource(R.string.tools_between_words),
                                    supporting = stringResource(R.string.tools_between_words_detail),
                                    checked = toolsBetweenWords,
                                    onCheckedChange = { typing.toolsBetweenWords = it },
                                )
                                HorizontalDivider(Modifier.padding(start = 16.dp))
                                // Labs › Keyboard › Offer what I just copied: reads only what Clipboard history keeps.
                                SwitchRow(
                                    title = stringResource(R.string.offer_copied),
                                    supporting = stringResource(R.string.offer_copied_detail),
                                    checked = offerCopied,
                                    onCheckedChange = { typing.offerCopied = it },
                                )
                                HorizontalDivider(Modifier.padding(start = 16.dp))
                                SwitchRow(
                                    title = stringResource(R.string.password_manager_suggestions),
                                    supporting = stringResource(R.string.password_manager_suggestions_detail),
                                    checked = passwordManager,
                                    onCheckedChange = { typing.passwordManagerSuggestions = it },
                                )
                                HorizontalDivider(Modifier.padding(start = 16.dp))
                                // Labs › Keyboard › Volume in the Hex menu: off, the Hex menu has no Volume row.
                                SwitchRow(
                                    title = stringResource(R.string.volume_in_menu),
                                    supporting = stringResource(R.string.volume_in_menu_detail),
                                    checked = volumeInMenu,
                                    onCheckedChange = { typing.volumeInMenu = it },
                                )
                                HorizontalDivider(Modifier.padding(start = 16.dp))
                                SwitchRow(
                                    title = stringResource(R.string.test_keyboard_on_home),
                                    supporting = stringResource(R.string.test_keyboard_on_home_detail),
                                    checked = testOnHome,
                                    onCheckedChange = { typing.testKeyboardOnHome = it },
                                )
                            }
                        }
                    }
                    Page.AppLanguage -> {
                        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = stringResource(R.string.settings_app_language_detail),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 4.dp),
                            )
                            SettingsCard {
                                LanguageOptions.forEachIndexed { index, option ->
                                    if (index != 0) HorizontalDivider(Modifier.padding(start = 16.dp))
                                    val chosen = option.tag == appLanguageTag
                                    ListItem(
                                        modifier = Modifier.selectable(
                                            selected = chosen,
                                            role = Role.RadioButton,
                                        ) {
                                            if (!chosen) {
                                                AppLocale.select(context, option.tag)
                                                // Android 13+ recreates the activity itself when LocaleManager changes.
                                                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                                                    (context as? Activity)?.recreate()
                                                }
                                            }
                                        },
                                        headlineContent = {
                                            Text(
                                                text = stringResource(option.nameRes),
                                                style = if (chosen) {
                                                    MaterialTheme.typography.bodyLargeEmphasized
                                                } else {
                                                    MaterialTheme.typography.bodyLarge
                                                },
                                            )
                                        },
                                        trailingContent = { RadioButton(selected = chosen, onClick = null) },
                                    )
                                }
                            }
                        }
                    }
                    Page.Policy, Page.Licences, Page.Licence -> {
                        val asset = when (currentPage) {
                            Page.Policy -> "privacy-policy.txt"
                            Page.Licences -> "licenses/credits.txt"
                            else -> "licenses/$licence"
                        }
                        val text = remember(asset) {
                            runCatching { context.assets.open(asset).bufferedReader().use { it.readText() } }.getOrNull()
                        }
                        if (text == null) {
                            if (currentPage == Page.Policy) {
                                PrivacyStatement()
                            } else {
                                ContentCard {
                                    Text(
                                        text = stringResource(R.string.document_unavailable),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(16.dp),
                                    )
                                }
                            }
                        } else {
                            ContentCard {
                                SelectionContainer {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        Document(text)
                                    }
                                }
                            }
                        }
                        // The credits name these files; each opens here.
                        if (currentPage == Page.Licences) {
                            SettingsCard {
                                licenceFiles(context).forEachIndexed { index, file ->
                                    if (index != 0) HorizontalDivider(Modifier.padding(start = 16.dp))
                                    ClickableRow(
                                        title = licenceTitle(file),
                                        onClick = {
                                            licence = file
                                            open(Page.Licence)
                                        },
                                    )
                                }
                            }
                        }
                    }
                    Page.About -> AboutPage(
                        onOpenPrivacyPolicy = { open(Page.Policy) },
                        onOpenLicences = { open(Page.Licences) },
                    )
                }
            }
        }
    }

    if (resettingTouch) {
        AlertDialog(
            onDismissRequest = { resettingTouch = false },
            title = { Text(stringResource(R.string.adaptive_touch_reset_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    AdaptiveTouchStore.clear(context)
                    resettingTouch = false
                }) { Text(stringResource(R.string.adaptive_touch_reset_action)) }
            },
            dismissButton = {
                TextButton(onClick = { resettingTouch = false }) {
                    Text(stringResource(R.string.learn_fixes_cancel))
                }
            },
        )
    }

    when (sheet) {
        "theme" -> ChoiceSheet(
            title = stringResource(R.string.theme_mode),
            options = listOf(
                ChoiceOption(ThemeMode.SYSTEM, stringResource(R.string.theme_system)),
                ChoiceOption(ThemeMode.LIGHT, stringResource(R.string.theme_light)),
                ChoiceOption(ThemeMode.DARK, stringResource(R.string.theme_dark)),
                ChoiceOption(ThemeMode.BLACK, stringResource(R.string.theme_black)),
            ),
            selected = themeMode,
            onSelect = {
                ThemePreferences.setThemeMode(context, it)
                sheet = ""
            },
            onDismiss = { sheet = "" },
        )
        "keyboardTheme" -> ChoiceSheet(
            title = stringResource(R.string.settings_keyboard_theme),
            options = listOf(
                ChoiceOption(KeyboardTheme.App, stringResource(R.string.settings_keyboard_theme_app)),
                ChoiceOption(KeyboardTheme.Classic, stringResource(R.string.settings_keyboard_theme_classic)),
            ),
            selected = keyboardTheme,
            onSelect = {
                ThemePreferences.setKeyboardTheme(context, it)
                sheet = ""
            },
            onDismiss = { sheet = "" },
        )
        "height" -> ChoiceSheet(
            title = stringResource(R.string.settings_keyboard_height),
            options = KeyboardHeight.entries.map { ChoiceOption(it, stringResource(it.label)) },
            selected = height,
            onSelect = {
                typing.height = it
                sheet = ""
            },
            onDismiss = { sheet = "" },
        )
        "keyColor" -> ChoiceSheet(
            title = stringResource(R.string.key_color),
            options = KeyColor.entries.map { ChoiceOption(it, stringResource(it.label)) },
            selected = keyColor,
            onSelect = {
                typing.keyColor = it
                sheet = ""
            },
            onDismiss = { sheet = "" },
        )
        "clipboardRetention" -> ChoiceSheet(
            title = stringResource(R.string.settings_clipboard_retention),
            options = ClipboardRetention.entries.map { ChoiceOption(it, stringResource(it.label)) },
            selected = clipboardRetention,
            onSelect = {
                typing.clipboardRetention = it
                sheet = ""
            },
            onDismiss = { sheet = "" },
        )
        "holdDelay" -> ChoiceSheet(
            title = stringResource(R.string.hold_delay),
            options = HoldDelay.entries.map {
                ChoiceOption(it, stringResource(it.label), stringResource(R.string.hold_delay_millis, it.millis))
            },
            selected = holdDelay,
            onSelect = {
                typing.holdDelay = it
                sheet = ""
            },
            onDismiss = { sheet = "" },
        )
        "holdSpace" -> ChoiceSheet(
            title = stringResource(R.string.hold_space),
            options = HoldSpace.entries.map {
                ChoiceOption(it, stringResource(it.label), stringResource(it.detail))
            },
            selected = holdSpace,
            onSelect = {
                typing.holdSpace = it
                sheet = ""
            },
            onDismiss = { sheet = "" },
        )
        "actionBarMode" -> ChoiceSheet(
            title = stringResource(R.string.settings_action_bar_mode),
            options = ActionBarMode.entries.map { ChoiceOption(it, stringResource(actionBarModeLabel(it))) },
            selected = actionBarMode,
            onSelect = {
                typing.actionBarMode = it
                sheet = ""
            },
            onDismiss = { sheet = "" },
        )
        "oneHandedSide" -> ChoiceSheet(
            title = stringResource(R.string.settings_one_handed_side),
            options = listOf(
                ChoiceOption(false, stringResource(R.string.settings_one_handed_side_right)),
                ChoiceOption(true, stringResource(R.string.settings_one_handed_side_left)),
            ),
            selected = oneHandedLeft,
            onSelect = {
                typing.oneHandedLeft = it
                sheet = ""
            },
            onDismiss = { sheet = "" },
        )
    }
}

@Composable
private fun LanguagePackRow(pack: PackInfo) {
    val context = LocalContext.current
    val state = TypingPackInstaller.state(context, pack.code)
    val name = Spoken.matching(pack.code)?.label ?: pack.name
    val size = Formatter.formatShortFileSize(context, pack.sizeBytes)
    var confirmDelete by remember { mutableStateOf(false) }
    val detail = when (state) {
        PackInstallState.Installed -> "$size · ${stringResource(R.string.languages_installed)}"
        is PackInstallState.Error -> "$size · ${stringResource(R.string.languages_download_failed)}"
        else -> size
    }
    Column(Modifier.fillMaxWidth()) {
        ListItem(
            headlineContent = { Text(name) },
            supportingContent = { Text(detail) },
            trailingContent = {
                when (state) {
                    PackInstallState.NotInstalled -> TextButton(
                        onClick = { TypingPackInstaller.install(context, pack) },
                    ) { Text(stringResource(R.string.languages_download)) }
                    is PackInstallState.Downloading -> TextButton(
                        onClick = { TypingPackInstaller.cancel(pack.code) },
                    ) { Text(stringResource(R.string.languages_cancel)) }
                    PackInstallState.Installed -> TextButton(
                        onClick = { confirmDelete = true },
                    ) { Text(stringResource(R.string.languages_delete)) }
                    is PackInstallState.Error -> TextButton(
                        onClick = { TypingPackInstaller.install(context, pack) },
                    ) { Text(stringResource(R.string.languages_retry)) }
                }
            },
        )
        if (state is PackInstallState.Downloading) {
            val total = if (state.total > 0) state.total else pack.sizeBytes
            val fraction = (state.bytes.toFloat() / total).coerceIn(0f, 1f)
            val percent = ((state.bytes * 100) / total).toInt().coerceIn(0, 100)
            Column(
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = stringResource(R.string.languages_downloading, percent),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                LinearProgressIndicator(
                    progress = { fraction },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.languages_delete_confirm, name)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    TypingPackInstaller.delete(context, pack.code)
                }) { Text(stringResource(R.string.languages_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) {
                    Text(stringResource(R.string.languages_cancel))
                }
            },
        )
    }
}

/** Keyboard › Action bar position's current value name. */
private fun actionBarModeLabel(mode: ActionBarMode): Int = when (mode) {
    ActionBarMode.Row -> R.string.settings_action_bar_mode_row
    ActionBarMode.Overlay -> R.string.settings_action_bar_mode_overlay
}

private data class LanguageOption(val tag: String, val nameRes: Int)

/**
 * The 20 locales from DESIGN.md. Names stay in their own language. System first, English
 * second, then the rest alphabetical by English language name.
 */
private val LanguageOptions = listOf(
    LanguageOption(AppLocale.SYSTEM_TAG, R.string.language_option_system),
    LanguageOption("en", R.string.language_option_en),
    LanguageOption("ar", R.string.language_option_ar),
    LanguageOption("bn", R.string.language_option_bn),
    LanguageOption("zh-CN", R.string.language_option_zh_cn),
    LanguageOption("zh-TW", R.string.language_option_zh_tw),
    LanguageOption("nl", R.string.language_option_nl),
    LanguageOption("fr", R.string.language_option_fr),
    LanguageOption("de", R.string.language_option_de),
    LanguageOption("hi", R.string.language_option_hi),
    LanguageOption("id", R.string.language_option_id),
    LanguageOption("it", R.string.language_option_it),
    LanguageOption("ja", R.string.language_option_ja),
    LanguageOption("ko", R.string.language_option_ko),
    LanguageOption("pl", R.string.language_option_pl),
    LanguageOption("pt", R.string.language_option_pt),
    LanguageOption("ru", R.string.language_option_ru),
    LanguageOption("es", R.string.language_option_es),
    LanguageOption("tr", R.string.language_option_tr),
    LanguageOption("ur", R.string.language_option_ur),
    LanguageOption("vi", R.string.language_option_vi),
)

private fun languageNameRes(tag: String): Int =
    LanguageOptions.firstOrNull { it.tag == tag }?.nameRes
        ?: R.string.language_option_en

private fun themeModeLabel(mode: ThemeMode): Int = when (mode) {
    ThemeMode.SYSTEM -> R.string.theme_system
    ThemeMode.LIGHT -> R.string.theme_light
    ThemeMode.DARK -> R.string.theme_dark
    ThemeMode.BLACK -> R.string.theme_black
}

private fun keyboardThemeLabel(theme: KeyboardTheme): Int = when (theme) {
    KeyboardTheme.App -> R.string.settings_keyboard_theme_app
    KeyboardTheme.Classic -> R.string.settings_keyboard_theme_classic
}

@Composable
private fun ThemePage(
    themeMode: ThemeMode,
    dynamicColor: Boolean,
    seedColor: Int,
    textScalePercent: Int,
    keyboardTheme: KeyboardTheme,
    keyColors: Boolean,
    keyColor: KeyColor,
    onThemeMode: () -> Unit,
    onDynamicColor: (Boolean) -> Unit,
    onSeedColor: (Color) -> Unit,
    onKeyboardTheme: () -> Unit,
    onKeyColors: (Boolean) -> Unit,
    onKeyColor: () -> Unit,
    onTextScale: (Int) -> Unit,
) {
    val dynamicAvailable = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val colorEnabled = !dynamicAvailable || !dynamicColor
    val supportingColor = MaterialTheme.colorScheme.onSurfaceVariant
    val disabledColor = MaterialTheme.colorScheme.outline
    val textSizeTitle = stringResource(R.string.theme_text_size_title)
    val textSizeValue = stringResource(R.string.theme_text_size_value, textScalePercent)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(24.dp)) {
        SettingsSection(title = stringResource(R.string.settings_theme)) {
            SettingsCard(position = CardPosition.Top) {
                ClickableRow(
                    title = stringResource(R.string.theme_mode),
                    supporting = stringResource(themeModeLabel(themeMode)),
                    onClick = onThemeMode,
                )
            }
            SettingsCard(position = CardPosition.Bottom) {
                ListItem(
                    modifier = Modifier.toggleable(
                        value = dynamicAvailable && dynamicColor,
                        enabled = dynamicAvailable,
                        role = Role.Switch,
                    ) { if (dynamicAvailable) onDynamicColor(it) },
                    headlineContent = {
                        Text(
                            text = stringResource(R.string.dynamic_color_title),
                            color = if (dynamicAvailable) MaterialTheme.colorScheme.onSurface else disabledColor,
                        )
                    },
                    supportingContent = {
                        Text(
                            text = stringResource(
                                if (dynamicAvailable) R.string.dynamic_color_subtitle
                                else R.string.dynamic_color_unavailable,
                            ),
                            color = if (dynamicAvailable) supportingColor else disabledColor,
                        )
                    },
                    trailingContent = {
                        Switch(
                            checked = dynamicAvailable && dynamicColor,
                            onCheckedChange = null,
                            enabled = dynamicAvailable,
                        )
                    },
                )
            }
        }
        SettingsSection(title = stringResource(R.string.theme_color_title)) {
            SettingsCard {
                Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                    Text(
                        text = stringResource(
                            if (colorEnabled) R.string.theme_color_subtitle
                            else R.string.theme_color_disabled,
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (colorEnabled) supportingColor else disabledColor,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                    Spacer(Modifier.height(12.dp))
                    // All 22 seeds wrap across lines instead of hiding off-screen.
                    FlowRow(
                        modifier = Modifier.fillMaxWidth().selectableGroup().padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        SeedColorOptions.forEach { option ->
                            SeedPreset(
                                option = option,
                                selected = seedColor == option.color.toArgb(),
                                enabled = colorEnabled,
                                onSelect = { onSeedColor(option.color) },
                            )
                        }
                    }
                }
            }
        }
        SettingsSection(
            title = stringResource(R.string.theme_keyboard_title),
            supporting = stringResource(R.string.theme_keyboard_supporting),
        ) {
            SettingsCard(position = CardPosition.Top) {
                ClickableRow(
                    title = stringResource(R.string.settings_keyboard_theme),
                    value = stringResource(keyboardThemeLabel(keyboardTheme)),
                    onClick = onKeyboardTheme,
                )
            }
            SettingsCard(position = if (keyColors) CardPosition.Middle else CardPosition.Bottom) {
                ListItem(
                    modifier = Modifier.toggleable(value = keyColors, role = Role.Switch) { onKeyColors(it) },
                    headlineContent = { Text(stringResource(R.string.key_colors)) },
                    supportingContent = { Text(stringResource(R.string.key_colors_detail)) },
                    trailingContent = { Switch(checked = keyColors, onCheckedChange = null) },
                )
            }
            if (keyColors) {
                SettingsCard(position = CardPosition.Bottom) {
                    ClickableRow(
                        title = stringResource(R.string.key_color),
                        value = stringResource(keyColor.label),
                        onClick = onKeyColor,
                    )
                }
            }
        }
        SettingsSection(title = textSizeTitle) {
            SettingsCard {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Slider(
                            value = textScalePercent.toFloat(),
                            onValueChange = { value ->
                                val snapped = ((value / ThemePreferences.TEXT_SCALE_STEP).roundToInt() *
                                    ThemePreferences.TEXT_SCALE_STEP)
                                    .coerceIn(ThemePreferences.MIN_TEXT_SCALE, ThemePreferences.MAX_TEXT_SCALE)
                                if (snapped != textScalePercent) onTextScale(snapped)
                            },
                            valueRange = ThemePreferences.MIN_TEXT_SCALE.toFloat()..
                                ThemePreferences.MAX_TEXT_SCALE.toFloat(),
                            steps = (ThemePreferences.MAX_TEXT_SCALE - ThemePreferences.MIN_TEXT_SCALE) /
                                ThemePreferences.TEXT_SCALE_STEP - 1,
                            modifier = Modifier.weight(1f).semantics {
                                contentDescription = textSizeTitle
                                stateDescription = textSizeValue
                            },
                        )
                        Text(
                            text = textSizeValue,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.theme_text_size_value, ThemePreferences.MIN_TEXT_SCALE),
                            style = MaterialTheme.typography.bodySmall,
                            color = supportingColor,
                        )
                        Text(
                            text = stringResource(R.string.theme_text_size_value, ThemePreferences.MAX_TEXT_SCALE),
                            style = MaterialTheme.typography.bodySmall,
                            color = supportingColor,
                        )
                    }
                    Text(
                        text = stringResource(R.string.theme_text_size_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = supportingColor,
                    )
                    Text(
                        text = stringResource(R.string.theme_text_size_sample),
                        style = MaterialTheme.typography.bodyLargeEmphasized,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

@Composable
private fun SeedPreset(
    option: SeedColorOption,
    selected: Boolean,
    enabled: Boolean,
    onSelect: () -> Unit,
) {
    val labelColor = if (enabled) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.outline
    Column(
        modifier = Modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onSelect)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier.size(44.dp).then(
                if (selected) {
                    Modifier.border(2.dp, MaterialTheme.colorScheme.primary, CircleShape)
                } else {
                    Modifier
                },
            ),
            contentAlignment = Alignment.Center,
        ) {
            // While Material You makes seeds unavailable the swatch itself dims too.
            Box(Modifier.alpha(if (enabled) 1f else 0.38f)) {
                SeedSwatch(option.color, 36.dp)
            }
        }
        Text(
            text = stringResource(option.nameRes),
            style = MaterialTheme.typography.labelMedium,
            color = labelColor,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

/** The in-app privacy statement: shown on Settings › Privacy and as the fallback when the bundled
 * privacy-policy document is not present. */
@Composable
private fun PrivacyStatement() {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // A statement, not rows that look tappable.
        // The promise is never cut short: it wraps, with the lock beside its first line.
        ContentCard {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(verticalAlignment = Alignment.Top) {
                    Icon(
                        painter = painterResource(R.drawable.ic_lock),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 3.dp).size(16.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.settings_privacy_line),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Text(
                    text = stringResource(R.string.settings_privacy_detail),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        // What each lab keeps, one row per lab under its own name: rows with no arrow, so they read as a
        // list, not as links. The policy, one tap away, keeps the long form.
        SettingsSection(title = stringResource(R.string.settings_privacy_labs)) {
            SettingsCard {
                listOf(
                    R.string.adaptive_touch to R.string.settings_privacy_lab_touch,
                    R.string.fast_taps to R.string.settings_privacy_lab_fast_taps,
                    R.string.clipboard_history to R.string.settings_privacy_lab_clipboard,
                    R.string.imported_words to R.string.settings_privacy_lab_words,
                    R.string.learn_words to R.string.settings_privacy_lab_learned,
                ).forEachIndexed { index, (name, keeps) ->
                    if (index != 0) HorizontalDivider(Modifier.padding(start = 16.dp))
                    ListItem(
                        headlineContent = { Text(stringResource(name)) },
                        supportingContent = { Text(stringResource(keeps)) },
                    )
                }
            }
        }
    }
}

/** Plain text as paragraphs: hard-wrapped lines joined so they wrap to the screen, and a short first line
 * with no closing punctuation (the policy's section names) set as a heading. */
@Composable private fun Document(text: String) {
    for (block in text.trim().split(Regex("\\n\\s*\\n"))) {
        val lines = block.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.isEmpty()) continue
        val titled = lines.size > 1 && lines[0].length <= 40 && lines[0].last() !in ".,:;!?)"
        if (titled) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(lines[0], style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface)
                Text(reflow(lines.drop(1)), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            Text(reflow(lines), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Joins a line to the next unless it ends a sentence or a list entry, or ends with an address. */
private fun reflow(lines: List<String>) = buildString {
    for ((i, line) in lines.withIndex()) {
        append(line)
        if (i == lines.lastIndex) break
        val ends = line.last() in ".:;!?)" || line.substringAfterLast(' ').startsWith("http")
        append(if (ends) "\n" else " ")
    }
}

/** The Test keyboard… field: Keyboard's practice field, or Home's with Labs › Keyboard › Test keyboard on Home. */
@Composable
private fun PracticeField(practice: String, mod: Modifier = Modifier, change: (String) -> Unit) {
    OutlinedTextField(
        value = practice,
        onValueChange = change,
        modifier = mod.fillMaxWidth(),
        label = { Text(stringResource(R.string.settings_test_keyboard)) },
        maxLines = 4,
    )
}
