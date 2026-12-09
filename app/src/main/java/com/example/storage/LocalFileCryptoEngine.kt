package com.example.storage

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.annotation.VisibleForTesting
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.OutputStream
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.zip.CRC32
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
 * - Streams large payloads via bounded 16 KB buffers so multi-MB files do not OOM.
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
    private const val IO_BUFFER_SIZE = 16 * 1024
    private const val MAX_DECRYPTED_CACHE_FILES = 24
    private const val MAX_DECRYPTED_CACHE_AGE_MILLIS = 2L * 60L * 60L * 1000L
    private const val DECRYPTED_CACHE_DIR = "decrypted_view_cache"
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
                if (!readFully(input, buf, HEADER_BYTES)) return@runCatching false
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
     * Streaming file-to-file AES-256-GCM encryption with optional GZIP pre-compression.
     * Supports in-place encryption (when [sourceFile] == [targetFile]) via atomic swap.
     */
    fun encryptFileAtomically(
        sourceFile: File,
        targetFile: File,
        compressBeforeEncrypt: Boolean = false
    ): Boolean {
        if (!sourceFile.exists() || !sourceFile.isFile || !sourceFile.canRead()) return false
        val sourceSize = sourceFile.length()
        if (sourceSize == 0L) {
            return encryptAndWriteAtomically(targetFile, ByteArray(0), compressBeforeEncrypt)
        }
        val key = resolveKey(createIfMissing = true) ?: return false
        val parent = targetFile.parentFile ?: return false
        if (!parent.exists()) parent.mkdirs()

        val tempGzFile = if (compressBeforeEncrypt) {
            File(parent, ".${targetFile.name}.${System.nanoTime()}.tmp_gz")
        } else {
            null
        }
        val tempEncFile = File(parent, ".${targetFile.name}.${System.nanoTime()}.tmp_enc")

        return try {
            var payloadFile = sourceFile
            var flags = 0
            if (compressBeforeEncrypt && tempGzFile != null) {
                val buf = ByteArray(IO_BUFFER_SIZE)
                BufferedInputStream(FileInputStream(sourceFile), IO_BUFFER_SIZE).use { srcIn ->
                    GZIPOutputStream(BufferedOutputStream(FileOutputStream(tempGzFile), IO_BUFFER_SIZE)).use { gzOut ->
                        while (true) {
                            val read = srcIn.read(buf)
                            if (read <= 0) break
                            gzOut.write(buf, 0, read)
                        }
                    }
                }
                if (tempGzFile.exists() && tempGzFile.length() in 1L until sourceSize) {
                    payloadFile = tempGzFile
                    flags = flags or FLAG_GZIP
                }
            }

            val cipher = Cipher.getInstance(TRANSFORMATION)
            if (testKeyProvider != null) {
                val iv = ByteArray(GCM_IV_LEN).also { SecureRandom().nextBytes(it) }
                cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            } else {
                cipher.init(Cipher.ENCRYPT_MODE, key)
            }
            val iv = cipher.iv ?: return false
            if (iv.size != GCM_IV_LEN) return false

            FileOutputStream(tempEncFile).use { rawOut ->
                val out = BufferedOutputStream(rawOut, IO_BUFFER_SIZE)
                out.write(MAGIC_HEADER)
                out.write(flags)
                out.write(iv.size)
                out.write(iv)

                val buf = ByteArray(IO_BUFFER_SIZE)
                BufferedInputStream(FileInputStream(payloadFile), IO_BUFFER_SIZE).use { payloadIn ->
                    while (true) {
                        val read = payloadIn.read(buf)
                        if (read <= 0) break
                        val encryptedChunk = cipher.update(buf, 0, read)
                        if (encryptedChunk != null && encryptedChunk.isNotEmpty()) {
                            out.write(encryptedChunk)
                        }
                    }
                }
                val finalBlock = cipher.doFinal()
                if (finalBlock != null && finalBlock.isNotEmpty()) {
                    out.write(finalBlock)
                }
                out.flush()
                runCatching { rawOut.fd.sync() }
            }

            midWriteSwapFailureHook?.invoke()
            atomicSwap(tempEncFile, targetFile)
        } catch (_: Throwable) {
            false
        } finally {
            if (tempGzFile != null && tempGzFile.exists()) {
                runCatching { tempGzFile.delete() }
            }
            if (tempEncFile.exists()) {
                runCatching { tempEncFile.delete() }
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
     * Authenticates and decrypts [sourceFile] (or copies if unencrypted) to [destPlainFile] via streaming.
     * Verifies AES-GCM 128-bit authentication tag before swapping into [destPlainFile], so tampered or
     * wrong-key content never survives to [destPlainFile].
     */
    fun decryptFileToStagingFile(sourceFile: File, destPlainFile: File): Boolean {
        if (!sourceFile.exists() || !sourceFile.isFile || sourceFile.length() == 0L) return false
        val parent = destPlainFile.parentFile ?: return false
        if (!parent.exists()) parent.mkdirs()

        if (!isEncryptedFile(sourceFile)) {
            if (hasKeystoreHeaderPrefix(sourceFile)) return false
            val tmpCopy = File(parent, ".${destPlainFile.name}.${System.nanoTime()}.tmp_plain")
            return try {
                val buf = ByteArray(IO_BUFFER_SIZE)
                BufferedInputStream(FileInputStream(sourceFile), IO_BUFFER_SIZE).use { input ->
                    BufferedOutputStream(FileOutputStream(tmpCopy), IO_BUFFER_SIZE).use { out ->
                        while (true) {
                            val read = input.read(buf)
                            if (read <= 0) break
                            out.write(buf, 0, read)
                        }
                    }
                }
                atomicSwap(tmpCopy, destPlainFile)
            } catch (_: Throwable) {
                false
            } finally {
                if (tmpCopy.exists()) runCatching { tmpCopy.delete() }
            }
        }

        val key = resolveKey(createIfMissing = false) ?: return false
        val tmpCipherPlain = File(parent, ".${destPlainFile.name}.${System.nanoTime()}.tmp_raw")
        val tmpGunzip = File(parent, ".${destPlainFile.name}.${System.nanoTime()}.tmp_out")
        return try {
            var flags = 0
            BufferedInputStream(FileInputStream(sourceFile), IO_BUFFER_SIZE).use { rawIn ->
                val header = ByteArray(HEADER_BYTES)
                if (!readFully(rawIn, header, HEADER_BYTES)) return false
                if (!hasKeystoreMagicHeader(header)) return false
                flags = header[6].toInt() and 0xFF
                val ivLen = header[7].toInt() and 0xFF
                if (ivLen != GCM_IV_LEN || sourceFile.length() < HEADER_BYTES + ivLen + GCM_TAG_BYTES) {
                    return false
                }
                val iv = ByteArray(ivLen)
                if (!readFully(rawIn, iv, ivLen)) return false

                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))

                val buf = ByteArray(IO_BUFFER_SIZE)
                BufferedOutputStream(FileOutputStream(tmpCipherPlain), IO_BUFFER_SIZE).use { stageOut ->
                    while (true) {
                        val read = rawIn.read(buf)
                        if (read <= 0) break
                        val dec = cipher.update(buf, 0, read)
                        if (dec != null && dec.isNotEmpty()) stageOut.write(dec)
                    }
                    // Throws AEADBadTagException here if ciphertext/tag/key invalid BEFORE swap
                    val tail = cipher.doFinal()
                    if (tail != null && tail.isNotEmpty()) stageOut.write(tail)
                }
            }

            if ((flags and FLAG_GZIP) != 0) {
                val buf = ByteArray(IO_BUFFER_SIZE)
                GZIPInputStream(BufferedInputStream(FileInputStream(tmpCipherPlain), IO_BUFFER_SIZE)).use { gzIn ->
                    BufferedOutputStream(FileOutputStream(tmpGunzip), IO_BUFFER_SIZE).use { out ->
                        while (true) {
                            val read = gzIn.read(buf)
                            if (read <= 0) break
                            out.write(buf, 0, read)
                        }
                    }
                }
                atomicSwap(tmpGunzip, destPlainFile)
            } else {
                atomicSwap(tmpCipherPlain, destPlainFile)
            }
        } catch (_: Throwable) {
            false
        } finally {
            if (tmpCipherPlain.exists()) runCatching { tmpCipherPlain.delete() }
            if (tmpGunzip.exists()) runCatching { tmpGunzip.delete() }
        }
    }

    /**
     * Streams verification of an AQENC1 encrypted file (GCM tag + optional GZIP trailer) without
     * holding the entire decrypted payload in heap memory.
     */
    fun verifyEncryptedFile(file: File): Boolean {
        if (!isEncryptedFile(file)) return false
        val key = resolveKey(createIfMissing = false) ?: return false
        val parent = file.parentFile
        var tempGzipCheck: File? = null
        return try {
            var flags = 0
            var decryptedBytesTotal = 0L
            BufferedInputStream(FileInputStream(file), IO_BUFFER_SIZE).use { rawIn ->
                val header = ByteArray(HEADER_BYTES)
                if (!readFully(rawIn, header, HEADER_BYTES)) return false
                flags = header[6].toInt() and 0xFF
                val ivLen = header[7].toInt() and 0xFF
                if (ivLen != GCM_IV_LEN) return false
                val iv = ByteArray(ivLen)
                if (!readFully(rawIn, iv, ivLen)) return false

                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))

                val needsGzipCheck = (flags and FLAG_GZIP) != 0
                val gzStageOut = if (needsGzipCheck && parent != null) {
                    tempGzipCheck = File.createTempFile(".verify_gz_", ".tmp", parent)
                    BufferedOutputStream(FileOutputStream(tempGzipCheck), IO_BUFFER_SIZE)
                } else null

                try {
                    val buf = ByteArray(IO_BUFFER_SIZE)
                    while (true) {
                        val read = rawIn.read(buf)
                        if (read <= 0) break
                        val dec = cipher.update(buf, 0, read)
                        if (dec != null && dec.isNotEmpty()) {
                            decryptedBytesTotal += dec.size
                            gzStageOut?.write(dec)
                        }
                    }
                    val tail = cipher.doFinal()
                    if (tail != null && tail.isNotEmpty()) {
                        decryptedBytesTotal += tail.size
                        gzStageOut?.write(tail)
                    }
                } finally {
                    gzStageOut?.close()
                }

                val gzFile = tempGzipCheck
                if (needsGzipCheck && gzFile != null && decryptedBytesTotal > 0L) {
                    val drainBuf = ByteArray(IO_BUFFER_SIZE)
                    GZIPInputStream(BufferedInputStream(FileInputStream(gzFile), IO_BUFFER_SIZE)).use { gzIn ->
                        while (gzIn.read(drainBuf) > 0) {
                            // Verify entire gzip stream integrity
                        }
                    }
                }
            }
            true
        } catch (_: Throwable) {
            false
        } finally {
            if (tempGzipCheck != null && tempGzipCheck!!.exists()) {
                runCatching { tempGzipCheck!!.delete() }
            }
        }
    }

    /**
     * Streams SHA-256, CRC32, and plaintext byte length of [file] without buffering the entire file
     * in memory, then copies decrypted bytes when [copyTo] is provided during pack writing.
     */
    fun computePlaintextDigestForBackup(file: File, tempWorkDir: File? = null): Triple<String, Long, Long>? {
        if (!file.exists() || !file.isFile || !file.canRead()) return null
        if (!isEncryptedFile(file)) {
            if (hasKeystoreHeaderPrefix(file)) return null
            val digest = MessageDigest.getInstance("SHA-256")
            val crc = CRC32()
            var total = 0L
            val buf = ByteArray(IO_BUFFER_SIZE)
            BufferedInputStream(FileInputStream(file), IO_BUFFER_SIZE).use { input ->
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    digest.update(buf, 0, read)
                    crc.update(buf, 0, read)
                    total += read
                }
            }
            val sha = digest.digest().joinToString("") { "%02x".format(it) }
            return Triple(sha, crc.value, total)
        }
        val scratchParent = (tempWorkDir ?: file.parentFile) ?: return null
        val stagedPlain = File(scratchParent, ".hash_stage_${System.nanoTime()}.tmp")
        return try {
            if (!decryptFileToStagingFile(file, stagedPlain)) return null
            val digest = MessageDigest.getInstance("SHA-256")
            val crc = CRC32()
            var total = 0L
            val buf = ByteArray(IO_BUFFER_SIZE)
            BufferedInputStream(FileInputStream(stagedPlain), IO_BUFFER_SIZE).use { input ->
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    digest.update(buf, 0, read)
                    crc.update(buf, 0, read)
                    total += read
                }
            }
            val sha = digest.digest().joinToString("") { "%02x".format(it) }
            Triple(sha, crc.value, total)
        } finally {
            if (stagedPlain.exists()) runCatching { stagedPlain.delete() }
        }
    }

    fun copyDecryptedFileToStream(
        sourceFile: File,
        outputStream: OutputStream,
        tempWorkDir: File? = null,
        onChunkWritten: ((Long) -> Unit)? = null
    ): Boolean {
        if (!sourceFile.exists() || !sourceFile.isFile || !sourceFile.canRead()) return false
        val buf = ByteArray(IO_BUFFER_SIZE)
        if (!isEncryptedFile(sourceFile)) {
            if (hasKeystoreHeaderPrefix(sourceFile)) return false
            BufferedInputStream(FileInputStream(sourceFile), IO_BUFFER_SIZE).use { input ->
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    outputStream.write(buf, 0, read)
                    onChunkWritten?.invoke(read.toLong())
                }
            }
            return true
        }
        val scratchParent = (tempWorkDir ?: sourceFile.parentFile) ?: return false
        val stagedPlain = File(scratchParent, ".stream_stage_${System.nanoTime()}.tmp")
        return try {
            if (!decryptFileToStagingFile(sourceFile, stagedPlain)) return false
            BufferedInputStream(FileInputStream(stagedPlain), IO_BUFFER_SIZE).use { input ->
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    outputStream.write(buf, 0, read)
                    onChunkWritten?.invoke(read.toLong())
                }
            }
            true
        } finally {
            if (stagedPlain.exists()) runCatching { stagedPlain.delete() }
        }
    }

    /**
     * Returns a readable (decrypted if necessary) File suitable for Coil decoding or FileProvider sharing.
     * Legacy plaintext files are returned directly with zero extra IO.
     * Uses streaming decryption and prunes stale cached plaintext copies automatically.
     */
    fun materializeReadableFile(context: Context, sourceFile: File): File? {
        if (!sourceFile.exists() || !sourceFile.isFile || sourceFile.length() == 0L) return null
        if (!isEncryptedFile(sourceFile)) return if (hasKeystoreHeaderPrefix(sourceFile)) null else sourceFile
        val cacheDir = File(context.cacheDir, DECRYPTED_CACHE_DIR).apply { mkdirs() }
        pruneDecryptedViewCache(cacheDir)
        val canonical = runCatching { sourceFile.canonicalPath }.getOrDefault(sourceFile.absolutePath)
        val pathHash = sha256Hex(canonical.toByteArray(Charsets.UTF_8)).take(20)
        val ext = sourceFile.extension.takeIf { it.isNotBlank() && it.length <= 8 } ?: "bin"
        val outFile = File(cacheDir, "${pathHash}_${sourceFile.lastModified()}_${sourceFile.length()}.$ext")
        if (outFile.exists() && outFile.isFile) {
            return outFile
        }
        return if (decryptFileToStagingFile(sourceFile, outFile)) outFile else null
    }

    /**
     * Wipes all decrypted plaintext view/share caches (called on PIN lock, logout, restore, and wipe).
     */
    fun clearDecryptedViewCache(context: Context): Long {
        var freed = 0L
        listOf(
            File(context.cacheDir, DECRYPTED_CACHE_DIR),
            File(context.cacheDir, "shared_media"),
            File(context.cacheDir, "thumb_stage"),
            File(context.cacheDir, "media_thumbnails")
        ).forEach { dir ->
            if (dir.exists()) {
                freed += deleteRecursivelyCountingBytes(dir)
            }
        }
        return freed
    }

    private fun pruneDecryptedViewCache(cacheDir: File) {
        val now = System.currentTimeMillis()
        val files = cacheDir.listFiles()?.filter { it.isFile }.orEmpty()
        files.forEach { f ->
            if (f.name.startsWith(".")) {
                if (now - f.lastModified() > 5L * 60L * 1000L) runCatching { f.delete() }
            } else if (now - f.lastModified() > MAX_DECRYPTED_CACHE_AGE_MILLIS) {
                runCatching { f.delete() }
            }
        }
        val remaining = cacheDir.listFiles()?.filter { it.isFile && !it.name.startsWith(".") }.orEmpty()
        if (remaining.size > MAX_DECRYPTED_CACHE_FILES) {
            remaining.sortedBy { it.lastModified() }
                .take(remaining.size - MAX_DECRYPTED_CACHE_FILES)
                .forEach { runCatching { it.delete() } }
        }
    }

    private fun hasKeystoreHeaderPrefix(file: File): Boolean {
        if (!file.exists() || !file.isFile || file.length() < MAGIC_HEADER.size) return false
        return runCatching {
            val head = ByteArray(MAGIC_HEADER.size)
            FileInputStream(file).use { input ->
                readFully(input, head, MAGIC_HEADER.size) && hasKeystoreMagicHeader(head)
            }
        }.getOrDefault(false)
    }

    private fun readFully(input: java.io.InputStream, buf: ByteArray, targetLen: Int): Boolean {
        var read = 0
        while (read < targetLen) {
            val n = input.read(buf, read, targetLen - read)
            if (n < 0) return false
            read += n
        }
        return true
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

    private fun deleteRecursivelyCountingBytes(file: File): Long {
        var bytes = 0L
        if (file.isDirectory) {
            file.listFiles()?.forEach { bytes += deleteRecursivelyCountingBytes(it) }
        }
        val size = if (file.isFile) file.length() else 0L
        if (file.delete()) bytes += size
        return bytes
    }
}
