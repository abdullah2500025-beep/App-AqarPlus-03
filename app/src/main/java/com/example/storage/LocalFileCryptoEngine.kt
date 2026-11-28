package com.example.storage

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.annotation.VisibleForTesting
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Local file-at-rest encryption engine backed by AndroidKeyStore AES-256-GCM.
 *
 * Wire format:
 *   [0..5]   Magic header: "AQENC\u0001"
 *   [6]      Flags byte: bit 0 = GZIP compressed prior to encryption
 *   [7]      IV length (12 bytes)
 *   [8..19]  12-byte unique random GCM IV
 *   [20..]   AES-GCM ciphertext + 128-bit authentication tag
 *
 * Guarantees:
 * - Never ships or hardcodes plaintext fallback keys.
 * - Uses unique random 12-byte IV per write and verifies GCM authentication tag on read.
 * - Writes atomically via staging temp file before swap; cleans temp files on failure.
 * - Preserves non-destructive read compatibility for legacy unencrypted files without the AQENC header.
 */
object LocalFileCryptoEngine {

    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "aqar_plus_local_files_aes_v1"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128
    private const val GCM_TAG_BYTES = GCM_TAG_BITS / 8
    private const val GCM_IV_LEN = 12
    private const val FLAG_GZIP: Int = 0x01
    private val MAGIC_HEADER = byteArrayOf(
        'A'.code.toByte(),
        'Q'.code.toByte(),
        'E'.code.toByte(),
        'N'.code.toByte(),
        'C'.code.toByte(),
        1
    )
    private const val HEADER_BYTES = 6 + 1 + 1 // magic (6) + flags (1) + ivLen (1)

    @VisibleForTesting
    internal var testKeyProvider: (() -> SecretKey?)? = null

    @VisibleForTesting
    internal var midWriteSwapFailureHook: (() -> Unit)? = null

    private fun resolveKey(createIfMissing: Boolean): SecretKey? {
        testKeyProvider?.let { provider ->
            return runCatching { provider.invoke() }.getOrNull()
        }
        return try {
            val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
            if (existing != null || !createIfMissing) return existing
            val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
            val spec = KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
            keyGenerator.init(spec)
            keyGenerator.generateKey()
        } catch (_: Throwable) {
            null
        }
    }

    fun hasKeystoreMagicHeader(bytes: ByteArray): Boolean {
        if (bytes.size < MAGIC_HEADER.size) return false
        for (i in MAGIC_HEADER.indices) {
            if (bytes[i] != MAGIC_HEADER[i]) return false
        }
        return true
    }

    fun isEncryptedPayload(bytes: ByteArray): Boolean {
        if (!hasKeystoreMagicHeader(bytes)) return false
        if (bytes.size < HEADER_BYTES + GCM_IV_LEN + GCM_TAG_BYTES) return false
        val ivLen = bytes[7].toInt() and 0xFF
        return ivLen == GCM_IV_LEN
    }

    fun isEncryptedFile(file: File): Boolean {
        if (!file.exists() || !file.isFile || file.length() < HEADER_BYTES + GCM_IV_LEN + GCM_TAG_BYTES) {
            return false
        }
        return runCatching {
            val buf = ByteArray(HEADER_BYTES)
            FileInputStream(file).use { input ->
                var read = 0
                while (read < HEADER_BYTES) {
                    val n = input.read(buf, read, HEADER_BYTES - read)
                    if (n < 0) break
                    read += n
                }
                if (read < HEADER_BYTES) return@runCatching false
            }
            hasKeystoreMagicHeader(buf) && (buf[7].toInt() and 0xFF) == GCM_IV_LEN
        }.getOrDefault(false)
    }

    fun encryptBytes(
        plaintext: ByteArray,
        compressBeforeEncrypt: Boolean = false
    ): ByteArray? {
        val key = resolveKey(createIfMissing = true) ?: return null
        return runCatching {
            var payloadToSeal = plaintext
            var flags = 0
            if (compressBeforeEncrypt && plaintext.isNotEmpty()) {
                val compressed = gzip(plaintext)
                if (compressed.size < plaintext.size) {
                    payloadToSeal = compressed
                    flags = flags or FLAG_GZIP
                }
            }
            val cipher = Cipher.getInstance(TRANSFORMATION)
            if (testKeyProvider != null) {
                val iv = ByteArray(GCM_IV_LEN).also { SecureRandom().nextBytes(it) }
                cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            } else {
                // AndroidKeyStore with randomizedEncryptionRequired generates a fresh hardware IV
                cipher.init(Cipher.ENCRYPT_MODE, key)
            }
            val iv = cipher.iv ?: return@runCatching null
            if (iv.size != GCM_IV_LEN) return@runCatching null
            val ciphertext = cipher.doFinal(payloadToSeal)

            ByteArrayOutputStream(HEADER_BYTES + iv.size + ciphertext.size).apply {
                write(MAGIC_HEADER)
                write(flags)
                write(iv.size)
                write(iv)
                write(ciphertext)
            }.toByteArray()
        }.getOrNull()
    }

    fun decryptBytes(cipherPayload: ByteArray): ByteArray? {
        if (!isEncryptedPayload(cipherPayload)) return null
        val key = resolveKey(createIfMissing = false) ?: return null
        return runCatching {
            val flags = cipherPayload[6].toInt() and 0xFF
            val ivLen = cipherPayload[7].toInt() and 0xFF
            if (ivLen != GCM_IV_LEN || cipherPayload.size < HEADER_BYTES + ivLen + GCM_TAG_BYTES) {
                return@runCatching null
            }
            val iv = cipherPayload.copyOfRange(HEADER_BYTES, HEADER_BYTES + ivLen)
            val encryptedData = cipherPayload.copyOfRange(HEADER_BYTES + ivLen, cipherPayload.size)

            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            val plainOrGzipped = cipher.doFinal(encryptedData)
            if ((flags and FLAG_GZIP) != 0) {
                gunzip(plainOrGzipped)
            } else {
                plainOrGzipped
            }
        }.getOrNull()
    }

    /**
     * Encrypts [plaintext] and writes atomically to [targetFile] via a temporary staging file.
     * Never leaks half-written files or writes unencrypted bytes when encryption fails.
     */
    fun encryptAndWriteAtomically(
        targetFile: File,
        plaintext: ByteArray,
        compressBeforeEncrypt: Boolean = false
    ): Boolean {
        val sealed = encryptBytes(plaintext, compressBeforeEncrypt) ?: return false
        val parent = targetFile.parentFile ?: return false
        if (!parent.exists()) parent.mkdirs()
        val tempFile = File(parent, ".${targetFile.name}.${System.nanoTime()}.tmp_enc")
        return try {
            FileOutputStream(tempFile).use { out ->
                out.write(sealed)
                out.flush()
                runCatching { out.fd.sync() }
            }
            midWriteSwapFailureHook?.invoke()
            atomicSwap(tempFile, targetFile)
        } catch (_: Throwable) {
            false
        } finally {
            if (tempFile.exists()) {
                runCatching { tempFile.delete() }
            }
        }
    }

    /**
     * Reads [file] transparently:
     * - If encrypted with AQENC\u0001 header -> authenticates and decrypts (returns null if corrupt/wrong key).
     * - If legacy unencrypted file (no AQENC\u0001 header) -> returns raw bytes cleanly.
     */
    fun readDecryptedOrPlaintextBytes(file: File): ByteArray? {
        if (!file.exists() || !file.isFile || file.length() == 0L) return null
        return runCatching {
            val raw = file.readBytes()
            if (hasKeystoreMagicHeader(raw)) {
                decryptBytes(raw)
            } else {
                raw
            }
        }.getOrNull()
    }

    /**
     * Returns a readable (decrypted if necessary) File suitable for Coil decoding or FileProvider sharing.
     * Legacy plaintext files are returned directly with zero extra IO.
     */
    fun materializeReadableFile(context: Context, sourceFile: File): File? {
        if (!sourceFile.exists() || !sourceFile.isFile || sourceFile.length() == 0L) return null
        if (!isEncryptedFile(sourceFile)) return sourceFile
        val plain = readDecryptedOrPlaintextBytes(sourceFile) ?: return null
        val cacheDir = File(context.cacheDir, "decrypted_view_cache").apply { mkdirs() }
        val canonical = runCatching { sourceFile.canonicalPath }.getOrDefault(sourceFile.absolutePath)
        val pathHash = sha256Hex(canonical.toByteArray(Charsets.UTF_8)).take(20)
        val ext = sourceFile.extension.takeIf { it.isNotBlank() && it.length <= 8 } ?: "bin"
        val outFile = File(cacheDir, "${pathHash}_${sourceFile.lastModified()}.$ext")
        if (outFile.exists() && outFile.length() == plain.size.toLong()) {
            return outFile
        }
        val tmp = File(cacheDir, ".${outFile.name}.${System.nanoTime()}.tmp")
        return try {
            FileOutputStream(tmp).use {
                it.write(plain)
                it.flush()
            }
            if (atomicSwap(tmp, outFile)) outFile else null
        } catch (_: Throwable) {
            null
        } finally {
            if (tmp.exists()) runCatching { tmp.delete() }
        }
    }

    private fun atomicSwap(tempFile: File, targetFile: File): Boolean {
        if (!tempFile.exists()) return false
        if (tempFile.renameTo(targetFile)) return true
        // Fallback when renameTo refuses overwrite on some filesystems: stage backup, replace, delete backup
        val backup = File(targetFile.parentFile, ".${targetFile.name}.${System.nanoTime()}.bak")
        val hadTarget = targetFile.exists()
        if (hadTarget && !targetFile.renameTo(backup)) {
            return false
        }
        return if (tempFile.renameTo(targetFile)) {
            if (backup.exists()) runCatching { backup.delete() }
            true
        } else {
            if (hadTarget && backup.exists()) runCatching { backup.renameTo(targetFile) }
            false
        }
    }

    private fun gzip(input: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        GZIPOutputStream(out).use { gz -> gz.write(input) }
        return out.toByteArray()
    }

    private fun gunzip(input: ByteArray): ByteArray {
        return GZIPInputStream(ByteArrayInputStream(input)).use { it.readBytes() }
    }

    private fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }
}
