package com.koreansignswipe.platform.mission

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File

/**
 * Matches the data adapter's private temporary directory. No gallery access or CAMERA permission.
 */
class MissionCameraAccess(private val context: Context) {
    fun uri(key: String): Uri {
        require(Regex("[0-9a-f-]{36}").matches(key))
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.mission-files",
            File(context.cacheDir, "missions/$key.jpg"),
        )
    }
}
