package com.koreansignswipe.data.credits

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Outside Room and learning-reset directories: only uninstall/app-data removal resets this ID. */
class InstallationIdStore(private val filesDir: File) {
    suspend fun read(): String = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val file = File(filesDir, "installation-id-v1")
            if (file.exists()) {
                val saved = file.readText(Charsets.UTF_8).trim()
                if (!UUID_V4.matches(saved)) throw IOException("Invalid installation identity")
                return@synchronized saved
            }
            if (!filesDir.isDirectory && !filesDir.mkdirs()) throw IOException("Identity storage unavailable")
            val id = UUID.randomUUID().toString()
            val temporary = File.createTempFile("installation-", ".tmp", filesDir)
            try {
                FileOutputStream(temporary).use { output ->
                    output.write(id.toByteArray(Charsets.UTF_8))
                    output.fd.sync()
                }
                if (!temporary.renameTo(file)) throw IOException("Identity storage failed")
            } finally {
                temporary.delete()
            }
            id
        }
    }

    private companion object {
        val lock = Any()
        val UUID_V4 = Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-4[0-9a-fA-F]{3}-[89aAbB][0-9a-fA-F]{3}-[0-9a-fA-F]{12}")
    }
}
