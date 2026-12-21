package com.materialapps.keyboard.typing

/** The layout the keys draw: the pinned [pinned] language when it is still enabled and available, else the
 * phone's first [systemLanguages] entry whose layout is enabled and available, else the first enabled layout
 * that is available, else English. Pure so Settings and the IME resolve the same language. */
internal fun resolveLayout(
    systemLanguages: List<String>,
    pinned: Spoken?,
    enabled: List<Spoken>,
    available: (Spoken) -> Boolean,
): Spoken {
    if (pinned != null && pinned in enabled && available(pinned)) return pinned
    for (language in systemLanguages) {
        val spoken = Spoken.matching(language) ?: continue
        if (spoken in enabled && available(spoken)) return spoken
    }
    return enabled.firstOrNull { available(it) } ?: Spoken.English
}
