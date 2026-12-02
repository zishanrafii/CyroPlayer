package com.rafi.cyroplayer.data.local

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * PBKDF2-HMAC-SHA256 PIN hashing. Legacy salted SHA-256 hashes remain verifiable so
 * existing installations can migrate transparently after a successful PIN check.
 */
object PinHasher {
    private const val ITERATIONS = 120_000
    private const val KEY_LENGTH_BITS = 256
    private const val PREFIX = "pbkdf2"

    fun newSalt(): String {
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun hash(pin: String, salt: String): String {
        val derived = derive(pin, salt, ITERATIONS)
        return "$PREFIX\$$ITERATIONS\$$derived"
    }

    fun matches(pin: String, salt: String, expectedHash: String): Boolean {
        if (expectedHash.startsWith("${PREFIX}\$")) {
            val parts = expectedHash.split('$')
            if (parts.size != 3) return false
            val iterations = parts[1].toIntOrNull()?.takeIf { it in 10_000..1_000_000 } ?: return false
            val actual = runCatching { derive(pin, salt, iterations) }.getOrNull() ?: return false
            return MessageDigest.isEqual(actual.toByteArray(Charsets.US_ASCII), parts[2].toByteArray(Charsets.US_ASCII))
        }

        // Backward compatibility for PINs created by the earlier salted-SHA-256 scheme.
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(salt.toByteArray(Charsets.UTF_8))
        val legacy = digest.digest(pin.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        return MessageDigest.isEqual(legacy.toByteArray(Charsets.US_ASCII), expectedHash.toByteArray(Charsets.US_ASCII))
    }

    fun needsUpgrade(encodedHash: String): Boolean = !encodedHash.startsWith("${PREFIX}\$")

    private fun derive(pin: String, salt: String, iterations: Int): String {
        val spec = PBEKeySpec(pin.toCharArray(), salt.toByteArray(Charsets.UTF_8), iterations, KEY_LENGTH_BITS)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(spec).encoded.joinToString("") { "%02x".format(it) }
        } finally {
            spec.clearPassword()
        }
    }
}
