package com.materialapps.keyboard

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Slice 2A shared Compose kit: HexUi owns the scaffold, segmented cards, rows, choice sheet,
 * document and preview components; Setup and Settings use the kit, with no in-card dividers or
 * manual card indexing left in HexSettings. */
class HexUiKitTest {
    private val kit = File("src/main/java/com/materialapps/keyboard/ui/HexUi.kt").readText()
    private val settings = File("src/main/java/com/materialapps/keyboard/HexSettings.kt").readText()
    private val main = File("src/main/java/com/materialapps/keyboard/MainActivity.kt").readText()

    @Test fun sharedKitExposesTheComponentSet() {
        for (name in listOf(
            "internal fun cardPosition",
            "internal enum class CardPosition",
            "internal fun HexCard(",
            "internal fun HexCards(",
            "internal class HexCardsScope",
            "internal fun HexInfoCard(",
            "internal fun HexPreviewSurface(",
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
}
