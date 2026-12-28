package com.materialapps.keyboard.keyboard

import android.content.ClipboardManager
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.text.TextPaint
import android.text.TextUtils
import android.util.DisplayMetrics
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.materialapps.keyboard.R
import com.materialapps.keyboard.typing.Suggestion
import com.materialapps.keyboard.useInter
import com.materialapps.keyboard.useUnbounded
import kotlin.math.ceil
import kotlin.math.roundToInt

/** The strip above the keys, with an expand button at its preferred end opening the functions menu (the
 * Action Bar in its own row above the strip or inline over it, or the Hex menu). It shows three suggestions
 * (the likeliest, or the autocorrection in a small chip, in the middle) or a hint and the menu label; while
 * the menu is choosing, its page title shows left-aligned beside the expand button, which becomes a close X.
 * [compact] is Labs › Keyboard › Hardware keyboard's strip without keys: no menu title, and no tools or emoji
 * panel whose page the keys are needed for. */
internal class StripView(context: Context, private val ime: HexKeyboard, private val host: KeyboardView,
                         private val palette: KeyboardPalette, private val compact: Boolean = false) : FrameLayout(context) {
    private val density = resources.displayMetrics.density
    private fun dp(value: Int) = (value * density).roundToInt()
    private fun px(value: Float) = (value * density).roundToInt()
    private fun color(id: Int) = palette.color(id)
    private val ink = color(R.color.ink)
    private val quiet = color(R.color.quiet)
    private val key = color(R.color.key)
    private val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val stripHeight = px(if (landscape) KeyboardMetrics.STRIP_LANDSCAPE else KeyboardMetrics.STRIP)
    private val centre = px(if (landscape) KeyboardMetrics.STRIP_CENTER_LANDSCAPE else KeyboardMetrics.STRIP_CENTER)
    private val side = px(KeyboardMetrics.SIDE)
    private val chevronWidth = px(KeyboardMetrics.EXPAND_KEY)
    private val pill = px(KeyboardMetrics.PILL)

    private val idleRow = LinearLayout(context)
    private val statusText = TextView(context)
    private val slotRow = LinearLayout(context)
    // Android's inline autofill suggestions (Labs › Keyboard › Password manager suggestions), in the
    // slots' place while the service has any: its own chips, which Hex lays out and never reads.
    private val inlineArea = LinearLayout(context)
    private val inlineRow = HorizontalScrollView(context)
    private val inlineChips = LinearLayout(context)
    // Pinned suggestions may not scroll (Android's inline contract), so they sit at the area's edge.
    private val inlinePinned = LinearLayout(context)
    private val slotViews = List(3) { TouchFrameLayout(context, px(48f)) }
    private val words = List(3) { Word(context) }
    private val measurePaint = TextPaint()
    private val dividers = List(2) { View(context) }
    private var offered = arrayOfNulls<String>(3)
    private val menuTitle = TextView(context)
    // The tools in the hint's place while the strip has nothing else to show (Labs › Keyboard ›
    // Keyboard tools): emoji, paste, Hex's Keyboard settings and undo of the last autocorrection.
    private val toolsRow = LinearLayout(context)
    private val toolEmoji = toolButton(R.drawable.ic_emoji, R.string.keyboard_emoji) { host.openEmoji() }
    private val toolPaste = toolButton(R.drawable.ic_paste, R.string.keyboard_tool_paste) { ime.pasteClipboard() }
    private val toolClipboard = toolButton(R.drawable.ic_clipboard, R.string.keyboard_menu_clipboard) { host.openClipboard() }
    private val toolSettings = toolButton(R.drawable.ic_settings, R.string.keyboard_tool_settings) { ime.openKeyboardSettings() }
    private val toolUndo = toolButton(R.drawable.ic_undo, R.string.keyboard_tool_undo) { ime.engine.undoAutocorrection() }
    // The always-available undo of the last autocorrection, beside the menu label whatever the Keyboard tools lab
    // or suggestions show; also present while the suggestions that follow an autocorrection fill the slots.
    private val undoChip = toolButton(R.drawable.ic_undo, R.string.keyboard_tool_undo) { ime.engine.undoAutocorrection() }
    private val clipboard = context.getSystemService(ClipboardManager::class.java)
    // Labs › Keyboard › Keyboard tools between words: a key at the line's start that swaps the suggestions for the
    // tools and back. The tools stay until the suggestions change (typing, a pick, another field).
    private val toolsKey = toolButton(R.drawable.ic_tools, R.string.keyboard_tools_show) { toolsPinned = !toolsPinned; update() }
    private var toolsPinned = false
    // A dismissible line in the hint's place (Hex Preview's update): it goes for this field once typing starts.
    private val noticeRow = LinearLayout(context)
    private val noticeText = TextView(context)
    private val noticeClose = TouchFrameLayout(context, px(48f))
    private var notice: StripNotice? = null
    // Labs › Keyboard › Offer what I just copied: the text copied in the last 2 minutes, once, in the tools' place.
    private val copyRow = LinearLayout(context)
    private val copyChip = TextView(context)
    private val copyClose = TouchFrameLayout(context, px(48f))
    private var copy: CopiedText? = null
    private val copyExpired = Runnable { update() }

    private val holdHint = context.getString(R.string.keyboard_hint_hold)
    var hint = holdHint
        private set
    /** The Hex menu replaces the keys. */
    var choosing = false
    /** The strip control a touch in an expanded hit area went to, kept for its gesture. */
    private var expandedTarget: View? = null
    private var expandedDownX = 0f
    private var expandedDownY = 0f
    private var expandedCanceled = false
    private val hitRect = Rect()

    /** The expand button: an X while the menu is choosing (closes it), else toggles the Action Bar. */
    val expandKey = toolButton(R.drawable.ic_chevron_right, R.string.keyboard_expand_actions) {
        if (choosing) host.closeMenu() else setExpanded(!barOpen, persist = true)
    }
    /** Whether the inline Action Bar in the strip's line is showing. */
    var barOpen = false
        private set

    /** The current menu page's title, shown beside the expand button while choosing. */
    private var pageTitle = ""
    /** Whether the current menu page is the root (its title is plain text, not a back action). */
    private var pageAtRoot = false

    init {
        // Everything centres on the line Gboard's toolbar icons sit on, a little above the middle.
        setPadding(0, 0, 0, (stripHeight - 2 * centre).coerceAtLeast(0))
        clipChildren = false

        statusText.apply {
            useInter(500); setTextColor(quiet); setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14f); maxLines = 1; ellipsize = TextUtils.TruncateAt.END
            gravity = Gravity.CENTER_VERTICAL; setPadding(dp(10), 0, dp(4), 0)
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
            setOnClickListener { if (choosing) host.backInMenu() }
        }
        toolsKey.visibility = GONE
        idleRow.addView(toolsKey, LinearLayout.LayoutParams(dp(40), -1))
        idleRow.addView(statusText, LinearLayout.LayoutParams(0, -1, 1f))
        noticeText.apply {
            // Two lines when it must, shrinking from 14 dp down to 10 only as far as it must, as a dictation's note beside
            // the ↶ chip does: "Swipe typing isn’t available in Nederlands yet" names its language even at 360 dp.
            useInter(500); setTextColor(ink); maxLines = 2; ellipsize = TextUtils.TruncateAt.END
            includeFontPadding = false; setLineSpacing(0f, 0.85f)
            setAutoSizeTextTypeUniformWithConfiguration(10, 14, 1, TypedValue.COMPLEX_UNIT_DIP)
            gravity = Gravity.CENTER_VERTICAL; setPadding(dp(10), 0, dp(4), 0); isFocusable = true
            setOnClickListener { notice?.let { notice = null; update(); it.tap() } }
        }
        noticeClose.apply {
            isFocusable = true
            addView(icon(R.drawable.ic_cancel), LayoutParams(dp(16), dp(16), Gravity.CENTER))
            setOnClickListener { notice?.let { notice = null; update(); it.dismiss() } }
        }
        noticeRow.addView(noticeText, LinearLayout.LayoutParams(0, -1, 1f))
        noticeRow.addView(noticeClose, LinearLayout.LayoutParams(dp(40), -1))
        noticeRow.visibility = GONE
        idleRow.addView(noticeRow, LinearLayout.LayoutParams(0, -1, 1f))
        for (i in 0..2) {
            if (i > 0) slotRow.addView(dividers[i - 1].apply { setBackgroundColor(color(R.color.rule)) },
                LinearLayout.LayoutParams(maxOf(1, dp(1) / 2 + 1), dp(20)).apply { gravity = Gravity.CENTER_VERTICAL })
            words[i].apply {
                useInter(450); gravity = Gravity.CENTER; setTextColor(ink); setTextSize(TypedValue.COMPLEX_UNIT_DIP, StripText.SIZE)
                maxLines = 1; ellipsize = TextUtils.TruncateAt.END; includeFontPadding = false
                setPadding(dp(10), 0, dp(10), 0); importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
            }
            slotViews[i].apply {
                isFocusable = true
                setOnClickListener { host.flushRollover(); offered[i]?.let(ime.engine::pickSuggestion) }
                addView(words[i], LayoutParams(LayoutParams.WRAP_CONTENT, dp(30), Gravity.CENTER))
            }
            slotRow.addView(slotViews[i], LinearLayout.LayoutParams(0, -1, 1f))
        }
        idleRow.addView(slotRow, LinearLayout.LayoutParams(0, -1, 1f))
        inlineArea.orientation = LinearLayout.HORIZONTAL
        inlineArea.gravity = Gravity.CENTER_VERTICAL
        inlineChips.gravity = Gravity.CENTER_VERTICAL
        inlineRow.isHorizontalScrollBarEnabled = false
        inlineRow.addView(inlineChips, FrameLayout.LayoutParams(LayoutParams.WRAP_CONTENT, -1))
        inlineArea.addView(inlineRow, LinearLayout.LayoutParams(0, -1, 1f))
        inlinePinned.gravity = Gravity.CENTER_VERTICAL
        inlineArea.addView(inlinePinned, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, -1))
        inlineArea.visibility = GONE
        idleRow.addView(inlineArea, LinearLayout.LayoutParams(0, -1, 1f))
        toolsRow.gravity = Gravity.CENTER_VERTICAL
        listOf(toolEmoji, toolPaste, toolClipboard, toolSettings, toolUndo).forEach {
            toolsRow.addView(it, LinearLayout.LayoutParams(dp(40), -1))
        }
        toolsRow.visibility = GONE
        idleRow.addView(toolsRow, LinearLayout.LayoutParams(0, -1, 1f))
        copyChip.apply {
            useInter(500); setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14f); setTextColor(ink)
            maxLines = 1; ellipsize = TextUtils.TruncateAt.END
            gravity = Gravity.CENTER_VERTICAL; includeFontPadding = false; isFocusable = true
            background = shape(key, dp(15).toFloat()); setPadding(dp(12), 0, dp(14), 0)
            compoundDrawablePadding = dp(6)
            setCompoundDrawablesRelativeWithIntrinsicBounds(context.getDrawable(R.drawable.ic_clipboard)?.mutate()?.apply {
                setTint(ink); setBounds(0, 0, dp(16), dp(16))
            }, null, null, null)
            setOnClickListener { host.flushRollover(); copy?.let { ClipboardHistory.offered(it.copiedAt); copy = null; ime.pasteCopied(it.text); update() } }
        }
        copyClose.apply {
            isFocusable = true; contentDescription = context.getString(R.string.keyboard_note_dismiss)
            addView(icon(R.drawable.ic_cancel), LayoutParams(dp(16), dp(16), Gravity.CENTER))
            setOnClickListener { copy?.let { ClipboardHistory.offered(it.copiedAt); copy = null; update() } }
        }
        copyRow.gravity = Gravity.CENTER_VERTICAL
        copyRow.addView(copyChip, LinearLayout.LayoutParams(0, dp(30), 1f).apply {
            marginStart = dp(4)
        })
        copyRow.addView(copyClose, LinearLayout.LayoutParams(dp(40), -1))
        copyRow.visibility = GONE
        idleRow.addView(copyRow, LinearLayout.LayoutParams(0, -1, 1f))
        menuTitle.apply {
            useUnbounded(500); gravity = Gravity.CENTER; setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14f); setTextColor(ink)
            setPadding(dp(8), 0, dp(8), 0); minimumWidth = dp(40)
            compoundDrawablePadding = dp(4)
            maxLines = 1; ellipsize = TextUtils.TruncateAt.END
            // While choosing, a subpage's title/arrow goes back a page; closed, the label opens the keyboard menu.
            setOnClickListener {
                if (choosing) { if (!pageAtRoot) host.backInMenu() } else host.openMenu()
            }
        }
        idleRow.addView(undoChip, LinearLayout.LayoutParams(dp(40), -1))
        undoChip.visibility = GONE
        idleRow.addView(menuTitle, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, -1))
        if (compact) menuTitle.visibility = GONE
        addView(idleRow, LayoutParams(-1, -1))

        placeSlots()
    }

    /** The Action Bar opened or closed: the bar slides up into its row above the strip or over the strip as
     * Keyboard › Action bar position chooses; the expand button stays a chevron (rotated by the slide in
     * KeyboardView) and becomes the close X only while the Hex menu is choosing.
     * [persist] is true only for a person's own toggle (the chevron), saving the bar's open state across
     * keyboard closes; internal hides (menu, emoji, placement restore) leave the preference alone.
     * [animate] false applies the state instantly (restoring the stored state without a slide). */
    fun setExpanded(expanded: Boolean, persist: Boolean = false, animate: Boolean = true) {
        barOpen = expanded
        if (persist) ime.feedback.actionBarOpen = expanded
        host.setActionBarVisible(expanded, animate)
    }

    /** Clears only the chevron's side of the strip for it: the expand chevron sits at the start when Keyboard ›
     * Expand button on the left is on, else at the end (KeyboardView.positionChevron). Nothing is reserved at
     * the other end and compact has no chevron. */
    fun placeSlots() {
        val left = ime.feedback.actionBarLeft
        val reserve = if (compact) 0 else chevronWidth
        (idleRow.layoutParams as LayoutParams).apply {
            marginStart = side + (if (left) reserve else 0)
            marginEnd = side + (if (left) 0 else reserve)
        }
        placeTitle()
    }

    /** The slots left to right, as placed ([Suggestion.place], [SteadyStrip]): with what was typed among
     * them, typed in quotes on the left then the fix (in a chip) or the likeliest word in the middle;
     * otherwise the likeliest word in the middle and the next on the left, as Gboard and iPhone place
     * them. The emoji always keeps the last slot (Labs › Keyboard › Emoji suggestions). */
    fun suggestions(slots: List<Suggestion?>) {
        // Typing or swiping started: the suggestions (a swipe's word so far) matter more than the notice, which comes
        // back in the next field.
        if (slots.any { it?.kind == Suggestion.Kind.Typed } || ime.engine.swiping) notice = null
        val shown = List(Suggestion.SLOTS) { slots.getOrNull(it) }
        val next = Array(Suggestion.SLOTS) { shown[it]?.text }
        // New suggestions (a letter typed, a word picked, another field) bring them back from the tools key's swap.
        if (!next.contentEquals(offered)) toolsPinned = false
        offered = next
        var chip = -1
        for (i in 0..2) {
            val slot = shown[i]
            val s = slot?.text.orEmpty()
            val typed = slot?.kind == Suggestion.Kind.Typed
            val fix = slot?.kind == Suggestion.Kind.Fix
            val emoji = slot?.kind == Suggestion.Kind.Emoji
            if (fix) chip = i
            this.words[i].text = if (typed) context.getString(R.string.keyboard_literal, s) else s
            this.words[i].background = if (fix) shape(key, dp(15).toFloat()) else null
            slotViews[i].contentDescription = when {
                s.isEmpty() -> null
                typed -> context.getString(R.string.keyboard_keep, s)
                fix -> context.getString(R.string.keyboard_correction, s)
                emoji -> context.getString(R.string.keyboard_suggest_emoji, s)
                else -> context.getString(R.string.keyboard_suggest, s)
            }
            slotViews[i].isEnabled = s.isNotEmpty()
        }
        // A divider only between two filled slots, and never beside the chip.
        val filled = (0..2).map { words[it].text.isNotEmpty() }
        dividers[0].visibility = if (chip == 0 || chip == 1 || !filled[0] || !filled[1]) INVISIBLE else VISIBLE
        dividers[1].visibility = if (chip == 1 || chip == 2 || !filled[1] || !filled[2]) INVISIBLE else VISIBLE
        weigh()
        update()
    }
    /** Each slot's share of the row follows its word's width, so a short word leaves the room a long
     * one needs; a word still wider than its share shrinks ([Word]) before it is ellipsized. A slot
     * never falls below a tappable width. */
    private fun weigh() {
        for (i in 0..2) {
            val word = words[i]
            val params = slotViews[i].layoutParams as LinearLayout.LayoutParams
            val weight = if (word.text.isEmpty()) 0f else maxOf(
                naturalWidth(word) + word.paddingLeft + word.paddingRight, dp(56).toFloat())
            if (params.weight == weight) continue
            params.weight = weight; slotViews[i].layoutParams = params
        }
    }
    /** [word]'s width at the strip's own size, whatever size it shrank to for its last slot. */
    private fun naturalWidth(word: TextView): Float {
        measurePaint.set(word.paint)
        measurePaint.textSize = dpToPx(StripText.SIZE, resources.displayMetrics)
        return measurePaint.measureText(word.text, 0, word.text.length)
    }
    /** The notice showing now, if any. */
    val shownNotice get() = notice
    /** Shows [notice] (or none) in the hint's place until typing starts, a tap or its ✕. */
    fun notice(notice: StripNotice?) {
        this.notice = notice
        noticeText.text = notice?.text; noticeText.contentDescription = notice?.text
        noticeClose.contentDescription = notice?.dismissLabel
        update()
    }
    /** Android's inline autofill suggestions in the slots' place: the service's own views, in its
     * order, which Hex lays out and never reads. [unpinned] scroll and [pinned] stay at their edge.
     * Two empty lists bring the slots and their words back; a note or notice still has the line to
     * itself, and the chips return after it. */
    fun inlineSuggestions(unpinned: List<View>, pinned: List<View>) {
        fillInline(inlineChips, unpinned)
        fillInline(inlinePinned, pinned)
        update()
    }
    /** A chip keeps the size Android inflated it at: InlineContentView has no onMeasure, so its
     * content would measure nothing if this row wrapped it. */
    private fun fillInline(row: LinearLayout, views: List<View>) {
        row.removeAllViews()
        for (view in views) {
            val params = LinearLayout.LayoutParams(view.layoutParams
                ?: ViewGroup.LayoutParams(dp(56), dp(30)))
            params.marginEnd = dp(6)
            row.addView(view, params)
        }
    }
    fun update() {
        val noted = !choosing && notice != null
        // The service's own chips take the slots' place while it has any, and the strip shows nothing
        // else beside them.
        val chips = !choosing && !noted &&
            (inlineChips.childCount > 0 || inlinePinned.childCount > 0)
        val line = !choosing && !chips && !noted && offered.any { it != null }
        val swap = line && ime.feedback.toolsBetweenWords && ime.feedback.keyboardTools && !ime.engine.secure && !compact
        val pinned = swap && toolsPinned
        val show = line && !pinned
        val busy = choosing || show || chips || noted || hint != holdHint
        // Suggestions taking the line (typing started) use up the copy it offered, as a tap or its ✕ does.
        if (show) copy?.let { ClipboardHistory.offered(it.copiedAt) }
        val fresh = JustCopied.offer(enabled = ime.feedback.offerCopied, history = ime.feedback.clipboardHistory,
            tools = ime.feedback.keyboardTools, busy = busy, secure = { ime.engine.secure }, fresh = { ClipboardHistory.fresh(context) })
        showCopy(fresh)
        val tools = if (fresh != null) emptyList() else KeyboardTools.tools(enabled = ime.feedback.keyboardTools,
            busy = busy, secure = { ime.engine.secure },
            emoji = { !compact && ime.engine.emojiAvailable }, canUndo = { ime.engine.canUndoAutocorrection },
            clipboard = { ime.hasClipboard() }, history = { ime.feedback.clipboardHistory })
            // The strip without keys has no page for the clipboard history (it opens the Hex menu's page).
            .filter { !compact || it != StripTool.Clipboard }
        noticeRow.visibility = if (noted) VISIBLE else GONE
        inlineArea.visibility = if (chips) VISIBLE else GONE
        toolsKey.visibility = if (swap) VISIBLE else GONE
        toolsKey.isActivated = pinned
        toolsKey.contentDescription = context.getString(if (pinned) R.string.keyboard_tools_hide else R.string.keyboard_tools_show)
        slotRow.visibility = if (show) VISIBLE else GONE
        toolsRow.visibility = if (tools.isNotEmpty()) VISIBLE else GONE
        toolEmoji.visibility = if (StripTool.Emoji in tools) VISIBLE else GONE
        toolPaste.visibility = if (StripTool.Paste in tools) VISIBLE else GONE
        toolClipboard.visibility = if (StripTool.Clipboard in tools) VISIBLE else GONE
        toolUndo.visibility = if (StripTool.Undo in tools) VISIBLE else GONE
        // An autocorrection still to revert always has its compact Undo chip beside the menu label, unless the
        // tools row already shows the Undo tool in the same state.
        undoChip.visibility = if (!choosing && ime.engine.canUndoAutocorrection && StripTool.Undo !in tools) VISIBLE else GONE
        statusText.visibility = if (!choosing && !show && !chips && !noted && tools.isEmpty() && fresh == null) VISIBLE else GONE
        // While the menu is choosing, the page's title sits inline left-aligned beside the close button instead
        // of the menu label; the title ellipsizes if a locale runs long.
        menuTitle.text = if (choosing) pageTitle else context.getString(if (show || chips) R.string.keyboard_menu_more else R.string.keyboard_menu_open)
        menuTitle.visibility = if (compact) GONE else VISIBLE
    }
    /** Aligns the inline page title to the left: while choosing it stays start-aligned regardless of which side
     * the expand button is on; otherwise the weighted status line pushes the menu label to the end.
     * Closed, the menu label is tappable/focusable and opens the keyboard menu root ("Keyboard menu"). While
     * choosing, a subpage title shows a back arrow, is tappable/focusable and named "<page>, Back"; the root
     * title is plain non-clickable text (the close X and system Back still leave the menu). */
    private fun placeTitle() {
        idleRow.gravity = Gravity.CENTER_VERTICAL or Gravity.START
        val back = choosing && !pageAtRoot
        val tappable = !choosing || back
        menuTitle.isClickable = tappable
        menuTitle.isFocusable = tappable
        when {
            !choosing -> {
                menuTitle.contentDescription = context.getString(R.string.keyboard_menu_open)
                setTitleBackArrow(false)
            }
            back -> {
                menuTitle.contentDescription = pageTitle + ", " + context.getString(R.string.back)
                setTitleBackArrow(true)
            }
            else -> {
                menuTitle.contentDescription = null
                setTitleBackArrow(false)
            }
        }
    }
    /** The chosen subpage's small back arrow before its title (auto-mirrored by the drawable). */
    private fun setTitleBackArrow(show: Boolean) {
        if (show) {
            val arrow = context.getDrawable(R.drawable.ic_back)?.mutate()?.apply {
                setTint(ink)
                setBounds(0, 0, dp(16), dp(16))
            }
            menuTitle.setCompoundDrawablesRelative(arrow, null, null, null)
        } else {
            menuTitle.setCompoundDrawablesRelative(null, null, null, null)
        }
    }
    /** The copy chip shows [fresh] (or goes), and goes by itself once the copy is 2 minutes old. */
    private fun showCopy(fresh: CopiedText?) {
        if (fresh != copy) {
            removeCallbacks(copyExpired)
            copy = fresh
            if (fresh != null) {
                val label = JustCopied.label(fresh.text)
                copyChip.text = label
                copyChip.contentDescription = context.getString(R.string.keyboard_paste_copied, label)
                postDelayed(copyExpired, (fresh.copiedAt + JustCopied.FRESH_MS - System.currentTimeMillis()).coerceAtLeast(0) + 1)
            }
        }
        copyRow.visibility = if (fresh != null) VISIBLE else GONE
    }
    /** The menu opened: the hint line shows its page's title and goes back a page when tapped, and the expand
     * button turns into the close X. */
    fun menuOpened() { statusText.isClickable = true; placeTitle(); host.refreshChevron() }
    fun menuClosed() { statusText.isClickable = false; statusText.text = hint; placeTitle(); host.refreshChevron() }
    /** A menu page's title: stored for the inline label beside the close button and kept on the status line;
     * while choosing it also updates the title's accessible "Back" name and back arrow (not on the root). */
    fun title(text: String, atRoot: Boolean = false) {
        pageTitle = text
        pageAtRoot = atRoot
        statusText.text = text
        if (choosing) {
            menuTitle.text = text
            placeTitle()
        }
    }

    /** The hint line's text: [hint] unless the menu is choosing (when its page title sits on [menuTitle]). */
    fun status(hint: String) {
        this.hint = hint
        if (!choosing) { statusText.isClickable = false; statusText.text = hint }
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(copyExpired)
        super.onDetachedFromWindow()
    }

    /** The strip's own controls that get a 48dp touch target (the expand key is overlaid by KeyboardView). */
    private fun touchTargets(): List<View> = listOf<View>(
        toolsKey, toolEmoji, toolPaste, toolClipboard, toolSettings, toolUndo, undoChip,
        slotViews[0], slotViews[1], slotViews[2], noticeClose, copyClose, menuTitle,
    )

    /** Touches just outside a compact strip control (still inside the strip) in its expanded 48dp hit area are
     * routed to that control; a point already inside any control's real bounds uses normal dispatch so adjacent
     * controls never steal each other's taps. */
    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                expandedTarget = null
                expandedCanceled = false
                if (ev.pointerCount == 1) {
                    val target = expandedTouchTarget(ev.x, ev.y)
                    if (target != null && dispatchToStripTarget(target, ev)) {
                        expandedTarget = target
                        expandedDownX = ev.x
                        expandedDownY = ev.y
                        return true
                    }
                }
            }
            MotionEvent.ACTION_MOVE -> {
                val target = expandedTarget ?: return super.dispatchTouchEvent(ev)
                if (!expandedCanceled) {
                    val slop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
                    val dx = ev.x - expandedDownX
                    val dy = ev.y - expandedDownY
                    if (dx * dx + dy * dy > slop * slop) {
                        val cancel = MotionEvent.obtain(ev).apply { action = MotionEvent.ACTION_CANCEL }
                        dispatchToStripTarget(target, cancel)
                        cancel.recycle()
                        expandedCanceled = true
                    } else {
                        dispatchToStripTarget(target, ev)
                    }
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val target = expandedTarget ?: return super.dispatchTouchEvent(ev)
                if (!expandedCanceled && ev.actionMasked == MotionEvent.ACTION_UP) dispatchToStripTarget(target, ev)
                expandedTarget = null
                expandedCanceled = false
                return true
            }
        }
        if (expandedTarget != null) return dispatchToStripTarget(expandedTarget!!, ev)
        return super.dispatchTouchEvent(ev)
    }

    private fun expandedTouchTarget(x: Float, y: Float): View? {
        val targets = touchTargets()
        val blockers = targets + listOf<View>(copyChip, statusText, noticeText, inlineArea)
        for (target in blockers) {
            if (!target.isShown) continue
            if (!boundsInRoot(target, this, hitRect)) continue
            if (x >= hitRect.left && x < hitRect.right && y >= hitRect.top && y < hitRect.bottom) return null
        }
        val minTouch = px(48f)
        var best: View? = null
        var bestDistance = Float.MAX_VALUE
        for (target in targets) {
            if (!target.isShown || !target.isEnabled || !target.isClickable) continue
            if (!expandedBoundsIn(target, this, minTouch, hitRect)) continue
            if (x >= hitRect.left && x < hitRect.right && y >= hitRect.top && y < hitRect.bottom) {
                val cx = (hitRect.left + hitRect.right) / 2f
                val cy = (hitRect.top + hitRect.bottom) / 2f
                val distance = (x - cx) * (x - cx) + (y - cy) * (y - cy)
                if (distance < bestDistance) { bestDistance = distance; best = target }
            }
        }
        return best
    }

    private fun dispatchToStripTarget(target: View, ev: MotionEvent): Boolean {
        boundsInRoot(target, this, hitRect)
        val localX = (ev.x - hitRect.left).coerceIn(0f, (target.width - 1).coerceAtLeast(0).toFloat())
        val localY = (ev.y - hitRect.top).coerceIn(0f, (target.height - 1).coerceAtLeast(0).toFloat())
        val copy = MotionEvent.obtain(ev)
        copy.setLocation(localX, localY)
        val handled = target.dispatchTouchEvent(copy)
        copy.recycle()
        return handled
    }

    /** A slot's word: [StripText.SIZE] when it fits, smaller (down to [StripText.MIN]) before the
     * strip ellipsizes it. The slot's width arrives as the measure spec, so nothing waits for layout. */
    private class Word(context: Context) : TextView(context) {
        private val measure = TextPaint()

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            if (MeasureSpec.getMode(widthMeasureSpec) != MeasureSpec.UNSPECIFIED) {
                val available = MeasureSpec.getSize(widthMeasureSpec) - compoundPaddingLeft - compoundPaddingRight
                measure.set(paint)
                val fitted = fitTextSize(available.toFloat(), StripText.SIZE, StripText.MIN) { sp ->
                    measure.textSize = dpToPx(sp, resources.displayMetrics)
                    ceil(measure.measureText(text, 0, text.length))
                }
                setTextSize(TypedValue.COMPLEX_UNIT_DIP, fitted)
            }
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        }
    }

    /** One of the strip's tools: its icon on the strip's line, with the cancel key's round press; its touch
     * target reaches at least 48dp in each direction without changing the cell layout. */
    private fun toolButton(res: Int, label: Int, action: () -> Unit) = TouchFrameLayout(context, px(48f)).apply {
        isFocusable = true; contentDescription = context.getString(label)
        addView(View(context).apply { isDuplicateParentStateEnabled = true; background = pressable(android.graphics.Color.TRANSPARENT) },
            FrameLayout.LayoutParams(pill, pill, Gravity.CENTER))
        addView(icon(res), FrameLayout.LayoutParams(dp(19), dp(19), Gravity.CENTER))
        setOnClickListener { host.flushRollover(); action() }
    }
    private fun icon(res: Int) = ImageView(context).apply { setImageResource(res); imageTintList = ColorStateList.valueOf(ink) }
    private fun shape(fill: Int, radius: Float) = GradientDrawable().apply { setColor(fill); cornerRadius = radius }
    private fun pressable(fill: Int) = android.graphics.drawable.StateListDrawable().apply {
        addState(intArrayOf(android.R.attr.state_pressed), GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(color(R.color.pressed)) })
        addState(intArrayOf(), GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(fill) })
    }
}

/** [size] in dp as pixels. The strip's words are in dp, not sp: as Gboard's suggestions (Gboard 15.1, emulator),
 * they keep their size whatever the system font size, so a larger font never crowds the strip. */
private fun dpToPx(size: Float, metrics: DisplayMetrics): Float =
    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, size, metrics)
