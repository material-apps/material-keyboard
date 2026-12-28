package com.materialapps.keyboard.typing

import android.content.Context
import android.content.SharedPreferences
import java.security.MessageDigest
import java.util.Base64
import java.util.Locale
import com.materialapps.keyboard.keyboard.ActionBarMode
import com.materialapps.keyboard.keyboard.HeldDeleteWords
import com.materialapps.keyboard.keyboard.HoldDelay
import com.materialapps.keyboard.keyboard.KeyClick
import com.materialapps.keyboard.keyboard.KeyVibration
import com.materialapps.keyboard.keyboard.KeyboardHeight
import com.materialapps.keyboard.keyboard.KeyColor
import com.materialapps.keyboard.keyboard.HoldSpace
import com.materialapps.keyboard.typing.Spoken

/** Labs › Keyboard › Clipboard history › Keep for: how long an unpinned copy stays before it goes, or never ([ms]
 * null). Pinned copies always stay; the default is a day. Saved by [key]. */
internal enum class ClipboardRetention(val key: String, val ms: Long?) {
    OneHour("hour", 60 * 60 * 1000L),
    OneDay("day", 24 * 60 * 60 * 1000L),
    SevenDays("week", 7 * 24 * 60 * 60 * 1000L),
    Never("never", null);

    companion object {
        fun of(key: String?) = entries.firstOrNull { it.key == key } ?: OneDay
    }
}

internal object ActionOrder {
    /** The Action Bar tools in their canonical (default) order. Menu is not one of them: it always shows last. */
    val canonical = listOf("undo", "redo", "selectAll", "copy", "paste", "clipboard", "oneHanded", "settings")

    /** The stored order read back: null or blank is the canonical order; unknown ids are dropped, duplicates
     * keep their first occurrence, and any missing canonical ids are appended in canonical order. */
    fun parse(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return canonical
        val seen = LinkedHashSet<String>()
        for (part in raw.split(',')) {
            val id = part.trim()
            if (id in canonical) seen.add(id)
        }
        for (id in canonical) seen.add(id)
        return seen.toList()
    }
}

internal class TypingPreferences(private val prefs: SharedPreferences) {
    constructor(context: Context) : this(context.getSharedPreferences("typing", Context.MODE_PRIVATE))
    var layout: Spoken?
        get() = Spoken.matching(prefs.getString(LAYOUT, null))
        set(value) { prefs.edit().putString(LAYOUT, value?.layoutCode).apply() }
    /** Clears a pinned Keyboard › Keyboard layout back to Automatic when it names the deleted pack [code]. */
    fun clearLayoutIf(code: String) {
        val match = Spoken.matching(code) ?: return
        if (layout == match) prefs.edit().remove(LAYOUT).apply()
    }
    /** Keyboard › Keyboard languages: the languages enabled on the keyboard, in order; null when the person
     * has never edited the list (see [effectiveEnabledLayouts]). */
    var enabledLayouts: List<Spoken>?
        get() = if (prefs.contains(ENABLED_LAYOUTS)) parseEnabled(prefs.getString(ENABLED_LAYOUTS, null)) else null
        set(value) {
            if (value == null) prefs.edit().remove(ENABLED_LAYOUTS).apply()
            else prefs.edit().putString(ENABLED_LAYOUTS, canonicalEnabled(value)).apply()
        }
    /** The languages the keyboard really has enabled: the explicit list when there is one, else a legacy
     * pinned [layout] (sole enabled), else every [available] language (legacy Automatic). Never crashes on
     * stale codes; unavailable codes are filtered by the layout resolver. */
    fun effectiveEnabledLayouts(available: List<Spoken>): List<Spoken> {
        enabledLayouts?.let { return it }
        layout?.let { return listOf(it) }
        return available
    }
    /** Writes the implicit enabled list into the preference so later edits (add/remove) start from it. */
    fun materializeEnabledLayouts(available: List<Spoken>): List<Spoken> {
        enabledLayouts?.let { return it }
        val derived = effectiveEnabledLayouts(available)
        enabledLayouts = derived
        return derived
    }
    /** Enables [language], materialising the implicit list first; keeps the existing order. */
    fun addEnabledLayout(language: Spoken, available: List<Spoken>): List<Spoken> {
        val next = materializeEnabledLayouts(available).toMutableList()
        if (language !in next) next.add(language)
        enabledLayouts = next
        return next
    }
    /** Disables [language], materialising the implicit list first. */
    fun removeEnabledLayout(language: Spoken, available: List<Spoken>): List<Spoken> {
        val next = materializeEnabledLayouts(available).filter { it != language }
        enabledLayouts = next
        return next
    }
    /** A pack was deleted: drop its language from an explicit enabled list. An implicit list (legacy
     * Automatic = all available) follows the installed packs on its own and is left unset. */
    fun removeFromEnabledIf(code: String) {
        val match = Spoken.matching(code) ?: return
        val list = enabledLayouts ?: return
        if (match !in list) return
        enabledLayouts = list.filter { it != match }
    }
    /** A pack was deleted: clear a pinned layout naming [code] and drop it from an explicit enabled list. */
    fun pruneLayout(code: String) {
        clearLayoutIf(code)
        removeFromEnabledIf(code)
    }
    /** Pins [language] (null = Automatic) without narrowing the enabled languages: pinning from the legacy
     * Automatic list materialises that list first, so the other languages stay enabled. */
    fun selectLayout(language: Spoken?, available: List<Spoken>) {
        val editor = prefs.edit()
        if (language != null && !prefs.contains(ENABLED_LAYOUTS)) {
            editor.putString(ENABLED_LAYOUTS, canonicalEnabled(effectiveEnabledLayouts(available)))
        }
        if (language == null) editor.remove(LAYOUT) else editor.putString(LAYOUT, language.layoutCode)
        editor.apply()
    }
    private fun parseEnabled(raw: String?): List<Spoken> {
        if (raw.isNullOrBlank()) return emptyList()
        val layouts = LinkedHashSet<Spoken>()
        for (part in raw.split(',')) {
            val code = part.trim()
            if (code.isEmpty()) continue
            Spoken.matching(code)?.let(layouts::add)
        }
        return layouts.toList()
    }
    private fun canonicalEnabled(layouts: List<Spoken>) =
        layouts.distinct().joinToString(",") { it.layoutCode }
    /** Settings › Keyboard › Auto-capitalisation: shift comes on where the field asks for a capital. On by default. */
    var autoCapitalize: Boolean
        get() = prefs.getBoolean("autoCapitalize", true)
        set(value) { prefs.edit().putBoolean("autoCapitalize", value).apply() }
    var autocorrect: Boolean
        get() = prefs.getBoolean("autocorrect", true)
        set(value) { prefs.edit().putBoolean("autocorrect", value).apply() }
    var suggestSwearWords: Boolean
        get() = prefs.getBoolean(SUGGEST_SWEAR_WORDS, false)
        set(value) { prefs.edit().putBoolean(SUGGEST_SWEAR_WORDS, value).apply() }
    var spatial: Boolean
        get() = prefs.getBoolean("spatial", true)
        set(value) { prefs.edit().putBoolean("spatial", value).apply() }
    /** Keyboard › Swipe typing: slide through a word's letters to type it. On by default, as on iPhone and Gboard. */
    var swipe: Boolean
        get() = prefs.getBoolean("swipe", true)
        set(value) { prefs.edit().putBoolean("swipe", value).apply() }
    /** Keyboard › Typing › Show suggestions: word suggestions and next words in the strip. On by default; off, the
     * strip keeps its hint, menu label, chevron and tools, and swipe typing still types. */
    var suggestions: Boolean
        get() = prefs.getBoolean(SUGGESTIONS, true)
        set(value) { prefs.edit().putBoolean(SUGGESTIONS, value).apply() }
    /** Keyboard › Typing › Double-space for period: two spaces in a row after a word become ". ". On by default; off,
     * the second space is just a space. */
    var doubleSpacePeriod: Boolean
        get() = prefs.getBoolean(DOUBLE_SPACE_PERIOD, true)
        set(value) { prefs.edit().putBoolean(DOUBLE_SPACE_PERIOD, value).apply() }
    var popups: Boolean
        get() = prefs.getBoolean("popups", true)
        set(value) { prefs.edit().putBoolean("popups", value).apply() }
    var haptics: Boolean
        get() = prefs.getBoolean("haptics", true)
        set(value) { prefs.edit().putBoolean("haptics", value).apply() }
    /** Labs › Keyboard › Symbols on letter keys: a held second or third row key offers its symbol first. */
    var letterSymbols: Boolean
        get() = prefs.getBoolean("letterSymbols", false)
        set(value) { prefs.edit().putBoolean("letterSymbols", value).apply() }
    /** Keyboard › Number row: the digits above the letters. Off by default. */
    var numberRow: Boolean
        get() = prefs.getBoolean(NUMBER_ROW, false)
        set(value) { prefs.edit().putBoolean(NUMBER_ROW, value).apply() }
    /** Keyboard › Expand button on the left: the strip's expand chevron at the left end (the mic placeholder
     * at the right), off puts the chevron at the right and the mic at the left. On by default. */
    var actionBarLeft: Boolean
        get() = prefs.getBoolean(ACTION_BAR_LEFT, true)
        set(value) { prefs.edit().putBoolean(ACTION_BAR_LEFT, value).apply() }
    /** Keyboard › Action bar position: the Action Bar's own row above the suggestion strip ([ActionBarMode.Row],
     * the default, suggestions stay visible), or sliding over the suggestion strip ([ActionBarMode.Overlay]).
     * Unknown or missing values read back as [ActionBarMode.Row]. */
    var actionBarMode: ActionBarMode
        get() = ActionBarMode.of(prefs.getString(ACTION_BAR_MODE, null))
        set(value) { prefs.edit().putString(ACTION_BAR_MODE, value.key).apply() }
    /** Whether the Action Bar was left expanded: kept across keyboard closes and field changes, restored in
     * whichever placement (row or overlay) is active. Off by default. */
    var actionBarOpen: Boolean
        get() = prefs.getBoolean(ACTION_BAR_OPEN, false)
        set(value) { prefs.edit().putBoolean(ACTION_BAR_OPEN, value).apply() }
    /** Action Bar tools: which of its tools show. Each on by default; Menu (the tools setup) always shows. */
    var actionUndo: Boolean
        get() = prefs.getBoolean(ACTION_UNDO, true)
        set(value) { prefs.edit().putBoolean(ACTION_UNDO, value).apply() }
    var actionRedo: Boolean
        get() = prefs.getBoolean(ACTION_REDO, true)
        set(value) { prefs.edit().putBoolean(ACTION_REDO, value).apply() }
    var actionSelectAll: Boolean
        get() = prefs.getBoolean(ACTION_SELECT_ALL, true)
        set(value) { prefs.edit().putBoolean(ACTION_SELECT_ALL, value).apply() }
    var actionCopy: Boolean
        get() = prefs.getBoolean(ACTION_COPY, true)
        set(value) { prefs.edit().putBoolean(ACTION_COPY, value).apply() }
    var actionPaste: Boolean
        get() = prefs.getBoolean(ACTION_PASTE, true)
        set(value) { prefs.edit().putBoolean(ACTION_PASTE, value).apply() }
    var actionClipboard: Boolean
        get() = prefs.getBoolean(ACTION_CLIPBOARD, true)
        set(value) { prefs.edit().putBoolean(ACTION_CLIPBOARD, value).apply() }
    var actionOneHanded: Boolean
        get() = prefs.getBoolean(ACTION_ONE_HANDED, true)
        set(value) { prefs.edit().putBoolean(ACTION_ONE_HANDED, value).apply() }
    var actionSettings: Boolean
        get() = prefs.getBoolean(ACTION_SETTINGS, true)
        set(value) { prefs.edit().putBoolean(ACTION_SETTINGS, value).apply() }
    /** Action Bar › Tools order ([ActionOrder.parse] of the stored string); Menu always shows last. */
    var actionOrder: List<String>
        get() = ActionOrder.parse(prefs.getString(ACTION_ORDER, null))
        set(value) { prefs.edit().putString(ACTION_ORDER, ActionOrder.parse(value.joinToString(",")).joinToString(",")).apply() }
    /** Keyboard › One-handed mode: the keyboard narrowed to 80% on one side in portrait (never in landscape or
     * compact mode; rotating to landscape turns this off). Off by default. */
    var oneHanded: Boolean
        get() = prefs.getBoolean(ONE_HANDED, false)
        set(value) { prefs.edit().putBoolean(ONE_HANDED, value).apply() }
    /** Keyboard › One-handed mode's side: anchored left instead of the default right. Off by default. */
    var oneHandedLeft: Boolean
        get() = prefs.getBoolean(ONE_HANDED_LEFT, false)
        set(value) { prefs.edit().putBoolean(ONE_HANDED_LEFT, value).apply() }
    /** Labs › Keyboard › Local currency: the phone's own currency on the ?123 page and d's held symbol
     * instead of $. Off by default. */
    var localCurrency: Boolean
        get() = prefs.getBoolean(LOCAL_CURRENCY, false)
        set(value) { prefs.edit().putBoolean(LOCAL_CURRENCY, value).apply() }
    /** Labs › Keyboard › Emoji suggestions: the word being typed's emoji in the strip, off by default. */
    var emojiSuggestions: Boolean
        get() = prefs.getBoolean(EMOJI_SUGGESTIONS, false)
        set(value) { prefs.edit().putBoolean(EMOJI_SUGGESTIONS, value).apply() }
    /** Labs › Keyboard › Emoji search: a search bar atop the emoji panel, the keys typing into it. Off by default. */
    var emojiSearch: Boolean
        get() = prefs.getBoolean(EMOJI_SEARCH, false)
        set(value) { prefs.edit().putBoolean(EMOJI_SEARCH, value).apply() }
    /** Labs › Keyboard › Emoji favourites: a row above the picker's grid with the emoji you pin, then the ones you use
     * most. Off by default. */
    var emojiFavourites: Boolean
        get() = prefs.getBoolean(EMOJI_FAVOURITES, false)
        set(value) { prefs.edit().putBoolean(EMOJI_FAVOURITES, value).apply() }
    /** Labs › Keyboard › Emoji favourites' pins, in the order they were pinned ([EmojiFavourites]); kept while the lab
     * is off, and only emoji, never what you wrote. */
    var pinnedEmoji: List<String>
        get() = prefs.getString(PINNED_EMOJI, null)?.split(",")?.filter { it.isNotEmpty() }.orEmpty()
        set(value) { prefs.edit().putString(PINNED_EMOJI, value.joinToString(",")).apply() }
    /** Labs › Keyboard › Keyboard tools: emoji, paste, settings and undo in the strip, off by default. */
    var keyboardTools: Boolean
        get() = prefs.getBoolean(KEYBOARD_TOOLS, false)
        set(value) { prefs.edit().putBoolean(KEYBOARD_TOOLS, value).apply() }
    /** Labs › Keyboard › Keyboard tools between words: with Keyboard tools on, the tools take the strip's line after a
     * sentence ends, and a key at the strip's start swaps next words for them ([com.materialapps.keyboard.keyboard.KeyboardTools],
     * #3235). Off by default. */
    var toolsBetweenWords: Boolean
        get() = prefs.getBoolean(TOOLS_BETWEEN_WORDS, false)
        set(value) { prefs.edit().putBoolean(TOOLS_BETWEEN_WORDS, value).apply() }
    /** Labs › Keyboard › Smart quotes: typographic ’ ‘ “ ” for the quote keys, suggestions and
     * inserted text, off by default. */
    var smartQuotes: Boolean
        get() = prefs.getBoolean(SMART_QUOTES, false)
        set(value) { prefs.edit().putBoolean(SMART_QUOTES, value).apply() }
    /** Labs › Keyboard › Delete swiped words letter by letter: delete right after a swipe removes one letter
     * instead of taking the word back, as iPhone Hex's experiment (#2323). Off by default. */
    var swipeDeleteLetters: Boolean
        get() = prefs.getBoolean(SWIPE_DELETE_LETTERS, false)
        set(value) { prefs.edit().putBoolean(SWIPE_DELETE_LETTERS, value).apply() }
    /** Labs › Keyboard › Delete words when held: a held Delete removes whole words, slowly at first and faster the
     * longer it is held ([com.materialapps.keyboard.keyboard.HeldDeleteWords]), as SwiftKey's does (#3007). Off by default. */
    var deleteWords: Boolean
        get() = prefs.getBoolean(DELETE_WORDS, false)
        set(value) { prefs.edit().putBoolean(DELETE_WORDS, value).apply() }
    /** Labs › Keyboard › Delete words when held › Initial delay: the gap after the first word, in ms (#3032). Kept
     * while the lab is off. */
    var deleteWordsDelay: Int
        get() = HeldDeleteWords.clampDelay(prefs.getInt(DELETE_WORDS_DELAY, HeldDeleteWords.FIRST_GAP))
        set(value) { prefs.edit().putInt(DELETE_WORDS_DELAY, HeldDeleteWords.clampDelay(value)).apply() }
    /** Labs › Keyboard › Delete words when held › Acceleration: how much shorter each next gap is, in % (#3032). Kept
     * while the lab is off. */
    var deleteWordsSpeedup: Int
        get() = HeldDeleteWords.clampSpeedup(prefs.getInt(DELETE_WORDS_SPEEDUP, HeldDeleteWords.SPEEDUP))
        set(value) { prefs.edit().putInt(DELETE_WORDS_SPEEDUP, HeldDeleteWords.clampSpeedup(value)).apply() }
    /** Labs › Keyboard › Hold space to move the cursor (#2963), read as [holdSpace]'s choice while none was made, so
     * someone who turned it on keeps the trackpad. The choice below has its row now. */
    private val legacyHoldSpaceCursor: Boolean
        get() = prefs.getBoolean(SPACE_HOLD_CURSOR, false)
    /** Labs › Keyboard › SwiftKey words: the words imported from another keyboard's export ([ImportedWords])
     * join your own words in suggestions. Off by default; the imported list stays on the phone while off. */
    var importedWords: Boolean
        get() = prefs.getBoolean(USE_IMPORTED_WORDS, false)
        set(value) { prefs.edit().putBoolean(USE_IMPORTED_WORDS, value).apply() }
    /** Labs › Keyboard › Punctuation after autocorrect: a clause mark typed right after an autocorrection or a text
     * replacement on space takes the space it typed, as one does after a pick (#2813). Off by default. */
    var marksTakeFixSpace: Boolean
        get() = prefs.getBoolean(MARKS_TAKE_FIX_SPACE, false)
        set(value) { prefs.edit().putBoolean(MARKS_TAKE_FIX_SPACE, value).apply() }
    /** Labs › Keyboard › Space after punctuation: outside URL fields, a clause mark that takes a pick's space (or, with
     * Punctuation after autocorrect, a fix's) puts it back after itself ("here", ",", gives "here, "), and a space typed
     * straight after is swallowed as one after a pick is (#3000). Off by default. */
    var marksKeepSpace: Boolean
        get() = prefs.getBoolean(MARKS_KEEP_SPACE, false)
        set(value) { prefs.edit().putBoolean(MARKS_KEEP_SPACE, value).apply() }
    /** Labs › Keyboard › Click when a hold opens: with Haptics on, a held key plays a key press's click the moment its
     * symbols or accents open (#3006). Off by default. */
    var holdClick: Boolean
        get() = prefs.getBoolean(HOLD_CLICK, false)
        set(value) { prefs.edit().putBoolean(HOLD_CLICK, value).apply() }
    /** Labs › Keyboard › Tick while sliding: with Haptics on, a space bar slide (or the Hold space trackpad) ticks for
     * each character the cursor moves, and a Delete slide for each word its selection gains or loses (#3453). Off by default. */
    var slideTicks: Boolean
        get() = prefs.getBoolean(SLIDE_TICKS, false)
        set(value) { prefs.edit().putBoolean(SLIDE_TICKS, value).apply() }
    /** Labs › Keyboard › Closing quotes take the space: a " or ” typed while a quote is open in the paragraph takes
     * the space before it, however it got there (#3001). Off by default. */
    var closingQuoteTakesSpace: Boolean
        get() = prefs.getBoolean(CLOSING_QUOTE_TAKES_SPACE, false)
        set(value) { prefs.edit().putBoolean(CLOSING_QUOTE_TAKES_SPACE, value).apply() }
    /** Labs › Keyboard › SwiftKey layout: Microsoft SwiftKey's held letter symbols, bottom row (emoji before the
     * comma), one-row held period with flicks, and its 123 and {&= pages (#3021). Off by
     * default. */
    var swiftKeyLayout: Boolean
        get() = prefs.getBoolean(SWIFTKEY_LAYOUT, false)
        set(value) { prefs.edit().putBoolean(SWIFTKEY_LAYOUT, value).apply() }
    /** Labs › Keyboard › Compact German layout: German QWERTZ without the ü, ö and ä keys, which a, o and u hold
     * first instead (#3039). Off by default. */
    var compactGerman: Boolean
        get() = prefs.getBoolean(COMPACT_GERMAN, false)
        set(value) { prefs.edit().putBoolean(COMPACT_GERMAN, value).apply() }
    /** Labs › Keyboard › Learn new words: a spelling no dictionary knows that you keep as typed (its chip tapped over a
     * correction, or the correction undone) joins Android's personal dictionary ([LearnedWords], #3020). Off by default. */
    var learnWords: Boolean
        get() = prefs.getBoolean(LEARN_WORDS, false)
        set(value) { prefs.edit().putBoolean(LEARN_WORDS, value).apply() }
    /** Labs › Keyboard › Adaptive touch: the decoder reads taps with your own key centres once it has learned them
     * ([AdaptiveTouch], kept by [AdaptiveTouchStore]). Off by default. */
    var adaptiveTouch: Boolean
        get() = prefs.getBoolean(ADAPTIVE_TOUCH, false)
        set(value) { prefs.edit().putBoolean(ADAPTIVE_TOUCH, value).apply() }
    /** Labs › Keyboard › Looser fast taps: a tap that comes quickly after the last key is read with a wider spread
     * ([FastTaps], #3232). Off by default. */
    var fastTaps: Boolean
        get() = prefs.getBoolean(FAST_TAPS, false)
        set(value) { prefs.edit().putBoolean(FAST_TAPS, value).apply() }
    /** How much wider Looser fast taps reads the fastest taps, as it tuned itself on this phone (0…0.8). */
    var fastTapsGain: Double
        get() = prefs.getFloat(FAST_TAPS_GAIN, FastTaps.START_GAIN.toFloat()).toDouble()
        set(value) { prefs.edit().putFloat(FAST_TAPS_GAIN, value.toFloat()).apply() }
    /** Forgets what Looser fast taps tuned: the gain starts again at [FastTaps.START_GAIN], and nothing is kept. */
    fun forgetFastTapsGain() { prefs.edit().remove(FAST_TAPS_GAIN).apply() }
    /** Labs › Keyboard › Letters over the space bar as spaces: several taps on the bottom row's lower half over the space
     * bar in one word, and one ending it, read as the spaces the thumb missed ([SpatialDecoder.decide], #3233). Off by
     * default. */
    var letterSpaces: Boolean
        get() = prefs.getBoolean(LETTER_SPACES, false)
        set(value) { prefs.edit().putBoolean(LETTER_SPACES, value).apply() }
    /** Labs › Keyboard › Whole word one key off: a spelling no dictionary knows is also read with all its taps moved by
     * one key ([ShiftedHand], #3378). Off by default. */
    var shiftedWords: Boolean
        get() = prefs.getBoolean(SHIFTED_WORDS, false)
        set(value) { prefs.edit().putBoolean(SHIFTED_WORDS, value).apply() }
    /** Labs › Keyboard › Clipboard history: the last texts and images copied, kept on this phone and offered in the Hex
     * menu ([com.materialapps.keyboard.keyboard.ClipboardHistory]). On by default; off, the clipboard is never read for it. */
    var clipboardHistory: Boolean
        get() = prefs.getBoolean(CLIPBOARD_HISTORY, true)
        set(value) { prefs.edit().putBoolean(CLIPBOARD_HISTORY, value).apply() }
    /** Labs › Keyboard › Clipboard history › Keep for: how long an unpinned copy stays ([ClipboardRetention]); a day
     * (24 hours) until another is chosen. Kept while Clipboard history is off. */
    var clipboardRetention: ClipboardRetention
        get() = ClipboardRetention.of(prefs.getString(CLIPBOARD_RETENTION, null))
        set(value) { prefs.edit().putString(CLIPBOARD_RETENTION, value.key).apply() }
    /** Labs › Keyboard › Offer what I just copied: with Clipboard history and Keyboard tools on, the text copied in the
     * last 2 minutes shows once as a chip in the tools' place ([com.materialapps.keyboard.keyboard.JustCopied], #3188). Off by default. */
    var offerCopied: Boolean
        get() = prefs.getBoolean(OFFER_COPIED, false)
        set(value) { prefs.edit().putBoolean(OFFER_COPIED, value).apply() }
    /** Labs › Keyboard › Password manager suggestions: Android's inline autofill suggestions in the
     * strip, off by default. Hex shows the service's own chips and never reads them. */
    var passwordManagerSuggestions: Boolean
        get() = prefs.getBoolean(PASSWORD_MANAGER_SUGGESTIONS, false)
        set(value) { prefs.edit().putBoolean(PASSWORD_MANAGER_SUGGESTIONS, value).apply() }
    /** Labs › Keyboard › Hold space: what a still hold of the space bar does ([HoldSpace]). Its slide to move the
     * cursor, and a press that types its space, are unchanged. Change language until another is chosen, which is the
     * lab off; the older Hold space to move the cursor switch (on: Move the cursor) stands while none was. */
    var holdSpace: HoldSpace
        get() = HoldSpace.of(prefs.getString(HOLD_SPACE, null), legacyHoldSpaceCursor)
        set(value) { prefs.edit().putString(HOLD_SPACE, value.key).apply() }
    /** Labs › Keyboard › Volume in the Hex menu: a Volume row that opens Android's own volume panel (#2868).
     * Off by default. */
    var volumeInMenu: Boolean
        get() = prefs.getBoolean(VOLUME_IN_MENU, false)
        set(value) { prefs.edit().putBoolean(VOLUME_IN_MENU, value).apply() }
    /** Keyboard › Keys & feedback › Key click: a click as keys go down. On by default, at the phone's own level
     * unless a level was chosen; off, no key click plays. */
    var keySound: Boolean
        get() = prefs.getBoolean(KEY_SOUND, true)
        set(value) { prefs.edit().putBoolean(KEY_SOUND, value).apply() }
    /** Keyboard › Keys & feedback › Key click volume: the key click at [keyClickPercent] instead of the phone's own
     * level (#3005), set by moving the volume slider. Off by default. */
    var keyClickVolume: Boolean
        get() = prefs.getBoolean(KEY_CLICK_VOLUME, false)
        set(value) { prefs.edit().putBoolean(KEY_CLICK_VOLUME, value).apply() }
    /** Key click volume's slider, [KeyClick.MIN]–[KeyClick.MAX]%; kept while Key click or its volume is off. */
    var keyClickPercent: Int
        get() = KeyClick.clamp(prefs.getInt(KEY_CLICK_PERCENT, KeyClick.DEFAULT))
        set(value) { prefs.edit().putInt(KEY_CLICK_PERCENT, KeyClick.clamp(value)).apply() }
    /** The percent the keys click at: [KeyClick.OFF] while Key click is off, null for the phone's own level, or the
     * chosen volume. */
    val clickPercent: Int? get() = when {
        !keySound -> KeyClick.OFF
        keyClickVolume -> keyClickPercent
        else -> null
    }
    /** Labs › Keyboard › Keypress vibration strength: typing taps at [keyVibrationPercent] of the vibrator's range
     * instead of its default tap, on phones with amplitude control (#3319). Off by default. */
    var keyVibration: Boolean
        get() = prefs.getBoolean(KEY_VIBRATION, false)
        set(value) { prefs.edit().putBoolean(KEY_VIBRATION, value).apply() }
    /** Labs › Keyboard › Keypress vibration strength's slider, [KeyVibration.MIN]–[KeyVibration.MAX]%; kept while
     * the lab is off. */
    var keyVibrationPercent: Int
        get() = KeyVibration.clamp(prefs.getInt(KEY_VIBRATION_PERCENT, KeyVibration.DEFAULT))
        set(value) { prefs.edit().putInt(KEY_VIBRATION_PERCENT, KeyVibration.clamp(value)).apply() }
    /** The percent typing taps play at, or null for the usual tap (the lab off). */
    val vibrationPercent: Int? get() = if (keyVibration) keyVibrationPercent else null
    /** Settings › Keyboard › Height: Normal until another step is chosen. */
    var height: KeyboardHeight
        get() = KeyboardHeight.of(prefs.getString(HEIGHT, null))
        set(value) { prefs.edit().putString(HEIGHT, value.key).apply() }
    /** Labs › Keyboard › Hold delay: Default (today's timing) until another step is chosen. */
    var holdDelay: HoldDelay
        get() = HoldDelay.of(prefs.getString(HOLD_DELAY, null))
        set(value) { prefs.edit().putString(HOLD_DELAY, value.key).apply() }
    /** Labs › Keyboard › Key colors: the keys in [keyColor]'s colours, off by default. */
    var keyColors: Boolean
        get() = prefs.getBoolean(KEY_COLORS, false)
        set(value) { prefs.edit().putBoolean(KEY_COLORS, value).apply() }
    /** Labs › Keyboard › Key colors › Color: Automatic until a theme is chosen; kept while the lab is off. */
    var keyColor: KeyColor
        get() = KeyColor.of(prefs.getString(KEY_COLOR, null))
        set(value) { prefs.edit().putString(KEY_COLOR, value.key).apply() }
    /** The colours the keys are drawn in: [keyColor] while the lab is on, else Automatic. */
    val drawnKeyColor get() = if (keyColors) keyColor else KeyColor.Automatic
    /** Labs › Keyboard › Hardware keyboard: with a Bluetooth or USB keyboard attached, Hex keeps a strip with the mic
     * and the suggestions instead of letting Android hide the whole input view, and reads the physical keys' typing
     * through its own autocorrect ([com.materialapps.keyboard.keyboard.HardwareKeyboard]). Off by default; off, no physical key is
     * read and the input view is Android's to hide. */
    var hardwareKeyboard: Boolean
        get() = prefs.getBoolean(HARDWARE_KEYBOARD, false)
        set(value) { prefs.edit().putBoolean(HARDWARE_KEYBOARD, value).apply() }
    /** Labs › Keyboard › Test keyboard on Home: the practice field moves from Keyboard to Home (#2801). Off by default. */
    var testKeyboardOnHome: Boolean
        get() = prefs.getBoolean(TEST_KEYBOARD_ON_HOME, false)
        set(value) { prefs.edit().putBoolean(TEST_KEYBOARD_ON_HOME, value).apply() }

    // Remember only explicit rejection of this exact pair in this language; never save typed text.
    private fun pair(language: String, original: String, replacement: String): String {
        // A smart apostrophe counts as the straight one it replaces, so rejecting a fix twice still
        // blocks it when the keyboard inserts the fix's curly spelling.
        val bytes = (language + "\u0000" + original.lowercase(Locale.ROOT).replace('\u2019', '\'') + "\u0000" +
            replacement.lowercase(Locale.ROOT).replace('\u2019', '\'')).toByteArray()
        return Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-256").digest(bytes))
    }
    fun blocked(language: String, original: String, replacement: String) =
        prefs.getInt(pair(language, original, replacement), 0) >= 2
    fun undo(language: String, original: String, replacement: String) {
        val key = pair(language, original, replacement)
        prefs.edit().putInt(key, (prefs.getInt(key, 0) + 1).coerceAtMost(2)).apply()
    }
    companion object {
        const val SUGGEST_SWEAR_WORDS = "suggestSwearWords"
        const val SUGGESTIONS = "suggestions"
        const val DOUBLE_SPACE_PERIOD = "doubleSpacePeriod"
        const val KEY_SOUND = "keySound"
        const val LAYOUT = "layout"
        const val ENABLED_LAYOUTS = "enabled_layouts"
        const val NUMBER_ROW = "numberRow"
        const val ACTION_BAR_LEFT = "actionBarLeft"
        const val ACTION_BAR_MODE = "actionBarMode"
        const val ACTION_BAR_OPEN = "actionBarOpen"
        const val ACTION_UNDO = "actionUndo"
        const val ACTION_REDO = "actionRedo"
        const val ACTION_SELECT_ALL = "actionSelectAll"
        const val ACTION_COPY = "actionCopy"
        const val ACTION_PASTE = "actionPaste"
        const val ACTION_CLIPBOARD = "actionClipboard"
        const val ACTION_ONE_HANDED = "actionOneHanded"
        const val ACTION_SETTINGS = "actionSettings"
        const val ACTION_ORDER = "actionOrder"
        const val ONE_HANDED = "oneHanded"
        const val ONE_HANDED_LEFT = "oneHandedLeft"
        const val LOCAL_CURRENCY = "localCurrency"
        const val EMOJI_SUGGESTIONS = "emojiSuggestions"
        const val EMOJI_SEARCH = "emojiSearch"
        const val EMOJI_FAVOURITES = "emojiFavourites"
        const val PINNED_EMOJI = "pinnedEmoji"
        const val KEYBOARD_TOOLS = "keyboardTools"
        const val TOOLS_BETWEEN_WORDS = "toolsBetweenWords"
        const val SMART_QUOTES = "smartQuotes"
        const val SWIPE_DELETE_LETTERS = "swipeDeleteLetters"
        const val DELETE_WORDS = "deleteWords"
        const val DELETE_WORDS_DELAY = "deleteWordsDelay"
        const val DELETE_WORDS_SPEEDUP = "deleteWordsSpeedup"
        const val SPACE_HOLD_CURSOR = "spaceHoldCursor"
        const val MARKS_TAKE_FIX_SPACE = "marksTakeFixSpace"
        const val MARKS_KEEP_SPACE = "marksKeepSpace"
        const val HOLD_CLICK = "holdClick"
        const val SLIDE_TICKS = "slideTicks"
        const val CLOSING_QUOTE_TAKES_SPACE = "closingQuoteTakesSpace"
        const val SWIFTKEY_LAYOUT = "swiftKeyLayout"
        const val COMPACT_GERMAN = "compactGerman"
        const val LEARN_WORDS = "learnWords"
        const val ADAPTIVE_TOUCH = "adaptiveTouch"
        const val FAST_TAPS = "fastTaps"
        const val FAST_TAPS_GAIN = "fastTapsGain"
        const val LETTER_SPACES = "letterSpaces"
        const val SHIFTED_WORDS = "shiftedWords"
        const val USE_IMPORTED_WORDS = "importedWords"
        /** A counter [ImportedWords] bumps whenever the imported list changes, so the keyboard reads it again. */
        const val IMPORTED_WORDS = "importedWordsRevision"
        /** How many imported words are kept, saved with them. */
        const val IMPORTED_WORDS_COUNT = "importedWordsCount"
        const val PASSWORD_MANAGER_SUGGESTIONS = "passwordManagerSuggestions"
        const val CLIPBOARD_HISTORY = "clipboardHistory"
        const val CLIPBOARD_RETENTION = "clipboardRetention"
        const val OFFER_COPIED = "offerCopied"
        const val HEIGHT = "keyboardHeight"
        const val HOLD_DELAY = "holdDelay"
        const val HOLD_SPACE = "holdSpace"
        const val VOLUME_IN_MENU = "volumeInMenu"
        const val KEY_CLICK_VOLUME = "keyClickVolume"
        const val KEY_CLICK_PERCENT = "keyClickPercent"
        const val KEY_VIBRATION = "keyVibration"
        const val KEY_VIBRATION_PERCENT = "keyVibrationPercent"
        const val KEY_COLORS = "keyColors"
        const val KEY_COLOR = "keyColor"
        const val HARDWARE_KEYBOARD = "hardwareKeyboard"
        const val TEST_KEYBOARD_ON_HOME = "testKeyboardOnHome"
    }
}
