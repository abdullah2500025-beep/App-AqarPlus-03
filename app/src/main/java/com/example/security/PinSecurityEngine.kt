package com.example.security

import android.util.Base64
import java.security.MessageDigest
import java.security.NoSuchAlgorithmException
import java.security.SecureRandom
import java.util.Arrays
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

enum class PinCredentialState {
    NONE,
    HASHED_VALID,
    LEGACY_PLAINTEXT,
    CORRUPT_OR_MISSING
}

sealed interface PinVerifyOutcome {
    data object Unlocked : PinVerifyOutcome
    data class IncorrectPin(
        val failedAttempts: Int,
        val remainingFreeAttempts: Int,
        val triggeredCooldownMillis: Long
    ) : PinVerifyOutcome
    data class CooldownActive(
        val failedAttempts: Int,
        val remainingMillis: Long
    ) : PinVerifyOutcome
    data object CredentialMissingOrCorrupt : PinVerifyOutcome
    data object DataStoreReadError : PinVerifyOutcome
    data object PinNotEnabled : PinVerifyOutcome
}

sealed interface PinChangeOutcome {
    data object Success : PinChangeOutcome
    data object InvalidPinFormat : PinChangeOutcome
    data object InvalidCurrentPin : PinChangeOutcome
    data class CooldownActive(
        val failedAttempts: Int,
        val remainingMillis: Long
    ) : PinChangeOutcome
    data object AlreadyEnabled : PinChangeOutcome
    data object CredentialMissingOrCorrupt : PinChangeOutcome
    data object PersistenceFailed : PinChangeOutcome
}

object PinSecurityEngine {

    const val PIN_LENGTH = 4
    const val HASH_VERSION_V1 = "v1"
    const val DEFAULT_PBKDF2_ITERATIONS = 120_000
    private const val MIN_ITERATIONS = 10_000
    private const val MAX_ITERATIONS = 1_000_000
    private const val SALT_BYTES = 16
    private const val HASH_BYTES = 32
    const val MAX_ATTEMPTS_BEFORE_COOLDOWN = 5

    private val secureRandom = SecureRandom()

    data class ParsedPinHash(
        val version: String,
        val iterations: Int,
        val salt: ByteArray,
        val hash: ByteArray
    )

    fun isValidPin(pin: String): Boolean {
        if (pin.length != PIN_LENGTH) return false
        for (i in 0 until PIN_LENGTH) {
            if (pin[i] !in '0'..'9') return false
        }
        return true
    }

    fun hashPin(
        pin: String,
        iterations: Int = DEFAULT_PBKDF2_ITERATIONS
    ): String {
        require(isValidPin(pin)) { "PIN must be strictly 4 ASCII digits" }
        require(iterations in MIN_ITERATIONS..MAX_ITERATIONS) { "Unsupported iteration count" }
        val salt = ByteArray(SALT_BYTES)
        secureRandom.nextBytes(salt)
        val chars = pin.toCharArray()
        val derived = try {
            derivePbkdf2Sha256(chars, salt, iterations, HASH_BYTES)
        } finally {
            Arrays.fill(chars, '\u0000')
        }
        return try {
            val saltB64 = Base64.encodeToString(salt, Base64.NO_WRAP)
            val hashB64 = Base64.encodeToString(derived, Base64.NO_WRAP)
            "$HASH_VERSION_V1:$iterations:$saltB64:$hashB64"
        } finally {
            Arrays.fill(salt, 0)
            Arrays.fill(derived, 0)
        }
    }

    fun isValidStoredHashFormat(encoded: String): Boolean = parseHashRecord(encoded) != null

    fun parseHashRecord(encoded: String): ParsedPinHash? {
        if (encoded.isBlank()) return null
        val parts = encoded.split(':')
        if (parts.size != 4) return null
        if (parts[0] != HASH_VERSION_V1) return null
        val iterations = parts[1].toIntOrNull() ?: return null
        if (iterations !in MIN_ITERATIONS..MAX_ITERATIONS) return null
        val salt = runCatching { Base64.decode(parts[2], Base64.NO_WRAP) }.getOrNull() ?: return null
        val hash = runCatching { Base64.decode(parts[3], Base64.NO_WRAP) }.getOrNull() ?: return null
        if (salt.size < SALT_BYTES || hash.size != HASH_BYTES) return null
        return ParsedPinHash(
            version = parts[0],
            iterations = iterations,
            salt = salt,
            hash = hash
        )
    }

    fun verifyPinHash(enteredPin: String, encodedHash: String): Boolean {
        if (!isValidPin(enteredPin)) return false
        val parsed = parseHashRecord(encodedHash) ?: return false
        val chars = enteredPin.toCharArray()
        var derived: ByteArray? = null
        return try {
            derived = derivePbkdf2Sha256(chars, parsed.salt, parsed.iterations, parsed.hash.size)
            MessageDigest.isEqual(derived, parsed.hash)
        } finally {
            Arrays.fill(chars, '\u0000')
            derived?.let { Arrays.fill(it, 0) }
            Arrays.fill(parsed.salt, 0)
            Arrays.fill(parsed.hash, 0)
        }
    }

    fun verifyLegacyPlaintextPin(enteredPin: String, legacyPlaintextPin: String): Boolean {
        if (!isValidPin(enteredPin) || !isValidPin(legacyPlaintextPin)) return false
        val enteredBytes = enteredPin.toByteArray(Charsets.UTF_8)
        val expectedBytes = legacyPlaintextPin.toByteArray(Charsets.UTF_8)
        return try {
            MessageDigest.isEqual(enteredBytes, expectedBytes)
        } finally {
            Arrays.fill(enteredBytes, 0)
            Arrays.fill(expectedBytes, 0)
        }
    }

    fun cooldownMillisForFailureCount(failedAttempts: Int): Long {
        if (failedAttempts < MAX_ATTEMPTS_BEFORE_COOLDOWN) return 0L
        return when (failedAttempts) {
            5 -> 30_000L
            6 -> 60_000L
            7 -> 120_000L
            else -> 300_000L
        }
    }

    fun computeRemainingCooldownMillis(
        lockoutUntilWallMillis: Long,
        lockoutDurationMillis: Long,
        nowWallMillis: Long
    ): Long {
        if (lockoutUntilWallMillis <= 0L || lockoutDurationMillis <= 0L) return 0L
        val rawRemaining = lockoutUntilWallMillis - nowWallMillis
        if (rawRemaining <= 0L) return 0L
        // Clamp against lockoutDurationMillis so backward system-clock adjustments cannot create a permanent lockout.
        return rawRemaining.coerceAtMost(lockoutDurationMillis)
    }

    private fun derivePbkdf2Sha256(
        passwordChars: CharArray,
        salt: ByteArray,
        iterations: Int,
        keyLengthBytes: Int
    ): ByteArray {
        return try {
            val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            val spec = PBEKeySpec(passwordChars, salt, iterations, keyLengthBytes * 8)
            try {
                factory.generateSecret(spec).encoded
            } finally {
                spec.clearPassword()
            }
        } catch (_: NoSuchAlgorithmException) {
            // Android API 24-25 compatibility fallback: standard RFC 2898 PBKDF2 over HmacSHA256.
            derivePbkdf2Sha256Pure(passwordChars, salt, iterations, keyLengthBytes)
        }
    }

    private fun derivePbkdf2Sha256Pure(
        passwordChars: CharArray,
        salt: ByteArray,
        iterations: Int,
        keyLengthBytes: Int
    ): ByteArray {
        val passwordBytes = String(passwordChars).toByteArray(Charsets.UTF_8)
        return try {
            val mac = Mac.getInstance("HmacSHA256")
            mac.init(SecretKeySpec(passwordBytes, "HmacSHA256"))
            val hLen = mac.macLength
            val blockCount = (keyLengthBytes + hLen - 1) / hLen
            val output = ByteArray(blockCount * hLen)
            val blockInput = ByteArray(salt.size + 4)
            System.arraycopy(salt, 0, blockInput, 0, salt.size)

            for (blockIndex in 1..blockCount) {
                blockInput[salt.size] = (blockIndex ushr 24).toByte()
                blockInput[salt.size + 1] = (blockIndex ushr 16).toByte()
                blockInput[salt.size + 2] = (blockIndex ushr 8).toByte()
                blockInput[salt.size + 3] = blockIndex.toByte()

                var u = mac.doFinal(blockInput)
                val t = u.copyOf()
                for (iter in 2..iterations) {
                    u = mac.doFinal(u)
                    for (j in t.indices) {
                        t[j] = (t[j].toInt() xor u[j].toInt()).toByte()
                    }
                }
                System.arraycopy(t, 0, output, (blockIndex - 1) * hLen, hLen)
                Arrays.fill(u, 0)
                Arrays.fill(t, 0)
            }
            output.copyOf(keyLengthBytes)
        } finally {
            Arrays.fill(passwordBytes, 0)
        }
    }
}
