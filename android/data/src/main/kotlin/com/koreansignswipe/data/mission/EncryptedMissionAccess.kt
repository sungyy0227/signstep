package com.koreansignswipe.data.mission

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.koreansignswipe.domain.port.MissionAccessPort
import com.koreansignswipe.domain.port.MissionAttemptStore
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class EncryptedMissionAccess(private val context: Context, private val store: MissionAttemptStore) :
    MissionAccessPort {
    private val lock = Mutex()
    // Opened on first use, inside Dispatchers.IO: Hilt builds this on the main thread when home first draws.
    private val preferences by lazy { context.getSharedPreferences("mission-access", Context.MODE_PRIVATE) }

    private fun key(): SecretKey {
        val keys = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keys.getKey("mission-access-v1", null) as? SecretKey)?.let {
            return it
        }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            .apply {
                init(
                    KeyGenParameterSpec.Builder(
                            "mission-access-v1",
                            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                        )
                        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                        .build()
                )
            }
            .generateKey()
    }

    override suspend fun read(): String =
        withContext(Dispatchers.IO) {
            lock.withLock {
                val epoch = store.generation()
                if (preferences.getLong("epoch", -1) != epoch) {
                    preferences.edit().clear().commit()
                    return@withLock ""
                }
                try {
                    val stored = preferences.getString("cipher", null) ?: return@withLock ""
                    val parts = stored.split(':')
                    require(parts.size == 2)
                    val cipher =
                        Cipher.getInstance("AES/GCM/NoPadding").apply {
                            init(
                                Cipher.DECRYPT_MODE,
                                key(),
                                GCMParameterSpec(128, Base64.decode(parts[0], Base64.NO_WRAP)),
                            )
                        }
                    String(cipher.doFinal(Base64.decode(parts[1], Base64.NO_WRAP)), Charsets.UTF_8)
                } catch (_: java.security.GeneralSecurityException) {
                    preferences.edit().clear().commit()
                    ""
                } catch (_: IllegalArgumentException) {
                    preferences.edit().clear().commit()
                    ""
                }
            }
        }

    override suspend fun write(token: String) {
        withContext(Dispatchers.IO) {
            lock.withLock {
                require(
                    token.length in 1..2048 &&
                        Regex("[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+").matches(token)
                )
                val epoch = store.generation()
                val cipher =
                    Cipher.getInstance("AES/GCM/NoPadding").apply {
                        init(Cipher.ENCRYPT_MODE, key())
                    }
                val encrypted = cipher.doFinal(token.toByteArray(Charsets.UTF_8))
                check(
                    preferences
                        .edit()
                        .putString(
                            "cipher",
                            Base64.encodeToString(cipher.iv, Base64.NO_WRAP) +
                                ":" +
                                Base64.encodeToString(encrypted, Base64.NO_WRAP),
                        )
                        .putLong("epoch", epoch)
                        .commit()
                )
            }
        }
    }

    override suspend fun clear() {
        withContext(Dispatchers.IO) { lock.withLock { check(preferences.edit().clear().commit()) } }
    }
}
