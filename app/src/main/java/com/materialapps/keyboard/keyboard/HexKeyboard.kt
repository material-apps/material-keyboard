package com.materialapps.keyboard.keyboard

import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.res.Configuration
import android.database.ContentObserver
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.SystemClock
import android.os.Looper
import android.provider.Settings
import android.provider.UserDictionary
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import android.inputmethodservice.InputMethodService
import android.util.Size
import android.util.TypedValue
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsetsController
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InlineSuggestionsRequest
import android.view.inputmethod.InlineSuggestionsResponse
import android.widget.inline.InlinePresentationSpec
import androidx.autofill.inline.UiVersions
import androidx.autofill.inline.common.TextViewStyle
import androidx.autofill.inline.common.ViewStyle
import androidx.autofill.inline.v1.InlineSuggestionUi
import kotlin.math.roundToInt
import com.materialapps.keyboard.AppLocale
import com.materialapps.keyboard.MainActivity
import com.materialapps.keyboard.R
import com.materialapps.keyboard.ThemePreferences
import com.materialapps.keyboard.typing.Spoken
import com.materialapps.keyboard.typing.resolveLayout
import com.materialapps.keyboard.typing.swipeUnreadableIn
import com.materialapps.keyboard.typing.systemLocales
import com.materialapps.keyboard.typing.typingLayout
import com.materialapps.keyboard.typing.AdaptiveTouchStore
import com.materialapps.keyboard.typing.FastTaps
import com.materialapps.keyboard.typing.ImportedWords
import com.materialapps.keyboard.typing.PersonalDictionary
import com.materialapps.keyboard.typing.PersonalWords
import com.materialapps.keyboard.typing.SpatialDecoder
import com.materialapps.keyboard.typing.TypingModel
import com.materialapps.keyboard.typing.TypingPacks
import com.materialapps.keyboard.typing.TypingPreferences
import com.materialapps.keyboard.typing.WordChars

/** The input method: the editor's lifecycle, the views and typing. Typing lives in [KeyboardEngine]. */
class HexKeyboard : InputMethodService() {
    private var view: KeyboardView? = null
    internal val feedback by lazy { TypingPreferences(this) }
    /** The layout the keys draw, resolved among the enabled languages ([resolveLayout]): the pinned one
     * when it is enabled and available, else the phone's first enabled available language, else the first
     * enabled available one, else English. Languages other than English are available only once their pack
     * is installed. */
    internal val layoutLanguage: Spoken
        get() {
            val available = Spoken.available().filter { TypingPacks.available(this, it) }
            return resolveLayout(
                systemLocales(this).map { it.language },
                feedback.layout,
                feedback.effectiveEnabledLayouts(available),
            ) { it in available }
        }
    /** The keys' typing model, or none when the layout has no model of its own yet: its letters type as tapped,
     * with no next words or autocorrections for its text. */
    internal val typingLanguage get() = typingLayout(layoutLanguage)?.layoutCode
    /** A pack was installed or deleted: drop its cached decoder and refresh a live keyboard and open chooser. */
    private fun onLanguagePacksChanged(code: String) {
        engine.languagePackChanged(code)
        view?.languageChooserChanged()
        if (isInputViewShown) { engine.configureTyping(); view?.status(idleHint()) }
    }
    // Android's personal dictionary is read off the main thread, and again whenever it changes.
    private val words = ThreadPoolExecutor(1, 1, 0L, TimeUnit.MILLISECONDS, LinkedBlockingQueue(),
        { Thread(it, "Hex personal words") }, ThreadPoolExecutor.DiscardPolicy())
    private val dictionaryChanged = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            engine.personalWordsChanged()
            // Labs › Keyboard › Learn new words: once the dictionary is read back (the reloads above run first on the
            // same thread), what it holds decides; a word removed in Android's settings can be learned again.
            words.execute { added.clear() }
        }
    }
    internal val engine by lazy {
        KeyboardEngine(InputConnectionTarget(this), feedback, { layoutLanguage }, { typingLanguage },
            { SpatialDecoder(if (it == Spoken.English.layoutCode) TypingModel.sharedAsset(assets, it)
                else TypingModel.sharedInstalled(assets, TypingPacks.installedDir(this, it), it)) },
            readPersonal = { PersonalWords.read(contentResolver, it, if (feedback.importedWords) ImportedWords.read(this) else emptyList()) },
            background = words,
            emoji = EmojiWords(assets, words),
            adaptiveTouch = { if (feedback.adaptiveTouch) AdaptiveTouchStore.get(this) else null },
            fastTaps = { if (feedback.fastTaps) FastTaps(feedback.fastTapsGain) { feedback.fastTapsGain = it } else null },
            swipeUnavailable = ::swipeUnavailable,
            learnWord = ::learnWord)
    }
    /** Labs › Keyboard › Emoji search's index, read the first time a search opens. */
    internal val emojiSearchIndex by lazy { EmojiSearchIndex(assets, words) }
    /** Settings › Theme or Keyboard › Keyboard theme changed (mode, Dynamic colour, seed or the keyboard theme):
     * the keyboard is built again in the new palette, and the navigation bar matches it. */
    private val themeChanged = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == ThemePreferences.KEY_THEME || key == ThemePreferences.KEY_DYNAMIC ||
            key == ThemePreferences.KEY_SEED || key == ThemePreferences.KEY_KEYBOARD_THEME) retheme()
    }
    /** The phone's night mode as last seen, so a night switch rebuilds the keyboard in the new palette. */
    private var nightMode = false
    /** The orientation the live view was built in: rotating rebuilds it so sizes follow the new configuration. */
    private var orientation = 0
    private val typingChanged = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == TypingPreferences.SUGGEST_SWEAR_WORDS) engine.swearWordsChanged()
        if (key == TypingPreferences.KEY_COLORS || key == TypingPreferences.KEY_COLOR) recolor()
        if (key == TypingPreferences.NUMBER_ROW) engine.numberRowChanged()
        if (key == TypingPreferences.LAYOUT || key == TypingPreferences.ENABLED_LAYOUTS) layoutChanged()
        if (key == TypingPreferences.ACTION_BAR_LEFT) view?.refreshStripSides()
        if (key == TypingPreferences.ACTION_BAR_MODE) view?.refreshActionBarPlacement()
        if (key == TypingPreferences.ONE_HANDED || key == TypingPreferences.ONE_HANDED_LEFT) view?.applyOneHanded()
        if (key == TypingPreferences.ACTION_UNDO || key == TypingPreferences.ACTION_REDO ||
            key == TypingPreferences.ACTION_SELECT_ALL || key == TypingPreferences.ACTION_COPY ||
            key == TypingPreferences.ACTION_PASTE || key == TypingPreferences.ACTION_CLIPBOARD ||
            key == TypingPreferences.ACTION_ONE_HANDED ||
            key == TypingPreferences.ACTION_SETTINGS || key == TypingPreferences.ACTION_ORDER) {
            view?.refreshActionBar()
            watchClipboard()
        }
        if (key == TypingPreferences.SWIFTKEY_LAYOUT) engine.swiftKeyLayoutChanged()
        if (key == TypingPreferences.COMPACT_GERMAN) engine.compactGermanChanged()
        if (key == TypingPreferences.LOCAL_CURRENCY) engine.localCurrencyChanged()
        if (key == TypingPreferences.EMOJI_SUGGESTIONS) engine.emojiSuggestionsChanged()
        if (key == TypingPreferences.SUGGESTIONS) engine.suggestionsChanged()
        if (key == TypingPreferences.KEYBOARD_TOOLS) { engine.keyboardToolsChanged(); watchClipboard() }
        if (key == TypingPreferences.TOOLS_BETWEEN_WORDS) engine.keyboardToolsChanged()
        if (key == TypingPreferences.PASSWORD_MANAGER_SUGGESTIONS) clearInline()
        if (key == TypingPreferences.HEIGHT) resize()
        if (key == TypingPreferences.ADAPTIVE_TOUCH) engine.adaptiveTouchChanged()
        if (key == TypingPreferences.FAST_TAPS) engine.fastTapsChanged()
        if (key == TypingPreferences.FAST_TAPS_GAIN) engine.fastTapsGainChanged(feedback.fastTapsGain)
        if (key == TypingPreferences.LETTER_SPACES) engine.letterSpacesChanged()
        if (key == TypingPreferences.SHIFTED_WORDS) engine.shiftedWordsChanged()
        if (key == TypingPreferences.USE_IMPORTED_WORDS || key == TypingPreferences.IMPORTED_WORDS) engine.personalWordsChanged()
        if (key == TypingPreferences.CLIPBOARD_HISTORY) clipKeeper.sync()
        if (key == TypingPreferences.CLIPBOARD_RETENTION) {
            ClipboardHistory.lifetimeMs = feedback.clipboardRetention.ms
            expireClips()
            view?.clipboardChanged()
        }
        if (key == TypingPreferences.OFFER_COPIED || key == TypingPreferences.CLIPBOARD_HISTORY) view?.toolsChanged()
    }
    // The strip's Paste tool (Labs › Keyboard › Keyboard tools) and the Action Bar's Paste tool follow the
    // clipboard: the listener exists while the input view is shown and either the lab or the Action Bar Paste
    // tool is enabled.
    private val clipboard by lazy { getSystemService(ClipboardManager::class.java) }
    @Volatile private var hasClip = false
    private val clipboardChanged = ClipboardManager.OnPrimaryClipChangedListener {
        hasClip = clipboard?.hasPrimaryClip() == true
        engine.clipboardChanged()
    }
    private var viewing = false
    private var watchingClipboard = false
    /** Labs › Keyboard › Hardware keyboard: the view built is the strip without keys (or would be if it were built). */
    private var compactShown = false
    /** The keys Hex took in [onKeyDown], so their lift goes with them. */
    private val taken = HashSet<Int>()
    private fun watchClipboard() {
        // The Action Bar's Paste tool follows the primary clipboard too (not only the Keyboard tools lab).
        val watch = viewing && (feedback.keyboardTools || feedback.actionPaste)
        if (watch == watchingClipboard) return
        watchingClipboard = watch
        if (watch) {
            hasClip = clipboard?.hasPrimaryClip() == true
            clipboard?.addPrimaryClipChangedListener(clipboardChanged)
        } else clipboard?.removePrimaryClipChangedListener(clipboardChanged)
    }
    internal fun hasClipboard(): Boolean {
        if (!watchingClipboard) hasClip = clipboard?.hasPrimaryClip() == true
        return hasClip
    }
    internal val previewAllowed get() = !engine.secure

    // Labs › Keyboard › Clipboard history: while the lab is on, every copy is looked at as Android announces it,
    // with the keyboard shown or not (Android lets the default keyboard read the clipboard and shows it no notice).
    // Off, the listener is gone and nothing is read.
    private val clipCopied: ClipboardManager.OnPrimaryClipChangedListener =
        ClipboardManager.OnPrimaryClipChangedListener { clipKeeper.copied() }
    private val clipKeeper: ClipboardKeeper = ClipboardKeeper(enabled = { feedback.clipboardHistory },
        listen = { on -> if (on) clipboard.addPrimaryClipChangedListener(clipCopied) else clipboard.removePrimaryClipChangedListener(clipCopied) },
        read = ::keepClip, forget = { ClipboardHistory.deleteAll(this) })
    /** A field is open: copies made in a password field, or one that asks not to be learned from, are not kept. */
    private var inField = false
    private fun keepClip() = ClipboardHistory.copied(this, clipboard.primaryClipDescription, { clipboard.primaryClip },
        secureField = inField && engine.secure, noLearning = inField && !engine.learnsTyping)
    // Expired texts leave the file when they expire, not when someone next looks: a timer for the earliest expiry while
    // this process lives (none while nothing unpinned is kept), and a purge as the keyboard starts and each time it
    // shows. The timer counts only while the phone is awake and never sees a clock moved on, so the screen coming on and
    // a clock change purge too, listened for only while a text waits to expire. No alarm, no permission, nothing that
    // keeps Hex running; if Android has stopped Hex, the next start purges.
    private val expiry = Handler(Looper.getMainLooper())
    private val main = Handler(Looper.getMainLooper())
    private val expire = Runnable { expireClips() }
    private val wakeOrClock = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = expireClips()
    }
    private var awaitingExpiry = false
    private fun expireClips() {
        expiry.removeCallbacks(expire)
        val next = if (feedback.clipboardHistory) ClipboardHistory.purge(this) else null
        if (next != null) expiry.postDelayed(expire, (next - System.currentTimeMillis()).coerceAtLeast(0))
        awaitExpiry(next != null)
        // Labs › Keyboard › Offer what I just copied: a new copy, or one gone, shows in an open strip at once.
        if (feedback.offerCopied) view?.toolsChanged()
    }
    private fun awaitExpiry(await: Boolean) {
        if (await == awaitingExpiry) return
        awaitingExpiry = await
        if (!await) return unregisterReceiver(wakeOrClock)
        val filter = IntentFilter(Intent.ACTION_SCREEN_ON).apply { addAction(Intent.ACTION_TIME_CHANGED) }
        // Registered directly, not through ContextCompat: before Android 13 that needs the
        // DYNAMIC_RECEIVER_NOT_EXPORTED permission the manifest removes, and throws without it. Both actions are
        // protected system broadcasts, so no other app can send them on Android 12 either.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) registerReceiver(wakeOrClock, filter, RECEIVER_NOT_EXPORTED)
        else registerReceiver(wakeOrClock, filter)
    }
    /** A text from the Hex menu's Clipboard page goes in as typed; never in a password field. */
    internal fun pasteCopied(text: String) {
        if (engine.secure) return
        engine.paste(text)
    }

    override fun attachBaseContext(newBase: Context) {
        // Android 12L and older: the IME service resolves its resources in the app language too.
        super.attachBaseContext(AppLocale.wrap(newBase))
    }

    override fun onCreate() {
        setTheme(R.style.HexIme)
        super.onCreate()
        active = this
        getSharedPreferences("typing", MODE_PRIVATE).registerOnSharedPreferenceChangeListener(typingChanged)
        getSharedPreferences(ThemePreferences.STORE, MODE_PRIVATE).registerOnSharedPreferenceChangeListener(themeChanged)
        nightMode = KeyboardPalettes.systemDark(this)
        orientation = resources.configuration.orientation
        contentResolver.registerContentObserver(UserDictionary.Words.CONTENT_URI, true, dictionaryChanged)
        ClipboardHistory.lifetimeMs = feedback.clipboardRetention.ms
        clipKeeper.sync()
        ClipboardHistory.changed = { expiry.post(expire) }
        expireClips()
    }
    override fun onEvaluateFullscreenMode() = false
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val night = (newConfig.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val nightChanged = night != nightMode
        nightMode = night
        // The live views read the orientation when built (strip height, key rows, emoji sizing): rotating rebuilds
        // them so the keyboard open across a rotation follows the new configuration.
        val orientationChanged = newConfig.orientation != orientation
        orientation = newConfig.orientation
        matchNavigationBar()
        // One-handed mode works in portrait only: rotating to landscape leaves it and persists the switch off,
        // so Settings reflects it; rotating back to portrait does not restore it.
        if (leavesOneHanded(newConfig.orientation) && feedback.oneHanded) feedback.oneHanded = false
        // A keyboard attached or folded away, Android's "Show on-screen keyboard" changed, or the phone rotated:
        // the strip, the keys or their orientation-dependent sizes.
        view?.applyOneHanded()
        if (view != null && (compactShown != hardwareStrip() || orientationChanged)) rebuildView()
        // The phone switched between day and night: the keyboard palette (the App palette following the system,
        // or an independent Light/Dark/Black palette) changes with it, once the new configuration has settled.
        else if (view != null && nightChanged) view?.post { retheme() }
    }

    /** The strip and the keys swapped while the same field stays open ([KeyboardView] built again at once). */
    private fun rebuildView() {
        val old = view ?: return
        old.cancelGestures(); old.reset()
        setInputView(inputView())
        if (!isInputViewShown) return
        engine.configureTyping(keepWord = true); view?.status(idleHint())
        viewing = true; watchClipboard()
    }

    /** The palette the keyboard draws in now: the app theme's Material You palette, or the keyboard's own
     * Light/Dark/Black neutral palette. */
    private fun currentPalette(): KeyboardPalette = KeyboardPalettes.resolve(this)

    /** HexIme's navigation bar colour and icon tint reach the window once, in the light or dark mode it was made in;
     * the keys follow a later switch, so the bar under them (Android's back and switcher) is set again to match
     * the current palette. */
    private fun matchNavigationBar(palette: KeyboardPalette = currentPalette()) {
        val w = window?.window ?: return
        // The window behind the keyboard follows the palette too (true black in Black mode), not only the
        // system-night HexIme windowBackground, so the area behind the navigation bar and any resize gap matches.
        w.setBackgroundDrawable(ColorDrawable(palette.keyboard))
        @Suppress("DEPRECATION") // Still the colour Android draws under the IME's back and switcher buttons.
        w.navigationBarColor = palette.keyboard
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val light = WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            w.insetsController?.setSystemBarsAppearance(if (palette.lightBars) light else 0, light)
        } else {
            @Suppress("DEPRECATION")
            val flags = w.decorView.systemUiVisibility
            @Suppress("DEPRECATION")
            w.decorView.systemUiVisibility = if (palette.lightBars)
                flags or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
            else flags and View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR.inv()
        }
    }
    override fun onCreateInputView(): View = inputView()

    /** Labs › Keyboard › Hardware keyboard: Android hides the whole input view (mic and strip included) while a
     * physical keyboard is attached, so Hex answers with its strip instead. Any other case is Android's to decide. */
    override fun onEvaluateInputViewShown(): Boolean = hardwareStrip() || super.onEvaluateInputViewShown()

    /** The same for Android's own second check: without it the keys stay hidden even when the input view says it
     * wants to show (the "Show on-screen keyboard" setting is off while a keyboard is attached). */
    override fun onShowInputRequested(flags: Int, configChange: Boolean): Boolean =
        hardwareStrip() || super.onShowInputRequested(flags, configChange)

    /** Whether the showing is Labs › Keyboard › Hardware keyboard's strip: the lab is on, a Bluetooth or USB keyboard
     * is attached, and the person has not asked Android to keep the on-screen keyboard up with it. */
    internal fun hardwareStrip(): Boolean = HardwareKeyboard.strip(feedback.hardwareKeyboard,
        resources.configuration.keyboard, resources.configuration.hardKeyboardHidden, showImeWithHardKeyboard())

    /** Android's "Show on-screen keyboard" while a physical keyboard is attached: on, the keys are the person's own
     * choice and Hex only reads what is typed. Some makers keep this in their own settings; a read that fails is the
     * off Hex needs. */
    private fun showImeWithHardKeyboard(): Boolean = try {
        // Settings.Secure.SHOW_IME_WITH_HARD_KEYBOARD, which the public SDK doesn't expose.
        Settings.Secure.getInt(contentResolver, "show_ime_with_hard_keyboard", 0) == 1
    } catch (_: RuntimeException) {
        false
    }

    /** The full keyboard, or the hardware strip without keys while a physical keyboard is attached. */
    private fun inputView(): View {
        val compact = hardwareStrip()
        compactShown = compact
        return KeyboardView(this, this, compact, currentPalette()).also {
            it.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) = Unit
                override fun onViewDetachedFromWindow(v: View) { viewing = false; watchClipboard() }
            })
            view = it; engine.surface = it
        }
    }

    /** Labs › Keyboard › Key colors changed (tried in Hex's own settings, the keyboard may be showing): the keys are
     * built again in the new colours. */
    private fun recolor() = refreshAppearance()

    /** Settings › Theme or Keyboard › Keyboard theme changed: the keyboard is built again in the new palette. */
    private fun retheme() = refreshAppearance()

    /** The keys' colours (key color or palette) differ from the live view: build it again in the current colours. */
    private fun refreshAppearance() {
        val old = view ?: return
        if (old.colored(feedback.drawnKeyColor, currentPalette())) return
        old.cancelGestures(); old.reset()
        setInputView(inputView())
        matchNavigationBar()
        if (!isInputViewShown) return
        engine.configureTyping(keepWord = true); view?.status(idleHint())
        viewing = true; watchClipboard()
    }

    /** The field's type as Hex last started in it: an app can change it in place (restarting the same box). */
    private var fieldType = 0 to 0
    private var typeChanged = false
    override fun onStartInput(attribute: EditorInfo, restarting: Boolean) {
        super.onStartInput(attribute, restarting)
        typeChanged = restarting && fieldType != attribute.inputType to attribute.imeOptions
        fieldType = attribute.inputType to attribute.imeOptions
        engine.startInput(attribute)
        inField = true
    }
    override fun onStartInputView(info: EditorInfo, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        val palette = currentPalette()
        matchNavigationBar(palette)
        ClipboardHistory.lifetimeMs = feedback.clipboardRetention.ms
        expireClips()
        // Settings › Keyboard › Height, Labs › Keyboard › Key colors or Settings › Theme changed while a dictation
        // ran: the new keys now, before they show. Labs › Keyboard › Hardware keyboard's lab may have changed too:
        // the strip or the keys.
        if (view?.sized(feedback.height) == false || view?.colored(feedback.drawnKeyColor, palette) == false ||
            (view != null && view?.compact != hardwareStrip())) setInputView(inputView())
        view?.cancelGestures()
        // Another type in the same box: back to its keys, as a new field opens (configureTyping draws them).
        if (typeChanged) view?.closeMenu(configure = false)
        engine.configureTyping()
        view?.status(idleHint())
        viewing = true
        watchClipboard()
    }
    override fun onUpdateSelection(oldSelStart: Int, oldSelEnd: Int, newSelStart: Int, newSelEnd: Int,
                                   candidatesStart: Int, candidatesEnd: Int) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        engine.updateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd)
        // Copy availability and the strip's Undo chip follow the selection.
        view?.toolsChanged()
    }

    // Android 11's inline autofill suggestions (Labs › Keyboard › Password manager suggestions): the
    // service builds the chips and fills the field when one is tapped; Hex asks for them and lays
    // them out, and never reads one. Off, no request is made, so the system's own autofill dropdown
    // is exactly as before.
    /** A response's inflation still running when the strip moves on is dropped, not shown late. */
    private var inlineGeneration = 0
    /** The strip's inline chips go: a new field, the keyboard hiding, or the lab turning off. */
    private fun clearInline() {
        inlineGeneration++
        view?.inlineSuggestions(emptyList(), emptyList())
    }
    override fun onCreateInlineSuggestionsRequest(uiExtras: Bundle): InlineSuggestionsRequest? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        if (!feedback.passwordManagerSuggestions) return null
        val density = resources.displayMetrics.density
        val strip = (if (resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE)
            KeyboardMetrics.STRIP_LANDSCAPE else KeyboardMetrics.STRIP) * density
        val height = InlineAutofill.chipHeight(strip.roundToInt(), density)
        val widths = InlineAutofill.chipWidths(density)
        // Password managers draw their own chip only when the style bundle carries the androidx
        // UiVersions they know; its text follows the strip's. The chip's background is set too,
        // tinted with the key colour: left out, the service draws its own white pill, and the
        // strip's light dark-mode text on it was unreadable (#2888).
        val palette = currentPalette()
        val chip = ViewStyle.Builder().setBackground(
            Icon.createWithResource(this, R.drawable.autofill_chip).setTint(palette.color(R.color.key)))
            .build()
        val style = InlineSuggestionUi.newStyleBuilder()
            .setChipStyle(chip)
            .setTitleStyle(TextViewStyle.Builder().setTextColor(palette.color(R.color.ink))
                .setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f).build())
            .setSubtitleStyle(TextViewStyle.Builder().setTextColor(palette.color(R.color.quiet))
                .setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f).build())
            .build()
        val spec = InlinePresentationSpec.Builder(Size(widths.first, height), Size(widths.last, height))
            .setStyle(UiVersions.newStylesBuilder().addStyle(style).build())
            .build()
        return InlineSuggestionsRequest.Builder(listOf(spec))
            .setMaxSuggestionCount(InlineAutofill.MAX)
            .build()
    }
    /** The service's answer. A tap lets Android fill the field; Hex never reads a login, a code or
     * a card. The unpinned chips fill the scrolling row and the pinned ones sit at its edge. */
    override fun onInlineSuggestionsResponse(response: InlineSuggestionsResponse): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
        if (!feedback.passwordManagerSuggestions) return false
        val strip = view ?: return false
        val suggestions = response.inlineSuggestions
        val split = InlineAutofill.split(suggestions.map { it.info.isPinned })
        // A new answer replaces the old row at once, then each chip appears as its inflation
        // lands: one that never does cannot keep stale chips up or hold back the rest.
        val generation = ++inlineGeneration
        strip.inlineSuggestions(emptyList(), emptyList())
        if (suggestions.isEmpty()) return true
        val views = arrayOfNulls<View>(suggestions.size)
        for (index in suggestions.indices) {
            val suggestion = suggestions[index]
            suggestion.inflate(this, Size(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT), mainExecutor) { content ->
                if (generation != inlineGeneration || view !== strip) return@inflate
                views[index] = content
                strip.inlineSuggestions(
                    split.unpinned.mapNotNull { views[it] }, split.pinned.mapNotNull { views[it] })
            }
        }
        return true
    }

    /** An Action Bar shortcut: a chord as key events to the editor (Ctrl unless [metaState] says otherwise). */
    internal fun sendShortcut(keyCode: Int, metaState: Int = KeyEvent.META_CTRL_ON) {
        val connection = currentInputConnection ?: return
        val now = SystemClock.uptimeMillis()
        connection.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0, metaState))
        connection.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0, metaState))
    }
    /** The editor changed its text itself (its own undo, redo or paste): the word in progress and the
     * keyboard's edit history no longer describe the field. */
    private fun afterExternalEdit() {
        engine.externalEdit()
        view?.toolsChanged()
    }
    /** The Action Bar's Undo: the keyboard's own edit history first (Compose fields and WebViews ignore the
     * system's undo), then the editor's own undo, Ctrl+Z only where it refuses. */
    internal fun undoText() {
        if (engine.undoEdit()) return
        if (currentInputConnection?.performContextMenuAction(android.R.id.undo) == true) {
            afterExternalEdit(); return
        }
        sendShortcut(KeyEvent.KEYCODE_Z)
        afterExternalEdit()
    }
    /** The Action Bar's Redo: the keyboard's own edit history first, then the editor's own redo, Ctrl+Y only
     * where it refuses. */
    internal fun redoText() {
        if (engine.redoEdit()) return
        if (currentInputConnection?.performContextMenuAction(android.R.id.redo) == true) {
            afterExternalEdit(); return
        }
        sendShortcut(KeyEvent.KEYCODE_Y)
        afterExternalEdit()
    }
    /** The Action Bar's Select all: the editor's own select-all first, Ctrl+A only where it refuses. */
    internal fun selectAllText() {
        if (currentInputConnection?.performContextMenuAction(android.R.id.selectAll) != true) sendShortcut(KeyEvent.KEYCODE_A)
    }
    /** The Action Bar's Copy: the editor's own copy first (selection kept); where it refuses, the selected
     * text read back to the clipboard ourselves. Never in a password field; nothing selected, nothing done. */
    internal fun copySelection() {
        if (engine.secure) return
        val connection = currentInputConnection ?: return
        if (connection.performContextMenuAction(android.R.id.copy)) return
        val text = connection.getSelectedText(0)?.toString()
        if (text.isNullOrEmpty()) return
        clipboard?.setPrimaryClip(ClipData.newPlainText("text", text))
    }
    /** The clipboard's current clip for the Clipboard page's first tile, or null: never in a password field, never a
     * sensitive clip, and plain text only when the item carries text itself (an image or content URI is never coerced
     * to text); an image comes back with its URI and mime type. */
    internal fun currentClipboard(): CurrentClip? {
        if (engine.secure) return null
        return try {
            val clip = clipboard?.primaryClip ?: return null
            if (clip.itemCount == 0) return null
            val description = clip.description
            val extras = description?.extras
            val item = clip.getItemAt(0)
            ClipboardRules.currentClip(
                text = item.text?.toString(),
                uri = item.uri?.toString(),
                textMime = description?.hasMimeType("text/plain") == true,
                imageMime = description?.hasMimeType("image/*") == true,
                mime = description?.getMimeType(0),
                copiedAt = description?.timestamp?.takeIf { it > 0 } ?: 0L,
                sensitive = ClipboardRules.sensitive { extras?.getBoolean(it) == true },
            )
        } catch (_: Exception) {
            null
        }
    }
    /** The strip's Paste tool: the last copied text committed directly first; the editor's own paste
     * action only where there is nothing to commit or it refuses (an image or other non-text clip is pasted
     * by the editor, never committed as text). Never in a password field. */
    internal fun pasteClipboard() {
        if (engine.secure) return
        val connection = currentInputConnection ?: return
        val text = currentClipboard()?.text
        if (!text.isNullOrEmpty() && engine.paste(text)) return
        if (connection.performContextMenuAction(android.R.id.paste)) engine.pasted()
    }
    /** The Clipboard page's delete on the current clip: clears Android's primary clip (a blank clip before Android 9,
     * which has no clear). Never in a password field. */
    internal fun clearCurrentClipboard() {
        if (engine.secure) return
        val manager = clipboard ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) manager.clearPrimaryClip()
        else manager.setPrimaryClip(ClipData.newPlainText("", ""))
        hasClip = manager.hasPrimaryClip()
        engine.clipboardChanged()
    }
    /** The Clipboard page's image paste: the stored image becomes the primary clip and the editor is asked
     * to paste it; where it refuses, the clip stays set for the person's own paste. Never in a password field. */
    internal fun pasteImage(uri: Uri) {
        if (engine.secure) return
        val connection = currentInputConnection ?: return
        clipboard?.setPrimaryClip(ClipData.newUri(contentResolver, "image", uri))
        hasClip = true
        engine.clipboardChanged()
        connection.performContextMenuAction(android.R.id.paste)
    }
    /** The strip's Settings tool: Hex opens on its Keyboard page, not Home. */
    internal fun openKeyboardSettings() = openSettingsPage(MainActivity.PAGE_KEYBOARD)
    /** The keyboard menu's Languages › Add languages… row: Hex opens on Settings › Languages (language packs). */
    internal fun openLanguageSettings() = openSettingsPage(MainActivity.PAGE_LANGUAGES)
    private fun openSettingsPage(page: String) = startActivity(Intent(this, MainActivity::class.java)
        .putExtra(MainActivity.EXTRA_PAGE, page)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))

    /** Settings › Keyboard › Keyboard layout or languages changed: the keys' language, rows and suggestions
     * follow at once while the keyboard is showing, as they do when a field opens. [force]: the in-keyboard
     * language chooser picked a language, so reconfigure even if the guard cannot see the view as shown. */
    private fun layoutChanged(force: Boolean = false) {
        if (!force && !isInputViewShown) return
        engine.configureTyping()
        view?.status(idleHint())
        view?.languageChooserChanged()
    }
    /** The in-keyboard language chooser picked [language] (null = Automatic): pin it, configure the new keys
     * and refresh the space bar and hint at once. */
    internal fun chooseLayout(language: Spoken?, available: List<Spoken>) {
        feedback.selectLayout(language, available)
        layoutChanged(force = true)
    }

    /** Settings › Keyboard › Height changed: the keys are built again at the new size, at once unless a
     * right away. */
    private fun resize() {
        val old = view ?: return
        if (old.sized(feedback.height)) return
        old.cancelGestures(); old.reset()
        setInputView(inputView())
        if (isInputViewShown) { engine.configureTyping(keepWord = true); view?.status(idleHint()) }
    }

    private fun idleHint() = getString(when {
        engine.secure -> R.string.keyboard_hint_password
        compactShown -> R.string.keyboard_hint_hardware
        else -> R.string.keyboard_hint_hold
    })
    // Labs › Keyboard › Learn new words: what this process added, touched only on the words thread.
    private val added = HashSet<String>()
    /** Labs › Keyboard › Learn new words: [word] joins Android's personal dictionary off the main thread (the content
     * observer then reads it back), and the strip says so until typing starts; a tap on the line takes it out again. */
    private fun learnWord(word: String, language: String) {
        words.execute {
            // The same word kept twice before the dictionary is read back (its chip tapped again) is added once.
            val key = "$language:${word.lowercase()}"
            if (!added.add(key)) return@execute
            if (!PersonalDictionary.add(this, word, language)) { added.remove(key); return@execute }
            main.post {
                // Another notice (Hex Preview's update line) keeps the line, and this one gives the strip back to its
                // suggestions after a few seconds if no key took it away first.
                val strip = view ?: return@post
                if (strip.shownNotice != null) return@post
                val note = StripNotice(getString(R.string.keyboard_note_learned, word), getString(R.string.keyboard_note_dismiss),
                    tap = { words.execute { PersonalDictionary.remove(contentResolver, word, language); added.remove(key) } },
                    dismiss = {})
                strip.notice(note)
                main.postDelayed({ if (view?.shownNotice === note) view?.notice(null) }, LEARNED_NOTICE_MS)
            }
        }
    }
    /** A swipe in a layout without a typing model types nothing: the strip names the language until typing
     * starts, a tap or its ✕. */
    private fun swipeUnavailable() {
        val language = swipeUnreadableIn(layoutLanguage) ?: return
        view?.notice(StripNotice(getString(R.string.keyboard_note_swipe, language), getString(R.string.keyboard_note_dismiss),
            tap = {}, dismiss = {}))
    }
    /** The keyboard goes away: the open field's state is left, and the next showing starts on the letters. */
    private fun leaveEditor() {
        viewing = false; watchClipboard(); inField = false
        taken.clear()
        clearInline(); view?.reset(); view?.cancelGestures(); engine.leave()
    }
    // Labs › Keyboard › Emoji search: Back while it is open leaves the search and the panel for the letters, typing into
    // the field again, instead of hiding the keyboard. Android 13 and later deliver Back to the keyboard's window as a
    // back callback, held only while the search is open; Android 12 sends the key.
    private fun leaveEmojiSearch() { view?.closeEmoji(); engine.letters() }
    private val searchBack: Any? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
        android.window.OnBackInvokedCallback { leaveEmojiSearch() } else null
    internal fun emojiSearchOpen(open: Boolean) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val callback = searchBack as android.window.OnBackInvokedCallback
        val dispatcher = window?.onBackInvokedDispatcher ?: return
        if (open) dispatcher.registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_OVERLAY, callback)
        else dispatcher.unregisterOnBackInvokedCallback(callback)
    }
    /** A Back taken for the Hex menu's own page, so its key-up is not passed on as well. */
    private var backForMenu = false
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK && view?.searchingEmoji == true) { event.startTracking(); return true }
        // The Hex menu or its chooser pages are open: Back goes back a page or closes the menu, never the app.
        if (keyCode == KeyEvent.KEYCODE_BACK && view?.backInMenu() == true) {
            event.startTracking(); backForMenu = true; return true
        }
        // Labs › Keyboard › Hardware keyboard: in a field Hex can correct, letters, spaces and
        // marks are typed through its own model; every other key stays the app's. The lab off, no key is looked at.
        if (keysOfHardwareKeyboard()) {
            when (HardwareKeyboard.action(keyCode, event.metaState, event.unicodeChar)) {
                HardwareKeyboard.Action.Delete -> if (typesHardwareKeys()) {
                    engine.hardwareBackspace()
                    taken.add(keyCode); return true
                }
                HardwareKeyboard.Action.Finish -> engine.hardwareFinish()
                HardwareKeyboard.Action.Type -> if (typesHardwareKeys()) {
                    val char = event.unicodeChar.toChar()
                    val typed = when {
                        WordChars.isWordChar(char) -> engine.hardwareLetter(char.toString())
                        // A quote inside a word joins it, as the keys' own quote does.
                        char == '\'' || char == '"' -> { engine.quote(char); true }
                        else -> { engine.type(char.toString()); true }
                    }
                    if (typed) { taken.add(keyCode); return true }
                }
                HardwareKeyboard.Action.Pass -> Unit
            }
        }
        return super.onKeyDown(keyCode, event)
    }
    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK && view?.searchingEmoji == true) {
            if (event.isTracking && !event.isCanceled) leaveEmojiSearch()
            return true
        }
        if (keyCode == KeyEvent.KEYCODE_BACK && backForMenu) { backForMenu = false; return true }
        if (taken.remove(keyCode)) return true
        return super.onKeyUp(keyCode, event)
    }
    /** A physical keyboard is attached and Labs › Keyboard › Hardware keyboard is on: its keys are Hex's to read. */
    private fun keysOfHardwareKeyboard(): Boolean = feedback.hardwareKeyboard &&
        HardwareKeyboard.attached(resources.configuration.keyboard)
    /** Whether Hex types a physical key into the editor itself: a field the model reads words and corrections for. */
    private fun typesHardwareKeys() = engine.hardwareTyping
    override fun onFinishInputView(finishingInput: Boolean) { leaveEditor(); super.onFinishInputView(finishingInput) }
    override fun onFinishInput() {
        leaveEditor(); inField = false; super.onFinishInput()
    }
    // The keyboard dismissed: the next showing starts on its letters.
    override fun onWindowHidden() { leaveEditor(); inField = false; super.onWindowHidden() }
    override fun onDestroy() {
        if (active === this) active = null
        getSharedPreferences("typing", MODE_PRIVATE).unregisterOnSharedPreferenceChangeListener(typingChanged)
        getSharedPreferences(ThemePreferences.STORE, MODE_PRIVATE).unregisterOnSharedPreferenceChangeListener(themeChanged)
        contentResolver.unregisterContentObserver(dictionaryChanged); words.shutdownNow()
        viewing = false; watchClipboard()
        clipKeeper.stop()
        ClipboardHistory.changed = null; expiry.removeCallbacks(expire); awaitExpiry(false)
        view?.cancelGestures(); view = null; engine.surface = null; super.onDestroy()
    }

    internal companion object {
        @Volatile private var active: HexKeyboard? = null
        /** Tells a live IME that a pack changed, on the main thread. */
        internal fun languagePacksChanged(code: String) {
            val ime = active ?: return
            Handler(Looper.getMainLooper()).post {
                if (active === ime) ime.onLanguagePacksChanged(code)
            }
        }
        /** Labs › Keyboard › Learn new words' line gives the strip back after this long. */
        private const val LEARNED_NOTICE_MS = 4_000L
    }
}
