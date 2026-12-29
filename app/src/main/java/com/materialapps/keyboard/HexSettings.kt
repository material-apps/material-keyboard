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
import com.materialapps.keyboard.ui.*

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
        HexScaffold(title = title, onBack = onBack) {
            when (currentPage) {
                Page.Home -> {
                    val steps = if (setup.chosen) 0 else 1
                    val status = when {
                        steps > 0 -> pluralStringResource(R.plurals.home_finish_setup, steps, steps)
                        else -> stringResource(R.string.home_ready)
                    }
                    HexCards {
                        card {
                            HexRow(
                                title = status,
                                emphasized = steps == 0,
                                modifier = if (steps > 0) {
                                    Modifier.clickable(role = Role.Button) { setupPage(1) }
                                } else {
                                    Modifier
                                },
                                leading = {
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
                                trailing = if (steps > 0) {
                                    { HexChevron() }
                                } else {
                                    null
                                },
                            )
                        }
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
                    HexCards {
                        destinations.forEach { (dest, note) ->
                            card {
                                HexClickableRow(
                                    title = stringResource(dest.title),
                                    supporting = if (note != null) stringResource(note) else null,
                                    onClick = { open(dest) },
                                )
                            }
                        }
                    }
                    HexCards {
                        card {
                            HexClickableRow(
                                title = stringResource(R.string.home_keyboard_settings),
                                external = true,
                                onClick = systemSettings,
                            )
                        }
                        card {
                            HexClickableRow(
                                title = stringResource(R.string.home_run_setup),
                                onClick = { setupPage(1) },
                            )
                        }
                    }
                    if (testOnHome) {
                        HexPracticeCard(
                            title = stringResource(R.string.settings_test_keyboard),
                            supporting = stringResource(R.string.practice_supporting),
                            placeholder = stringResource(R.string.setup_try_hint),
                            value = practice,
                            onValueChange = { practice = it },
                        )
                    }
                }
                Page.Keyboard -> {
                    val layoutNote = if (selectedLayout == null) {
                        stringResource(R.string.settings_layout_follows, automatic.label)
                    } else {
                        null
                    }
                    val layoutValue = selectedLayout?.label ?: stringResource(R.string.settings_automatic)
                    HexSection(title = stringResource(R.string.settings_section_layout)) {
                        HexCards {
                            card {
                                HexClickableRow(
                                    title = stringResource(R.string.settings_keyboard_layout),
                                    supporting = layoutNote,
                                    value = layoutValue,
                                    onClick = { open(Page.KeyboardLanguages) },
                                )
                            }
                            card {
                                HexClickableRow(
                                    title = stringResource(R.string.settings_languages),
                                    supporting = stringResource(R.string.settings_languages_detail),
                                    onClick = { open(Page.Languages) },
                                )
                            }
                            card {
                                HexClickableRow(
                                    title = stringResource(R.string.settings_keyboard_height),
                                    value = stringResource(height.label),
                                    onClick = { sheet = "height" },
                                )
                            }
                            card {
                                HexSwitchRow(
                                    title = stringResource(R.string.number_row),
                                    supporting = stringResource(R.string.number_row_detail),
                                    checked = numberRow,
                                    onCheckedChange = { typing.numberRow = it },
                                )
                            }
                            card {
                                HexClickableRow(
                                    title = stringResource(R.string.settings_action_bar_mode),
                                    value = stringResource(actionBarModeLabel(actionBarMode)),
                                    onClick = { sheet = "actionBarMode" },
                                )
                            }
                            card {
                                HexSwitchRow(
                                    title = stringResource(R.string.settings_expand_left),
                                    supporting = stringResource(R.string.settings_expand_left_detail),
                                    checked = actionBarLeft,
                                    onCheckedChange = { typing.actionBarLeft = it },
                                )
                            }
                            card {
                                HexSwitchRow(
                                    title = stringResource(R.string.settings_one_handed),
                                    supporting = stringResource(R.string.settings_one_handed_detail),
                                    checked = oneHanded,
                                    onCheckedChange = { typing.oneHanded = it },
                                )
                            }
                            card {
                                HexClickableRow(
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
                    }
                    HexSection(title = stringResource(R.string.settings_section_typing)) {
                        HexCards {
                            card {
                                HexSwitchRow(
                                    title = stringResource(R.string.settings_auto_capitalisation),
                                    supporting = stringResource(R.string.settings_auto_capitalisation_detail),
                                    checked = autoCapitalize,
                                    onCheckedChange = { typing.autoCapitalize = it },
                                )
                            }
                            card {
                                HexSwitchRow(
                                    title = stringResource(R.string.settings_autocorrect),
                                    supporting = stringResource(R.string.settings_autocorrect_detail),
                                    checked = autocorrect,
                                    onCheckedChange = { typing.autocorrect = it },
                                )
                            }
                            // Shown under Autocorrect while it is on, as on iPhone (it was alone on an Experiments page, on by default).
                            if (autocorrect) {
                                card {
                                    HexSwitchRow(
                                        title = stringResource(R.string.settings_spatial),
                                        supporting = stringResource(R.string.settings_spatial_detail),
                                        checked = spatial,
                                        onCheckedChange = { typing.spatial = it },
                                    )
                                }
                            }
                            card {
                                HexSwitchRow(
                                    title = stringResource(R.string.settings_swipe),
                                    supporting = stringResource(R.string.settings_swipe_detail),
                                    checked = swipe,
                                    onCheckedChange = { typing.swipe = it },
                                )
                            }
                            card {
                                HexSwitchRow(
                                    title = stringResource(R.string.settings_suggestions),
                                    supporting = stringResource(R.string.settings_suggestions_detail),
                                    checked = suggestions,
                                    onCheckedChange = { typing.suggestions = it },
                                )
                            }
                            card {
                                HexSwitchRow(
                                    title = stringResource(R.string.settings_double_space_period),
                                    supporting = stringResource(R.string.settings_double_space_period_detail),
                                    checked = doubleSpacePeriod,
                                    onCheckedChange = { typing.doubleSpacePeriod = it },
                                )
                            }
                            card {
                                HexSwitchRow(
                                    title = stringResource(R.string.settings_swear_words),
                                    supporting = stringResource(R.string.settings_swear_words_detail),
                                    checked = swearWords,
                                    onCheckedChange = { typing.suggestSwearWords = it },
                                )
                            }
                            card {
                                HexClickableRow(
                                    title = stringResource(R.string.settings_personal_dictionary),
                                    supporting = stringResource(R.string.settings_personal_dictionary_detail),
                                    external = true,
                                    onClick = {
                                        try { context.startActivity(Intent(Settings.ACTION_USER_DICTIONARY_SETTINGS)) }
                                        catch (_: android.content.ActivityNotFoundException) {}
                                    },
                                )
                            }
                            card {
                                HexClickableRow(
                                    title = stringResource(R.string.settings_words),
                                    supporting = stringResource(R.string.settings_words_detail),
                                    onClick = { context.startActivity(Intent(context, WordsActivity::class.java)) },
                                )
                            }
                            card {
                                // Keyboard › Clipboard history: off deletes every kept text at once, as its line says.
                                HexSwitchRow(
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
                                card {
                                    // Keyboard › Clipboard history › Keep copied items for: how long unpinned copies stay.
                                    HexClickableRow(
                                        title = stringResource(R.string.settings_clipboard_retention),
                                        value = stringResource(clipboardRetention.label),
                                        onClick = { sheet = "clipboardRetention" },
                                    )
                                }
                            }
                        }
                    }
                    HexSection(title = stringResource(R.string.settings_section_keys)) {
                        HexCards {
                            card {
                                HexSwitchRow(
                                    title = stringResource(R.string.settings_popups),
                                    supporting = stringResource(R.string.settings_popups_detail),
                                    checked = popups,
                                    onCheckedChange = { typing.popups = it },
                                )
                            }
                            card {
                                HexSwitchRow(
                                    title = stringResource(R.string.settings_haptics),
                                    supporting = stringResource(R.string.settings_haptics_detail),
                                    checked = haptics,
                                    onCheckedChange = { typing.haptics = it },
                                )
                            }
                            card { KeyClickRows(typing, revision) }
                            card { KeyVibrationRows(typing, revision) }
                            card {
                                HexClickableRow(
                                    title = stringResource(R.string.hold_delay),
                                    supporting = stringResource(R.string.hold_delay_detail),
                                    value = stringResource(holdDelay.label),
                                    onClick = { sheet = "holdDelay" },
                                )
                            }
                            card {
                                HexSwitchRow(
                                    title = stringResource(R.string.keyboard_tools),
                                    supporting = stringResource(R.string.keyboard_tools_detail),
                                    checked = keyboardTools,
                                    onCheckedChange = { typing.keyboardTools = it },
                                )
                            }
                            card {
                                HexSwitchRow(
                                    title = stringResource(R.string.emoji_suggestions),
                                    supporting = stringResource(R.string.emoji_suggestions_detail),
                                    checked = emojiSuggestions,
                                    onCheckedChange = { typing.emojiSuggestions = it },
                                )
                            }
                            card {
                                HexSwitchRow(
                                    title = stringResource(R.string.emoji_search),
                                    supporting = stringResource(R.string.emoji_search_detail),
                                    checked = emojiSearch,
                                    onCheckedChange = { typing.emojiSearch = it },
                                )
                            }
                            card {
                                HexSwitchRow(
                                    title = stringResource(R.string.emoji_favourites),
                                    supporting = stringResource(R.string.emoji_favourites_detail),
                                    checked = emojiFavourites,
                                    onCheckedChange = { typing.emojiFavourites = it },
                                )
                            }
                        }
                    }
                    // With Labs › Keyboard › Test keyboard on Home, the field is on Home instead.
                    if (!testOnHome) {
                        HexPracticeCard(
                            title = stringResource(R.string.settings_test_keyboard),
                            supporting = stringResource(R.string.practice_supporting),
                            placeholder = stringResource(R.string.setup_try_hint),
                            value = practice,
                            onValueChange = { practice = it },
                        )
                    }
                }
                Page.KeyboardLanguages -> {
                    HexSection(title = stringResource(R.string.settings_active_language)) {
                        val options: List<Spoken?> = listOf<Spoken?>(null) + enabledAvailable
                        HexCards {
                            options.forEach { option ->
                                val chosen = selectedLayout == option
                                card {
                                    HexRadioRow(
                                        title = option?.label ?: stringResource(R.string.settings_automatic),
                                        selected = chosen,
                                        supporting = if (option == null) {
                                            stringResource(R.string.settings_layout_follows, automatic.label)
                                        } else {
                                            null
                                        },
                                        onClick = { if (!chosen) typing.selectLayout(option, availableLayouts) },
                                    )
                                }
                            }
                        }
                    }
                    HexSection(
                        title = stringResource(R.string.settings_enabled_languages),
                        supporting = stringResource(R.string.settings_enabled_languages_detail),
                    ) {
                        HexCards {
                            availableLayouts.forEach { language ->
                                val checked = language in enabledAvailable
                                val lastEnabled = checked && enabledAvailable.size <= 1
                                card {
                                    HexCheckboxRow(
                                        title = language.label,
                                        checked = checked,
                                        enabled = !lastEnabled,
                                        supporting = if (lastEnabled) {
                                            stringResource(R.string.settings_last_language_hint)
                                        } else {
                                            null
                                        },
                                        onCheckedChange = { on ->
                                            if (on) {
                                                typing.addEnabledLayout(language, availableLayouts)
                                            } else {
                                                typing.removeEnabledLayout(language, availableLayouts)
                                                if (typing.layout == language) typing.layout = null
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }
                    HexCards {
                        card {
                            HexClickableRow(
                                title = stringResource(R.string.settings_languages),
                                supporting = stringResource(R.string.settings_languages_detail),
                                onClick = { open(Page.Languages) },
                            )
                        }
                    }
                    HexPracticeCard(
                        title = stringResource(R.string.setup_try_title),
                        supporting = stringResource(R.string.practice_supporting),
                        placeholder = stringResource(R.string.setup_try_hint),
                        value = practice,
                        onValueChange = { practice = it },
                    )
                }
                Page.Languages -> {
                    HexIntro(stringResource(R.string.languages_intro))
                    val packs = remember { TypingPacks.all(context) }
                    HexCards {
                        card {
                            HexRow(
                                title = Spoken.English.label,
                                supporting = stringResource(R.string.languages_english_builtin),
                                leading = {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_check),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                },
                            )
                        }
                        packs.forEach { pack ->
                            card { LanguagePackRow(pack) }
                        }
                    }
                    HexPracticeCard(
                        title = stringResource(R.string.setup_try_title),
                        supporting = stringResource(R.string.practice_supporting),
                        placeholder = stringResource(R.string.setup_try_hint),
                        value = practice,
                        onValueChange = { practice = it },
                    )
                }
                Page.Theme -> ThemePage(
                    themeMode = themeMode,
                    dynamicColor = dynamicColor,
                    seedColor = seedColor,
                    textScalePercent = textScalePercent,
                    keyboardTheme = keyboardTheme,
                    keyColors = keyColors,
                    keyColor = keyColor,
                    practice = practice,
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
                    onPractice = { practice = it },
                )
                Page.Privacy -> {
                    PrivacyStatement()
                    HexCards {
                        card {
                            HexClickableRow(
                                title = stringResource(R.string.settings_privacy_policy),
                                onClick = { open(Page.Policy) },
                            )
                        }
                        card {
                            HexClickableRow(
                                title = stringResource(R.string.settings_licences),
                                onClick = { open(Page.Licences) },
                            )
                        }
                    }
                }
                Page.Labs -> {
                    HexSection(title = stringResource(R.string.labs_keyboard)) {
                        HexCards {
                            // Labs › Keyboard › Hardware keyboard: off, Android hides the input view with a
                            // physical keyboard attached and no key of it is read.
                            card {
                                HexSwitchRow(
                                    title = stringResource(R.string.hardware_keyboard),
                                    supporting = stringResource(R.string.hardware_keyboard_detail),
                                    checked = hardwareKeyboard,
                                    onCheckedChange = { typing.hardwareKeyboard = it },
                                )
                            }
                            card {
                                HexSwitchRow(
                                    title = stringResource(R.string.letter_symbols),
                                    supporting = stringResource(R.string.letter_symbols_detail),
                                    checked = letterSymbols,
                                    onCheckedChange = { typing.letterSymbols = it },
                                )
                            }
                            card {
                                HexSwitchRow(
                                    title = stringResource(R.string.local_currency),
                                    supporting = stringResource(R.string.local_currency_detail),
                                    checked = localCurrency,
                                    onCheckedChange = { typing.localCurrency = it },
                                )
                            }
                            card {
                                HexSwitchRow(
                                    title = stringResource(R.string.swiftkey_layout),
                                    supporting = stringResource(R.string.swiftkey_layout_detail),
                                    checked = swiftKeyLayout,
                                    onCheckedChange = { typing.swiftKeyLayout = it },
                                )
                            }
                            card {
                                HexSwitchRow(
                                    title = stringResource(R.string.compact_german),
                                    supporting = stringResource(R.string.compact_german_detail),
                                    checked = compactGerman,
                                    onCheckedChange = { typing.compactGerman = it },
                                )
                            }
                        }
                    }
                    HexSection(title = stringResource(R.string.settings_section_typing)) {
                        HexCards {
                            card {
                                HexSwitchRow(
                                    title = stringResource(R.string.smart_quotes),
                                    supporting = stringResource(R.string.smart_quotes_detail),
                                    checked = smartQuotes,
                                    onCheckedChange = { typing.smartQuotes = it },
                                )
                            }
                            card {
                                HexSwitchRow(
                                    title = stringResource(R.string.swipe_delete_letters),
                                    supporting = stringResource(R.string.swipe_delete_letters_detail),
                                    checked = swipeDeleteLetters,
                                    onCheckedChange = { typing.swipeDeleteLetters = it },
                                )
                            }
                            card { DeleteWordsRows(typing, revision) }
                            // Labs › Keyboard › Hold space: Change language is what a hold has always done, so it is the lab off.
                            card {
                                HexClickableRow(
                                    title = stringResource(R.string.hold_space),
                                    supporting = stringResource(R.string.hold_space_detail),
                                    value = stringResource(holdSpace.label),
                                    onClick = { sheet = "holdSpace" },
                                )
                            }
                            card { ImportedWordsRows(typing, revision) }
                            card {
                                HexSwitchRow(
                                    title = stringResource(R.string.marks_take_fix_space),
                                    supporting = stringResource(R.string.marks_take_fix_space_detail),
                                    checked = marksTakeFixSpace,
                                    onCheckedChange = { typing.marksTakeFixSpace = it },
                                )
                            }
                            card {
                                HexSwitchRow(
                                    title = stringResource(R.string.marks_keep_space),
                                    supporting = stringResource(R.string.marks_keep_space_detail),
                                    checked = marksKeepSpace,
                                    onCheckedChange = { typing.marksKeepSpace = it },
                                )
                            }
                            card {
                                HexSwitchRow(
                                    title = stringResource(R.string.closing_quote_takes_space),
                                    supporting = stringResource(R.string.closing_quote_takes_space_detail),
                                    checked = closingQuoteTakesSpace,
                                    onCheckedChange = { typing.closingQuoteTakesSpace = it },
                                )
                            }
                            card {
                                HexSwitchRow(
                                    title = stringResource(R.string.learn_words),
                                    supporting = stringResource(R.string.learn_words_detail),
                                    checked = learnWords,
                                    onCheckedChange = { typing.learnWords = it },
                                )
                            }
                            card {
                                // Labs › Keyboard › Looser fast taps: off, every tap is read with the same spread, nothing is tuned,
                                // and what it tuned is forgotten.
                                HexSwitchRow(
                                    title = stringResource(R.string.fast_taps),
                                    supporting = stringResource(R.string.fast_taps_detail),
                                    checked = fastTaps,
                                    onCheckedChange = {
                                        typing.fastTaps = it
                                        if (!it) typing.forgetFastTapsGain()
                                    },
                                )
                            }
                            card {
                                HexSwitchRow(
                                    title = stringResource(R.string.letter_spaces),
                                    supporting = stringResource(R.string.letter_spaces_detail),
                                    checked = letterSpaces,
                                    onCheckedChange = { typing.letterSpaces = it },
                                )
                            }
                            card {
                                HexSwitchRow(
                                    title = stringResource(R.string.shifted_words),
                                    supporting = stringResource(R.string.shifted_words_detail),
                                    checked = shiftedWords,
                                    onCheckedChange = { typing.shiftedWords = it },
                                )
                            }
                            card {
                                // Labs › Keyboard › Adaptive touch: off, the keys read the drawn centres and learn nothing;
                                // what was learned stays on the phone until Reset touch learning or Delete what Hex learned.
                                HexSwitchRow(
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
                            }
                            if (adaptiveTouch || touchStored) {
                                card {
                                    HexClickableRow(
                                        title = stringResource(R.string.adaptive_touch_reset),
                                        chevron = false,
                                        onClick = { resettingTouch = true },
                                    )
                                }
                            }
                        }
                    }
                    HexSection(title = stringResource(R.string.settings_section_keys)) {
                        HexCards {
                            card {
                                HexSwitchRow(
                                    title = stringResource(R.string.hold_click),
                                    supporting = stringResource(R.string.hold_click_detail),
                                    checked = holdClick,
                                    onCheckedChange = { typing.holdClick = it },
                                )
                            }
                            card {
                                HexSwitchRow(
                                    title = stringResource(R.string.slide_ticks),
                                    supporting = stringResource(R.string.slide_ticks_detail),
                                    checked = slideTicks,
                                    onCheckedChange = { typing.slideTicks = it },
                                )
                            }
                        }
                    }
                    HexSection(title = stringResource(R.string.labs_section_menu)) {
                        HexCards {
                            // Labs › Keyboard › Keyboard tools between words: needs Keyboard tools; off, the strip is as before.
                            card {
                                HexSwitchRow(
                                    title = stringResource(R.string.tools_between_words),
                                    supporting = stringResource(R.string.tools_between_words_detail),
                                    checked = toolsBetweenWords,
                                    onCheckedChange = { typing.toolsBetweenWords = it },
                                )
                            }
                            // Labs › Keyboard › Offer what I just copied: reads only what Clipboard history keeps.
                            card {
                                HexSwitchRow(
                                    title = stringResource(R.string.offer_copied),
                                    supporting = stringResource(R.string.offer_copied_detail),
                                    checked = offerCopied,
                                    onCheckedChange = { typing.offerCopied = it },
                                )
                            }
                            card {
                                HexSwitchRow(
                                    title = stringResource(R.string.password_manager_suggestions),
                                    supporting = stringResource(R.string.password_manager_suggestions_detail),
                                    checked = passwordManager,
                                    onCheckedChange = { typing.passwordManagerSuggestions = it },
                                )
                            }
                            // Labs › Keyboard › Volume in the Hex menu: off, the Hex menu has no Volume row.
                            card {
                                HexSwitchRow(
                                    title = stringResource(R.string.volume_in_menu),
                                    supporting = stringResource(R.string.volume_in_menu_detail),
                                    checked = volumeInMenu,
                                    onCheckedChange = { typing.volumeInMenu = it },
                                )
                            }
                            card {
                                HexSwitchRow(
                                    title = stringResource(R.string.test_keyboard_on_home),
                                    supporting = stringResource(R.string.test_keyboard_on_home_detail),
                                    checked = testOnHome,
                                    onCheckedChange = { typing.testKeyboardOnHome = it },
                                )
                            }
                        }
                    }
                }
                Page.AppLanguage -> {
                    HexIntro(stringResource(R.string.settings_app_language_detail))
                    HexCards {
                        LanguageOptions.forEach { option ->
                            val chosen = option.tag == appLanguageTag
                            card {
                                HexRadioRow(
                                    title = stringResource(option.nameRes),
                                    selected = chosen,
                                    onClick = {
                                        if (!chosen) {
                                            AppLocale.select(context, option.tag)
                                            // Android 13+ recreates the activity itself when LocaleManager changes.
                                            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                                                (context as? Activity)?.recreate()
                                            }
                                        }
                                    },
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
                            HexInfoCard {
                                Text(
                                    text = stringResource(R.string.document_unavailable),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    } else {
                        HexInfoCard {
                            HexDocument(text)
                        }
                    }
                    // The credits name these files; each opens here.
                    if (currentPage == Page.Licences) {
                        HexCards {
                            licenceFiles(context).forEach { file ->
                                card {
                                    HexClickableRow(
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
                }
                Page.About -> AboutPage(
                    onOpenPrivacyPolicy = { open(Page.Policy) },
                    onOpenLicences = { open(Page.Licences) },
                )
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
                ChoiceOption(KeyboardTheme.Light, stringResource(R.string.settings_keyboard_theme_light)),
                ChoiceOption(KeyboardTheme.Dark, stringResource(R.string.settings_keyboard_theme_dark)),
                ChoiceOption(KeyboardTheme.Black, stringResource(R.string.settings_keyboard_theme_black)),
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
    HexRow(
        title = name,
        supporting = detail,
        trailing = {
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
    KeyboardTheme.Light -> R.string.settings_keyboard_theme_light
    KeyboardTheme.Dark -> R.string.settings_keyboard_theme_dark
    KeyboardTheme.Black -> R.string.settings_keyboard_theme_black
}

@Composable
private fun ColumnScope.ThemePage(
    themeMode: ThemeMode,
    dynamicColor: Boolean,
    seedColor: Int,
    textScalePercent: Int,
    keyboardTheme: KeyboardTheme,
    keyColors: Boolean,
    keyColor: KeyColor,
    practice: String,
    onThemeMode: () -> Unit,
    onDynamicColor: (Boolean) -> Unit,
    onSeedColor: (Color) -> Unit,
    onKeyboardTheme: () -> Unit,
    onKeyColors: (Boolean) -> Unit,
    onKeyColor: () -> Unit,
    onTextScale: (Int) -> Unit,
    onPractice: (String) -> Unit,
) {
    val dynamicAvailable = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val colorEnabled = !dynamicAvailable || !dynamicColor
    val textSizeTitle = stringResource(R.string.theme_text_size_title)
    val textSizeValue = stringResource(R.string.theme_text_size_value, textScalePercent)
    HexSection(
        title = stringResource(R.string.theme_preview_title),
        supporting = stringResource(R.string.theme_preview_supporting),
    ) {
        HexCard {
            KeyboardThemePreview(Modifier.fillMaxWidth().padding(12.dp))
        }
    }
    HexSection(title = stringResource(R.string.theme_app_title)) {
        HexCards {
            card {
                HexClickableRow(
                    title = stringResource(R.string.theme_mode),
                    value = stringResource(themeModeLabel(themeMode)),
                    onClick = onThemeMode,
                )
            }
            card {
                HexSwitchRow(
                    title = stringResource(R.string.dynamic_color_title),
                    supporting = stringResource(
                        if (dynamicAvailable) R.string.dynamic_color_subtitle
                        else R.string.dynamic_color_unavailable,
                    ),
                    checked = dynamicAvailable && dynamicColor,
                    enabled = dynamicAvailable,
                    onCheckedChange = { if (dynamicAvailable) onDynamicColor(it) },
                )
            }
            card {
                Column(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 8.dp)) {
                    Text(
                        text = stringResource(R.string.theme_color_title),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                    Text(
                        text = stringResource(
                            if (colorEnabled) R.string.theme_color_subtitle
                            else R.string.theme_color_disabled,
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .padding(start = 16.dp, end = 16.dp, top = 2.dp)
                            .alpha(if (colorEnabled) 1f else 0.38f),
                    )
                    Spacer(Modifier.height(8.dp))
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
    }
    HexSection(
        title = stringResource(R.string.theme_keyboard_title),
        supporting = stringResource(R.string.theme_keyboard_supporting),
    ) {
        HexCards {
            card {
                HexClickableRow(
                    title = stringResource(R.string.settings_keyboard_theme),
                    value = stringResource(keyboardThemeLabel(keyboardTheme)),
                    onClick = onKeyboardTheme,
                )
            }
            card {
                HexSwitchRow(
                    title = stringResource(R.string.key_colors),
                    supporting = stringResource(R.string.key_colors_detail),
                    checked = keyColors,
                    onCheckedChange = onKeyColors,
                )
            }
            if (keyColors) {
                card {
                    HexClickableRow(
                        title = stringResource(R.string.key_color),
                        value = stringResource(keyColor.label),
                        onClick = onKeyColor,
                    )
                }
            }
        }
    }
    HexSection(
        title = textSizeTitle,
        supporting = stringResource(R.string.theme_text_size_subtitle),
    ) {
        HexCard {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                HexPreviewSurface {
                    Text(
                        text = stringResource(R.string.theme_text_size_sample),
                        style = MaterialTheme.typography.bodyLargeEmphasized,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                HexSlider(
                    name = textSizeTitle,
                    valueText = textSizeValue,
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
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.theme_text_size_value, ThemePreferences.MIN_TEXT_SCALE),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = stringResource(R.string.theme_text_size_value, ThemePreferences.MAX_TEXT_SCALE),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
    HexPracticeCard(
        title = stringResource(R.string.setup_try_title),
        supporting = stringResource(R.string.practice_supporting),
        placeholder = stringResource(R.string.setup_try_hint),
        value = practice,
        onValueChange = onPractice,
    )
}

@Composable
private fun SeedPreset(
    option: SeedColorOption,
    selected: Boolean,
    enabled: Boolean,
    onSelect: () -> Unit,
) {
    Column(
        modifier = Modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .alpha(if (enabled) 1f else 0.38f)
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
            color = MaterialTheme.colorScheme.onSurfaceVariant,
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
private fun ColumnScope.PrivacyStatement() {
    // A statement, not rows that look tappable.
    // The promise is never cut short: it wraps, with the lock beside its first line.
    HexInfoCard {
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
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.settings_privacy_detail),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    // What each lab keeps, one row per lab under its own name: rows with no arrow, so they read as a
    // list, not as links. The policy, one tap away, keeps the long form.
    HexSection(title = stringResource(R.string.settings_privacy_labs)) {
        HexCards {
            listOf(
                R.string.adaptive_touch to R.string.settings_privacy_lab_touch,
                R.string.fast_taps to R.string.settings_privacy_lab_fast_taps,
                R.string.clipboard_history to R.string.settings_privacy_lab_clipboard,
                R.string.imported_words to R.string.settings_privacy_lab_words,
                R.string.learn_words to R.string.settings_privacy_lab_learned,
            ).forEach { (name, keeps) ->
                card {
                    HexRow(
                        title = stringResource(name),
                        supporting = stringResource(keeps),
                    )
                }
            }
        }
    }
}
