@file:OptIn(
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
)

package com.materialapps.keyboard.words

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.materialapps.keyboard.R
import com.materialapps.keyboard.ui.*

private const val shownRows = 20
private const val shownExamples = 3

/** The review screen: what a words file would add, what is already there, each clash, what this phone can't use
 * and what the file itself skipped, with a switch per part. Every string from the file is shown verbatim (plain
 * text, no links), shortened and in its own direction-isolated run ([WordsText.shown]). */
@Composable
internal fun WordsSheet(model: WordsModel, done: () -> Unit) {
    val state = model.state
    val title = stringResource(
        if (state is WordsModel.State.Added && !state.merged.summary.nothingNew) {
            R.string.words_added_title
        } else {
            R.string.words_sheet_title
        },
    )
    HexScaffold(title = title) {
        when (state) {
            null, WordsModel.State.Reading -> Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(24.dp),
                    strokeWidth = 2.dp,
                )
                Text(
                    text = stringResource(R.string.words_reading),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            is WordsModel.State.Refused -> {
                MessageCard(stringResource(refusal(state.reason)))
                Buttons(stringResource(R.string.words_done), done)
            }
            is WordsModel.State.Review -> Review(model, state) { model.forget(); done() }
            is WordsModel.State.Added -> {
                MessageCard(confirmation(state.merged.summary))
                Buttons(stringResource(R.string.words_done), done, stringResource(R.string.words_undo), model::undo)
            }
            WordsModel.State.Undone -> {
                MessageCard(stringResource(R.string.words_undone))
                Buttons(stringResource(R.string.words_done), done)
            }
        }
    }
}

@Composable
private fun MessageCard(text: String) {
    HexInfoCard {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun ColumnScope.Review(model: WordsModel, review: WordsModel.State.Review, cancel: () -> Unit) {
    val read = review.read
    val before = review.before
    // Counts and rows show the whole file; what Add does follows the switches.
    val whole = remember(review, model.useTheirs) { WordsMerge.phone(before, read, useTheirs = model.useTheirs) }
    val merged = remember(review, model.vocabulary, model.replacements, model.useTheirs) { model.preview(review) }
    val madeBy = listOfNotNull(read.madeByApp, read.madeByVersion)
    if (madeBy.isNotEmpty()) Text(
        text = stringResource(R.string.words_made_by, WordsText.shown(madeBy.joinToString(" "))),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(horizontal = 4.dp),
    )
    if (read.newerVersion) HexIntro(stringResource(R.string.words_newer))
    if (!review.customVocabulary) {
        HexCards {
            card {
                HexSwitchRow(
                    title = stringResource(R.string.words_turn_on),
                    supporting = stringResource(R.string.words_turn_on_detail),
                    checked = model.turnOn,
                    onCheckedChange = { model.turnOn = it },
                )
            }
        }
    }
    val s = whole.summary
    if (read.vocabulary.isNotEmpty()) {
        HexCards {
            card {
                HexSwitchRow(
                    title = stringResource(R.string.words_part_vocabulary),
                    supporting = counts(s.addedTerms, s.alreadyHaveTerms, 0),
                    checked = model.vocabulary,
                    onCheckedChange = { model.vocabulary = it },
                )
            }
            if (model.vocabulary) Rows(whole.after.terms.drop(before.terms.size).map(WordsText::shown))
        }
    }
    if (read.replacements.isNotEmpty() || read.vocabulary.any { it.soundsLike.isNotEmpty() }) {
        HexCards {
            card {
                HexSwitchRow(
                    title = stringResource(R.string.words_replacements),
                    supporting = counts(s.addedReplacements, s.alreadyHaveReplacements, whole.clashes.size),
                    checked = model.replacements,
                    onCheckedChange = { model.replacements = it },
                )
            }
            if (model.replacements) {
                Rows(whole.after.replacements.drop(before.replacements.size).map { WordsText.shown(it.heard) + " → " + WordsText.shown(it.write) })
                for (clash in whole.clashes) {
                    card {
                        Clash(clash, clash.path in model.useTheirs) { theirs ->
                            model.useTheirs = if (theirs) model.useTheirs + clash.path else model.useTheirs - clash.path
                        }
                    }
                }
            }
        }
    }
    if (merged.notApplied.isNotEmpty()) {
        HexSection(title = stringResource(R.string.words_not_usable)) {
            HexCards {
                merged.notApplied.groupBy { it.reason }.entries.forEach { (reason, skips) ->
                    val texts = skips.map { WordsText.shown(text(read, it.path)) }
                    val examples = texts.take(shownExamples).joinToString(", ") + if (texts.size > shownExamples) ", " + WordsText.ELLIPSIS else ""
                    card {
                        HexRow(
                            title = pluralStringResource(notUsable(reason), skips.size, skips.size, examples),
                        )
                    }
                }
            }
        }
    }
    if (read.skipped.isNotEmpty()) {
        HexSection(title = stringResource(R.string.words_skipped_title)) {
            HexCards {
                read.skipped.groupingBy { it.reason }.eachCount().entries.forEach { (reason, count) ->
                    card {
                        HexRow(title = stringResource(R.string.words_skipped, count, stringResource(skipped(reason))))
                    }
                }
            }
        }
    }
    Buttons(stringResource(R.string.words_add), model::add, stringResource(R.string.words_cancel), cancel)
}

@Composable private fun counts(added: Int, there: Int, clashes: Int) = buildList {
    add(stringResource(R.string.words_count_new, added))
    if (there > 0) add(stringResource(R.string.words_count_there, there))
    if (clashes > 0) add(stringResource(R.string.words_count_clash, clashes))
}.joinToString(" · ")

/** One card per imported line in the enclosing [HexCards] stack, with the "more" line at its end. */
private fun HexCardsScope.Rows(items: List<String>) {
    for (item in items.take(shownRows)) card { HexRow(title = item) }
    if (items.size > shownRows) card {
        HexRow(title = stringResource(R.string.words_more, items.size - shownRows))
    }
}

@Composable private fun Clash(clash: WordsClash, theirs: Boolean, choose: (Boolean) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp)) {
        Text(
            text = WordsText.shown(clash.heard),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = stringResource(R.string.words_yours, WordsText.shown(clash.yours)),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 2.dp),
        )
        Text(
            text = stringResource(R.string.words_theirs, WordsText.shown(clash.theirs)),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth().selectableGroup().padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Choice(stringResource(R.string.words_keep_mine), !theirs) { choose(false) }
            Choice(stringResource(R.string.words_use_this), theirs) { choose(true) }
        }
    }
}

@Composable private fun Choice(text: String, selected: Boolean, pick: () -> Unit) {
    Row(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .selectable(selected = selected, role = Role.RadioButton, onClick = pick)
            .padding(end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(4.dp))
        Text(
            text = text,
            style = if (selected) MaterialTheme.typography.bodyMediumEmphasized
            else MaterialTheme.typography.bodyMedium,
            color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** A secondary text action and the one primary button, at the end of the row; wraps at large font sizes. */
@Composable private fun Buttons(primary: String, onPrimary: () -> Unit, secondary: String? = null, onSecondary: () -> Unit = {}) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (secondary != null) {
            TextButton(onClick = onSecondary) { Text(secondary) }
        }
        Button(onClick = onPrimary) { Text(primary) }
    }
}

@Composable private fun confirmation(s: WordsSummary): String {
    val terms = if (s.addedTerms > 0) pluralStringResource(R.plurals.words_terms, s.addedTerms, s.addedTerms) else null
    val replacements = if (s.addedReplacements > 0)
        pluralStringResource(R.plurals.words_replacement_count, s.addedReplacements, s.addedReplacements) else null
    val parts = ArrayList<String>()
    when {
        terms != null && replacements != null -> parts += stringResource(R.string.words_added_both, terms, replacements)
        terms != null || replacements != null -> parts += stringResource(R.string.words_added, terms ?: replacements!!)
        s.changedReplacements == 0 -> parts += stringResource(R.string.words_nothing_new)
    }
    val there = s.alreadyHaveTerms + s.alreadyHaveReplacements
    if (there > 0) parts += stringResource(R.string.words_count_there, there)
    if (s.keptYours > 0) parts += stringResource(R.string.words_kept_yours, s.keptYours)
    if (s.changedReplacements > 0) parts += stringResource(R.string.words_used_theirs, s.changedReplacements)
    return parts.joinToString(" · ")
}

/** The file's own text at a merge path: a term, a spelling or a replacement's heard words. */
private fun text(read: WordsRead.Read, path: String): String {
    val numbers = Regex("\\d+").findAll(path).map { it.value.toInt() }.toList()
    return when {
        path.startsWith("replacements[") -> read.replacements[numbers[0]].heard
        numbers.size == 2 -> read.vocabulary[numbers[0]].soundsLike[numbers[1]]
        else -> read.vocabulary[numbers[0]].term
    }
}

private fun refusal(reason: String) = when (reason) {
    "noFile" -> R.string.words_no_file
    "tooLarge" -> R.string.words_refused_too_large
    "notUTF8" -> R.string.words_refused_not_utf8
    "empty" -> R.string.words_refused_empty
    "tooDeep" -> R.string.words_refused_too_deep
    "duplicateKey" -> R.string.words_refused_duplicate_key
    "notJSON" -> R.string.words_refused_not_json
    "notAnObject", "notHexWords" -> R.string.words_refused_not_hex_words
    "badVersion" -> R.string.words_refused_bad_version
    else -> R.string.words_refused_cant_open
}

private fun notUsable(reason: String) = when (reason) {
    "tooShortForThisDevice" -> R.plurals.words_not_usable_short
    "overDeviceLimit" -> R.plurals.words_not_usable_full
    "deletionNotSupported" -> R.plurals.words_not_usable_deletion
    else -> R.plurals.words_not_usable_duplicate
}

internal fun skipped(reason: String) = when (reason) {
    "badPart" -> R.string.words_skip_bad_part
    "badEntry" -> R.string.words_skip_bad_entry
    "badField" -> R.string.words_skip_bad_field
    "unknownField" -> R.string.words_skip_unknown_field
    "hiddenCharacters" -> R.string.words_skip_hidden
    "noLetters" -> R.string.words_skip_no_letters
    "tooLong" -> R.string.words_skip_too_long
    "tooManyWords" -> R.string.words_skip_too_many_words
    "duplicate" -> R.string.words_skip_duplicate
    "sameAsTerm" -> R.string.words_skip_same_as_term
    else -> R.string.words_skip_over_limit
}
