package com.materialapps.keyboard.keyboard

/** Keyboard › Action bar position: kept for stored preferences and the settings choice; both values now show
 * the Action Bar inline in the suggestion strip's own line, on the strip side of the expand button, so opening
 * the bar never changes the keyboard's height. [Overlay] keeps its stored key so existing preferences round-trip. */
internal enum class ActionBarMode(val key: String) {
    Row("row"),
    Overlay("overlay");

    companion object {
        /** The mode [key] names; none, or one this version doesn't know, is [Row]. */
        fun of(key: String?) = entries.firstOrNull { it.key == key } ?: Row
    }
}
