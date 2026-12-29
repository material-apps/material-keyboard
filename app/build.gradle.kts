import java.security.MessageDigest

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Release signing is configured entirely from the environment in CI.
// Never commit a keystore or credentials to this repository.
val releaseKeystoreFile = System.getenv("ANDROID_KEYSTORE_FILE")
val releaseKeystorePassword = System.getenv("ANDROID_KEYSTORE_PASSWORD")
val releaseKeyAlias = System.getenv("ANDROID_KEY_ALIAS")
val releaseKeyPassword = System.getenv("ANDROID_KEY_PASSWORD")
// F-Droid builds from source and signs the APK itself, so its recipe passes
// -PallowUnsignedRelease=true. CI never sets this; missing CI secrets still fail.
val allowUnsignedRelease = providers.gradleProperty("allowUnsignedRelease").orNull == "true"

// Pre-1.0 0.1.x line. Bump both together; versionCode = 10000 + patch.
val appVersionName = "0.1.42"
val appVersionCode = 10042

val missingReleaseSigning = buildList {
    val keystore = releaseKeystoreFile
    if (keystore == null || keystore.isBlank() ||
        !file(keystore).isFile || file(keystore).length() == 0L
    ) {
        add("ANDROID_KEYSTORE_FILE")
    }
    if (releaseKeystorePassword.isNullOrBlank()) add("ANDROID_KEYSTORE_PASSWORD")
    if (releaseKeyAlias.isNullOrBlank()) add("ANDROID_KEY_ALIAS")
    if (releaseKeyPassword.isNullOrBlank()) add("ANDROID_KEY_PASSWORD")
}

// Never let a release build run without complete signing configuration.
gradle.taskGraph.whenReady {
    if (!allowUnsignedRelease && missingReleaseSigning.isNotEmpty() &&
        gradle.taskGraph.allTasks.any { it.name.contains("Release") }
    ) {
        throw GradleException(
            "Release builds require signing, but these environment variables are missing: " +
                missingReleaseSigning.joinToString() +
                ". Set the ANDROID_KEYSTORE_* variables. Unsigned release builds are not allowed."
        )
    }
}

android {
    namespace = "com.materialapps.keyboard"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.materialapps.keyboard"
        minSdk = 26
        targetSdk = 37
        versionCode = appVersionCode
        versionName = appVersionName
        // Labs › Diagnostics: debug builds only (below), never the Play release.
        buildConfigField("boolean", "DIAGNOSTICS", "false")
    }

    signingConfigs {
        if (!allowUnsignedRelease) {
            create("release") {
                releaseKeystoreFile?.let { storeFile = file(it) }
                storePassword = releaseKeystorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        debug { buildConfigField("boolean", "DIAGNOSTICS", "true") }
        release {
            isDebuggable = false
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (!allowUnsignedRelease) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    packaging.resources.excludes += "DebugProbesKt.bin"
    buildFeatures { compose = true; buildConfig = true }
    // TypingModel.asset maps each typing file through openFd, which fails on a compressed asset (TypingAssetsTest).
    androidResources { noCompress += listOf("bin", "hextm", "valid", "capitals", "spellings") }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

// Unmodified InterVariable.ttf and static Inter Bold from rsms/inter v4.1, plus Unbounded
// Variable from google/fonts, stored locally for offline builds.
val verifyInter = tasks.register("verifyInter") {
    val fonts = mapOf(
        "src/main/res/font/inter_variable.ttf" to
            "4989b125924991b90d05b2d16e0e388c48f7d5bb8b30539bbf9c755278d0ccaf",
        "src/main/res/font/inter_bold.ttf" to
            "b37284b5701b6b168dfc770aa1a4ac492106422fd3ba76bc7641e37434e8019c",
        "src/main/res/font/unbounded_variable.ttf" to
            "323b511be380c8d474ef030686b71aedde501f8d9cd46da558b7c40454372c3f",
    )
    inputs.files(fonts.keys.map { file(it) })
    doLast {
        for ((path, expected) in fonts) {
            val font = file(path)
            check(MessageDigest.getInstance("SHA-256").digest(font.readBytes()).joinToString("") { "%02x".format(it) }
                == expected) { "Bundled font checksum mismatch: ${font.name}" }
        }
    }
}
// Pin the licensed HXTM files, both the English files bundled in the APK and every language pack
// source under typing-packs/. An older prototype word-pair list cannot slip into an APK or a pack.
val verifyTypingModels = tasks.register("verifyTypingModels") {
    val dir = file("src/main/assets/typing")
    val packs = rootProject.file("typing-packs")
    fun pack(code: String) = packs.resolve(code)
    // Every SHA256SUMS entry with the directory its file now lives in.
    val files = listOf(
        "en.hextm" to dir, "en.valid" to dir, "en.capitals" to dir, "en.spellings" to dir,
        "es.hextm" to pack("es"), "es.valid" to pack("es"), "es.capitals" to pack("es"),
        "de.hextm" to pack("de"), "de.valid" to pack("de"), "de.capitals" to pack("de"),
        "fr.hextm" to pack("fr"), "fr.valid" to pack("fr"), "fr.capitals" to pack("fr"),
        "it.hextm" to pack("it"), "it.valid" to pack("it"), "it.capitals" to pack("it"),
        "nb.hextm" to pack("nb"), "nb.valid" to pack("nb"),
        "pt.hextm" to pack("pt"), "pt.valid" to pack("pt"), "pt.capitals" to pack("pt"),
        "pl.hextm" to pack("pl"), "pl.valid" to pack("pl"), "pl.capitals" to pack("pl"))
    val manifest = dir.resolve("SHA256SUMS")
    inputs.files(files.map { (name, d) -> d.resolve(name) } + manifest)
    doLast {
        val entries = manifest.readLines().map { it.trim().split(Regex("\\s+")) }.associate { it.last() to it.first() }
        check(entries.keys == files.map { it.first }.toSet())
        for ((name, d) in files) {
            val file = d.resolve(name)
            check(file.isFile) { "Missing typing model: $name" }
            val actual = MessageDigest.getInstance("SHA-256").digest(file.readBytes()).joinToString("") { "%02x".format(it) }
            check(entries[name] == actual) { "Unverified typing model: $name" }
        }
    }
}
tasks.named("preBuild").configure { dependsOn(verifyInter, verifyTypingModels) }

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2026.11.01")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.13.0")
    // The style bundle Android's password managers require to render inline suggestions in the strip.
    implementation("androidx.autofill:autofill:1.1.0")
    implementation("androidx.compose.material3:material3")
    // Official Material Color Utilities Kotlin port (HCT / SchemeTonalSpot), required by STYLE.md §0.
    implementation("com.materialkolor:material-color-utilities:2.1.1")
    // The keyboard's emoji panel (Apache 2.0): categories, recents and skin tones, all kept on the device.
    implementation("androidx.emoji2:emoji2-emojipicker:1.7.0")
    testImplementation("junit:junit:4.13.2")
}
