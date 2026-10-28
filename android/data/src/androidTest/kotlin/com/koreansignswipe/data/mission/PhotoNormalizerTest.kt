package com.koreansignswipe.data.mission

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.exifinterface.media.ExifInterface
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhotoNormalizerTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun allExifOrientationsAreAppliedAndMetadataRemoved() = runBlocking {
        val port = PhotoNormalizer(context)
        for (orientation in 1..8) {
            val key = port.create()
            val source = Bitmap.createBitmap(640, 400, Bitmap.Config.ARGB_8888)
            source.eraseColor(Color.BLUE)
            for (x in 0 until 320) for (y in 0 until 200) source.setPixel(x, y, Color.RED)
            port.fileFor(key).outputStream().use {
                source.compress(Bitmap.CompressFormat.JPEG, 95, it)
            }
            source.recycle()
            ExifInterface(port.fileFor(key)).apply {
                setAttribute(ExifInterface.TAG_ORIENTATION, orientation.toString())
                setAttribute(ExifInterface.TAG_MAKE, "private-camera")
                saveAttributes()
            }
            val bytes = port.normalize(key)
            val result = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            assertEquals(if (orientation >= 5) 400 else 640, result.width)
            assertEquals(if (orientation >= 5) 640 else 400, result.height)
            val corner =
                when (orientation) {
                    1,
                    5 -> 0
                    2,
                    6 -> 1
                    3,
                    7 -> 2
                    else -> 3
                }
            val x = if (corner == 1 || corner == 2) result.width - 40 else 40
            val y = if (corner >= 2) result.height - 40 else 40
            assertTrue("orientation $orientation", Color.red(result.getPixel(x, y)) > 200)
            assertNull(ExifInterface(port.fileFor(key)).getAttribute(ExifInterface.TAG_MAKE))
            result.recycle()
            port.delete(key)
            assertFalse(port.fileFor(key).exists())
        }
    }

    @Test
    fun longestEdgePaddingAndByteLimit() = runBlocking {
        val port = PhotoNormalizer(context)
        val key = port.create()
        val source = Bitmap.createBitmap(4000, 400, Bitmap.Config.ARGB_8888)
        source.eraseColor(Color.GREEN)
        port.fileFor(key).outputStream().use { source.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        source.recycle()
        val bytes = port.normalize(key)
        val result = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        assertEquals(1280, result.width)
        assertEquals(280, result.height)
        assertTrue(bytes.size <= 2 * 1024 * 1024)
        result.recycle()
        port.delete(key)
    }

    @Test
    fun invalidFileAndEscapingPathAreRejected() = runBlocking {
        val port = PhotoNormalizer(context)
        val key = port.create()
        port.fileFor(key).writeText("broken")
        assertTrue(runCatching { port.normalize(key) }.isFailure)
        assertTrue(runCatching { port.fileFor("../outside") }.isFailure)
        port.delete(key)
    }

    /**
     * The Worker accepts only what its validateJpeg accepts (FM-04): baseline frame, 280..1280 px, and no APP1..APP15
     * or COM segment. Phone photos are often Display P3; newer encoders may add a colour profile segment.
     */
    @Test
    fun outputPassesTheServerJpegRules() = runBlocking {
        val port = PhotoNormalizer(context)
        val key = port.create()
        val space = android.graphics.ColorSpace.get(android.graphics.ColorSpace.Named.DISPLAY_P3)
        val source = Bitmap.createBitmap(3000, 4000, Bitmap.Config.ARGB_8888, true, space)
        source.eraseColor(Color.rgb(200, 80, 40))
        port.fileFor(key).outputStream().use { source.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        source.recycle()
        val bytes = port.normalize(key)
        assertEquals(emptyList<String>(), serverJpegProblems(bytes))
        assertEquals(emptyList<String>(), serverJpegProblems(port.read(key)))
        port.delete(key)
    }

    /** The Worker's structural JPEG rules (server/src/contract.ts validateJpeg), as a list of problems. */
    private fun serverJpegProblems(b: ByteArray): List<String> {
        val problems = mutableListOf<String>()
        fun u(i: Int) = b[i].toInt() and 0xFF
        if (b.size < 4 || u(0) != 0xFF || u(1) != 0xD8) return listOf("no SOI")
        var p = 2
        var frame = false
        while (p < b.size) {
            if (u(p++) != 0xFF) return problems + "marker expected at ${p - 1}"
            while (u(p) == 0xFF) p++
            val marker = u(p++)
            if (marker == 0xD9) return problems + listOfNotNull("no frame".takeIf { !frame })
            val len = (u(p) shl 8) or u(p + 1)
            if (marker in 0xE1..0xEF || marker == 0xFE) problems += "segment 0x%02X (%d bytes)".format(marker, len)
            if (marker in 0xC0..0xCF && marker !in listOf(0xC4, 0xC8, 0xCC)) {
                if (marker != 0xC0) problems += "not baseline: 0x%02X".format(marker)
                val h = (u(p + 3) shl 8) or u(p + 4)
                val w = (u(p + 5) shl 8) or u(p + 6)
                if (w !in 280..1280 || h !in 280..1280) problems += "size ${w}x$h"
                frame = true
            }
            if (marker == 0xDA) {
                p += len
                while (p < b.size) {
                    if (u(p) != 0xFF) { p++; continue }
                    val next = u(p + 1)
                    if (next == 0 || next in 0xD0..0xD7) { p += 2; continue }
                    break
                }
            } else p += len
        }
        return problems + "no EOI"
    }
}
