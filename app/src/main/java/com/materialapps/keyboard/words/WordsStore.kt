package com.materialapps.keyboard.words

import android.content.Context

/** One imported word replacement: words heard, and what is written instead. Kept in the words
 * file's lists and the Undo copy; no longer applied to any text. */
internal data class WordReplacement(val heard: String, val write: String)

/** The replacements list's storage codec: one entry a line, heard and output tab-separated and
 * escaped, keeping only entries that still pass the words file's own rules. */
internal object ReplacementCodec {
    fun cleaned(heard: String, write: String) = WordReplacement(WordsText.line(heard), WordsText.output(write))

    private fun problem(entry: WordReplacement, list: List<WordReplacement>): Boolean {
        if (WordsReader.replacementProblem(entry.heard, entry.write) != null) return true
        if (WordsText.blank(entry.write)) return true
        val key = WordsText.key(entry.heard)
        if (list.any { WordsText.key(it.heard) == key }) return true
        if (list.size >= WordsReader.MAX_REPLACEMENTS) return true
        return false
    }

    fun valid(entries: List<WordReplacement>): List<WordReplacement> {
        val kept = ArrayList<WordReplacement>()
        for (entry in entries) {
            val clean = cleaned(entry.heard, entry.write)
            if (!problem(clean, kept)) kept += clean
        }
        return kept
    }

    fun encode(entries: List<WordReplacement>) =
        entries.joinToString("\n") { escape(it.heard) + "\t" + escape(it.write) }

    fun decode(text: String): List<WordReplacement> = valid(text.split('\n').mapNotNull { line ->
        val fields = line.split('\t')
        if (fields.size != 2) null else WordReplacement(unescape(fields[0]), unescape(fields[1]))
    })

    fun escape(value: String) = value.replace("\\", "\\\\").replace("\n", "\\n")
        .replace("\t", "\\t").replace("\r", "\\r")

    fun unescape(value: String): String {
        val out = StringBuilder(value.length)
        var i = 0
        while (i < value.length) {
            val c = value[i]
            if (c != '\\' || i + 1 >= value.length) { out.append(c); i++; continue }
            when (value[i + 1]) {
                'n' -> out.append('\n')
                't' -> out.append('\t')
                'r' -> out.append('\r')
                '\\' -> out.append('\\')
                else -> out.append(value[i + 1])
            }
            i += 2
        }
        return out.toString()
    }
}

/** What Undo puts back: both lists as they were before Add, and whether Custom vocabulary was on. Never the file. */
internal data class WordsUndo(val lists: WordsLists, val customVocabulary: Boolean) {
    /** A first line "on" or "off", then "t" and a term, or "r", heard and output, a line each, tab-separated and
     * escaped as the learned fixes are. */
    fun encode() = buildString {
        append(if (customVocabulary) "on" else "off")
        for (term in lists.terms) append("\nt\t").append(ReplacementCodec.escape(term))
        for (entry in lists.replacements)
            append("\nr\t").append(ReplacementCodec.escape(entry.heard)).append('\t').append(ReplacementCodec.escape(entry.write))
    }

    companion object {
        fun decode(text: String): WordsUndo? {
            val lines = text.split('\n')
            val on = when (lines.first()) { "on" -> true; "off" -> false; else -> return null }
            val terms = ArrayList<String>()
            val replacements = ArrayList<WordReplacement>()
            for (line in lines.drop(1)) {
                val fields = line.split('\t')
                when {
                    fields.size == 2 && fields[0] == "t" -> terms += ReplacementCodec.unescape(fields[1])
                    fields.size == 3 && fields[0] == "r" ->
                        replacements += WordReplacement(ReplacementCodec.unescape(fields[1]), ReplacementCodec.unescape(fields[2]))
                    else -> return null
                }
            }
            return WordsUndo(WordsLists(terms, replacements), on)
        }
    }
}

/** The two lists an import changes, in the `speech` preferences, and the Undo copy kept beside them until either
 * list is edited or another file is imported. Only these keys and the Custom vocabulary switch the sheet turned
 * on are ever written. */
internal class WordsStore(context: Context) {
    private val prefs = context.getSharedPreferences("speech", Context.MODE_PRIVATE)

    fun lists(): WordsLists {
        val terms = prefs.getString("vocabularyTerms", null)?.split('\n').orEmpty().filter(String::isNotEmpty)
        val replacements = ReplacementCodec.decode(prefs.getString("wordReplacements", null).orEmpty())
        return WordsLists(terms, replacements)
    }

    val customVocabulary get() = prefs.getBoolean("customVocabulary", false)

    private fun setTerms(terms: List<String>) {
        // Trims each term and drops blanks, terms over 64 characters, terms whose key is shorter
        // than two characters, duplicate keys, and anything past the 100-term limit.
        val seen = HashSet<String>()
        val result = ArrayList<String>()
        for (raw in terms) {
            val term = raw.trim()
            if (term.isEmpty() || WordsText.length(term) > 64) continue
            val key = WordsText.termKey(term)
            if (WordsText.length(key) < 2 || !seen.add(key)) continue
            result += term
            if (result.size == 100) break
        }
        prefs.edit().putString("vocabularyTerms", result.joinToString("\n")).apply()
    }

    private fun setReplacements(replacements: List<WordReplacement>) {
        prefs.edit().putString("wordReplacements", ReplacementCodec.encode(ReplacementCodec.valid(replacements))).apply()
    }

    /** Saves [merged], keeping [before] for Undo. [turnOn] is the sheet's own Custom vocabulary switch. */
    fun add(before: WordsLists, merged: WordsMerged, turnOn: Boolean) {
        prefs.edit().putString(UNDO, WordsUndo(before, customVocabulary).encode()).putInt(IMPORTS, imports + 1).apply()
        setTerms(merged.after.terms)
        setReplacements(merged.after.replacements)
        if (turnOn) prefs.edit().putBoolean("customVocabulary", true).apply()
    }

    val canUndo get() = prefs.contains(UNDO)

    /** Puts both lists and the switch back exactly as they were before the last Add. */
    fun undo(): Boolean {
        val undo = prefs.getString(UNDO, null)?.let(WordsUndo::decode)
        prefs.edit().remove(UNDO).putInt(IMPORTS, imports + 1).apply()
        if (undo == null) return false
        setTerms(undo.lists.terms)
        setReplacements(undo.lists.replacements)
        prefs.edit().putBoolean("customVocabulary", undo.customVocabulary).apply()
        return true
    }

    /** The person edited a list by hand: the last import can no longer be undone. */
    fun edited() { if (canUndo) prefs.edit().remove(UNDO).apply() }

    /** Counts imports and undos, so Settings reloads an editor's text after one. */
    val imports get() = prefs.getInt(IMPORTS, 0)

    private companion object {
        const val UNDO = "wordsUndo"
        const val IMPORTS = "wordsImports"
    }
}
