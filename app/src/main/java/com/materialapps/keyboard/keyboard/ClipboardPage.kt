package com.materialapps.keyboard.keyboard

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.util.LruCache
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.materialapps.keyboard.R
import com.materialapps.keyboard.useInter
import java.io.File
import java.lang.ref.WeakReference
import java.util.concurrent.Executors
import kotlin.math.roundToInt

/** One row of the Clipboard page: a stored copy (marked current when it matches the clipboard) or a live
 * current clip not stored in history yet. */
internal sealed interface ClipboardEntry {
    val current: Boolean
    val pinned: Boolean
    data class Stored(val item: CopiedText, override val current: Boolean = false) : ClipboardEntry {
        override val pinned get() = item.pinned
    }
    data class LiveText(val text: String, val copiedAt: Long) : ClipboardEntry {
        override val current get() = true
        override val pinned get() = false
    }
    data class LiveImage(val uri: String, val mime: String?, val copiedAt: Long) : ClipboardEntry {
        override val current get() = true
        override val pinned get() = false
    }
}

/** The Clipboard page's row order: pinned copies first (in their stored order), then the recent group newest
 * first by copy time. The recent group combines the unpinned stored copies and the live (not yet stored) current
 * clip, sorted by copiedAt descending (the live clip's missing timestamp sorts last), with the current copy
 * before equal-timestamp rows. The current clip is marked current in its own group: a pinned match keeps its
 * pinned position and is never hoisted above pinned items, while an unpinned match takes its copy time's place
 * in the recent group. An item unpinned later (its copiedAt refreshed to now) therefore sorts above an older
 * live current clip. */
internal fun clipboardEntries(history: List<CopiedText>, clip: CurrentClip?): List<ClipboardEntry> {
    val pinned = history.filter { it.pinned }
    val unpinned = history.filterNot { it.pinned }
    if (clip == null) {
        return pinned.map { ClipboardEntry.Stored(it) } +
            unpinned.sortedByDescending { it.copiedAt }.map { ClipboardEntry.Stored(it) }
    }
    val match = if (clip.isImage) {
        if (clip.copiedAt > 0) history.indexOfFirst { it.isImage && it.copiedAt == clip.copiedAt } else -1
    } else history.indexOfFirst { !it.isImage && it.text == clip.text }
    val matched = if (match >= 0) history[match] else null
    if (matched != null && matched.pinned) {
        return pinned.map { ClipboardEntry.Stored(it, current = it === matched) } +
            unpinned.sortedByDescending { it.copiedAt }.map { ClipboardEntry.Stored(it) }
    }
    val recent = ArrayList<RecentEntry>()
    for (item in unpinned) {
        val current = item === matched
        recent.add(RecentEntry(ClipboardEntry.Stored(item, current = current), item.copiedAt, current, recent.size))
    }
    if (matched == null) {
        val live: ClipboardEntry = if (clip.isImage) ClipboardEntry.LiveImage(clip.imageUri!!, clip.mime, clip.copiedAt)
        else ClipboardEntry.LiveText(clip.text!!, clip.copiedAt)
        recent.add(RecentEntry(live, clip.copiedAt.coerceAtLeast(0L), true, recent.size))
    }
    val orderedRecent = recent.sortedWith(
        compareByDescending<RecentEntry> { it.copiedAt }
            .thenByDescending { it.current }
            .thenBy { it.order }
    )
    return pinned.map { ClipboardEntry.Stored(it) } + orderedRecent.map { it.entry }
}

/** One row of the recent group while it is being ordered: its copy time, whether it is the current clip (to win
 * equal timestamps) and its stored order (to stay deterministic). */
private class RecentEntry(val entry: ClipboardEntry, val copiedAt: Long, val current: Boolean, val order: Int)

/** The Hex menu's Clipboard page (Labs › Keyboard › Clipboard history): a compact list of each kept text or
 * image on one 48dp row (pinned first, pinned rows filled in the modifier colour and unpinned rows in the key
 * colour); the current clip is marked current in its own group (a pinned match stays among pinned, while an
 * unpinned match or a live not-yet-stored clip sits in the recent group ordered by copy time, so a later unpin
 * sorts above an older current clip), shows a quiet "Current" label and is named "Current" for TalkBack.
 * Followed by the quiet limit note and Clear at the very bottom (asking first, and saying that pinned items
 * stay). A tap types the text or pastes the image and closes the menu; each row ends in 48dp Pin/Unpin (while
 * history is on) and Delete buttons (the live current row's reads "Clear clipboard" and confirms at the bottom
 * before clearing the system clipboard, while a stored row's Delete removes only its history entry at once).
 * The rows take the system's key colour, as the emoji panel does, whatever the key colours. */
internal class ClipboardPage(private val context: Context, private val palette: KeyboardPalette, private val body: LinearLayout,
                             private val paste: (String) -> Unit, private val redraw: () -> Unit,
                             private val current: () -> CurrentClip? = { null },
                             private val pasteImage: (String) -> Unit = {},
                             private val pasteCurrent: () -> Unit = {},
                             private val clearCurrent: () -> Unit = {},
                             private val historyOn: () -> Boolean = { true }) {
    /** Whether Clear is asking for confirmation; reset when the page opens. */
    private var clearing = false
    /** Whether clearing the live current clip is asking for confirmation; reset when the page opens. */
    private var confirmingCurrent = false

    /** Any pending confirmation is dropped when the page opens afresh. */
    fun resetConfirms() { clearing = false; confirmingCurrent = false }

    private val density = context.resources.displayMetrics.density
    private fun dp(n: Float) = (density * n).roundToInt()
    private fun s(id: Int) = context.getString(id)
    private fun color(id: Int) = palette.color(id)

    fun fill() {
        val on = historyOn()
        val history = if (on) ClipboardHistory.items(context) else emptyList()
        val entries = clipboardEntries(history, current())
        val hasLive = entries.any { it is ClipboardEntry.LiveText || it is ClipboardEntry.LiveImage }
        if (confirmingCurrent && !hasLive) confirmingCurrent = false
        if (!on) {
            body.addView(text(s(R.string.keyboard_clipboard_off), 14f, 450, R.color.quiet).apply {
                setPadding(dp(16f), dp(16f), dp(16f), if (entries.isEmpty()) dp(24f) else dp(6f))
            }, LinearLayout.LayoutParams(-1, -2))
            if (entries.isEmpty()) return
            entries.forEach(::tile)
            footer(unpinned = 0, hasLive = hasLive)
            body.addView(View(context), LinearLayout.LayoutParams(-1, dp(KeyboardMetrics.GAP)))
            return
        }
        if (entries.isEmpty()) {
            body.addView(text(s(R.string.keyboard_clipboard_empty), 14f, 450, R.color.quiet).apply {
                gravity = Gravity.CENTER; setPadding(dp(16f), dp(28f), dp(16f), dp(28f))
            }, LinearLayout.LayoutParams(-1, -2))
            return
        }
        entries.forEach(::tile)
        body.addView(text(s(R.string.clipboard_limit_note), 12f, 450, R.color.quiet).apply {
            setPadding(dp(16f), dp(12f), dp(16f), 0)
        }, LinearLayout.LayoutParams(-1, -2))
        footer(history.count { !it.pinned }, hasLive)
        body.addView(View(context), LinearLayout.LayoutParams(-1, dp(KeyboardMetrics.GAP)))
    }

    /** The bottom Clear area below the limit note: while a confirmation asks, the question padded 16dp sideways
     * on its own line with end-aligned Cancel and Clear/Clear clipboard actions under it; otherwise a centered
     * full-width Clear action while anything unpinned can go. Nothing while every kept copy is pinned. */
    private fun footer(unpinned: Int, hasLive: Boolean) {
        if (confirmingCurrent && hasLive) {
            confirm(s(R.string.keyboard_clipboard_clear_current_confirm), R.string.keyboard_clipboard_clear) {
                confirmingCurrent = false
                clearCurrent()
                redraw()
            }
        } else if (clearing && unpinned > 0) {
            confirm(context.resources.getQuantityString(R.plurals.keyboard_clipboard_clear_confirm, unpinned, unpinned),
                R.string.keyboard_clipboard_clear) {
                ClipboardHistory.clearUnpinned(context)
                clearing = false
                redraw()
            }
        } else if (unpinned > 0) {
            body.addView(action(R.string.keyboard_clipboard_clear) { clearing = true; confirmingCurrent = false; redraw() }
                .apply { minimumHeight = dp(48f) }, LinearLayout.LayoutParams(-1, -2))
        }
    }

    /** A bottom in-page confirmation: a quiet question line then end-aligned Cancel and confirm actions. */
    private fun confirm(question: String, confirmLabel: Int, confirm: () -> Unit) {
        body.addView(text(question, 13f, 500, R.color.ink).apply {
            maxLines = 2; setPadding(dp(16f), dp(12f), dp(16f), 0)
        }, LinearLayout.LayoutParams(-1, -2))
        val actions = LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL or Gravity.END; setPadding(dp(4f), 0, dp(4f), 0)
        }
        actions.addView(action(R.string.keyboard_clipboard_cancel) { clearing = false; confirmingCurrent = false; redraw() }
            .apply { minimumHeight = dp(48f) })
        actions.addView(action(confirmLabel) { confirm() }.apply { minimumHeight = dp(48f) })
        body.addView(actions, LinearLayout.LayoutParams(-1, -2))
    }

    private fun tile(entry: ClipboardEntry) {
        val pinned = entry.pinned
        val showPin = entry is ClipboardEntry.Stored || historyOn()
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(48f)
            setPadding(dp(12f), 0, dp(4f), 0)
            background = tileShape(pinned)
            isFocusable = true
            contentDescription = describe(entry)
            setOnClickListener {
                clearing = false; confirmingCurrent = false
                when (entry) {
                    is ClipboardEntry.Stored -> if (entry.item.isImage) {
                        if (entry.current) pasteCurrent() else pasteImage(entry.item.uri!!)
                    } else paste(entry.item.text)
                    is ClipboardEntry.LiveText -> paste(entry.text)
                    is ClipboardEntry.LiveImage -> pasteCurrent()
                }
            }
        }
        when (entry) {
            is ClipboardEntry.Stored -> if (entry.item.isImage) {
                row.addView(imageHolder(path = entry.item.uri!!),
                    LinearLayout.LayoutParams(dp(40f), dp(40f)).apply { marginEnd = dp(10f) })
            }
            is ClipboardEntry.LiveImage -> {
                row.addView(imageHolder(uri = Uri.parse(entry.uri)),
                    LinearLayout.LayoutParams(dp(40f), dp(40f)).apply { marginEnd = dp(10f) })
            }
            is ClipboardEntry.LiveText -> Unit
        }
        // A quiet visible "Current" marker before the preview; the row's TalkBack name already carries it too.
        if (entry.current) {
            row.addView(text(s(R.string.keyboard_clipboard_current), 11f, 550, R.color.quiet).apply {
                maxLines = 1
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(8f) })
        }
        val preview = when (entry) {
            is ClipboardEntry.Stored -> if (entry.item.isImage) null else ClipboardRules.preview(entry.item.text)
            is ClipboardEntry.LiveText -> ClipboardRules.preview(entry.text)
            is ClipboardEntry.LiveImage -> null
        }
        if (preview != null) {
            row.addView(text(preview.replace('\n', ' '), 15f, 450, R.color.ink).apply {
                maxLines = 1; ellipsize = TextUtils.TruncateAt.END
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }, LinearLayout.LayoutParams(0, -2, 1f))
        } else {
            row.addView(View(context), LinearLayout.LayoutParams(0, 1, 1f))
        }
        if (showPin) {
            row.addView(tileAction(if (pinned) R.string.keyboard_clipboard_unpin else R.string.keyboard_clipboard_pin,
                R.drawable.ic_pin, pinned) { togglePin(entry) }, LinearLayout.LayoutParams(dp(48f), dp(48f)))
        }
        // The live current row's delete clears Android's clipboard, so it says so and asks first; a stored row's
        // delete removes only its history entry immediately (even when it matches the current clip).
        val live = entry is ClipboardEntry.LiveText || entry is ClipboardEntry.LiveImage
        row.addView(tileAction(if (live) R.string.keyboard_clipboard_clear_current else R.string.keyboard_clipboard_delete,
            R.drawable.ic_trash, false) { delete(entry) }, LinearLayout.LayoutParams(dp(48f), dp(48f)))
        body.addView(row, LinearLayout.LayoutParams(-1, -2).apply {
            val side = dp(KeyboardMetrics.SIDE + KeyboardMetrics.GAP / 2)
            marginStart = side; marginEnd = side; topMargin = dp(KeyboardMetrics.GAP)
        })
    }

    private fun describe(entry: ClipboardEntry): String {
        val parts = ArrayList<String>()
        parts.add(when (entry) {
            is ClipboardEntry.Stored -> if (entry.item.isImage) s(R.string.clipboard_image) else ClipboardRules.preview(entry.item.text)
            is ClipboardEntry.LiveText -> ClipboardRules.preview(entry.text)
            is ClipboardEntry.LiveImage -> s(R.string.clipboard_image)
        })
        if (entry.current) parts.add(s(R.string.keyboard_clipboard_current))
        if (entry.pinned) parts.add(s(R.string.keyboard_clipboard_pinned))
        return parts.filter { it.isNotEmpty() }.joinToString(", ")
    }

    private fun togglePin(entry: ClipboardEntry) {
        clearing = false; confirmingCurrent = false
        when (entry) {
            is ClipboardEntry.Stored -> ClipboardHistory.pinItem(context, entry.item, !entry.item.pinned)
            is ClipboardEntry.LiveText -> if (historyOn()) {
                ClipboardHistory.pinCurrentText(context, entry.text,
                    entry.copiedAt.takeIf { it > 0 } ?: System.currentTimeMillis())
            }
            is ClipboardEntry.LiveImage -> if (historyOn()) {
                val at = entry.copiedAt.takeIf { it > 0 } ?: System.currentTimeMillis()
                ClipboardHistory.keepImage(context, Uri.parse(entry.uri), entry.mime, at) { mainHandler.post { redraw() } }
            }
        }
        redraw()
    }

    private fun delete(entry: ClipboardEntry) {
        clearing = false
        when (entry) {
            is ClipboardEntry.Stored -> {
                confirmingCurrent = false
                ClipboardHistory.deleteItem(context, entry.item)
                redraw()
            }
            // The live clip is Android's primary clipboard: ask at the bottom before clearing it.
            is ClipboardEntry.LiveText, is ClipboardEntry.LiveImage -> {
                confirmingCurrent = true
                redraw()
            }
        }
    }

    /** A 48dp tile button with its own accessible name; selected fills its background and darkens its icon. Pressing
     * it never reaches the row's paste click. */
    private fun tileAction(label: Int, icon: Int, selected: Boolean, click: () -> Unit) = FrameLayout(context).apply {
        isFocusable = true; isSelected = selected; contentDescription = s(label); background = iconShape(selected)
        setOnClickListener { click() }
        addView(ImageView(context).apply {
            setImageResource(icon)
            imageTintList = ColorStateList.valueOf(color(if (selected) R.color.ink else R.color.quiet))
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }, FrameLayout.LayoutParams(dp(20f), dp(20f), Gravity.CENTER))
    }

    /** An image copy's 40dp thumbnail: a neutral placeholder at once, then a sampled decode on a background thread;
     * the Image text stays as the fallback when it cannot be read. Cached by path and mtime (or URI) so reopening the
     * menu is instant, and a view only binds while its tag still matches the same image and it is attached. */
    private fun imageHolder(path: String? = null, uri: Uri? = null): FrameLayout {
        val key = imageKey(path, uri)
        val image = ImageView(context).apply {
            tag = key
            scaleType = ImageView.ScaleType.FIT_CENTER
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            background = GradientDrawable().apply {
                cornerRadius = KeyboardMetrics.CORNER * density
                setColor(color(R.color.rule))
            }
        }
        val fallback = text(s(R.string.clipboard_image), 10f, 450, R.color.ink).apply {
            gravity = Gravity.CENTER
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            visibility = View.GONE
        }
        val holder = FrameLayout(context).apply {
            tag = key
            addView(image, FrameLayout.LayoutParams(-1, -1))
            addView(fallback, FrameLayout.LayoutParams(-1, -1))
        }
        val cached = thumbCache.get(key)
        if (cached != null) {
            image.setImageBitmap(cached)
            image.background = null
            return holder
        }
        val target = dp(40f).coerceAtLeast(1)
        val holderRef = WeakReference(holder)
        val resolver = context.applicationContext.contentResolver
        thumbExecutor.execute {
            val bitmap = decodeThumbnail(path, uri, resolver, target)
            if (bitmap != null) thumbCache.put(key, bitmap)
            mainHandler.post {
                val view = holderRef.get() ?: return@post
                if (view.tag != key || view.parent == null) return@post
                val img = view.getChildAt(0) as? ImageView ?: return@post
                val label = view.getChildAt(1) as? TextView ?: return@post
                if (bitmap != null) {
                    img.setImageBitmap(bitmap)
                    img.background = null
                } else {
                    img.visibility = View.GONE
                    label.visibility = View.VISIBLE
                }
            }
        }
        return holder
    }

    private companion object {
        /** Decoded thumbnails shared across menu openings, capped at about 8 MB. */
        val thumbCache = object : LruCache<String, Bitmap>(8 * 1024 * 1024) {
            override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount.coerceAtLeast(value.byteCount)
        }
        val thumbExecutor = Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "Hex clipboard thumbnails").apply { isDaemon = true }
        }
        val mainHandler = Handler(Looper.getMainLooper())

        fun imageKey(path: String?, uri: Uri?): String =
            if (uri != null) "uri:$uri" else "file:$path:${path?.let { File(it).lastModified() } ?: 0L}"

        /** Bounds first, then a sampled decode; null when the image cannot be read. */
        fun decodeThumbnail(path: String?, uri: Uri?, resolver: android.content.ContentResolver?, target: Int): Bitmap? = try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            if (uri != null) resolver?.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            else if (path != null) BitmapFactory.decodeFile(path, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) null else {
                var sample = 1
                while (bounds.outWidth / (sample * 2) >= target || bounds.outHeight / (sample * 2) >= target) sample *= 2
                val options = BitmapFactory.Options().apply { inSampleSize = sample }
                if (uri != null) resolver?.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
                else if (path != null) BitmapFactory.decodeFile(path, options) else null
            }
        } catch (_: Exception) {
            null
        }
    }

    /** A row's own look: unpinned rows in the key colour, pinned rows highlighted in the modifier colour
     * (current/latest copies are not highlighted, pinned or not), darker while pressed. */
    private fun tileShape(pinned: Boolean): StateListDrawable {
        fun shape(c: Int) = GradientDrawable().apply { cornerRadius = KeyboardMetrics.CORNER * density; setColor(color(c)) }
        val rest = if (pinned) R.color.modifier else R.color.key
        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), shape(R.color.pressed))
            addState(intArrayOf(), shape(rest))
        }
    }

    /** A tile button's look: pressed darkens it, a selected pin sits on a key-coloured circle (visible against
     * the modifier pinned row) with an ink icon, otherwise it sits on the tile without a background. */
    private fun iconShape(selected: Boolean): StateListDrawable {
        fun shape(c: Int) = GradientDrawable().apply { cornerRadius = KeyboardMetrics.CORNER * density; setColor(color(c)) }
        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), shape(R.color.pressed))
            if (selected) addState(intArrayOf(android.R.attr.state_selected), shape(R.color.key))
            addState(intArrayOf(), ColorDrawable(Color.TRANSPARENT))
        }
    }

    private fun action(label: Int, act: () -> Unit) = text(s(label), 15f, 500, R.color.ink).apply {
        gravity = Gravity.CENTER; minWidth = dp(48f); minHeight = dp(44f); setPadding(dp(12f), 0, dp(12f), 0)
        isFocusable = true; setOnClickListener { act() }
    }

    private fun text(value: String, size: Float, weight: Int, color: Int) = TextView(context).apply {
        text = value; setTextSize(TypedValue.COMPLEX_UNIT_DIP, size); useInter(weight); includeFontPadding = false
        setTextColor(color(color))
    }
}
