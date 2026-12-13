package com.materialapps.keyboard.keyboard

import android.content.Context
import android.media.AudioManager
import android.util.TypedValue
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.materialapps.keyboard.R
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
    private val clipboard = ClipboardPage(context, body, paste = { close(); ime.pasteCopied(it) }, redraw = { show(Page.Clipboard) })
    private var direct = false
    init { addView(body); isFillViewport = true }
    private fun dp(n: Int) = (resources.displayMetrics.density * n).roundToInt()
    private fun s(id: Int) = context.getString(id)
    private fun onOff(on: Boolean) = s(if (on) R.string.keyboard_on else R.string.keyboard_off)
    fun tools() = show(Page.Tools)
    fun accents(values: List<String>, pick: (String) -> Unit) {
        page = Page.Accents; title(s(page.title)); body.removeAllViews(); scrollTo(0, 0)
        values.forEach { v -> row(v, "") { pick(v) } }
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
        when (next) {
            Page.Tools -> {
                // The Action Bar's tools: which of them show. Toggling applies to the bar at once
                // (the keyboard's preference listener rebuilds it).
                val f = ime.feedback
                row(s(R.string.keyboard_action_undo), onOff(f.actionUndo)) { f.actionUndo = !f.actionUndo; show(next) }
                row(s(R.string.keyboard_action_redo), onOff(f.actionRedo)) { f.actionRedo = !f.actionRedo; show(next) }
                row(s(R.string.keyboard_action_select_all), onOff(f.actionSelectAll)) { f.actionSelectAll = !f.actionSelectAll; show(next) }
                row(s(R.string.keyboard_tool_copy), onOff(f.actionCopy)) { f.actionCopy = !f.actionCopy; show(next) }
                row(s(R.string.keyboard_tool_paste), onOff(f.actionPaste)) { f.actionPaste = !f.actionPaste; show(next) }
                row(s(R.string.keyboard_menu_clipboard), onOff(f.actionClipboard)) { f.actionClipboard = !f.actionClipboard; show(next) }
                row(s(R.string.keyboard_action_one_handed), onOff(f.actionOneHanded)) { f.actionOneHanded = !f.actionOneHanded; show(next) }
                row(s(R.string.keyboard_next), onOff(f.actionNextKeyboard)) { f.actionNextKeyboard = !f.actionNextKeyboard; show(next) }
                row(s(R.string.keyboard_tool_settings), onOff(f.actionSettings)) { f.actionSettings = !f.actionSettings; show(next) }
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
