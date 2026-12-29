package com.materialapps.keyboard

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import com.materialapps.keyboard.keyboard.HeldDeleteWords
import com.materialapps.keyboard.typing.TypingPreferences
import com.materialapps.keyboard.ui.*

/** Labs › Keyboard › Delete words when held (#3007), inside the Keyboard group's card: the toggle and, while it is on,
 * its Initial delay (200–1000 ms) and Acceleration (0–50%) sliders (#3032). Both are kept while the lab is off. */
@Composable
internal fun DeleteWordsRows(typing: TypingPreferences, revision: Int) {
    val on = remember(revision) { typing.deleteWords }
    // Saved when the drag ends, so the settings listener doesn't recompose the page at every step.
    var delay by remember(revision) { mutableIntStateOf(typing.deleteWordsDelay) }
    var speedup by remember(revision) { mutableIntStateOf(typing.deleteWordsSpeedup) }
    HexSwitchRow(
        title = stringResource(R.string.delete_words),
        supporting = stringResource(R.string.delete_words_detail),
        checked = on,
        onCheckedChange = { typing.deleteWords = it },
    )
    if (!on) return
    StepSlider(
        name = stringResource(R.string.delete_words_delay),
        shown = stringResource(R.string.delete_words_delay_ms, delay),
        value = delay,
        min = HeldDeleteWords.DELAY_MIN,
        max = HeldDeleteWords.DELAY_MAX,
        step = HeldDeleteWords.DELAY_STEP,
        change = { delay = it },
        done = { typing.deleteWordsDelay = delay },
    )
    StepSlider(
        name = stringResource(R.string.delete_words_speedup),
        shown = stringResource(R.string.delete_words_speedup_percent, speedup),
        value = speedup,
        min = HeldDeleteWords.SPEEDUP_MIN,
        max = HeldDeleteWords.SPEEDUP_MAX,
        step = HeldDeleteWords.SPEEDUP_STEP,
        change = { speedup = it },
        done = { typing.deleteWordsSpeedup = speedup },
    )
}

/** A titled slider from [min] to [max] in steps of [step], with its value shown at the end. */
@Composable
private fun StepSlider(
    name: String,
    shown: String,
    value: Int,
    min: Int,
    max: Int,
    step: Int,
    change: (Int) -> Unit,
    done: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
    ) {
        Text(
            text = name,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 4.dp),
        )
        HexSlider(
            name = name,
            valueText = shown,
            value = value.toFloat(),
            onValueChange = { v ->
                val n = ((v - min) / step).roundToInt() * step + min
                if (n != value) change(n.coerceIn(min, max))
            },
            valueRange = min.toFloat()..max.toFloat(),
            steps = (max - min) / step - 1,
            onValueChangeFinished = done,
        )
    }
}
