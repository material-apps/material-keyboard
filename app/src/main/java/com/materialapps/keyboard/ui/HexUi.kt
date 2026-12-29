@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
)

package com.materialapps.keyboard.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.materialapps.keyboard.ContentMaxWidth
import com.materialapps.keyboard.R
import com.materialapps.keyboard.contentCard
import com.materialapps.keyboard.keyboardBarColor
import com.materialapps.keyboard.keyboardCardColor
import com.materialapps.keyboard.keyboardPageColor
import com.materialapps.keyboard.keyboardSheetColor
import com.materialapps.keyboard.none
import com.materialapps.keyboard.settingsBottom
import com.materialapps.keyboard.settingsTop
import com.materialapps.keyboard.sheetTop

/** Where a card sits in a section stack, which decides which outer corners are rounded. */
internal enum class CardPosition { Single, Top, Middle, Bottom }

internal fun cardPosition(index: Int, count: Int): CardPosition = when {
    count <= 1 -> CardPosition.Single
    index <= 0 -> CardPosition.Top
    index >= count - 1 -> CardPosition.Bottom
    else -> CardPosition.Middle
}

/**
 * Segmented settings card (`STYLE.md` §10): 16dp outer corners and 4dp gaps between cards.
 * Rows inside a card stay flush; [HexCards] places each row card at the right position.
 */
@Composable
internal fun HexCard(
    position: CardPosition = CardPosition.Single,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = when (position) {
        CardPosition.Single -> MaterialTheme.shapes.large
        CardPosition.Top -> MaterialTheme.shapes.settingsTop
        CardPosition.Middle -> MaterialTheme.shapes.none
        CardPosition.Bottom -> MaterialTheme.shapes.settingsBottom
    }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        color = keyboardCardColor(),
    ) {
        Column(Modifier.fillMaxWidth(), content = content)
    }
}

/**
 * A vertical stack of segmented cards. Each [card] block is one row card; the position of every
 * card is computed from the blocks actually added, so conditional rows cannot break the corners
 * or need manual index/count threading.
 */
internal class HexCardsScope {
    internal class Entry(val content: @Composable ColumnScope.() -> Unit)
    internal val entries = mutableListOf<Entry>()
    fun card(content: @Composable ColumnScope.() -> Unit) { entries += Entry(content) }
}

@Composable
internal fun HexCards(
    modifier: Modifier = Modifier,
    content: HexCardsScope.() -> Unit,
) {
    val scope = HexCardsScope()
    scope.content()
    val count = scope.entries.size
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        scope.entries.forEachIndexed { index, entry ->
            HexCard(position = cardPosition(index, count), content = entry.content)
        }
    }
}

/** Collection-approved 18dp content card for information and documents, padded 16dp inside. */
@Composable
internal fun HexInfoCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.contentCard,
        color = keyboardCardColor(),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), content = content)
    }
}

/** A preview surface inside a card: one tonal step above the card in both themes. */
@Composable
internal fun HexPreviewSurface(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), content = content)
    }
}

/**
 * The shared practice card ("Try the keyboard" / "Test keyboard…"): a rounded `surfaceContainerHighest` note
 * card with a small keyboard-mark heading row (plus optional supporting line), a borderless multiline
 * [BasicTextField] in bodyLarge with a bodyLarge placeholder, primary cursor and 88dp minimum height, and a
 * trailing clear button while there is text. Tapping the field focuses it and brings up the keyboard (the
 * enclosing [HexScaffold] handles ime padding). [fieldModifier] is applied to the text field itself (for
 * example a FocusRequester in Setup). Disabled cards dim to 38% alpha and expose disabled semantics.
 */
@Composable
internal fun HexPracticeCard(
    title: String,
    placeholder: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    supporting: String? = null,
    enabled: Boolean = true,
    fieldModifier: Modifier = Modifier,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    minLines: Int = 3,
    maxLines: Int = 5,
) {
    val clearLabel = stringResource(R.string.practice_clear)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.38f)
            .then(if (enabled) Modifier else Modifier.semantics { disabled() }),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.largeIncreased,
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 32.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_keyboard),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.semantics { heading() },
                        )
                        if (supporting != null) {
                            Text(
                                text = supporting,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (enabled && value.isNotEmpty()) {
                        IconButton(onClick = { onValueChange("") }) {
                            Icon(
                                painter = painterResource(R.drawable.ic_cancel),
                                contentDescription = clearLabel,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    modifier = fieldModifier
                        .fillMaxWidth()
                        .heightIn(min = 88.dp)
                        .semantics { contentDescription = title },
                    enabled = enabled,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = keyboardOptions,
                    minLines = minLines,
                    maxLines = maxLines,
                    decorationBox = { innerTextField ->
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.TopStart,
                        ) {
                            if (value.isEmpty()) {
                                Text(
                                    text = placeholder,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            innerTextField()
                        }
                    },
                )
            }
        }
    }
}

/** Section header: titleSmall primary with heading semantics and an optional supporting line. */
@Composable
internal fun HexSection(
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

/** Page-level intro paragraph: bodyMedium onSurfaceVariant, aligned with section headers. */
@Composable
internal fun HexIntro(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
    )
}

@Composable
internal fun HexChevron() {
    Icon(
        painter = painterResource(R.drawable.ic_chevron_right),
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
internal fun HexExternalIcon() {
    Icon(
        painter = painterResource(R.drawable.ic_open_in_new),
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(20.dp),
    )
}

@Composable
internal fun HexValueTrailing(value: String) {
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
        HexChevron()
    }
}

/** Shared row body: 56dp minimum height, 16dp side padding, bodyLarge title, bodyMedium supporting. */
@Composable
private fun HexRowContent(
    title: String,
    supporting: String? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    titleStyle: TextStyle = MaterialTheme.typography.bodyLarge,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) {
            Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) { leading() }
            Spacer(Modifier.width(16.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = titleStyle,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (supporting != null) {
                Text(
                    text = supporting,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(12.dp))
            trailing()
        }
    }
}

/** Disabled rows dim as a whole (38% alpha) and expose disabled semantics, never colour alone. */
@Composable
private fun HexRowFrame(
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.38f)
            .then(if (enabled) Modifier else Modifier.semantics { disabled() }),
    ) {
        content()
    }
}

/** A non-interactive settings row (information or status). */
@Composable
internal fun HexRow(
    title: String,
    supporting: String? = null,
    modifier: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    emphasized: Boolean = false,
) {
    Box(modifier.fillMaxWidth()) {
        HexRowContent(
            title = title,
            supporting = supporting,
            leading = leading,
            trailing = trailing,
            titleStyle = if (emphasized) {
                MaterialTheme.typography.bodyLargeEmphasized
            } else {
                MaterialTheme.typography.bodyLarge
            },
        )
    }
}

@Composable
internal fun HexClickableRow(
    title: String,
    supporting: String? = null,
    value: String? = null,
    external: Boolean = false,
    chevron: Boolean = true,
    enabled: Boolean = true,
    leading: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    val trailing: (@Composable () -> Unit)? = when {
        value != null -> { { HexValueTrailing(value) } }
        external -> { { HexExternalIcon() } }
        chevron -> { { HexChevron() } }
        else -> null
    }
    HexRowFrame(
        modifier = Modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        enabled = enabled,
    ) {
        HexRowContent(title = title, supporting = supporting, leading = leading, trailing = trailing)
    }
}

@Composable
internal fun HexSwitchRow(
    title: String,
    supporting: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) {
    HexRowFrame(
        modifier = Modifier.toggleable(
            value = checked,
            enabled = enabled,
            role = Role.Switch,
            onValueChange = onCheckedChange,
        ),
        enabled = enabled,
    ) {
        HexRowContent(
            title = title,
            supporting = supporting,
            trailing = { Switch(checked = checked, onCheckedChange = null, enabled = enabled) },
        )
    }
}

@Composable
internal fun HexRadioRow(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    supporting: String? = null,
    enabled: Boolean = true,
) {
    HexRowFrame(
        modifier = Modifier.selectable(
            selected = selected,
            enabled = enabled,
            role = Role.RadioButton,
            onClick = onClick,
        ),
        enabled = enabled,
    ) {
        HexRowContent(
            title = title,
            supporting = supporting,
            titleStyle = if (selected) {
                MaterialTheme.typography.bodyLargeEmphasized
            } else {
                MaterialTheme.typography.bodyLarge
            },
            trailing = { RadioButton(selected = selected, onClick = null, enabled = enabled) },
        )
    }
}

@Composable
internal fun HexCheckboxRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    supporting: String? = null,
    enabled: Boolean = true,
) {
    HexRowFrame(
        modifier = Modifier.toggleable(
            value = checked,
            enabled = enabled,
            role = Role.Checkbox,
            onValueChange = onCheckedChange,
        ),
        enabled = enabled,
    ) {
        HexRowContent(
            title = title,
            supporting = supporting,
            trailing = { Checkbox(checked = checked, onCheckedChange = null, enabled = enabled) },
        )
    }
}

/** Slider row: slider with a trailing labelLarge value and matching content/state descriptions. */
@Composable
internal fun HexSlider(
    name: String,
    valueText: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    modifier: Modifier = Modifier,
    onValueChangeFinished: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            steps = steps,
            onValueChangeFinished = onValueChangeFinished,
            modifier = Modifier.weight(1f).semantics {
                contentDescription = name
                stateDescription = valueText
            },
        )
        Text(
            text = valueText,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.widthIn(min = 44.dp),
        )
    }
}

@Composable
internal fun HexTopBar(
    title: String,
    onBack: (() -> Unit)? = null,
    titleIcon: Boolean = false,
) {
    TopAppBar(
        title = {
            if (titleIcon) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        painter = painterResource(R.drawable.ic_keyboard),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            } else {
                Text(
                    text = title,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        navigationIcon = {
            when {
                onBack != null -> IconButton(onClick = onBack) {
                    Icon(
                        painter = painterResource(R.drawable.ic_back),
                        contentDescription = stringResource(R.string.back),
                    )
                }
                !titleIcon -> Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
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
}

/**
 * Every Settings/Setup page: stock Scaffold + TopAppBar, page colour, 720dp content cap,
 * 16dp horizontal padding, 24dp vertical rhythm and ime-aware bottom action slot.
 */
@Composable
internal fun HexScaffold(
    title: String,
    onBack: (() -> Unit)? = null,
    titleIcon: Boolean = false,
    bottomBar: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Scaffold(
        containerColor = keyboardPageColor(),
        topBar = { HexTopBar(title = title, onBack = onBack, titleIcon = titleIcon) },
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
                    .fillMaxHeight(),
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(24.dp),
                    content = content,
                )
                if (bottomBar != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        bottomBar()
                    }
                }
            }
        }
    }
}

/** One choice in a [ChoiceSheet]. */
internal data class ChoiceOption<T>(val value: T, val label: String, val detail: String? = null)

/** The shared choice selection sheet: stock ModalBottomSheet, no drag handle, stock rows. */
@Composable
internal fun <T> ChoiceSheet(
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

/** Plain text as paragraphs inside a selectable document block (for Policy/Licences pages). */
@Composable
internal fun HexDocument(text: String) {
    SelectionContainer {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Document(text)
        }
    }
}

/** Plain text as paragraphs: hard-wrapped lines joined so they wrap to the screen, and a short first line
 * with no closing punctuation (the policy's section names) set as a heading. */
@Composable
private fun Document(text: String) {
    for (block in text.trim().split(Regex("\\n\\s*\\n"))) {
        val lines = block.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.isEmpty()) continue
        val titled = lines.size > 1 && lines[0].length <= 40 && lines[0].last() !in ".,:;!?)"
        if (titled) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    lines[0],
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    reflow(lines.drop(1)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            Text(
                reflow(lines),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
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
