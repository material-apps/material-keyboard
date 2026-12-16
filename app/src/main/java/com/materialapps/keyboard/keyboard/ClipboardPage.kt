package com.materialapps.keyboard.keyboard

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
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

/** The Hex menu's Clipboard page (Labs › Keyboard › Clipboard history): a line saying what a tap and a hold do, with
 * Clear set apart at its end, then each kept text on a key-coloured tile, pinned first. A tap types the text and
 * closes the menu; a hold keeps the text in view and adds Pin, Delete and Cancel under it. Clear asks first and says
 * that pinned texts stay. The tiles take the system's key colour, as the emoji panel does, whatever the key colours. */
internal class ClipboardPage(private val context: Context, private val body: LinearLayout,
                             private val paste: (String) -> Unit, private val redraw: () -> Unit,
                             private val current: () -> String? = { null },
                             private val pasteImage: (String) -> Unit = {}) {
    /** The copy held for Pin and Delete (its text, or its image's file path), and whether Clear is asking. Both reset when the page opens. */
    var holding: String? = null
    var clearing = false
    private val density = context.resources.displayMetrics.density
    private fun dp(n: Float) = (density * n).roundToInt()
    private fun s(id: Int) = context.getString(id)
    private fun color(id: Int) = context.getColor(id)

    fun fill() {
        val history = ClipboardHistory.items(context)
        // The clipboard's current text leads, even with history recording off — unless history's first tile is it already.
        val currentText = current()?.takeIf { it.isNotEmpty() }
        val items = if (currentText != null && history.firstOrNull()?.text != currentText)
            listOf(CopiedText(currentText, System.currentTimeMillis())) + history else history
        if (items.isEmpty()) {
            body.addView(text(s(R.string.keyboard_clipboard_empty), 14f, 450, R.color.quiet).apply {
                gravity = Gravity.CENTER; setPadding(dp(16f), dp(28f), dp(16f), dp(28f))
            }, LinearLayout.LayoutParams(-1, -2))
            return
        }
        header(history.count { !it.pinned })
        items.forEach(::tile)
        body.addView(text(s(R.string.clipboard_limit_note), 12f, 450, R.color.quiet).apply {
            setPadding(dp(16f), dp(12f), dp(16f), 0)
        }, LinearLayout.LayoutParams(-1, -2))
        body.addView(View(context), LinearLayout.LayoutParams(-1, dp(KeyboardMetrics.GAP)))
    }

    /** The line above the tiles: how to use them, and Clear at its end; while Clear asks, its question instead. */
    private fun header(unpinned: Int) {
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
            line.addView(text(s(R.string.keyboard_clipboard_hint), 13f, 450, R.color.quiet).apply { maxLines = 2 },
                LinearLayout.LayoutParams(0, -2, 1f))
            if (unpinned > 0) line.addView(action(R.string.keyboard_clipboard_clear) { clearing = true; holding = null; redraw() })
        }
        body.addView(line, LinearLayout.LayoutParams(-1, -2))
    }

    private fun tile(item: CopiedText) {
        val key = item.uri ?: item.text
        val held = key == holding
        val tile = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = keyShape(held)
        }
        val face = LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL; setPadding(dp(12f), dp(10f), dp(12f), dp(10f)); minimumHeight = dp(44f)
            isFocusable = true; contentDescription = (if (item.isImage) s(R.string.clipboard_image) else item.text) +
                if (item.pinned) ", " + s(R.string.keyboard_clipboard_pinned) else ""
            setOnClickListener {
                holding = null; clearing = false
                if (item.isImage) pasteImage(item.uri!!) else paste(item.text)
            }
            setOnLongClickListener { holding = if (held) null else key; clearing = false; redraw(); true }
            // TalkBack's actions in place of the hold.
            ViewCompat.addAccessibilityAction(this, s(if (item.pinned) R.string.keyboard_clipboard_unpin else R.string.keyboard_clipboard_pin)) { _, _ ->
                ClipboardHistory.pinItem(context, item, !item.pinned); redraw(); true
            }
            ViewCompat.addAccessibilityAction(this, s(R.string.keyboard_clipboard_delete)) { _, _ ->
                ClipboardHistory.deleteItem(context, item); redraw(); true
            }
        }
        if (item.isImage) {
            imageTile(face, item.uri!!)
        } else {
            face.addView(text(ClipboardRules.preview(item.text), 15f, 450, R.color.ink).apply {
                maxLines = if (held) 2 else 3; ellipsize = TextUtils.TruncateAt.END
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }, LinearLayout.LayoutParams(0, -2, 1f))
        }
        if (item.pinned) {
            // Pin badge: the lock glyph beside the Pinned word, clear at a glance without shouting.
            face.addView(ImageView(context).apply {
                setImageResource(R.drawable.ic_lock)
                imageTintList = android.content.res.ColorStateList.valueOf(color(R.color.quiet))
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }, LinearLayout.LayoutParams(dp(16f), dp(16f)).apply { marginEnd = dp(6f) })
            face.addView(text(s(R.string.keyboard_clipboard_pinned), 12f, 500, R.color.quiet).apply {
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            })
        }
        tile.addView(face, LinearLayout.LayoutParams(-1, -2))
        if (held) {
            // The copy stays in view above what is done to it.
            val actions = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
            fun add(label: Int, act: () -> Unit) = actions.addView(action(label) { act(); holding = null; redraw() },
                LinearLayout.LayoutParams(0, dp(44f), 1f))
            add(if (item.pinned) R.string.keyboard_clipboard_unpin else R.string.keyboard_clipboard_pin) {
                ClipboardHistory.pinItem(context, item, !item.pinned)
            }
            add(R.string.keyboard_clipboard_delete) { ClipboardHistory.deleteItem(context, item) }
            add(R.string.keyboard_clipboard_cancel) { }
            tile.addView(View(context).apply { setBackgroundColor(color(R.color.rule)) },
                LinearLayout.LayoutParams(-1, maxOf(1, dp(0.5f))).apply { marginStart = dp(12f); marginEnd = dp(12f) })
            tile.addView(actions, LinearLayout.LayoutParams(-1, -2))
            // A tile held near the bottom scrolls up so Pin, Delete and Cancel are in view.
            tile.post { tile.requestRectangleOnScreen(Rect(0, 0, tile.width, tile.height)) }
        }
        body.addView(tile, LinearLayout.LayoutParams(-1, -2).apply {
            val side = dp(KeyboardMetrics.SIDE + KeyboardMetrics.GAP / 2)
            marginStart = side; marginEnd = side; topMargin = dp(KeyboardMetrics.GAP)
        })
    }

    /** An image copy's thumbnail at about 96dp: a neutral placeholder at once, then a sampled decode on a background
     * thread; the Image text stays as the fallback when it cannot be read. Cached by path and mtime so reopening the
     * menu is instant, and a view only binds while its tag still matches the same item and it is attached. */
    private fun imageTile(face: LinearLayout, path: String) {
        val key = cacheKey(path)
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
        face.addView(holder, LinearLayout.LayoutParams(dp(96f), dp(96f)).apply { marginEnd = dp(12f) })
        val cached = thumbCache.get(key)
        if (cached != null) {
            image.setImageBitmap(cached)
            image.background = null
            return
        }
        val target = dp(96f).coerceAtLeast(1)
        val holderRef = WeakReference(holder)
        thumbExecutor.execute {
            val bitmap = decodeThumbnail(path, target)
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

        fun cacheKey(path: String): String = path + ":" + File(path).lastModified()

        /** Bounds first, then a sampled decode; null when the image cannot be read. */
        fun decodeThumbnail(path: String, target: Int): Bitmap? = try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) null else {
                var sample = 1
                while (bounds.outWidth / (sample * 2) >= target || bounds.outHeight / (sample * 2) >= target) sample *= 2
                BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
            }
        } catch (_: Exception) {
            null
        }
    }

    /** A key's own look: its colour and corner, darker while pressed; a held tile keeps the pressed colour. */
    private fun keyShape(held: Boolean): StateListDrawable {
        fun shape(c: Int) = GradientDrawable().apply { cornerRadius = KeyboardMetrics.CORNER * density; setColor(color(c)) }
        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), shape(R.color.pressed))
            addState(intArrayOf(), shape(if (held) R.color.modifier else R.color.key))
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
