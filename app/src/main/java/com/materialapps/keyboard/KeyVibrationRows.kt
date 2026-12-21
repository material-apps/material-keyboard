package com.materialapps.keyboard

import android.os.Build
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import com.materialapps.keyboard.keyboard.KeyVibration
import com.materialapps.keyboard.keyboard.Tap
import com.materialapps.keyboard.keyboard.tap
import com.materialapps.keyboard.typing.TypingPreferences

/** Labs › Keyboard › Keypress vibration strength (#3319), inside the Keyboard group's card: the toggle and, while it is
 * on, a 5–100% slider that taps at the strength shown as it moves, through the keys' own gate (Hex's Haptics switch,
 * then Android's touch feedback and Do Not Disturb). A phone without amplitude control gets a note instead: its keys
 * keep the default tap. Off, typing taps are exactly as before. */
@Composable
internal fun KeyVibrationRows(typing: TypingPreferences, revision: Int) {
    val context = LocalContext.current
    val on = remember(revision) { typing.keyVibration }
    // Saved when the drag ends, so the settings listener doesn't recompose the page at every step.
    var percent by remember(revision) { mutableIntStateOf(typing.keyVibrationPercent) }
    val scales = remember {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        else @Suppress("DEPRECATION") context.getSystemService(Vibrator::class.java)
        vibrator?.hasAmplitudeControl() == true
    }
    ListItem(
        modifier = Modifier.toggleable(value = on, role = Role.Switch) { typing.keyVibration = it },
        headlineContent = { Text(stringResource(R.string.key_vibration)) },
        supportingContent = { Text(stringResource(R.string.key_vibration_detail)) },
        trailingContent = { Switch(checked = on, onCheckedChange = null) },
    )
    if (!on) return
    if (!scales) {
        Text(
            text = stringResource(R.string.key_vibration_unsupported),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
        )
        return
    }
    val name = stringResource(R.string.key_vibration)
    val shown = stringResource(R.string.key_vibration_percent, percent)
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) {
        Row(Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Slider(
                value = percent.toFloat(),
                onValueChange = { v ->
                    val p = KeyVibration.clamp((v / KeyVibration.STEP).roundToInt() * KeyVibration.STEP)
                    if (p != percent) { percent = p; tap(context, typing.haptics, Tap.Press, p) }
                },
                onValueChangeFinished = { typing.keyVibrationPercent = percent },
                valueRange = KeyVibration.MIN.toFloat()..KeyVibration.MAX.toFloat(),
                steps = (KeyVibration.MAX - KeyVibration.MIN) / KeyVibration.STEP - 1,
                modifier = Modifier.weight(1f).semantics {
                    contentDescription = name
                    stateDescription = shown
                },
            )
            Text(
                text = shown,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.widthIn(min = 44.dp),
            )
        }
    }
}
