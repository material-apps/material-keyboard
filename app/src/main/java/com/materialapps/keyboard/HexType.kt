package com.materialapps.keyboard

import android.graphics.Typeface
import android.graphics.fonts.FontFamily as NativeFontFamily
import android.graphics.fonts.Font as NativeFont
import android.os.Build
import android.widget.TextView
import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight

/**
 * Inter Variable is bundled unmodified; the system fallback covers the scripts it does not cover
 * (CJK, Arabic, Bengali, Hindi, Urdu, ...). Each weight entry selects a real instance through the
 * `wght` axis instead of a synthetic bold.
 */
@OptIn(ExperimentalTextApi::class)
internal val inter = FontFamily(*listOf(400, 500, 600, 700).map { w ->
    Font(R.font.inter_variable, weight = FontWeight(w),
        variationSettings = FontVariation.Settings(FontVariation.weight(w)))
}.toTypedArray())

/**
 * Unbounded Variable is the style/chrome family, bundled unmodified. Each weight entry selects a
 * real instance through the `wght` axis. Scripts it does not cover (Greek, Arabic, Bengali,
 * Hindi, Urdu, CJK, Korean) fall back to system Noto sans.
 */
@OptIn(ExperimentalTextApi::class)
internal val unbounded = FontFamily(*listOf(400, 500, 600, 700).map { w ->
    Font(R.font.unbounded_variable, weight = FontWeight(w),
        variationSettings = FontVariation.Settings(FontVariation.weight(w)))
}.toTypedArray())

// The static Inter Bold file stays bundled and checksum-pinned by verifyInter for future bold spans;
// Compose typography currently uses the variable font's real weight instances.

private fun TextStyle.inInter() = copy(fontFamily = inter, fontFeatureSettings = "tnum")

private fun TextStyle.inUnbounded() = copy(fontFamily = unbounded)

/**
 * The full M3 type scale: 15 baseline styles plus the 15 Emphasized styles added in Material 3.5.
 * Unbounded carries the display, headline, and titleLarge slots (and their Emphasized
 * counterparts); Inter carries titleMedium/titleSmall, body, and label readability slots. The
 * baseline Material sizes, line heights, and weights stay untouched.
 */
internal val hexTypography = Typography().run {
    copy(
        displayLarge = displayLarge.inUnbounded(),
        displayMedium = displayMedium.inUnbounded(),
        displaySmall = displaySmall.inUnbounded(),
        headlineLarge = headlineLarge.inUnbounded(),
        headlineMedium = headlineMedium.inUnbounded(),
        headlineSmall = headlineSmall.inUnbounded(),
        titleLarge = titleLarge.inUnbounded(),
        titleMedium = titleMedium.inInter(),
        titleSmall = titleSmall.inInter(),
        bodyLarge = bodyLarge.inInter(),
        bodyMedium = bodyMedium.inInter(),
        bodySmall = bodySmall.inInter(),
        labelLarge = labelLarge.inInter(),
        labelMedium = labelMedium.inInter(),
        labelSmall = labelSmall.inInter(),
        displayLargeEmphasized = displayLargeEmphasized.inUnbounded(),
        displayMediumEmphasized = displayMediumEmphasized.inUnbounded(),
        displaySmallEmphasized = displaySmallEmphasized.inUnbounded(),
        headlineLargeEmphasized = headlineLargeEmphasized.inUnbounded(),
        headlineMediumEmphasized = headlineMediumEmphasized.inUnbounded(),
        headlineSmallEmphasized = headlineSmallEmphasized.inUnbounded(),
        titleLargeEmphasized = titleLargeEmphasized.inUnbounded(),
        titleMediumEmphasized = titleMediumEmphasized.inInter(),
        titleSmallEmphasized = titleSmallEmphasized.inInter(),
        bodyLargeEmphasized = bodyLargeEmphasized.inInter(),
        bodyMediumEmphasized = bodyMediumEmphasized.inInter(),
        bodySmallEmphasized = bodySmallEmphasized.inInter(),
        labelLargeEmphasized = labelLargeEmphasized.inInter(),
        labelMediumEmphasized = labelMediumEmphasized.inInter(),
        labelSmallEmphasized = labelSmallEmphasized.inInter(),
    )
}

// Android supplies missing script/emoji glyphs; all Hex-owned Latin labels use the same resource.
// One typeface per weight: fontVariationSettings on each label made a new native typeface every time the keys
// were drawn, and the keyboard's native memory grew with each field it opened in.
private val interWeights = HashMap<Int, Typeface>()
internal fun TextView.useInter(weight: Int) {
    typeface = interWeights.getOrPut(weight) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val font = NativeFont.Builder(resources, R.font.inter_variable).setWeight(weight)
                .setFontVariationSettings("'wght' $weight, 'opsz' 14").build()
            Typeface.CustomFallbackBuilder(NativeFontFamily.Builder(font).build()).setSystemFallback("sans-serif").build()
        } else {
            // Android 8.0-9: no CustomFallbackBuilder; use the bundled variable font with the platform's own fallback.
            val base = resources.getFont(R.font.inter_variable)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) Typeface.create(base, weight, false)
            else Typeface.create(base, if (weight >= 600) Typeface.BOLD else Typeface.NORMAL)
        }
    }
    fontFeatureSettings = "tnum"
}

// The Unbounded Variable instance for a native header/title TextView, one per weight like Inter. Scripts it does
// not cover (Greek, Arabic, Bengali, Hindi, Urdu, CJK, Korean) fall back to system Noto sans, as in Compose.
private val unboundedWeights = HashMap<Int, Typeface>()
internal fun TextView.useUnbounded(weight: Int = 500) {
    typeface = unboundedWeights.getOrPut(weight) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val font = NativeFont.Builder(resources, R.font.unbounded_variable).setWeight(weight).build()
            Typeface.CustomFallbackBuilder(NativeFontFamily.Builder(font).build()).setSystemFallback("sans-serif").build()
        } else {
            val base = resources.getFont(R.font.unbounded_variable)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) Typeface.create(base, weight, false)
            else Typeface.create(base, if (weight >= 600) Typeface.BOLD else Typeface.NORMAL)
        }
    }
}
