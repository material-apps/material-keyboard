package com.materialapps.keyboard.typing

import android.content.Context
import android.content.res.AssetManager
import org.json.JSONArray
import java.io.File

/** One downloadable language pack listed in the bundled `typing-packs.json`. */
internal data class PackInfo(
    val code: String,
    val name: String,
    val asset: String,
    val sizeBytes: Long,
    val sha256: String,
    val url: String,
    val engine: String = "hxtm-v3",
)

/**
 * Language-pack index and install state. English's typing files stay bundled; the other
 * languages are optional packs whose files live in `filesDir/typing-packs/<code>/`.
 */
internal object TypingPacks {
    private const val INDEX = "typing-packs.json"
    private var cachedAssets: AssetManager? = null
    private var cachedPacks: List<PackInfo> = emptyList()

    @Synchronized
    fun all(assets: AssetManager): List<PackInfo> {
        if (cachedAssets === assets) return cachedPacks
        val array = assets.open(INDEX).bufferedReader().use { JSONArray(it.readText()) }
        val packs = (0 until array.length()).map { i ->
            val o = array.getJSONObject(i)
            PackInfo(
                o.getString("code"), o.getString("name"), o.getString("asset"),
                o.getLong("sizeBytes"), o.getString("sha256"), o.getString("url"),
                o.optString("engine", "hxtm-v3"),
            )
        }
        cachedAssets = assets
        cachedPacks = packs
        return packs
    }

    fun all(context: Context): List<PackInfo> = all(context.assets)

    fun info(context: Context, code: String): PackInfo? = all(context).firstOrNull { it.code == code }

    /** Drops the parsed index so the next read opens the bundled JSON again (tests or a replaced asset). */
    @Synchronized
    fun invalidate() {
        cachedAssets = null
        cachedPacks = emptyList()
    }

    /** Where an installed pack's files live: `filesDir/typing-packs/<code>`. */
    fun installedDir(context: Context, code: String): File = File(context.filesDir, "typing-packs/$code")

    /** A pack is installed once its HXTM model is in its directory. */
    fun isInstalled(context: Context, code: String): Boolean = File(installedDir(context, code), "$code.hextm").isFile

    fun packFile(context: Context, code: String, name: String): File = File(installedDir(context, code), name)

    fun deleteDir(context: Context, code: String): Boolean = installedDir(context, code).deleteRecursively()

    /** Codes of the index's packs that are installed right now. */
    fun installedCodes(context: Context): List<String> = all(context).map { it.code }.filter { isInstalled(context, it) }

    /** Whether [language]'s typing model can be read now: English is bundled; others need their pack. */
    fun modelInstalled(context: Context, language: Spoken): Boolean =
        language == Spoken.English || (language.hasModel && isInstalled(context, language.layoutCode))

    /** Pure availability rule: English and layout-only languages need no pack; model languages need
     * their pack installed ([installed] answers by layout code). The Labs Arabic rule is separate. */
    fun available(language: Spoken, installed: (String) -> Boolean): Boolean =
        language == Spoken.English || !language.hasModel || installed(language.layoutCode)

    /** Whether a layout can be chosen now: layout-only languages always, model languages only when installed. */
    fun available(context: Context, language: Spoken): Boolean =
        available(language) { isInstalled(context, it) }
}
