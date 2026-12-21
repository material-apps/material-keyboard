package com.materialapps.keyboard.words

import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import java.text.NumberFormat
import kotlin.concurrent.thread
import com.materialapps.keyboard.R
import com.materialapps.keyboard.typing.ImportedWords
import com.materialapps.keyboard.typing.TypingPreferences

/** Labs › Keyboard › SwiftKey words (#2802), inside the Keyboard group's card: the toggle, Import words…
 * while it is on, and Remove imported words while any are kept, even with the toggle off. */
@Composable
internal fun ImportedWordsRows(typing: TypingPreferences, revision: Int) {
    val context = LocalContext.current
    val on = remember(revision) { typing.importedWords }
    // The count is saved with the list, so recomposing never reads the list itself.
    var wordsRevision by remember { mutableIntStateOf(0) }
    val kept = remember(revision, wordsRevision) { ImportedWords.count(context) }
    var status by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf(false) }
    val res = context.resources
    val number = remember { NumberFormat.getIntegerInstance() }
    fun importFrom(uri: Uri) {
        busy = true; status = null
        val app = context.applicationContext
        val main = Handler(Looper.getMainLooper())
        thread(name = "hex-imported-words") {
            val result = try {
                val bytes = app.contentResolver.openInputStream(uri)?.use(ImportedWords::bounded)
                bytes?.let(ImportedWords::parse)?.let { ImportedWords.merge(ImportedWords.read(app), it) }
                    ?.also { if (it.added > 0) ImportedWords.save(app, it.words) }
            } catch (_: Exception) { null } catch (_: OutOfMemoryError) { null }
            val text = when {
                result == null -> res.getString(R.string.imported_words_none)
                else -> buildString {
                    append(res.getQuantityString(R.plurals.imported_words_added, result.added, number.format(result.added)))
                    if (result.already > 0)
                        append(" ").append(res.getQuantityString(R.plurals.imported_words_already, result.already, number.format(result.already)))
                    if (result.full > 0)
                        append(" ").append(res.getQuantityString(R.plurals.imported_words_full, result.full, number.format(result.full)))
                }
            }
            main.post { busy = false; status = text; wordsRevision++ }
        }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) importFrom(uri) }
    LaunchedEffect(on) { if (!on) status = null }
    ListItem(
        modifier = Modifier.toggleable(value = on, role = Role.Switch) { typing.importedWords = it },
        headlineContent = { Text(stringResource(R.string.imported_words)) },
        supportingContent = { Text(stringResource(R.string.imported_words_detail)) },
        trailingContent = { Switch(checked = on, onCheckedChange = null) },
    )
    if (on) {
        HorizontalDivider(Modifier.padding(start = 16.dp))
        val importSupporting = if (kept > 0) {
            res.getQuantityString(R.plurals.imported_words_kept, kept, number.format(kept))
        } else {
            stringResource(R.string.imported_words_import_detail)
        }
        ListItem(
            modifier = Modifier.clickable(role = Role.Button) { if (!busy) open.launch(arrayOf("*/*")) },
            headlineContent = { Text(stringResource(R.string.imported_words_import)) },
            supportingContent = { Text(importSupporting) },
            trailingContent = {
                if (busy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                    )
                } else {
                    Icon(painterResource(R.drawable.ic_chevron_right), null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
        )
        // An import's result can run to three sentences: shown in full under the row, not cut to the note's two lines.
        status?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
            )
        }
    }
    if (kept > 0) {
        HorizontalDivider(Modifier.padding(start = 16.dp))
        ListItem(
            modifier = Modifier.clickable(role = Role.Button) { removing = true },
            headlineContent = { Text(stringResource(R.string.imported_words_remove)) },
        )
    }
    if (removing) {
        AlertDialog(
            onDismissRequest = { removing = false },
            title = { Text(stringResource(R.string.imported_words_remove_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    ImportedWords.clear(context)
                    removing = false
                    status = null
                    wordsRevision++
                }) { Text(stringResource(R.string.imported_words_remove_action)) }
            },
            dismissButton = {
                TextButton(onClick = { removing = false }) {
                    Text(stringResource(R.string.learn_fixes_cancel))
                }
            },
        )
    }
}
