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

/** The Action Bar's tools in display order: the stored tools then Menu, reversed when the bar is anchored on the
 * right so the first stored tool stays next to the chevron and Menu moves to the opposite end. */
internal fun actionBarToolOrder(stored: List<String>, left: Boolean): List<String> {
    val order = stored + "menu"
    return if (left) order else order.asReversed()
}

/** The Action Bar: a row of tool icons opened by the strip's expand chevron. Keyboard › Action bar position
 * puts it either in its own row above the suggestion strip (the default: the keyboard grows upward by the bar's
 * height, and suggestions stay visible below it) or sliding over the strip inside the top container (height
 * unchanged). Its own background is the opaque keyboard colour; collapsed it is hidden. Which tools show is each
 * tool's TypingPreferences action pref; Menu (the tools setup page) always shows and cannot be hidden. Tools sit
 * directly on the bar at rest (no circle); a pressed tool shows a round pressed-colour circle and a selected tool
 * shows a short ink underline bar under its icon. When the expand button is on the right the whole tool row
 * mirrors: tools are reversed and end-aligned, scrolled to the chevron's end. */
internal class ActionBarView(context: Context, private val ime: HexKeyboard, private val host: KeyboardView,
                             private val palette: KeyboardPalette) : HorizontalScrollView(context) {
    private fun dp(value: Int) = (value * resources.displayMetrics.density).roundToInt()
    private fun dpf(value: Float) = (value * resources.displayMetrics.density).roundToInt()
    private val ink = palette.color(R.color.ink)
    private val pill = (KeyboardMetrics.PILL * resources.displayMetrics.density).roundToInt()
    private val dividerPaint = Paint().apply { color = palette.color(R.color.rule); style = Paint.Style.FILL }
    /** This bar's height: the strip's, portrait or landscape as the strip uses. */
    val barHeight = (if (resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE)
        KeyboardMetrics.STRIP_LANDSCAPE else KeyboardMetrics.STRIP) * resources.displayMetrics.density

    private val row = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL or Gravity.START
        setPadding(dp(4), 0, dp(4), 0)
    }
    /** Whether the tool row is mirrored to the right-hand end (Keyboard › Expand button on the left off). */
    private var mirroredSide = false
    /** Whether a 1px rule separates the bar from the keys below (row placement only). */
    private var drawsDivider = false
    /** The icon tint: ink in every state (selection is shown by the underline, never an inverted colour). */
    private val iconTint = ColorStateList.valueOf(ink)

    init {
        isHorizontalScrollBarEnabled = false
        isHorizontalFadingEdgeEnabled = true
        setFadingEdgeLength(dp(12))
        isFillViewport = true
        setBackgroundColor(palette.color(R.color.keyboard))
        addView(row, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT))
        visibility = INVISIBLE
    }

    /** Whether the tools have been built yet: built lazily on first expand, rebuilt only on pref changes. */
    private var built = false
    /** The tool buttons by action id (Undo, Redo), to dim or light them without a rebuild. */
    private val toolButtons = HashMap<String, View>()
    private var historyCanUndo = false
    private var historyCanRedo = false

    fun ensureBuilt() {
        if (!built) rebuild()
    }

    /** The Undo and Redo tools follow the keyboard's own edit history: dimmed and non-clickable while there is
     * nothing to take back or put in again. Remembers the state for a later rebuild. */
    fun updateHistoryEnabled(canUndo: Boolean, canRedo: Boolean) {
        if (historyCanUndo == canUndo && historyCanRedo == canRedo) return
        historyCanUndo = canUndo
        historyCanRedo = canRedo
        setToolEnabled(toolButtons["undo"], canUndo)
        setToolEnabled(toolButtons["redo"], canRedo)
    }

    private fun setToolEnabled(button: View?, enabled: Boolean) {
        button ?: return
        button.isEnabled = enabled
        button.isClickable = enabled
        button.alpha = if (enabled) 1f else 0.45f
    }

    /** Mirrors the tool order and alignment to the right-hand end when the expand button is on the right.
     * Applies in both placements; switching side while the bar is open rebuilds in the new order. */
    fun setMirrored(mirrored: Boolean) {
        if (mirroredSide != mirrored) {
            mirroredSide = mirrored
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

    /** Rebuilds the tools from the preferences, in the stored order (Menu always shows at the far end, always
     * visible); the order is mirrored when the expand button is on the right. */
    fun rebuild() {
        built = true
        toolButtons.clear()
        row.removeAllViews()
        val f = ime.feedback
        historyCanUndo = ime.engine.canUndo
        historyCanRedo = ime.engine.canRedo
        for (id in actionBarToolOrder(f.actionOrder, left = !mirroredSide)) when (id) {
            "undo" -> if (f.actionUndo) tool(R.drawable.ic_undo, R.string.keyboard_action_undo,
                enabled = historyCanUndo, key = "undo") { ime.undoText() }
            "redo" -> if (f.actionRedo) tool(R.drawable.ic_undo, R.string.keyboard_action_redo,
                enabled = historyCanRedo, mirrored = true, key = "redo") { ime.redoText() }
            "selectAll" -> if (f.actionSelectAll) tool(R.drawable.ic_select_all, R.string.keyboard_action_select_all) { ime.selectAllText() }
            "copy" -> if (f.actionCopy) tool(R.drawable.ic_copy, R.string.keyboard_tool_copy) { ime.copySelection() }
            "paste" -> if (f.actionPaste) tool(R.drawable.ic_paste, R.string.keyboard_tool_paste) { ime.pasteClipboard() }
            "clipboard" -> if (f.actionClipboard) tool(R.drawable.ic_clipboard, R.string.keyboard_menu_clipboard) { host.openClipboard() }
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
            }
            "settings" -> if (f.actionSettings) tool(R.drawable.ic_settings, R.string.keyboard_tool_settings) { ime.openKeyboardSettings() }
            // Menu (the tools setup page) always shows, last on the left and first when mirrored.
            "menu" -> tool(R.drawable.ic_menu, R.string.keyboard_action_menu) { host.openMenu() }
        }
        applyRowAlignment()
        applyToolSelection()
        scrollToChevronEnd()
    }

    /** One Action Bar tool: its icon in a 48dp cell, named for TalkBack (with ", on" while selected). The cell
     * has no background at rest; holding it shows a round pressed-colour circle under the icon, and a selected
     * tool (one-handed mode on) shows a short ink underline bar at the bottom of the cell. Disabled tools are
     * dimmed placeholders. */
    private fun tool(res: Int, label: Int, enabled: Boolean = true, mirrored: Boolean = false, selected: Boolean = false, longPress: (() -> Unit)? = null, key: String? = null, action: () -> Unit) {
        val description = context.getString(label) +
            if (selected && label != R.string.keyboard_one_handed_on) ", " + context.getString(R.string.keyboard_on) else ""
        val button = FrameLayout(context).apply {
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
        button.addView(pillView, LayoutParams(pill, pill, Gravity.CENTER))
        val icon = ImageView(context).apply {
            setImageResource(res)
            imageTintList = iconTint
            isDuplicateParentStateEnabled = true
            if (mirrored) scaleX = -1f
        }
        button.addView(icon, LayoutParams(dp(20), dp(20), Gravity.CENTER))
        // A selected tool's indicator: a short rounded ink bar under the icon, inside the 48dp cell. Selection
        // sets the explicit state and this view's visibility; no pill or inverted tint is drawn in either state.
        val underline = View(context).apply {
            background = shape(ink, dpf(1.25f).toFloat())
            visibility = if (selected) VISIBLE else GONE
        }
        button.addView(underline, LayoutParams(dp(16), dpf(2.5f), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
            bottomMargin = dpf(4f)
        })
        button.isSelected = selected
        button.tag = selected
        row.addView(button, LinearLayout.LayoutParams(dp(48), LayoutParams.MATCH_PARENT))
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
        if (width > 0) row.minimumWidth = width
    }

    /** Mirrored, the row opens at its chevron-side (right) end; left-anchored it stays at the start. */
    private fun scrollToChevronEnd() {
        post {
            val target = if (mirroredSide) (row.width - width).coerceAtLeast(0) else 0
            if (scrollX != target) scrollTo(target, 0)
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        applyRowAlignment()
        scrollToChevronEnd()
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(changed, l, t, r, b)
        if (mirroredSide) {
            val target = (row.width - width).coerceAtLeast(0)
            if (scrollX != target) scrollTo(target, 0)
        } else if (scrollX != 0) {
            scrollTo(0, 0)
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
