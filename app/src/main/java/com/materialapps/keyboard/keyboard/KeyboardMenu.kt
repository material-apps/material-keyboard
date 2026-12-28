package com.materialapps.keyboard.keyboard

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import com.materialapps.keyboard.R
import com.materialapps.keyboard.typing.ActionOrder
import com.materialapps.keyboard.typing.Spoken
import com.materialapps.keyboard.typing.TypingPacks
import com.materialapps.keyboard.typing.resolveLayout
import com.materialapps.keyboard.typing.systemLocales
import com.materialapps.keyboard.useInter
import kotlin.math.roundToInt

/** [order] with the tool at [index] moved by [delta] places, or null when that would pass either end. */
internal fun movedTool(order: List<String>, index: Int, delta: Int): List<String>? {
    val to = index + delta
    if (index !in order.indices || to !in order.indices) return null
    return order.toMutableList().apply { add(to, removeAt(index)) }
}

/** Stays inside the IME window; opening a choice never changes the active editor. */
internal class KeyboardMenu(context: Context, private val ime: HexKeyboard, private val palette: KeyboardPalette,
                          private val title: (String, Boolean) -> Unit, private val close: (Boolean) -> Unit) : ScrollView(context) {
    private enum class Page(val title: Int) {
        Tools(R.string.keyboard_menu_tools), Reorder(R.string.keyboard_tools_reorder),
        Accents(R.string.keyboard_menu_accents), Clipboard(R.string.keyboard_menu_clipboard),
        Languages(R.string.settings_keyboard_languages),
    }
    private val body = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    private var page = Page.Tools
    /** Whether the menu is on its root page (no parent to go back to). */
    val atRoot: Boolean get() = page == Page.Tools
    /** The current page was opened straight from a key or strip tool, so going back leaves the menu. */
    private var direct = false
    /** Clipboard history's page. */
    private val clipboard = ClipboardPage(context, palette, body,
        paste = { close(true); ime.pasteCopied(it) }, redraw = { show(Page.Clipboard) },
        current = { ime.currentClipboard() },
        pasteImage = { close(true); ime.pasteImage(ClipboardHistory.contentUri(context, it)) },
        pasteCurrent = { close(true); ime.pasteClipboard() },
        clearCurrent = { ime.clearCurrentClipboard() },
        historyOn = { ime.feedback.clipboardHistory })
    init { addView(body); isFillViewport = true }
    private fun dp(n: Int) = (resources.displayMetrics.density * n).roundToInt()
    private fun s(id: Int) = context.getString(id)
    private fun onOff(on: Boolean) = s(if (on) R.string.keyboard_on else R.string.keyboard_off)
    fun tools() { direct = false; show(Page.Tools) }
    fun accents(values: List<String>, pick: (String) -> Unit) {
        page = Page.Accents; direct = true; title(s(page.title), atRoot); body.removeAllViews(); scrollTo(0, 0)
        values.forEach { v -> choiceRow(v, "") { pick(v) } }
    }

    /** More characters came from a key, so going back leaves the menu. */
    fun back() {
        when (page) {
            Page.Tools, Page.Accents -> close(true)
            Page.Reorder -> tools()
            Page.Languages, Page.Clipboard -> if (direct) close(true) else tools()
        }
    }
    /** [direct]: opened from the strip's Clipboard tool or the Action Bar's Clipboard tool, so going back leaves
     * the menu instead of returning to Tools. */
    fun clipboardPage(direct: Boolean) {
        this.direct = direct; clipboard.resetConfirms(); show(Page.Clipboard)
    }
    /** [direct]: opened by a held space bar, so going back leaves the menu instead of returning to Tools. */
    fun languagesPage(direct: Boolean) {
        this.direct = direct; show(Page.Languages)
    }
    /** The enabled languages changed while the chooser is open: draw its list again; closed, nothing to do. */
    fun languageChooserChanged() { if (visibility == VISIBLE && page == Page.Languages) show(Page.Languages) }
    /** Clipboard history's retention changed: an open Clipboard page lists what is still kept again. */
    fun clipboardChanged() { if (visibility == VISIBLE && page == Page.Clipboard) show(Page.Clipboard) }

    private fun show(next: Page) {
        // The Clipboard page redraws in place after a hold, Pin or Clear: it keeps its scroll.
        val again = next == Page.Clipboard && page == Page.Clipboard
        page = next; title(s(next.title), atRoot); body.removeAllViews(); if (!again) scrollTo(0, 0)
        when (next) {
            Page.Tools -> fillTools()
            Page.Reorder -> fillReorder()
            Page.Accents -> Unit
            Page.Clipboard -> clipboard.fill()
            Page.Languages -> fillLanguages()
        }
    }

    /** The menu's root: navigation rows to Keyboard settings, Clipboard and Languages, then the Action Bar's
     * tools toggled in place and their two actions (Reorder, Reset). Clipboard and Languages opened here return to
     * this root with Back; opened directly from a key or tool they close the menu with Back. */
    private fun fillTools() {
        body.addView(navRow(R.drawable.ic_settings, s(R.string.keyboard_tool_settings)) { ime.openKeyboardSettings() })
        body.addView(navRow(R.drawable.ic_clipboard, s(R.string.keyboard_menu_clipboard)) { clipboardPage(direct = false) })
        body.addView(navRow(R.drawable.ic_keyboard, s(R.string.settings_keyboard_languages)) { languagesPage(direct = false) })
        body.addView(sectionLabel(s(R.string.keyboard_menu_section_action_bar)))
        // One row per Action Bar tool, in the bar's current order: the row or its switch toggles its visibility.
        ime.feedback.actionOrder.forEach { id -> body.addView(toggleRow(id)) }
        body.addView(navRow(R.drawable.ic_switch_side, s(R.string.keyboard_tools_reorder)) {
            direct = false; show(Page.Reorder)
        })
        // Reset the Action Bar tools to their defaults: canonical order, every tool showing.
        body.addView(actionRow(R.drawable.ic_undo, s(R.string.keyboard_tools_reset)) {
            val f = ime.feedback
            f.actionOrder = ActionOrder.canonical
            f.actionUndo = true; f.actionRedo = true; f.actionSelectAll = true; f.actionCopy = true
            f.actionPaste = true; f.actionClipboard = true; f.actionOneHanded = true
            f.actionSettings = true
            show(Page.Tools)
        })
    }

    /** The Action Bar tools in their stored order, each row with 48dp ↑/↓ buttons that move it one place. */
    private fun fillReorder() {
        val f = ime.feedback
        f.actionOrder.forEachIndexed { index, id ->
            val label = toolLabel(id)
            val (icon, mirrored) = toolIcon(id)
            val line = rowBase(end = 0)
            line.addView(iconView(icon, mirrored = mirrored), iconParams())
            line.addView(labelText(label, 500, R.color.ink), LinearLayout.LayoutParams(0, -2, 1f))
            line.addView(arrowButton(up = true, enabled = index > 0, label = label) {
                movedTool(f.actionOrder, index, -1)?.let { f.actionOrder = it; show(Page.Reorder) }
            }, arrowParams())
            line.addView(arrowButton(up = false, enabled = index < f.actionOrder.lastIndex, label = label) {
                movedTool(f.actionOrder, index, 1)?.let { f.actionOrder = it; show(Page.Reorder) }
            }, arrowParams())
            body.addView(line)
        }
    }

    private fun fillLanguages() {
        val f = ime.feedback
        val available = Spoken.available().filter { TypingPacks.available(context, it) }
        val enabled = f.effectiveEnabledLayouts(available).filter { it in available }
        val pin = f.layout
        val activePinned = pin?.takeIf { it in enabled }
        // Automatic shows the language it currently resolves to; a pinned language is checked itself.
        val automatic = resolveLayout(systemLocales(context).map { it.language }, null, enabled) { it in available }
        body.addView(choiceRow(s(R.string.settings_automatic), if (activePinned == null) automatic.label else "",
            checked = activePinned == null) {
            ime.chooseLayout(null, available)
            close(false)
        })
        enabled.forEach { language ->
            body.addView(choiceRow(language.label, "", checked = activePinned == language) {
                ime.chooseLayout(language, available)
                close(false)
            })
        }
        // Settings › Languages: download another language pack (or delete one).
        body.addView(navRow(R.drawable.ic_open_in_new, s(R.string.languages_add)) { ime.openLanguageSettings() })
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
        else -> R.drawable.ic_settings to false
    }

    private fun text(value: String, size: Float, weight: Int, color: Int) = TextView(context).apply {
        text = value; setTextSize(TypedValue.COMPLEX_UNIT_DIP, size); useInter(weight); includeFontPadding = false
        setTextColor(palette.color(color))
    }
    private fun labelText(value: String, weight: Int, color: Int) = text(value, 15f, weight, color).apply {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }
    private fun clickRipple() = RippleDrawable(
        ColorStateList.valueOf(ColorUtils.setAlphaComponent(palette.color(R.color.pressed), 0x40)), null, null)

    /** A 48dp row's frame: start/end padding, centred contents, never shorter than a touch target. */
    private fun rowBase(start: Int = 16, end: Int = 16) = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        minimumHeight = dp(48); setPadding(dp(start), 0, dp(end), 0)
    }
    /** A tappable row: focusable, named for TalkBack, with a light press ripple. */
    private fun clickableRow(label: String) = rowBase().apply {
        isFocusable = true; contentDescription = label; background = clickRipple()
    }
    private fun iconView(icon: Int, mirrored: Boolean = false) = ImageView(context).apply {
        setImageResource(icon)
        imageTintList = ColorStateList.valueOf(palette.color(R.color.ink))
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        if (mirrored) scaleX = -1f
    }
    private fun iconParams() = LinearLayout.LayoutParams(dp(20), dp(20)).apply { marginEnd = dp(12) }
    private fun arrowParams() = LinearLayout.LayoutParams(dp(48), dp(48))

    /** A small section heading inside a page, quieter than the strip's page title. */
    private fun sectionLabel(value: String) = text(value, 12f, 550, R.color.quiet).apply {
        setPadding(dp(16), dp(14), dp(16), dp(4)); gravity = Gravity.CENTER_VERTICAL
    }

    /** A 48dp navigation or action row: its 20dp tinted icon, label and, for a subpage, a trailing chevron. */
    private fun actionRow(icon: Int, label: String, chevron: Boolean = false, click: () -> Unit): View {
        val line = clickableRow(label)
        line.addView(iconView(icon), iconParams())
        line.addView(labelText(label, 500, R.color.ink), LinearLayout.LayoutParams(0, -2, 1f))
        if (chevron) line.addView(ImageView(context).apply {
            setImageResource(R.drawable.ic_chevron_right)
            imageTintList = ColorStateList.valueOf(palette.color(R.color.quiet))
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        }, LinearLayout.LayoutParams(dp(18), dp(18)).apply { marginStart = dp(6) })
        line.setOnClickListener { click() }
        return line
    }
    private fun navRow(icon: Int, label: String, click: () -> Unit) =
        actionRow(icon, label, chevron = true, click = click)

    /** One Action Bar tool: icon, name and a trailing switch; tapping the row toggles it in place. */
    private fun toggleRow(id: String): View {
        val label = toolLabel(id)
        val (icon, mirrored) = toolIcon(id)
        val line = clickableRow("")
        line.addView(iconView(icon, mirrored = mirrored), iconParams())
        line.addView(labelText(label, 500, R.color.ink), LinearLayout.LayoutParams(0, -2, 1f))
        val toggle = MenuSwitch(context, palette)
        line.addView(toggle, LinearLayout.LayoutParams(dp(40), dp(24)).apply { marginStart = dp(12) })
        fun bind() {
            val on = toolOn(id)
            toggle.checked = on
            line.isSelected = on
            line.contentDescription = label + ", " + onOff(on)
        }
        bind()
        line.setOnClickListener { setTool(id, !toolOn(id)); bind() }
        return line
    }

    /** A 48dp choice row: label, optional quiet value and a checkmark on the selected row. */
    private fun choiceRow(label: String, value: String, checked: Boolean = false, click: () -> Unit): View {
        val line = clickableRow("")
        line.isSelected = checked
        // The checkmark alone is not read: name the row's checked (active) state for TalkBack.
        line.contentDescription = buildString {
            append(if (value.isEmpty()) label else label + ", " + value.trimEnd(' ', '›'))
            if (checked) append(", ").append(s(R.string.keyboard_selected))
        }
        line.addView(labelText(label, 500, R.color.ink), LinearLayout.LayoutParams(0, -2, 1f))
        if (value.isNotEmpty()) line.addView(labelText(value, 450, R.color.quiet),
            LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(8) })
        if (checked) line.addView(ImageView(context).apply {
            setImageResource(R.drawable.ic_check)
            imageTintList = ColorStateList.valueOf(palette.color(R.color.ink))
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        }, LinearLayout.LayoutParams(dp(18), dp(18)).apply { marginStart = dp(6) })
        line.setOnClickListener { click() }
        return line
    }

    /** A 48dp ↑/↓ move button: the chevron turned up or down, dimmed and disabled at either end of the order. */
    private fun arrowButton(up: Boolean, enabled: Boolean, label: String, click: () -> Unit) = FrameLayout(context).apply {
        isFocusable = true; isEnabled = enabled; alpha = if (enabled) 1f else 0.35f
        contentDescription = s(if (up) R.string.keyboard_move_up else R.string.keyboard_move_down) + ", " + label
        background = clickRipple()
        addView(ImageView(context).apply {
            setImageResource(R.drawable.ic_chevron_right)
            imageTintList = ColorStateList.valueOf(palette.color(R.color.ink))
            rotation = if (up) -90f else 90f
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        }, FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER))
        setOnClickListener { click() }
    }
}

/** A small custom switch on the Action Bar tools' rows: 40×24dp track, 16dp thumb, ink when on and
 * modifier grey when off. The whole row carries the click and TalkBack state, so it stays out of the
 * accessibility tree. */
private class MenuSwitch(context: Context, private val palette: KeyboardPalette) : FrameLayout(context) {
    private val density = context.resources.displayMetrics.density
    private fun dp(n: Float) = (density * n).roundToInt()
    private val track = View(context)
    private val thumb = View(context)
    var checked = false
        set(value) { field = value; bind() }
    init {
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        addView(track, FrameLayout.LayoutParams(dp(40f), dp(24f), Gravity.CENTER))
        addView(thumb, FrameLayout.LayoutParams(dp(16f), dp(16f), Gravity.CENTER_VERTICAL or Gravity.START))
        bind()
    }
    private fun bind() {
        track.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE; cornerRadius = dp(12f).toFloat()
            setColor(palette.color(if (checked) R.color.ink else R.color.modifier))
        }
        thumb.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(palette.color(if (checked) R.color.key else R.color.quiet))
        }
        val lp = thumb.layoutParams as FrameLayout.LayoutParams
        lp.marginStart = dp(if (checked) 20f else 4f)
        thumb.layoutParams = lp
    }
}
