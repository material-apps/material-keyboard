package com.materialapps.keyboard

import java.io.File

/** Typing model file for a test: every bundled language's HXTM model lives under `src/main/assets/typing/`. */
internal fun typingModelFile(lang: String): File = File("src/main/assets/typing/$lang.hextm")
