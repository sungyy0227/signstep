package com.koreansignswipe.data.catalog

import android.content.res.AssetManager
import java.io.FileNotFoundException
import java.io.InputStream

/** APK assets; a missing path is null, other I/O errors propagate. */
class AndroidAssetSource(private val assets: AssetManager) : AssetSource {
    override fun open(path: String): InputStream? = try {
        assets.open(path)
    } catch (_: FileNotFoundException) {
        null
    }
}
