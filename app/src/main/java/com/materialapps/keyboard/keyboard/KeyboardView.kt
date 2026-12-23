package com.materialapps.keyboard.keyboard

import android.animation.ValueAnimator
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Outline
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.WindowInsets
import android.view.animation.DecelerateInterpolator
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.core.view.children
import androidx.core.view.doOnPreDraw
import kotlin.math.abs
import kotlin.math.roundToInt
import com.materialapps.keyboard.R
import com.materialapps.keyboard.typing.Suggestion

/** The blank side's extra width in one-handed mode: 20% of the full width (the panel keeps 80%), portrait only
 * and never in compact (hardware-keyboard strip) mode. */
internal fun oneHandedExtra(fullWidth: Int, oneHanded: Boolean, portrait: Boolean, compact: Boolean): Int =
    if (oneHanded && portrait && !compact) fullWidth / 5 else 0

/** Which side's insets carry [extra] in one-handed mode: the right when the panel anchors left ([leftAnchored]),
 * else the left (the default: the panel on the right, the blank side on the left). */
internal fun oneHandedInsets(extra: Int, leftAnchored: Boolean): Pair<Int, Int> =
    if (leftAnchored) 0 to extra else extra to 0

/** One-handed mode is portrait-only: rotating to landscape leaves it and persists the switch off; returning to
 * portrait does not restore it. */
internal fun leavesOneHanded(orientation: Int): Boolean = orientation == Configuration.ORIENTATION_LANDSCAPE

/** The keyboard's root view: the strip, then the keys or the Hex menu in their place. [compact] is Labs › Keyboard ›
 * Hardware keyboard: the strip alone, the keys left out, while a Bluetooth or USB keyboard is attached.
 *
 * The root is a FrameLayout holding one inner panel (the action-bar row, the strip's top container, keys and menu).
 * One-handed mode narrows the panel to 80% on one side with a floating rounded look over a transparent root,
 * plus one tonal control capsule (switch side and exit) at the top of the blank side; otherwise the panel fills
 * the root exactly as before. One-handed mode is portrait only and is ignored in compact mode. */
internal class KeyboardView(context: Context, private val ime: HexKeyboard, val compact: Boolean = false) : FrameLayout(context), KeyboardSurface {
    /** Labs › Keyboard › Key colors as these keys were built: another choice builds a new view. */
    val paints = KeyPaints(context, ime.feedback.drawnKeyColor)
    private val feedback = LetterFeedback(this, paints)
    /** The rows' height these keys were built at (Settings › Keyboard › Height on this screen). */
    private val size = KeySize.of(resources, ime.feedback.height)
    private val strip = StripView(context, ime, this, compact)
    private val actionBar = ActionBarView(context, ime, this)
    /** The expand chevron's icon (the expand button lives in the top container, above the Action Bar). */
    private val chevronIcon: ImageView by lazy { strip.expandKey.getChildAt(1) as ImageView }
    private val keys = KeyPlaneView(context, ime, this, feedback, size)
    private val menu: KeyboardMenu
    /** The inner panel: everything that narrows and floats in one-handed mode. */
    private val panel = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    /** The fixed strip-height container at the panel's top: the strip, with the Action Bar sliding over it in
     * overlay mode and the expand chevron over both. */
    private val topContainer = FrameLayout(context).apply { clipChildren = true }
    /** The Action Bar's own row above the suggestion strip (Above suggestions placement); collapsed GONE. */
    private val actionBarRow = FrameLayout(context).apply { clipChildren = true; visibility = GONE }
    /** Whether the Action Bar lives in [actionBarRow] (its own row) rather than over the strip. */
    private var barInRow = false
    /** The Action Bar's slide: its fraction, driven by [barAnimator] (0 collapsed, 1 shown). */
    private var barFraction = 0f
    private var barAnimator: ValueAnimator? = null
    /** One-handed mode's tonal control capsule in the blank side: switch side, then exit. */
    private val switchSideKey = oneHandedButton(R.drawable.ic_switch_side, R.string.keyboard_one_handed_switch_side)
    private val exitOneHandedKey = oneHandedButton(R.drawable.ic_expand, R.string.keyboard_one_handed_exit)
    private val oneHandedControls = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        setPadding(dp(4), dp(4), dp(4), dp(4))
        background = GradientDrawable().apply {
            cornerRadius = dp(28).toFloat()
            setColor(context.getColor(R.color.sheet))
        }
        elevation = dp(2).toFloat()
        isClickable = true
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        setOnClickListener { }
        addView(switchSideKey, LinearLayout.LayoutParams(dp(48), dp(48)))
        addView(exitOneHandedKey, LinearLayout.LayoutParams(dp(48), dp(48)))
        visibility = GONE
    }
    /** One-handed mode's enter/exit animation (panel slide, controls alpha and slide); cancelled on retoggle or detach. */
    private var oneHandedAnimator: ValueAnimator? = null
    /** The controls' translation into the blank side, undoing the root padding that shifts the capsule inward. */
    private var controlsBaseX = 0f
    /** The blank side's width as last laid out with the panel floating, for the exit slide. */
    private var lastExtraPx = 0
    /** What TalkBack last heard about one-handed mode, so only real mode/side changes are announced. */
    private var announcedOneHanded = ime.feedback.oneHanded && !compact &&
        resources.configuration.orientation != Configuration.ORIENTATION_LANDSCAPE
    private var announcedLeft = ime.feedback.oneHandedLeft
    /** Where the key held for More characters was, so TalkBack's focus can go back to it. */
    private var heldAt: IntArray? = null
    // The system-bar insets as last reported; applyPadding composes the one-handed narrowing over them.
    private var baseLeft = 0
    private var baseRight = 0
    private var baseBottom = 0
    private var floating = false

    init {
        layoutDirection = View.LAYOUT_DIRECTION_LTR
        // On edge-to-edge IME windows the system draws its back and switcher buttons and the
        // gesture handle over the bottom of our window: 48 dp, which Android 14 and later report
        // as the caption bar inside systemBars (navigationBars alone is the 24 dp handle). Keys stay
        // above it. Where the window already ends above the navigation bar (Android 12) it is 0.
        setOnApplyWindowInsetsListener { _, insets ->
            val left: Int
            val right: Int
            val bottom: Int
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                left = bars.left; right = bars.right; bottom = bars.bottom
            } else {
                @Suppress("DEPRECATION")
                left = insets.systemWindowInsetLeft
                @Suppress("DEPRECATION")
                right = insets.systemWindowInsetRight
                @Suppress("DEPRECATION")
                bottom = insets.systemWindowInsetBottom
            }
            if (baseLeft != left || baseRight != right || baseBottom != bottom) {
                baseLeft = left; baseRight = right; baseBottom = bottom
                applyPadding()
                // Insets can arrive inside the layout pass that sized the window without them (a new view after
                // a rotation): measure again after it, or the window keeps that height and clips the bottom row.
                post { requestLayout() }
            }
            insets
        }
        setBackgroundColor(context.getColor(R.color.keyboard))
        topContainer.addView(strip, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        topContainer.addView(strip.expandKey, FrameLayout.LayoutParams(
            (KeyboardMetrics.EXPAND_KEY * resources.displayMetrics.density).roundToInt(), strip.stripHeight))
        barInRow = ime.feedback.actionBarMode == ActionBarMode.Row
        attachActionBar(barInRow)
        positionChevron()
        // The row sits above the strip (the keyboard grows upward with its bottom gravity); overlay mode keeps
        // the Action Bar over the strip inside the top container.
        panel.addView(actionBarRow, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, actionBar.barHeight.toInt()))
        panel.addView(topContainer, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, strip.stripHeight))
        panel.addView(keys, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        if (compact) keys.visibility = GONE
        menu = KeyboardMenu(context, ime, strip::title, ::closeMenu).apply { visibility = GONE }
        panel.addView(menu, LinearLayout.LayoutParams(-1, keys.menuHeight))
        addView(panel, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply { gravity = Gravity.BOTTOM })
        addView(oneHandedControls, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.TOP or Gravity.START
        })
        panel.setOnClickListener { }
        panel.isClickable = false
        setOnClickListener { if (floating) ime.feedback.oneHanded = false }
        isClickable = false
        switchSideKey.setOnClickListener { ime.feedback.oneHandedLeft = !ime.feedback.oneHandedLeft }
        exitOneHandedKey.setOnClickListener { ime.feedback.oneHanded = false }
        status(context.getString(if (compact) R.string.keyboard_hint_hardware else R.string.keyboard_hint_hold))
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).roundToInt()

    /** A 48dp touch target in the one-handed control capsule: circular ripple, 24dp ink icon. */
    private fun oneHandedButton(res: Int, label: Int): FrameLayout = FrameLayout(context).apply {
        isFocusable = true
        contentDescription = context.getString(label)
        background = RippleDrawable(ColorStateList.valueOf(context.getColor(R.color.pressed)), null,
            GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(android.graphics.Color.WHITE) })
        addView(ImageView(context).apply {
            setImageResource(res)
            imageTintList = ColorStateList.valueOf(context.getColor(R.color.ink))
        }, FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER))
    }

    /** Whether these keys are still the size Settings asks for: a new height needs a new view. */
    fun sized(height: KeyboardHeight) = size.height == height
    fun colored(color: KeyColor) = paints.color == color

    override fun showPage(page: KeyboardPage) {
        keys.showPage(page)
        resizeMenu()
        // What TalkBack names the keyboard as it appears, as Gboard's "English (US) (QWERTY)".
        val title = context.getString(R.string.keyboard_pane, page.language.label)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && accessibilityPaneTitle != title) accessibilityPaneTitle = title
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
        topContainer.visibility = GONE; keys.openEmoji(strip.stripHeight)
    }
    /** Labs › Keyboard › Emoji search is open: Back leaves it. */
    val searchingEmoji get() = keys.emojiOpen && keys.searching
    fun closeEmoji() {
        if (!keys.emojiOpen) return
        keys.closeEmoji(); topContainer.visibility = VISIBLE; strip.update()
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
    /** The language chooser over the keys: a held space bar (Hold space) and TalkBack's space long click
     * open it; picking a language closes it and configures the keys at once. */
    fun openLanguageChooser() { openMenu(); if (menu.visibility == VISIBLE) menu.languagesPage() }
    /** The enabled languages or Labs Arabic layout changed: an open language chooser lists them again. */
    fun languageChooserChanged() = menu.languageChooserChanged()
    fun openAccents(accents: List<String>, from: View) {
        openMenu(); if (menu.visibility != VISIBLE) return
        heldAt = IntArray(2).also(from::getLocationInWindow).let { intArrayOf(it[0] + from.width / 2, it[1] + from.height / 2) }
        menu.accents(accents) { accent -> closeMenu(); ime.engine.type(accent) }
    }
    /** Goes back a page in the Hex menu (or closes it at its root); false when the menu is not showing. */
    fun backInMenu(): Boolean {
        if (menu.visibility != VISIBLE) return false
        menu.back()
        return true
    }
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
    /** The Action Bar slides in or out (never in compact, where the chevron is hidden): ~180ms decelerating
     * from wherever it is, instant when animators are disabled. Only translation moves — no per-frame height
     * changes or relayout. In row mode the dedicated row becomes visible (one layout, growing the IME window
     * by the bar's height) before sliding, and goes GONE only once the collapse slide has finished. */
    fun setActionBarVisible(visible: Boolean) {
        val show = visible && !compact
        val target = if (show) 1f else 0f
        if (show) actionBar.ensureBuilt()
        if (!ValueAnimator.areAnimatorsEnabled()) {
            barAnimator?.cancel(); barAnimator = null
            barFraction = target
            if (barInRow) actionBarRow.visibility = if (show) VISIBLE else GONE
            applyBarFraction(target)
            return
        }
        val from = barFraction
        if (from == target) {
            if (barInRow) actionBarRow.visibility = if (show) VISIBLE else GONE
            applyBarFraction(target)
            return
        }
        if (barInRow) actionBarRow.visibility = VISIBLE
        if (show) actionBar.visibility = VISIBLE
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
                        if (barFraction <= 0f) {
                            actionBar.visibility = INVISIBLE
                            if (barInRow) actionBarRow.visibility = GONE
                        }
                    }
                }
            })
        }
        barAnimator = animator
        animator.start()
    }

    /** The Action Bar at [fraction] of its slide, and the strip's chevron turned with it. */
    private fun applyBarFraction(fraction: Float) {
        if (fraction > 0f) {
            if (actionBar.visibility != VISIBLE) actionBar.visibility = VISIBLE
            if (barInRow && actionBarRow.visibility != VISIBLE) actionBarRow.visibility = VISIBLE
        }
        actionBar.translationY = -actionBar.barHeight * (1f - fraction)
        updateChevron()
        if (fraction <= 0f && barAnimator == null) {
            actionBar.visibility = INVISIBLE
            if (barInRow) actionBarRow.visibility = GONE
        }
    }

    /** The chevron's direction and name follow its side (left: `>` to `^`, right: `<` to `^`) and the current slide. */
    private fun updateChevron() {
        chevronIcon.rotation = chevronRotation(ime.feedback.actionBarLeft, barFraction)
        strip.expandKey.contentDescription = context.getString(
            if (barFraction >= 0.5f) R.string.keyboard_collapse_actions else R.string.keyboard_expand_actions)
    }

    /** Puts the Action Bar in its own row above the strip ([row]) or over the strip. The bar is INVISIBLE/GONE
     * while collapsed, so moving it never changes the keyboard's height on its own. */
    private fun attachActionBar(row: Boolean) {
        (actionBar.parent as? ViewGroup)?.removeView(actionBar)
        barInRow = row
        if (row) {
            actionBarRow.addView(actionBar, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        } else {
            val params = FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, actionBar.barHeight.toInt())
                .apply { gravity = Gravity.TOP }
            // Between the strip (child 0) and the expand chevron, which stays on top of the sliding bar.
            topContainer.addView(actionBar, minOf(1, topContainer.childCount), params)
        }
        actionBar.setRowMode(row)
        actionBar.setMirrored(!ime.feedback.actionBarLeft)
        applyActionBarGutter()
        actionBar.translationY = -actionBar.barHeight * (1f - barFraction)
        actionBarRow.visibility = if (row && barFraction > 0f) VISIBLE else GONE
        if (!row) actionBar.visibility = if (barFraction > 0f) VISIBLE else INVISIBLE
    }

    /** Keeps the tools clear of the chevron: in overlay mode the bar leaves the chevron's whole gutter
     * (KeyboardMetrics.SIDE margin plus its EXPAND_KEY width) outside its own scrollable bounds; row mode
     * has no overlaid chevron, so the bar spans the full width. */
    private fun applyActionBarGutter() {
        val params = actionBar.layoutParams as? FrameLayout.LayoutParams ?: return
        val density = resources.displayMetrics.density
        val gutter = (KeyboardMetrics.SIDE * density).roundToInt() +
            (KeyboardMetrics.EXPAND_KEY * density).roundToInt()
        val left = ime.feedback.actionBarLeft
        if (barInRow) {
            params.marginStart = 0; params.marginEnd = 0
        } else {
            params.marginStart = if (left) gutter else 0
            params.marginEnd = if (left) 0 else gutter
        }
        actionBar.layoutParams = params
    }

    /** Keyboard › Action bar position changed: move the bar to its new place, collapsed; its open state is
     * not carried across the switch. */
    fun refreshActionBarPlacement() {
        barAnimator?.cancel(); barAnimator = null
        barFraction = 0f
        strip.setExpanded(false)
        applyBarFraction(0f)
        val row = ime.feedback.actionBarMode == ActionBarMode.Row
        if (row != barInRow) attachActionBar(row)
        actionBar.setRowMode(row)
        actionBar.setMirrored(!ime.feedback.actionBarLeft)
        applyActionBarGutter()
        applyBarFraction(0f)
    }

    override fun onDetachedFromWindow() {
        barAnimator?.cancel(); barAnimator = null
        oneHandedAnimator?.cancel(); oneHandedAnimator = null
        super.onDetachedFromWindow()
    }

    /** One-handed mode changed: compose its narrowing over the stored system insets. */
    fun applyOneHanded() = applyPadding()

    /** The window padding: the system bars, plus 20% of the width on the blank side while one-handed
     * mode narrows the panel to 80% in portrait (never in landscape or compact), plus an 8dp bottom gap
     * while floating so the panel's rounded bottom corners and shadow show. Unchanged padding is not re-set
     * (one layout pass per state change; padding is never animated per frame). */
    private fun applyPadding() {
        val fullWidth = if (width > 0) width else resources.displayMetrics.widthPixels
        val portrait = resources.configuration.orientation != Configuration.ORIENTATION_LANDSCAPE
        val extra = oneHandedExtra(fullWidth, ime.feedback.oneHanded, portrait, compact)
        val leftAnchored = ime.feedback.oneHandedLeft
        val (leftExtra, rightExtra) = oneHandedInsets(extra, leftAnchored)
        val newLeft = baseLeft + leftExtra
        val newRight = baseRight + rightExtra
        val floatingNow = extra > 0
        val newBottom = baseBottom + if (floatingNow) dp(8) else 0
        if (paddingLeft != newLeft || paddingRight != newRight || paddingBottom != newBottom) {
            setPadding(newLeft, 0, newRight, newBottom)
        }
        applyFloating(floatingNow, extra)
        positionChevron()
        if (floatingNow != announcedOneHanded || (floatingNow && leftAnchored != announcedLeft)) {
            if (isAttachedToWindow) {
                val announcement = when {
                    !floatingNow -> R.string.keyboard_one_handed_announce_off
                    leftAnchored -> R.string.keyboard_one_handed_announce_left
                    else -> R.string.keyboard_one_handed_announce_right
                }
                announceForAccessibility(context.getString(announcement))
            }
            announcedOneHanded = floatingNow
        }
        announcedLeft = leftAnchored
    }

    /** The floating panel look while one-handed in portrait: 24dp rounded keyboard-coloured panel with a
     * 1dp rule rim, 8dp elevation clipped to its outline, over a transparent root; the tonal control
     * capsule sits at the top of the blank side. Entering and exiting animate the panel's translationX
     * and the capsule's alpha and translation (~200ms decelerate, instant when animators are disabled);
     * the padding itself is applied once per state change, never per frame. Off restores the flat
     * full-width look (root keyboard colour, panel transparent). */
    private fun applyFloating(floatingNow: Boolean, extraPx: Int) {
        if (floatingNow == floating) {
            // Already floating (or not): the side may still have switched, so re-place the capsule.
            if (floatingNow) {
                oneHandedAnimator?.cancel(); oneHandedAnimator = null
                panel.translationX = 0f
                lastExtraPx = extraPx
                placeControls(extraPx)
                showControlsEnd()
            }
            return
        }
        oneHandedAnimator?.cancel(); oneHandedAnimator = null
        floating = floatingNow
        if (floatingNow) {
            setBackgroundColor(android.graphics.Color.TRANSPARENT)
            panel.background = GradientDrawable().apply {
                cornerRadius = dp(24).toFloat()
                setColor(context.getColor(R.color.keyboard))
                setStroke(dp(1), context.getColor(R.color.rule))
            }
            panel.elevation = dp(8).toFloat()
            panel.outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, dp(24).toFloat())
                }
            }
            panel.clipToOutline = true
            panel.isClickable = true
            isClickable = true
            lastExtraPx = extraPx
            oneHandedControls.visibility = VISIBLE
            placeControls(extraPx)
            val slide = sideSlide()
            if (ValueAnimator.areAnimatorsEnabled()) {
                panel.translationX = -slide
                oneHandedControls.alpha = 0f
                oneHandedControls.translationX = controlsBaseX + slide
                animateOneHanded(enter = true, slide, -slide)
            } else {
                panel.translationX = 0f
                showControlsEnd()
            }
        } else {
            setBackgroundColor(context.getColor(R.color.keyboard))
            panel.background = null
            panel.elevation = 0f
            panel.clipToOutline = false
            panel.outlineProvider = ViewOutlineProvider.BACKGROUND
            panel.isClickable = false
            isClickable = false
            panel.translationX = 0f
            // The padding change already puts the capsule in the blank side's edge (no compensation needed),
            // so it fades out in place while sliding toward that side.
            controlsBaseX = 0f
            if (oneHandedControls.visibility == VISIBLE && ValueAnimator.areAnimatorsEnabled()) {
                val slide = sideSlide()
                // The full-width layout starts shifted toward the anchored side by the blank side's width,
                // matching the floating panel's edge, then slides open to full width.
                val panelFrom = if (ime.feedback.oneHandedLeft) -lastExtraPx.toFloat() else lastExtraPx.toFloat()
                panel.translationX = panelFrom
                oneHandedControls.alpha = 1f
                oneHandedControls.translationX = 0f
                animateOneHanded(enter = false, slide, panelFrom)
            } else {
                showControlsGone()
            }
        }
    }

    /** The direction toward the blank side: left of a right-anchored panel, right of a left-anchored one. */
    private fun sideSlide(): Float = if (ime.feedback.oneHandedLeft) dp(16).toFloat() else -dp(16).toFloat()

    /** Places the capsule at the top of the blank side (opposite the panel's anchor), translated back out of
     * the root's padded content area into that blank side. */
    private fun placeControls(extraPx: Int) {
        val leftAnchored = ime.feedback.oneHandedLeft
        val params = oneHandedControls.layoutParams as? LayoutParams ?: return
        params.gravity = Gravity.TOP or if (leftAnchored) Gravity.END else Gravity.START
        params.marginStart = if (leftAnchored) 0 else dp(6)
        params.marginEnd = if (leftAnchored) dp(6) else 0
        params.topMargin = dp(8)
        oneHandedControls.layoutParams = params
        controlsBaseX = if (leftAnchored) extraPx.toFloat() else -extraPx.toFloat()
        if (oneHandedAnimator == null) oneHandedControls.translationX = controlsBaseX
    }

    private fun showControlsEnd() {
        oneHandedControls.translationX = controlsBaseX
        oneHandedControls.alpha = 1f
        oneHandedControls.visibility = VISIBLE
    }

    private fun showControlsGone() {
        oneHandedControls.translationX = controlsBaseX
        oneHandedControls.alpha = 1f
        oneHandedControls.visibility = GONE
    }

    /** One-handed mode's slide: the panel settles from the blank side while the capsule fades in or out. */
    private fun animateOneHanded(enter: Boolean, slide: Float, panelFrom: Float) {
        val animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 200
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                val t = it.animatedValue as Float
                val remaining = 1f - t
                // The panel starts toward its anchored side (clipped there) and settles; the capsule starts
                // or ends farther toward the blank side.
                panel.translationX = panelFrom * remaining
                if (enter) {
                    oneHandedControls.alpha = t
                    oneHandedControls.translationX = controlsBaseX + slide * remaining
                } else {
                    oneHandedControls.alpha = remaining
                    oneHandedControls.translationX = controlsBaseX + slide * t
                }
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    if (oneHandedAnimator === animation) {
                        oneHandedAnimator = null
                        panel.translationX = 0f
                        oneHandedControls.translationX = controlsBaseX
                        oneHandedControls.alpha = 1f
                        oneHandedControls.visibility = if (floating) VISIBLE else GONE
                    }
                }
            })
        }
        oneHandedAnimator = animator
        animator.start()
    }

    /** An Action Bar tool preference changed: rebuild its tools. */
    fun refreshActionBar() = actionBar.rebuild()
    /** Keyboard › Expand button on the left changed: swap the strip's end buttons, mirror the Action Bar and
     * turn the chevron the new way (even while the bar is open or collapsed). */
    fun refreshStripSides() {
        strip.placeSlots()
        positionChevron()
        actionBar.setMirrored(!ime.feedback.actionBarLeft)
    }

    /** The expand chevron above the Action Bar at its preferred end (hidden in compact), and the bar's
     * gutter on that side kept clear of tools. */
    fun positionChevron() {
        val params = strip.expandKey.layoutParams as? FrameLayout.LayoutParams ?: return
        val left = ime.feedback.actionBarLeft
        val sidePx = (KeyboardMetrics.SIDE * resources.displayMetrics.density).roundToInt()
        params.gravity = Gravity.TOP or if (left) Gravity.START else Gravity.END
        params.marginStart = if (left) sidePx else 0
        params.marginEnd = if (left) 0 else sidePx
        strip.expandKey.layoutParams = params
        strip.expandKey.visibility = if (compact) GONE else VISIBLE
        applyActionBarGutter()
        updateChevron()
    }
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
