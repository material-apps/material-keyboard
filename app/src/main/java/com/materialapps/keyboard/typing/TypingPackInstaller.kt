package com.materialapps.keyboard.typing

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.mutableStateMapOf
import com.materialapps.keyboard.keyboard.HexKeyboard
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.CancellationException
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.ZipFile

/** Process-wide installation state for one language pack. */
internal sealed interface PackInstallState {
    data object NotInstalled : PackInstallState
    data class Downloading(val bytes: Long, val total: Long) : PackInstallState
    data object Installed : PackInstallState
    data class Error(val message: String) : PackInstallState
}

/** A flat pack member the installer accepts: no directories, parents or backslashes, and only this
 * code's HXTM model and optional sidecars. */
internal fun packEntryAllowed(code: String, name: String): Boolean =
    '/' !in name && '\\' !in name && ".." !in name &&
        name in setOf("$code.hextm", "$code.valid", "$code.capitals", "$code.spellings")

/**
 * Downloads, verifies, unpacks and deletes language packs. One worker thread serialises installs; state
 * lives for the whole process and is published as Compose snapshot state on the main thread.
 */
internal object TypingPackInstaller {
    private const val MAX_PACK_BYTES = 64L * 1024 * 1024
    private const val MAX_ENTRY_BYTES = 32L * 1024 * 1024
    private const val MAX_TOTAL_BYTES = 64L * 1024 * 1024
    private const val MAX_REDIRECTS = 5
    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 30_000
    private const val PROGRESS_STEP = 256L * 1024
    private const val BUFFER = 64 * 1024
    private const val ENGINE = "hxtm-v3"

    private val main = Handler(Looper.getMainLooper())
    private val states = mutableStateMapOf<String, PackInstallState>()
    private val listeners = CopyOnWriteArrayList<(String, PackInstallState) -> Unit>()
    private val executor: ExecutorService = Executors.newSingleThreadExecutor { r ->
        Thread(r, "Hex language packs").apply { isDaemon = true }
    }
    private val jobs = HashMap<String, Job>()

    private class Job(val context: Context, val pack: PackInfo, val part: File, val zip: File, val tmp: File) {
        val cancelled = AtomicBoolean(false)
        @Volatile var started = false
        @Volatile var connection: HttpURLConnection? = null
        @Volatile var future: Future<*>? = null
    }

    fun addListener(listener: (String, PackInstallState) -> Unit) { listeners.add(listener) }
    fun removeListener(listener: (String, PackInstallState) -> Unit) { listeners.remove(listener) }

    /** The pack's state; reading this in Compose observes progress, completion, errors and deletion. */
    fun state(context: Context, code: String): PackInstallState {
        states[code]?.let { return it }
        return if (TypingPacks.isInstalled(context, code)) PackInstallState.Installed else PackInstallState.NotInstalled
    }

    /** Starts a user-initiated install. Already-installed packs, unlisted packs and duplicate jobs are rejected. */
    fun install(context: Context, pack: PackInfo): Boolean {
        val app = context.applicationContext
        if (TypingPacks.info(app, pack.code) != pack) {
            update(pack.code, PackInstallState.Error("Unknown pack"))
            return false
        }
        if (TypingPacks.isInstalled(app, pack.code)) {
            update(pack.code, PackInstallState.Installed)
            return false
        }
        if (pack.sizeBytes !in 1..MAX_PACK_BYTES || !pack.url.startsWith("https://") || pack.engine != ENGINE) {
            update(pack.code, PackInstallState.Error("Invalid pack"))
            return false
        }
        val job = Job(app, pack,
            File(File(app.cacheDir, "typing-packs"), "${pack.code}.zip.part"),
            File(File(app.cacheDir, "typing-packs"), "${pack.code}.zip"),
            File(File(app.filesDir, "typing-packs"), ".tmp-${pack.code}"))
        synchronized(jobs) {
            if (jobs.containsKey(pack.code)) return false
            jobs[pack.code] = job
        }
        update(pack.code, PackInstallState.Downloading(0, pack.sizeBytes))
        job.future = executor.submit { run(job) }
        return true
    }

    /** Cancels an in-flight download/install and removes its partial files. */
    fun cancel(code: String) {
        val job = synchronized(jobs) {
            val active = jobs[code] ?: return
            active.cancelled.set(true)
            if (!active.started) jobs.remove(code)
            active
        }
        job.connection?.disconnect()
        job.future?.cancel(true)
        job.part.delete()
        job.zip.delete()
        job.tmp.deleteRecursively()
        val installed = TypingPacks.isInstalled(job.context, code)
        update(code, if (installed) PackInstallState.Installed else PackInstallState.NotInstalled)
    }

    /** Deletes an installed pack, clearing a pinned layout or enabled entry naming it, evicting its
     * cached model and refreshing a live keyboard. */
    fun delete(context: Context, code: String) {
        val app = context.applicationContext
        if (TypingPacks.info(app, code) == null) return
        cancel(code)
        TypingPacks.deleteDir(app, code)
        cleanupPaths(app, code)
        TypingModel.evictInstalled(TypingPacks.installedDir(app, code))
        TypingPreferences(app).pruneLayout(code)
        HexKeyboard.languagePacksChanged(code)
        update(code, PackInstallState.NotInstalled)
    }

    private fun cleanupPaths(context: Context, code: String) {
        val cache = File(context.cacheDir, "typing-packs")
        File(cache, "$code.zip.part").delete()
        File(cache, "$code.zip").delete()
        File(File(context.filesDir, "typing-packs"), ".tmp-$code").deleteRecursively()
    }

    private fun publish(code: String, state: PackInstallState) {
        states[code] = state
        for (listener in listeners) {
            try { listener(code, state) } catch (_: RuntimeException) {}
        }
    }

    private fun update(code: String, state: PackInstallState) {
        val apply = Runnable { publish(code, state) }
        if (Looper.myLooper() == Looper.getMainLooper()) apply.run() else main.post(apply)
    }

    /** Worker-thread state updates: stale progress and errors from a cancelled/removed job are dropped. */
    private fun updateJob(job: Job, state: PackInstallState) {
        val code = job.pack.code
        val apply = Runnable {
            val stale = when (state) {
                is PackInstallState.Downloading ->
                    job.cancelled.get() || synchronized(jobs) { jobs[code] !== job }
                is PackInstallState.Error -> job.cancelled.get()
                else -> false
            }
            if (!stale) publish(code, state)
        }
        if (Looper.myLooper() == Looper.getMainLooper()) apply.run() else main.post(apply)
    }

    private fun checkCancelled(job: Job) {
        if (job.cancelled.get()) throw CancellationException("Cancelled")
    }

    private fun open(job: Job, start: URL): HttpURLConnection {
        var url = start
        var redirects = 0
        while (true) {
            checkCancelled(job)
            val conn = url.openConnection() as HttpURLConnection
            conn.requestMethod = "GET"
            conn.connectTimeout = CONNECT_TIMEOUT_MS
            conn.readTimeout = READ_TIMEOUT_MS
            conn.instanceFollowRedirects = false
            conn.useCaches = false
            conn.setRequestProperty("Accept-Encoding", "identity")
            conn.setRequestProperty("User-Agent", "MaterialKeyboard")
            job.connection = conn
            checkCancelled(job)
            val status = conn.responseCode
            if (status in 300..399 && status != 304) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (job.connection === conn) job.connection = null
                if (location.isNullOrBlank() || redirects >= MAX_REDIRECTS) throw IOException("Bad redirect")
                val next = URL(url, location)
                if (next.protocol != "https") throw IOException("Insecure redirect")
                url = next
                redirects++
                continue
            }
            if (status != HttpURLConnection.HTTP_OK) {
                conn.disconnect()
                if (job.connection === conn) job.connection = null
                throw IOException("HTTP $status")
            }
            return conn
        }
    }

    private fun run(job: Job) {
        val code = job.pack.code
        synchronized(jobs) {
            if (job.cancelled.get() || jobs[code] !== job) {
                if (jobs[code] === job) jobs.remove(code)
                cleanupPaths(job.context, code)
                return
            }
            job.started = true
        }
        var conn: HttpURLConnection? = null
        try {
            checkCancelled(job)
            cleanupPaths(job.context, code)
            val cacheDir = job.part.parentFile ?: throw IOException("No cache directory")
            if (!cacheDir.isDirectory && !cacheDir.mkdirs()) throw IOException("No cache directory")
            conn = open(job, URL(job.pack.url))
            val declared = conn.contentLengthLong
            if (declared > 0 && declared != job.pack.sizeBytes) throw IOException("Size mismatch")
            val total = if (declared > 0) declared else -1L
            val digest = MessageDigest.getInstance("SHA-256")
            var read = 0L
            var reported = 0L
            FileOutputStream(job.part).use { out ->
                conn.inputStream.use { input ->
                    val buffer = ByteArray(BUFFER)
                    while (true) {
                        checkCancelled(job)
                        val n = input.read(buffer)
                        if (n < 0) break
                        if (n == 0) continue
                        read += n
                        if (read > job.pack.sizeBytes || read > MAX_PACK_BYTES) throw IOException("Size mismatch")
                        out.write(buffer, 0, n)
                        digest.update(buffer, 0, n)
                        if (read - reported >= PROGRESS_STEP) {
                            reported = read
                            updateJob(job, PackInstallState.Downloading(read, total))
                        }
                    }
                }
            }
            checkCancelled(job)
            if (read != job.pack.sizeBytes) throw IOException("Size mismatch")
            val actual = digest.digest().joinToString("") { "%02x".format(it) }
            if (!actual.equals(job.pack.sha256, ignoreCase = true)) throw IOException("Checksum mismatch")
            updateJob(job, PackInstallState.Downloading(read, total))
            extract(job)
            checkCancelled(job)
            TypingModel.evictInstalled(TypingPacks.installedDir(job.context, code))
            HexKeyboard.languagePacksChanged(code)
            updateJob(job, PackInstallState.Installed)
        } catch (_: CancellationException) {
            // cancel() already reported the state
        } catch (t: Throwable) {
            if (!job.cancelled.get()) updateJob(job, PackInstallState.Error(t.message ?: "Download failed"))
        } finally {
            conn?.disconnect()
            job.connection = null
            cleanupPaths(job.context, code)
            synchronized(jobs) { if (jobs[code] === job) jobs.remove(code) }
        }
    }

    private fun extract(job: Job) {
        val code = job.pack.code
        ZipFile(job.part).use { zip ->
            val entries = ArrayList<Pair<String, Long>>()
            val seen = HashSet<String>()
            var total = 0L
            val iterator = zip.entries()
            while (iterator.hasMoreElements()) {
                val entry = iterator.nextElement()
                val name = entry.name
                if (entry.isDirectory || !packEntryAllowed(code, name))
                    throw IOException("Unsafe ZIP entry")
                if (!seen.add(name)) throw IOException("Duplicate ZIP entry")
                val size = entry.size
                if (size < 0 || size > MAX_ENTRY_BYTES) throw IOException("ZIP entry too large")
                total += size
                if (total > MAX_TOTAL_BYTES) throw IOException("ZIP too large")
                entries.add(name to size)
            }
            if ("$code.hextm" !in seen) throw IOException("Missing pack files")
            checkCancelled(job)
            if (job.tmp.exists() && !job.tmp.deleteRecursively()) throw IOException("Cannot clear temp")
            if (!job.tmp.mkdirs()) throw IOException("Cannot create temp")
            try {
                for ((name, size) in entries) {
                    checkCancelled(job)
                    val entry = zip.getEntry(name) ?: throw IOException("Missing ZIP entry")
                    var copied = 0L
                    zip.getInputStream(entry).use { input ->
                        FileOutputStream(File(job.tmp, name)).use { out ->
                            val buffer = ByteArray(BUFFER)
                            while (true) {
                                checkCancelled(job)
                                val n = input.read(buffer)
                                if (n < 0) break
                                if (n == 0) continue
                                copied += n
                                if (copied > size || copied > MAX_ENTRY_BYTES) throw IOException("ZIP entry too large")
                                out.write(buffer, 0, n)
                            }
                        }
                    }
                    if (copied != size) throw IOException("ZIP entry size mismatch")
                }
            } catch (t: Throwable) {
                job.tmp.deleteRecursively()
                throw t
            }
            val target = TypingPacks.installedDir(job.context, code)
            synchronized(job) {
                checkCancelled(job)
                if (target.exists() && !target.deleteRecursively()) throw IOException("Cannot replace pack")
                if (!job.tmp.renameTo(target)) throw IOException("Cannot install pack")
            }
        }
    }
}
