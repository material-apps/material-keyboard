package com.materialapps.keyboard

import java.io.File

/** Typing model file for a test: English is bundled under assets; other languages live in typing-packs/<code>/ at the
 * repository root, one level above the app module (tests' working directory). */
internal fun typingModelFile(lang: String): File =
    if (lang == "en") File("src/main/assets/typing/en.hextm")
    else File("../typing-packs/$lang/$lang.hextm")
