package com.materialapps.keyboard.keyboard

import android.content.Context
import android.content.res.Configuration
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import com.materialapps.keyboard.R
import kotlin.math.roundToInt

/** The Action Bar: a row of tool icons opened by the strip's expand chevron. Keyboard › Action bar position
 * puts it either in its own row between the strip and the keys (the default: the keyboard grows by the bar's
 * height, and suggestions stay visible) or sliding over the strip inside the top container (height unchanged).
 * Collapsed it is hidden. Which tools show is each tool's TypingPreferences action pref; Menu (the tools setup
 * page) always shows and cannot be hidden. */
internal class ActionBarView(context: Context, private val ime: HexKeyboard, private val host: KeyboardView) : HorizontalScrollView(context) {
    private fun dp(value: Int) = (value * resources.displayMetrics.density).roundToInt()
    private val ink = context.getColor(R.color.ink)
    private val pill = (KeyboardMetrics.PILL * resources.displayMetrics.density).roundToInt()
    /** This bar's height: the strip's, portrait or landscape as the strip uses. */
    val barHeight = (if (resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE)
        KeyboardMetrics.STRIP_LANDSCAPE else KeyboardMetrics.STRIP) * resources.displayMetrics.density

    private val row = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }

    init {
        isHorizontalScrollBarEnabled = false
        setBackgroundColor(context.getColor(R.color.keyboard))
        addView(row, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT))
        visibility = INVISIBLE
    }

    /** Whether the tools have been built yet: built lazily on first expand, rebuilt only on pref changes. */
    private var built = false

    fun ensureBuilt() {
        if (!built) rebuild()
    }

    /** Rebuilds the tools from the preferences, in the stored order (Menu always last, always visible). */
    fun rebuild() {
        built = true
        row.removeAllViews()
        val f = ime.feedback
        for (id in f.actionOrder) when (id) {
            "undo" -> if (f.actionUndo) tool(R.drawable.ic_undo, R.string.keyboard_action_undo) { ime.undoText() }
            "redo" -> if (f.actionRedo) tool(R.drawable.ic_undo, R.string.keyboard_action_redo, mirrored = true) { ime.redoText() }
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
                    if (f.oneHanded) R.string.keyboard_one_handed_on else R.string.keyboard_one_handed_coming_soon,
                    selected = f.oneHanded,
                    longPress = switchSide) {
                    ime.feedback.oneHanded = !ime.feedback.oneHanded
                    post { rebuild() }
                }
            }
            "settings" -> if (f.actionSettings) tool(R.drawable.ic_settings, R.string.keyboard_tool_settings) { ime.openKeyboardSettings() }
        }
        // Menu (the tools setup page) always shows last.
        tool(R.drawable.ic_menu, R.string.keyboard_action_menu) { host.openMenu() }
    }

    /** One Action Bar tool: its icon in a round pressable, named for TalkBack. Disabled tools are dimmed placeholders. */
    private fun tool(res: Int, label: Int, enabled: Boolean = true, mirrored: Boolean = false, selected: Boolean = false, longPress: (() -> Unit)? = null, action: () -> Unit) {
        val button = FrameLayout(context).apply {
            isFocusable = true
            isEnabled = enabled
            contentDescription = context.getString(label)
            if (!enabled) alpha = 0.45f
            addView(View(context).apply {
                isDuplicateParentStateEnabled = true
                background = pressable(context.getColor(R.color.modifier))
            }, LayoutParams(pill, pill, Gravity.CENTER))
            val icon = ImageView(context).apply {
                setImageResource(res)
                imageTintList = android.content.res.ColorStateList.valueOf(ink)
                if (mirrored) scaleX = -1f
            }
            addView(icon, LayoutParams(dp(20), dp(20), Gravity.CENTER))
            isSelected = selected
            setOnClickListener { action() }
            if (longPress != null) setOnLongClickListener { longPress(); true }
        }
        row.addView(button, LinearLayout.LayoutParams(dp(48), LayoutParams.MATCH_PARENT))
    }

    private fun shape(fill: Int, radius: Float) = GradientDrawable().apply { setColor(fill); cornerRadius = radius }
    private fun pressable(fill: Int) = StateListDrawable().apply {
        addState(intArrayOf(android.R.attr.state_selected), GradientDrawable().apply { shape(context.getColor(R.color.pressed), pill / 2f) })
        addState(intArrayOf(android.R.attr.state_pressed), GradientDrawable().apply { shape(context.getColor(R.color.pressed), pill / 2f) })
        addState(intArrayOf(), GradientDrawable().apply { shape(fill, pill / 2f) })
    }
}
