package com.materialapps.keyboard.keyboard

/** Keyboard › Action bar position: where the Action Bar opens. [Row] gives the bar its own row above the
 * suggestion strip, so the suggestions stay visible below it (the default; the keyboard grows upward); [Overlay]
 * slides it over the suggestion strip without changing the keyboard's height, as before. */
internal enum class ActionBarMode(val key: String) {
    Row("row"),
    Overlay("overlay");

    companion object {
        /** The mode [key] names; none, or one this version doesn't know, is [Row]. */
        fun of(key: String?) = entries.firstOrNull { it.key == key } ?: Row
    }
}
