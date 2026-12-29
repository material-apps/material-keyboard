package com.materialapps.keyboard

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import com.materialapps.keyboard.keyboard.KeyClick
import com.materialapps.keyboard.typing.TypingPreferences
import com.materialapps.keyboard.ui.*

/** Keyboard › Keys & feedback › Key click (#3005): the switch (on by default) and, while it is on, a 5–100%
 * slider that clicks at the level shown as it moves. Off, no key click plays. Moving the slider chooses a custom
 * level instead of the phone's own (#3005); it follows Touch sounds. */
@Composable
internal fun KeyClickRows(typing: TypingPreferences, revision: Int) {
    val context = LocalContext.current
    val sound = remember(revision) { typing.keySound }
    // Saved when the drag ends, so the settings listener doesn't recompose the page at every step.
    var percent by remember(revision) { mutableIntStateOf(typing.keyClickPercent) }
    HexSwitchRow(
        title = stringResource(R.string.key_sound),
        supporting = stringResource(R.string.key_sound_detail),
        checked = sound,
        onCheckedChange = { typing.keySound = it },
    )
    if (!sound) return
    val name = stringResource(R.string.key_click_volume)
    val shown = stringResource(R.string.key_click_volume_percent, percent)
    HexSlider(
        name = name,
        valueText = shown,
        value = percent.toFloat(),
        onValueChange = { v ->
            val p = KeyClick.clamp((v / KeyClick.STEP).roundToInt() * KeyClick.STEP)
            if (p != percent) { percent = p; KeyClick.preview(context, p) }
        },
        valueRange = KeyClick.MIN.toFloat()..KeyClick.MAX.toFloat(),
        steps = (KeyClick.MAX - KeyClick.MIN) / KeyClick.STEP - 1,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
        onValueChangeFinished = {
            typing.keyClickPercent = percent
            typing.keyClickVolume = true
        },
    )
}
