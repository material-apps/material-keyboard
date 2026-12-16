package com.materialapps.keyboard

import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.format.Formatter
import android.view.inputmethod.InputMethodManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import com.materialapps.keyboard.typing.PackInfo
import com.materialapps.keyboard.typing.PackInstallState
import com.materialapps.keyboard.typing.Spoken
import com.materialapps.keyboard.typing.TypingPackInstaller
import com.materialapps.keyboard.typing.TypingPacks
import com.materialapps.keyboard.typing.TypingPreferences
import com.materialapps.keyboard.typing.systemLocales

internal data class Setup(val enabled: Boolean = false, val chosen: Boolean = false) {
    val ready get() = enabled && chosen
    /** Setup's one button: the next step Android needs a person for, in order, so a step already done is skipped. */
    val next get() = when {
        !enabled -> Next.Keyboard
        !chosen -> Next.Choose
        else -> Next.Try
    }
}
internal enum class Next(val label: Int) {
    Keyboard(R.string.setup_next_keyboard), Choose(R.string.setup_next_choose), Try(R.string.setup_next_try)
}

class MainActivity : ComponentActivity() {
    companion object {
        /** The keyboard's Settings tool opens Hex on this page, not Home: [PAGE_KEYBOARD] names it. */
        const val EXTRA_PAGE = "com.materialapps.keyboard.extra.page"
        const val PAGE_KEYBOARD = "keyboard"
    }
    override fun attachBaseContext(newBase: Context) {
        // Android 12L and older: apply the stored in-app language before the activity inflates.
        // Android 13+ applies the platform LocaleManager choice instead.
        super.attachBaseContext(AppLocale.wrap(newBase))
    }
    private val prefs by lazy { getSharedPreferences("setup", MODE_PRIVATE) }
    private val imm by lazy { getSystemService(InputMethodManager::class.java) }
    private var setup by mutableStateOf(Setup())
    private var page by mutableIntStateOf(0)
    private val typing by lazy { TypingPreferences(this) }
    private var enabling: Boolean
        get() = prefs.getBoolean("enabling", false)
        set(value) { prefs.edit().putBoolean("enabling", value).apply() }
    private val changed = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) = refresh()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Setup is page 1 and its try page 2 (page 0, the welcome before them, is now part of page 1); Home is 3.
        page = prefs.getInt("page", 1).coerceIn(1, 3)
        // The keyboard's Settings tool opens Hex on its Keyboard page for the launch that carried the extra.
        // The task keeps its base intent, so a Recents relaunch still carries it: a restored or history
        // launch ignores it.
        val fromHistory = (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0
        val startPage = if (savedInstanceState == null && !fromHistory) intent.getStringExtra(EXTRA_PAGE) else null
        intent.removeExtra(EXTRA_PAGE)
        for (name in listOf(Settings.Secure.DEFAULT_INPUT_METHOD, Settings.Secure.ENABLED_INPUT_METHODS))
            contentResolver.registerContentObserver(Settings.Secure.getUriFor(name), false, changed)
        refresh()
        setContent {
            HexTheme {
                BackHandler(page == 2) { go(1) }
                BackHandler(page == 1 && setup.ready) { go(3) }
                if (page == 3) HexSettings(setup, typing, { go(it) },
                    { startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) },
                    startPage = startPage)
                else SetupScreen(page, setup, ::go,
                    enable = { enabling = true; startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) },
                    choose = { imm.showInputMethodPicker() })
            }
        }
    }

    private fun go(target: Int) {
        val next = target.coerceIn(1, 3)
        page = next
        prefs.edit().putInt("page", next).apply()
    }
    private fun refresh() {
        val id = imm.enabledInputMethodList.firstOrNull { it.packageName == packageName }?.id
        val selected = Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
        setup = Setup(id != null, id != null && id == selected)
    }

    override fun onResume() {
        super.onResume(); refresh()
    }
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus) return
        refresh()
        // Android asks for two steps (turn Hex on, then pick it); this saves the second tap. Android only shows
        // the picker to the window it already treats as focused, which it learns just after this call.
        if (enabling && page == 1) {
            enabling = false
            if (setup.enabled && !setup.chosen) window.decorView.postDelayed({
                if (hasWindowFocus() && page == 1 && !setup.chosen) imm.showInputMethodPicker()
            }, 300)
        }
    }
    override fun onDestroy() { contentResolver.unregisterContentObserver(changed); super.onDestroy() }
}

@Composable
private fun SetupScreen(page: Int, setup: Setup, go: (Int) -> Unit, enable: () -> Unit, choose: () -> Unit) {
    val context = LocalContext.current
    val suggestedPack = remember { suggestedLanguagePack(context) }
    var dismissedPack by rememberSaveable { mutableStateOf(false) }
    var text by remember(page) { mutableStateOf("") }
    val keyboard = LocalSoftwareKeyboardController.current
    Surface(Modifier.fillMaxSize()) {
        Box(Modifier.safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 520.dp).fillMaxWidth().fillMaxHeight().padding(horizontal = 24.dp)) {
                Row(Modifier.fillMaxWidth().heightIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (page == 2) IconButton(onClick = { go(1) }) {
                        Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back))
                    } else {
                        Icon(painterResource(R.drawable.ic_keyboard), null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleLarge)
                    }
                }
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
                    if (page == 2) Practice(text, { text = it }, setup, choose)
                    else {
                        // Moves on by itself once the last step is done here, as iPhone Hex's setup does
                        // (not when Back returns to a page that was already done).
                        var wasReady by remember { mutableStateOf(setup.ready) }
                        LaunchedEffect(setup.ready) {
                            if (setup.ready && !wasReady) { delay(800); go(2) }
                            wasReady = setup.ready
                        }
                        Spacer(Modifier.height(20.dp))
                        OnDevice()
                        Spacer(Modifier.height(16.dp))
                        Heading(stringResource(R.string.setup_welcome_title))
                        Spacer(Modifier.height(24.dp))
                        Card {
                            SetupRow(stringResource(R.string.setup_keyboard), stringResource(when {
                                setup.chosen -> R.string.setup_keyboard_chosen
                                setup.enabled -> R.string.setup_keyboard_enabled
                                else -> R.string.setup_keyboard_off
                            }), setup.chosen)
                        }
                        // Said before Android's own warning, which every keyboard gets, so it isn't a surprise.
                        if (setup.next == Next.Keyboard) Detail(stringResource(R.string.setup_keyboard_warning))
                        suggestedPack?.let { pack ->
                            if (!dismissedPack) {
                                Spacer(Modifier.height(16.dp))
                                LanguagePackSuggestion(pack) { dismissedPack = true }
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                    }
                }
                if (page == 2 && text.isBlank()) {
                    TextButton(onClick = { keyboard?.hide(); go(3) }, modifier = Modifier.align(Alignment.End)) {
                        Text(stringResource(R.string.setup_skip))
                    }
                } else {
                    val next = setup.next
                    Button(onClick = {
                        if (page == 2) { keyboard?.hide(); go(3) }
                        else {
                            when (next) {
                                Next.Keyboard -> enable()
                                Next.Choose -> choose()
                                Next.Try -> go(2)
                            }
                        }
                    }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(if (page == 2) R.string.setup_done else next.label))
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

/** The try page: a field with Hex's keyboard up, to type in before choosing it for good. */
@Composable
private fun Practice(text: String, change: (String) -> Unit, setup: Setup, choose: () -> Unit) {
    val keyboard = LocalSoftwareKeyboardController.current
    Spacer(Modifier.height(16.dp))
    Heading(stringResource(R.string.setup_try_title))
    Detail(stringResource(R.string.setup_try_detail))
    Spacer(Modifier.height(20.dp))
    val focus = remember { FocusRequester() }
    OutlinedTextField(value = text, onValueChange = change,
        modifier = Modifier.fillMaxWidth().focusRequester(focus),
        placeholder = { Text(stringResource(R.string.setup_try_hint)) }, minLines = 2, maxLines = 4,
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.None))
    val windowFocused = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(windowFocused) {
        if (windowFocused) { focus.requestFocus(); keyboard?.show() }
    }
    if (!setup.chosen) TextButton(onClick = choose) { Text(stringResource(R.string.setup_choose_hex)) }
}

@Composable private fun Heading(text: String) =
    Text(text, style = MaterialTheme.typography.headlineLargeEmphasized)

@Composable private fun Detail(text: String) {
    Spacer(Modifier.height(10.dp))
    Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
}

@Composable
private fun SetupRow(title: String, note: String, ready: Boolean) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(note) },
        trailingContent = if (ready) {
            {
                Text(
                    stringResource(R.string.setup_ready),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        } else null,
    )
}

/** The first pack matching the phone's system languages, unless it is already installed. */
private fun suggestedLanguagePack(context: Context): PackInfo? {
    for (locale in systemLocales(context)) {
        val code = when (locale.language) {
            "es", "de", "fr", "it", "pt", "id", "nl", "pl", "vi", "ru", "tr", "ar", "hi", "bn", "ur" -> locale.language
            "nb", "no", "nn" -> "nb"
            else -> continue
        }
        val pack = TypingPacks.info(context, code) ?: continue
        return pack.takeIf { !TypingPacks.isInstalled(context, it.code) }
    }
    return null
}

@Composable
private fun LanguagePackSuggestion(pack: PackInfo, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val state = TypingPackInstaller.state(context, pack.code)
    val name = Spoken.matching(pack.code)?.label ?: pack.name
    val size = Formatter.formatShortFileSize(context, pack.sizeBytes)
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            if (state == PackInstallState.Installed) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(R.drawable.ic_check), null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.setup_language_pack_installed, name),
                        style = MaterialTheme.typography.titleMedium)
                }
            } else {
                Text(stringResource(R.string.setup_language_pack_title, name),
                    style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(stringResource(R.string.setup_language_pack_detail, size),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium)
                if (state is PackInstallState.Downloading) {
                    val total = if (state.total > 0) state.total else pack.sizeBytes
                    val fraction = (state.bytes.toFloat() / total).coerceIn(0f, 1f)
                    Spacer(Modifier.height(10.dp))
                    LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(4.dp))
                    val pct = ((state.bytes * 100) / total).toInt().coerceIn(0, 100)
                    Text(stringResource(R.string.languages_downloading, pct),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall)
                }
                if (state is PackInstallState.Error) {
                    Spacer(Modifier.height(4.dp))
                    Text(stringResource(R.string.languages_download_failed),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall)
                }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically) {
                    if (state is PackInstallState.Downloading) {
                        TextButton(onClick = { TypingPackInstaller.cancel(pack.code) }) {
                            Text(stringResource(R.string.languages_cancel))
                        }
                    } else {
                        TextButton(onClick = onDismiss) { Text(stringResource(R.string.setup_language_pack_not_now)) }
                        Spacer(Modifier.width(8.dp))
                        Button(onClick = { TypingPackInstaller.install(context, pack) }) {
                            Text(stringResource(if (state is PackInstallState.Error) R.string.languages_retry else R.string.languages_download))
                        }
                    }
                }
            }
        }
    }
}

/** "100% on device", as the welcome page had it. */
@Composable private fun OnDevice() {
    Surface(
        shape = MaterialTheme.shapes.full,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.ic_lock), null, Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.setup_on_device), style = MaterialTheme.typography.labelMedium)
        }
    }
}
