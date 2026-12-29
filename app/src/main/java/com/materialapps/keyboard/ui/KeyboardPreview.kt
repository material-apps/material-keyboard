package com.materialapps.keyboard.ui

import android.content.Context
import android.content.SharedPreferences
import android.view.inputmethod.EditorInfo
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.materialapps.keyboard.R
import com.materialapps.keyboard.ThemePreferences
import com.materialapps.keyboard.keyboard.KeyPaints
import com.materialapps.keyboard.keyboard.KeyboardPalettes
import com.materialapps.keyboard.typing.TypingPreferences

/** The typing preference store (key colours) that also drives the preview. */
private const val TYPING_STORE = "typing"

/** Illustrative suggestion words for the preview strip, like the QWERTY labels on the keys. */
private val PreviewSuggestions = listOf("the", "and", "you")

/**
 * A live miniature of the keyboard drawn in the same colours the IME would use right now:
 * [KeyboardPalettes.resolve] for the stored keyboard theme (Match app theme follows the app seed,
 * Material You and theme mode; Light, Dark and Black stay neutral whatever the app theme is) and
 * [KeyPaints] over it with the typed `drawnKeyColor` for the key-colour preset. Observes the theme
 * and typing preference stores, so changing a row below updates the preview live.
 *
 * Decorative and non-interactive: a 20dp rounded keyboard surface (`palette.keyboard`), a
 * suggestion strip in palette ink with rule dividers, QWERTY rows in `paints.key`, shift and
 * delete modifier keys, a space bar in the key tone with a quiet label, punctuation and `?123`
 * modifiers, and an accent Search enter key (`action`/`actionInk`), mirroring the real keyboard's
 * colour roles. Laid out left-to-right like the real keyboard, even in RTL locales.
 */
@Composable
internal fun KeyboardThemePreview(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var revision by remember { mutableIntStateOf(0) }
    DisposableEffect(context) {
        val stores = listOf(ThemePreferences.STORE, TYPING_STORE)
            .map { context.getSharedPreferences(it, Context.MODE_PRIVATE) }
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> revision++ }
        stores.forEach { it.registerOnSharedPreferenceChangeListener(listener) }
        onDispose { stores.forEach { it.unregisterOnSharedPreferenceChangeListener(listener) } }
    }
    val configuration = LocalConfiguration.current
    val palette = remember(revision, configuration) {
        KeyboardPalettes.resolve(context, ThemePreferences.keyboardTheme(context))
    }
    val paints = remember(revision, palette) {
        val typing = TypingPreferences(context)
        KeyPaints(context, typing.drawnKeyColor, palette)
    }
    val description = stringResource(R.string.theme_preview_title)
    val key = Color(paints.key)
    val modifierFill = Color(paints.modifier)
    val ink = Color(paints.ink)
    val quiet = Color(paints.quiet)
    val stripInk = Color(palette.ink)
    val rule = Color(palette.rule)
    val actionFill = Color(paints.action(EditorInfo.IME_ACTION_SEARCH) ?: palette.action)
    val actionInk = Color(paints.actionInk)
    val numbersLabel = stringResource(R.string.keyboard_numbers_label)
    val spaceLabel = stringResource(R.string.keyboard_space)
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(Color(palette.keyboard))
                .padding(8.dp)
                .clearAndSetSemantics { contentDescription = description },
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            PreviewSuggestionsRow(ink = stripInk, rule = rule)
            PreviewKeyRow {
                for (letter in "qwertyuiop") {
                    PreviewKey(letter.toString(), key, ink, Modifier.weight(1f))
                }
            }
            PreviewKeyRow(Modifier.padding(horizontal = 10.dp)) {
                for (letter in "asdfghjkl") {
                    PreviewKey(letter.toString(), key, ink, Modifier.weight(1f))
                }
            }
            PreviewKeyRow {
                PreviewKey("⇧", modifierFill, ink, Modifier.weight(1.25f))
                for (letter in "zxcvbnm") {
                    PreviewKey(letter.toString(), key, ink, Modifier.weight(1f))
                }
                PreviewKey("⌫", modifierFill, ink, Modifier.weight(1.25f))
            }
            PreviewKeyRow {
                PreviewKey(numbersLabel, modifierFill, ink, Modifier.weight(1.5f), fontSize = 10.sp)
                PreviewKey(",", modifierFill, ink, Modifier.weight(1f))
                PreviewKey(spaceLabel, key, quiet, Modifier.weight(4f), fontSize = 10.sp)
                PreviewKey(".", modifierFill, ink, Modifier.weight(1f))
                // Enter/search key in the accent action role, as the real keyboard colours a search field's enter key.
                PreviewKey("↵", actionFill, actionInk, Modifier.weight(1.5f))
            }
        }
    }
}

@Composable
private fun PreviewSuggestionsRow(ink: Color, rule: Color) {
    Row(
        modifier = Modifier.fillMaxWidth().height(24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PreviewSuggestions.forEachIndexed { index, word ->
            if (index > 0) {
                Box(Modifier.width(1.dp).height(12.dp).background(rule))
            }
            Text(
                text = word,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                color = ink,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun PreviewKeyRow(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        content = content,
    )
}

@Composable
private fun PreviewKey(
    label: String,
    fill: Color,
    ink: Color,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 11.sp,
) {
    Box(
        modifier = modifier
            .height(40.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(fill),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = fontSize),
            color = ink,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
        )
    }
}
