package eu.kanade.tachiyomi.core.security

import okio.ByteString.Companion.decodeBase64
import okio.ByteString.Companion.toByteString
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Cryptographic salted hasher for Zora-Lock passcodes.
 *
 * Uses PBKDF2WithHmacSHA256 with a per-code 16-byte random salt so passcodes are never
 * stored, backed up, or compared in plaintext.
 */
object ZoraLockPasscodeHasher {
    private const val PREFIX = "v1"
    private const val ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val ITERATIONS = 10_000
    private const val SALT_BYTES = 16
    private const val KEY_LENGTH_BITS = 256

    private val random = SecureRandom()

    fun normalize(raw: String): String = raw.trim().lowercase(Locale.ROOT)

    fun hash(rawPasscode: String): String {
        val normalized = normalize(rawPasscode)
        require(normalized.isNotEmpty()) { "Passcode must not be blank" }

        val salt = ByteArray(SALT_BYTES)
        random.nextBytes(salt)

        val derived = deriveKey(normalized.toCharArray(), salt)
        return "$PREFIX:${salt.toByteString().base64()}:${derived.toByteString().base64()}"
    }

    fun verify(candidate: String?, encodedHash: String): Boolean {
        if (candidate.isNullOrBlank() || encodedHash.isBlank()) return false
        val parts = encodedHash.split(':')
        if (parts.size != 3 || parts[0] != PREFIX) return false

        val salt = parts[1].decodeBase64()?.toByteArray() ?: return false
        val expected = parts[2].decodeBase64()?.toByteArray() ?: return false
        if (salt.isEmpty() || expected.isEmpty()) return false

        val normalized = normalize(candidate)
        if (normalized.isEmpty()) return false

        val actual = deriveKey(normalized.toCharArray(), salt)
        return MessageDigest.isEqual(expected, actual)
    }

    private fun deriveKey(chars: CharArray, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(chars, salt, ITERATIONS, KEY_LENGTH_BITS)
        return try {
            SecretKeyFactory.getInstance(ALGORITHM).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }
}
