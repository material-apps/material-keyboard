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
import androidx.core.view.ViewCompat
import com.materialapps.keyboard.R
import com.materialapps.keyboard.useInter
import java.io.File
import java.lang.ref.WeakReference
import java.util.concurrent.Executors
import kotlin.math.roundToInt

/** The Hex menu's Clipboard page (Labs › Keyboard › Clipboard history): a line saying what a tap does and how many
 * items are kept, with Clear set apart at its end, then the current clip and each kept text or image on a key-coloured
 * tile, pinned first. A tap types the text or pastes the image and closes the menu; every tile shows Delete and,
 * while history is on, Pin/Unpin buttons of its own (and TalkBack actions). Clear asks first and says that pinned
 * items stay. The tiles take the system's key colour, as the emoji panel does, whatever the key colours. */
internal class ClipboardPage(private val context: Context, private val body: LinearLayout,
                             private val paste: (String) -> Unit, private val redraw: () -> Unit,
                             private val current: () -> CurrentClip? = { null },
                             private val pasteImage: (String) -> Unit = {},
                             private val pasteCurrent: () -> Unit = {},
                             private val clearCurrent: () -> Unit = {},
                             private val historyOn: () -> Boolean = { true }) {
    /** Whether Clear is asking; reset when the page opens. */
    var clearing = false
    private val density = context.resources.displayMetrics.density
    private fun dp(n: Float) = (density * n).roundToInt()
    private fun s(id: Int) = context.getString(id)
    private fun color(id: Int) = context.getColor(id)

    private sealed interface Entry {
        val current: Boolean
        val pinned: Boolean
    }
    private data class Stored(val item: CopiedText, override val current: Boolean = false) : Entry {
        override val pinned get() = item.pinned
    }
    private data class LiveText(val text: String, val copiedAt: Long) : Entry {
        override val current get() = true
        override val pinned get() = false
    }
    private data class LiveImage(val uri: String, val mime: String?, val copiedAt: Long) : Entry {
        override val current get() = true
        override val pinned get() = false
    }

    fun fill() {
        val on = historyOn()
        val history = if (on) ClipboardHistory.items(context) else emptyList()
        val entries = entries(history, current())
        if (!on) {
            body.addView(text(s(R.string.keyboard_clipboard_off), 14f, 450, R.color.quiet).apply {
                setPadding(dp(16f), dp(16f), dp(16f), if (entries.isEmpty()) dp(24f) else dp(6f))
            }, LinearLayout.LayoutParams(-1, -2))
            if (entries.isEmpty()) return
            entries.forEach(::tile)
            body.addView(View(context), LinearLayout.LayoutParams(-1, dp(KeyboardMetrics.GAP)))
            return
        }
        if (entries.isEmpty()) {
            body.addView(text(s(R.string.keyboard_clipboard_empty), 14f, 450, R.color.quiet).apply {
                gravity = Gravity.CENTER; setPadding(dp(16f), dp(28f), dp(16f), dp(28f))
            }, LinearLayout.LayoutParams(-1, -2))
            return
        }
        header(history.count { !it.pinned }, history.count { it.pinned })
        entries.forEach(::tile)
        body.addView(text(s(R.string.clipboard_limit_note), 12f, 450, R.color.quiet).apply {
            setPadding(dp(16f), dp(12f), dp(16f), 0)
        }, LinearLayout.LayoutParams(-1, -2))
        body.addView(View(context), LinearLayout.LayoutParams(-1, dp(KeyboardMetrics.GAP)))
    }

    /** The current clip first (matching a kept item shows that one first, marked current), then pinned items, then the
     * recent ones; a matching text is compared by its text, an image by Android's copy timestamp. */
    private fun entries(history: List<CopiedText>, clip: CurrentClip?): List<Entry> {
        if (clip == null) return history.map { Stored(it) }
        val match = if (clip.isImage) {
            if (clip.copiedAt > 0) history.indexOfFirst { it.isImage && it.copiedAt == clip.copiedAt } else -1
        } else history.indexOfFirst { !it.isImage && it.text == clip.text }
        if (match >= 0) {
            return listOf(Stored(history[match], current = true)) +
                history.filterIndexed { index, _ -> index != match }.map { Stored(it) }
        }
        val live: Entry = if (clip.isImage) LiveImage(clip.imageUri!!, clip.mime, clip.copiedAt)
        else LiveText(clip.text!!, clip.copiedAt)
        return listOf(live) + history.map { Stored(it) }
    }

    /** The line above the tiles: what a tap does and how many items are kept, and Clear at its end; while Clear asks,
     * its question instead. */
    private fun header(unpinned: Int, pinned: Int) {
        val line = LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL; minimumHeight = dp(40f); setPadding(dp(16f), 0, dp(4f), 0)
        }
        if (clearing && unpinned > 0) {
            line.addView(text(context.resources.getQuantityString(R.plurals.keyboard_clipboard_clear_confirm, unpinned, unpinned),
                13f, 500, R.color.ink).apply { maxLines = 2 }, LinearLayout.LayoutParams(0, -2, 1f))
            line.addView(action(R.string.keyboard_clipboard_cancel) { clearing = false; redraw() })
            line.addView(action(R.string.keyboard_clipboard_clear) {
                ClipboardHistory.clearUnpinned(context); clearing = false; redraw()
            })
        } else {
            val info = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL; setPadding(0, dp(6f), 0, dp(6f))
            }
            info.addView(text(s(R.string.keyboard_clipboard_hint), 13f, 450, R.color.quiet).apply { maxLines = 2 })
            if (unpinned + pinned > 0) {
                val recent = context.resources.getQuantityString(R.plurals.keyboard_clipboard_recent_count, unpinned, unpinned)
                val pinnedText = context.resources.getQuantityString(R.plurals.keyboard_clipboard_pinned_count, pinned, pinned)
                val counts = when {
                    pinned > 0 && unpinned > 0 -> "$pinnedText · $recent"
                    pinned > 0 -> pinnedText
                    else -> recent
                }
                info.addView(text(counts, 12f, 450, R.color.quiet).apply { setPadding(0, dp(2f), 0, 0) })
            }
            line.addView(info, LinearLayout.LayoutParams(0, -2, 1f))
            if (unpinned > 0) line.addView(action(R.string.keyboard_clipboard_clear) { clearing = true; redraw() })
        }
        body.addView(line, LinearLayout.LayoutParams(-1, -2))
    }

    private fun tile(entry: Entry) {
        val pinned = entry.pinned
        val showPin = entry is Stored || historyOn()
        val tile = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = keyShape()
        }
        val face = LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL; setPadding(dp(12f), dp(10f), dp(8f), dp(10f)); minimumHeight = dp(44f)
            isFocusable = true
            contentDescription = describe(entry)
            setOnClickListener {
                clearing = false
                when (entry) {
                    is Stored -> if (entry.item.isImage) {
                        if (entry.current) pasteCurrent() else pasteImage(entry.item.uri!!)
                    } else paste(entry.item.text)
                    is LiveText -> paste(entry.text)
                    is LiveImage -> pasteCurrent()
                }
            }
            // TalkBack's actions beside the visible Pin and Delete buttons.
            if (showPin) ViewCompat.addAccessibilityAction(this,
                s(if (pinned) R.string.keyboard_clipboard_unpin else R.string.keyboard_clipboard_pin)) { _, _ ->
                togglePin(entry); true
            }
            ViewCompat.addAccessibilityAction(this, s(R.string.keyboard_clipboard_delete)) { _, _ ->
                delete(entry); true
            }
        }
        when (entry) {
            is Stored -> if (entry.item.isImage) {
                face.addView(imageHolder(path = entry.item.uri!!), LinearLayout.LayoutParams(dp(96f), dp(96f)).apply { marginEnd = dp(12f) })
            }
            is LiveImage -> {
                face.addView(imageHolder(uri = Uri.parse(entry.uri)), LinearLayout.LayoutParams(dp(96f), dp(96f)).apply { marginEnd = dp(12f) })
            }
            is LiveText -> Unit
        }
        val content = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        badges(entry)?.let { content.addView(it) }
        val preview = when (entry) {
            is Stored -> if (entry.item.isImage) null else ClipboardRules.preview(entry.item.text)
            is LiveText -> ClipboardRules.preview(entry.text)
            is LiveImage -> null
        }
        if (preview != null) {
            content.addView(text(preview, 15f, 450, R.color.ink).apply {
                maxLines = 2; ellipsize = TextUtils.TruncateAt.END
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }, LinearLayout.LayoutParams(-1, -2))
        }
        face.addView(content, LinearLayout.LayoutParams(0, -2, 1f))
        if (showPin) {
            face.addView(tileAction(if (pinned) R.string.keyboard_clipboard_unpin else R.string.keyboard_clipboard_pin,
                R.drawable.ic_pin, pinned) { togglePin(entry) },
                LinearLayout.LayoutParams(dp(40f), dp(40f)).apply { marginStart = dp(2f) })
        }
        face.addView(tileAction(R.string.keyboard_clipboard_delete, R.drawable.ic_delete, false) { delete(entry) },
            LinearLayout.LayoutParams(dp(40f), dp(40f)).apply { marginStart = dp(2f) })
        tile.addView(face, LinearLayout.LayoutParams(-1, -2))
        body.addView(tile, LinearLayout.LayoutParams(-1, -2).apply {
            val side = dp(KeyboardMetrics.SIDE + KeyboardMetrics.GAP / 2)
            marginStart = side; marginEnd = side; topMargin = dp(KeyboardMetrics.GAP)
        })
    }

    /** The subtle Current and Pinned labels on a tile; image thumbnails keep them beside, never over, the picture. */
    private fun badges(entry: Entry): LinearLayout? {
        if (!entry.current && !entry.pinned) return null
        return LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            if (entry.current) addView(label(R.string.keyboard_clipboard_current))
            if (entry.pinned) {
                if (childCount > 0) addView(View(context), LinearLayout.LayoutParams(dp(8f), 1))
                addView(ImageView(context).apply {
                    setImageResource(R.drawable.ic_pin)
                    imageTintList = ColorStateList.valueOf(color(R.color.quiet))
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                }, LinearLayout.LayoutParams(dp(12f), dp(12f)).apply { marginEnd = dp(4f) })
                addView(label(R.string.keyboard_clipboard_pinned))
            }
        }
    }

    private fun label(id: Int) = text(s(id), 11f, 500, R.color.quiet).apply {
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    private fun describe(entry: Entry): String {
        val parts = ArrayList<String>()
        parts.add(when (entry) {
            is Stored -> if (entry.item.isImage) s(R.string.clipboard_image) else ClipboardRules.preview(entry.item.text)
            is LiveText -> ClipboardRules.preview(entry.text)
            is LiveImage -> s(R.string.clipboard_image)
        })
        if (entry.current) parts.add(s(R.string.keyboard_clipboard_current))
        if (entry.pinned) parts.add(s(R.string.keyboard_clipboard_pinned))
        return parts.filter { it.isNotEmpty() }.joinToString(", ")
    }

    private fun togglePin(entry: Entry) {
        clearing = false
        when (entry) {
            is Stored -> ClipboardHistory.pinItem(context, entry.item, !entry.item.pinned)
            is LiveText -> if (historyOn()) {
                ClipboardHistory.pinCurrentText(context, entry.text,
                    entry.copiedAt.takeIf { it > 0 } ?: System.currentTimeMillis())
            }
            is LiveImage -> if (historyOn()) {
                val at = entry.copiedAt.takeIf { it > 0 } ?: System.currentTimeMillis()
                ClipboardHistory.keepImage(context, Uri.parse(entry.uri), entry.mime, at) { mainHandler.post { redraw() } }
            }
        }
        redraw()
    }

    private fun delete(entry: Entry) {
        clearing = false
        when (entry) {
            is Stored -> ClipboardHistory.deleteItem(context, entry.item)
            is LiveText, is LiveImage -> clearCurrent()
        }
        redraw()
    }

    /** A small tile button with its own accessible name; selected fills its background and darkens its icon. Pressing
     * it never reaches the tile's paste click. */
    private fun tileAction(label: Int, icon: Int, selected: Boolean, click: () -> Unit) = FrameLayout(context).apply {
        isFocusable = true; isSelected = selected; contentDescription = s(label); background = iconShape(selected)
        setOnClickListener { click() }
        addView(ImageView(context).apply {
            setImageResource(icon)
            imageTintList = ColorStateList.valueOf(color(if (selected) R.color.ink else R.color.quiet))
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }, FrameLayout.LayoutParams(dp(20f), dp(20f), Gravity.CENTER))
    }

    /** An image copy's thumbnail at about 96dp: a neutral placeholder at once, then a sampled decode on a background
     * thread; the Image text stays as the fallback when it cannot be read. Cached by path and mtime (or URI) so
     * reopening the menu is instant, and a view only binds while its tag still matches the same image and it is
     * attached. */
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
        val fallback = text(s(R.string.clipboard_image), 15f, 450, R.color.ink).apply {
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
        val target = dp(96f).coerceAtLeast(1)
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

    /** A key's own look: its colour and corner, darker while pressed. */
    private fun keyShape(): StateListDrawable {
        fun shape(c: Int) = GradientDrawable().apply { cornerRadius = KeyboardMetrics.CORNER * density; setColor(color(c)) }
        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), shape(R.color.pressed))
            addState(intArrayOf(), shape(R.color.key))
        }
    }

    /** A tile button's look: pressed darkens it, a selected pin keeps the modifier colour, otherwise it sits on the
     * tile without a background. */
    private fun iconShape(selected: Boolean): StateListDrawable {
        fun shape(c: Int) = GradientDrawable().apply { cornerRadius = KeyboardMetrics.CORNER * density; setColor(color(c)) }
        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), shape(R.color.pressed))
            if (selected) addState(intArrayOf(android.R.attr.state_selected), shape(R.color.modifier))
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
