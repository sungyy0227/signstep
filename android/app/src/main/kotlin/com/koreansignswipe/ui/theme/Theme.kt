package com.koreansignswipe.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Warm palette of the HTML prototype (`:root` in src/styles.css, commit 98b5114). Screens read colors,
 * shapes and sizes only from here: left/REVIEW is always orange and right/KNOWN always green.
 */
@Immutable
data class SignSwipeColors(
    val bg: Color = Color(0xFFFBF7F0),
    val surface: Color = Color(0xFFFFFFFF),
    val ink: Color = Color(0xFF23201B),
    val text2: Color = Color(0xFF4A453E),
    val muted: Color = Color(0xFF625C53),
    val line: Color = Color(0xFFE8E1D6),
    val lineSoft: Color = Color(0xFFEFE8DC),
    val border: Color = Color(0xFFD6CDBF),
    val back: Color = Color(0xFFECE5DA),
    val known: Color = Color(0xFF1F6B55),
    val knownSoft: Color = Color(0xFFDCEFE6),
    val knownInk: Color = Color(0xFF1A5C49),
    val review: Color = Color(0xFFC9471F),
    val reviewInk: Color = Color(0xFFA63A17),
    val reviewSoft: Color = Color(0xFFFBE3D9),
    val errorInk: Color = Color(0xFF7D2C12),
    val scrim: Color = Color(0x6623201B),
)

@Immutable
data class SignSwipeShapes(
    val card: Shape = RoundedCornerShape(22.dp),
    val banner: Shape = RoundedCornerShape(18.dp),
    val notice: Shape = RoundedCornerShape(16.dp),
    val tag: Shape = RoundedCornerShape(8.dp),
    val pill: Shape = RoundedCornerShape(percent = 50),
    val round: Shape = CircleShape,
)

/** Touch and layout sizes shared by every screen. */
object SignSwipeSizes {
    val roundButton = 68.dp
    val roundIcon = 28.dp
    val guideIcon = 52.dp
    val primaryButton = 54.dp
    val minTouch = 48.dp
    val tabBar = 54.dp
    val appBar = 54.dp
    val icon = 20.dp
    val screenPadding = 20.dp
    val maxContentWidth = 500.dp
    /** Mobile rule of the prototype: `clamp(170px, 30svh, 280px)`. */
    val categoryPhotoMin = 170.dp
    val categoryPhotoMax = 280.dp
    const val CATEGORY_PHOTO_SCREEN_SHARE = 0.30f
    /** The example card shrinks to fit the screen (`flex: 1; min-height: 200px`). */
    val examplePhotoMin = 200.dp
    val examplePhotoMax = 420.dp
    val barHeight = 6.dp
    val roundGap = 72.dp
    val deckMinHeight = 160.dp
    val ring = 88.dp
    /** Answer sheet photo: `clamp(120px, 24svh, 210px)`. */
    val answerPhotoMin = 120.dp
    val answerPhotoMax = 210.dp
    const val ANSWER_PHOTO_SCREEN_SHARE = 0.24f
}

private val Sans = FontFamily.SansSerif

/** Plain sans type scale of the prototype; no serif display face. */
private val Type = Typography(
    headlineMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.ExtraBold, fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = (-0.6).sp),
    titleLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 18.sp, lineHeight = 24.sp),
    titleMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp),
    titleSmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = Sans, fontSize = 15.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontFamily = Sans, fontSize = 14.sp, lineHeight = 21.sp),
    bodySmall = TextStyle(fontFamily = Sans, fontSize = 12.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 15.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 18.sp),
    displayMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 38.sp, lineHeight = 42.sp),
    displaySmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.ExtraBold, fontSize = 30.sp, lineHeight = 34.sp),
    headlineSmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.ExtraBold, fontSize = 26.sp, lineHeight = 32.sp, letterSpacing = (-0.6).sp),
    labelSmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 11.sp, lineHeight = 14.sp),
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
        primary = colors.ink, onPrimary = colors.bg,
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
