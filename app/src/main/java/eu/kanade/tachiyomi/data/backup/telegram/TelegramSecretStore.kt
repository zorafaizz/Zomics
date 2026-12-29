package eu.kanade.tachiyomi.data.backup.telegram

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import logcat.LogPriority
import okio.ByteString.Companion.decodeBase64
import okio.ByteString.Companion.toByteString
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.backup.service.BackupPreferences
import java.security.KeyStore
import java.util.concurrent.atomic.AtomicReference
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

interface DeviceSecretCipher {
    fun encrypt(plaintext: String): String
    fun decrypt(ciphertext: String): String?
}

/**
 * Encrypts sensitive Telegram backup credentials at rest using Android Keystore.
 * Passphrases for manual backup/restore are passed via volatile in-memory handoff only.
 */
@SingleIn(AppScope::class)
class TelegramSecretStore internal constructor(
    private val backupPreferences: BackupPreferences,
    private val cipher: DeviceSecretCipher,
) {
    @Inject
    constructor(backupPreferences: BackupPreferences) : this(
        backupPreferences = backupPreferences,
        cipher = AndroidKeystoreSecretCipher(),
    )

    private val pendingCreatePassphrase = AtomicReference<String?>(null)
    private val pendingRestorePassphrase = AtomicReference<String?>(null)

    fun hasBotToken(): Boolean = backupPreferences.telegramBotTokenCiphertext.get().isNotBlank()

    fun getBotToken(): String? {
        val raw = backupPreferences.telegramBotTokenCiphertext.get()
        if (raw.isBlank()) return null
        return cipher.decrypt(raw)?.takeIf { it.isNotBlank() }
    }

    fun setBotToken(token: String) {
        val trimmed = token.trim()
        if (trimmed.isEmpty()) {
            backupPreferences.telegramBotTokenCiphertext.delete()
            return
        }
        backupPreferences.telegramBotTokenCiphertext.set(cipher.encrypt(trimmed))
    }

    fun clearBotToken() {
        backupPreferences.telegramBotTokenCiphertext.delete()
    }

    fun hasPassphrase(): Boolean = backupPreferences.telegramBackupPassphraseCiphertext.get().isNotBlank()

    fun getPassphrase(): String? {
        val raw = backupPreferences.telegramBackupPassphraseCiphertext.get()
        if (raw.isBlank()) return null
        return cipher.decrypt(raw)?.takeIf { it.isNotEmpty() }
    }

    fun setPassphrase(passphrase: String) {
        if (passphrase.isEmpty()) {
            clearPassphrase()
            return
        }
        backupPreferences.telegramBackupPassphraseCiphertext.set(cipher.encrypt(passphrase))
    }

    fun clearPassphrase() {
        backupPreferences.telegramBackupPassphraseCiphertext.delete()
    }

    fun setPendingCreatePassphrase(passphrase: String?) {
        pendingCreatePassphrase.set(passphrase?.takeIf { it.isNotEmpty() })
    }

    fun consumePendingCreatePassphrase(): String? = pendingCreatePassphrase.getAndSet(null)

    fun setPendingRestorePassphrase(passphrase: String?) {
        pendingRestorePassphrase.set(passphrase?.takeIf { it.isNotEmpty() })
    }

    fun consumePendingRestorePassphrase(): String? = pendingRestorePassphrase.getAndSet(null)
}

private class AndroidKeystoreSecretCipher : DeviceSecretCipher {

    override fun encrypt(plaintext: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        val encrypted = cipher.doFinal(plaintext.encodeToByteArray())
        val iv = cipher.iv
        return "${iv.toByteString().base64()}:${encrypted.toByteString().base64()}"
    }

    override fun decrypt(ciphertext: String): String? {
        val parts = ciphertext.split(':')
        if (parts.size != 2) return null
        val iv = parts[0].decodeBase64()?.toByteArray() ?: return null
        val encrypted = parts[1].decodeBase64()?.toByteArray() ?: return null
        if (iv.isEmpty() || encrypted.isEmpty()) return null

        return try {
            val key = getOrCreateSecretKey()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.doFinal(encrypted).decodeToString()
        } catch (e: Exception) {
            // Never log secret values or encrypted blobs.
            logcat(LogPriority.WARN) { "Failed to decrypt local Telegram secret (${e::class.simpleName})" }
            null
        }
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(KEY_SIZE_BITS)
            .build()

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "zomics_telegram_secrets_v1"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val KEY_SIZE_BITS = 256
        const val GCM_TAG_BITS = 128
    }
}
