package com.koreansignswipe.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Design tokens: the white/light-grey ground of `bf01385` with the blue accent chosen on 2026-10-25.
 * Screens read colors, shapes and sizes only from here. Blue has three steps (buttons darkest, progress
 * and the active tab in the middle, accent text lightest) and navy only on Continue learning. Left/REVIEW
 * is always rose, right/KNOWN always sage, orange is reserved for the study streak.
 */
@Immutable
data class SignSwipeColors(
    val bg: Color = Color(0xFFFFFFFF),
    /** `--card`: light-grey card ground. */
    val surface: Color = Color(0xFFF5F6F8),
    /** `--card-2` / `--line`. */
    val lineSoft: Color = Color(0xFFECEEF1),
    val line: Color = Color(0xFFECEEF1),
    /** `--back`: photo placeholder and inactive dots. */
    val back: Color = Color(0xFFDFE2E6),
    val border: Color = Color(0xFFDFE2E6),
    /** White chips and buttons that sit on a photo or a grey card. */
    val raised: Color = Color(0xFFFFFFFF),
    val ink: Color = Color(0xFF22262D),
    val text2: Color = Color(0xFF4A5059),
    val muted: Color = Color(0xFF6B7079),
    val faint: Color = Color(0xFF7D838C),
    /** `.primary` and every main action. */
    val accent: Color = Color(0xFF2F6FEB),
    /** Session/quiz progress and today's meter. */
    val accentMid: Color = Color(0xFF4C86F0),
    /** The active bottom tab. */
    val accentTab: Color = Color(0xFF2F6FEB),
    /** Accent text and icons on white or light blue (links, "N to go", the brand mark). */
    val accentInk: Color = Color(0xFF2563D9),
    /** The coloured word of the greeting. */
    val accentText: Color = Color(0xFF2F6FEB),
    val accentSoft: Color = Color(0xFFEEF4FF),
    /** The Continue/Start learning card. */
    val accentCard: Color = Color(0xFFEAF1FE),
    val accentCardInk: Color = Color(0xFF13306B),
    val accentCardText: Color = Color(0xFF4A5F86),
    /** Only the Continue learning play disc and the chosen category chip. */
    val navy: Color = Color(0xFF1F5BD8),
    /** Review / All signs tiles: neutral grey, so the learn card leads. */
    val tile: Color = Color(0xFFF6F7F9),
    val tileIcon: Color = Color(0xFFE9EBEF),
    val tileIconInk: Color = Color(0xFF5A606B),
    val known: Color = Color(0xFF6A9E84),
    val knownInk: Color = Color(0xFF3F7360),
    val knownSoft: Color = Color(0xFFE6F1EB),
    /** Text on [knownSoft] notices and quiz feedback (4.5:1). */
    val knownDeep: Color = Color(0xFF36624F),
    val knownFeedback: Color = Color(0xFFEEF5F1),
    val review: Color = Color(0xFFC26F78),
    val reviewInk: Color = Color(0xFF9E4F59),
    val reviewSoft: Color = Color(0xFFF7E7E9),
    /** Text on [reviewSoft] (stats, the review answer button). */
    val reviewDeep: Color = Color(0xFF8A4552),
    val reviewFeedback: Color = Color(0xFFF6F2F2),
    val reviewFeedbackInk: Color = Color(0xFF6B4A4F),
    val streak: Color = Color(0xFFC66A3D),
    val streakStrong: Color = Color(0xFFB65B36),
    val streakSoft: Color = Color(0xFFF3CDB4),
    val streakBg: Color = Color(0xFFFBEFE7),
    val streakInk: Color = Color(0xFF8A3A14),
    val errorInk: Color = Color(0xFF7A4650),
    val scrim: Color = Color(0x6622262D),
    /** `.check-toast .text-btn`: "I didn't know" on the dark check. */
    val checkAction: Color = Color(0xFFF2BFC6),
    /**
     * Feature hues (2026-10-28): each feature keeps one soft fill and one ink wherever it appears, so a screen
     * reads as "the quiz" or "missions" by colour as well as by words. Used on icon tiles, chips and status
     * discs, never as large backgrounds.
     */
    val interpretHue: Hue = Hue(Color(0xFFDDF5EF), Color(0xFF0F7A66)),
    val missionHue: Hue = Hue(Color(0xFFFFF0D6), Color(0xFFA3620A)),
    /** The mission card's closing request, darker than [missionHue] ink so body-size text keeps 4.5:1 on its soft fill. */
    val missionDeep: Color = Color(0xFF7A4A08),
    val quizHue: Hue = Hue(Color(0xFFEFEBFD), Color(0xFF6145CC)),
    val reviewHue: Hue = Hue(Color(0xFFF7E7E9), Color(0xFFA9505B)),
    val browseHue: Hue = Hue(Color(0xFFEAF1FE), Color(0xFF2563D9)),
    val settingsHue: Hue = Hue(Color(0xFFEDEFF2), Color(0xFF4A5059)),
)

/** A feature's soft fill and the ink drawn on it (icons, chip text): at least 4.5:1. */
@Immutable
data class Hue(val soft: Color, val ink: Color)

@Immutable
data class SignSwipeShapes(
    /** `--radius` 22px. */
    val card: Shape = RoundedCornerShape(22.dp),
    /** The learning photo card and its back cards (24px). */
    val deck: Shape = RoundedCornerShape(24.dp),
    val banner: Shape = RoundedCornerShape(18.dp),
    /** Primary/secondary buttons, notices and guide cards (16px). */
    val notice: Shape = RoundedCornerShape(16.dp),
    /** Chips on photos and status chips (10px). */
    val tag: Shape = RoundedCornerShape(10.dp),
    val pill: Shape = RoundedCornerShape(percent = 50),
    val round: Shape = CircleShape,
)

/** Touch and layout sizes shared by every screen. */
object SignSwipeSizes {
    @Composable @ReadOnlyComposable
    private fun narrow() = LocalConfiguration.current.screenWidthDp < NARROW_SCREEN_DP
    private const val NARROW_SCREEN_DP = 350

    val roundButton = 68.dp
    val roundIcon = 26.dp
    val guideIcon = 34.dp
    val primaryButton = 56.dp
    val minTouch = 48.dp
    val tabBar = 54.dp
    val appBar = 54.dp
    val icon = 20.dp
    /** 20dp, or 16dp on screens narrower than 350dp (the prototype's `max-width: 350px` rule). */
    val screenPadding: Dp @Composable @ReadOnlyComposable get() = if (narrow()) 16.dp else 20.dp
    val maxContentWidth = 500.dp
    /** The example card shrinks to fit the screen (`flex: 1; min-height: 180px`). */
    val examplePhotoMin = 180.dp
    val examplePhotoMax = 420.dp
    /** Space between the two round choices: 72dp, 40dp on a narrow screen. */
    val roundGap: Dp @Composable @ReadOnlyComposable get() = if (narrow()) 40.dp else 72.dp
    /** Chip side padding: 14dp, 12dp on a narrow screen. */
    val chipPadding: Dp @Composable @ReadOnlyComposable get() = if (narrow()) 12.dp else 14.dp
    /** The Korean word on the answer: 42sp, 34sp on a narrow screen. */
    val answerWord: TextUnit @Composable @ReadOnlyComposable get() = if (narrow()) 34.sp else 42.sp
    /** Week-strip day dot: 32dp, 28dp on a narrow screen. */
    val dayDot: Dp @Composable @ReadOnlyComposable get() = if (narrow()) 28.dp else 32.dp
    val deckMinHeight = 160.dp
    /** Answer photo: `clamp(140px, 26svh, 210px)`. */
    val answerPhotoMin = 140.dp
    val answerPhotoMax = 210.dp
    const val ANSWER_PHOTO_SCREEN_SHARE = 0.26f
}

private val Sans = FontFamily.SansSerif

/**
 * Japanese wraps between phrases (文節), not inside a word such as ホーム|に戻る (LOC-13). Only ja/ko text is
 * affected and only from Android 13; older devices keep character wrapping.
 */
private val Base = TextStyle(fontFamily = Sans, lineBreak = LineBreak.Simple.copy(wordBreak = LineBreak.WordBreak.Phrase))

/** Plain sans type scale of the prototype; no serif display face. */
private val Type = Typography(
    headlineMedium = Base.copy(fontWeight = FontWeight.ExtraBold, fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = (-0.6).sp),
    titleLarge = Base.copy(fontWeight = FontWeight.Bold, fontSize = 18.sp, lineHeight = 24.sp),
    titleMedium = Base.copy(fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp),
    /** `.question` 19px bold. */
    headlineSmall = Base.copy(fontWeight = FontWeight.Bold, fontSize = 19.sp, lineHeight = 25.sp),
    titleSmall = Base.copy(fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp),
    bodyLarge = Base.copy(fontSize = 15.sp, lineHeight = 22.sp),
    bodyMedium = Base.copy(fontSize = 14.sp, lineHeight = 21.sp),
    bodySmall = Base.copy(fontSize = 12.sp, lineHeight = 18.sp),
    labelLarge = Base.copy(fontWeight = FontWeight.Bold, fontSize = 15.sp, lineHeight = 20.sp),
    labelMedium = Base.copy(fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 18.sp),
    displayLarge = Base.copy(fontWeight = FontWeight.Bold, fontSize = 42.sp, lineHeight = 48.sp),
    displayMedium = Base.copy(fontWeight = FontWeight.Bold, fontSize = 30.sp, lineHeight = 35.sp),
    displaySmall = Base.copy(fontWeight = FontWeight.ExtraBold, fontSize = 30.sp, lineHeight = 34.sp),
    labelSmall = Base.copy(fontWeight = FontWeight.Bold, fontSize = 11.sp, lineHeight = 14.sp),
)

private val LocalColors = staticCompositionLocalOf { SignSwipeColors() }
private val LocalShapes = staticCompositionLocalOf { SignSwipeShapes() }

object SignSwipeTheme {
    val colors: SignSwipeColors @Composable get() = LocalColors.current
    val shapes: SignSwipeShapes @Composable get() = LocalShapes.current
}

/** The prototype's soft card shadow (`--shadow` / `--shadow-soft`). */
fun Modifier.cardShadow(shape: Shape, colors: SignSwipeColors, elevation: Dp = 12.dp): Modifier =
    shadow(elevation, shape, clip = false, ambientColor = colors.ink.copy(alpha = 0.12f), spotColor = colors.ink.copy(alpha = 0.12f))

@Composable
fun SignSwipeTheme(content: @Composable () -> Unit) {
    val colors = SignSwipeColors()
    val scheme = lightColorScheme(
        primary = colors.accent, onPrimary = colors.raised,
        secondary = colors.known, onSecondary = colors.bg,
        error = colors.review, onError = colors.surface,
        background = colors.bg, onBackground = colors.ink,
        surface = colors.bg, onSurface = colors.ink,
        surfaceVariant = colors.lineSoft, onSurfaceVariant = colors.muted,
        outline = colors.border, scrim = colors.scrim,
    )
    CompositionLocalProvider(LocalColors provides colors, LocalShapes provides SignSwipeShapes()) {
        MaterialTheme(colorScheme = scheme, typography = Type, content = content)
    }
}
