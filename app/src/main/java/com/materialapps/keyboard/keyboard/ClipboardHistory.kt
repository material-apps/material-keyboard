package com.materialapps.keyboard.keyboard

import android.content.ClipData
import android.content.ClipDescription
import android.content.Context
import android.net.Uri
import android.os.PersistableBundle
import android.util.AtomicFile
import androidx.core.content.FileProvider
import java.io.File
import java.util.UUID
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import org.json.JSONArray
import org.json.JSONObject

/** A copy Labs › Keyboard › Clipboard history keeps: what was copied, when Android says it was, and whether it is pinned.
 * An image copy has empty text and its file path in [uri] (with its mime type); a text copy has neither. */
internal data class CopiedText(val text: String, val copiedAt: Long, val pinned: Boolean = false,
                              val uri: String? = null, val mime: String? = null) {
    val isImage get() = uri != null
}

/** The clipboard's current clip as the Clipboard page shows it: plain text, or an image's URI (as a string, like a
 * stored [CopiedText] image) with its mime type; [copiedAt] is Android's timestamp, 0 when it gave none. */
internal data class CurrentClip(val text: String? = null, val imageUri: String? = null, val mime: String? = null,
                                val copiedAt: Long = 0L) {
    val isImage get() = imageUri != null
}

/** Clipboard history's rules, without Android: what is kept, in which order and for how long. */
internal object ClipboardRules {
    /** Unpinned texts kept, newest first; pinned ones have their own limit. */
    const val RECENT = 20
    const val PINNED = 20
    /** The default lifetime of an unpinned copy: a day after it was copied (Labs › Keyboard › Clipboard history ›
     * Keep for changes it, down to an hour, up to a week, or never). */
    const val DEFAULT_LIFETIME_MS = 24 * 60 * 60 * 1000L
    const val MAX_LENGTH = 10_000
    /** The largest image kept, in bytes: bigger copies are never recorded. */
    const val MAX_IMAGE_BYTES = 8 * 1024 * 1024
    /** ClipDescription.EXTRA_IS_SENSITIVE from Android 13; password managers set the same key below it. */
    const val SENSITIVE = "android.content.extra.IS_SENSITIVE"
    /** On Hex's own copies (Home's Copy, the Quick Settings tile, Diagnostics), so a dictation never joins the history. */
    const val OWN = "com.materialapps.keyboard.extra.OWN_COPY"

    /** Whether a text copy is kept: never one marked sensitive or Hex's own, none copied while a password field
     * or a field that asks not to be learned from is open, and nothing blank or very long. */
    fun keeps(text: String?, isText: Boolean, sensitive: Boolean, own: Boolean, secureField: Boolean, noLearning: Boolean) =
        isText && !sensitive && !own && !secureField && !noLearning &&
            text != null && text.isNotBlank() && text.length <= MAX_LENGTH

    /** Whether an image copy is kept: the same gates as text (sensitive, Hex's own, a password or no-learning field);
     * its size is checked as the stream is copied. */
    fun keepsImage(sensitive: Boolean, own: Boolean, secureField: Boolean, noLearning: Boolean) =
        !sensitive && !own && !secureField && !noLearning

    /** Whether a copy at [at] is new enough to keep: newer than [seen], or any copy while nothing is kept yet — history
     * turned on or emptied can see a copy in the same millisecond as [seen], or one dated just before it. */
    fun fresh(at: Long, seen: Long, empty: Boolean) = at > seen || empty

    /** The Clipboard page's current clip: plain text only from the item's own text (never a content address coerced
     * to text), else an image when the description marks an image MIME type and the item carries a URI; null when sensitive or
     * when the clip is neither usable text nor an image. */
    fun currentClip(text: String?, uri: String?, textMime: Boolean, imageMime: Boolean, mime: String?, copiedAt: Long,
                    sensitive: Boolean): CurrentClip? {
        if (sensitive) return null
        val isText = textMime || text != null
        if (isText && !text.isNullOrEmpty()) return CurrentClip(text = text, copiedAt = copiedAt)
        if (imageMime && uri != null) return CurrentClip(imageUri = uri, mime = mime, copiedAt = copiedAt)
        return null
    }

    /** A clip's description marks it sensitive: the Android 13 constant and the literal key password managers set below
     * it are the same key. [extra] reads one boolean of the description's extras. */
    fun sensitive(extra: (String) -> Boolean) = extra(SENSITIVE)
    /** A clip is one of Hex's own copies ([hexClip]). */
    fun own(extra: (String) -> Boolean) = extra(OWN)

    /** [text] copied at [at]: a text kept already moves to the top and keeps its pin. */
    fun add(items: List<CopiedText>, text: String, at: Long): List<CopiedText> {
        val pinned = items.any { it.text == text && it.uri == null && it.pinned }
        return ordered(listOf(CopiedText(text, at, pinned)) + items.filter { it.text != text || it.uri != null })
    }

    /** An image at [uri] copied at [at]: the same image kept already moves to the top and keeps its pin; [pinned]
     * pins it as it is added (the current image pinned from the Clipboard page). */
    fun addImage(items: List<CopiedText>, uri: String, mime: String?, at: Long, pinned: Boolean = false): List<CopiedText> {
        val keepPinned = pinned || items.any { it.uri == uri && it.pinned }
        return ordered(listOf(CopiedText("", at, keepPinned, uri, mime)) + items.filter { it.uri != uri })
    }

    /** Whether two kept copies are the same one: images by their file, texts by their text. */
    private fun same(a: CopiedText, b: CopiedText) = if (b.uri != null) a.uri == b.uri else a.uri == null && a.text == b.text

    /** What is still kept at [now] with a lifetime of [lifetimeMs] (null: never expires): pinned first, then the
     * newest. An unpinned copy older than the lifetime goes, and so does one dated after [now] by a clock set back,
     * rather than staying for longer than the lifetime. */
    fun current(items: List<CopiedText>, now: Long, lifetimeMs: Long? = DEFAULT_LIFETIME_MS): List<CopiedText> =
        ordered(items.filter { it.pinned || lifetimeMs == null || now - it.copiedAt in 0 until lifetimeMs })

    /** When the next unpinned copy kept at [now] expires under [lifetimeMs], or null when none will (nothing kept,
     * every copy pinned, or a lifetime of null for never): the keyboard sets its timer for that moment, and none at
     * all when this is null. */
    fun nextExpiry(items: List<CopiedText>, now: Long, lifetimeMs: Long? = DEFAULT_LIFETIME_MS): Long? {
        if (lifetimeMs == null) return null
        return current(items, now, lifetimeMs).filter { !it.pinned }.minOfOrNull { it.copiedAt + lifetimeMs }
    }

    private fun ordered(items: List<CopiedText>): List<CopiedText> {
        val (pinned, recent) = items.partition { it.pinned }
        return pinned.sortedByDescending { it.copiedAt }.take(PINNED) + recent.sortedByDescending { it.copiedAt }.take(RECENT)
    }

    /** Pins or unpins the kept text [text]: pinning keeps its copy time; unpinning refreshes [copiedAt] to [now]
     * so an old pinned text stays kept and moves to the top of the recent (unpinned) list instead of expiring. */
    fun pin(items: List<CopiedText>, text: String, on: Boolean, now: Long = System.currentTimeMillis()) =
        ordered(items.map {
            if (it.text == text && it.uri == null) {
                if (on) it.copy(pinned = true) else it.copy(pinned = false, copiedAt = now)
            } else it
        })
    fun delete(items: List<CopiedText>, text: String) = items.filter { !(it.text == text && it.uri == null) }
    /** Pins or unpins the kept [item] (text or image): pinning keeps its copy time; unpinning sets its copy time
     * to [now] so it stays kept and sorts to the top of the recent list. */
    fun pinItem(items: List<CopiedText>, item: CopiedText, on: Boolean, now: Long = System.currentTimeMillis()) =
        ordered(items.map {
            if (same(it, item)) {
                if (on) it.copy(pinned = true) else it.copy(pinned = false, copiedAt = now)
            } else it
        })
    fun deleteItem(items: List<CopiedText>, item: CopiedText) = items.filter { !same(it, item) }
    /** Clear: every unpinned text goes, pinned ones stay. */
    fun clear(items: List<CopiedText>) = items.filter { it.pinned }

    /** How a kept text reads in the panel: its own lines, each trimmed, without the blank ones. */
    fun preview(text: String) = text.lines().map(String::trim).filter(String::isNotEmpty).joinToString("\n")
}

/** Whether Hex listens for copies at all: only while the lab is on. Off, the listener is never added and the
 * clipboard is never read, as before the lab existed; turning it off removes the listener and deletes every text. */
internal class ClipboardKeeper(private val enabled: () -> Boolean, private val listen: (Boolean) -> Unit,
                               private val read: () -> Unit, private val forget: () -> Unit) {
    var listening = false
        private set
    /** The lab's setting, as Hex starts or as it changes. */
    fun sync() {
        val on = enabled()
        if (on == listening) return
        listening = on
        listen(on)
        if (!on) forget()
    }
    /** Android announced a copy, or the keyboard opened on one it may have missed. */
    fun copied() { if (listening && enabled()) read() }
    /** The keyboard is going away: the listener goes, what was kept stays. */
    fun stop() { if (listening) { listening = false; listen(false) } }
}

/** A copy Hex makes itself (a dictation, a diagnostics report), marked so Clipboard history never keeps it. */
internal fun hexClip(label: CharSequence, text: CharSequence): ClipData = ClipData.newPlainText(label, text).apply {
    description.extras = PersistableBundle().apply { putBoolean(ClipboardRules.OWN, true) }
}

/** Coalesces clipboard-history snapshots and full-wipe deletes onto one background thread so
 * `AtomicFile.finishWrite` (`fsync`) never blocks the IME main thread, and `deleteAll` always
 * orders after or supersedes any queued write. */
internal class ClipboardPersistence<T>(
    private val executor: Executor,
    private val write: (File, T) -> Unit,
    private val remove: (File) -> Unit = { AtomicFile(it).delete() },
) {
    private sealed interface Action<out T> {
        val file: File
        data class Write<T>(override val file: File, val snapshot: T) : Action<T>
        data class Delete(override val file: File) : Action<Nothing>
    }

    private val lock = Any()
    private var pending: Action<T>? = null
    private var running = false

    fun save(file: File, snapshot: T) = enqueue(Action.Write(file, snapshot))
    fun delete(file: File) = enqueue(Action.Delete(file))
    /** Runs [task] on the same single thread, after any queued write/delete. */
    fun execute(task: () -> Unit) = executor.execute(task)

    private fun enqueue(action: Action<T>) {
        val start: Boolean
        synchronized(lock) {
            pending = action
            start = !running
            if (start) running = true
        }
        if (start) executor.execute(::drain)
    }

    private fun drain() {
        try {
            while (true) {
                val next = synchronized(lock) {
                    val a = pending ?: run { running = false; return }
                    pending = null
                    a
                }
                runCatching {
                    when (next) {
                        is Action.Write -> write(next.file, next.snapshot)
                        is Action.Delete -> remove(next.file)
                    }
                }
            }
        } catch (t: Throwable) {
            synchronized(lock) { running = false }
            throw t
        }
    }
}

/** The kept texts on this phone: one small file in noBackupFilesDir, which no backup and no transfer to a new phone
 * copies, read once per process and written asynchronously on each change. Nothing leaves the phone. */
internal object ClipboardHistory {
    private const val FILE = "clipboard-history.json"
    private data class Snapshot(val seen: Long, val items: List<CopiedText>)

    private var loaded: List<CopiedText>? = null
    /** The newest copy already looked at: reopening the keyboard never brings back a deleted text, and turning the lab
     * on keeps only what is copied after. */
    private var seen = 0L
    /** History was just turned on: the first copy is kept even if it shares [seen]'s millisecond (or predates it). */
    private var firstAfterEnable = false

    private val persistence = ClipboardPersistence<Snapshot>(
        executor = Executors.newSingleThreadExecutor { Thread(it, "Hex clipboard history").apply { isDaemon = true } },
        write = ::writeSnapshot,
    )

    /** Told after each change, so the keyboard sets its timer for the next expiry again. */
    @Volatile var changed: (() -> Unit)? = null
    /** How long an unpinned copy stays before it goes, in milliseconds; null keeps them forever. Pinned copies always
     * stay. Set from Labs › Keyboard › Clipboard history › Keep for as the keyboard starts and when it changes. */
    @Volatile var lifetimeMs: Long? = ClipboardRules.DEFAULT_LIFETIME_MS

    private fun targetFile(context: Context) = File(context.applicationContext.noBackupFilesDir, FILE)
    private fun file(context: Context) = AtomicFile(targetFile(context))

    /** Expired texts leave the file now, not when someone next looks; returns when the next one expires, if any. */
    @Synchronized fun purge(context: Context, now: Long = System.currentTimeMillis()): Long? =
        ClipboardRules.nextExpiry(items(context, now), now, lifetimeMs)

    @Synchronized fun items(context: Context, now: Long = System.currentTimeMillis()): List<CopiedText> {
        val all = loaded ?: read(context)
        val current = ClipboardRules.current(all, now, lifetimeMs)
        val changed = loaded == null && current != all || loaded != null && current != loaded
        loaded = current
        if (changed) write(context)
        return current
    }

    /** The lab turned on: only copies made from now on are kept; the first one after this is never dropped by the
     * timestamp check. */
    @Synchronized fun begin(context: Context) {
        items(context)
        seen = maxOf(seen, System.currentTimeMillis())
        firstAfterEnable = true
        write(context)
        changed?.invoke()
    }

    /** The primary clip changed, or the keyboard opened on one it may have missed. The clip itself is asked for only
     * once its description allows keeping it. */
    @Synchronized fun copied(context: Context, description: ClipDescription?, clip: () -> ClipData?,
                             secureField: Boolean, noLearning: Boolean) {
        description ?: return
        val at = description.timestamp.takeIf { it > 0 } ?: System.currentTimeMillis()
        val items = items(context)
        if (!ClipboardRules.fresh(at, seen, items.isEmpty() || firstAfterEnable)) return
        seen = maxOf(seen, at)
        firstAfterEnable = false
        val extras = description.extras
        val isText = description.hasMimeType("text/*")
        val isImage = description.hasMimeType("image/*")
        val sensitive = ClipboardRules.sensitive { extras?.getBoolean(it) == true }
        val own = ClipboardRules.own { extras?.getBoolean(it) == true }
        if (isImage && !isText) {
            if (!ClipboardRules.keepsImage(sensitive, own, secureField, noLearning)) { write(context); return }
            val clipData = clip()
            val uri = if (clipData != null && clipData.itemCount > 0) clipData.getItemAt(0).uri else null
            if (uri == null) { write(context); return }
            // The stream copy runs on the persistence thread, never the main thread; the entry lands when it is stored.
            val mime = description.getMimeType(0)
            persistence.execute { copyImage(context.applicationContext, uri, mime, at) }
            return
        }
        if (!ClipboardRules.keeps("-", isText, sensitive, own, secureField, noLearning)) { write(context); return }
        // The first item's own text only: coerceToText would open a content: address.
        val text = clip()?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()
        if (!ClipboardRules.keeps(text, isText, sensitive, own, secureField, noLearning)) { write(context); return }
        update(context, ClipboardRules.add(items, text!!, at))
    }

    /** Labs › Keyboard › Offer what I just copied: the newest copy already tapped, dismissed or typed past, in memory
     * only (a copy is offered for 2 minutes, so a restarted process at most offers it once more). */
    private var offered = 0L
    /** The copy the strip may offer now ([JustCopied.fresh]). */
    @Synchronized fun fresh(context: Context, now: Long = System.currentTimeMillis()): CopiedText? =
        JustCopied.fresh(items(context, now), now, offered)?.takeIf { it.uri == null }
    /** The copy made at [copiedAt] was tapped, dismissed or typed past: it is never offered again. */
    @Synchronized fun offered(copiedAt: Long) { offered = maxOf(offered, copiedAt) }

    @Synchronized fun pin(context: Context, text: String, on: Boolean) =
        update(context, ClipboardRules.pin(items(context), text, on, System.currentTimeMillis()))
    @Synchronized fun delete(context: Context, text: String) = update(context, ClipboardRules.delete(items(context), text))
    @Synchronized fun pinItem(context: Context, item: CopiedText, on: Boolean) =
        update(context, ClipboardRules.pinItem(items(context), item, on, System.currentTimeMillis()))
    @Synchronized fun deleteItem(context: Context, item: CopiedText) =
        update(context, ClipboardRules.deleteItem(items(context), item))

    /** The Clipboard page's pin on the current text clip (not yet in history): adds it pinned at [at]. */
    @Synchronized fun pinCurrentText(context: Context, text: String, at: Long = System.currentTimeMillis()) {
        if (!ClipboardRules.keeps(text, isText = true, sensitive = false, own = false, secureField = false, noLearning = false)) return
        val added = ClipboardRules.add(items(context), text, at)
        update(context, ClipboardRules.pinItem(added, CopiedText(text, at), true))
    }
    /** The Clipboard page's pin on the current image clip (not yet in history): stores it like a copy, pinned; [done]
     * runs on the persistence thread once it lands (or fails). */
    fun keepImage(context: Context, uri: Uri, mime: String?, at: Long = System.currentTimeMillis(), done: (() -> Unit)? = null) {
        val appContext = context.applicationContext
        persistence.execute {
            copyImage(appContext, uri, mime, at, pinned = true)
            done?.invoke()
        }
    }

    /** The content URI another app may read [path] (a stored clipboard image) through. */
    fun contentUri(context: Context, path: String): Uri =
        FileProvider.getUriForFile(context, context.packageName + ".clipboard", File(path))

    /** Stores an image copy under files/clipboard-images (size-capped), then keeps its entry. Runs on the
     * persistence thread; anything unusable (no stream, empty, over the cap) is simply not recorded. */
    private fun copyImage(context: Context, uri: Uri, mime: String?, at: Long, pinned: Boolean = false) {
        val appContext = context.applicationContext
        val dir = File(appContext.filesDir, "clipboard-images").apply { mkdirs() }
        val ext = mime?.substringAfter('/', "")?.replace(Regex("[^A-Za-z0-9]"), "")?.takeIf { it.isNotEmpty() && it.length <= 8 } ?: "img"
        val file = File(dir, "${UUID.randomUUID()}.$ext")
        var copied = false
        runCatching {
            appContext.contentResolver.openInputStream(uri)?.use { input ->
                var bytes = 0L
                file.outputStream().use { out ->
                    val buffer = ByteArray(8192)
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        bytes += n
                        if (bytes > ClipboardRules.MAX_IMAGE_BYTES) return@use
                        out.write(buffer, 0, n)
                    }
                    copied = bytes > 0
                }
            }
        }
        if (!copied) { runCatching { file.delete() }; return }
        synchronized(this) { update(appContext, ClipboardRules.addImage(items(appContext), file.absolutePath, mime, at, pinned)) }
    }
    @Synchronized fun clearUnpinned(context: Context) = update(context, ClipboardRules.clear(items(context)))
    /** The lab turned off: every text goes, from memory and from the phone. */
    @Synchronized fun deleteAll(context: Context) {
        loaded = emptyList(); seen = 0L; offered = 0L; firstAfterEnable = false
        persistence.delete(targetFile(context))
        persistence.execute {
            runCatching { File(context.applicationContext.filesDir, "clipboard-images").deleteRecursively() }
        }
        changed?.invoke()
    }

    private fun update(context: Context, items: List<CopiedText>) {
        val before = loaded.orEmpty()
        loaded = ClipboardRules.current(items, System.currentTimeMillis(), lifetimeMs)
        val kept = loaded.orEmpty()
        val removed = before.mapNotNull { it.uri }.filter { uri -> kept.none { it.uri == uri } }
        if (removed.isNotEmpty()) persistence.execute { removed.forEach { runCatching { File(it).delete() } } }
        write(context)
        changed?.invoke()
    }

    private fun read(context: Context): List<CopiedText> = runCatching {
        val json = JSONObject(String(file(context).readFully()))
        seen = json.optLong("seen")
        val list = json.getJSONArray("items")
        List(list.length()) { i -> list.getJSONObject(i).let { val o = it; CopiedText(o.getString("text"), o.getLong("at"), o.optBoolean("pinned"), o.optString("uri").takeIf { e -> e.isNotEmpty() }, o.optString("mime").takeIf { e -> e.isNotEmpty() }) } }
    }.getOrDefault(emptyList())

    private fun write(context: Context) {
        persistence.save(targetFile(context), Snapshot(seen, loaded.orEmpty().toList()))
    }

    private fun writeSnapshot(target: File, snapshot: Snapshot) {
        val json = JSONObject().put("seen", snapshot.seen).put("items", JSONArray().apply {
            snapshot.items.forEach {
                val o = JSONObject().put("text", it.text).put("at", it.copiedAt).put("pinned", it.pinned)
                if (it.uri != null) o.put("uri", it.uri)
                if (it.mime != null) o.put("mime", it.mime)
                put(o)
            }
        })
        val bytes = json.toString().toByteArray()
        val f = AtomicFile(target)
        runCatching {
            val out = f.startWrite()
            try {
                out.write(bytes)
                f.finishWrite(out)
            } catch (t: Throwable) {
                f.failWrite(out)
                throw t
            }
        }
    }
}
