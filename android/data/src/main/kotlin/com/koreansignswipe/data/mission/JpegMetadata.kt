package com.koreansignswipe.data.mission

import java.io.ByteArrayOutputStream

/**
 * Removes APP1..APP15 and COM segments (EXIF, ICC colour profile, comments) from an encoded JPEG. Newer Android
 * encoders add an ICC profile even for sRGB output, which the Worker rejects as metadata (FM-04). The pixels are
 * already sRGB, so dropping the profile does not change colours. Everything from the scan on is copied as is.
 */
object JpegMetadata {
    fun strip(jpeg: ByteArray): ByteArray {
        fun u(i: Int) = jpeg[i].toInt() and 0xFF
        require(jpeg.size >= 4 && u(0) == 0xFF && u(1) == 0xD8)
        val out = ByteArrayOutputStream(jpeg.size).apply { write(jpeg, 0, 2) }
        var p = 2
        while (p < jpeg.size) {
            require(u(p) == 0xFF)
            var q = p + 1
            while (q < jpeg.size && u(q) == 0xFF) q++
            require(q + 2 < jpeg.size)
            val marker = u(q)
            val end = q + 1 + ((u(q + 1) shl 8) or u(q + 2))
            require(end <= jpeg.size)
            if (marker == 0xDA) {
                out.write(jpeg, p, jpeg.size - p)
                return out.toByteArray()
            }
            if (marker !in 0xE1..0xEF && marker != 0xFE) out.write(jpeg, p, end - p)
            p = end
        }
        throw IllegalArgumentException("no scan")
    }
}
