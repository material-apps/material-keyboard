package com.materialapps.keyboard.keyboard

import android.content.Context
import android.media.AudioManager
import android.util.TypedValue
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.materialapps.keyboard.R
import com.materialapps.keyboard.typing.ActionOrder
import com.materialapps.keyboard.useInter
import kotlin.math.roundToInt

/** Stays inside the IME window; opening a choice never changes the active editor. */
internal class KeyboardMenu(context: Context, private val ime: HexKeyboard,
                          private val title: (String) -> Unit, private val close: () -> Unit) : ScrollView(context) {
    private enum class Page(val title: Int) {
        Tools(R.string.keyboard_menu_tools), Feedback(R.string.keyboard_menu_feedback),
        Accents(R.string.keyboard_menu_accents), Clipboard(R.string.keyboard_menu_clipboard),
    }
    private val body = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    private var page = Page.Tools
    /** Clipboard history's page; [direct]: opened from the strip's tool, so going back leaves the menu. */
    private val clipboard = ClipboardPage(context, body, paste = { close(); ime.pasteCopied(it) }, redraw = { show(Page.Clipboard) }, current = { ime.currentClipboardText() })
    private var direct = false
    init { addView(body); isFillViewport = true }
    private fun dp(n: Int) = (resources.displayMetrics.density * n).roundToInt()
    private fun s(id: Int) = context.getString(id)
    private fun onOff(on: Boolean) = s(if (on) R.string.keyboard_on else R.string.keyboard_off)
    fun tools() = show(Page.Tools)
    fun accents(values: List<String>, pick: (String) -> Unit) {
        page = Page.Accents; title(s(page.title)); body.removeAllViews(); scrollTo(0, 0)
        headerRow(s(page.title))
        values.forEach { v -> row(v, "") { pick(v) } }
    }

    /** The page header on every page: the Hex mark logo and the page title, not clickable. */
    private fun headerRow(pageTitle: String) {
        val line = LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL; setPadding(dp(16), dp(4), dp(16), dp(4)); minimumHeight = dp(44)
        }
        line.addView(ImageView(context).apply {
            setImageResource(R.drawable.hex_mark)
            imageTintList = android.content.res.ColorStateList.valueOf(context.getColor(R.color.ink))
        }, LinearLayout.LayoutParams(dp(27), dp(27)).apply { marginEnd = dp(10) })
        line.addView(TextView(context).apply {
            text = pageTitle; setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15f); useInter(550)
            includeFontPadding = false; setTextColor(context.getColor(R.color.ink))
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        }, LinearLayout.LayoutParams(0, -2, 1f))
        body.addView(line)
    }
    /** More characters came from a key, so going back leaves the menu. */
    fun back() { if (page == Page.Tools || page == Page.Accents || page == Page.Clipboard && direct) close() else tools() }
    fun clipboardPage(direct: Boolean) {
        this.direct = direct; clipboard.holding = null; clipboard.clearing = false; show(Page.Clipboard)
    }

    private fun show(next: Page) {
        // The Clipboard page redraws in place after a hold, Pin or Clear: it keeps its scroll.
        val again = next == Page.Clipboard && page == Page.Clipboard
        page = next; title(s(next.title)); body.removeAllViews(); if (!again) scrollTo(0, 0)
        headerRow(s(next.title))
        when (next) {
            Page.Tools -> {
                // The Action Bar's tools: which of them show. Toggling applies to the bar at once
                // (the keyboard's preference listener rebuilds it).
                val f = ime.feedback
                // One row per Action Bar tool, in the bar's current order: tap toggles its visibility,
                // ↑/↓ move it (the bar rebuilds through the preferences listener).
                val order = f.actionOrder
                order.forEachIndexed { index, id ->
                    fun swapped(delta: Int) {
                        val moved = order.toMutableList()
                        val to = index + delta
                        if (to in moved.indices) { val tool = moved.removeAt(index); moved.add(to, tool); f.actionOrder = moved }
                        show(next)
                    }
                    toolRow(id, toolLabel(id), toolOn(id), upEnabled = index > 0, downEnabled = index < order.lastIndex,
                        toggle = { setTool(id, !toolOn(id)); show(next) },
                        up = { swapped(-1) }, down = { swapped(1) })
                }
                // Clipboard history; never in a password field.
                if (ime.feedback.clipboardHistory && !ime.engine.secure)
                    row(s(R.string.keyboard_menu_clipboard), s(R.string.keyboard_menu_arrow)) { clipboardPage(direct = false) }
                row(s(R.string.keyboard_menu_feedback), s(R.string.keyboard_menu_arrow)) { show(Page.Feedback) }
                // Keyboard settings, as the strip's Settings tool opens them.
                row(s(R.string.keyboard_tool_settings), "") { close(); ime.openKeyboardSettings() }
                // Labs › Keyboard › Volume in the Hex menu: Android's own volume panel, as a volume key shows it. The
                // volume stays as it is until the person moves a slider; the keyboard and its field stay open.
                if (ime.feedback.volumeInMenu) row(s(R.string.keyboard_menu_volume), "") { close(); showVolumePanel() }
                // The system's own switcher sits in the navigation bar; this reaches the next keyboard without it.
                row(s(R.string.keyboard_next), "") { close(); ime.nextIme() }
                // Reset the Action Bar tools to their defaults: canonical order, every tool showing.
                row(s(R.string.keyboard_tools_reset), "") {
                    f.actionOrder = ActionOrder.canonical
                    f.actionUndo = true; f.actionRedo = true; f.actionSelectAll = true; f.actionCopy = true
                    f.actionPaste = true; f.actionClipboard = true; f.actionOneHanded = true
                    f.actionNextKeyboard = true; f.actionSettings = true
                    show(next)
                }
            }
            Page.Feedback -> {
                val f = ime.feedback
                row(s(R.string.keyboard_menu_popups), onOff(f.popups)) { f.popups = !f.popups; show(next) }
                row(s(R.string.keyboard_menu_haptics), onOff(f.haptics)) { f.haptics = !f.haptics; show(next) }
            }
            Page.Accents -> Unit
            Page.Clipboard -> clipboard.fill()
        }
    }

    /** Android chooses the stream (media while something plays, else its default), as a volume key would; ADJUST_SAME
     * changes nothing, so it needs no permission or Do Not Disturb access. */
    private fun showVolumePanel() {
        context.getSystemService(AudioManager::class.java)?.adjustSuggestedStreamVolume(
            AudioManager.ADJUST_SAME, AudioManager.USE_DEFAULT_STREAM_TYPE, AudioManager.FLAG_SHOW_UI)
    }

    /** A reorderable tool's row label. */
    private fun toolLabel(id: String) = s(when (id) {
        "undo" -> R.string.keyboard_action_undo
        "redo" -> R.string.keyboard_action_redo
        "selectAll" -> R.string.keyboard_action_select_all
        "copy" -> R.string.keyboard_tool_copy
        "paste" -> R.string.keyboard_tool_paste
        "clipboard" -> R.string.keyboard_menu_clipboard
        "oneHanded" -> R.string.keyboard_action_one_handed
        "nextKeyboard" -> R.string.keyboard_next
        else -> R.string.keyboard_tool_settings
    })
    private fun toolOn(id: String) = when (id) {
        "undo" -> ime.feedback.actionUndo
        "redo" -> ime.feedback.actionRedo
        "selectAll" -> ime.feedback.actionSelectAll
        "copy" -> ime.feedback.actionCopy
        "paste" -> ime.feedback.actionPaste
        "clipboard" -> ime.feedback.actionClipboard
        "oneHanded" -> ime.feedback.actionOneHanded
        "nextKeyboard" -> ime.feedback.actionNextKeyboard
        else -> ime.feedback.actionSettings
    }
    private fun setTool(id: String, on: Boolean) {
        val f = ime.feedback
        when (id) {
            "undo" -> f.actionUndo = on
            "redo" -> f.actionRedo = on
            "selectAll" -> f.actionSelectAll = on
            "copy" -> f.actionCopy = on
            "paste" -> f.actionPaste = on
            "clipboard" -> f.actionClipboard = on
            "oneHanded" -> f.actionOneHanded = on
            "nextKeyboard" -> f.actionNextKeyboard = on
            else -> f.actionSettings = on
        }
    }

    /** A tool's Action Bar icon (and whether it is mirrored, as Redo is): the same glyphs the bar shows. */
    private fun toolIcon(id: String): Pair<Int, Boolean> = when (id) {
        "undo" -> R.drawable.ic_undo to false
        "redo" -> R.drawable.ic_undo to true
        "selectAll" -> R.drawable.ic_select_all to false
        "copy" -> R.drawable.ic_copy to false
        "paste" -> R.drawable.ic_paste to false
        "clipboard" -> R.drawable.ic_clipboard to false
        "oneHanded" -> R.drawable.ic_one_handed to false
        "nextKeyboard" -> R.drawable.ic_keyboard to false
        else -> R.drawable.ic_settings to false
    }

    /** One reorderable tool row: its icon, name and On/Off, tap toggles it, ↑/↓ move it in the Action Bar. */
    private fun toolRow(id: String, label: String, on: Boolean, upEnabled: Boolean, downEnabled: Boolean,
                        toggle: () -> Unit, up: () -> Unit, down: () -> Unit) {
        val line = LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL; setPadding(dp(16), dp(4), dp(4), dp(4))
            minimumHeight = dp(44); isFocusable = true
            contentDescription = label + ", " + onOff(on)
            setOnClickListener { toggle() }
        }
        fun text(s: String, weight: Int, color: Int) = TextView(context).apply {
            text = s; setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15f); useInter(weight); includeFontPadding = false
            setTextColor(context.getColor(color)); importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        val (iconRes, mirrored) = toolIcon(id)
        line.addView(ImageView(context).apply {
            setImageResource(iconRes)
            imageTintList = android.content.res.ColorStateList.valueOf(context.getColor(R.color.ink))
            if (mirrored) scaleX = -1f
        }, LinearLayout.LayoutParams(dp(20), dp(20)).apply { marginEnd = dp(10) })
        line.addView(text(label, 500, R.color.ink), LinearLayout.LayoutParams(0, -2, 1f))
        line.addView(text(onOff(on), 450, R.color.quiet))
        line.addView(arrowButton(up = true, enabled = upEnabled, click = up), LinearLayout.LayoutParams(dp(40), -1))
        line.addView(arrowButton(up = false, enabled = downEnabled, click = down), LinearLayout.LayoutParams(dp(40), -1))
        body.addView(line)
    }

    /** A 40dp ↑/↓ move button: the chevron turned up or down, dimmed and disabled at either end of the order. */
    private fun arrowButton(up: Boolean, enabled: Boolean, click: () -> Unit) = FrameLayout(context).apply {
        isFocusable = true
        isEnabled = enabled
        alpha = if (enabled) 1f else 0.35f
        contentDescription = context.getString(if (up) R.string.keyboard_move_up else R.string.keyboard_move_down)
        addView(ImageView(context).apply {
            setImageResource(R.drawable.ic_chevron_right)
            imageTintList = android.content.res.ColorStateList.valueOf(context.getColor(R.color.ink))
            rotation = if (up) -90f else 90f
        }, FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER))
        setOnClickListener { click() }
    }

    private fun row(label: String, value: String, click: () -> Unit) {
        val line = LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL; setPadding(dp(16), dp(4), dp(16), dp(4))
            minimumHeight = dp(44); isFocusable = true
            contentDescription = if (value.isEmpty()) label else label + ", " + value.trimEnd(' ', '›')
            setOnClickListener { click() }
        }
        fun text(s: String, weight: Int, color: Int) = TextView(context).apply {
            text = s; setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15f); useInter(weight); includeFontPadding = false
            setTextColor(context.getColor(color)); importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        line.addView(text(label, 500, R.color.ink), LinearLayout.LayoutParams(0, -2, 1f))
        line.addView(text(value, 450, R.color.quiet))
        body.addView(line)
    }
}
