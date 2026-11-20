package com.nandu.harmonix.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.googlefonts.Font
import androidx.compose.ui.text.googlefonts.GoogleFont
import androidx.compose.ui.unit.sp
import com.nandu.harmonix.R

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

val RighteousFamily = FontFamily(
    androidx.compose.ui.text.font.Font(R.font.righteous_regular, FontWeight.Normal),
    androidx.compose.ui.text.font.Font(R.font.righteous_regular, FontWeight.Bold),
)

val ComfortaaFamily = FontFamily(
    androidx.compose.ui.text.font.Font(R.font.comfortaa, FontWeight.Normal),
    androidx.compose.ui.text.font.Font(R.font.comfortaa, FontWeight.Bold),
)

val FredokaFamily = FontFamily(
    androidx.compose.ui.text.font.Font(R.font.fredoka, FontWeight.Normal),
    androidx.compose.ui.text.font.Font(R.font.fredoka, FontWeight.Bold),
)

val OrbitronFamily = FontFamily(
    androidx.compose.ui.text.font.Font(R.font.orbitron, FontWeight.Normal),
    androidx.compose.ui.text.font.Font(R.font.orbitron, FontWeight.Bold),
)

val CinzelFamily = FontFamily(
    androidx.compose.ui.text.font.Font(R.font.cinzel, FontWeight.Normal),
    androidx.compose.ui.text.font.Font(R.font.cinzel, FontWeight.Bold),
)

val PacificoFamily = FontFamily(
    androidx.compose.ui.text.font.Font(R.font.pacifico_regular, FontWeight.Normal),
    androidx.compose.ui.text.font.Font(R.font.pacifico_regular, FontWeight.Bold),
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

val MontserratFamily = FontFamily(
    Font(GoogleFont("Montserrat"), provider, FontWeight.Normal),
    Font(GoogleFont("Montserrat"), provider, FontWeight.Medium),
    Font(GoogleFont("Montserrat"), provider, FontWeight.SemiBold),
    Font(GoogleFont("Montserrat"), provider, FontWeight.Bold),
)

val SyneFamily = FontFamily(
    Font(GoogleFont("Syne"), provider, FontWeight.Normal),
    Font(GoogleFont("Syne"), provider, FontWeight.SemiBold),
    Font(GoogleFont("Syne"), provider, FontWeight.Bold),
    Font(GoogleFont("Syne"), provider, FontWeight.ExtraBold),
)

val CaveatFamily = FontFamily(
    Font(GoogleFont("Caveat"), provider, FontWeight.Normal),
    Font(GoogleFont("Caveat"), provider, FontWeight.Bold),
)

val PressStart2PFamily = FontFamily(
    Font(GoogleFont("Press Start 2P"), provider, FontWeight.Normal),
)

val SilkscreenFamily = FontFamily(
    Font(GoogleFont("Silkscreen"), provider, FontWeight.Normal),
    Font(GoogleFont("Silkscreen"), provider, FontWeight.Bold),
)

val RubikGlitchFamily = FontFamily(
    Font(GoogleFont("Rubik Glitch"), provider, FontWeight.Normal),
)

val BungeeFamily = FontFamily(
    Font(GoogleFont("Bungee"), provider, FontWeight.Normal),
)

val PlayfairFamily = FontFamily(
    Font(GoogleFont("Playfair Display"), provider, FontWeight.Normal),
    Font(GoogleFont("Playfair Display"), provider, FontWeight.SemiBold),
    Font(GoogleFont("Playfair Display"), provider, FontWeight.Bold),
)

fun getHarmonixTypography(fontStyle: String = "default"): Typography {
    val (displayFont, bodyFont) = when (fontStyle.lowercase().trim()) {
        "ubuntu" -> UbuntuFamily to UbuntuFamily
        "dynapuff" -> DynaPuffFamily to DynaPuffFamily
        "righteous" -> RighteousFamily to RighteousFamily
        "comfortaa" -> ComfortaaFamily to ComfortaaFamily
        "fredoka" -> FredokaFamily to FredokaFamily
        "orbitron" -> OrbitronFamily to OrbitronFamily
        "cinzel" -> CinzelFamily to CinzelFamily
        "pacifico" -> PacificoFamily to PacificoFamily
        "black_ops_one", "black ops one" -> BlackOpsOneFamily to BlackOpsOneFamily
        "creepster" -> CreepsterFamily to CreepsterFamily
        "henny_penny", "henny penny" -> HennyPennyFamily to HennyPennyFamily
        "montserrat" -> MontserratFamily to MontserratFamily
        "syne" -> SyneFamily to SyneFamily
        "caveat" -> CaveatFamily to CaveatFamily
        "press_start_2p", "press start 2p" -> PressStart2PFamily to PressStart2PFamily
        "silkscreen" -> SilkscreenFamily to SilkscreenFamily
        "rubik_glitch", "rubik glitch" -> RubikGlitchFamily to RubikGlitchFamily
        "bungee" -> BungeeFamily to BungeeFamily
        "playfair", "playfair display" -> PlayfairFamily to PlayfairFamily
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

fun getFontFamilyPreview(fontStyle: String): FontFamily = when (fontStyle.lowercase().trim()) {
    "ubuntu" -> UbuntuFamily
    "dynapuff" -> DynaPuffFamily
    "righteous" -> RighteousFamily
    "comfortaa" -> ComfortaaFamily
    "fredoka" -> FredokaFamily
    "orbitron" -> OrbitronFamily
    "cinzel" -> CinzelFamily
    "pacifico" -> PacificoFamily
    "black_ops_one", "black ops one" -> BlackOpsOneFamily
    "creepster" -> CreepsterFamily
    "henny_penny", "henny penny" -> HennyPennyFamily
    "montserrat" -> MontserratFamily
    "syne" -> SyneFamily
    "caveat" -> CaveatFamily
    "press_start_2p", "press start 2p" -> PressStart2PFamily
    "silkscreen" -> SilkscreenFamily
    "rubik_glitch", "rubik glitch" -> RubikGlitchFamily
    "bungee" -> BungeeFamily
    "playfair", "playfair display" -> PlayfairFamily
    else -> Display
}

object SpotifyType {
    val DisplayTitle1: TextStyle
        @Composable
        get() = MaterialTheme.typography.headlineLarge.copy(fontSize = 32.sp, lineHeight = 38.sp, letterSpacing = (-0.5).sp, fontWeight = FontWeight.Black)

    val DisplayTitle2: TextStyle
        @Composable
        get() = MaterialTheme.typography.headlineMedium.copy(fontSize = 24.sp, lineHeight = 30.sp, letterSpacing = (-0.2).sp, fontWeight = FontWeight.Bold)

    val Headline: TextStyle
        @Composable
        get() = MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp, lineHeight = 24.sp, letterSpacing = 0.sp, fontWeight = FontWeight.Bold)

    val Subhead: TextStyle
        @Composable
        get() = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp, lineHeight = 22.sp, letterSpacing = 0.1.sp, fontWeight = FontWeight.Bold)

    val Body1: TextStyle
        @Composable
        get() = MaterialTheme.typography.bodyLarge.copy(fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.2.sp, fontWeight = FontWeight.Normal)

    val Body2: TextStyle
        @Composable
        get() = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.25.sp, fontWeight = FontWeight.Normal)

    val ButtonLabel: TextStyle
        @Composable
        get() = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.5.sp, fontWeight = FontWeight.Bold)
}

// --- Variable Font & Lyrics typography cuts ---
@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private fun gsFlex(
    weight: Float,
    width: Float = 100f,
    round: Float = 0f,
    opticalSize: Float,
    grade: Float = 0f,
): FontFamily = FontFamily(
    androidx.compose.ui.text.font.Font(
        R.font.google_sans_flex,
        weight = when {
            weight >= 700f -> FontWeight.Bold
            weight >= 600f -> FontWeight.SemiBold
            weight >= 500f -> FontWeight.Medium
            else -> FontWeight.Normal
        },
        variationSettings = androidx.compose.ui.text.font.FontVariation.Settings(
            androidx.compose.ui.text.font.FontVariation.weight(weight.toInt().coerceIn(1, 1000)),
            androidx.compose.ui.text.font.FontVariation.width(width),
            androidx.compose.ui.text.font.FontVariation.Setting("ROND", round),
            androidx.compose.ui.text.font.FontVariation.Setting("opsz", opticalSize),
            androidx.compose.ui.text.font.FontVariation.Setting("GRAD", grade),
        ),
    ),
)

const val BOLD_FONT_BOOST = 120f

@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private fun lyricsFamilyWithWeights(
    boldWeight: Float,
    extraBoldWeight: Float,
    width: Float = 100f,
    opticalSize: Float,
): FontFamily = FontFamily(
    androidx.compose.ui.text.font.Font(
        R.font.google_sans_flex,
        weight = FontWeight.Normal,
        variationSettings = androidx.compose.ui.text.font.FontVariation.Settings(
            androidx.compose.ui.text.font.FontVariation.weight((boldWeight - 200f).toInt().coerceIn(1, 1000)),
            androidx.compose.ui.text.font.FontVariation.width(width),
            androidx.compose.ui.text.font.FontVariation.Setting("ROND", 0f),
            androidx.compose.ui.text.font.FontVariation.Setting("opsz", opticalSize),
        ),
    ),
    androidx.compose.ui.text.font.Font(
        R.font.google_sans_flex,
        weight = FontWeight.Bold,
        variationSettings = androidx.compose.ui.text.font.FontVariation.Settings(
            androidx.compose.ui.text.font.FontVariation.weight(boldWeight.toInt().coerceIn(1, 1000)),
            androidx.compose.ui.text.font.FontVariation.width(width),
            androidx.compose.ui.text.font.FontVariation.Setting("ROND", 0f),
            androidx.compose.ui.text.font.FontVariation.Setting("opsz", opticalSize),
        ),
    ),
    androidx.compose.ui.text.font.Font(
        R.font.google_sans_flex,
        weight = FontWeight.ExtraBold,
        variationSettings = androidx.compose.ui.text.font.FontVariation.Settings(
            androidx.compose.ui.text.font.FontVariation.weight((extraBoldWeight + 50f).toInt().coerceIn(1, 1000)),
            androidx.compose.ui.text.font.FontVariation.width(width),
            androidx.compose.ui.text.font.FontVariation.Setting("ROND", 0f),
            androidx.compose.ui.text.font.FontVariation.Setting("opsz", opticalSize),
        ),
    ),
)

internal val LyricsLeadFontFamily: FontFamily = lyricsFamilyWithWeights(boldWeight = 760f, extraBoldWeight = 850f, width = 100f, opticalSize = 40f)
internal val LyricsBackingFontFamily: FontFamily = lyricsFamilyWithWeights(boldWeight = 700f, extraBoldWeight = 780f, width = 100f, opticalSize = 24f)
internal val LyricsSubLineFontFamily: FontFamily = gsFlex(weight = 560f, width = 100f, round = 0f, opticalSize = 16f)
internal val LyricsLeadBoldFontFamily: FontFamily = lyricsFamilyWithWeights(
    boldWeight = (760f + BOLD_FONT_BOOST).coerceAtMost(1000f),
    extraBoldWeight = (850f + BOLD_FONT_BOOST).coerceAtMost(1000f),
    width = 100f,
    opticalSize = 40f,
)
internal val LyricsBackingBoldFontFamily: FontFamily = lyricsFamilyWithWeights(
    boldWeight = (700f + BOLD_FONT_BOOST).coerceAtMost(1000f),
    extraBoldWeight = (780f + BOLD_FONT_BOOST).coerceAtMost(1000f),
    width = 100f,
    opticalSize = 24f,
)
internal val LyricsSubLineBoldFontFamily: FontFamily = gsFlex(weight = (560f + BOLD_FONT_BOOST).coerceAtMost(1000f), width = 100f, round = 0f, opticalSize = 16f)

fun lyricsLeadFontFamily(bold: Boolean): FontFamily = if (bold) LyricsLeadBoldFontFamily else LyricsLeadFontFamily
fun lyricsBackingFontFamily(bold: Boolean): FontFamily = if (bold) LyricsBackingBoldFontFamily else LyricsBackingFontFamily
fun lyricsSubLineFontFamily(bold: Boolean): FontFamily = if (bold) LyricsSubLineBoldFontFamily else LyricsSubLineFontFamily

private fun lastWaveTypography(boost: Float) = Typography(
    displayLarge = TextStyle(fontFamily = gsFlex(weight = (760f + boost).coerceAtMost(1000f), width = 122f, round = 42f, opticalSize = 57f), fontWeight = if (boost > 0f) FontWeight.ExtraBold else FontWeight.Bold, fontSize = 57.sp, lineHeight = 64.sp),
    displayMedium = TextStyle(fontFamily = gsFlex(weight = (740f + boost).coerceAtMost(1000f), width = 120f, round = 40f, opticalSize = 45f), fontWeight = if (boost > 0f) FontWeight.ExtraBold else FontWeight.Bold, fontSize = 45.sp, lineHeight = 52.sp),
    displaySmall = TextStyle(fontFamily = gsFlex(weight = (720f + boost).coerceAtMost(1000f), width = 118f, round = 38f, opticalSize = 36f), fontWeight = if (boost > 0f) FontWeight.ExtraBold else FontWeight.Bold, fontSize = 36.sp, lineHeight = 44.sp),
    headlineLarge = TextStyle(fontFamily = gsFlex(weight = (800f + boost).coerceAtMost(1000f), width = 122f, round = 40f, opticalSize = 32f), fontWeight = if (boost > 0f) FontWeight.ExtraBold else FontWeight.Bold, fontSize = 32.sp, lineHeight = 40.sp),
    headlineMedium = TextStyle(fontFamily = gsFlex(weight = (780f + boost).coerceAtMost(1000f), width = 120f, round = 38f, opticalSize = 28f), fontWeight = if (boost > 0f) FontWeight.ExtraBold else FontWeight.Bold, fontSize = 28.sp, lineHeight = 36.sp),
    headlineSmall = TextStyle(fontFamily = gsFlex(weight = (760f + boost).coerceAtMost(1000f), width = 116f, round = 36f, opticalSize = 24f), fontWeight = if (boost > 0f) FontWeight.ExtraBold else FontWeight.Bold, fontSize = 24.sp, lineHeight = 32.sp),
    titleLarge = TextStyle(fontFamily = gsFlex(weight = (640f + boost).coerceAtMost(1000f), width = 110f, round = 30f, opticalSize = 22f), fontWeight = if (boost > 0f) FontWeight.Bold else FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 28.sp),
    titleMedium = TextStyle(fontFamily = gsFlex(weight = (600f + boost).coerceAtMost(1000f), width = 106f, round = 28f, opticalSize = 16f), fontWeight = if (boost > 0f) FontWeight.Bold else FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 24.sp),
    titleSmall = TextStyle(fontFamily = gsFlex(weight = (580f + boost).coerceAtMost(1000f), width = 105f, round = 26f, opticalSize = 14f), fontWeight = if (boost > 0f) FontWeight.SemiBold else FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = gsFlex(weight = (440f + boost).coerceAtMost(1000f), width = 102f, round = 18f, opticalSize = 16f), fontWeight = if (boost > 0f) FontWeight.Medium else FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = gsFlex(weight = (430f + boost).coerceAtMost(1000f), width = 102f, round = 18f, opticalSize = 15f), fontWeight = if (boost > 0f) FontWeight.Medium else FontWeight.Normal, fontSize = 15.sp, lineHeight = 22.sp),
    bodySmall = TextStyle(fontFamily = gsFlex(weight = (420f + boost).coerceAtMost(1000f), width = 100f, round = 16f, opticalSize = 13f), fontWeight = if (boost > 0f) FontWeight.Medium else FontWeight.Normal, fontSize = 13.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontFamily = gsFlex(weight = (680f + boost).coerceAtMost(1000f), width = 108f, round = 46f, opticalSize = 14f), fontWeight = if (boost > 0f) FontWeight.ExtraBold else FontWeight.Bold, fontSize = 14.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontFamily = gsFlex(weight = (660f + boost).coerceAtMost(1000f), width = 108f, round = 44f, opticalSize = 12f), fontWeight = if (boost > 0f) FontWeight.Bold else FontWeight.SemiBold, fontSize = 12.sp, lineHeight = 16.sp),
    labelSmall = TextStyle(fontFamily = gsFlex(weight = (660f + boost).coerceAtMost(1000f), width = 108f, round = 44f, opticalSize = 11f), fontWeight = if (boost > 0f) FontWeight.Bold else FontWeight.SemiBold, fontSize = 11.sp, lineHeight = 16.sp),
)

const val REGULAR_FONT_TRIM = -60f
val LastWaveTypography = lastWaveTypography(REGULAR_FONT_TRIM)
val LastWaveBoldTypography = lastWaveTypography(BOLD_FONT_BOOST)
val LastWaveThinTypography = LastWaveTypography
val HarmonixBoldTypography = LastWaveBoldTypography

val SystemTypography = Typography(
    displayLarge = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Normal, fontSize = 57.sp, lineHeight = 64.sp),
    displayMedium = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Normal, fontSize = 45.sp, lineHeight = 52.sp),
    displaySmall = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Normal, fontSize = 36.sp, lineHeight = 44.sp),
    headlineLarge = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Bold, fontSize = 32.sp, lineHeight = 40.sp),
    headlineMedium = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 36.sp),
    headlineSmall = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold, fontSize = 24.sp, lineHeight = 32.sp),
    titleLarge = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Medium, fontSize = 22.sp, lineHeight = 28.sp),
    titleMedium = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Medium, fontSize = 16.sp, lineHeight = 24.sp),
    titleSmall = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 22.sp),
    bodySmall = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
    labelSmall = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 16.sp),
)

val SystemBoldTypography = Typography(
    displayLarge = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Bold, fontSize = 57.sp, lineHeight = 64.sp),
    displayMedium = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Bold, fontSize = 45.sp, lineHeight = 52.sp),
    displaySmall = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Bold, fontSize = 36.sp, lineHeight = 44.sp),
    headlineLarge = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.ExtraBold, fontSize = 32.sp, lineHeight = 40.sp),
    headlineMedium = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.ExtraBold, fontSize = 28.sp, lineHeight = 36.sp),
    headlineSmall = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 32.sp),
    titleLarge = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 28.sp),
    titleMedium = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 24.sp),
    titleSmall = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Medium, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Medium, fontSize = 15.sp, lineHeight = 22.sp),
    bodySmall = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Bold, fontSize = 14.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Bold, fontSize = 12.sp, lineHeight = 16.sp),
    labelSmall = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Bold, fontSize = 11.sp, lineHeight = 16.sp),
)
