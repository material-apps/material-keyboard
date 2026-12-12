package com.materialapps.keyboard.keyboard

/** Labs › Keyboard › Hold space: what a still hold of the space bar does. Its slide to move the cursor, and the space
 * a press types, are the same in every choice; only the still hold differs. [Languages] is what a hold has always done,
 * and what no choice keeps. */
internal enum class HoldSpace(val key: String, val hold: Hold) {
    /** The keyboard settings open over the key, where the layout language is chosen. */
    Languages("languages", Hold.LanguageList),
    /** The key is a trackpad while it is held: no list opens, and nothing types. */
    Cursor("cursor", Hold.Trackpad);

    /** What a still hold does once the hold delay has passed. */
    enum class Hold { LanguageList, Trackpad }

    companion object {
        /** The choice [key] names; none, or one this version doesn't know (including the removed dictation
         * choice), is [Languages] — or [Cursor] for someone who
         * had turned on the older Hold space to move the cursor switch ([legacyCursor]), so their hold stays a
         * trackpad. A choice of theirs always wins over that switch. */
        fun of(key: String?, legacyCursor: Boolean = false): HoldSpace =
            entries.firstOrNull { it.key == key } ?: if (legacyCursor) Cursor else Languages
    }
}
