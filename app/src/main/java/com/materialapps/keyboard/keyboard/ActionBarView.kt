package com.materialapps.keyboard.keyboard

import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import com.materialapps.keyboard.R
import kotlin.math.roundToInt

/** The expand chevron's rotation for [fraction] of the bar's slide: `>` collapsed and `^` expanded when the
 * button sits at the left end, `<` and `^` when it sits at the right, turning the short way between them. */
internal fun chevronRotation(left: Boolean, fraction: Float): Float {
    val clamped = fraction.coerceIn(0f, 1f)
    val base = if (left) 0f else 180f
    val step = if (left) -90f else 90f
    return base + step * clamped
}

/** The Action Bar's scrollable tools in display order: the stored tools, reversed when the bar is anchored on the
 * right so the first stored tool stays next to the chevron. Menu is pinned outside this row, at the chevron side. */
internal fun actionBarToolOrder(stored: List<String>, left: Boolean): List<String> =
    if (left) stored else stored.asReversed()

/** The Action Bar: a row of tool icons opened by the strip's expand chevron. Keyboard › Action bar position
 * puts it either in its own row above the suggestion strip (the default: the keyboard grows upward by the bar's
 * height, and suggestions stay visible below it) or sliding over the strip inside the top container (height
 * unchanged). Its own background is the opaque keyboard colour; collapsed it is hidden. Which tools show is each
 * tool's TypingPreferences action pref; Menu (the keyboard menu root) always shows and cannot be hidden, pinned
 * outside the horizontally scrollable tool row on the chevron's side (left-anchored: pinned left and the tools
 * follow; mirrored: pinned right and the reversed tools scroll to that end). Tools sit directly on the bar at
 * rest (no circle); a pressed tool shows a round pressed-colour circle and a selected tool shows a short ink
 * underline bar under its icon. Undo, Redo, Copy and Paste dim and stop taking taps while unavailable. */
internal class ActionBarView(context: Context, private val ime: HexKeyboard, private val host: KeyboardView,
                             private val palette: KeyboardPalette) : LinearLayout(context) {
    private fun dp(value: Int) = (value * resources.displayMetrics.density).roundToInt()
    private fun dpf(value: Float) = (value * resources.displayMetrics.density).roundToInt()
    private val ink = palette.color(R.color.ink)
    private val pill = (KeyboardMetrics.PILL * resources.displayMetrics.density).roundToInt()
    private val dividerPaint = Paint().apply { color = palette.color(R.color.rule); style = Paint.Style.FILL }
    /** This bar's height: the strip's, portrait or landscape as the strip uses. */
    val barHeight = (if (resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE)
        KeyboardMetrics.STRIP_LANDSCAPE else KeyboardMetrics.STRIP) * resources.displayMetrics.density

    /** The horizontally scrollable tools, with fading edges as before. */
    private val scroll = HorizontalScrollView(context).apply {
        isHorizontalScrollBarEnabled = false
        isHorizontalFadingEdgeEnabled = true
        setFadingEdgeLength(dp(12))
        isFillViewport = true
        setBackgroundColor(palette.color(R.color.keyboard))
    }
    private val row = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL or Gravity.START
        setPadding(dp(4), 0, dp(4), 0)
    }
    /** The pinned Menu cell, outside the scrollable row and on the chevron's side. */
    private val menuSlot = FrameLayout(context)
    /** Whether the tool row is mirrored to the right-hand end (Keyboard › Expand button on the left off). */
    private var mirroredSide = false
    /** Whether a 1px rule separates the bar from the keys below (row placement only). */
    private var drawsDivider = false
    /** The icon tint: ink in every state (selection is shown by the underline, never an inverted colour). */
    private val iconTint = ColorStateList.valueOf(ink)

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setBackgroundColor(palette.color(R.color.keyboard))
        scroll.addView(row, HorizontalScrollView.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT))
        applySideOrder()
        visibility = INVISIBLE
    }

    /** Puts the pinned Menu on the chevron side: left when left-anchored, right when mirrored. The scrollable
     * tool row fills the remaining width. */
    private fun applySideOrder() {
        val scrollParams = LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
        val menuParams = LayoutParams(dp(48), ViewGroup.LayoutParams.MATCH_PARENT)
        val scrollFirst = mirroredSide
        if (childCount == 2 && (getChildAt(0) === scroll) == scrollFirst) return
        removeAllViews()
        if (scrollFirst) {
            addView(scroll, scrollParams)
            addView(menuSlot, menuParams)
        } else {
            addView(menuSlot, menuParams)
            addView(scroll, scrollParams)
        }
    }

    /** Whether the tools have been built yet: built lazily on first expand, rebuilt only on pref changes. */
    private var built = false
    /** The tool buttons by action id (Undo, Redo, Copy, Paste), to dim or light them without a rebuild. */
    private val toolButtons = HashMap<String, View>()
    private var historyCanUndo = false
    private var historyCanRedo = false
    private var toolCanCopy = false
    private var toolCanPaste = false

    fun ensureBuilt() {
        if (!built) rebuild() else refreshToolAvailability()
    }

    /** Undo/Redo follow the keyboard's own edit history, Copy follows the editor's selection and Paste follows the
     * primary clipboard: unavailable tools dim and stop taking taps, keeping their names. Remembers the state
     * for a later rebuild. */
    fun updateToolAvailability(canUndo: Boolean, canRedo: Boolean, canCopy: Boolean, canPaste: Boolean) {
        if (historyCanUndo == canUndo && historyCanRedo == canRedo &&
            toolCanCopy == canCopy && toolCanPaste == canPaste) return
        historyCanUndo = canUndo
        historyCanRedo = canRedo
        toolCanCopy = canCopy
        toolCanPaste = canPaste
        setToolEnabled(toolButtons["undo"], canUndo)
        setToolEnabled(toolButtons["redo"], canRedo)
        setToolEnabled(toolButtons["copy"], canCopy)
        setToolEnabled(toolButtons["paste"], canPaste)
    }

    private fun refreshToolAvailability() =
        updateToolAvailability(ime.engine.canUndo, ime.engine.canRedo, ime.engine.canCopy, ime.hasClipboard())

    private fun setToolEnabled(button: View?, enabled: Boolean) {
        button ?: return
        button.isEnabled = enabled
        button.isClickable = enabled
        button.alpha = if (enabled) 1f else 0.45f
    }

    /** Mirrors the tool order, alignment and pinned Menu side to the right-hand end when the expand button is on
     * the right. Applies in both placements; switching side while the bar is open rebuilds in the new order. */
    fun setMirrored(mirrored: Boolean) {
        if (mirroredSide != mirrored) {
            mirroredSide = mirrored
            applySideOrder()
            applyRowAlignment()
            if (built) rebuild() else scrollToChevronEnd()
            return
        }
        applyRowAlignment()
        scrollToChevronEnd()
    }

    /** Row placement draws a 1px divider below the bar (above the strip); overlay placement sits over the strip without one. */
    fun setRowMode(inRow: Boolean) {
        if (drawsDivider != inRow) {
            drawsDivider = inRow
            invalidate()
        }
    }

    /** Rebuilds the tools from the preferences, in the stored order; Menu is always pinned at the chevron side and
     * always visible; the scrollable order is mirrored when the expand button is on the right. */
    fun rebuild() {
        built = true
        toolButtons.clear()
        row.removeAllViews()
        menuSlot.removeAllViews()
        val f = ime.feedback
        historyCanUndo = ime.engine.canUndo
        historyCanRedo = ime.engine.canRedo
        toolCanCopy = ime.engine.canCopy
        toolCanPaste = ime.hasClipboard()
        for (id in actionBarToolOrder(f.actionOrder, left = !mirroredSide)) {
            val item: View? = when (id) {
                "undo" -> if (f.actionUndo) tool(R.drawable.ic_undo, R.string.keyboard_action_undo,
                    enabled = historyCanUndo, key = "undo") { ime.undoText() } else null
                "redo" -> if (f.actionRedo) tool(R.drawable.ic_undo, R.string.keyboard_action_redo,
                    enabled = historyCanRedo, mirrored = true, key = "redo") { ime.redoText() } else null
                "selectAll" -> if (f.actionSelectAll) tool(R.drawable.ic_select_all, R.string.keyboard_action_select_all) { ime.selectAllText() } else null
                "copy" -> if (f.actionCopy) tool(R.drawable.ic_copy, R.string.keyboard_tool_copy,
                    enabled = toolCanCopy, key = "copy") { ime.copySelection() } else null
                "paste" -> if (f.actionPaste) tool(R.drawable.ic_paste, R.string.keyboard_tool_paste,
                    enabled = toolCanPaste, key = "paste") { ime.pasteClipboard() } else null
                "clipboard" -> if (f.actionClipboard) tool(R.drawable.ic_clipboard, R.string.keyboard_menu_clipboard) { host.openClipboard() } else null
                "oneHanded" -> if (f.actionOneHanded) {
                    // One-handed mode: tap toggles it; a long-press while it is on switches its side (off, a hold
                    // does nothing, since there is no side to switch yet). Rebuild posted: never remove the view
                    // dispatching the click or long-press.
                    val switchSide: (() -> Unit)? = if (f.oneHanded) {
                        { ime.feedback.oneHandedLeft = !ime.feedback.oneHandedLeft; post { rebuild() } }
                    } else null
                    tool(R.drawable.ic_one_handed,
                        if (f.oneHanded) R.string.keyboard_one_handed_on else R.string.keyboard_one_handed_off,
                        selected = f.oneHanded,
                        longPress = switchSide) {
                        ime.feedback.oneHanded = !ime.feedback.oneHanded
                        post { rebuild() }
                    }
                } else null
                "settings" -> if (f.actionSettings) tool(R.drawable.ic_settings, R.string.keyboard_tool_settings) { ime.openKeyboardSettings() } else null
                else -> null
            }
            if (item != null) row.addView(item, LinearLayout.LayoutParams(dp(48), ViewGroup.LayoutParams.MATCH_PARENT))
        }
        // Menu always shows, pinned at the chevron side outside the scrollable tools.
        menuSlot.addView(tool(R.drawable.ic_menu, R.string.keyboard_action_menu) { host.openMenu() },
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        applyRowAlignment()
        applyToolSelection()
        scrollToChevronEnd()
    }

    /** One Action Bar tool: its icon in a 48dp cell, named for TalkBack (with ", on" while selected). The cell
     * has no background at rest; holding it shows a round pressed-colour circle under the icon, and a selected
     * tool (one-handed mode on) shows a short ink underline bar at the bottom of the cell. Disabled tools are
     * dimmed placeholders. */
    private fun tool(res: Int, label: Int, enabled: Boolean = true, mirrored: Boolean = false, selected: Boolean = false,
                     longPress: (() -> Unit)? = null, key: String? = null, action: () -> Unit): View {
        val description = context.getString(label) +
            if (selected && label != R.string.keyboard_one_handed_on) ", " + context.getString(R.string.keyboard_on) else ""
        val button = TouchFrameLayout(context, dp(48)).apply {
            isFocusable = true
            isEnabled = enabled
            contentDescription = description
            if (!enabled) alpha = 0.45f
            setOnClickListener { action() }
            if (longPress != null) setOnLongClickListener { longPress(); true }
            isClickable = enabled
        }
        if (key != null) toolButtons[key] = button
        val pillView = View(context).apply {
            isDuplicateParentStateEnabled = true
            background = pressable()
        }
        button.addView(pillView, FrameLayout.LayoutParams(pill, pill, Gravity.CENTER))
        val icon = ImageView(context).apply {
            setImageResource(res)
            imageTintList = iconTint
            isDuplicateParentStateEnabled = true
            if (mirrored) scaleX = -1f
        }
        button.addView(icon, FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER))
        // A selected tool's indicator: a short rounded ink bar under the icon, inside the 48dp cell. Selection
        // sets the explicit state and this view's visibility; no pill or inverted tint is drawn in either state.
        val underline = View(context).apply {
            background = shape(ink, dpf(1.25f).toFloat())
            visibility = if (selected) VISIBLE else GONE
        }
        button.addView(underline, FrameLayout.LayoutParams(dp(16), dpf(2.5f), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
            bottomMargin = dpf(4f)
        })
        button.isSelected = selected
        button.tag = selected
        return button
    }

    /** Re-applies each tool's selected state to its button and children (icon, pressed circle, underline) after
     * a rebuild or a tool toggle. */
    private fun applyToolSelection() {
        for (i in 0 until row.childCount) {
            val tool = row.getChildAt(i)
            val selected = tool.tag as? Boolean ?: continue
            tool.isSelected = selected
            val group = tool as? ViewGroup ?: continue
            for (j in 0 until group.childCount) group.getChildAt(j).isSelected = selected
        }
    }

    /** Aligns the row to the chevron's end, keeping it at least as wide as the viewport so short rows end-align. */
    private fun applyRowAlignment() {
        row.gravity = Gravity.CENTER_VERTICAL or (if (mirroredSide) Gravity.END else Gravity.START)
        val viewport = if (scroll.width > 0) scroll.width else (width - dp(48)).coerceAtLeast(0)
        if (viewport > 0) row.minimumWidth = viewport
    }

    /** Mirrored, the row opens at its chevron-side (right) end; left-anchored it stays at the start. */
    private fun scrollToChevronEnd() {
        post {
            val viewport = if (scroll.width > 0) scroll.width else (width - dp(48)).coerceAtLeast(0)
            val target = if (mirroredSide) (row.width - viewport).coerceAtLeast(0) else 0
            if (scroll.scrollX != target) scroll.scrollTo(target, 0)
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        applyRowAlignment()
        scrollToChevronEnd()
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(changed, l, t, r, b)
        applyRowAlignment()
        if (mirroredSide) {
            val viewport = if (scroll.width > 0) scroll.width else (width - dp(48)).coerceAtLeast(0)
            val target = (row.width - viewport).coerceAtLeast(0)
            if (scroll.scrollX != target) scroll.scrollTo(target, 0)
        } else if (scroll.scrollX != 0) {
            scroll.scrollTo(0, 0)
        }
    }

    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        if (drawsDivider && height > 0) canvas.drawRect(0f, (height - 1).toFloat(), width.toFloat(), height.toFloat(), dividerPaint)
    }

    private fun shape(fill: Int, radius: Float) = GradientDrawable().apply { setColor(fill); cornerRadius = radius }
    /** A tool's press feedback: nothing at rest, a round pressed-colour circle only while held. Each state is
     * built by shape() directly: calling shape() inside GradientDrawable().apply would resolve to this class's
     * shape() and leave empty, invisible drawables in every state. */
    private fun pressable() = StateListDrawable().apply {
        addState(intArrayOf(android.R.attr.state_pressed), shape(palette.color(R.color.pressed), pill / 2f))
        addState(intArrayOf(), ColorDrawable(Color.TRANSPARENT))
    }
}
