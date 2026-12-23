package com.materialapps.keyboard.typing

import java.io.File
import java.security.MessageDigest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Static checks for the bundled English typing assets, the language-pack index and the runtime
 * availability and download-entry rules. */
class LanguagePacksTest {
    private val indexFile = File("src/main/assets/typing-packs.json")
    private val typingDir = File("src/main/assets/typing")
    private val packsDir = File("../typing-packs")

    private fun indexObjects(): List<Map<String, String>> {
        val text = indexFile.readText()
        return Regex("\\{[^}]*\\}").findAll(text).map { match ->
            Regex("\"(\\w+)\"\\s*:\\s*(?:\"([^\"]*)\"|(\\d+))").findAll(match.value).associate { g ->
                g.groupValues[1] to g.groupValues[2].ifEmpty { g.groupValues[3] }
            }
        }.toList()
    }

    private fun sha256(file: File): String =
        MessageDigest.getInstance("SHA-256").digest(file.readBytes()).joinToString("") { "%02x".format(it) }

    @Test fun indexListsTheSixHxtmV3PacksSortedByEnglishName() {
        val entries = indexObjects()
        assertEquals(listOf("fr", "de", "it", "nb", "pt", "es"), entries.map { it["code"] })
        assertEquals(listOf("French", "German", "Italian", "Norwegian", "Portuguese", "Spanish"),
            entries.map { it["name"] })
        for (entry in entries) {
            val code = entry.getValue("code")
            assertEquals("$code.zip", entry["asset"])
            assertTrue(entry.getValue("sizeBytes").toLong() > 0)
            assertTrue(entry.getValue("sha256").matches(Regex("[0-9a-f]{64}")))
            assertEquals("hxtm-v3", entry["engine"])
            assertEquals(
                "https://github.com/material-apps/material-keyboard/releases/download/lang-packs-4/$code.zip",
                entry["url"],
            )
            assertTrue(File(packsDir, "$code/$code.hextm").isFile)
            assertTrue(File(packsDir, "$code/$code.valid").isFile)
        }
        assertEquals(entries.map { it.getValue("code") }.toSet(),
            packsDir.listFiles()?.filter { it.isDirectory }?.map { it.name }?.toSet())
    }

    @Test fun manifestCoversBundledEnglishAndMovedPackFiles() {
        val entries = File(typingDir, "SHA256SUMS").readLines()
            .filter { it.isNotBlank() }
            .map { it.trim().split(Regex("\\s+")) }
            .associate { it.last() to it.first() }
        assertEquals(21, entries.size)
        assertEquals(6, typingDir.listFiles().orEmpty().size)
        val bundled = setOf("SHA256SUMS", "never-suggest.tsv",
            "en.hextm", "en.valid", "en.capitals", "en.spellings")
        assertEquals(bundled, typingDir.listFiles().orEmpty().map { it.name }.toSet())
        val packFiles = packsDir.walkTopDown().filter { it.isFile }.map { it.name }.toSet()
        assertEquals(entries.keys.filter { it !in bundled }.toSet(), packFiles)
        for ((name, expected) in entries) {
            val file = if (name.startsWith("en.")) File(typingDir, name)
            else File(packsDir, "${name.substringBefore('.')}/$name")
            assertTrue("missing $name at $file", file.isFile)
            assertEquals("checksum for $name", expected, sha256(file))
        }
    }

    @Test fun availabilityKeepsEnglishAndLayoutOnlyAndRequiresInstalledModels() {
        for (language in listOf(Spoken.Russian, Spoken.Hungarian, Spoken.Swedish, Spoken.Turkish, Spoken.Arabic)) {
            assertFalse(language.hasModel)
            assertTrue(TypingPacks.available(language) { false })
        }
        assertTrue(TypingPacks.available(Spoken.English) { false })
        for (language in listOf(Spoken.Spanish, Spoken.German, Spoken.French,
            Spoken.Italian, Spoken.Norwegian, Spoken.Portuguese)) {
            assertTrue(language.hasModel)
            assertFalse(TypingPacks.available(language) { false })
            assertTrue(TypingPacks.available(language) { it == language.layoutCode })
            assertFalse(TypingPacks.available(language) { it == "other" })
        }
        // Arabic is layout-only in Labs: availability itself is true; Spoken.available() enforces the lab.
        assertTrue(TypingPacks.available(Spoken.Arabic) { false })
        assertFalse(Spoken.Arabic in Spoken.available())
    }

    @Test fun resolverFallsBackToEnglishUntilSpanishPackIsInstalled() {
        val enabled = listOf(Spoken.English, Spoken.Spanish)
        val withoutPack = { language: Spoken -> TypingPacks.available(language) { false } }
        val withSpanish = { language: Spoken -> TypingPacks.available(language) { it == "es" } }
        assertEquals(Spoken.English, resolveLayout(listOf("es"), null, enabled, withoutPack))
        assertEquals(Spoken.English, resolveLayout(listOf("es"), Spoken.Spanish, enabled, withoutPack))
        assertEquals(Spoken.Spanish, resolveLayout(listOf("es"), null, enabled, withSpanish))
        assertEquals(Spoken.Spanish, resolveLayout(listOf("es"), Spoken.Spanish, enabled, withSpanish))
    }

    @Test fun installerZipWhitelistAcceptsOnlyFlatFilesOfThatPack() {
        for (name in listOf("es.hextm", "es.valid", "es.capitals", "es.spellings")) {
            assertTrue(name, packEntryAllowed("es", name))
        }
        for (name in listOf("de.hextm", "es.mtkb", "es.txt", "es.hextm.part", "es.spellings ",
            "../es.hextm", "es/../es.hextm", "sub/es.hextm", "es\\hextm", "es", "")) {
            assertFalse(name, packEntryAllowed("es", name))
        }
    }
}
