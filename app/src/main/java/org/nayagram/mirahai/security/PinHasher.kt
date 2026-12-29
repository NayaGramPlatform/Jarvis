package org.nayagram.mirahai.security

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Pure JVM password/PIN hasher backed by PBKDF2WithHmacSHA256 with a unique
 * per-PIN random 16-byte salt and constant-time equality verification.
 * Never stores or compares plaintext PIN values.
 */
object PinHasher {
    private const val ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val ITERATIONS = 120_000
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_BYTES = 16

    fun isValidPinFormat(pin: String): Boolean {
        val cleaned = pin.trim()
        return cleaned.length in 4..6 && cleaned.all { it in '0'..'9' }
    }

    /** Returns "iterations:base64Salt:base64Hash". */
    fun hashPin(pin: String, random: SecureRandom = SecureRandom()): String {
        val cleaned = pin.trim()
        require(isValidPinFormat(cleaned)) { "PIN must be 4 to 6 digits." }
        val salt = ByteArray(SALT_BYTES)
        random.nextBytes(salt)
        val derived = deriveKey(cleaned.toCharArray(), salt, ITERATIONS)
        val enc = Base64.getEncoder()
        return "$ITERATIONS:${enc.encodeToString(salt)}:${enc.encodeToString(derived)}"
    }

    fun verifyPin(candidate: String, storedRecord: String?): Boolean {
        if (storedRecord.isNullOrBlank()) return false
        val cleaned = candidate.trim()
        if (!isValidPinFormat(cleaned)) return false
        val parts = storedRecord.split(':')
        if (parts.size != 3) return false
        val iterations = parts[0].toIntOrNull() ?: return false
        if (iterations < 10_000) return false
        val dec = Base64.getDecoder()
        val salt = runCatching { dec.decode(parts[1]) }.getOrNull() ?: return false
        val expected = runCatching { dec.decode(parts[2]) }.getOrNull() ?: return false
        val actual = runCatching { deriveKey(cleaned.toCharArray(), salt, iterations) }.getOrNull() ?: return false
        return MessageDigest.isEqual(expected, actual)
    }

    private fun deriveKey(chars: CharArray, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(chars, salt, iterations, KEY_LENGTH_BITS)
        return try {
            SecretKeyFactory.getInstance(ALGORITHM).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
            chars.fill('\u0000')
        }
    }
}
