package com.koreansignswipe.data.mission

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import androidx.exifinterface.media.ExifInterface
import com.koreansignswipe.domain.port.MissionPhotoPort
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

class PhotoNormalizer(private val context: Context) : MissionPhotoPort {
    private val generation = AtomicLong()
    private val fileLock = Any()

    fun fileFor(key: String): File {
        require(Regex("[0-9a-f-]{36}").matches(key))
        return File(context.cacheDir, "missions/$key.jpg")
    }

    override suspend fun create(): String =
        withContext(Dispatchers.IO) {
            val key = UUID.randomUUID().toString()
            fileFor(key).apply {
                parentFile!!.mkdirs()
                createNewFile()
            }
            key
        }

    override suspend fun normalize(key: String): ByteArray =
        withContext(Dispatchers.IO) {
            val expectedGeneration = generation.get()
            val file = fileFor(key)
            require(file.length() in 1..30L * 1024 * 1024)
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, options)
            require(options.outWidth in 1..20000 && options.outHeight in 1..20000)
            require(options.outWidth.toLong() * options.outHeight <= 100_000_000)
            var sample = 1
            while (maxOf(options.outWidth, options.outHeight) / sample > 2560) sample *= 2
            val decoded =
                requireNotNull(
                    BitmapFactory.decodeFile(
                        file.path,
                        BitmapFactory.Options().apply {
                            inSampleSize = sample
                            inPreferredConfig = Bitmap.Config.ARGB_8888
                        },
                    )
                )
            val bitmaps = mutableSetOf(decoded)
            try {
                val orientation =
                    ExifInterface(file).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)
                val matrix =
                    Matrix().apply {
                        when (orientation) {
                            2 -> setScale(-1f, 1f)
                            3 -> setRotate(180f)
                            4 -> setScale(1f, -1f)
                            5 -> {
                                setRotate(90f)
                                postScale(-1f, 1f)
                            }
                            6 -> setRotate(90f)
                            7 -> {
                                setRotate(90f)
                                postScale(1f, -1f)
                            }
                            8 -> setRotate(270f)
                        }
                    }
                val oriented =
                    Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
                        .also { bitmaps += it }
                val scale = minOf(1.0, 1280.0 / maxOf(oriented.width, oriented.height))
                val scaled =
                    Bitmap.createScaledBitmap(
                            oriented,
                            (oriented.width * scale).toInt().coerceAtLeast(1),
                            (oriented.height * scale).toInt().coerceAtLeast(1),
                            true,
                        )
                        .also { bitmaps += it }
                val result =
                    Bitmap.createBitmap(
                            maxOf(280, scaled.width),
                            maxOf(280, scaled.height),
                            Bitmap.Config.ARGB_8888,
                        )
                        .also { bitmaps += it }
                Canvas(result).apply {
                    drawColor(Color.WHITE)
                    drawBitmap(
                        scaled,
                        (result.width - scaled.width) / 2f,
                        (result.height - scaled.height) / 2f,
                        null,
                    )
                }
                val bytes =
                    JpegMetadata.strip(
                        ByteArrayOutputStream()
                            .apply { check(result.compress(Bitmap.CompressFormat.JPEG, 90, this)) }
                            .toByteArray()
                    )
                require(bytes.size <= 2 * 1024 * 1024)
                coroutineContext.ensureActive()
                synchronized(fileLock) {
                    check(generation.get() == expectedGeneration)
                    val temp = File(file.parentFile, "$key.tmp")
                    temp.writeBytes(bytes)
                    check(temp.renameTo(file))
                }
                bytes
            } finally {
                bitmaps.forEach { it.recycle() }
            }
        }

    override suspend fun read(key: String): ByteArray =
        withContext(Dispatchers.IO) {
            val file = fileFor(key)
            require(file.length() in 1..2L * 1024 * 1024)
            file.readBytes()
        }

    override suspend fun delete(key: String) {
        withContext(Dispatchers.IO) {
            fileFor(key).delete()
            File(fileFor(key).parentFile, "$key.tmp").delete()
        }
    }

    override suspend fun prune() {
        withContext(Dispatchers.IO) {
            val cutoff = System.currentTimeMillis() - 86400000
            File(context.cacheDir, "missions")
                .listFiles()
                ?.filter { it.isFile && it.lastModified() < cutoff }
                ?.forEach { it.delete() }
        }
    }

    override suspend fun clearAll() {
        withContext(Dispatchers.IO) {
            synchronized(fileLock) {
                generation.incrementAndGet()
                File(context.cacheDir, "missions")
                    .listFiles()
                    ?.filter { it.isFile }
                    ?.forEach { it.delete() }
            }
        }
    }
}
