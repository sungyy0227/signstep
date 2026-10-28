package com.koreansignswipe.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/** The prototype's 24×24 stroke icons (src/app.js `paths`): stroke 1.9, or 2.6 on round answer buttons. */
object SignIcons {
    val back = icon("back", "m14 6-6 6 6 6")
    val check = icon("check", "m5 12 4 4L19 6")
    /** `.play .icon`: filled, no stroke. */
    val play = ImageVector.Builder("play", 24.dp, 24.dp, 24f, 24f)
        .addPath(pathData = PathParser().parsePathString("M8 5v14l11-7z").toNodes(), fill = SolidColor(Color.Black)).build()
    val arrow = icon("arrow", "M5 12h14m-5-5 5 5-5 5")
    val close = icon("close", "m6 6 12 12M18 6 6 18")
    val repeat = icon("repeat", "M4 10a8 8 0 1 1 1 8M4 4v6h6")
    val home = icon("home", "m3 10 9-7 9 7v10h-6v-7H9v7H3z")
    val expand = icon("expand", "M8 3H3v5m13-5h5v5M3 16v5h5m13-5v5h-5")
    val plus = icon("plus", "M12 5v14M5 12h14")
    val minus = icon("minus", "M5 12h14")
    val book = icon("book", "M4 4h6l2 2 2-2h6v15h-6l-2 2-2-2H4zM12 6v15")
    val spark = icon("spark", "m12 2 3 7 7 3-7 3-3 7-3-7-7-3 7-3z")
    val chev = icon("chev", "m9 6 6 6-6 6")
    val eye = icon("eye", "M2 12s4-7 10-7 10 7 10 7-4 7-10 7S2 12 2 12zM12 9a3 3 0 1 0 0 6 3 3 0 0 0 0-6")
    val speaker = icon("speaker", "M4 9h4l5-4v14l-5-4H4zM16 8a6 6 0 0 1 0 8M19 5a10 10 0 0 1 0 14")
    /** `.round-btn .icon` / `.guide-icon .icon` use a heavier stroke. */
    val closeBold = icon("close-bold", "m6 6 12 12M18 6 6 18", 2.6f)
    val checkBold = icon("check-bold", "m5 12 4 4L19 6", 2.6f)
    val trash = icon("trash", "M4 7h16M10 11v6m4-6v6M6 7l1 13h10l1-13M9 7V4h6v3")
    val settings = icon("settings", "M12 8a4 4 0 1 0 0 8 4 4 0 0 0 0-8M12 2v3m0 14v3M2 12h3m14 0h3M5 5l2 2m10 10 2 2M5 19l2-2M17 7l2-2")

    private fun icon(name: String, path: String, stroke: Float = 1.9f): ImageVector = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).addPath(
        pathData = PathParser().parsePathString(path).toNodes(),
        stroke = SolidColor(Color.Black), // tinted by the caller
        strokeLineWidth = stroke, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
    ).build()
}
