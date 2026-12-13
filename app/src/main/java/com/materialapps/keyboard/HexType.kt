package com.materialapps.keyboard

import android.graphics.Typeface
import android.graphics.fonts.FontFamily as NativeFontFamily
import android.graphics.fonts.Font as NativeFont
import android.widget.TextView
import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight

/**
 * Roboto Flex (Latin subset, variable): one file whose `wght` axis selects the instance for
 * 400/500/600, plus a static 700-weight instance for bold, since the variable font's `wght`
 * axis does not render bold reliably on every platform text stack. The system fallback chain
 * covers the scripts the subset drops.
 */
@OptIn(ExperimentalTextApi::class)
internal val robotoFlex = FontFamily(
    Font(
        R.font.roboto_flex,
        weight = FontWeight.Normal,
        variationSettings = FontVariation.Settings(FontVariation.weight(400)),
    ),
    Font(
        R.font.roboto_flex,
        weight = FontWeight.Medium,
        variationSettings = FontVariation.Settings(FontVariation.weight(500)),
    ),
    Font(
        R.font.roboto_flex,
        weight = FontWeight.SemiBold,
        variationSettings = FontVariation.Settings(FontVariation.weight(600)),
    ),
    Font(
        R.font.roboto_flex_bold,
        weight = FontWeight.Bold,
    ),
)

private fun TextStyle.inFont() = copy(fontFamily = robotoFlex, fontFeatureSettings = "tnum")
internal val hexTypography = Typography().run {
    copy(
        displayLarge = displayLarge.inFont(),
        displayMedium = displayMedium.inFont(),
        displaySmall = displaySmall.inFont(),
        headlineLarge = headlineLarge.inFont(),
        headlineMedium = headlineMedium.inFont(),
        headlineSmall = headlineSmall.inFont(),
        titleLarge = titleLarge.inFont(),
        titleMedium = titleMedium.inFont(),
        titleSmall = titleSmall.inFont(),
        bodyLarge = bodyLarge.inFont(),
        bodyMedium = bodyMedium.inFont(),
        bodySmall = bodySmall.inFont(),
        labelLarge = labelLarge.inFont(),
        labelMedium = labelMedium.inFont(),
        labelSmall = labelSmall.inFont(),
    )
}

// Android supplies missing script/emoji glyphs; all keyboard-owned Latin labels use the same resource.
// One typeface per weight: fontVariationSettings on each label made a new native typeface every time the keys
// were drawn, and the keyboard's native memory grew with each field it opened in.
private val fontWeights = HashMap<Int, Typeface>()
internal fun TextView.useFont(weight: Int) {
    typeface = fontWeights.getOrPut(weight) {
        val builder = if (weight >= 700) {
            NativeFont.Builder(resources, R.font.roboto_flex_bold).setWeight(weight)
        } else {
            NativeFont.Builder(resources, R.font.roboto_flex).setWeight(weight)
                .setFontVariationSettings("'wght' $weight")
        }
        val font = builder.build()
        Typeface.CustomFallbackBuilder(NativeFontFamily.Builder(font).build()).setSystemFallback("sans-serif").build()
    }
    fontFeatureSettings = "tnum"
}
