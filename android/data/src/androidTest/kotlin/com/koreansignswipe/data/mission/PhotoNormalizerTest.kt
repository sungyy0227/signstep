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
}
