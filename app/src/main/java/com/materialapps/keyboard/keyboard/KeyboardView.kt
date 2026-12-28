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
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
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

/** Which side's extra panel margin carries [extra] in one-handed mode (the blank side): the right when the panel
 * anchors left ([leftAnchored]), else the left (the default: the panel on the right, the blank side on the left). */
internal fun oneHandedInsets(extra: Int, leftAnchored: Boolean): Pair<Int, Int> =
    if (leftAnchored) 0 to extra else extra to 0

/** One-handed mode is portrait-only: rotating to landscape leaves it and persists the switch off; returning to
 * portrait does not restore it. */
internal fun leavesOneHanded(orientation: Int): Boolean = orientation == Configuration.ORIENTATION_LANDSCAPE

/** Whether the one-handed capsule's side button is active: moving left is only possible while the keyboard is
 * anchored right, and moving right only while it is anchored left. */
internal fun oneHandedCanMove(leftAnchored: Boolean, moveLeft: Boolean): Boolean =
    if (moveLeft) !leftAnchored else leftAnchored

/** A tap of the blank side right after entering one-handed mode (or during its enter slide) is ignored, so
 * the thumb that just chose the mode does not immediately leave it. */
private const val ONE_HANDED_TAP_GUARD_MS = 300L

/** The Action Bar slide-up's full duration in ms, scaled by the remaining distance. */
private const val BAR_ANIMATION_MS = 180L

/** The keyboard's root view: the strip, then the keys or the Hex menu in their place. [compact] is Labs › Keyboard ›
 * Hardware keyboard: the strip alone, the keys left out, while a Bluetooth or USB keyboard is attached.
 *
 * The root is a FrameLayout holding one inner panel (the Action Bar's own row in row placement, the strip's
 * top container with the overlay Action Bar and chevron, keys and menu).
 * One-handed mode narrows the panel to 80% on one side with a floating rounded look over a transparent root
 * (the blank side's width is a real margin on the panel, not root padding), plus a tonal control capsule
 * (move left, move right, exit) vertically centred in that blank column; otherwise the panel fills the root
 * exactly as before. One-handed mode is portrait only and is ignored in compact mode. */
internal class KeyboardView(context: Context, private val ime: HexKeyboard, val compact: Boolean = false,
                            val palette: KeyboardPalette) : FrameLayout(context), KeyboardSurface {
    /** Labs › Keyboard › Key colors as these keys were built: another choice builds a new view. */
    val paints = KeyPaints(context, ime.feedback.drawnKeyColor, palette)
    private val feedback = LetterFeedback(this, paints, palette)
    /** The rows' height these keys were built at (Settings › Keyboard › Height on this screen). */
    private val size = KeySize.of(resources, ime.feedback.height)
    private val strip = StripView(context, ime, this, palette, compact)
    private val actionBar = ActionBarView(context, ime, this, palette)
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
    /** Whether the expand button last showed the close X rather than the chevron, so the glyph is set only on change. */
    private var chevronClose: Boolean? = null
    /** The expand button's last content description string resource, so it is set only when it changes. */
    private var chevronLabel: Int? = null
    /** Invalidates a pending pre-draw start of the bar slide when a new toggle, restore or detach arrives first. */
    private var barAnimGeneration = 0
    /** One-handed mode's tonal control capsule in the blank side: move left, move right, then exit. */
    private val moveLeftKey = oneHandedButton(R.drawable.ic_arrow_left, R.string.keyboard_one_handed_move_left)
    private val moveRightKey = oneHandedButton(R.drawable.ic_arrow_right, R.string.keyboard_one_handed_move_right)
    private val exitOneHandedKey = oneHandedButton(R.drawable.ic_expand, R.string.keyboard_one_handed_exit)
    private val oneHandedControls = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        setPadding(dp(4), dp(4), dp(4), dp(4))
        background = GradientDrawable().apply {
            cornerRadius = dp(28).toFloat()
            setColor(palette.modifier)
            setStroke(dp(1), palette.rule)
        }
        // Above the floating panel's 8dp elevation, so the capsule is never drawn behind it on narrow screens.
        elevation = dp(12).toFloat()
        isClickable = true
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        setOnClickListener { }
        addView(moveLeftKey, LinearLayout.LayoutParams(dp(48), dp(48)))
        addView(moveRightKey, LinearLayout.LayoutParams(dp(48), dp(48)))
        addView(exitOneHandedKey, LinearLayout.LayoutParams(dp(48), dp(48)))
        visibility = GONE
    }
    /** One-handed mode's enter/exit animation (panel slide and controls alpha); cancelled on retoggle or detach. */
    private var oneHandedAnimator: ValueAnimator? = null
    /** Uptime when one-handed mode last entered, guarding the blank-side exit tap for [ONE_HANDED_TAP_GUARD_MS]. */
    private var oneHandedEnteredAt = 0L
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
        setBackgroundColor(palette.keyboard)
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
        menu = KeyboardMenu(context, ime, palette, { text, atRoot -> strip.title(text, atRoot) }, { configure -> closeMenu(configure) }).apply { visibility = GONE }
        panel.addView(menu, LinearLayout.LayoutParams(-1, keys.menuHeight))
        addView(panel, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply { gravity = Gravity.BOTTOM })
        addView(oneHandedControls, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.TOP or Gravity.START
        })
        panel.setOnClickListener { }
        panel.isClickable = false
        setOnClickListener {
            if (floating && oneHandedAnimator == null &&
                SystemClock.uptimeMillis() - oneHandedEnteredAt >= ONE_HANDED_TAP_GUARD_MS) ime.feedback.oneHanded = false
        }
        isClickable = false
        moveLeftKey.setOnClickListener { if (!ime.feedback.oneHandedLeft) ime.feedback.oneHandedLeft = true }
        moveRightKey.setOnClickListener { if (ime.feedback.oneHandedLeft) ime.feedback.oneHandedLeft = false }
        exitOneHandedKey.setOnClickListener { ime.feedback.oneHanded = false }
        status(context.getString(if (compact) R.string.keyboard_hint_hardware else R.string.keyboard_hint_hold))
        restoreActionBar()
    }

    /** A pointer that went down in the strip's or Action Bar's extra hit band, kept for its whole gesture. */
    private var bandTarget: View? = null
    private var bandDownX = 0f
    private var bandDownY = 0f
    private var bandCanceled = false

    /** Touches just below the strip or Action Bar rows are routed back into those rows, so their controls get a
     * 48dp-tall touch target without growing the layout. */
    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                bandTarget = null
                bandCanceled = false
                if (ev.pointerCount == 1) {
                    val target = bandRouteTarget(ev.x, ev.y) ?: expandKeyHit(ev.x, ev.y)
                    if (target != null && dispatchToBandTarget(target, ev)) {
                        bandTarget = target
                        bandDownX = ev.x
                        bandDownY = ev.y
                        return true
                    }
                }
            }
            MotionEvent.ACTION_MOVE -> {
                val target = bandTarget ?: return super.dispatchTouchEvent(ev)
                if (!bandCanceled) {
                    val slop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
                    val dx = ev.x - bandDownX
                    val dy = ev.y - bandDownY
                    if (dx * dx + dy * dy > slop * slop) {
                        val cancel = MotionEvent.obtain(ev).apply { action = MotionEvent.ACTION_CANCEL }
                        dispatchToBandTarget(target, cancel)
                        cancel.recycle()
                        bandCanceled = true
                    } else {
                        dispatchToBandTarget(target, ev)
                    }
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val target = bandTarget ?: return super.dispatchTouchEvent(ev)
                if (!bandCanceled && ev.actionMasked == MotionEvent.ACTION_UP) dispatchToBandTarget(target, ev)
                bandTarget = null
                bandCanceled = false
                return true
            }
        }
        if (bandTarget != null) return dispatchToBandTarget(bandTarget!!, ev)
        return super.dispatchTouchEvent(ev)
    }

    /** The chevron's expanded 48dp-wide hit area inside the strip row (the chevron overlays the strip and its
     * reserved gutter); touches in the extra band below the row are handled by [bandRouteTarget]. */
    private fun expandKeyHit(x: Float, y: Float): View? {
        if (compact) return null
        val key = strip.expandKey
        if (!topContainer.isShown || topContainer.height <= 0) return null
        val stripRect = Rect()
        if (!boundsInRoot(topContainer, this, stripRect)) return null
        if (y < stripRect.top || y >= stripRect.bottom || x < stripRect.left || x >= stripRect.right) return null
        val expanded = Rect()
        if (!expandedBoundsIn(key, this, dp(48), expanded)) return null
        return if (x >= expanded.left && x < expanded.right && y >= expanded.top && y < expanded.bottom) key else null
    }

    /** The row whose 48dp-tall touch target continues below its drawn bounds at ([x], [y]), or null. */
    private fun bandRouteTarget(x: Float, y: Float): View? {
        // Only while the normal keys sit below the strip (not the menu, emoji panel or compact strip).
        if (compact || keys.visibility != VISIBLE || keys.emojiOpen) return null
        val minTouch = dp(48)
        // Bound how far a row may reach into the keys row so the first key row stays usable in landscape.
        val maxBand = dp(9)
        val bar = if (actionBar.isShown && actionBar.height > 0) actionBar else null
        var barExtra = 0
        if (bar != null) {
            val barRect = Rect()
            if (boundsInRoot(bar, this, barRect)) {
                val needed = (minTouch - barRect.height()).coerceAtLeast(0)
                barExtra = needed.coerceAtMost(maxBand)
                if (barRect.height() < minTouch && barExtra > 0 &&
                    y >= barRect.bottom && y < barRect.bottom + barExtra &&
                    x >= barRect.left && x < barRect.right) return bar
            }
        }
        if (!topContainer.isShown || topContainer.height <= 0) return null
        val stripRect = Rect()
        if (!boundsInRoot(topContainer, this, stripRect)) return null
        // When the Action Bar's own row sits above the strip, its expansion takes the top band of the strip;
        // the strip continues below its drawn bottom by enough to keep its whole target 48dp tall.
        val barRowShown = barInRow && actionBarRow.visibility == VISIBLE && actionBar.visibility == VISIBLE && bar != null
        val contentHeight = strip.height - strip.paddingBottom
        val stripBand = (if (barRowShown) barExtra else 0) +
            (minTouch - contentHeight).coerceAtLeast(0)
        val band = stripBand.coerceAtMost(maxBand)
        val contentBottom = stripRect.top + contentHeight
        val targetBottom = contentBottom + band
        if (band > 0 && y >= contentBottom && y < targetBottom &&
            x >= stripRect.left && x < stripRect.right) {
            val key = strip.expandKey
            val keyRect = Rect()
            if (expandedBoundsIn(key, this, minTouch, keyRect) && x >= keyRect.left && x < keyRect.right) return key
            return topContainer
        }
        return null
    }

    /** Dispatches [ev] to [target] with its coordinates mapped into the target's own bounds (clamped inside the
     * drawn row for touches in the extra band). */
    private fun dispatchToBandTarget(target: View, ev: MotionEvent): Boolean {
        val rect = Rect()
        boundsInRoot(target, this, rect)
        val maxX = (target.width - 1).coerceAtLeast(0).toFloat()
        val maxY = if (target === topContainer) {
            (strip.height - strip.paddingBottom - 1).coerceAtLeast(0).toFloat()
        } else (target.height - 1).coerceAtLeast(0).toFloat()
        val localX = (ev.x - rect.left).coerceIn(0f, maxX)
        val localY = (ev.y - rect.top).coerceIn(0f, maxY)
        val copy = MotionEvent.obtain(ev)
        copy.setLocation(localX, localY)
        val handled = target.dispatchTouchEvent(copy)
        copy.recycle()
        return handled
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).roundToInt()

    /** A 48dp touch target in the one-handed control capsule: circular ripple, 24dp ink icon. */
    private fun oneHandedButton(res: Int, label: Int): FrameLayout = FrameLayout(context).apply {
        isFocusable = true
        contentDescription = context.getString(label)
        background = RippleDrawable(ColorStateList.valueOf(palette.pressed), null,
            GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(android.graphics.Color.WHITE) })
        addView(ImageView(context).apply {
            setImageResource(res)
            imageTintList = ColorStateList.valueOf(palette.ink)
        }, FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER))
    }

    /** Whether these keys are still the size Settings asks for and in the colours the given key choice and palette
     * draw: a new height, key color or palette needs a new view. */
    fun sized(height: KeyboardHeight) = size.height == height
    fun colored(color: KeyColor, palette: KeyboardPalette) = paints.color == color && this.palette == palette

    override fun showPage(page: KeyboardPage) {
        keys.showPage(page)
        resizeMenu()
        // What TalkBack names the keyboard as it appears, as Gboard's "English (US) (QWERTY)".
        val title = context.getString(R.string.keyboard_pane, page.language.label)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && accessibilityPaneTitle != title) accessibilityPaneTitle = title
    }
    override fun shown(slots: List<Suggestion?>) = strip.suggestions(slots)
    override fun toolsChanged() {
        strip.update()
        // The Action Bar's tools follow the edit history, selection, clipboard and keyboard mode.
        actionBar.updateToolAvailability(ime.engine.canUndo, ime.engine.canRedo,
            ime.engine.canCopy, ime.hasClipboard())
    }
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
        closeMenu(restoreBar = false)
        strip.setExpanded(false, persist = false)
        topContainer.visibility = GONE; keys.openEmoji(strip.stripHeight)
    }
    /** Labs › Keyboard › Emoji search is open: Back leaves it. */
    val searchingEmoji get() = keys.emojiOpen && keys.searching
    fun closeEmoji() = closeEmojiPanel(restoreBar = true)
    /** Leaves the emoji panel; [restoreBar] false leaves the Action Bar for the next panel (the menu) to hide. */
    private fun closeEmojiPanel(restoreBar: Boolean) {
        if (!keys.emojiOpen) return
        keys.closeEmoji(); topContainer.visibility = VISIBLE; strip.update()
        if (restoreBar) restoreActionBar()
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
        closeEmojiPanel(restoreBar = false)
        resizeMenu()
        keys.visibility = GONE; menu.visibility = VISIBLE
        strip.choosing = true; strip.menuOpened(); menu.tools(); strip.update()
        // While the menu is choosing, the Action Bar stays hidden in both placements (its row GONE or its
        // overlay slot collapsed) so the strip's row shows the page title beside the close X; the stored
        // expanded preference is restored when the menu closes.
        restoreActionBar()
    }
    /** The strip's Clipboard tool: the menu's Clipboard page, which going back closes. */
    fun openClipboard() { openMenu(); if (menu.visibility == VISIBLE) menu.clipboardPage(direct = true) }
    /** The language chooser over the keys: a held space bar (Hold space) and TalkBack's space long click
     * open it; picking a language closes it and configures the keys at once. */
    fun openLanguageChooser() { openMenu(); if (menu.visibility == VISIBLE) menu.languagesPage(direct = true) }
    /** The enabled languages changed: an open language chooser lists them again. */
    fun languageChooserChanged() = menu.languageChooserChanged()
    /** Clipboard history's retention changed: an open Clipboard page lists what is still kept again. */
    fun clipboardChanged() = menu.clipboardChanged()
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
    /** [configure] false: the caller sets typing up next (a new field), so the keys are drawn once.
     * Closing the menu restores the Action Bar to the stored open state silently, without a slide. */
    fun closeMenu(configure: Boolean = true, restoreBar: Boolean = true) {
        if (menu.visibility != VISIBLE) return
        menu.visibility = GONE; keys.visibility = VISIBLE
        strip.choosing = false; strip.menuClosed(); keys.refreshSpace()
        if (configure) ime.engine.configureTyping(keepWord = true)
        if (restoreBar) restoreActionBar()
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
    /** The Action Bar slides up into place and back down (never in compact, where the chevron is hidden): an
     * 180ms decelerating slide with no fade, one animator driving translationY and the chevron, instant when
     * animators are disabled or [animate] is false (restoring the stored open state). The bar starts one bar
     * height below its slot (clipped by its row or the strip's top container) and rises to 0 as it expands;
     * collapsing runs the reverse until the row goes GONE. Only translation moves — no per-frame height
     * changes or relayout. In row mode the dedicated row becomes visible (one layout, growing the IME window
     * by the bar's height) and the expand slide starts only after that row is laid out; a collapse goes GONE
     * when its slide ends. Overlay mode slides the bar inside the strip's container. */
    fun setActionBarVisible(visible: Boolean, animate: Boolean = true) {
        val show = visible && !compact
        val target = if (show) 1f else 0f
        if (show) actionBar.ensureBuilt()
        barAnimGeneration++
        if (!animate || !ValueAnimator.areAnimatorsEnabled()) {
            applyBarInstant(show)
            return
        }
        val from = barFraction
        if (from == target) {
            applyBarInstant(show)
            return
        }
        val old = barAnimator
        barAnimator = null
        old?.cancel()
        clearBarLayer()
        // Put the first frame's visuals in place before the slide starts (translated first, then shown, so it
        // never flashes at rest before its first animated frame).
        if (barInRow) actionBarRow.visibility = VISIBLE
        actionBar.translationY = actionBar.barHeight * (1f - from)
        actionBar.alpha = 1f
        if (show) actionBar.visibility = VISIBLE
        updateChevron(from)
        val generation = barAnimGeneration
        if (show && barInRow && from <= 0f) {
            // The row was GONE and has just become VISIBLE: wait for its layout (and window growth) so the
            // slide's first frame has the final geometry and never jumps.
            actionBarRow.doOnPreDraw {
                if (generation == barAnimGeneration) startBarAnimator(from, target, generation)
            }
        } else {
            startBarAnimator(from, target, generation)
        }
    }

    /** Starts the single bar animator (translationY slide-up, chevron) on a hardware layer cleared when it ends. */
    private fun startBarAnimator(from: Float, target: Float, generation: Int) {
        if (generation != barAnimGeneration) return
        actionBar.setLayerType(View.LAYER_TYPE_HARDWARE, null)
        val animator = ValueAnimator.ofFloat(from, target).apply {
            duration = (BAR_ANIMATION_MS * abs(target - from)).toLong().coerceAtLeast(1)
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                val fraction = it.animatedValue as Float
                barFraction = fraction
                actionBar.translationY = actionBar.barHeight * (1f - fraction)
                actionBar.alpha = 1f
                updateChevron(fraction)
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationCancel(animation: android.animation.Animator) {
                    clearBarLayer()
                }
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    clearBarLayer()
                    if (barAnimator !== animation) return
                    barAnimator = null
                    if (barFraction <= 0f) finishBarCollapsed() else finishBarExpanded()
                }
            })
        }
        barAnimator = animator
        animator.start()
    }

    /** Collapsed exact state: row GONE, bar INVISIBLE (below the clip), translation/alpha reset for the next expand. */
    private fun finishBarCollapsed() {
        barFraction = 0f
        actionBar.translationY = 0f
        actionBar.alpha = 1f
        actionBar.visibility = INVISIBLE
        actionBarRow.visibility = GONE
        updateChevron(0f)
    }

    /** Expanded exact state: row VISIBLE in row mode, bar shown at rest. */
    private fun finishBarExpanded() {
        barFraction = 1f
        actionBar.translationY = 0f
        actionBar.alpha = 1f
        actionBar.visibility = VISIBLE
        if (barInRow) actionBarRow.visibility = VISIBLE else actionBarRow.visibility = GONE
        updateChevron(1f)
    }

    /** Applies the collapsed or expanded state exactly, cancelling any running or pending slide. */
    private fun applyBarInstant(show: Boolean) {
        barAnimGeneration++
        val old = barAnimator
        barAnimator = null
        old?.cancel()
        clearBarLayer()
        barFraction = if (show) 1f else 0f
        actionBar.translationY = 0f
        actionBar.alpha = 1f
        actionBar.visibility = if (show) VISIBLE else INVISIBLE
        actionBarRow.visibility = if (show && barInRow) VISIBLE else GONE
        updateChevron(barFraction)
    }

    private fun clearBarLayer() {
        if (actionBar.layerType != View.LAYER_TYPE_NONE) actionBar.setLayerType(View.LAYER_TYPE_NONE, null)
    }

    /** The expand button's glyph and name: an X (close) only while the Hex menu is choosing; otherwise the
     * chevron turned by its side and the slide's [fraction], with the expand/collapse name (including while
     * the Action Bar is open). */
    private fun updateChevron(fraction: Float = barFraction) {
        val close = strip.choosing
        if (chevronClose != close) {
            chevronIcon.setImageResource(if (close) R.drawable.ic_cancel else R.drawable.ic_chevron_right)
            chevronClose = close
        }
        val label = if (close) {
            chevronIcon.rotation = 0f
            R.string.keyboard_close
        } else {
            chevronIcon.rotation = chevronRotation(ime.feedback.actionBarLeft, fraction)
            if (fraction >= 0.5f) R.string.keyboard_collapse_actions else R.string.keyboard_expand_actions
        }
        if (chevronLabel != label) {
            chevronLabel = label
            strip.expandKey.contentDescription = context.getString(label)
        }
    }
    /** The menu opened or closed: the expand button turns to or from its close X. */
    fun refreshChevron() = updateChevron()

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
        actionBar.alpha = 1f
        actionBar.translationY = actionBar.barHeight * (1f - barFraction)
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

    /** Keyboard › Action bar placement or Expand button on the left changed: move the bar to its new place,
     * mirror it, update its gutter and restore the stored open state silently. */
    fun refreshActionBarPlacement() {
        barAnimGeneration++
        val old = barAnimator
        barAnimator = null
        old?.cancel()
        clearBarLayer()
        val row = ime.feedback.actionBarMode == ActionBarMode.Row
        if (row != barInRow) attachActionBar(row)
        actionBar.setRowMode(row)
        actionBar.setMirrored(!ime.feedback.actionBarLeft)
        applyActionBarGutter()
        restoreActionBar()
    }

    /** Restores the Action Bar to the stored open state without a slide (new view, emoji closed, placement
     * changed). While the Hex menu is choosing the bar stays hidden in both placements (row GONE or overlay
     * collapsed) so the strip's page title is visible; closing the menu restores the stored state. Compact
     * mode ignores the Action Bar as before. */
    private fun restoreActionBar() {
        strip.setExpanded(ime.feedback.actionBarOpen && !compact && !strip.choosing, persist = false, animate = false)
    }

    override fun onDetachedFromWindow() {
        barAnimGeneration++
        val bar = barAnimator
        barAnimator = null
        bar?.cancel()
        clearBarLayer()
        oneHandedAnimator?.cancel(); oneHandedAnimator = null
        super.onDetachedFromWindow()
    }

    /** One-handed mode changed: compose its narrowing over the stored system insets. */
    fun applyOneHanded() = applyPadding()

    /** The root's padding carries only the system-bar insets (never the one-handed narrowing). The blank side's
     * 20% becomes the panel's margin in portrait while one-handed (never in landscape or compact), plus an 8dp
     * bottom margin while floating so the rounded bottom corners and shadow show. Unchanged values are not
     * re-set (one layout pass per state change; nothing is animated per frame). */
    private fun applyPadding() {
        val fullWidth = if (width > 0) width else resources.displayMetrics.widthPixels
        val portrait = resources.configuration.orientation != Configuration.ORIENTATION_LANDSCAPE
        val extra = oneHandedExtra(fullWidth, ime.feedback.oneHanded, portrait, compact)
        val leftAnchored = ime.feedback.oneHandedLeft
        val floatingNow = extra > 0
        if (paddingLeft != baseLeft || paddingRight != baseRight || paddingBottom != baseBottom) {
            setPadding(baseLeft, 0, baseRight, baseBottom)
        }
        applyPanelMargins(floatingNow, extra)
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

    /** Gives the panel its one-handed narrowing as a margin on the blank side (and the 8dp bottom gap while
     * floating), so the blank column is real layout space where the controls sit instead of root padding. */
    private fun applyPanelMargins(floatingNow: Boolean, extraPx: Int) {
        val (leftExtra, rightExtra) = oneHandedInsets(extraPx, ime.feedback.oneHandedLeft)
        val bottom = if (floatingNow) dp(8) else 0
        val params = panel.layoutParams as? LayoutParams ?: return
        if (params.marginStart != leftExtra || params.marginEnd != rightExtra ||
            params.topMargin != 0 || params.bottomMargin != bottom) {
            params.marginStart = leftExtra
            params.marginEnd = rightExtra
            params.topMargin = 0
            params.bottomMargin = bottom
            panel.layoutParams = params
        }
    }

    /** The floating panel look while one-handed in portrait: 24dp rounded keyboard-coloured panel with a
     * 1dp rule rim, 8dp elevation clipped to its outline, over a transparent root; the tonal control
     * capsule sits vertically centred in the blank side (modifier fill, 1dp rule rim, ink icons, above the
     * panel). Entering and exiting animate the panel's translationX and the capsule's alpha (~200ms decelerate,
     * instant when animators are disabled); the panel's margins and the root padding are applied once per state
     * change, never per frame. Off restores the flat full-width look (root keyboard colour, panel transparent,
     * no margins). */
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
                setColor(palette.keyboard)
                setStroke(dp(1), palette.rule)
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
            oneHandedEnteredAt = SystemClock.uptimeMillis()
            oneHandedControls.visibility = VISIBLE
            placeControls(extraPx)
            if (ValueAnimator.areAnimatorsEnabled()) {
                val slide = sideSlide()
                panel.translationX = -slide
                oneHandedControls.alpha = 0f
                animateOneHanded(enter = true, panelFrom = -slide)
            } else {
                panel.translationX = 0f
                showControlsEnd()
            }
        } else {
            setBackgroundColor(palette.keyboard)
            panel.background = null
            panel.elevation = 0f
            panel.clipToOutline = false
            panel.outlineProvider = ViewOutlineProvider.BACKGROUND
            panel.isClickable = false
            isClickable = false
            panel.translationX = 0f
            // The panel's margins are already back to the full width; the capsule fades out in place on the
            // blank side while the panel slides from it toward its anchored position.
            if (oneHandedControls.visibility == VISIBLE && ValueAnimator.areAnimatorsEnabled()) {
                val panelFrom = if (ime.feedback.oneHandedLeft) -lastExtraPx.toFloat() else lastExtraPx.toFloat()
                panel.translationX = panelFrom
                oneHandedControls.alpha = 1f
                animateOneHanded(enter = false, panelFrom = panelFrom)
            } else {
                showControlsGone()
            }
        }
    }

    /** The direction toward the blank side: left of a right-anchored panel, right of a left-anchored one. */
    private fun sideSlide(): Float = if (ime.feedback.oneHandedLeft) dp(16).toFloat() else -dp(16).toFloat()

    /** Places the capsule vertically centred in the blank side (opposite the panel's anchor), directly in that
     * side's layout space (no translation): its gravity and side margin follow the blank side, its horizontal
     * padding shrinks on very narrow blanks so the 48dp buttons still fit, and the side button that points away
     * from the current anchor is enabled. */
    private fun placeControls(extraPx: Int) {
        val leftAnchored = ime.feedback.oneHandedLeft
        val controls = oneHandedControls
        val button = dp(48)
        val available = extraPx.coerceAtLeast(0)
        val horizontal = ((available - button) / 2).coerceIn(0, dp(4))
        controls.setPadding(horizontal, dp(4), horizontal, dp(4))
        val sideMargin = (available - (button + 2 * horizontal)).coerceIn(0, dp(6))
        val params = controls.layoutParams as? LayoutParams ?: return
        params.gravity = Gravity.CENTER_VERTICAL or (if (leftAnchored) Gravity.END else Gravity.START)
        params.marginStart = if (leftAnchored) 0 else sideMargin
        params.marginEnd = if (leftAnchored) sideMargin else 0
        params.topMargin = 0
        params.bottomMargin = 0
        controls.layoutParams = params
        updateOneHandedControls(leftAnchored)
    }

    /** Dims and disables the side button pointing toward the side the keyboard is already anchored on. */
    private fun updateOneHandedControls(leftAnchored: Boolean) {
        val canMoveLeft = oneHandedCanMove(leftAnchored, moveLeft = true)
        val canMoveRight = oneHandedCanMove(leftAnchored, moveLeft = false)
        moveLeftKey.isEnabled = canMoveLeft
        moveLeftKey.isClickable = canMoveLeft
        moveLeftKey.alpha = if (canMoveLeft) 1f else 0.45f
        moveRightKey.isEnabled = canMoveRight
        moveRightKey.isClickable = canMoveRight
        moveRightKey.alpha = if (canMoveRight) 1f else 0.45f
    }

    private fun showControlsEnd() {
        oneHandedControls.alpha = 1f
        oneHandedControls.visibility = VISIBLE
    }

    private fun showControlsGone() {
        oneHandedControls.alpha = 1f
        oneHandedControls.visibility = GONE
    }

    /** One-handed mode's slide: the panel settles from the blank side while the capsule fades in or out. */
    private fun animateOneHanded(enter: Boolean, panelFrom: Float) {
        val animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 200
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                val t = it.animatedValue as Float
                val remaining = 1f - t
                panel.translationX = panelFrom * remaining
                oneHandedControls.alpha = if (enter) t else remaining
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    if (oneHandedAnimator === animation) {
                        oneHandedAnimator = null
                        panel.translationX = 0f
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
    /** The strip's hint line: the idle hint (while the menu is choosing, the page title shows on the strip's
     * inline menu title beside the close X instead; statusText stays hidden). */
    fun status(hint: String) {
        strip.status(hint)
        keys.refreshSpace()
        strip.update()
    }
    fun flushRollover() = keys.flushRollover()
    fun cancelGestures() { keys.cancelGestures() }
    /** The editor went away: the next one starts on the letters. The user's expanded Action Bar is kept
     * (restored silently by [closeMenu]/[closeEmoji] if one of those panels was open). */
    fun reset() { heldAt = null; closeMenu(); closeEmoji() }
}
