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
    /** Feature and row icons (2026-10-28), drawn in the same 24px stroke style. */
    val camera = icon("camera", "M4 8h3l2-3h6l2 3h3v11H4zM12 10.5a3.5 3.5 0 1 0 0 7 3.5 3.5 0 0 0 0-7")
    val flag = icon("flag", "M5 21V4M5 4h12l-2.5 4L17 12H5")
    /** A viewfinder: the remaining AI scans, read as a usage count rather than points. */
    val scan = icon("scan", "M4 8V5.5A1.5 1.5 0 0 1 5.5 4H8M16 4h2.5A1.5 1.5 0 0 1 20 5.5V8M20 16v2.5a1.5 1.5 0 0 1-1.5 1.5H16M8 20H5.5A1.5 1.5 0 0 1 4 18.5V16M4 12h16")
    val clock = icon("clock", "M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18M12 7.5V12l3 2")
    val bulb = icon("bulb", "M9 18h6M10 21h4M12 3a6 6 0 0 0-3.5 10.9c.6.5 1 1.2 1 2.1h5c0-.9.4-1.6 1-2.1A6 6 0 0 0 12 3")
    val shuffle = icon("shuffle", "M3 7h3c4.5 0 7.5 10 12 10h3m0 0-3-3m3 3-3 3M3 17h3c1.5 0 2.7-1.1 3.7-2.7M21 7h-3c-1.5 0-2.7 1.1-3.7 2.7M21 7l-3-3m3 3-3 3")
    val target = icon("target", "M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18M12 7.5a4.5 4.5 0 1 0 0 9 4.5 4.5 0 0 0 0-9M12 11.2a.8.8 0 1 0 0 1.6.8.8 0 0 0 0-1.6")
    val folder = icon("folder", "M3 6.5A1.5 1.5 0 0 1 4.5 5H9l2 2.5h8.5A1.5 1.5 0 0 1 21 9v9.5a1.5 1.5 0 0 1-1.5 1.5h-15A1.5 1.5 0 0 1 3 18.5z")
    val globe = icon("globe", "M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18M3 12h18M12 3c3 3.5 3 14.5 0 18M12 3c-3 3.5-3 14.5 0 18")
    val checkCircle = icon("check-circle", "M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18M8 12.5l2.8 2.8L16.5 9.5")
    val help = icon("help", "M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18M9.6 9.4a2.5 2.5 0 1 1 3.4 2.4c-.6.3-1 .8-1 1.5v.4M12 16.8v.2")
    val store = icon("store", "M4 9l1.5-5h13L20 9M4 9h16M4 9a2.7 2.7 0 0 0 5.3 0 2.7 2.7 0 0 0 5.4 0A2.7 2.7 0 0 0 20 9M5.5 11.5V20h13v-8.5M10 20v-5h4v5")
    val cup = icon("cup", "M5 9h11v5a5 5 0 0 1-5 5h-1a5 5 0 0 1-5-5zM16 10.5h1.5a2.5 2.5 0 0 1 0 5H16M8.5 3.5v2.5M11.5 3.5v2.5")
    val bread = icon("bread", "M6 20v-8.5a4 4 0 1 1 2.5-7.3h7a4 4 0 1 1 2.5 7.3V20zM10 10v6M14 10v6")
    val grill = icon("grill", "M4 11h16M6 11l1.5 8h9l1.5-8M9 7.5c0-1.5 1.5-1.5 1.5-3M13.5 7.5c0-1.5 1.5-1.5 1.5-3")
    val pill = icon("pill", "M10.2 4.8a5 5 0 0 1 7 7l-5.4 5.4a5 5 0 0 1-7-7zM7.5 7.5l9 9")
    val hanbok = icon("hanbok", "M8.5 3 4 6.5l2 4 2-1.2V21h8V9.3l2 1.2 2-4L15.5 3c-.6 1.6-2 2.6-3.5 2.6S9.1 4.6 8.5 3M12 5.6 9.5 12h5z")
    val utensils = icon("utensils", "M7 3v7M5 3v4.5a2 2 0 0 0 4 0V3M7 10v11M17 21V3c-2 0-3.2 2.6-3.2 6.5V13H17")
    val basket = icon("basket", "M3 9.5h18l-1.8 10H4.8zM8 9.5l3-5.5M16 9.5l-3-5.5M9 13v3M15 13v3")
    val meat = icon("meat", "M14.5 4a5.5 5.5 0 0 1 4.3 8.9l-5.6 5.6a3 3 0 0 1-4.2 0l-.6.6a2 2 0 1 1-2.9-2.9l.6-.6a3 3 0 0 1 0-4.2l5.6-5.6A5.5 5.5 0 0 1 14.5 4z")
    val settings = icon("settings", "M12 8a4 4 0 1 0 0 8 4 4 0 0 0 0-8M12 2v3m0 14v3M2 12h3m14 0h3M5 5l2 2m10 10 2 2M5 19l2-2M17 7l2-2")

    private fun icon(name: String, path: String, stroke: Float = 1.9f): ImageVector = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).addPath(
        pathData = PathParser().parsePathString(path).toNodes(),
        stroke = SolidColor(Color.Black), // tinted by the caller
        strokeLineWidth = stroke, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
    ).build()
}
