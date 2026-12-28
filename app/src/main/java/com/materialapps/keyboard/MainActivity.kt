@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
)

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
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import com.materialapps.keyboard.typing.PackInfo
import com.materialapps.keyboard.typing.PackInstallState
import com.materialapps.keyboard.typing.Spoken
import com.materialapps.keyboard.typing.TypingPackInstaller
import com.materialapps.keyboard.typing.TypingPacks
import com.materialapps.keyboard.typing.TypingPreferences
import com.materialapps.keyboard.typing.systemLocales

/** Setup's remembered choices: the language-pack suggestion dismissed for a language code, so it does not come
 * back on every fresh launch. Nothing else is stored. */
private object SetupPrefs {
    private const val FILE = "setup"
    private const val DISMISSED_PACK = "dismissedLanguagePack"
    fun dismissedPack(context: Context): String? =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(DISMISSED_PACK, null)
    fun dismissPack(context: Context, code: String) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString(DISMISSED_PACK, code).apply()
    }
}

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
        /** The keyboard's Settings tool opens Hex on this page, not Home: [PAGE_KEYBOARD] or [PAGE_LANGUAGES] names it. */
        const val EXTRA_PAGE = "com.materialapps.keyboard.extra.page"
        const val PAGE_KEYBOARD = "keyboard"
        const val PAGE_LANGUAGES = "languages"
    }
    override fun attachBaseContext(newBase: Context) {
        // Android 12L and older: apply the stored in-app language before the activity inflates.
        // Android 13+ applies the platform LocaleManager choice instead.
        super.attachBaseContext(AppLocale.wrap(newBase))
    }
    private val prefs by lazy { getSharedPreferences("setup", MODE_PRIVATE) }
    private val imm by lazy { getSystemService(InputMethodManager::class.java) }
    private var setup by mutableStateOf(Setup())
    // Transient on purpose: setup pages are never stored, so a re-run cannot leave the next launch in setup.
    private var page by mutableIntStateOf(0)
    /** Setup was opened from Home's Run setup again, so Back on its first page returns Home. */
    private var fromHome by mutableStateOf(false)
    /** Page 1 moves on to Try by itself once the keyboard is ready; off when Back returns from Try. */
    private var autoAdvance by mutableStateOf(true)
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
        // The keyboard's Settings tool opens Hex on its Keyboard page for the launch that carried the extra.
        // The task keeps its base intent, so a Recents relaunch still carries it: a restored or history
        // launch ignores it.
        val fromHistory = (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0
        val startPage = if (savedInstanceState == null && !fromHistory) intent.getStringExtra(EXTRA_PAGE) else null
        intent.removeExtra(EXTRA_PAGE)
        for (name in listOf(Settings.Secure.DEFAULT_INPUT_METHOD, Settings.Secure.ENABLED_INPUT_METHODS))
            contentResolver.registerContentObserver(Settings.Secure.getUriFor(name), false, changed)
        refresh()
        // A normal launch opens Home once setup is complete, otherwise setup page 1; only Run setup again
        // (Home's setupPage(1)) enters setup from here on.
        page = if (setup.ready) 3 else 1
        setContent {
            HexTheme {
                BackHandler(page == 2) { go(1) }
                BackHandler(page == 1 && fromHome) { go(3) }
                val motion = MaterialTheme.motionScheme
                val spatial = motion.defaultSpatialSpec<Float>()
                val effects = motion.fastEffectsSpec<Float>()
                Surface(Modifier.fillMaxSize(), color = keyboardPageColor()) {
                    AnimatedContent(
                        targetState = page,
                        transitionSpec = {
                            val forward = targetState > initialState
                            if (forward) {
                                (fadeIn(effects) + scaleIn(spatial, initialScale = 0.94f)) togetherWith
                                    (fadeOut(effects) + scaleOut(spatial, targetScale = 0.98f))
                            } else {
                                (fadeIn(effects) + scaleIn(spatial, initialScale = 0.98f)) togetherWith
                                    (fadeOut(effects) + scaleOut(spatial, targetScale = 0.94f))
                            }
                        },
                        label = "setupRoute",
                        modifier = Modifier.fillMaxSize(),
                    ) { currentPage ->
                        if (currentPage == 3) {
                            HexSettings(setup, typing, { go(it) },
                                { startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) },
                                startPage = startPage)
                        } else {
                            SetupScreen(currentPage, setup, ::go,
                                autoAdvance = autoAdvance,
                                showUp = currentPage == 2 || fromHome,
                                up = { if (currentPage == 2) go(1) else go(3) },
                                enable = { enabling = true; startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) },
                                choose = { imm.showInputMethodPicker() })
                        }
                    }
                }
            }
        }
    }

    private fun go(target: Int) {
        val next = target.coerceIn(1, 3)
        if (next == 1) {
            if (page == 3) { fromHome = true; autoAdvance = true }
            if (page == 2) autoAdvance = false
        } else if (next == 3) {
            fromHome = false
            autoAdvance = false
        }
        page = next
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
private fun SetupScreen(page: Int, setup: Setup, go: (Int) -> Unit, autoAdvance: Boolean,
                        showUp: Boolean, up: () -> Unit, enable: () -> Unit, choose: () -> Unit) {
    var text by remember(page) { mutableStateOf("") }
    val context = LocalContext.current
    val suggestedPack = remember { suggestedLanguagePack(context) }
    // Remembered per language code on this phone, not just for the session.
    var dismissedPack by rememberSaveable { mutableStateOf(SetupPrefs.dismissedPack(context)) }
    val keyboard = LocalSoftwareKeyboardController.current
    val practice = page == 2
    Surface(Modifier.fillMaxSize(), color = keyboardPageColor()) {
        Scaffold(
            containerColor = keyboardPageColor(),
            topBar = {
                TopAppBar(
                    title = {
                        if (practice) {
                            Text(
                                text = stringResource(R.string.setup_try_title),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_keyboard),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(24.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.app_name),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    },
                    navigationIcon = {
                        if (showUp) {
                            IconButton(onClick = up) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_back),
                                    contentDescription = stringResource(R.string.back),
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = keyboardBarColor()),
                )
            },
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
                        .fillMaxHeight()
                        .padding(horizontal = 20.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(top = 12.dp, bottom = 16.dp),
                    ) {
                        if (practice) {
                            Practice(text, { text = it }, setup, choose)
                        } else {
                            // Moves on by itself once the keyboard is ready (also when setup is re-run with it
                            // already enabled); not after Back returns from Try, so Back stays on this page.
                            LaunchedEffect(setup.ready, autoAdvance) {
                                if (autoAdvance && setup.ready) { delay(800); go(2) }
                            }
                            Welcome(setup)
                            suggestedPack?.let { pack ->
                                if (pack.code != dismissedPack) {
                                    Spacer(Modifier.height(16.dp))
                                    LanguagePackSuggestion(pack) {
                                        dismissedPack = pack.code
                                        SetupPrefs.dismissPack(context, pack.code)
                                    }
                                }
                            }
                        }
                    }
                    if (practice) {
                        Button(
                            onClick = { keyboard?.hide(); go(3) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(R.string.setup_done))
                        }
                    } else if (setup.ready) {
                        // Setup already done here: Done leaves for Home, Try it stays as the secondary way in.
                        Column(Modifier.fillMaxWidth()) {
                            Button(
                                onClick = { go(3) },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(stringResource(R.string.setup_done))
                            }
                            Spacer(Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = { go(2) },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(stringResource(R.string.setup_next_try))
                            }
                        }
                    } else {
                        val next = setup.next
                        Button(
                            onClick = {
                                when (next) {
                                    Next.Keyboard -> enable()
                                    Next.Choose -> choose()
                                    Next.Try -> go(2)
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(next.label))
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }
            }
        }
    }
}

@Composable
private fun Welcome(setup: Setup) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(12.dp))
        Box(
            modifier = Modifier
                .size(80.dp)
                .clip(MaterialTheme.shapes.full)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_keyboard),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(40.dp),
            )
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.setup_welcome_title),
            style = MaterialTheme.typography.headlineLargeEmphasized,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(12.dp))
        OnDevice()
    }
    Spacer(Modifier.height(24.dp))
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.contentCard,
        color = keyboardCardColor(),
    ) {
        SetupRow(
            title = stringResource(R.string.setup_keyboard),
            note = stringResource(when {
                setup.chosen -> R.string.setup_keyboard_chosen
                setup.enabled -> R.string.setup_keyboard_enabled
                else -> R.string.setup_keyboard_off
            }),
            ready = setup.chosen,
        )
    }
    // Said before Android's own warning, which every keyboard gets, so it isn't a surprise.
    if (setup.next == Next.Keyboard) {
        Spacer(Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.setup_keyboard_warning),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
    Spacer(Modifier.height(16.dp))
    Text(
        text = stringResource(R.string.about_version, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
}

/** The try page: a field with Material Keyboard up, to type in before choosing it for good. */
@Composable
private fun Practice(text: String, change: (String) -> Unit, setup: Setup, choose: () -> Unit) {
    val keyboard = LocalSoftwareKeyboardController.current
    Spacer(Modifier.height(12.dp))
    Text(
        text = stringResource(R.string.setup_try_detail),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (!setup.chosen) {
        // Nothing to type on yet: ask for Material Keyboard first instead of bringing up whichever keyboard is
        // currently active.
        Spacer(Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.setup_choose_hex_detail),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = choose,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.setup_choose_hex))
        }
    }
    Spacer(Modifier.height(20.dp))
    val focus = remember { FocusRequester() }
    OutlinedTextField(
        value = text,
        onValueChange = change,
        modifier = Modifier.fillMaxWidth().focusRequester(focus),
        enabled = setup.chosen,
        label = { Text(stringResource(R.string.setup_try_label)) },
        placeholder = { Text(stringResource(R.string.setup_try_hint)) },
        minLines = 2,
        maxLines = 4,
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Sentences,
            imeAction = ImeAction.None,
        ),
    )
    val windowFocused = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(setup.chosen, windowFocused) {
        if (setup.chosen && windowFocused) { focus.requestFocus(); keyboard?.show() }
    }
}

/** The first downloadable pack matching the phone's system languages, unless it is already installed. */
private fun suggestedLanguagePack(context: Context): PackInfo? {
    for (locale in systemLocales(context)) {
        val language = Spoken.matching(locale.language)?.takeIf { it.hasModel && it != Spoken.English } ?: continue
        val pack = TypingPacks.info(context, language.layoutCode) ?: continue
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
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.contentCard,
        colors = CardDefaults.cardColors(containerColor = keyboardCardColor()),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            if (state == PackInstallState.Installed) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(R.drawable.ic_check), null, Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.setup_language_pack_installed, name),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            } else {
                Text(
                    text = stringResource(R.string.setup_language_pack_title, name),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.setup_language_pack_detail, size),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (state is PackInstallState.Downloading) {
                    val total = if (state.total > 0) state.total else pack.sizeBytes
                    val fraction = (state.bytes.toFloat() / total).coerceIn(0f, 1f)
                    val percent = ((state.bytes * 100) / total).toInt().coerceIn(0, 100)
                    Spacer(Modifier.height(10.dp))
                    LinearProgressIndicator(
                        progress = { fraction },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.languages_downloading, percent),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (state is PackInstallState.Error) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.languages_download_failed),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(8.dp))
                // Wraps at 320dp or large fonts instead of clipping a translated button label.
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (state is PackInstallState.Downloading) {
                        TextButton(onClick = { TypingPackInstaller.cancel(pack.code) }) {
                            Text(stringResource(R.string.languages_cancel))
                        }
                    } else {
                        TextButton(onClick = onDismiss) {
                            Text(stringResource(R.string.setup_language_pack_not_now))
                        }
                        Button(onClick = { TypingPackInstaller.install(context, pack) }) {
                            Text(stringResource(
                                if (state is PackInstallState.Error) R.string.languages_retry
                                else R.string.languages_download,
                            ))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SetupRow(title: String, note: String, ready: Boolean) {
    ListItem(
        leadingContent = {
            Icon(
                painter = painterResource(R.drawable.ic_keyboard),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        headlineContent = { Text(title) },
        supportingContent = { Text(note) },
        trailingContent = if (ready) {
            {
                Text(
                    text = stringResource(R.string.setup_ready),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        } else {
            null
        },
    )
}

/** "100% on device", as the welcome page had it. */
@Composable
private fun OnDevice() {
    Surface(
        shape = MaterialTheme.shapes.full,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(R.drawable.ic_lock), null, Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.setup_on_device), style = MaterialTheme.typography.labelMedium)
        }
    }
}
