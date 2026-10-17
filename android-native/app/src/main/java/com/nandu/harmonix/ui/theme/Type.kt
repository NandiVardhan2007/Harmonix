package com.nandu.harmonix.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.googlefonts.Font
import androidx.compose.ui.text.googlefonts.GoogleFont
import androidx.compose.ui.unit.sp
import com.nandu.harmonix.R

/**
 * Type scale: Outfit (display/headline/title) + Plus Jakarta Sans (body/label), delivered
 * via Google Fonts **downloadable fonts** (no bundled .ttf). While a face is fetched the
 * system font renders, so text is never blank.
 *
 * Tracking is size-specific (Apple "The Details of UI Typography"): large display text uses
 * NEGATIVE letter-spacing (letters read too far apart as they grow), headings tighten
 * slightly, body sits near zero, and small labels get a touch of positive tracking for
 * legibility. Leading is tight on big text and looser on body.
 *
 * NOTE: downloadable fonts require res/values/font_certs.xml to hold the real Google Play
 * Services certificate arrays. If the custom faces don't appear, that file still has
 * placeholder certs — regenerate it (Android Studio: res ▸ New ▸ Font ▸ a downloadable
 * Google font) and the families below pick them up automatically.
 */
private val provider = GoogleFont.Provider(
    providerAuthority = "com.google.android.gms.fonts",
    providerPackage = "com.google.android.gms",
    certificates = R.array.com_google_android_gms_fonts_certs,
)

private val OutfitGf = GoogleFont("Outfit")
private val JakartaGf = GoogleFont("Plus Jakarta Sans")

private val Display = FontFamily(
    Font(OutfitGf, provider, FontWeight.Medium),
    Font(OutfitGf, provider, FontWeight.SemiBold),
    Font(OutfitGf, provider, FontWeight.Bold),
    Font(OutfitGf, provider, FontWeight.ExtraBold),
)
private val Body = FontFamily(
    Font(JakartaGf, provider, FontWeight.Normal),
    Font(JakartaGf, provider, FontWeight.Medium),
    Font(JakartaGf, provider, FontWeight.SemiBold),
    Font(JakartaGf, provider, FontWeight.Bold),
)

val UbuntuFamily = FontFamily(
    androidx.compose.ui.text.font.Font(R.font.ubuntu_regular, FontWeight.Normal),
    androidx.compose.ui.text.font.Font(R.font.ubuntu_medium, FontWeight.Medium),
    androidx.compose.ui.text.font.Font(R.font.ubuntu_bold, FontWeight.Bold),
)

val DynaPuffFamily = FontFamily(
    androidx.compose.ui.text.font.Font(R.font.dynapuff_regular, FontWeight.Normal),
    androidx.compose.ui.text.font.Font(R.font.dynapuff_medium, FontWeight.Medium),
    androidx.compose.ui.text.font.Font(R.font.dynapuff_bold, FontWeight.Bold),
)

val BlackOpsOneFamily = FontFamily(
    androidx.compose.ui.text.font.Font(R.font.black_ops_one, FontWeight.Normal),
    androidx.compose.ui.text.font.Font(R.font.black_ops_one, FontWeight.Bold),
)

val CreepsterFamily = FontFamily(
    androidx.compose.ui.text.font.Font(R.font.creepster, FontWeight.Normal),
    androidx.compose.ui.text.font.Font(R.font.creepster, FontWeight.Bold),
)

val HennyPennyFamily = FontFamily(
    androidx.compose.ui.text.font.Font(R.font.henny_penny, FontWeight.Normal),
    androidx.compose.ui.text.font.Font(R.font.henny_penny, FontWeight.Bold),
)

fun getHarmonixTypography(fontStyle: String): Typography {
    val (displayFont, bodyFont) = when (fontStyle.lowercase().trim()) {
        "ubuntu" -> UbuntuFamily to UbuntuFamily
        "dynapuff" -> DynaPuffFamily to DynaPuffFamily
        "black_ops_one", "black ops one" -> BlackOpsOneFamily to BlackOpsOneFamily
        "creepster" -> CreepsterFamily to CreepsterFamily
        "henny_penny", "henny penny" -> HennyPennyFamily to HennyPennyFamily
        else -> Display to Body
    }
    return Typography(
        displayLarge = TextStyle(fontFamily = displayFont, fontWeight = FontWeight.Bold, fontSize = 57.sp, lineHeight = 60.sp, letterSpacing = (-1.0).sp),
        displayMedium = TextStyle(fontFamily = displayFont, fontWeight = FontWeight.Bold, fontSize = 45.sp, lineHeight = 50.sp, letterSpacing = (-0.75).sp),
        displaySmall = TextStyle(fontFamily = displayFont, fontWeight = FontWeight.Bold, fontSize = 36.sp, lineHeight = 42.sp, letterSpacing = (-0.5).sp),

        headlineLarge = TextStyle(fontFamily = displayFont, fontWeight = FontWeight.Bold, fontSize = 32.sp, lineHeight = 38.sp, letterSpacing = (-0.4).sp),
        headlineMedium = TextStyle(fontFamily = displayFont, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = (-0.3).sp),
        headlineSmall = TextStyle(fontFamily = displayFont, fontWeight = FontWeight.SemiBold, fontSize = 24.sp, lineHeight = 30.sp, letterSpacing = (-0.2).sp),

        titleLarge = TextStyle(fontFamily = displayFont, fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 28.sp, letterSpacing = (-0.2).sp),
        titleMedium = TextStyle(fontFamily = bodyFont, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 24.sp, letterSpacing = 0.sp),
        titleSmall = TextStyle(fontFamily = bodyFont, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.1.sp),

        bodyLarge = TextStyle(fontFamily = bodyFont, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp, letterSpacing = 0.sp),
        bodyMedium = TextStyle(fontFamily = bodyFont, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.1.sp),
        bodySmall = TextStyle(fontFamily = bodyFont, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.3.sp),

        labelLarge = TextStyle(fontFamily = bodyFont, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.1.sp),
        labelMedium = TextStyle(fontFamily = bodyFont, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.4.sp),
        labelSmall = TextStyle(fontFamily = bodyFont, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 16.sp, letterSpacing = 0.4.sp),
    )
}

val HarmonixTypography = getHarmonixTypography("default")

/**
 * Spotify Circular Type Scale (Section 3.1 of UI/UX Design System Specification).
 * Maps directly to the proprietary Circular Spotify hierarchy.
 */
object SpotifyType {
    val DisplayTitle1 = TextStyle(fontFamily = Display, fontWeight = FontWeight.Black, fontSize = 32.sp, lineHeight = 38.sp, letterSpacing = (-0.5).sp)
    val DisplayTitle2 = TextStyle(fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 30.sp, letterSpacing = (-0.2).sp)
    val Headline = TextStyle(fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 18.sp, lineHeight = 24.sp, letterSpacing = 0.sp)
    val Subhead = TextStyle(fontFamily = Body, fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 22.sp, letterSpacing = 0.1.sp)
    val Body1 = TextStyle(fontFamily = Body, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.2.sp)
    val Body2 = TextStyle(fontFamily = Body, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.25.sp)
    val ButtonLabel = TextStyle(fontFamily = Body, fontWeight = FontWeight.Bold, fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.5.sp)
}

