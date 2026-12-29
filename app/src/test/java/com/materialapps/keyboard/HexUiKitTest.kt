package com.materialapps.keyboard

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Shared Compose kit (Slices 2A and 2B): HexUi owns the scaffold, segmented cards, rows, choice
 * sheet, document and preview components; Setup, Settings, About, Words review and the row files
 * use the kit, with no in-card dividers or raw ListItem chrome left in those surfaces. */
class HexUiKitTest {
    private val kit = File("src/main/java/com/materialapps/keyboard/ui/HexUi.kt").readText()
    private val settings = File("src/main/java/com/materialapps/keyboard/HexSettings.kt").readText()
    private val main = File("src/main/java/com/materialapps/keyboard/MainActivity.kt").readText()
    private val about = File("src/main/java/com/materialapps/keyboard/AboutPage.kt").readText()
    private val words = File("src/main/java/com/materialapps/keyboard/words/WordsSheet.kt").readText()
    private val keyClick = File("src/main/java/com/materialapps/keyboard/KeyClickRows.kt").readText()
    private val keyVibration = File("src/main/java/com/materialapps/keyboard/KeyVibrationRows.kt").readText()
    private val deleteWords = File("src/main/java/com/materialapps/keyboard/DeleteWordsRows.kt").readText()
    private val importedWords = File("src/main/java/com/materialapps/keyboard/words/ImportedWordsRows.kt").readText()

    /** A call to [name] that is not part of a longer (kit) name such as HexScaffold or HexSlider. */
    private fun mentionsCall(source: String, name: String) =
        Regex("(?<![A-Za-z])" + Regex.escape(name) + "\\(").containsMatchIn(source)

    @Test fun sharedKitExposesTheComponentSet() {
        for (name in listOf(
            "internal fun cardPosition",
            "internal enum class CardPosition",
            "internal fun HexCard(",
            "internal fun HexCards(",
            "internal class HexCardsScope",
            "internal fun HexInfoCard(",
            "internal fun HexPreviewSurface(",
            "internal fun HexPracticeCard(",
            "internal fun HexSection(",
            "internal fun HexIntro(",
            "internal fun HexRow(",
            "internal fun HexClickableRow(",
            "internal fun HexSwitchRow(",
            "internal fun HexRadioRow(",
            "internal fun HexCheckboxRow(",
            "internal fun HexSlider(",
            "internal fun HexTopBar(",
            "internal fun HexScaffold(",
            "internal data class ChoiceOption",
            "internal fun <T> ChoiceSheet(",
            "internal fun HexDocument(",
        )) {
            assertTrue("HexUi.kt should define $name", kit.contains(name))
        }
        assertTrue(kit.contains("widthIn(max = ContentMaxWidth)"))
        assertTrue(kit.contains("padding(horizontal = 16.dp, vertical = 12.dp)"))
        assertTrue(kit.contains("Arrangement.spacedBy(24.dp)"))
        assertTrue(kit.contains("Arrangement.spacedBy(4.dp)"))
        assertTrue(kit.contains("imePadding()"))
        assertTrue(kit.contains("maxLines = 2"))
    }

    @Test fun disabledRowsDimAndExposeDisabledSemantics() {
        assertTrue(kit.contains("alpha(if (enabled) 1f else 0.38f)"))
        assertTrue(kit.contains("semantics { disabled() }"))
        assertTrue(kit.contains("private fun HexRowFrame("))
        // Radio/checkbox/slider rows keep their selection roles.
        assertTrue(kit.contains("role = Role.RadioButton"))
        assertTrue(kit.contains("role = Role.Checkbox"))
        assertTrue(kit.contains("role = Role.Switch"))
        assertTrue(kit.contains("stateDescription = valueText"))
    }

    @Test fun settingsUseTheKitEverywhere() {
        assertTrue(settings.contains("import com.materialapps.keyboard.ui.*"))
        assertTrue(settings.contains("HexScaffold(title = title, onBack = onBack)"))
        // Old private helpers and in-card divider rows are gone.
        for (old in listOf(
            "private fun SettingsCard",
            "private fun ContentCard",
            "private fun SettingsSection",
            "private fun SettingsScaffold",
            "private fun ClickableRow",
            "private fun SwitchRow",
            "private fun ValueTrailing",
            "ListItem(",
            "HorizontalDivider(",
            "val typingCount",
            "typingIndex",
            "keysIndex",
            "keysCount",
        )) {
            assertFalse("HexSettings should not contain $old", settings.contains(old))
        }
        // Intro paragraphs and segmented stacks cover every long list page.
        assertTrue(settings.contains("Page.Labs ->"))
        assertTrue(settings.contains("Page.AppLanguage ->"))
        assertTrue(settings.contains("licenceFiles(context).forEach"))
        assertTrue(settings.contains("HexIntro(stringResource(R.string.languages_intro))"))
        assertTrue(settings.contains("HexIntro(stringResource(R.string.settings_app_language_detail))"))
    }

    @Test fun dynamicRowsAndThemeRefinements() {
        // Conditional rows live inside HexCards so corners follow the actual card count.
        val typing = settings.substringAfter("Page.Keyboard ->").substringBefore("Page.KeyboardLanguages ->")
        assertTrue(typing.contains("if (autocorrect) {"))
        assertTrue(typing.contains("if (clipboardHistory) {"))
        assertTrue(typing.contains("HexCards {"))
        // Theme page is a ColumnScope extension (no nested 24dp column) with a text size preview surface.
        assertTrue(settings.contains("private fun ColumnScope.ThemePage("))
        assertTrue(settings.contains("HexPreviewSurface {"))
        assertTrue(settings.contains("HexSlider("))
        assertTrue(settings.contains("seedColor == option.color.toArgb()"))
    }

    @Test fun themePageStartsWithLiveKeyboardPreviewAndKeepsSections() {
        // The preview resolves the palette and key-colour override exactly as the keyboard does, watching
        // both preference stores so it updates live while the settings below change.
        val preview = File("src/main/java/com/materialapps/keyboard/ui/KeyboardPreview.kt").readText()
        assertTrue(preview.contains("internal fun KeyboardThemePreview("))
        assertTrue(preview.contains("KeyboardPalettes.resolve(context, ThemePreferences.keyboardTheme(context))"))
        assertTrue(preview.contains("KeyPaints(context, typing.drawnKeyColor, palette)"))
        assertTrue(preview.contains("ThemePreferences.STORE"))
        assertTrue(preview.contains("\"typing\""))
        assertTrue(preview.contains("registerOnSharedPreferenceChangeListener"))
        for (role in listOf(
            "Color(palette.keyboard)",
            "Color(palette.ink)",
            "Color(palette.rule)",
            "Color(paints.key)",
            "Color(paints.modifier)",
            "Color(paints.ink)",
            "Color(paints.quiet)",
            "Color(paints.actionInk)",
            "EditorInfo.IME_ACTION_SEARCH",
            "RoundedCornerShape(20.dp)",
        )) {
            assertTrue("KeyboardPreview should draw $role", preview.contains(role))
        }
        // ThemePage orders Preview, App theme, Keyboard, Text size and the shared practice card.
        val theme = settings.substringAfter("private fun ColumnScope.ThemePage(")
            .substringBefore("@Composable\nprivate fun SeedPreset(")
        val order = listOf(
            "KeyboardThemePreview(",
            "R.string.theme_app_title",
            "R.string.theme_keyboard_title",
            "title = textSizeTitle",
            "HexPracticeCard(",
        ).map { theme.indexOf(it) }
        assertTrue("ThemePage should keep all sections in order: $order", order.all { it >= 0 } && order == order.sorted())
        // App theme groups mode, Material You and the seed grid; Keyboard keeps its switch and sheet rows.
        for (key in listOf(
            "R.string.theme_mode",
            "R.string.dynamic_color_title",
            "R.string.theme_color_title",
            "R.string.settings_keyboard_theme",
            "R.string.key_colors",
            "if (keyColors) {",
        )) {
            assertTrue("ThemePage should keep $key", theme.contains(key))
        }
        val strings = File("src/main/res/values/strings.xml").readText()
        assertTrue(strings.contains("<string name=\"theme_preview_title\">Keyboard preview</string>"))
        assertTrue(strings.contains("<string name=\"theme_preview_supporting\">The keyboard can look different from the app.</string>"))
        assertTrue(strings.contains("<string name=\"theme_app_title\">App theme</string>"))
        assertTrue(strings.contains("<string name=\"theme_keyboard_title\">Keyboard</string>"))
    }

    @Test fun practiceCardIsTheSharedNoteInputAndIsUsedAcrossPages() {
        // The remade practice box: tonal surfaceContainerHighest card, largeIncreased shape, borderless
        // BasicTextField with placeholder, primary cursor, 88dp minimum height, clear button and semantics.
        assertTrue(kit.contains("shape = MaterialTheme.shapes.largeIncreased"))
        assertTrue(kit.contains("color = MaterialTheme.colorScheme.surfaceContainerHighest"))
        assertTrue(kit.contains("BasicTextField("))
        assertTrue(kit.contains("placeholder"))
        assertTrue(kit.contains("SolidColor(MaterialTheme.colorScheme.primary)"))
        assertTrue(kit.contains("heightIn(min = 88.dp)"))
        assertTrue(kit.contains("R.drawable.ic_cancel"))
        assertTrue(kit.contains("R.string.practice_clear"))
        assertTrue(kit.contains("alpha(if (enabled) 1f else 0.38f)"))
        assertTrue(kit.contains("contentDescription = title"))
        assertTrue(kit.contains("KeyboardOptions = KeyboardOptions.Default"))
        // Every practice field now uses the kit card: no OutlinedTextField or old private helper remains.
        assertFalse(settings.contains("OutlinedTextField("))
        assertFalse(mentionsCall(settings, "OutlinedTextField"))
        assertFalse(settings.contains("private fun PracticeField("))
        assertFalse(main.contains("OutlinedTextField("))
        assertTrue(main.contains("HexPracticeCard("))
        val home = settings.substringAfter("Page.Home ->").substringBefore("Page.Keyboard ->")
        val keyboard = settings.substringAfter("Page.Keyboard ->").substringBefore("Page.KeyboardLanguages ->")
        val languages = settings.substringAfter("Page.KeyboardLanguages ->").substringBefore("Page.Languages ->")
        val packs = settings.substringAfter("Page.Languages ->").substringBefore("Page.Theme ->")
        val theme = settings.substringAfter("private fun ColumnScope.ThemePage(").substringBefore("@Composable\nprivate fun SeedPreset(")
        for ((name, section) in listOf(
            "Home" to home,
            "Keyboard" to keyboard,
            "KeyboardLanguages" to languages,
            "Languages" to packs,
            "Theme" to theme,
        )) {
            assertTrue("$name should show the practice card", section.contains("HexPracticeCard("))
        }
        assertTrue(languages.contains("R.string.setup_try_title"))
        assertTrue(packs.contains("R.string.setup_try_title"))
        assertTrue(theme.contains("R.string.setup_try_title"))
        val strings = File("src/main/res/values/strings.xml").readText()
        assertTrue(strings.contains("<string name=\"practice_supporting\">Type here to see the keyboard</string>"))
        assertTrue(strings.contains("<string name=\"practice_clear\">Clear text</string>"))
    }

    @Test fun keyboardLanguagesDisablesLastRowWithAlphaAndSemantics() {
        val section = settings.substringAfter("Page.KeyboardLanguages ->").substringBefore("Page.Languages ->")
        assertTrue(section.contains("val lastEnabled = checked && enabledAvailable.size <= 1"))
        assertTrue(section.contains("enabled = !lastEnabled"))
        assertTrue(section.contains("supporting = if (lastEnabled)"))
        assertTrue(section.contains("HexCheckboxRow("))
    }

    @Test fun setupUsesTheKitWithConsistentScaffoldAndTiming() {
        assertTrue(main.contains("import com.materialapps.keyboard.ui.*"))
        assertTrue(main.contains("HexScaffold("))
        assertTrue(main.contains("titleIcon = !practice"))
        assertTrue(main.contains("HexCard {"))
        assertTrue(main.contains("HexInfoCard {"))
        assertTrue(main.contains("delay(600)"))
        assertFalse(main.contains("delay(800)"))
        assertFalse(main.contains("TopAppBar("))
        assertFalse(main.contains("Surface(Modifier.fillMaxSize()"))
        // Motion tokens still drive the setup transition.
        assertTrue(main.contains("defaultSpatialSpec<Float>()"))
        assertTrue(main.contains("fastEffectsSpec<Float>()"))
    }

    @Test fun aboutUsesKitSectionsCardsAndEveryLink() {
        assertTrue(about.contains("import com.materialapps.keyboard.ui.*"))
        assertTrue(about.contains("ColumnScope.AboutPage("))
        assertTrue(about.contains("HexSection("))
        assertTrue(about.contains("HexInfoCard {"))
        assertTrue(about.contains("HexCards {"))
        assertTrue(about.contains("HexCard {"))
        assertTrue(about.contains("HexClickableRow("))
        assertTrue(about.contains("R.string.about_link_unavailable"))
        for (key in listOf(
            "about_url_source", "about_url_org", "about_url_bmc", "about_url_sponsors",
            "about_url_x", "about_url_discord", "about_url_mail",
            "contact_github", "contact_x", "contact_discord", "contact_mail",
            "more_apps_section", "more_apps_org", "more_apps_row_desc",
            "settings_privacy_policy", "about_licences", "license_copyright",
        )) {
            assertTrue("AboutPage should keep $key", about.contains(key))
        }
        for (old in listOf("AboutCard", "AboutHeader", "ListItem(", "HorizontalDivider(", "extraLarge")) {
            assertFalse("AboutPage should not contain $old", about.contains(old))
        }
        assertFalse(mentionsCall(about, "Surface"))
        // 48dp circular contact targets stay, with symmetric RTL-safe padding.
        assertTrue(about.contains(".size(48.dp)"))
        assertTrue(about.contains("padding(horizontal = 4.dp, vertical = 8.dp)"))
        assertFalse(about.contains("padding(left =") || about.contains("padding(right ="))
    }

    @Test fun wordsSheetUsesKitScaffoldRowsAndKeepsStates() {
        assertTrue(words.contains("import com.materialapps.keyboard.ui.*"))
        assertTrue(words.contains("HexScaffold(title = title)"))
        assertTrue(words.contains("HexInfoCard {"))
        assertTrue(words.contains("HexSwitchRow("))
        assertTrue(words.contains("HexSection("))
        assertTrue(words.contains("HexCards {"))
        assertTrue(words.contains("HexRow("))
        assertTrue(words.contains("CircularProgressIndicator("))
        assertTrue(words.contains("model::add"))
        assertTrue(words.contains("model::undo"))
        // Radios in a selectable group and end-aligned wrapping buttons, all RTL-safe start/end only.
        assertTrue(words.contains("selectableGroup()"))
        assertTrue(words.contains("role = Role.RadioButton"))
        assertTrue(words.contains("Arrangement.spacedBy(8.dp, Alignment.End)"))
        assertFalse(words.contains("padding(left =") || words.contains("padding(right ="))
        for (state in listOf(
            "WordsModel.State.Reading",
            "is WordsModel.State.Refused",
            "is WordsModel.State.Review",
            "is WordsModel.State.Added",
            "WordsModel.State.Undone",
        )) {
            assertTrue("WordsSheet should keep $state", words.contains(state))
        }
        for (old in listOf("GroupCard", "private fun Section", "private fun Line(", "HorizontalDivider(")) {
            assertFalse("WordsSheet should not contain $old", words.contains(old))
        }
        assertFalse(mentionsCall(words, "Scaffold"))
        assertFalse(mentionsCall(words, "TopAppBar"))
        assertFalse(mentionsCall(words, "Surface"))
        assertFalse(mentionsCall(words, "ListItem"))
    }

    @Test fun rowFilesUseKitRowsSlidersAndNoDividers() {
        for ((name, source) in listOf(
            "KeyClickRows" to keyClick,
            "KeyVibrationRows" to keyVibration,
            "DeleteWordsRows" to deleteWords,
            "ImportedWordsRows" to importedWords,
        )) {
            assertTrue("$name should use the shared kit", source.contains("import com.materialapps.keyboard.ui.*"))
            assertTrue("$name should use HexSwitchRow", source.contains("HexSwitchRow("))
            assertFalse("$name should not keep ListItem", mentionsCall(source, "ListItem"))
            assertFalse("$name should not keep dividers", source.contains("HorizontalDivider"))
            assertFalse("$name should stay RTL-safe", source.contains("padding(left =") || source.contains("padding(right ="))
        }
        for (source in listOf(keyClick, keyVibration, deleteWords)) {
            assertTrue(source.contains("HexSlider("))
            assertFalse(mentionsCall(source, "Slider"))
        }
        assertTrue(keyClick.contains("start = 16.dp, end = 16.dp, bottom = 12.dp"))
        assertTrue(keyVibration.contains("key_vibration_unsupported"))
        assertTrue(deleteWords.contains("delete_words_delay_ms"))
        assertTrue(deleteWords.contains("delete_words_speedup_percent"))
        assertTrue(importedWords.contains("HexClickableRow("))
        assertTrue(importedWords.contains("HexRow("))
        assertTrue(importedWords.contains("CircularProgressIndicator("))
        assertTrue(importedWords.contains("AlertDialog("))
        assertTrue(importedWords.contains("imported_words_remove_action"))
    }

    @Test fun noRawChromeRemainsInComposeSurfaces() {
        for ((name, source) in listOf(
            "AboutPage" to about,
            "HexSettings" to settings,
            "WordsSheet" to words,
            "KeyClickRows" to keyClick,
            "KeyVibrationRows" to keyVibration,
            "DeleteWordsRows" to deleteWords,
            "ImportedWordsRows" to importedWords,
            "MainActivity" to main,
        )) {
            for (raw in listOf("ListItem", "HorizontalDivider", "TopAppBar")) {
                assertFalse("$name should use the kit instead of $raw", mentionsCall(source, raw))
            }
        }
        for ((name, source) in listOf("AboutPage" to about, "HexSettings" to settings, "WordsSheet" to words)) {
            assertFalse("$name should use HexScaffold", mentionsCall(source, "Scaffold"))
        }
        for ((name, source) in listOf("AboutPage" to about, "WordsSheet" to words, "ImportedWordsRows" to importedWords)) {
            assertFalse("$name should not wrap content in its own Surface", mentionsCall(source, "Surface"))
        }
        // MainActivity's only Surface is the small "100% on device" capsule, not card chrome.
        assertTrue(Regex("(?<![A-Za-z])Surface\\(").findAll(main).count() == 1)
    }
}
