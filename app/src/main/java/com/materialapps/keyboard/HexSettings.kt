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
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.materialapps.keyboard.typing.systemLocales
import com.materialapps.keyboard.words.ImportedWordsRows

private enum class Page(val title: Int) {
    Home(R.string.app_name), Keyboard(R.string.settings_keyboard), Languages(R.string.settings_languages),
    AppLanguage(R.string.settings_app_language),
    Privacy(R.string.settings_privacy), Labs(R.string.settings_labs),
    Layout(R.string.settings_keyboard_layout), Height(R.string.settings_keyboard_height),
    Policy(R.string.settings_privacy_policy), Licences(R.string.settings_licences), Licence(R.string.settings_licences),
    KeyColors(R.string.key_color),
    HoldDelays(R.string.hold_delay), Holds(R.string.hold_space),
    Theme(R.string.settings_theme);
    val parent get() = when (this) {
        KeyColors, HoldDelays, Holds -> Labs
        Layout, Height -> Keyboard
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
    var licence by rememberSaveable { mutableStateOf("") }
    var practice by remember { mutableStateOf("") }
    var showThemeSheet by rememberSaveable { mutableStateOf(false) }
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
    val automatic = remember(revision, packRevision, LocalConfiguration.current) {
        Spoken.automatic(systemLocales(context).map { it.language }) { TypingPacks.available(context, it) }
    }
    val selectedLayout = remember(revision, packRevision) {
        typing.layout?.takeIf { TypingPacks.available(context, it) }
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
        page = next
    }
    BackHandler(page != Page.Home) { open(page.parent) }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).safeDrawingPadding(),
        contentAlignment = Alignment.TopCenter) {
        key(page) {
            Column(Modifier.widthIn(max = 520.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp).padding(top = 12.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Column {
                    Row(Modifier.heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (page == Page.Home) Image(painterResource(R.drawable.ic_keyboard), null, Modifier.size(27.dp),
                            colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onSurface))
                        else Box(Modifier.size(44.dp).clickable(role = Role.Button) { open(page.parent) },
                            contentAlignment = Alignment.CenterStart) {
                            Image(painterResource(R.drawable.ic_back), stringResource(R.string.back), Modifier.size(24.dp),
                                colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onSurface))
                        }
                        if (page == Page.Home) Spacer(Modifier.width(10.dp))
                        Label(when {
                            page == Page.Licence -> licence
                            else -> stringResource(page.title)
                        }, size = 26, weight = FontWeight.SemiBold,
                            lines = 2, mod = Modifier.semantics { heading() })
                    }
                    if (page == Page.Home) {
                        val steps = if (setup.chosen) 0 else 1
                        val status = when {
                            steps > 0 -> pluralStringResource(R.plurals.home_finish_setup, steps, steps)
                            else -> stringResource(R.string.home_ready)
                        }
                        Row((if (steps > 0) Modifier.clickable(role = Role.Button) { setupPage(1) } else Modifier)
                            .heightIn(min = if (steps > 0) 44.dp else 26.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (steps == 0) Image(painterResource(R.drawable.ic_check), null, Modifier.size(16.dp),
                                colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onSurfaceVariant))
                            Spacer(Modifier.width(4.dp)); Label(status, muted = true, size = 14)
                            if (steps > 0) Label("  ›", muted = true)
                        }
                    }
                }
                when (page) {
                    Page.Home -> {
                        if (testOnHome) PracticeCard(practice) { practice = it }
                        Card {
                            val entries = listOf(Page.Keyboard to null, Page.Languages to R.string.settings_languages_detail,
                                Page.AppLanguage to languageNameRes(appLanguageTag), Page.Theme to null,
                                Page.Privacy to null, Page.Labs to null)
                            entries.forEachIndexed { i, (dest, note) ->
                                if (i != 0) Rule()
                                Entry(stringResource(dest.title), note?.let { stringResource(it) }, action = { open(dest) })
                            }
                        }
                        Card {
                            Entry(stringResource(R.string.home_keyboard_settings), value = "↗", action = systemSettings)
                            Rule(); Entry(stringResource(R.string.home_run_setup), action = { setupPage(1) })
                        }
                    }
                    Page.Keyboard -> {
                        Card {
                            Entry(stringResource(R.string.settings_keyboard_layout),
                                if (selectedLayout == null) stringResource(R.string.settings_layout_follows, automatic.label) else null,
                                selectedLayout?.label ?: stringResource(R.string.settings_automatic), { open(Page.Layout) })
                            Rule(); Entry(stringResource(R.string.settings_keyboard_height), value = stringResource(height.label), action = { open(Page.Height) })
                            Rule(); Toggle(stringResource(R.string.settings_auto_capitalisation), stringResource(R.string.settings_auto_capitalisation_detail),
                                autoCapitalize) { typing.autoCapitalize = it }
                            Rule(); Toggle(stringResource(R.string.settings_autocorrect), stringResource(R.string.settings_autocorrect_detail), autocorrect) { typing.autocorrect = it }
                            // Shown under Autocorrect while it is on, as on iPhone (it was alone on an Experiments page, on by default).
                            if (autocorrect) { Rule(); Toggle(stringResource(R.string.settings_spatial), stringResource(R.string.settings_spatial_detail), spatial) { typing.spatial = it } }
                            Rule(); Toggle(stringResource(R.string.number_row), stringResource(R.string.number_row_detail), numberRow) { typing.numberRow = it }
                            Rule(); Toggle(stringResource(R.string.settings_expand_left), stringResource(R.string.settings_expand_left_detail), actionBarLeft) { typing.actionBarLeft = it }
                            Rule(); Toggle(stringResource(R.string.settings_one_handed), stringResource(R.string.settings_one_handed_detail), oneHanded) { typing.oneHanded = it }
                            Rule(); Toggle(stringResource(R.string.settings_one_handed_left), stringResource(R.string.settings_one_handed_left_detail), oneHandedLeft) { typing.oneHandedLeft = it }
                            Rule(); Toggle(stringResource(R.string.settings_swipe), stringResource(R.string.settings_swipe_detail), swipe) { typing.swipe = it }
                            Rule(); Toggle(stringResource(R.string.settings_swear_words), stringResource(R.string.settings_swear_words_detail), swearWords) { typing.suggestSwearWords = it }
                            // The words the keyboard keeps and suggests are Android's own personal dictionary.
                            Rule(); Entry(stringResource(R.string.settings_personal_dictionary), stringResource(R.string.settings_personal_dictionary_detail), "↗",
                                { try { context.startActivity(Intent(Settings.ACTION_USER_DICTIONARY_SETTINGS)) } catch (_: android.content.ActivityNotFoundException) {} })
                            Rule(); Toggle(stringResource(R.string.settings_popups), stringResource(R.string.settings_popups_detail), popups) { typing.popups = it }
                            Rule(); Toggle(stringResource(R.string.settings_haptics), stringResource(R.string.settings_haptics_detail), haptics) { typing.haptics = it }
                        }
                        // With Labs › Keyboard › Test keyboard on Home, the field is on Home instead.
                        if (!testOnHome) PracticeCard(practice) { practice = it }
                    }
                    Page.Theme -> ThemePage(
                        themeMode = themeMode,
                        dynamicColor = dynamicColor,
                        seedColor = seedColor,
                        textScalePercent = textScalePercent,
                        onThemeMode = { showThemeSheet = true },
                        onDynamicColor = { ThemePreferences.setDynamicColor(context, it) },
                        onSeedColor = {
                            ThemePreferences.setSeedColor(context, it.toArgb())
                            ThemePreferences.setDynamicColor(context, false)
                        },
                        onTextScale = { ThemePreferences.setTextScalePercent(context, it) },
                    )
                    Page.Privacy -> {
                        // A statement, not rows that look tappable.
                        // The promise is never cut short: it wraps, with the lock beside its first line.
                        Row(verticalAlignment = Alignment.Top) {
                            Image(painterResource(R.drawable.ic_lock), null, Modifier.padding(top = 3.dp).size(15.dp), colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onSurface))
                            Spacer(Modifier.width(8.dp)); Label(stringResource(R.string.settings_privacy_line), weight = FontWeight.Medium, lines = Int.MAX_VALUE)
                        }
                        Label(stringResource(R.string.settings_privacy_detail), muted = true, size = 14, lines = Int.MAX_VALUE)
                        // What each lab keeps, one row per lab under its own name: rows with no arrow, so they read as a
                        // list, not as links. The policy, one tap below, keeps the long form.
                        Label(stringResource(R.string.settings_privacy_labs), muted = true, size = 14, lines = Int.MAX_VALUE)
                        Card {
                            listOf(R.string.adaptive_touch to R.string.settings_privacy_lab_touch,
                                R.string.fast_taps to R.string.settings_privacy_lab_fast_taps,
                                R.string.clipboard_history to R.string.settings_privacy_lab_clipboard,
                                R.string.imported_words to R.string.settings_privacy_lab_words,
                                R.string.learn_words to R.string.settings_privacy_lab_learned).forEachIndexed { i, (name, keeps) ->
                                if (i != 0) Rule()
                                Entry(stringResource(name), stringResource(keeps), titleLines = Int.MAX_VALUE, noteLines = Int.MAX_VALUE)
                            }
                        }
                        Card {
                            Entry(stringResource(R.string.settings_privacy_policy), action = { open(Page.Policy) })
                            Rule(); Entry(stringResource(R.string.settings_licences), action = { open(Page.Licences) })
                        }
                    }
                    Page.Labs -> {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Label(stringResource(R.string.labs_keyboard), muted = true, size = 14,
                                mod = Modifier.padding(start = 16.dp))
                            Card {
                                // Labs › Keyboard › Hardware keyboard: off, Android hides the input view with a
                                // physical keyboard attached and no key of it is read.
                                Toggle(stringResource(R.string.hardware_keyboard), stringResource(R.string.hardware_keyboard_detail),
                                    hardwareKeyboard, noteLines = Int.MAX_VALUE) { typing.hardwareKeyboard = it }
                                Rule()
                                Toggle(stringResource(R.string.letter_symbols), stringResource(R.string.letter_symbols_detail),
                                    letterSymbols) { typing.letterSymbols = it }
                                Rule()
                                Toggle(stringResource(R.string.local_currency), stringResource(R.string.local_currency_detail),
                                    localCurrency) { typing.localCurrency = it }
                                Rule()
                                Toggle(stringResource(R.string.emoji_suggestions), stringResource(R.string.emoji_suggestions_detail),
                                    emojiSuggestions) { typing.emojiSuggestions = it }
                                Rule()
                                // Labs › Keyboard › Emoji search: off, the emoji panel has no search bar.
                                Toggle(stringResource(R.string.emoji_search), stringResource(R.string.emoji_search_detail),
                                    emojiSearch) { typing.emojiSearch = it }
                                Rule()
                                // Labs › Keyboard › Emoji favourites: off, the panel is the picker's alone and no pins are read.
                                Toggle(stringResource(R.string.emoji_favourites), stringResource(R.string.emoji_favourites_detail),
                                    emojiFavourites, noteLines = Int.MAX_VALUE) { typing.emojiFavourites = it }
                                Rule()
                                Toggle(stringResource(R.string.keyboard_tools), stringResource(R.string.keyboard_tools_detail),
                                    keyboardTools) { typing.keyboardTools = it }
                                Rule()
                                // Labs › Keyboard › Keyboard tools between words: needs Keyboard tools; off, the strip is as before.
                                Toggle(stringResource(R.string.tools_between_words), stringResource(R.string.tools_between_words_detail),
                                    toolsBetweenWords, noteLines = Int.MAX_VALUE) { typing.toolsBetweenWords = it }
                                Rule()
                                Toggle(stringResource(R.string.smart_quotes), stringResource(R.string.smart_quotes_detail),
                                    smartQuotes) { typing.smartQuotes = it }
                                Rule()
                                Toggle(stringResource(R.string.swipe_delete_letters), stringResource(R.string.swipe_delete_letters_detail),
                                    swipeDeleteLetters) { typing.swipeDeleteLetters = it }
                                Rule()
                                DeleteWordsRows(typing, revision)
                                Rule()
                                // Labs › Keyboard › Hold delay: Default is today's timing, so it is the lab off.
                                Entry(stringResource(R.string.hold_delay), stringResource(R.string.hold_delay_detail),
                                    value = stringResource(holdDelay.label), action = { open(Page.HoldDelays) })
                                Rule()
                                // Labs › Keyboard › Hold space: Change language is what a hold has always done, so it is the lab off.
                                Entry(stringResource(R.string.hold_space), stringResource(R.string.hold_space_detail),
                                    value = stringResource(holdSpace.label), action = { open(Page.Holds) })
                                Rule()
                                ImportedWordsRows(typing, revision)
                                Rule()
                                Toggle(stringResource(R.string.marks_take_fix_space), stringResource(R.string.marks_take_fix_space_detail),
                                    marksTakeFixSpace) { typing.marksTakeFixSpace = it }
                                Rule()
                                Toggle(stringResource(R.string.marks_keep_space), stringResource(R.string.marks_keep_space_detail),
                                    marksKeepSpace) { typing.marksKeepSpace = it }
                                Rule()
                                Toggle(stringResource(R.string.hold_click), stringResource(R.string.hold_click_detail),
                                    holdClick) { typing.holdClick = it }
                                Rule()
                                Toggle(stringResource(R.string.slide_ticks), stringResource(R.string.slide_ticks_detail),
                                    slideTicks) { typing.slideTicks = it }
                                Rule()
                                Toggle(stringResource(R.string.closing_quote_takes_space), stringResource(R.string.closing_quote_takes_space_detail),
                                    closingQuoteTakesSpace) { typing.closingQuoteTakesSpace = it }
                                Rule()
                                Toggle(stringResource(R.string.swiftkey_layout), stringResource(R.string.swiftkey_layout_detail),
                                    swiftKeyLayout) { typing.swiftKeyLayout = it }
                                Rule()
                                Toggle(stringResource(R.string.compact_german), stringResource(R.string.compact_german_detail),
                                    compactGerman) { typing.compactGerman = it }
                                Rule()
                                Toggle(stringResource(R.string.hungarian_qwerty), stringResource(R.string.hungarian_qwerty_detail),
                                    hungarianQwerty) { typing.hungarianQwerty = it }
                                Rule()
                                Toggle(stringResource(R.string.learn_words), stringResource(R.string.learn_words_detail),
                                    learnWords) { typing.learnWords = it }
                                Rule()
                                // Labs › Keyboard › Looser fast taps: off, every tap is read with the same spread, nothing is tuned,
                                // and what it tuned is forgotten.
                                Toggle(stringResource(R.string.fast_taps), stringResource(R.string.fast_taps_detail),
                                    fastTaps, noteLines = Int.MAX_VALUE) { typing.fastTaps = it; if (!it) typing.forgetFastTapsGain() }
                                Rule()
                                Toggle(stringResource(R.string.letter_spaces), stringResource(R.string.letter_spaces_detail),
                                    letterSpaces) { typing.letterSpaces = it }
                                Rule()
                                Toggle(stringResource(R.string.shifted_words), stringResource(R.string.shifted_words_detail),
                                    shiftedWords) { typing.shiftedWords = it }
                                Rule()
                                // Labs › Keyboard › Adaptive touch: off, the keys read the drawn centres and learn nothing;
                                // what was learned stays on the phone until Reset touch learning or Delete what Hex learned.
                                Toggle(stringResource(R.string.adaptive_touch), stringResource(R.string.adaptive_touch_detail),
                                    adaptiveTouch, noteLines = Int.MAX_VALUE) { typing.adaptiveTouch = it }
                                touchStatus?.let { (taps, active) ->
                                    Label(if (active) stringResource(R.string.adaptive_touch_active) else stringResource(
                                        R.string.adaptive_touch_learning, minOf(taps, AdaptiveTouchModel.ACTIVE_TAPS), AdaptiveTouchModel.ACTIVE_TAPS),
                                        muted = true, size = 13, mod = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp))
                                }
                                if (adaptiveTouch || touchStored) {
                                    Rule()
                                    if (resettingTouch) {
                                        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = 16.dp, end = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically) {
                                            Label(stringResource(R.string.adaptive_touch_reset_confirm), size = 14, lines = 2,
                                                mod = Modifier.weight(1f))
                                            Action(stringResource(R.string.learn_fixes_cancel)) { resettingTouch = false }
                                            Action(stringResource(R.string.adaptive_touch_reset_action)) {
                                                AdaptiveTouchStore.clear(context); resettingTouch = false
                                            }
                                        }
                                    } else {
                                        Entry(stringResource(R.string.adaptive_touch_reset), action = { resettingTouch = true })
                                    }
                                }
                                Rule()
                                // Labs › Keyboard › Clipboard history: off deletes every kept text at once, as its line says.
                                Toggle(stringResource(R.string.clipboard_history), stringResource(R.string.clipboard_history_detail),
                                    clipboardHistory, noteLines = Int.MAX_VALUE) {
                                    typing.clipboardHistory = it
                                    if (it) ClipboardHistory.begin(context) else ClipboardHistory.deleteAll(context)
                                }
                                Rule()
                                // Labs › Keyboard › Offer what I just copied: reads only what Clipboard history keeps.
                                Toggle(stringResource(R.string.offer_copied), stringResource(R.string.offer_copied_detail),
                                    offerCopied, noteLines = Int.MAX_VALUE) { typing.offerCopied = it }
                                Rule()
                                Toggle(stringResource(R.string.password_manager_suggestions),
                                    stringResource(R.string.password_manager_suggestions_detail),
                                    passwordManager) { typing.passwordManagerSuggestions = it }
                                Rule()
                                // Labs › Keyboard › Volume in the Hex menu: off, the Hex menu has no Volume row.
                                Toggle(stringResource(R.string.volume_in_menu), stringResource(R.string.volume_in_menu_detail),
                                    volumeInMenu) { typing.volumeInMenu = it }
                                Rule()
                                KeyClickRows(typing, revision)
                                Rule()
                                // Labs › Keyboard › Keypress vibration strength: off, typing taps are the phone's usual tap.
                                KeyVibrationRows(typing, revision)
                                Rule()
                                // Labs › Keyboard › Key colors: iPhone Hex's key themes, the keys only. Off, the keys are
                                // Automatic's whatever Color says; the choice is kept for the next time it is on.
                                Toggle(stringResource(R.string.key_colors), null, keyColors) { typing.keyColors = it }
                                if (keyColors) {
                                    Rule()
                                    Entry(stringResource(R.string.key_color), value = stringResource(keyColor.label),
                                        action = { open(Page.KeyColors) })
                                }
                                Rule()
                                Toggle(stringResource(R.string.test_keyboard_on_home), stringResource(R.string.test_keyboard_on_home_detail),
                                    testOnHome) { typing.testKeyboardOnHome = it }
                            }
                        }
                    }
                    Page.AppLanguage -> {
                        Label(stringResource(R.string.settings_app_language_detail), muted = true, size = 14, lines = Int.MAX_VALUE)
                        Card {
                            LanguageOptions.forEachIndexed { i, option ->
                                if (i != 0) Rule()
                                val chosen = option.tag == appLanguageTag
                                Entry(stringResource(option.nameRes), value = if (chosen) "✓" else "", action = {
                                    if (!chosen) {
                                        AppLocale.select(context, option.tag)
                                        // Android 13+ recreates the activity itself when LocaleManager changes.
                                        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                                            (context as? Activity)?.recreate()
                                        }
                                    }
                                })
                            }
                        }
                    }
                    Page.Languages -> {
                        Label(stringResource(R.string.languages_intro), muted = true, size = 14, lines = Int.MAX_VALUE)
                        Card {
                            Entry(Spoken.English.label, stringResource(R.string.languages_english_builtin))
                        }
                        Card {
                            val packs = remember { TypingPacks.all(context) }
                            packs.forEachIndexed { i, pack ->
                                if (i != 0) Rule()
                                LanguagePackRow(pack)
                            }
                        }
                    }
                    // Gboard's list of heights, Normal in the middle; the keyboard changes the next time it opens.
                    Page.Height -> Card {
                        KeyboardHeight.entries.forEachIndexed { i, it ->
                            if (i != 0) Rule()
                            Entry(stringResource(it.label), value = if (it == height) "✓" else "", action = { typing.height = it; open(Page.Keyboard) })
                        }
                    }
                    Page.KeyColors -> Card {
                        KeyColor.entries.forEachIndexed { i, it ->
                            if (i != 0) Rule()
                            Entry(stringResource(it.label), value = if (it == keyColor) "✓" else "", action = { typing.keyColor = it; open(Page.Labs) })
                        }
                    }
                    Page.HoldDelays -> Card {
                        HoldDelay.entries.forEachIndexed { i, it ->
                            if (i != 0) Rule()
                            Entry(stringResource(it.label), stringResource(R.string.hold_delay_millis, it.millis),
                                value = if (it == holdDelay) "✓" else "", action = { typing.holdDelay = it; open(Page.Labs) })
                        }
                    }
                    Page.Holds -> Card {
                        HoldSpace.entries.forEachIndexed { i, it ->
                            if (i != 0) Rule()
                            Entry(stringResource(it.label), stringResource(it.detail),
                                value = if (it == holdSpace) "✓" else "", action = { typing.holdSpace = it; open(Page.Labs) })
                        }
                    }
                    Page.Layout -> Card {
                        val choices: List<Triple<String?, Boolean, () -> Unit>> =
                            (listOf(null) + Spoken.available().filter { TypingPacks.available(context, it) })
                                .map { Triple(it?.label, it == selectedLayout, { typing.layout = it }) }
                        choices.forEachIndexed { i, (label, chosen, pick) ->
                            if (i != 0) Rule()
                            Entry(label ?: stringResource(R.string.settings_automatic),
                                if (label != null) null else stringResource(R.string.settings_layout_automatic_detail),
                                if (chosen) "✓" else "", { pick(); open(page.parent) })
                        }
                    }
                    Page.Policy, Page.Licences, Page.Licence -> {
                        val asset = when (page) { Page.Policy -> "privacy-policy.txt"; Page.Licences -> "licenses/credits.txt"; else -> "licenses/$licence" }
                        val text = remember(asset) { context.assets.open(asset).bufferedReader().use { it.readText() } }
                        SelectionContainer { Column(verticalArrangement = Arrangement.spacedBy(14.dp)) { Document(text) } }
                        // The credits name these files; each opens here.
                        if (page == Page.Licences) Card {
                            licenceFiles(context).forEachIndexed { i, file ->
                                if (i != 0) Rule()
                                Entry(file, action = { licence = file; open(Page.Licence) })
                            }
                        }
                    }
                }
            }
        }
    }

    if (showThemeSheet) {
        ModalBottomSheet(
            onDismissRequest = { showThemeSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            shape = MaterialTheme.shapes.sheetTop,
            dragHandle = null,
        ) {
            Column(Modifier.fillMaxWidth().padding(bottom = 24.dp).selectableGroup()) {
                Text(
                    text = stringResource(R.string.theme_mode),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 12.dp),
                )
                listOf(ThemeMode.SYSTEM, ThemeMode.LIGHT, ThemeMode.DARK).forEach { mode ->
                    ListItem(
                        modifier = Modifier.selectable(
                            selected = themeMode == mode,
                            role = Role.RadioButton,
                        ) {
                            ThemePreferences.setThemeMode(context, mode)
                            showThemeSheet = false
                        },
                        headlineContent = { Text(stringResource(themeModeLabel(mode))) },
                        trailingContent = { RadioButton(selected = themeMode == mode, onClick = null) },
                    )
                }
            }
        }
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
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f)) {
                Label(name, weight = FontWeight.Medium)
                Label(size, size = 13, muted = true)
                when (state) {
                    PackInstallState.Installed -> Label(stringResource(R.string.languages_installed), size = 13, muted = true)
                    is PackInstallState.Error -> Label(stringResource(R.string.languages_download_failed), size = 13, muted = true)
                    is PackInstallState.Downloading -> {
                        val total = if (state.total > 0) state.total else pack.sizeBytes
                        val pct = ((state.bytes * 100) / total).toInt().coerceIn(0, 100)
                        Label(stringResource(R.string.languages_downloading, pct), size = 13, muted = true)
                    }
                    PackInstallState.NotInstalled -> Unit
                }
            }
            when (state) {
                PackInstallState.NotInstalled ->
                    Action(stringResource(R.string.languages_download)) { TypingPackInstaller.install(context, pack) }
                is PackInstallState.Downloading ->
                    Action(stringResource(R.string.languages_cancel)) { TypingPackInstaller.cancel(pack.code) }
                PackInstallState.Installed ->
                    Action(stringResource(R.string.languages_delete)) { TypingPackInstaller.delete(context, pack.code) }
                is PackInstallState.Error ->
                    Action(stringResource(R.string.languages_retry)) { TypingPackInstaller.install(context, pack) }
            }
        }
        if (state is PackInstallState.Downloading) {
            val total = if (state.total > 0) state.total else pack.sizeBytes
            val fraction = (state.bytes.toFloat() / total).coerceIn(0f, 1f)
            LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(6.dp))
        }
    }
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
            style = MaterialTheme.typography.titleMedium,
        )
        Card {
            ListItem(
                modifier = Modifier.clickable(role = Role.Button, onClick = onThemeMode),
                headlineContent = { Text(stringResource(R.string.theme_mode)) },
                supportingContent = { Text(stringResource(themeModeLabel(themeMode))) },
                trailingContent = {
                    Icon(painterResource(R.drawable.ic_chevron_right), null)
                },
            )
        }
        Card {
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
            style = MaterialTheme.typography.titleMedium,
        )
        Card {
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
            style = MaterialTheme.typography.titleMedium,
        )
        Card {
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

@Composable internal fun Label(text: String, size: Int = 16, weight: FontWeight = FontWeight.Normal,
                              muted: Boolean = false, inverted: Boolean = false, lines: Int = 1, mod: Modifier = Modifier) {
    val color = when {
        inverted -> MaterialTheme.colorScheme.onPrimary
        muted -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> MaterialTheme.colorScheme.onSurface
    }
    BasicText(text, mod, style = TextStyle(fontFamily = inter, fontWeight = weight, fontSize = size.sp,
        lineHeight = (size + 5).sp, color = color), maxLines = lines, overflow = TextOverflow.Ellipsis)
}
/** Plain text as paragraphs: hard-wrapped lines joined so they wrap to the screen, and a short first line
 * with no closing punctuation (the policy's section names) set as a heading. */
@Composable private fun Document(text: String) {
    for (block in text.trim().split(Regex("\\n\\s*\\n"))) {
        val lines = block.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.isEmpty()) continue
        val titled = lines.size > 1 && lines[0].length <= 40 && lines[0].last() !in ".,:;!?)"
        if (titled) Column { Label(lines[0], size = 15, weight = FontWeight.SemiBold); Label(reflow(lines.drop(1)), size = 14, lines = Int.MAX_VALUE) }
        else Label(reflow(lines), size = 14, lines = Int.MAX_VALUE)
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
@Composable internal fun Action(text: String, onClick: () -> Unit) {
    Box(Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center) { Label(text, weight = FontWeight.Medium, size = 15) }
}
@Composable internal fun Card(mod: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    androidx.compose.material3.Card(modifier = mod.fillMaxWidth(), content = content)
}
@Composable internal fun Rule() {
    HorizontalDivider(Modifier.padding(start = 16.dp))
}
@Composable private fun RowScope.RowTitle(title: String, note: String?, noteLines: Int = 2, titleLines: Int = 1) {
    Column(Modifier.weight(1f)) {
        Label(title, weight = FontWeight.Medium, lines = titleLines)
        if (note != null) Label(note, size = 13, muted = true, lines = noteLines)
    }
}
@Composable internal fun Entry(title: String, note: String? = null, value: String = "›", action: (() -> Unit)? = null,
                               titleLines: Int = 1, noteLines: Int = 2) {
    val click = if (action != null) Modifier.clickable(role = Role.Button, onClick = action) else Modifier
    Row(Modifier.fillMaxWidth().then(click).heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        RowTitle(title, note, noteLines, titleLines)
        if (action != null && value.isNotEmpty()) Label(value, muted = true, size = if (value == "›") 22 else 15)
    }
}
@Composable internal fun Toggle(title: String, note: String?, on: Boolean, enabled: Boolean = true, noteLines: Int = 2,
                                change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().toggleable(on, enabled = enabled, role = Role.Switch, onValueChange = change)
        .heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        RowTitle(title, note, noteLines)
        Switch(checked = on, onCheckedChange = null, enabled = enabled)
    }
}

/** The Test keyboard… field: Keyboard's practice field, or Home's with Labs › Keyboard › Test keyboard on Home. */
@Composable
private fun PracticeCard(practice: String, mod: Modifier = Modifier, change: (String) -> Unit) {
    Card(mod) {
        BasicTextField(value = practice, onValueChange = change, maxLines = 4,
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            textStyle = MaterialTheme.typography.bodyLarge.copy(
                fontFamily = inter,
                fontFeatureSettings = "tnum",
                color = MaterialTheme.colorScheme.onSurface,
            ),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary), decorationBox = { field ->
                Box { if (practice.isEmpty()) Label(stringResource(R.string.settings_test_keyboard), muted = true); field() }
            })
    }
}
