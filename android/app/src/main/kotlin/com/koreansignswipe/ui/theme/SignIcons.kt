package com.koreansignswipe.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/** The prototype's 24×24 stroke icons (src/app.js `paths`), drawn with stroke 1.8 and round caps. */
object SignIcons {
    val back = icon("back", "m14 6-6 6 6 6")
    val check = icon("check", "m5 12 4 4L19 6")
    val play = icon("play", "M8 5v14l11-7z")
    val arrow = icon("arrow", "M5 12h14m-5-5 5 5-5 5")
    val close = icon("close", "m6 6 12 12M18 6 6 18")
    val settings = icon("settings", "M12 8a4 4 0 1 0 0 8 4 4 0 0 0 0-8M12 2v3m0 14v3M2 12h3m14 0h3M5 5l2 2m10 10 2 2M5 19l2-2M17 7l2-2")

    private fun icon(name: String, path: String): ImageVector = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).addPath(
        pathData = PathParser().parsePathString(path).toNodes(),
        stroke = SolidColor(Color.Black), // tinted by the caller
        strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
    ).build()
}
