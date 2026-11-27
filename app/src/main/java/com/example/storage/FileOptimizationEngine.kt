package com.example.storage

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.webkit.MimeTypeMap
import com.example.data.local.AppDatabase
import com.example.data.local.CompanySettings
import com.example.data.local.ManagedFileEntity
import com.example.data.local.OfferMediaHelper
import com.example.forms.AttachmentHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

enum class FileContentCategory {
    IMAGE,
    PDF,
    OFFICE,
    VIDEO,
    AUDIO,
    FONT,
    ARCHIVE,
    OTHER
}

data class ManagedIngestionResult(
    val filePath: String,
    val thumbnailPath: String,
    val mimeType: String,
    val originalSha256: String,
    val currentSha256: String,
    val originalSizeBytes: Long,
    val optimizedSizeBytes: Long,
    val deduplicated: Boolean,
    val optimized: Boolean,
    val category: FileContentCategory
)

data class OrphanFileCandidate(
    val filePath: String,
    val fileName: String,
    val sizeBytes: Long,
    val folderName: String,
    val lastModifiedMillis: Long
)

data class StorageOptimizationStats(
    val totalTrackedFiles: Int = 0,
    val optimizedFilesCount: Int = 0,
    val duplicateHitsCount: Int = 0,
    val totalOriginalBytes: Long = 0L,
    val totalCurrentBytes: Long = 0L,
    val savedByCompressionBytes: Long = 0L,
    val savedByDeduplicationBytes: Long = 0L,
    val thumbnailsCount: Int = 0,
    val thumbnailsSizeBytes: Long = 0L,
    val cacheSizeBytes: Long = 0L,
    val orphanFilesCount: Int = 0,
    val orphanFilesBytes: Long = 0L,
    val orphanCandidates: List<OrphanFileCandidate> = emptyList(),
    val isOptimizing: Boolean = false,
    val isScanningOrphans: Boolean = false,
    val lastErrorMessage: String? = null,
    val lastRunTimestampMillis: Long = 0L
) {
    val totalSavedBytes: Long
        get() = (savedByCompressionBytes + savedByDeduplicationBytes).coerceAtLeast(0L)

    val savingsPercent: Double
        get() {
            val logicalTotal = totalOriginalBytes + savedByDeduplicationBytes
            if (logicalTotal <= 0L) return 0.0
            return ((totalSavedBytes.toDouble() / logicalTotal.toDouble()) * 100.0).coerceIn(0.0, 99.9)
        }
}

data class BatchOptimizationReport(
    val scannedFiles: Int,
    val optimizedCount: Int,
    val skippedAlreadyOptimized: Int,
    val deduplicatedCount: Int,
    val failedCount: Int,
    val bytesSaved: Long,
    val rollbackCount: Int
)

object LocalEncryptedStorageCodec {
    private val MAGIC = byteArrayOf('A'.code.toByte(), 'Q'.code.toByte(), 'L'.code.toByte(), 'E'.code.toByte(), 'N'.code.toByte(), 'C'.code.toByte(), '1'.code.toByte(), 0)
    private const val KEYSTORE_ALIAS = "aqar_plus_local_file_aes_key"
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128
    private const val IV_LENGTH = 12

    @Volatile
    private var jvmFallbackKey: SecretKey? = null

    fun isEncryptedFile(file: File): Boolean {
        if (!file.exists() || !file.isFile || file.length() < MAGIC.size + IV_LENGTH + 16) return false
        return runCatching {
            FileInputStream(file).use { input ->
                val header = ByteArray(MAGIC.size)
                val read = input.read(header)
                read == MAGIC.size && header.contentEquals(MAGIC)
            }
        }.getOrDefault(false)
    }

    fun compressAndEncryptToFile(plainBytes: ByteArray, destFile: File) {
        val compressed = ByteArrayOutputStream().use { baos ->
            GZIPOutputStream(baos).use { gzip ->
                gzip.write(plainBytes)
            }
            baos.toByteArray()
        }
        val key = getOrCreateSecretKey()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        require(iv.size == IV_LENGTH) { "Unexpected GCM IV length: ${iv.size}" }
        val cipherBytes = cipher.doFinal(compressed)

        destFile.parentFile?.mkdirs()
        FileOutputStream(destFile).use { out ->
            out.write(MAGIC)
            out.write(iv)
            out.write(cipherBytes)
        }
    }

    fun decryptAndDecompressFile(encryptedFile: File): ByteArray {
        val all = encryptedFile.readBytes()
        if (all.size <= MAGIC.size + IV_LENGTH + 16 || !all.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)) {
            return all
        }
        val iv = all.copyOfRange(MAGIC.size, MAGIC.size + IV_LENGTH)
        val cipherBytes = all.copyOfRange(MAGIC.size + IV_LENGTH, all.size)
        val key = getOrCreateSecretKey()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val compressed = cipher.doFinal(cipherBytes)
        return GZIPInputStream(ByteArrayInputStream(compressed)).use { it.readBytes() }
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val androidKey = runCatching {
            val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            val existing = ks.getKey(KEYSTORE_ALIAS, null) as? SecretKey
            if (existing != null) return@runCatching existing
            val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
            val spec = KeyGenParameterSpec.Builder(
                KEYSTORE_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
            gen.init(spec)
            gen.generateKey()
        }.getOrNull()
        if (androidKey != null) return androidKey

        // Pure JVM fallback used only when AndroidKeyStore provider is unavailable (e.g. unit tests)
        return jvmFallbackKey ?: synchronized(this) {
            jvmFallbackKey ?: KeyGenerator.getInstance("AES").apply {
                init(256, SecureRandom())
            }.generateKey().also { jvmFallbackKey = it }
        }
    }
}

object FileOptimizationEngine {

    private const val DOC_IMAGE_MAX_DIM = 1600
    private const val PHOTO_IMAGE_MAX_DIM = 1280
    private const val THUMB_MAX_DIM = 256
    private const val IMAGE_QUALITY_DOC = 84
    private const val IMAGE_QUALITY_PHOTO = 80
    private const val THUMB_QUALITY = 76
    private const val BUFFER_SIZE = 16 * 1024

    private val seqCounter = AtomicInteger(0)

    private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "bmp", "heic", "heif", "gif")
    private val OFFICE_EXTENSIONS = setOf("doc", "docx", "xls", "xlsx", "ppt", "pptx", "csv", "txt")
    private val VIDEO_EXTENSIONS = setOf("mp4", "mov", "mkv", "webm", "3gp", "m4v", "avi", "ts", "mpeg", "mpg")
    private val AUDIO_EXTENSIONS = setOf("mp3", "m4a", "wav", "aac", "ogg", "flac", "amr")
    private val FONT_EXTENSIONS = setOf("ttf", "otf", "ttc")
    private val ARCHIVE_EXTENSIONS = setOf("zip", "rar", "7z", "gz")

    fun thumbnailsDir(context: Context): File =
        File(context.filesDir, "thumbnails").apply { if (!exists()) mkdirs() }

    fun managedSubdirs(context: Context): List<File> = listOf(
        File(context.filesDir, "documents"),
        File(context.filesDir, "smart_form_attachments"),
        File(context.filesDir, "ms_todo_attachments"),
        File(context.filesDir, "restored_backup_files"),
        File(context.filesDir, "custom_fonts")
    )

    fun classifyFile(fileNameOrPath: String, mimeType: String): FileContentCategory {
        val ext = fileNameOrPath.substringBefore('?').substringAfterLast('.', "").lowercase()
        val lowerMime = mimeType.lowercase()
        return when {
            lowerMime == "application/pdf" || ext == "pdf" -> FileContentCategory.PDF
            lowerMime.startsWith("image/") || ext in IMAGE_EXTENSIONS -> FileContentCategory.IMAGE
            lowerMime.startsWith("video/") || ext in VIDEO_EXTENSIONS -> FileContentCategory.VIDEO
            lowerMime.startsWith("audio/") || ext in AUDIO_EXTENSIONS -> FileContentCategory.AUDIO
            ext in FONT_EXTENSIONS || lowerMime.contains("font") -> FileContentCategory.FONT
            ext in OFFICE_EXTENSIONS ||
                lowerMime.contains("officedocument") ||
                lowerMime.contains("msword") ||
                lowerMime.contains("ms-excel") -> FileContentCategory.OFFICE
            ext in ARCHIVE_EXTENSIONS || lowerMime == "application/zip" -> FileContentCategory.ARCHIVE
            else -> FileContentCategory.OTHER
        }
    }

    fun isAlreadyCompressedExtension(extOrPath: String): Boolean {
        val ext = extOrPath.substringBefore('?').substringAfterLast('.', "").lowercase()
        return ext in setOf(
            "jpg", "jpeg", "png", "webp", "gif", "heic", "heif",
            "pdf", "docx", "xlsx", "pptx", "zip", "gz", "7z", "rar",
            "mp4", "mov", "mkv", "webm", "m4v", "mp3", "m4a", "aac", "ogg"
        )
    }

    fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(BUFFER_SIZE)
        FileInputStream(file).buffered(BUFFER_SIZE).use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun resolveDisplayImageModel(context: Context, rawPath: String, preferThumbnail: Boolean = true): File? {
        val clean = rawPath.trim()
        if (clean.isBlank()) return null
        val candidate = File(clean)
        if (!candidate.exists() || !candidate.isFile || candidate.length() <= 0L) return null
        if (preferThumbnail) {
            val thumbDir = File(context.filesDir, "thumbnails")
            if (thumbDir.exists()) {
                val quickKey = clean.hashCode().toUInt().toString(16)
                val byPathThumb = File(thumbDir, "p_${quickKey}.jpg")
                if (byPathThumb.exists() && byPathThumb.length() > 0L) {
                    return byPathThumb
                }
            }
        }
        return candidate
    }

    suspend fun resolveThumbnailOrOriginal(
        context: Context,
        db: AppDatabase,
        rawPath: String
    ): File? = withContext(Dispatchers.IO) {
        val clean = rawPath.trim()
        if (clean.isBlank()) return@withContext null
        val managed = runCatching { db.managedFileDao().getByFilePath(clean) }.getOrNull()
        val thumbPath = managed?.thumbnailPath.orEmpty()
        if (thumbPath.isNotBlank()) {
            val thumbFile = File(thumbPath)
            if (thumbFile.exists() && thumbFile.length() > 0L) {
                return@withContext thumbFile
            }
        }
        resolveDisplayImageModel(context, clean, preferThumbnail = true)
    }

    fun decodeSampledBitmap(
        filePath: String,
        maxWidthPx: Int,
        maxHeightPx: Int
    ): Bitmap? {
        if (filePath.isBlank()) return null
        val file = File(filePath)
        if (!file.exists() || !file.isFile || file.length() <= 0L) return null

        val plainBytes: ByteArray? = if (LocalEncryptedStorageCodec.isEncryptedFile(file)) {
            runCatching { LocalEncryptedStorageCodec.decryptAndDecompressFile(file) }.getOrNull()
        } else null

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        if (plainBytes != null) {
            BitmapFactory.decodeByteArray(plainBytes, 0, plainBytes.size, bounds)
        } else {
            BitmapFactory.decodeFile(file.absolutePath, bounds)
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val sampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxWidthPx, maxHeightPx)
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = if (plainBytes != null) {
            BitmapFactory.decodeByteArray(plainBytes, 0, plainBytes.size, decodeOpts)
        } else {
            BitmapFactory.decodeFile(file.absolutePath, decodeOpts)
        } ?: return null

        val rotated = if (plainBytes == null) applyExifRotationIfNeeded(decoded, file) else decoded
        return scaleDownBitmapIfNeeded(rotated, maxOf(maxWidthPx, maxHeightPx))
    }

    suspend fun ingestUri(
        context: Context,
        db: AppDatabase,
        uri: Uri,
        prefix: String,
        subDirName: String = "documents",
        autoOptimize: Boolean = true,
        compressBeforeEncrypt: Boolean = false
    ): ManagedIngestionResult? = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        AttachmentHelper.takePersistableReadPermissionIfPossible(context, uri)
        val displayName = queryDisplayName(context, uri)
        val (ext, effectiveMime) = resolveExtensionAndMime(context, uri, prefix, displayName)
        val category = classifyFile("file.$ext", effectiveMime)
        val destDir = File(context.filesDir, subDirName).apply { if (!exists()) mkdirs() }
        val stagingFile = File(
            context.cacheDir,
            "ingest_${System.currentTimeMillis()}_${seqCounter.incrementAndGet()}_${UUID.randomUUID().toString().take(6)}.$ext"
        )

        try {
            val stream = resolver.openInputStream(uri) ?: return@withContext null
            val digest = MessageDigest.getInstance("SHA-256")
            var rawSize = 0L
            val buffer = ByteArray(BUFFER_SIZE)
            stream.use { input ->
                FileOutputStream(stagingFile).buffered(BUFFER_SIZE).use { out ->
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        digest.update(buffer, 0, read)
                        out.write(buffer, 0, read)
                        rawSize += read
                    }
                }
            }
            if (rawSize <= 0L || !stagingFile.exists() || stagingFile.length() <= 0L) {
                stagingFile.delete()
                return@withContext null
            }

            val rawSha256 = digest.digest().joinToString("") { "%02x".format(it) }
            val result = ingestLocalFileInternal(
                context = context,
                db = db,
                sourceFile = stagingFile,
                rawSha256 = rawSha256,
                originalSizeBytes = rawSize,
                prefix = prefix,
                ext = ext,
                mimeType = effectiveMime,
                category = category,
                destDir = destDir,
                autoOptimize = autoOptimize,
                compressBeforeEncrypt = compressBeforeEncrypt
            )
            stagingFile.delete()
            result
        } catch (t: Throwable) {
            stagingFile.delete()
            null
        }
    }

    suspend fun ingestExistingTempFile(
        context: Context,
        db: AppDatabase,
        tempFile: File,
        prefix: String,
        ext: String,
        mimeType: String,
        destDir: File,
        autoOptimize: Boolean = true,
        compressBeforeEncrypt: Boolean = false
    ): ManagedIngestionResult? = withContext(Dispatchers.IO) {
        if (!tempFile.exists() || !tempFile.isFile || tempFile.length() <= 0L) return@withContext null
        val rawSha256 = computeSha256(tempFile)
        val rawSize = tempFile.length()
        val category = classifyFile("file.$ext", mimeType)
        ingestLocalFileInternal(
            context = context,
            db = db,
            sourceFile = tempFile,
            rawSha256 = rawSha256,
            originalSizeBytes = rawSize,
            prefix = prefix,
            ext = ext,
            mimeType = mimeType,
            category = category,
            destDir = destDir,
            autoOptimize = autoOptimize,
            compressBeforeEncrypt = compressBeforeEncrypt
        )
    }

    private suspend fun ingestLocalFileInternal(
        context: Context,
        db: AppDatabase,
        sourceFile: File,
        rawSha256: String,
        originalSizeBytes: Long,
        prefix: String,
        ext: String,
        mimeType: String,
        category: FileContentCategory,
        destDir: File,
        autoOptimize: Boolean,
        compressBeforeEncrypt: Boolean
    ): ManagedIngestionResult {
        val dao = db.managedFileDao()
        val now = System.currentTimeMillis()

        // 1. Exact SHA-256 deduplication check before writing new file (guarded by category/type/encryption compatibility)
        val existing = dao.getBySha256(rawSha256)
        if (existing != null &&
            existing.filePath.isNotBlank() &&
            canReuseExistingManagedFile(existing, prefix, ext, mimeType, category, autoOptimize, compressBeforeEncrypt)
        ) {
            val existingFile = File(existing.filePath)
            if (existingFile.exists() && existingFile.length() > 0L) {
                val verifiedSha = computeSha256(existingFile)
                if (verifiedSha.equals(existing.currentSha256, ignoreCase = true)) {
                    val ensuredThumb = existing.thumbnailPath.takeIf {
                        it.isNotBlank() && File(it).let { f -> f.exists() && f.length() > 0L }
                    } ?: generateThumbnailForFile(context, existingFile, existing.currentSha256, category).orEmpty()
                    dao.upsertManagedFile(
                        existing.copy(
                            thumbnailPath = ensuredThumb,
                            duplicateHitCount = existing.duplicateHitCount + 1,
                            deduplicatedSavedBytes = existing.deduplicatedSavedBytes + originalSizeBytes,
                            updatedAtMillis = now
                        )
                    )
                    return ManagedIngestionResult(
                        filePath = existingFile.absolutePath,
                        thumbnailPath = ensuredThumb,
                        mimeType = existing.mimeType,
                        originalSha256 = existing.originalSha256,
                        currentSha256 = existing.currentSha256,
                        originalSizeBytes = originalSizeBytes,
                        optimizedSizeBytes = existing.optimizedSizeBytes,
                        deduplicated = true,
                        optimized = existing.isOptimized,
                        category = category
                    )
                }
            }
        }

        // 2. Optimize based on category & policy
        var finalExt = ext
        var finalMime = mimeType
        var didOptimize = false
        var encryptedAtRest = false
        var compressedBeforeEncrypt = false
        val optCandidate = File(
            context.cacheDir,
            "opt_${System.currentTimeMillis()}_${seqCounter.incrementAndGet()}.tmp"
        )

        try {
            val preparedFile: File = if (autoOptimize && category == FileContentCategory.IMAGE) {
                val maxDim = resolveTargetDimensionForPrefix(prefix)
                val isDocImage = maxDim >= DOC_IMAGE_MAX_DIM
                val optimizedOk = tryOptimizeImage(
                    sourceFile = sourceFile,
                    destFile = optCandidate,
                    maxDimension = maxDim,
                    quality = if (isDocImage) IMAGE_QUALITY_DOC else IMAGE_QUALITY_PHOTO,
                    sourceMime = mimeType
                )
                if (optimizedOk.success && optCandidate.exists() && optCandidate.length() > 0L && optCandidate.length() < originalSizeBytes) {
                    didOptimize = true
                    finalExt = optimizedOk.extension
                    finalMime = optimizedOk.mimeType
                    optCandidate
                } else {
                    sourceFile
                }
            } else {
                // PDF, Office, Video, Audio, Font, Archive -> preserve intact without risky recompression
                didOptimize = category in setOf(FileContentCategory.PDF, FileContentCategory.OFFICE, FileContentCategory.ARCHIVE)
                sourceFile
            }

            val seq = seqCounter.incrementAndGet()
            val shortId = UUID.randomUUID().toString().substring(0, 6)
            val destFile = File(destDir, "${prefix}_${now}_${seq}_$shortId.$finalExt")

            if (compressBeforeEncrypt && category != FileContentCategory.FONT) {
                val bytes = preparedFile.readBytes()
                LocalEncryptedStorageCodec.compressAndEncryptToFile(bytes, destFile)
                encryptedAtRest = true
                compressedBeforeEncrypt = true
                didOptimize = true
            } else {
                preparedFile.inputStream().buffered(BUFFER_SIZE).use { input ->
                    destFile.outputStream().buffered(BUFFER_SIZE).use { output ->
                        input.copyTo(output, BUFFER_SIZE)
                    }
                }
            }

            val currentSha = computeSha256(destFile)
            val currentSize = destFile.length()

            // Post-optimization deduplication: if optimized output matches an existing compatible file
            val postOptExisting = dao.getBySha256(currentSha)
            if (postOptExisting != null &&
                postOptExisting.filePath != destFile.absolutePath &&
                canReuseExistingManagedFile(postOptExisting, prefix, finalExt, finalMime, category, autoOptimize, encryptedAtRest)
            ) {
                val existingFile = File(postOptExisting.filePath)
                if (existingFile.exists() && existingFile.length() > 0L &&
                    computeSha256(existingFile).equals(postOptExisting.currentSha256, ignoreCase = true)
                ) {
                    destFile.delete()
                    val ensuredThumb = postOptExisting.thumbnailPath.takeIf {
                        it.isNotBlank() && File(it).exists()
                    } ?: generateThumbnailForFile(context, existingFile, postOptExisting.currentSha256, category).orEmpty()
                    dao.upsertManagedFile(
                        postOptExisting.copy(
                            thumbnailPath = ensuredThumb,
                            duplicateHitCount = postOptExisting.duplicateHitCount + 1,
                            deduplicatedSavedBytes = postOptExisting.deduplicatedSavedBytes + originalSizeBytes,
                            updatedAtMillis = now
                        )
                    )
                    return ManagedIngestionResult(
                        filePath = existingFile.absolutePath,
                        thumbnailPath = ensuredThumb,
                        mimeType = postOptExisting.mimeType,
                        originalSha256 = rawSha256,
                        currentSha256 = postOptExisting.currentSha256,
                        originalSizeBytes = originalSizeBytes,
                        optimizedSizeBytes = postOptExisting.optimizedSizeBytes,
                        deduplicated = true,
                        optimized = postOptExisting.isOptimized,
                        category = category
                    )
                }
            }

            val thumbPath = if (!encryptedAtRest) {
                generateThumbnailForFile(context, destFile, currentSha, category).orEmpty()
            } else ""

            val entity = ManagedFileEntity(
                filePath = destFile.absolutePath,
                thumbnailPath = thumbPath,
                originalSha256 = rawSha256,
                currentSha256 = currentSha,
                mimeType = finalMime,
                fileCategory = category.name,
                originalSizeBytes = originalSizeBytes,
                optimizedSizeBytes = currentSize,
                isOptimized = didOptimize,
                isCompressedBeforeEncrypt = compressedBeforeEncrypt,
                isEncryptedAtRest = encryptedAtRest,
                duplicateHitCount = 0,
                deduplicatedSavedBytes = 0L,
                lastError = "",
                createdAtMillis = now,
                updatedAtMillis = now
            )
            dao.upsertManagedFile(entity)

            return ManagedIngestionResult(
                filePath = destFile.absolutePath,
                thumbnailPath = thumbPath,
                mimeType = finalMime,
                originalSha256 = rawSha256,
                currentSha256 = currentSha,
                originalSizeBytes = originalSizeBytes,
                optimizedSizeBytes = currentSize,
                deduplicated = false,
                optimized = didOptimize,
                category = category
            )
        } finally {
            optCandidate.delete()
        }
    }

    private data class ImageOptimizeOutcome(
        val success: Boolean,
        val extension: String = "webp",
        val mimeType: String = "image/webp"
    )

    private fun resolveTargetDimensionForPrefix(prefix: String): Int {
        val lower = prefix.lowercase()
        return if (lower.startsWith("prop") || lower.startsWith("offer") || lower.contains("logo")) {
            PHOTO_IMAGE_MAX_DIM
        } else {
            DOC_IMAGE_MAX_DIM
        }
    }

    private fun canReuseExistingManagedFile(
        existing: ManagedFileEntity,
        prefix: String,
        ext: String,
        mimeType: String,
        category: FileContentCategory,
        autoOptimize: Boolean,
        encryptedAtRest: Boolean
    ): Boolean {
        if (!existing.fileCategory.equals(category.name, ignoreCase = true)) return false
        if (existing.isEncryptedAtRest != encryptedAtRest) return false
        if (category != FileContentCategory.IMAGE || !existing.isOptimized || !autoOptimize) {
            val existingExt = File(existing.filePath).extension
            if (!existingExt.equals(ext, ignoreCase = true)) return false
            if (!existing.mimeType.equals(mimeType, ignoreCase = true)) return false
            return true
        }
        val incomingMaxDim = resolveTargetDimensionForPrefix(prefix)
        val existingName = File(existing.filePath).name
        val existingMaxDim = resolveTargetDimensionForPrefix(existingName)
        return existingMaxDim >= incomingMaxDim
    }

    private fun tryOptimizeImage(
        sourceFile: File,
        destFile: File,
        maxDimension: Int,
        quality: Int,
        sourceMime: String
    ): ImageOptimizeOutcome {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(sourceFile.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            return ImageOptimizeOutcome(success = false)
        }

        val sampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxDimension, maxDimension)
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        var decoded: Bitmap? = null
        var oriented: Bitmap? = null
        var scaled: Bitmap? = null
        return try {
            decoded = BitmapFactory.decodeFile(sourceFile.absolutePath, opts) ?: return ImageOptimizeOutcome(false)
            oriented = applyExifRotationIfNeeded(decoded, sourceFile)
            scaled = scaleDownBitmapIfNeeded(oriented, maxDimension)
            val hasAlpha = scaled.hasAlpha() && sourceMime.lowercase().contains("png")

            val format: Bitmap.CompressFormat
            val ext: String
            val outMime: String
            val targetQuality: Int

            if (hasAlpha) {
                format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    Bitmap.CompressFormat.WEBP_LOSSLESS
                } else {
                    Bitmap.CompressFormat.PNG
                }
                ext = if (format == Bitmap.CompressFormat.PNG) "png" else "webp"
                outMime = if (ext == "png") "image/png" else "image/webp"
                targetQuality = 95
            } else {
                format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    Bitmap.CompressFormat.WEBP_LOSSY
                } else {
                    @Suppress("DEPRECATION")
                    Bitmap.CompressFormat.WEBP
                }
                ext = "webp"
                outMime = "image/webp"
                targetQuality = quality
            }

            FileOutputStream(destFile).buffered(BUFFER_SIZE).use { out ->
                val ok = scaled.compress(format, targetQuality, out)
                if (!ok) return ImageOptimizeOutcome(false)
            }
            ImageOptimizeOutcome(success = true, extension = ext, mimeType = outMime)
        } catch (_: Throwable) {
            ImageOptimizeOutcome(success = false)
        } finally {
            if (scaled != null && scaled !== oriented && scaled !== decoded && !scaled.isRecycled) {
                scaled.recycle()
            }
            if (oriented != null && oriented !== decoded && !oriented.isRecycled) {
                oriented.recycle()
            }
            if (decoded != null && !decoded.isRecycled) {
                decoded.recycle()
            }
        }
    }

    fun generateThumbnailForFile(
        context: Context,
        sourceFile: File,
        sha256: String,
        category: FileContentCategory
    ): String? {
        if (!sourceFile.exists() || !sourceFile.isFile || sourceFile.length() <= 0L) return null
        if (LocalEncryptedStorageCodec.isEncryptedFile(sourceFile)) return null
        val thumbDir = thumbnailsDir(context)
        val thumbKey = sha256.take(16).ifBlank { sourceFile.absolutePath.hashCode().toUInt().toString(16) }
        val thumbFile = File(thumbDir, "t_${thumbKey}.jpg")
        val pathThumbFile = File(thumbDir, "p_${sourceFile.absolutePath.hashCode().toUInt().toString(16)}.jpg")
        if (thumbFile.exists() && thumbFile.length() > 0L) {
            if (!pathThumbFile.exists()) {
                runCatching { thumbFile.copyTo(pathThumbFile, overwrite = true) }
            }
            return thumbFile.absolutePath
        }

        val bitmap = when (category) {
            FileContentCategory.IMAGE -> decodeSampledBitmap(sourceFile.absolutePath, THUMB_MAX_DIM, THUMB_MAX_DIM)
            FileContentCategory.PDF -> renderPdfFirstPageThumbnail(sourceFile)
            FileContentCategory.VIDEO -> extractVideoFrameThumbnail(sourceFile)
            else -> null
        } ?: return null

        return try {
            FileOutputStream(thumbFile).buffered(BUFFER_SIZE).use { out ->
                if (!bitmap.compress(Bitmap.CompressFormat.JPEG, THUMB_QUALITY, out)) {
                    thumbFile.delete()
                    return null
                }
            }
            runCatching { thumbFile.copyTo(pathThumbFile, overwrite = true) }
            thumbFile.absolutePath
        } catch (_: Throwable) {
            thumbFile.delete()
            null
        } finally {
            if (!bitmap.isRecycled) bitmap.recycle()
        }
    }

    private fun renderPdfFirstPageThumbnail(pdfFile: File): Bitmap? {
        var pfd: ParcelFileDescriptor? = null
        var renderer: PdfRenderer? = null
        var page: PdfRenderer.Page? = null
        return try {
            pfd = ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY)
            renderer = PdfRenderer(pfd)
            if (renderer.pageCount <= 0) return null
            page = renderer.openPage(0)
            val aspect = if (page.height > 0) page.width.toFloat() / page.height.toFloat() else 1f
            val targetW = if (aspect >= 1f) THUMB_MAX_DIM else (THUMB_MAX_DIM * aspect).toInt().coerceAtLeast(64)
            val targetH = if (aspect >= 1f) (THUMB_MAX_DIM / aspect).toInt().coerceAtLeast(64) else THUMB_MAX_DIM
            val bitmap = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(android.graphics.Color.WHITE)
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            bitmap
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { page?.close() }
            runCatching { renderer?.close() }
            runCatching { pfd?.close() }
        }
    }

    private fun extractVideoFrameThumbnail(videoFile: File): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(videoFile.absolutePath)
            val raw = retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) ?: return null
            scaleDownBitmapIfNeeded(raw, THUMB_MAX_DIM)
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    suspend fun collectAllReferencedPaths(
        db: AppDatabase,
        settings: CompanySettings
    ): Set<String> = withContext(Dispatchers.IO) {
        val refs = linkedSetOf<String>()

        fun addIfLocal(raw: String) {
            val trimmed = raw.trim()
            if (trimmed.isBlank()) return
            if (trimmed.startsWith("http://", true) ||
                trimmed.startsWith("https://", true) ||
                trimmed.startsWith("content://", true)
            ) {
                return
            }
            val file = File(trimmed)
            refs.add(runCatching { file.canonicalPath }.getOrDefault(file.absolutePath))
        }

        fun addPipeJoined(joined: String) {
            joined.split("|").forEach { addIfLocal(it) }
        }

        fun addDoubleSemiPaths(joined: String) {
            joined.split(";;").forEach { addIfLocal(it) }
        }

        fun addDoubleSemiPathMime(joined: String) {
            joined.split(";;").forEach { entry ->
                val trimmed = entry.trim()
                if (trimmed.isNotBlank()) {
                    addIfLocal(trimmed.substringBefore('|'))
                }
            }
        }

        addIfLocal(settings.logoPath)
        addIfLocal(settings.customFontPath)

        db.propertyDao().getAllPropertiesOnce().forEach { addIfLocal(it.imagePath) }
        db.tenantDao().getAllTenantsOnce().forEach { t ->
            addIfLocal(t.idDocumentPath)
            addDoubleSemiPaths(t.idDocumentPathsJoined)
            addIfLocal(t.contractDocumentPath)
            addDoubleSemiPathMime(t.contractDocumentPathsJoined)
            addDoubleSemiPathMime(t.commercialRegistrationPathsJoined)
            addDoubleSemiPathMime(t.extraDocumentsJoined)
        }
        db.marketingOfferDao().getAllOffersOnce().forEach { offer ->
            addPipeJoined(offer.photoPathsJoined)
            addPipeJoined(offer.videoPath)
            addPipeJoined(offer.orderedMediaPathsJoined)
        }
        db.marketingLeadDao().getAllLeadsOnce().forEach { addIfLocal(it.idDocumentPath) }
        db.importedAttachmentDao().getAllAttachmentsOnce().forEach { addIfLocal(it.localPath) }
        db.formDraftDao().getAllDraftsOnce().forEach { draft ->
            runCatching {
                val root = JSONObject(draft.attachmentsJson)
                val keys = root.keys()
                while (keys.hasNext()) {
                    val arr = root.optJSONArray(keys.next()) ?: continue
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        addIfLocal(obj.optString("uriOrPath", ""))
                    }
                }
            }
        }
        db.legalActionDao().getAllLegalActionsOnce().forEach { addDoubleSemiPathMime(it.attachmentsJoined) }
        db.legalActionEventDao().getAllEventsOnce().forEach { addDoubleSemiPathMime(it.attachmentsJoined) }

        refs
    }

    suspend fun safeDeleteFileIfUnreferenced(
        context: Context,
        db: AppDatabase,
        settings: CompanySettings,
        targetPath: String
    ): Boolean = withContext(Dispatchers.IO) {
        val clean = targetPath.trim()
        if (clean.isBlank()) return@withContext false
        val targetFile = File(clean)
        val canonicalTarget = runCatching { targetFile.canonicalPath }.getOrDefault(targetFile.absolutePath)
        val activeRefs = collectAllReferencedPaths(db, settings)
        if (canonicalTarget in activeRefs || clean in activeRefs) {
            return@withContext false
        }

        val managed = db.managedFileDao().getByFilePath(clean)
            ?: db.managedFileDao().getByFilePath(canonicalTarget)
        val thumbPath = managed?.thumbnailPath.orEmpty()
        if (thumbPath.isNotBlank()) {
            File(thumbPath).delete()
        }
        val pathThumb = File(thumbnailsDir(context), "p_${clean.hashCode().toUInt().toString(16)}.jpg")
        pathThumb.delete()

        db.managedFileDao().deleteByFilePath(clean)
        if (canonicalTarget != clean) {
            db.managedFileDao().deleteByFilePath(canonicalTarget)
        }
        if (targetFile.exists()) targetFile.delete() else true
    }

    suspend fun scanOrphanFiles(
        context: Context,
        db: AppDatabase,
        settings: CompanySettings
    ): List<OrphanFileCandidate> = withContext(Dispatchers.IO) {
        val activeRefs = collectAllReferencedPaths(db, settings)
        val candidates = mutableListOf<OrphanFileCandidate>()
        for (dir in managedSubdirs(context)) {
            if (!dir.exists()) continue
            dir.walkTopDown()
                .filter { it.isFile }
                .forEach { file ->
                    val canonical = runCatching { file.canonicalPath }.getOrDefault(file.absolutePath)
                    if (canonical !in activeRefs && file.absolutePath !in activeRefs) {
                        candidates.add(
                            OrphanFileCandidate(
                                filePath = file.absolutePath,
                                fileName = file.name,
                                sizeBytes = file.length(),
                                folderName = dir.name,
                                lastModifiedMillis = file.lastModified()
                            )
                        )
                    }
                }
        }
        candidates.sortedByDescending { it.sizeBytes }
    }

    suspend fun cleanOrphanFiles(
        context: Context,
        db: AppDatabase,
        settings: CompanySettings,
        selectedPaths: List<String>
    ): Int = withContext(Dispatchers.IO) {
        var deleted = 0
        for (path in selectedPaths) {
            if (safeDeleteFileIfUnreferenced(context, db, settings, path)) {
                deleted++
            }
        }
        deleted
    }

    suspend fun optimizeExistingManagedFiles(
        context: Context,
        db: AppDatabase,
        settings: CompanySettings
    ): BatchOptimizationReport = withContext(Dispatchers.IO) {
        val dao = db.managedFileDao()
        val referenced = collectAllReferencedPaths(db, settings)
        val allPaths = linkedSetOf<String>()
        allPaths.addAll(referenced)
        dao.getAllManagedFilesOnce().forEach { allPaths.add(it.filePath) }

        var scanned = 0
        var optimized = 0
        var skipped = 0
        val deduplicated = 0
        var failed = 0
        var savedBytes = 0L
        var rollbackCount = 0

        for (rawPath in allPaths) {
            val file = File(rawPath)
            if (!file.exists() || !file.isFile || file.length() <= 0L) continue
            scanned++

            val existing = dao.getByFilePath(file.absolutePath)
            val ext = file.extension.lowercase()
            val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
                ?: OfferMediaHelper.inferMediaMimeType(file.name, "application/octet-stream")
            val category = classifyFile(file.name, mime)

            if (existing != null && existing.isOptimized) {
                if (existing.thumbnailPath.isBlank() && category in setOf(FileContentCategory.IMAGE, FileContentCategory.PDF, FileContentCategory.VIDEO)) {
                    val generatedThumb = generateThumbnailForFile(context, file, existing.currentSha256, category).orEmpty()
                    if (generatedThumb.isNotBlank()) {
                        dao.upsertManagedFile(existing.copy(thumbnailPath = generatedThumb, updatedAtMillis = System.currentTimeMillis()))
                    }
                }
                skipped++
                continue
            }

            if (category != FileContentCategory.IMAGE) {
                val sha = computeSha256(file)
                val thumb = generateThumbnailForFile(context, file, sha, category).orEmpty()
                dao.upsertManagedFile(
                    ManagedFileEntity(
                        id = existing?.id ?: 0L,
                        filePath = file.absolutePath,
                        thumbnailPath = thumb,
                        originalSha256 = existing?.originalSha256 ?: sha,
                        currentSha256 = sha,
                        mimeType = mime,
                        fileCategory = category.name,
                        originalSizeBytes = existing?.originalSizeBytes ?: file.length(),
                        optimizedSizeBytes = file.length(),
                        isOptimized = true,
                        duplicateHitCount = existing?.duplicateHitCount ?: 0,
                        deduplicatedSavedBytes = existing?.deduplicatedSavedBytes ?: 0L,
                        createdAtMillis = existing?.createdAtMillis ?: System.currentTimeMillis(),
                        updatedAtMillis = System.currentTimeMillis()
                    )
                )
                skipped++
                continue
            }

            // Safely optimize unoptimized image with backup + SHA-256 verification + rollback
            if (LocalEncryptedStorageCodec.isEncryptedFile(file)) {
                skipped++
                continue
            }
            val origBytes = file.length()
            val origSha = existing?.originalSha256 ?: computeSha256(file)
            val maxDim = resolveTargetDimensionForPrefix(file.name)
            val rollbackFile = File(context.cacheDir, "rb_${System.currentTimeMillis()}_${file.name}.bak")
            val optTmp = File(context.cacheDir, "opt_${System.currentTimeMillis()}_${file.name}.tmp")
            try {
                val outcome = tryOptimizeImage(
                    sourceFile = file,
                    destFile = optTmp,
                    maxDimension = maxDim,
                    quality = if (maxDim >= DOC_IMAGE_MAX_DIM) IMAGE_QUALITY_DOC else IMAGE_QUALITY_PHOTO,
                    sourceMime = mime
                )
                if (outcome.success && optTmp.exists() && optTmp.length() > 0L && optTmp.length() < (origBytes * 0.96).toLong()) {
                    // Verify optimized bitmap is readable before replacing original
                    val verifyBounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(optTmp.absolutePath, verifyBounds)
                    if (verifyBounds.outWidth <= 0 || verifyBounds.outHeight <= 0) {
                        throw IllegalStateException("Optimized image failed decode verification")
                    }
                    val newSha = computeSha256(optTmp)
                    file.copyTo(rollbackFile, overwrite = true)
                    optTmp.copyTo(file, overwrite = true)
                    val verifiedTargetSha = computeSha256(file)
                    if (!verifiedTargetSha.equals(newSha, ignoreCase = true)) {
                        rollbackFile.copyTo(file, overwrite = true)
                        rollbackCount++
                        throw IllegalStateException("SHA-256 mismatch after atomic replace")
                    }
                    val newSize = file.length()
                    val thumb = generateThumbnailForFile(context, file, newSha, FileContentCategory.IMAGE).orEmpty()
                    dao.upsertManagedFile(
                        ManagedFileEntity(
                            id = existing?.id ?: 0L,
                            filePath = file.absolutePath,
                            thumbnailPath = thumb,
                            originalSha256 = origSha,
                            currentSha256 = newSha,
                            mimeType = outcome.mimeType,
                            fileCategory = FileContentCategory.IMAGE.name,
                            originalSizeBytes = existing?.originalSizeBytes ?: origBytes,
                            optimizedSizeBytes = newSize,
                            isOptimized = true,
                            duplicateHitCount = existing?.duplicateHitCount ?: 0,
                            deduplicatedSavedBytes = existing?.deduplicatedSavedBytes ?: 0L,
                            lastError = "",
                            createdAtMillis = existing?.createdAtMillis ?: System.currentTimeMillis(),
                            updatedAtMillis = System.currentTimeMillis()
                        )
                    )
                    savedBytes += (origBytes - newSize).coerceAtLeast(0L)
                    optimized++
                } else {
                    val thumb = generateThumbnailForFile(context, file, origSha, FileContentCategory.IMAGE).orEmpty()
                    dao.upsertManagedFile(
                        ManagedFileEntity(
                            id = existing?.id ?: 0L,
                            filePath = file.absolutePath,
                            thumbnailPath = thumb,
                            originalSha256 = origSha,
                            currentSha256 = origSha,
                            mimeType = mime,
                            fileCategory = FileContentCategory.IMAGE.name,
                            originalSizeBytes = existing?.originalSizeBytes ?: origBytes,
                            optimizedSizeBytes = origBytes,
                            isOptimized = true,
                            duplicateHitCount = existing?.duplicateHitCount ?: 0,
                            deduplicatedSavedBytes = existing?.deduplicatedSavedBytes ?: 0L,
                            lastError = "",
                            createdAtMillis = existing?.createdAtMillis ?: System.currentTimeMillis(),
                            updatedAtMillis = System.currentTimeMillis()
                        )
                    )
                    skipped++
                }
            } catch (t: Throwable) {
                if (rollbackFile.exists() && rollbackFile.length() > 0L) {
                    runCatching {
                        rollbackFile.copyTo(file, overwrite = true)
                        rollbackCount++
                    }
                }
                failed++
                dao.upsertManagedFile(
                    ManagedFileEntity(
                        id = existing?.id ?: 0L,
                        filePath = file.absolutePath,
                        thumbnailPath = existing?.thumbnailPath.orEmpty(),
                        originalSha256 = origSha,
                        currentSha256 = origSha,
                        mimeType = mime,
                        fileCategory = FileContentCategory.IMAGE.name,
                        originalSizeBytes = existing?.originalSizeBytes ?: origBytes,
                        optimizedSizeBytes = file.length(),
                        isOptimized = false,
                        duplicateHitCount = existing?.duplicateHitCount ?: 0,
                        deduplicatedSavedBytes = existing?.deduplicatedSavedBytes ?: 0L,
                        lastError = t.localizedMessage ?: "Optimization failed",
                        createdAtMillis = existing?.createdAtMillis ?: System.currentTimeMillis(),
                        updatedAtMillis = System.currentTimeMillis()
                    )
                )
            } finally {
                optTmp.delete()
                rollbackFile.delete()
            }
        }

        BatchOptimizationReport(
            scannedFiles = scanned,
            optimizedCount = optimized,
            skippedAlreadyOptimized = skipped,
            deduplicatedCount = deduplicated,
            failedCount = failed,
            bytesSaved = savedBytes,
            rollbackCount = rollbackCount
        )
    }

    suspend fun computeStorageDashboardStats(
        context: Context,
        db: AppDatabase,
        settings: CompanySettings,
        includeOrphanScan: Boolean = true
    ): StorageOptimizationStats = withContext(Dispatchers.IO) {
        val managedRows = db.managedFileDao().getAllManagedFilesOnce()
        val trackedByPath = managedRows.associateBy { it.filePath }
        val referenced = collectAllReferencedPaths(db, settings)

        // Include any untracked local referenced files so stats always mirror real disk state
        var totalTracked = 0
        var optimizedCount = 0
        var duplicateHits = 0
        var totalOrig = 0L
        var totalCurr = 0L
        var dedupSaved = 0L

        val visited = hashSetOf<String>()
        managedRows.forEach { row ->
            val file = File(row.filePath)
            if (!file.exists()) return@forEach
            visited.add(row.filePath)
            totalTracked++
            if (row.isOptimized) optimizedCount++
            duplicateHits += row.duplicateHitCount
            totalOrig += maxOf(row.originalSizeBytes, file.length())
            totalCurr += file.length()
            dedupSaved += row.deduplicatedSavedBytes
        }

        referenced.forEach { refPath ->
            if (refPath in visited) return@forEach
            val file = File(refPath)
            if (!file.exists() || !file.isFile) return@forEach
            val row = trackedByPath[refPath]
            totalTracked++
            if (row?.isOptimized == true) optimizedCount++
            totalOrig += file.length()
            totalCurr += file.length()
        }

        val thumbDir = File(context.filesDir, "thumbnails")
        var thumbsCount = 0
        var thumbsBytes = 0L
        if (thumbDir.exists()) {
            thumbDir.listFiles()?.filter { it.isFile }?.forEach { f ->
                thumbsCount++
                thumbsBytes += f.length()
            }
        }

        val cacheBytes = computeDirectorySize(context.cacheDir)
        val orphans = if (includeOrphanScan) scanOrphanFiles(context, db, settings) else emptyList()

        StorageOptimizationStats(
            totalTrackedFiles = totalTracked,
            optimizedFilesCount = optimizedCount,
            duplicateHitsCount = duplicateHits,
            totalOriginalBytes = totalOrig,
            totalCurrentBytes = totalCurr,
            savedByCompressionBytes = (totalOrig - totalCurr).coerceAtLeast(0L),
            savedByDeduplicationBytes = dedupSaved,
            thumbnailsCount = thumbsCount,
            thumbnailsSizeBytes = thumbsBytes,
            cacheSizeBytes = cacheBytes,
            orphanFilesCount = orphans.size,
            orphanFilesBytes = orphans.sumOf { it.sizeBytes },
            orphanCandidates = orphans,
            lastErrorMessage = managedRows.firstOrNull { it.lastError.isNotBlank() }?.lastError
        )
    }

    suspend fun clearNonCriticalCaches(context: Context): Long = withContext(Dispatchers.IO) {
        val before = computeDirectorySize(context.cacheDir) + computeDirectorySize(File(context.filesDir, "thumbnails"))
        listOf("image_cache", "reports", "backups", "restore_staging").forEach { name ->
            File(context.cacheDir, name).deleteRecursively()
        }
        context.cacheDir.listFiles()?.forEach { child ->
            if (child.isFile && (child.name.startsWith("ingest_") || child.name.startsWith("opt_") || child.name.startsWith("rb_"))) {
                child.delete()
            }
        }
        // Clear thumbnails so they regenerate lazily on demand when next rendered
        File(context.filesDir, "thumbnails").deleteRecursively()
        val after = computeDirectorySize(context.cacheDir)
        (before - after).coerceAtLeast(0L)
    }

    private fun computeDirectorySize(dir: File): Long {
        if (!dir.exists()) return 0L
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    private fun calculateInSampleSize(rawWidth: Int, rawHeight: Int, reqWidth: Int, reqHeight: Int): Int {
        var inSampleSize = 1
        if (rawHeight > reqHeight || rawWidth > reqWidth) {
            val halfHeight = rawHeight / 2
            val halfWidth = rawWidth / 2
            while ((halfHeight / inSampleSize) >= reqHeight && (halfWidth / inSampleSize) >= reqWidth) {
                inSampleSize *= 2
            }
        }
        return inSampleSize.coerceAtLeast(1)
    }

    private fun scaleDownBitmapIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        val longest = maxOf(w, h)
        if (longest <= maxDim || longest <= 0) return bitmap
        val ratio = maxDim.toFloat() / longest.toFloat()
        val targetW = (w * ratio).toInt().coerceAtLeast(1)
        val targetH = (h * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }

    private fun applyExifRotationIfNeeded(bitmap: Bitmap, file: File): Bitmap {
        val orientation = runCatching {
            ExifInterface(file.absolutePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (degrees == 0f) return bitmap
        val matrix = Matrix().apply { postRotate(degrees) }
        return runCatching {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        }.getOrDefault(bitmap)
    }

    private fun queryDisplayName(context: Context, uri: Uri): String {
        return try {
            context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx).orEmpty() else ""
                } else ""
            }.orEmpty().ifBlank {
                uri.lastPathSegment?.substringAfterLast('/').orEmpty()
            }.ifBlank { "attachment" }
        } catch (_: Exception) {
            uri.lastPathSegment?.substringAfterLast('/').orEmpty().ifBlank { "attachment" }
        }
    }

    private fun resolveExtensionAndMime(context: Context, uri: Uri, prefix: String, displayName: String): Pair<String, String> {
        val resolver = context.contentResolver
        val rawMime = resolver.getType(uri).orEmpty().lowercase()
        val nameExt = displayName.substringAfterLast('.', "").lowercase()
            .takeIf { it.isNotBlank() && it.length <= 6 && it.all { ch -> ch.isLetterOrDigit() } }

        val effectiveMime = when {
            rawMime.isNotBlank() && rawMime != "application/octet-stream" -> rawMime
            nameExt != null -> {
                MimeTypeMap.getSingleton().getMimeTypeFromExtension(nameExt)
                    ?: OfferMediaHelper.inferMediaMimeType("file.$nameExt")
            }
            prefix.contains("vid", ignoreCase = true) -> "video/mp4"
            else -> "application/octet-stream"
        }

        val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(effectiveMime)
            ?: nameExt
            ?: when {
                effectiveMime.contains("pdf") -> "pdf"
                effectiveMime.startsWith("video/") || prefix.contains("vid", ignoreCase = true) -> "mp4"
                else -> "jpg"
            }
        return ext to effectiveMime
    }
}
