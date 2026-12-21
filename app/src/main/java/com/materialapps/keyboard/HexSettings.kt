@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.materialapps.keyboard

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Build
import android.provider.Settings
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import com.materialapps.keyboard.keyboard.KeyColor
import com.materialapps.keyboard.keyboard.ClipboardHistory
import com.materialapps.keyboard.keyboard.HoldDelay
import com.materialapps.keyboard.keyboard.HoldSpace
import com.materialapps.keyboard.keyboard.KeyboardHeight
import com.materialapps.keyboard.typing.AdaptiveTouchModel
import com.materialapps.keyboard.typing.AdaptiveTouchStore
import com.materialapps.keyboard.typing.PackInfo
import com.materialapps.keyboard.typing.PackInstallState
import com.materialapps.keyboard.typing.Spoken
import com.materialapps.keyboard.typing.TypingPackInstaller
import com.materialapps.keyboard.typing.TypingPacks
import com.materialapps.keyboard.typing.TypingPreferences
import com.materialapps.keyboard.typing.resolveLayout
import com.materialapps.keyboard.typing.systemLocales
import com.materialapps.keyboard.words.ImportedWordsRows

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
        dragHandle = null,
    ) {
        Column(Modifier.fillMaxWidth().padding(bottom = 16.dp).selectableGroup()) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 12.dp),
            )
            Column(
                Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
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

@Composable
internal fun HexSettings(setup: Setup, typing: TypingPreferences,
                         setupPage: (Int) -> Unit,
                         systemSettings: () -> Unit, startPage: String? = null) {
    var page by rememberSaveable {
        mutableStateOf(when (startPage) {
            MainActivity.PAGE_KEYBOARD -> Page.Keyboard
            else -> Page.Home
        })
    }
    // Page names, oldest first, so Back follows the path taken (About → Licences → Licence and so on).
    var history by rememberSaveable { mutableStateOf("") }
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
        Spoken.entries.filter { TypingPacks.available(context, it) }
    }
    val enabledLayouts = remember(revision, packRevision) {
        typing.effectiveEnabledLayouts(availableLayouts)
    }
    val enabledAvailable = remember(enabledLayouts, availableLayouts) {
        availableLayouts.filter { it in enabledLayouts }
    }
    val automatic = remember(revision, packRevision, LocalConfiguration.current, enabledLayouts) {
        resolveLayout(systemLocales(context).map { it.language }, null, enabledLayouts) {
            TypingPacks.available(context, it)
        }
    }
    // The active pinned language, only when the resolver can actually pick it (enabled and installed).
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
    val hungarianQwerty = remember(revision) { typing.hungarianQwerty }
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
    val popups = remember(revision) { typing.popups }
    val haptics = remember(revision) { typing.haptics }
    val letterSymbols = remember(revision) { typing.letterSymbols }
    val numberRow = remember(revision) { typing.numberRow }
    val actionBarLeft = remember(revision) { typing.actionBarLeft }
    val oneHanded = remember(revision) { typing.oneHanded }
    val oneHandedLeft = remember(revision) { typing.oneHandedLeft }
    val localCurrency = remember(revision) { typing.localCurrency }
    val appLanguageTag = remember(revision) { AppLocale.selectedTag(context) }
    val themeMode = remember(revision) { ThemePreferences.themeMode(context) }
    val dynamicColor = remember(revision) { ThemePreferences.dynamicColor(context) }
    val seedColor = remember(revision) { ThemePreferences.seedColor(context) }
    val textScalePercent = remember(revision) { ThemePreferences.textScalePercent(context) }
    fun open(next: Page) {
        history = if (history.isEmpty()) page.name else history + "," + page.name
        page = next
    }
    fun back() {
        val parts = history.split(",").filter { it.isNotEmpty() }
        if (parts.isNotEmpty()) {
            history = parts.dropLast(1).joinToString(",")
            page = Page.valueOf(parts.last())
        } else {
            page = page.parent
        }
    }
    BackHandler(page != Page.Home) { back() }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Box(Modifier.safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
            key(page) {
                Column(Modifier.widthIn(max = 520.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp).padding(top = 12.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Column {
                        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (page == Page.Home) {
                                Icon(painterResource(R.drawable.ic_keyboard), null, Modifier.size(24.dp),
                                    tint = MaterialTheme.colorScheme.onSurface)
                                Spacer(Modifier.width(10.dp))
                            } else {
                                IconButton(onClick = { back() }) {
                                    Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back))
                                }
                            }
                            Text(
                                text = when {
                                    page == Page.Licence -> licence
                                    else -> stringResource(page.title)
                                },
                                style = MaterialTheme.typography.headlineSmall,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.semantics { heading() },
                            )
                        }
                        if (page == Page.Home) {
                            val steps = if (setup.chosen) 0 else 1
                            val status = when {
                                steps > 0 -> pluralStringResource(R.plurals.home_finish_setup, steps, steps)
                                else -> stringResource(R.string.home_ready)
                            }
                            Row(
                                modifier = (if (steps > 0) Modifier.clickable(role = Role.Button) { setupPage(1) } else Modifier)
                                    .heightIn(min = if (steps > 0) 44.dp else 26.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (steps == 0) {
                                    Icon(painterResource(R.drawable.ic_check), null, Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Spacer(Modifier.width(4.dp))
                                }
                                Text(
                                    text = status,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (steps > 0) {
                                    Spacer(Modifier.width(2.dp))
                                    Icon(painterResource(R.drawable.ic_chevron_right), null, Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                    when (page) {
                        Page.Home -> {
                            if (testOnHome) PracticeField(practice) { practice = it }
                            Card(Modifier.fillMaxWidth()) {
                                val entries = listOf(Page.Keyboard to null, Page.Languages to R.string.settings_languages_detail,
                                    Page.AppLanguage to languageNameRes(appLanguageTag), Page.Theme to null,
                                    Page.Privacy to null, Page.Labs to null, Page.About to null)
                                entries.forEachIndexed { i, (dest, note) ->
                                    if (i != 0) HorizontalDivider(Modifier.padding(start = 16.dp))
                                    val supporting: (@Composable () -> Unit)? = if (note != null) {
                                        { Text(stringResource(note)) }
                                    } else {
                                        null
                                    }
                                    ListItem(
                                        modifier = Modifier.clickable(role = Role.Button) { open(dest) },
                                        headlineContent = { Text(stringResource(dest.title)) },
                                        supportingContent = supporting,
                                        trailingContent = {
                                            Icon(painterResource(R.drawable.ic_chevron_right), null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                        },
                                    )
                                }
                            }
                            Card(Modifier.fillMaxWidth()) {
                                ListItem(
                                    modifier = Modifier.clickable(role = Role.Button, onClick = systemSettings),
                                    headlineContent = { Text(stringResource(R.string.home_keyboard_settings)) },
                                    trailingContent = {
                                        Icon(painterResource(R.drawable.ic_open_in_new), null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    },
                                )
                                HorizontalDivider(Modifier.padding(start = 16.dp))
                                ListItem(
                                    modifier = Modifier.clickable(role = Role.Button) { setupPage(1) },
                                    headlineContent = { Text(stringResource(R.string.home_run_setup)) },
                                    trailingContent = {
                                        Icon(painterResource(R.drawable.ic_chevron_right), null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    },
                                )
                            }
                        }
                        Page.Keyboard -> {
                            Card(Modifier.fillMaxWidth()) {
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
                                ListItem(
                                    modifier = Modifier.clickable(role = Role.Button) { open(Page.KeyboardLanguages) },
                                    headlineContent = { Text(stringResource(R.string.settings_keyboard_layout)) },
                                    supportingContent = layoutSupporting,
                                    trailingContent = {
                                        Row(verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text(layoutValue, style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Icon(painterResource(R.drawable.ic_chevron_right), null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    },
                                )
                                HorizontalDivider(Modifier.padding(start = 16.dp))
                                ListItem(
                                    modifier = Modifier.clickable(role = Role.Button) { sheet = "height" },
                                    headlineContent = { Text(stringResource(R.string.settings_keyboard_height)) },
                                    trailingContent = {
                                        Row(verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text(stringResource(height.label), style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Icon(painterResource(R.drawable.ic_chevron_right), null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    },
                                )
                                HorizontalDivider(Modifier.padding(start = 16.dp))
                                ListItem(
                                    modifier = Modifier.toggleable(value = autoCapitalize, role = Role.Switch) { typing.autoCapitalize = it },
                                    headlineContent = { Text(stringResource(R.string.settings_auto_capitalisation)) },
                                    supportingContent = { Text(stringResource(R.string.settings_auto_capitalisation_detail)) },
                                    trailingContent = { Switch(checked = autoCapitalize, onCheckedChange = null) },
                                )
                                HorizontalDivider(Modifier.padding(start = 16.dp))
                                ListItem(
                                    modifier = Modifier.toggleable(value = autocorrect, role = Role.Switch) { typing.autocorrect = it },
                                    headlineContent = { Text(stringResource(R.string.settings_autocorrect)) },
                                    supportingContent = { Text(stringResource(R.string.settings_autocorrect_detail)) },
                                    trailingContent = { Switch(checked = autocorrect, onCheckedChange = null) },
                                )
                                // Shown under Autocorrect while it is on, as on iPhone (it was alone on an Experiments page, on by default).
                                if (autocorrect) {
                                    HorizontalDivider(Modifier.padding(start = 16.dp))
                                    ListItem(
                                        modifier = Modifier.toggleable(value = spatial, role = Role.Switch) { typing.spatial = it },
                                        headlineContent = { Text(stringResource(R.string.settings_spatial)) },
                                        supportingContent = { Text(stringResource(R.string.settings_spatial_detail)) },
                                        trailingContent = { Switch(checked = spatial, onCheckedChange = null) },
                                    )
                                }
                                HorizontalDivider(Modifier.padding(start = 16.dp))
                                ListItem(
                                    modifier = Modifier.toggleable(value = numberRow, role = Role.Switch) { typing.numberRow = it },
                                    headlineContent = { Text(stringResource(R.string.number_row)) },
                                    supportingContent = { Text(stringResource(R.string.number_row_detail)) },
                                    trailingContent = { Switch(checked = numberRow, onCheckedChange = null) },
                                )
                                HorizontalDivider(Modifier.padding(start = 16.dp))
                                ListItem(
                                    modifier = Modifier.toggleable(value = actionBarLeft, role = Role.Switch) { typing.actionBarLeft = it },
                                    headlineContent = { Text(stringResource(R.string.settings_expand_left)) },
                                    supportingContent = { Text(stringResource(R.string.settings_expand_left_detail)) },
                                    trailingContent = { Switch(checked = actionBarLeft, onCheckedChange = null) },
                                )
                                HorizontalDivider(Modifier.padding(start = 16.dp))
                                ListItem(
                                    modifier = Modifier.toggleable(value = oneHanded, role = Role.Switch) { typing.oneHanded = it },
                                    headlineContent = { Text(stringResource(R.string.settings_one_handed)) },
                                    supportingContent = { Text(stringResource(R.string.settings_one_handed_detail)) },
                                    trailingContent = { Switch(checked = oneHanded, onCheckedChange = null) },
                                )
                                HorizontalDivider(Modifier.padding(start = 16.dp))
                                ListItem(
                                    modifier = Modifier.toggleable(value = oneHandedLeft, role = Role.Switch) { typing.oneHandedLeft = it },
                                    headlineContent = { Text(stringResource(R.string.settings_one_handed_left)) },
                                    supportingContent = { Text(stringResource(R.string.settings_one_handed_left_detail)) },
                                    trailingContent = { Switch(checked = oneHandedLeft, onCheckedChange = null) },
                                )
                                HorizontalDivider(Modifier.padding(start = 16.dp))
                                ListItem(
                                    modifier = Modifier.toggleable(value = swipe, role = Role.Switch) { typing.swipe = it },
                                    headlineContent = { Text(stringResource(R.string.settings_swipe)) },
                                    supportingContent = { Text(stringResource(R.string.settings_swipe_detail)) },
                                    trailingContent = { Switch(checked = swipe, onCheckedChange = null) },
                                )
                                HorizontalDivider(Modifier.padding(start = 16.dp))
                                ListItem(
                                    modifier = Modifier.toggleable(value = swearWords, role = Role.Switch) { typing.suggestSwearWords = it },
                                    headlineContent = { Text(stringResource(R.string.settings_swear_words)) },
                                    supportingContent = { Text(stringResource(R.string.settings_swear_words_detail)) },
                                    trailingContent = { Switch(checked = swearWords, onCheckedChange = null) },
                                )
                                // The words the keyboard keeps and suggests are Android's own personal dictionary.
                                HorizontalDivider(Modifier.padding(start = 16.dp))
                                ListItem(
                                    modifier = Modifier.clickable(role = Role.Button) {
                                        try { context.startActivity(Intent(Settings.ACTION_USER_DICTIONARY_SETTINGS)) }
                                        catch (_: android.content.ActivityNotFoundException) {}
                                    },
                                    headlineContent = { Text(stringResource(R.string.settings_personal_dictionary)) },
                                    supportingContent = { Text(stringResource(R.string.settings_personal_dictionary_detail)) },
                                    trailingContent = {
                                        Icon(painterResource(R.drawable.ic_open_in_new), null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    },
                                )
                                HorizontalDivider(Modifier.padding(start = 16.dp))
                                ListItem(
                                    modifier = Modifier.toggleable(value = popups, role = Role.Switch) { typing.popups = it },
                                    headlineContent = { Text(stringResource(R.string.settings_popups)) },
                                    supportingContent = { Text(stringResource(R.string.settings_popups_detail)) },
                                    trailingContent = { Switch(checked = popups, onCheckedChange = null) },
                                )
                                HorizontalDivider(Modifier.padding(start = 16.dp))
                                ListItem(
                                    modifier = Modifier.toggleable(value = haptics, role = Role.Switch) { typing.haptics = it },
                                    headlineContent = { Text(stringResource(R.string.settings_haptics)) },
                                    supportingContent = { Text(stringResource(R.string.settings_haptics_detail)) },
                                    trailingContent = { Switch(checked = haptics, onCheckedChange = null) },
                                )
                            }
                            // With Labs › Keyboard › Test keyboard on Home, the field is on Home instead.
                            if (!testOnHome) PracticeField(practice) { practice = it }
                        }
                        Page.KeyboardLanguages -> {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = stringResource(R.string.settings_active_language),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(start = 4.dp),
                                )
                                Card(Modifier.fillMaxWidth()) {
                                    val options: List<Spoken?> = listOf<Spoken?>(null) + enabledAvailable
                                    options.forEachIndexed { i, option ->
                                        if (i != 0) HorizontalDivider(Modifier.padding(start = 16.dp))
                                        val chosen = selectedLayout == option
                                        val supporting: (@Composable () -> Unit)? = if (option == null) {
                                            { Text(stringResource(R.string.settings_layout_follows, automatic.label)) }
                                        } else {
                                            null
                                        }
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
                                                    style = if (chosen) MaterialTheme.typography.bodyLargeEmphasized
                                                    else MaterialTheme.typography.bodyLarge,
                                                )
                                            },
                                            supportingContent = supporting,
                                            trailingContent = { RadioButton(selected = chosen, onClick = null) },
                                        )
                                    }
                                }
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = stringResource(R.string.settings_enabled_languages),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(start = 4.dp),
                                )
                                Text(
                                    text = stringResource(R.string.settings_enabled_languages_detail),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(start = 4.dp),
                                )
                                Card(Modifier.fillMaxWidth()) {
                                    availableLayouts.forEachIndexed { i, language ->
                                        if (i != 0) HorizontalDivider(Modifier.padding(start = 16.dp))
                                        val checked = language in enabledAvailable
                                        val lastEnabled = checked && enabledAvailable.size <= 1
                                        val supporting: (@Composable () -> Unit)? = if (lastEnabled) {
                                            { Text(stringResource(R.string.settings_last_language_hint)) }
                                        } else {
                                            null
                                        }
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
                                                    color = if (lastEnabled) MaterialTheme.colorScheme.outline
                                                    else MaterialTheme.colorScheme.onSurface,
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
                        }
                        Page.Theme -> ThemePage(
                            themeMode = themeMode,
                            dynamicColor = dynamicColor,
                            seedColor = seedColor,
                            textScalePercent = textScalePercent,
                            onThemeMode = { sheet = "theme" },
                            onDynamicColor = { ThemePreferences.setDynamicColor(context, it) },
                            onSeedColor = {
                                ThemePreferences.setSeedColor(context, it.toArgb())
                                ThemePreferences.setDynamicColor(context, false)
                            },
                            onTextScale = { ThemePreferences.setTextScalePercent(context, it) },
                        )
                        Page.Privacy -> {
                            PrivacyStatement()
                            Card(Modifier.fillMaxWidth()) {
                                ListItem(
                                    modifier = Modifier.clickable(role = Role.Button) { open(Page.Policy) },
                                    headlineContent = { Text(stringResource(R.string.settings_privacy_policy)) },
                                    trailingContent = {
                                        Icon(painterResource(R.drawable.ic_chevron_right), null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    },
                                )
                                HorizontalDivider(Modifier.padding(start = 16.dp))
                                ListItem(
                                    modifier = Modifier.clickable(role = Role.Button) { open(Page.Licences) },
                                    headlineContent = { Text(stringResource(R.string.settings_licences)) },
                                    trailingContent = {
                                        Icon(painterResource(R.drawable.ic_chevron_right), null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    },
                                )
                            }
                        }
                        Page.Labs -> {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = stringResource(R.string.labs_keyboard),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(start = 4.dp),
                                )
                                Card(Modifier.fillMaxWidth()) {
                                    // Labs › Keyboard › Hardware keyboard: off, Android hides the input view with a
                                    // physical keyboard attached and no key of it is read.
                                    ListItem(
                                        modifier = Modifier.toggleable(value = hardwareKeyboard, role = Role.Switch) { typing.hardwareKeyboard = it },
                                        headlineContent = { Text(stringResource(R.string.hardware_keyboard)) },
                                        supportingContent = { Text(stringResource(R.string.hardware_keyboard_detail)) },
                                        trailingContent = { Switch(checked = hardwareKeyboard, onCheckedChange = null) },
                                    )
                                    HorizontalDivider(Modifier.padding(start = 16.dp))
                                    ListItem(
                                        modifier = Modifier.toggleable(value = letterSymbols, role = Role.Switch) { typing.letterSymbols = it },
                                        headlineContent = { Text(stringResource(R.string.letter_symbols)) },
                                        supportingContent = { Text(stringResource(R.string.letter_symbols_detail)) },
                                        trailingContent = { Switch(checked = letterSymbols, onCheckedChange = null) },
                                    )
                                    HorizontalDivider(Modifier.padding(start = 16.dp))
                                    ListItem(
                                        modifier = Modifier.toggleable(value = localCurrency, role = Role.Switch) { typing.localCurrency = it },
                                        headlineContent = { Text(stringResource(R.string.local_currency)) },
                                        supportingContent = { Text(stringResource(R.string.local_currency_detail)) },
                                        trailingContent = { Switch(checked = localCurrency, onCheckedChange = null) },
                                    )
                                    HorizontalDivider(Modifier.padding(start = 16.dp))
                                    ListItem(
                                        modifier = Modifier.toggleable(value = emojiSuggestions, role = Role.Switch) { typing.emojiSuggestions = it },
                                        headlineContent = { Text(stringResource(R.string.emoji_suggestions)) },
                                        supportingContent = { Text(stringResource(R.string.emoji_suggestions_detail)) },
                                        trailingContent = { Switch(checked = emojiSuggestions, onCheckedChange = null) },
                                    )
                                    HorizontalDivider(Modifier.padding(start = 16.dp))
                                    // Labs › Keyboard › Emoji search: off, the emoji panel has no search bar.
                                    ListItem(
                                        modifier = Modifier.toggleable(value = emojiSearch, role = Role.Switch) { typing.emojiSearch = it },
                                        headlineContent = { Text(stringResource(R.string.emoji_search)) },
                                        supportingContent = { Text(stringResource(R.string.emoji_search_detail)) },
                                        trailingContent = { Switch(checked = emojiSearch, onCheckedChange = null) },
                                    )
                                    HorizontalDivider(Modifier.padding(start = 16.dp))
                                    // Labs › Keyboard › Emoji favourites: off, the panel is the picker's alone and no pins are read.
                                    ListItem(
                                        modifier = Modifier.toggleable(value = emojiFavourites, role = Role.Switch) { typing.emojiFavourites = it },
                                        headlineContent = { Text(stringResource(R.string.emoji_favourites)) },
                                        supportingContent = { Text(stringResource(R.string.emoji_favourites_detail)) },
                                        trailingContent = { Switch(checked = emojiFavourites, onCheckedChange = null) },
                                    )
                                    HorizontalDivider(Modifier.padding(start = 16.dp))
                                    ListItem(
                                        modifier = Modifier.toggleable(value = keyboardTools, role = Role.Switch) { typing.keyboardTools = it },
                                        headlineContent = { Text(stringResource(R.string.keyboard_tools)) },
                                        supportingContent = { Text(stringResource(R.string.keyboard_tools_detail)) },
                                        trailingContent = { Switch(checked = keyboardTools, onCheckedChange = null) },
                                    )
                                    HorizontalDivider(Modifier.padding(start = 16.dp))
                                    // Labs › Keyboard › Keyboard tools between words: needs Keyboard tools; off, the strip is as before.
                                    ListItem(
                                        modifier = Modifier.toggleable(value = toolsBetweenWords, role = Role.Switch) { typing.toolsBetweenWords = it },
                                        headlineContent = { Text(stringResource(R.string.tools_between_words)) },
                                        supportingContent = { Text(stringResource(R.string.tools_between_words_detail)) },
                                        trailingContent = { Switch(checked = toolsBetweenWords, onCheckedChange = null) },
                                    )
                                    HorizontalDivider(Modifier.padding(start = 16.dp))
                                    ListItem(
                                        modifier = Modifier.toggleable(value = smartQuotes, role = Role.Switch) { typing.smartQuotes = it },
                                        headlineContent = { Text(stringResource(R.string.smart_quotes)) },
                                        supportingContent = { Text(stringResource(R.string.smart_quotes_detail)) },
                                        trailingContent = { Switch(checked = smartQuotes, onCheckedChange = null) },
                                    )
                                    HorizontalDivider(Modifier.padding(start = 16.dp))
                                    ListItem(
                                        modifier = Modifier.toggleable(value = swipeDeleteLetters, role = Role.Switch) { typing.swipeDeleteLetters = it },
                                        headlineContent = { Text(stringResource(R.string.swipe_delete_letters)) },
                                        supportingContent = { Text(stringResource(R.string.swipe_delete_letters_detail)) },
                                        trailingContent = { Switch(checked = swipeDeleteLetters, onCheckedChange = null) },
                                    )
                                    HorizontalDivider(Modifier.padding(start = 16.dp))
                                    DeleteWordsRows(typing, revision)
                                    HorizontalDivider(Modifier.padding(start = 16.dp))
                                    // Labs › Keyboard › Hold delay: Default is today's timing, so it is the lab off.
                                    ListItem(
                                        modifier = Modifier.clickable(role = Role.Button) { sheet = "holdDelay" },
                                        headlineContent = { Text(stringResource(R.string.hold_delay)) },
                                        supportingContent = { Text(stringResource(R.string.hold_delay_detail)) },
                                        trailingContent = {
                                            Row(verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Text(stringResource(holdDelay.label), style = MaterialTheme.typography.labelLarge,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Icon(painterResource(R.drawable.ic_chevron_right), null,
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        },
                                    )
                                    HorizontalDivider(Modifier.padding(start = 16.dp))
                                    // Labs › Keyboard › Hold space: Change language is what a hold has always done, so it is the lab off.
                                    ListItem(
                                        modifier = Modifier.clickable(role = Role.Button) { sheet = "holdSpace" },
                                        headlineContent = { Text(stringResource(R.string.hold_space)) },
                                        supportingContent = { Text(stringResource(R.string.hold_space_detail)) },
                                        trailingContent = {
                                            Row(verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Text(stringResource(holdSpace.label), style = MaterialTheme.typography.labelLarge,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Icon(painterResource(R.drawable.ic_chevron_right), null,
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        },
                                    )
                                    HorizontalDivider(Modifier.padding(start = 16.dp))
                                    ImportedWordsRows(typing, revision)
                                    HorizontalDivider(Modifier.padding(start = 16.dp))
                                    ListItem(
                                        modifier = Modifier.toggleable(value = marksTakeFixSpace, role = Role.Switch) { typing.marksTakeFixSpace = it },
                                        headlineContent = { Text(stringResource(R.string.marks_take_fix_space)) },
                                        supportingContent = { Text(stringResource(R.string.marks_take_fix_space_detail)) },
                                        trailingContent = { Switch(checked = marksTakeFixSpace, onCheckedChange = null) },
                                    )
                                    HorizontalDivider(Modifier.padding(start = 16.dp))
                                    ListItem(
                                        modifier = Modifier.toggleable(value = marksKeepSpace, role = Role.Switch) { typing.marksKeepSpace = it },
                                        headlineContent = { Text(stringResource(R.string.marks_keep_space)) },
                                        supportingContent = { Text(stringResource(R.string.marks_keep_space_detail)) },
                                        trailingContent = { Switch(checked = marksKeepSpace, onCheckedChange = null) },
                                    )
                                    HorizontalDivider(Modifier.padding(start = 16.dp))
                                    ListItem(
                                        modifier = Modifier.toggleable(value = holdClick, role = Role.Switch) { typing.holdClick = it },
                                        headlineContent = { Text(stringResource(R.string.hold_click)) },
                                        supportingContent = { Text(stringResource(R.string.hold_click_detail)) },
                                        trailingContent = { Switch(checked = holdClick, onCheckedChange = null) },
                                    )
                                    HorizontalDivider(Modifier.padding(start = 16.dp))
                                    ListItem(
                                        modifier = Modifier.toggleable(value = slideTicks, role = Role.Switch) { typing.slideTicks = it },
                                        headlineContent = { Text(stringResource(R.string.slide_ticks)) },
                                        supportingContent = { Text(stringResource(R.string.slide_ticks_detail)) },
                                        trailingContent = { Switch(checked = slideTicks, onCheckedChange = null) },
                                    )
                                    HorizontalDivider(Modifier.padding(start = 16.dp))
                                    ListItem(
                                        modifier = Modifier.toggleable(value = closingQuoteTakesSpace, role = Role.Switch) { typing.closingQuoteTakesSpace = it },
                                        headlineContent = { Text(stringResource(R.string.closing_quote_takes_space)) },
                                        supportingContent = { Text(stringResource(R.string.closing_quote_takes_space_detail)) },
                                        trailingContent = { Switch(checked = closingQuoteTakesSpace, onCheckedChange = null) },
                                    )
                                    HorizontalDivider(Modifier.padding(start = 16.dp))
                                    ListItem(
                                        modifier = Modifier.toggleable(value = swiftKeyLayout, role = Role.Switch) { typing.swiftKeyLayout = it },
                                        headlineContent = { Text(stringResource(R.string.swiftkey_layout)) },
                                        supportingContent = { Text(stringResource(R.string.swiftkey_layout_detail)) },
                                        trailingContent = { Switch(checked = swiftKeyLayout, onCheckedChange = null) },
                                    )
                                    HorizontalDivider(Modifier.padding(start = 16.dp))
                                    ListItem(
                                        modifier = Modifier.toggleable(value = compactGerman, role = Role.Switch) { typing.compactGerman = it },
                                        headlineContent = { Text(stringResource(R.string.compact_german)) },
                                        supportingContent = { Text(stringResource(R.string.compact_german_detail)) },
                                        trailingContent = { Switch(checked = compactGerman, onCheckedChange = null) },
                                    )
                                    HorizontalDivider(Modifier.padding(start = 16.dp))
                                    ListItem(
                                        modifier = Modifier.toggleable(value = hungarianQwerty, role = Role.Switch) { typing.hungarianQwerty = it },
                                        headlineContent = { Text(stringResource(R.string.hungarian_qwerty)) },
                                        supportingContent = { Text(stringResource(R.string.hungarian_qwerty_detail)) },
                                        trailingContent = { Switch(checked = hungarianQwerty, onCheckedChange = null) },
                                    )
                                    HorizontalDivider(Modifier.padding(start = 16.dp))
                                    ListItem(
                                        modifier = Modifier.toggleable(value = learnWords, role = Role.Switch) { typing.learnWords = it },
                                        headlineContent = { Text(stringResource(R.string.learn_words)) },
                                        supportingContent = { Text(stringResource(R.string.learn_words_detail)) },
                                        trailingContent = { Switch(checked = learnWords, onCheckedChange = null) },
                                    )
                                    HorizontalDivider(Modifier.padding(start = 16.dp))
                                    // Labs › Keyboard › Looser fast taps: off, every tap is read with the same spread, nothing is tuned,
                                    // and what it tuned is forgotten.
                                    ListItem(
                                        modifier = Modifier.toggleable(value = fastTaps, role = Role.Switch) {
                                            typing.fastTaps = it; if (!it) typing.forgetFastTapsGain()
                                        },
                                        headlineContent = { Text(stringResource(R.string.fast_taps)) },
                                        supportingContent = { Text(stringResource(R.string.fast_taps_detail)) },
                                        trailingContent = { Switch(checked = fastTaps, onCheckedChange = null) },
                                    )
                                    HorizontalDivider(Modifier.padding(start = 16.dp))
                                    ListItem(
                                        modifier = Modifier.toggleable(value = letterSpaces, role = Role.Switch) { typing.letterSpaces = it },
                                        headlineContent = { Text(stringResource(R.string.letter_spaces)) },
                                        supportingContent = { Text(stringResource(R.string.letter_spaces_detail)) },
                                        trailingContent = { Switch(checked = letterSpaces, onCheckedChange = null) },
                                    )
                                    HorizontalDivider(Modifier.padding(start = 16.dp))
                                    ListItem(
                                        modifier = Modifier.toggleable(value = shiftedWords, role = Role.Switch) { typing.shiftedWords = it },
                                        headlineContent = { Text(stringResource(R.string.shifted_words)) },
                                        supportingContent = { Text(stringResource(R.string.shifted_words_detail)) },
                                        trailingContent = { Switch(checked = shiftedWords, onCheckedChange = null) },
                                    )
                                    HorizontalDivider(Modifier.padding(start = 16.dp))
                                    // Labs › Keyboard › Adaptive touch: off, the keys read the drawn centres and learn nothing;
                                    // what was learned stays on the phone until Reset touch learning or Delete what Hex learned.
                                    ListItem(
                                        modifier = Modifier.toggleable(value = adaptiveTouch, role = Role.Switch) { typing.adaptiveTouch = it },
                                        headlineContent = { Text(stringResource(R.string.adaptive_touch)) },
                                        supportingContent = { Text(stringResource(R.string.adaptive_touch_detail)) },
                                        trailingContent = { Switch(checked = adaptiveTouch, onCheckedChange = null) },
                                    )
                                    touchStatus?.let { (taps, active) ->
                                        Text(
                                            text = if (active) stringResource(R.string.adaptive_touch_active) else stringResource(
                                                R.string.adaptive_touch_learning, minOf(taps, AdaptiveTouchModel.ACTIVE_TAPS), AdaptiveTouchModel.ACTIVE_TAPS),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                                        )
                                    }
                                    if (adaptiveTouch || touchStored) {
                                        HorizontalDivider(Modifier.padding(start = 16.dp))
                                        ListItem(
                                            modifier = Modifier.clickable(role = Role.Button) { resettingTouch = true },
                                            headlineContent = { Text(stringResource(R.string.adaptive_touch_reset)) },
                                        )
                                    }
                                    HorizontalDivider(Modifier.padding(start = 16.dp))
                                    // Labs › Keyboard › Clipboard history: off deletes every kept text at once, as its line says.
                                    ListItem(
                                        modifier = Modifier.toggleable(value = clipboardHistory, role = Role.Switch) {
                                            typing.clipboardHistory = it
                                            if (it) ClipboardHistory.begin(context) else ClipboardHistory.deleteAll(context)
                                        },
                                        headlineContent = { Text(stringResource(R.string.clipboard_history)) },
                                        supportingContent = { Text(stringResource(R.string.clipboard_history_detail)) },
                                        trailingContent = { Switch(checked = clipboardHistory, onCheckedChange = null) },
                                    )
                                    HorizontalDivider(Modifier.padding(start = 16.dp))
                                    // Labs › Keyboard › Offer what I just copied: reads only what Clipboard history keeps.
                                    ListItem(
                                        modifier = Modifier.toggleable(value = offerCopied, role = Role.Switch) { typing.offerCopied = it },
                                        headlineContent = { Text(stringResource(R.string.offer_copied)) },
                                        supportingContent = { Text(stringResource(R.string.offer_copied_detail)) },
                                        trailingContent = { Switch(checked = offerCopied, onCheckedChange = null) },
                                    )
                                    HorizontalDivider(Modifier.padding(start = 16.dp))
                                    ListItem(
                                        modifier = Modifier.toggleable(value = passwordManager, role = Role.Switch) { typing.passwordManagerSuggestions = it },
                                        headlineContent = { Text(stringResource(R.string.password_manager_suggestions)) },
                                        supportingContent = { Text(stringResource(R.string.password_manager_suggestions_detail)) },
                                        trailingContent = { Switch(checked = passwordManager, onCheckedChange = null) },
                                    )
                                    HorizontalDivider(Modifier.padding(start = 16.dp))
                                    // Labs › Keyboard › Volume in the Hex menu: off, the Hex menu has no Volume row.
                                    ListItem(
                                        modifier = Modifier.toggleable(value = volumeInMenu, role = Role.Switch) { typing.volumeInMenu = it },
                                        headlineContent = { Text(stringResource(R.string.volume_in_menu)) },
                                        supportingContent = { Text(stringResource(R.string.volume_in_menu_detail)) },
                                        trailingContent = { Switch(checked = volumeInMenu, onCheckedChange = null) },
                                    )
                                    HorizontalDivider(Modifier.padding(start = 16.dp))
                                    KeyClickRows(typing, revision)
                                    HorizontalDivider(Modifier.padding(start = 16.dp))
                                    // Labs › Keyboard › Keypress vibration strength: off, typing taps are the phone's usual tap.
                                    KeyVibrationRows(typing, revision)
                                    HorizontalDivider(Modifier.padding(start = 16.dp))
                                    // Labs › Keyboard › Key colors: iPhone Hex's key themes, the keys only. Off, the keys are
                                    // Automatic's whatever Color says; the choice is kept for the next time it is on.
                                    ListItem(
                                        modifier = Modifier.toggleable(value = keyColors, role = Role.Switch) { typing.keyColors = it },
                                        headlineContent = { Text(stringResource(R.string.key_colors)) },
                                        trailingContent = { Switch(checked = keyColors, onCheckedChange = null) },
                                    )
                                    if (keyColors) {
                                        HorizontalDivider(Modifier.padding(start = 16.dp))
                                        ListItem(
                                            modifier = Modifier.clickable(role = Role.Button) { sheet = "keyColor" },
                                            headlineContent = { Text(stringResource(R.string.key_color)) },
                                            trailingContent = {
                                                Row(verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                    Text(stringResource(keyColor.label), style = MaterialTheme.typography.labelLarge,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                    Icon(painterResource(R.drawable.ic_chevron_right), null,
                                                        tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                            },
                                        )
                                    }
                                    HorizontalDivider(Modifier.padding(start = 16.dp))
                                    ListItem(
                                        modifier = Modifier.toggleable(value = testOnHome, role = Role.Switch) { typing.testKeyboardOnHome = it },
                                        headlineContent = { Text(stringResource(R.string.test_keyboard_on_home)) },
                                        supportingContent = { Text(stringResource(R.string.test_keyboard_on_home_detail)) },
                                        trailingContent = { Switch(checked = testOnHome, onCheckedChange = null) },
                                    )
                                }
                            }
                        }
                        Page.AppLanguage -> {
                            Text(stringResource(R.string.settings_app_language_detail),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Card(Modifier.fillMaxWidth()) {
                                LanguageOptions.forEachIndexed { i, option ->
                                    if (i != 0) HorizontalDivider(Modifier.padding(start = 16.dp))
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
                                                style = if (chosen) MaterialTheme.typography.bodyLargeEmphasized
                                                else MaterialTheme.typography.bodyLarge,
                                            )
                                        },
                                        trailingContent = { RadioButton(selected = chosen, onClick = null) },
                                    )
                                }
                            }
                        }
                        Page.Languages -> {
                            Text(stringResource(R.string.languages_intro),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Card(Modifier.fillMaxWidth()) {
                                ListItem(
                                    headlineContent = { Text(Spoken.English.label) },
                                    supportingContent = { Text(stringResource(R.string.languages_english_builtin)) },
                                )
                            }
                            Card(Modifier.fillMaxWidth()) {
                                val packs = remember { TypingPacks.all(context) }
                                packs.forEachIndexed { i, pack ->
                                    if (i != 0) HorizontalDivider(Modifier.padding(start = 16.dp))
                                    LanguagePackRow(pack)
                                }
                            }
                        }
                        Page.Policy, Page.Licences, Page.Licence -> {
                            val asset = when (page) { Page.Policy -> "privacy-policy.txt"; Page.Licences -> "licenses/credits.txt"; else -> "licenses/$licence" }
                            val text = remember(asset) {
                                runCatching { context.assets.open(asset).bufferedReader().use { it.readText() } }.getOrNull()
                            }
                            if (text == null) {
                                if (page == Page.Policy) {
                                    PrivacyStatement()
                                } else {
                                    Text(stringResource(R.string.document_unavailable),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            } else {
                                SelectionContainer { Column(verticalArrangement = Arrangement.spacedBy(14.dp)) { Document(text) } }
                            }
                            // The credits name these files; each opens here.
                            if (page == Page.Licences) Card(Modifier.fillMaxWidth()) {
                                licenceFiles(context).forEachIndexed { i, file ->
                                    if (i != 0) HorizontalDivider(Modifier.padding(start = 16.dp))
                                    ListItem(
                                        modifier = Modifier.clickable(role = Role.Button) {
                                            licence = file
                                            open(Page.Licence)
                                        },
                                        headlineContent = { Text(file) },
                                        trailingContent = {
                                            Icon(painterResource(R.drawable.ic_chevron_right), null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                        },
                                    )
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
            ),
            selected = themeMode,
            onSelect = {
                ThemePreferences.setThemeMode(context, it)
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
    }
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

@Composable
private fun LanguagePackRow(pack: PackInfo) {
    val context = LocalContext.current
    val state = TypingPackInstaller.state(context, pack.code)
    val name = Spoken.matching(pack.code)?.label ?: pack.name
    val size = Formatter.formatShortFileSize(context, pack.sizeBytes)
    ListItem(
        headlineContent = { Text(name) },
        supportingContent = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(size, style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                val status = when (state) {
                    PackInstallState.Installed -> stringResource(R.string.languages_installed)
                    is PackInstallState.Error -> stringResource(R.string.languages_download_failed)
                    is PackInstallState.Downloading -> {
                        val total = if (state.total > 0) state.total else pack.sizeBytes
                        val pct = ((state.bytes * 100) / total).toInt().coerceIn(0, 100)
                        stringResource(R.string.languages_downloading, pct)
                    }
                    PackInstallState.NotInstalled -> null
                }
                if (status != null) {
                    Text(status, style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (state is PackInstallState.Downloading) {
                    val total = if (state.total > 0) state.total else pack.sizeBytes
                    val fraction = (state.bytes.toFloat() / total).coerceIn(0f, 1f)
                    LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
                }
            }
        },
        trailingContent = {
            when (state) {
                PackInstallState.NotInstalled ->
                    TextButton(onClick = { TypingPackInstaller.install(context, pack) }) {
                        Text(stringResource(R.string.languages_download))
                    }
                is PackInstallState.Downloading ->
                    TextButton(onClick = { TypingPackInstaller.cancel(pack.code) }) {
                        Text(stringResource(R.string.languages_cancel))
                    }
                PackInstallState.Installed ->
                    TextButton(onClick = { TypingPackInstaller.delete(context, pack.code) }) {
                        Text(stringResource(R.string.languages_delete))
                    }
                is PackInstallState.Error ->
                    TextButton(onClick = { TypingPackInstaller.install(context, pack) }) {
                        Text(stringResource(R.string.languages_retry))
                    }
            }
        },
    )
}

private fun themeModeLabel(mode: ThemeMode): Int = when (mode) {
    ThemeMode.SYSTEM -> R.string.theme_system
    ThemeMode.LIGHT -> R.string.theme_light
    ThemeMode.DARK -> R.string.theme_dark
}

@Composable
private fun ThemePage(
    themeMode: ThemeMode,
    dynamicColor: Boolean,
    seedColor: Int,
    textScalePercent: Int,
    onThemeMode: () -> Unit,
    onDynamicColor: (Boolean) -> Unit,
    onSeedColor: (Color) -> Unit,
    onTextScale: (Int) -> Unit,
) {
    val dynamicAvailable = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val colorEnabled = !dynamicAvailable || !dynamicColor
    val supportingColor = MaterialTheme.colorScheme.onSurfaceVariant
    val disabledColor = MaterialTheme.colorScheme.outline
    val textSizeTitle = stringResource(R.string.theme_text_size_title)
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(
            text = stringResource(R.string.settings_theme),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 4.dp),
        )
        Card(Modifier.fillMaxWidth()) {
            ListItem(
                modifier = Modifier.clickable(role = Role.Button, onClick = onThemeMode),
                headlineContent = { Text(stringResource(R.string.theme_mode)) },
                supportingContent = { Text(stringResource(themeModeLabel(themeMode))) },
                trailingContent = {
                    Icon(painterResource(R.drawable.ic_chevron_right), null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant)
                },
            )
        }
        Card(Modifier.fillMaxWidth()) {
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
        Text(
            text = stringResource(R.string.theme_color_title),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 4.dp),
        )
        Card(Modifier.fillMaxWidth()) {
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
                LazyRow(
                    modifier = Modifier.fillMaxWidth().selectableGroup(),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(SeedColorOptions) { option ->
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
        Text(
            text = textSizeTitle,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 4.dp),
        )
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                        modifier = Modifier.weight(1f).semantics { contentDescription = textSizeTitle },
                    )
                    Text(
                        text = stringResource(R.string.theme_text_size_value, textScalePercent),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
                Text(
                    text = stringResource(R.string.theme_text_size_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = supportingColor,
                )
                Text(
                    text = stringResource(R.string.theme_text_size_sample),
                    style = MaterialTheme.typography.bodyLarge,
                )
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
            SeedSwatch(option.color, 36.dp)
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
    // A statement, not rows that look tappable.
    // The promise is never cut short: it wraps, with the lock beside its first line.
    Row(verticalAlignment = Alignment.Top) {
        Icon(painterResource(R.drawable.ic_lock), null, Modifier.padding(top = 3.dp).size(16.dp),
            tint = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.width(8.dp))
        Text(stringResource(R.string.settings_privacy_line),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface)
    }
    Text(stringResource(R.string.settings_privacy_detail),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant)
    // What each lab keeps, one row per lab under its own name: rows with no arrow, so they read as a
    // list, not as links. The policy, one tap below, keeps the long form.
    Text(stringResource(R.string.settings_privacy_labs),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant)
    Card(Modifier.fillMaxWidth()) {
        listOf(R.string.adaptive_touch to R.string.settings_privacy_lab_touch,
            R.string.fast_taps to R.string.settings_privacy_lab_fast_taps,
            R.string.clipboard_history to R.string.settings_privacy_lab_clipboard,
            R.string.imported_words to R.string.settings_privacy_lab_words,
            R.string.learn_words to R.string.settings_privacy_lab_learned).forEachIndexed { i, (name, keeps) ->
            if (i != 0) HorizontalDivider(Modifier.padding(start = 16.dp))
            ListItem(
                headlineContent = { Text(stringResource(name)) },
                supportingContent = { Text(stringResource(keeps)) },
            )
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
        placeholder = { Text(stringResource(R.string.settings_test_keyboard)) },
        maxLines = 4,
    )
}
