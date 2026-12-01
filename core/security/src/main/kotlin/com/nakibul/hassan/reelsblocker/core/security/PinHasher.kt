package com.nakibul.hassan.reelsblocker.core.security

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.inject.Inject

/** A salted, slow PIN hash and everything needed to check a PIN against it later. */
class PinHash(val hash: ByteArray, val salt: ByteArray, val iterations: Int)

/**
 * PBKDF2-HMAC-SHA256 PIN hashing (THREAT_MODEL S2). A 4–8 digit PIN has little entropy, so the slow
 * hash mainly protects against offline guessing from a stolen file; online guessing is limited by
 * the escalating lockouts in the domain layer. Comparison is constant-time.
 */
class PinHasher
@Inject
constructor() {
    private val random = SecureRandom()

    fun hash(pin: String): PinHash {
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        return PinHash(derive(pin, salt, ITERATIONS), salt, ITERATIONS)
    }

    fun matches(
        pin: String,
        stored: PinHash
    ): Boolean {
        if (stored.hash.isEmpty() || stored.salt.isEmpty() || stored.iterations <= 0) return false
        return MessageDigest.isEqual(derive(pin, stored.salt, stored.iterations), stored.hash)
    }

    private fun derive(
        pin: String,
        salt: ByteArray,
        iterations: Int
    ): ByteArray {
        val chars = pin.toCharArray()
        val spec = PBEKeySpec(chars, salt, iterations, KEY_BITS)
        try {
            return SecretKeyFactory.getInstance(ALGORITHM).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
            chars.fill('\u0000')
        }
    }

    companion object {
        const val ALGORITHM = "PBKDF2WithHmacSHA256"
        const val ITERATIONS = 120_000
        private const val SALT_BYTES = 16
        private const val KEY_BITS = 256
    }
}
