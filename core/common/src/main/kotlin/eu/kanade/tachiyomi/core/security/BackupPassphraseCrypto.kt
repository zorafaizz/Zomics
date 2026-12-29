package eu.kanade.tachiyomi.core.security

import okio.ByteString.Companion.decodeBase64
import okio.ByteString.Companion.toByteString
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Passphrase-based AES-256-GCM encryption for portable backup secrets.
 *
 * Keys are derived using PBKDF2WithHmacSHA256 with a random 16-byte salt per payload.
 * The passphrase itself is never stored in the encrypted payload.
 */
object BackupPassphraseCrypto {
    private const val PREFIX = "zmbk1"
    private const val KDF_ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val CIPHER_ALGORITHM = "AES/GCM/NoPadding"
    private const val ITERATIONS = 100_000
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val KEY_LENGTH_BITS = 256
    private const val TAG_LENGTH_BITS = 128

    private val random = SecureRandom()

    fun encrypt(plaintext: String, passphrase: String): String {
        require(plaintext.isNotEmpty()) { "Plaintext must not be empty" }
        require(passphrase.isNotEmpty()) { "Passphrase must not be empty" }

        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        val iv = ByteArray(IV_BYTES).also(random::nextBytes)
        val key = deriveKey(passphrase, salt)
        return try {
            val cipher = Cipher.getInstance(CIPHER_ALGORITHM)
            cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_LENGTH_BITS, iv))
            val ciphertext = cipher.doFinal(plaintext.encodeToByteArray())
            listOf(
                PREFIX,
                salt.toByteString().base64(),
                iv.toByteString().base64(),
                ciphertext.toByteString().base64(),
            ).joinToString(":")
        } finally {
            key.encoded.fill(0)
        }
    }

    fun decrypt(payload: String, passphrase: String): String? {
        if (payload.isBlank() || passphrase.isEmpty()) return null
        val parts = payload.split(':')
        if (parts.size != 4 || parts[0] != PREFIX) return null

        val salt = parts[1].decodeBase64()?.toByteArray() ?: return null
        val iv = parts[2].decodeBase64()?.toByteArray() ?: return null
        val ciphertext = parts[3].decodeBase64()?.toByteArray() ?: return null
        if (salt.isEmpty() || iv.size != IV_BYTES || ciphertext.isEmpty()) return null

        val key = deriveKey(passphrase, salt)
        return try {
            val cipher = Cipher.getInstance(CIPHER_ALGORITHM)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_LENGTH_BITS, iv))
            cipher.doFinal(ciphertext).decodeToString()
        } catch (_: Exception) {
            null
        } finally {
            key.encoded.fill(0)
        }
    }

    private fun deriveKey(passphrase: String, salt: ByteArray): SecretKeySpec {
        val chars = passphrase.toCharArray()
        val spec = PBEKeySpec(chars, salt, ITERATIONS, KEY_LENGTH_BITS)
        return try {
            val derived = SecretKeyFactory.getInstance(KDF_ALGORITHM).generateSecret(spec).encoded
            SecretKeySpec(derived, "AES")
        } finally {
            chars.fill('\u0000')
            spec.clearPassword()
        }
    }
}
