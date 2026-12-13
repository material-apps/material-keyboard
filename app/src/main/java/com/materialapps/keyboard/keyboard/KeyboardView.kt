package com.materialapps.keyboard.keyboard

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Rect
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.animation.DecelerateInterpolator
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.LinearLayout
import androidx.core.view.children
import androidx.core.view.doOnPreDraw
import kotlin.math.abs
import com.materialapps.keyboard.R
import com.materialapps.keyboard.typing.Suggestion

/** The keyboard's root view: the strip, then the keys or the Hex menu in their place. [compact] is Labs › Keyboard ›
 * Hardware keyboard: the strip alone, the keys left out, while a Bluetooth or USB keyboard is attached. */
internal class KeyboardView(context: Context, private val ime: HexKeyboard, val compact: Boolean = false) : LinearLayout(context), KeyboardSurface {
    /** Labs › Keyboard › Key colors as these keys were built: another choice builds a new view. */
    val paints = KeyPaints(context, ime.feedback.drawnKeyColor)
    private val feedback = LetterFeedback(this, paints)
    /** The rows' height these keys were built at (Settings › Keyboard › Height on this screen). */
    private val size = KeySize.of(resources, ime.feedback.height)
    private val strip = StripView(context, ime, this, compact)
    private val actionBar = ActionBarView(context, ime, this)
    private val keys = KeyPlaneView(context, ime, this, feedback, size)
    private val menu: KeyboardMenu
    /** Where the key held for More characters was, so TalkBack's focus can go back to it. */
    private var heldAt: IntArray? = null
    // The system-bar insets as last reported; applyPadding composes the one-handed narrowing over them.
    private var baseLeft = 0
    private var baseRight = 0
    private var baseBottom = 0

    init {
        orientation = VERTICAL
        layoutDirection = View.LAYOUT_DIRECTION_LTR
        // On edge-to-edge IME windows the system draws its back and switcher buttons and the
        // gesture handle over the bottom of our window: 48 dp, which Android 14 and later report
        // as the caption bar inside systemBars (navigationBars alone is the 24 dp handle). Keys stay
        // above it. Where the window already ends above the navigation bar (Android 12) it is 0.
        setOnApplyWindowInsetsListener { _, insets ->
            val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            if (baseLeft != bars.left || baseRight != bars.right || baseBottom != bars.bottom) {
                baseLeft = bars.left; baseRight = bars.right; baseBottom = bars.bottom
                applyPadding()
                // Insets can arrive inside the layout pass that sized the window without them (a new view after
                // a rotation): measure again after it, or the window keeps that height and clips the bottom row.
                post { requestLayout() }
            }
            insets
        }
        setBackgroundColor(context.getColor(R.color.keyboard))
        addView(actionBar, 0, LayoutParams(LayoutParams.MATCH_PARENT, 0))
        addView(strip, LayoutParams(LayoutParams.MATCH_PARENT, strip.stripHeight))
        addView(keys, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        if (compact) keys.visibility = GONE
        menu = KeyboardMenu(context, ime, strip::title, ::closeMenu).apply { visibility = GONE }
        addView(menu, LayoutParams(-1, keys.menuHeight))
        status(context.getString(if (compact) R.string.keyboard_hint_hardware else R.string.keyboard_hint_hold))
    }

    /** Whether these keys are still the size Settings asks for: a new height needs a new view. */
    fun sized(height: KeyboardHeight) = size.height == height
    fun colored(color: KeyColor) = paints.color == color

    override fun showPage(page: KeyboardPage) {
        keys.showPage(page)
        resizeMenu()
        // What TalkBack names the keyboard as it appears, as Gboard's "English (US) (QWERTY)".
        val title = context.getString(R.string.keyboard_pane, page.language.label)
        if (accessibilityPaneTitle != title) accessibilityPaneTitle = title
    }
    override fun shown(slots: List<Suggestion?>) = strip.suggestions(slots)
    override fun toolsChanged() = strip.update()
    fun notice(notice: StripNotice?) = strip.notice(notice)
    /** The strip's notice showing now, if any. */
    val shownNotice get() = strip.shownNotice
    /** Android's inline autofill suggestions (the service's own views) in the strip's word slots. */
    fun inlineSuggestions(unpinned: List<View>, pinned: List<View>) =
        strip.inlineSuggestions(unpinned, pinned)

    /** Emoji in place of the strip and the keys, the window's height unchanged (Gboard's panel
     * replaces its toolbar too); ABC brings both back. Never in the strip without keys, which has no page for it. */
    fun openEmoji() {
        if (compact) return
        closeMenu()
        strip.visibility = GONE; keys.openEmoji(strip.stripHeight)
    }
    /** Labs › Keyboard › Emoji search is open: Back leaves it. */
    val searchingEmoji get() = keys.emojiOpen && keys.searching
    fun closeEmoji() {
        if (!keys.emojiOpen) return
        keys.closeEmoji(); strip.visibility = VISIBLE; strip.update()
    }
    /** The menu takes the keys' height for the page, the number row included: opening it never resizes. */
    private fun resizeMenu() {
        val params = menu.layoutParams ?: return
        if (params.height == keys.menuHeight) return
        params.height = keys.menuHeight
        menu.layoutParams = params
    }
    fun openMenu() {
        if (compact) return
        closeEmoji()
        resizeMenu()
        keys.visibility = GONE; menu.visibility = VISIBLE
        strip.choosing = true; strip.setExpanded(false); strip.menuOpened(); menu.tools(); strip.update()
    }
    /** The strip's Clipboard tool: the menu's Clipboard page, which going back closes. */
    fun openClipboard() { openMenu(); if (menu.visibility == VISIBLE) menu.clipboardPage(direct = true) }
    fun openAccents(accents: List<String>, from: View) {
        openMenu(); if (menu.visibility != VISIBLE) return
        heldAt = IntArray(2).also(from::getLocationInWindow).let { intArrayOf(it[0] + from.width / 2, it[1] + from.height / 2) }
        menu.accents(accents) { accent -> closeMenu(); ime.engine.type(accent) }
    }
    fun backInMenu() { if (menu.visibility == VISIBLE) menu.back() }
    /** [configure] false: the caller sets typing up next (a new field), so the keys are drawn once. */
    fun closeMenu(configure: Boolean = true) {
        strip.setExpanded(false)
        if (menu.visibility != VISIBLE) return
        menu.visibility = GONE; keys.visibility = VISIBLE
        strip.choosing = false; strip.menuClosed(); keys.refreshSpace()
        if (configure) ime.engine.configureTyping(keepWord = true)
        strip.update()
        // TalkBack's focus goes back to the key that was held, as on Gboard, not to the first suggestion.
        // By place: typing on a symbol page draws its keys again.
        val at = heldAt ?: return
        heldAt = null
        keys.doOnPreDraw {
            fun find(v: View): View? = if (v is KeyCap && v.isShown && Rect().also { v.getGlobalVisibleRect(it) }.contains(at[0], at[1])) v
                else (v as? ViewGroup)?.children?.firstNotNullOfOrNull(::find)
            find(keys)?.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null)
        }
    }
    /** The Action Bar's slide: its height fraction, driven by [barAnimator] (0 collapsed, 1 shown). */
    private var barFraction = 0f
    private var barAnimator: ValueAnimator? = null

    /** The Action Bar above the strip slides in or out (never in compact, where the chevron is hidden):
     * ~180ms decelerating from wherever it is, instant when animators are disabled. */
    fun setActionBarVisible(visible: Boolean) {
        val show = visible && !compact
        val target = if (show) 1f else 0f
        if (!ValueAnimator.areAnimatorsEnabled()) {
            barAnimator?.cancel(); barAnimator = null
            barFraction = target; applyBarFraction(target)
            return
        }
        if (show) actionBar.rebuild()
        val from = barFraction
        if (from == target) { applyBarFraction(target); return }
        barAnimator?.cancel()
        val animator = ValueAnimator.ofFloat(from, target).apply {
            duration = (180 * abs(target - from)).toLong().coerceAtLeast(1)
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                barFraction = it.animatedValue as Float
                applyBarFraction(barFraction)
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    if (barAnimator === animation) {
                        barAnimator = null
                        if (barFraction <= 0f) actionBar.visibility = GONE
                    }
                }
            })
        }
        barAnimator = animator
        animator.start()
    }

    /** The Action Bar at [fraction] of its height, and the strip's chevron turned with it. */
    private fun applyBarFraction(fraction: Float) {
        if (fraction > 0f && actionBar.visibility != VISIBLE) actionBar.visibility = VISIBLE
        val height = (actionBar.barHeight * fraction).toInt()
        val params = actionBar.layoutParams as LayoutParams
        if (params.height != height) { params.height = height; actionBar.layoutParams = params }
        strip.setChevronFraction(fraction)
        requestLayout()
    }

    override fun onDetachedFromWindow() {
        barAnimator?.cancel(); barAnimator = null
        super.onDetachedFromWindow()
    }

    /** One-handed mode changed: compose its narrowing over the stored system insets. */
    fun applyOneHanded() = applyPadding()

    /** The window padding: the system bars, plus 22% of the width on the far side while one-handed
     * mode narrows the keyboard in portrait (never in landscape). Unchanged padding is not re-set. */
    private fun applyPadding() {
        val fullWidth = if (width > 0) width else resources.displayMetrics.widthPixels
        val portrait = resources.configuration.orientation != android.content.res.Configuration.ORIENTATION_LANDSCAPE
        val extra = if (ime.feedback.oneHanded && portrait) (fullWidth * 0.22f).toInt() else 0
        val leftAnchored = ime.feedback.oneHandedLeft
        val newLeft = baseLeft + if (leftAnchored) 0 else extra
        val newRight = baseRight + if (leftAnchored) extra else 0
        if (paddingLeft == newLeft && paddingRight == newRight && paddingBottom == baseBottom) return
        setPadding(newLeft, 0, newRight, baseBottom)
    }
    /** An Action Bar tool preference changed: rebuild its tools. */
    fun refreshActionBar() = actionBar.rebuild()
    /** Keyboard › Expand button on the left changed: swap the strip's end buttons. */
    fun refreshStripSides() = strip.placeSlots()
    /** The strip's hint line: the idle hint, unless the menu is choosing, when its title shows instead. */
    fun status(hint: String) {
        strip.status(hint)
        keys.refreshSpace()
        strip.update()
    }
    fun flushRollover() = keys.flushRollover()
    fun cancelGestures() { keys.cancelGestures() }
    /** The editor went away: the next one starts on the letters. */
    fun reset() { heldAt = null; closeMenu(); closeEmoji() }
}
