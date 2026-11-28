package com.example.storage

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.local.AppDatabase
import com.example.data.local.CompanySettings
import com.example.data.local.DelimitedPathCodec
import com.example.data.local.ManagedFileEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Locale

enum class FileCategory {
    IMAGE,
    PDF,
    VIDEO,
    AUDIO,
    DOCUMENT,
    OTHER
}

data class IngestedFileResult(
    val filePath: String,
    val thumbnailPath: String,
    val mimeType: String,
    val originalSha256: String,
    val currentSha256: String,
    val originalSizeBytes: Long,
    val optimizedSizeBytes: Long,
    val isOptimized: Boolean,
    val wasDeduplicated: Boolean
)

data class OrphanFileCandidate(
    val filePath: String,
    val fileName: String,
    val sizeBytes: Long,
    val lastModifiedMillis: Long = 0L
)

data class BatchOptimizationReport(
    val optimizedCount: Int = 0,
    val failedCount: Int = 0,
    val bytesSaved: Long = 0L
)

data class StorageOptimizationStats(
    val totalTrackedFiles: Int = 0,
    val optimizedFilesCount: Int = 0,
    val duplicateHitsCount: Int = 0,
    val totalOriginalBytes: Long = 0L,
    val totalCurrentBytes: Long = 0L,
    val totalSavedBytes: Long = 0L,
    val savingsPercent: Double = 0.0,
    val cacheSizeBytes: Long = 0L,
    val thumbnailsSizeBytes: Long = 0L,
    val thumbnailsCount: Int = 0,
    val orphanFilesCount: Int = 0,
    val orphanFilesBytes: Long = 0L,
    val orphanCandidates: List<OrphanFileCandidate> = emptyList(),
    val isOptimizing: Boolean = false,
    val isScanningOrphans: Boolean = false,
    val lastRunTimestampMillis: Long = 0L,
    val lastErrorMessage: String? = null
)

object FileOptimizationEngine {

    private const val THUMB_DIR_NAME = "media_thumbnails"
    private const val MAX_IMAGE_DIMENSION = 1600
    private const val THUMB_DIMENSION = 320
    private val FILE_SEQ = java.util.concurrent.atomic.AtomicInteger(0)

    fun classifyFile(fileName: String, mimeType: String? = null): FileCategory {
        val lowerName = fileName.lowercase(Locale.ROOT)
        val mime = mimeType.orEmpty().lowercase(Locale.ROOT)
        return when {
            mime.startsWith("image/") ||
                lowerName.endsWith(".jpg") ||
                lowerName.endsWith(".jpeg") ||
                lowerName.endsWith(".png") ||
                lowerName.endsWith(".webp") ||
                lowerName.endsWith(".gif") ||
                lowerName.endsWith(".bmp") ||
                lowerName.endsWith(".heic") ||
                lowerName.endsWith(".heif") -> FileCategory.IMAGE
            mime == "application/pdf" || lowerName.endsWith(".pdf") -> FileCategory.PDF
            mime.startsWith("video/") ||
                lowerName.endsWith(".mp4") ||
                lowerName.endsWith(".mov") ||
                lowerName.endsWith(".mkv") ||
                lowerName.endsWith(".webm") ||
                lowerName.endsWith(".avi") -> FileCategory.VIDEO
            mime.startsWith("audio/") ||
                lowerName.endsWith(".mp3") ||
                lowerName.endsWith(".m4a") ||
                lowerName.endsWith(".wav") ||
                lowerName.endsWith(".ogg") -> FileCategory.AUDIO
            mime.startsWith("text/") ||
                mime.contains("word") ||
                mime.contains("excel") ||
                mime.contains("spreadsheet") ||
                lowerName.endsWith(".doc") ||
                lowerName.endsWith(".docx") ||
                lowerName.endsWith(".xls") ||
                lowerName.endsWith(".xlsx") ||
                lowerName.endsWith(".txt") -> FileCategory.DOCUMENT
            else -> FileCategory.OTHER
        }
    }

    private val INGEST_MUTEX = kotlinx.coroutines.sync.Mutex()

    fun thumbnailFileForSource(context: Context, sourceFile: File): File {
        val thumbDir = File(context.cacheDir, THUMB_DIR_NAME).apply { mkdirs() }
        val canonical = runCatching { sourceFile.canonicalPath }.getOrDefault(sourceFile.absolutePath)
        val keyHash = sha256Hex(canonical.toByteArray(Charsets.UTF_8)).take(24)
        return File(thumbDir, "$keyHash.jpg")
    }

    fun generateThumbnailForFile(
        context: Context,
        sourceFile: File,
        sha256: String,
        category: FileCategory = classifyFile(sourceFile.name),
        forceRefresh: Boolean = false
    ): File? {
        if (category != FileCategory.IMAGE || !sourceFile.exists() || !sourceFile.isFile || sourceFile.length() == 0L) {
            return null
        }
        return runCatching {
            val thumbFile = thumbnailFileForSource(context, sourceFile)
            if (!forceRefresh &&
                thumbFile.exists() &&
                thumbFile.length() > 0L &&
                thumbFile.lastModified() >= sourceFile.lastModified()
            ) {
                return@runCatching thumbFile
            }

            val rawBytes = LocalFileCryptoEngine.readDecryptedOrPlaintextBytes(sourceFile)
                ?: return@runCatching null
            if (rawBytes.isEmpty()) return@runCatching null

            generateThumbnailFromBytes(context, sourceFile, rawBytes, thumbFile)
        }.getOrNull()
    }

    private fun generateThumbnailFromBytes(
        context: Context,
        sourceFile: File,
        rawBytes: ByteArray,
        thumbFile: File = thumbnailFileForSource(context, sourceFile)
    ): File? {
        if (rawBytes.isEmpty() || !hasValidImageSignature(rawBytes)) return null
        return runCatching {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, boundsOpts)
            if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return@runCatching null

            var sampleSize = 1
            while (
                (boundsOpts.outWidth / sampleSize) > THUMB_DIMENSION * 2 &&
                (boundsOpts.outHeight / sampleSize) > THUMB_DIMENSION * 2
            ) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val bitmap = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts) ?: return@runCatching null
            val tmpThumb = File(thumbFile.parentFile, ".${thumbFile.name}.${System.nanoTime()}.tmp")
            try {
                val scale = minOf(
                    THUMB_DIMENSION.toFloat() / bitmap.width.coerceAtLeast(1),
                    THUMB_DIMENSION.toFloat() / bitmap.height.coerceAtLeast(1),
                    1f
                )
                val targetW = (bitmap.width * scale).toInt().coerceAtLeast(1)
                val targetH = (bitmap.height * scale).toInt().coerceAtLeast(1)
                val scaled = if (targetW != bitmap.width || targetH != bitmap.height) {
                    Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
                } else {
                    bitmap
                }
                try {
                    FileOutputStream(tmpThumb).use { out ->
                        scaled.compress(Bitmap.CompressFormat.JPEG, 78, out)
                        out.flush()
                    }
                } finally {
                    if (scaled !== bitmap) scaled.recycle()
                }
                if (tmpThumb.exists() && tmpThumb.length() > 0L) {
                    if (thumbFile.exists()) thumbFile.delete()
                    tmpThumb.renameTo(thumbFile)
                }
            } finally {
                bitmap.recycle()
                if (tmpThumb.exists()) runCatching { tmpThumb.delete() }
            }
            if (thumbFile.exists() && thumbFile.length() > 0L) thumbFile else null
        }.getOrNull()
    }

    fun resolveDisplayImageModel(
        context: Context,
        path: String,
        preferThumbnail: Boolean = true
    ): Any? {
        if (path.isBlank()) return null
        if (path.startsWith("content://", ignoreCase = true) ||
            path.startsWith("http://", ignoreCase = true) ||
            path.startsWith("https://", ignoreCase = true)
        ) {
            return Uri.parse(path)
        }
        val normalized = if (path.startsWith("file://", ignoreCase = true)) {
            Uri.parse(path).path.orEmpty()
        } else {
            path
        }
        val sourceFile = File(normalized)
        if (!sourceFile.exists() || !sourceFile.isFile || sourceFile.length() == 0L) return null
        if (preferThumbnail) {
            val unifiedThumb = thumbnailFileForSource(context, sourceFile)
            if (unifiedThumb.exists() && unifiedThumb.length() > 0L && unifiedThumb.lastModified() >= sourceFile.lastModified()) {
                return unifiedThumb
            }
        }
        return LocalFileCryptoEngine.materializeReadableFile(context, sourceFile)
    }

    suspend fun ingestUri(
        context: Context,
        db: AppDatabase,
        uri: Uri,
        prefix: String,
        subDirName: String = "documents",
        autoOptimize: Boolean = true,
        compressBeforeEncrypt: Boolean = false
    ): IngestedFileResult? = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val rawMime = resolver.getType(uri).orEmpty().ifBlank { "application/octet-stream" }
            var displayName = ""
            if (uri.scheme.equals("content", ignoreCase = true)) {
                resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0 && !cursor.isNull(idx)) {
                            displayName = cursor.getString(idx).orEmpty()
                        }
                    }
                }
            }
            if (displayName.isBlank()) {
                displayName = uri.lastPathSegment.orEmpty()
            }

            val rawBytes = resolver.openInputStream(uri)?.use { it.readBytes() } ?: return@runCatching null
            if (rawBytes.isEmpty()) return@runCatching null

            val category = classifyFile(displayName.ifBlank { prefix }, rawMime)
            val ext = resolveExtension(displayName, rawMime, prefix)
            val originalSha = sha256Hex(rawBytes)
            val managedDao = db.managedFileDao()

            // Synchronize dedup check + write + upsert so rapid concurrent multi-picks stay consistent
            INGEST_MUTEX.lock()
            try {
                // Deduplicate only if identical content with matching category & extension already exists on disk
                val existing = managedDao.getBySha256(originalSha)
                if (existing != null &&
                    existing.fileCategory == category.name &&
                    File(existing.filePath).extension.equals(ext, ignoreCase = true) &&
                    File(existing.filePath).let { it.exists() && it.length() > 0L }
                ) {
                    val existingFile = File(existing.filePath)
                    val refreshedThumb = if (category == FileCategory.IMAGE && existing.thumbnailPath.isBlank()) {
                        generateThumbnailForFile(context, existingFile, existing.currentSha256, category)?.absolutePath.orEmpty()
                    } else {
                        existing.thumbnailPath
                    }
                    val updated = existing.copy(
                        thumbnailPath = refreshedThumb,
                        duplicateHitCount = existing.duplicateHitCount + 1,
                        deduplicatedSavedBytes = existing.deduplicatedSavedBytes + rawBytes.size.toLong(),
                        updatedAtMillis = System.currentTimeMillis()
                    )
                    managedDao.upsertManagedFile(updated)
                    return@runCatching IngestedFileResult(
                        filePath = existing.filePath,
                        thumbnailPath = refreshedThumb,
                        mimeType = existing.mimeType.ifBlank { rawMime },
                        originalSha256 = existing.originalSha256,
                        currentSha256 = existing.currentSha256,
                        originalSizeBytes = existing.originalSizeBytes,
                        optimizedSizeBytes = existing.optimizedSizeBytes,
                        isOptimized = existing.isOptimized,
                        wasDeduplicated = true
                    )
                }

                val targetDir = File(context.filesDir, subDirName).apply { mkdirs() }
                val safePrefix = prefix.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "file" }
                val seq = FILE_SEQ.incrementAndGet()
                val targetFile = File(targetDir, "${safePrefix}_${System.currentTimeMillis()}_${seq}_${originalSha.take(8)}.$ext")

                var finalPlainBytes = rawBytes
                var optimized = false
                if (autoOptimize && category == FileCategory.IMAGE && rawMime != "image/gif") {
                    val compressed = compressImageBytes(rawBytes, preferJpeg = !ext.equals("png", ignoreCase = true))
                    if (compressed != null && compressed.size < rawBytes.size) {
                        finalPlainBytes = compressed
                        optimized = true
                    }
                }

                val encryptedOnDisk = if (compressBeforeEncrypt) {
                    val sealed = LocalFileCryptoEngine.encryptAndWriteAtomically(
                        targetFile = targetFile,
                        plaintext = finalPlainBytes,
                        compressBeforeEncrypt = true
                    )
                    if (!sealed || !LocalFileCryptoEngine.isEncryptedFile(targetFile)) {
                        runCatching { targetFile.delete() }
                        return@runCatching null
                    }
                    true
                } else {
                    FileOutputStream(targetFile).use {
                        it.write(finalPlainBytes)
                        it.flush()
                    }
                    false
                }

                val currentSha = sha256Hex(finalPlainBytes)
                val thumbFile = if (category == FileCategory.IMAGE) {
                    generateThumbnailFromBytes(context, targetFile, finalPlainBytes)
                } else null
                val now = System.currentTimeMillis()
                val diskBytes = targetFile.length()

                managedDao.upsertManagedFile(
                    ManagedFileEntity(
                        filePath = targetFile.absolutePath,
                        thumbnailPath = thumbFile?.absolutePath.orEmpty(),
                        originalSha256 = originalSha,
                        currentSha256 = currentSha,
                        mimeType = rawMime,
                        fileCategory = category.name,
                        originalSizeBytes = rawBytes.size.toLong(),
                        optimizedSizeBytes = diskBytes,
                        isOptimized = optimized,
                        isCompressedBeforeEncrypt = compressBeforeEncrypt,
                        isEncryptedAtRest = encryptedOnDisk,
                        createdAtMillis = now,
                        updatedAtMillis = now
                    )
                )

                IngestedFileResult(
                    filePath = targetFile.absolutePath,
                    thumbnailPath = thumbFile?.absolutePath.orEmpty(),
                    mimeType = rawMime,
                    originalSha256 = originalSha,
                    currentSha256 = currentSha,
                    originalSizeBytes = rawBytes.size.toLong(),
                    optimizedSizeBytes = diskBytes,
                    isOptimized = optimized,
                    wasDeduplicated = false
                )
            } finally {
                INGEST_MUTEX.unlock()
            }
        }.getOrNull()
    }

    suspend fun computeStorageDashboardStats(
        context: Context,
        db: AppDatabase,
        settings: CompanySettings,
        includeOrphanScan: Boolean = true
    ): StorageOptimizationStats = withContext(Dispatchers.IO) {
        val managed = db.managedFileDao().getAllManagedFilesOnce()
        val existingManaged = managed.filter { File(it.filePath).exists() }
        val totalOrig = existingManaged.sumOf { it.originalSizeBytes.coerceAtLeast(File(it.filePath).length()) }
        val totalCurr = existingManaged.sumOf { File(it.filePath).length() }
        val totalSaved = existingManaged.sumOf { it.savedBytes + it.deduplicatedSavedBytes }
        val dedupHits = existingManaged.sumOf { it.duplicateHitCount }
        val optimizedCount = existingManaged.count { it.isOptimized }
        val savingsPct = if (totalOrig > 0L) {
            ((totalOrig - totalCurr).coerceAtLeast(0L).toDouble() / totalOrig.toDouble()) * 100.0
        } else 0.0

        val thumbDir = File(context.cacheDir, THUMB_DIR_NAME)
        val thumbFiles = thumbDir.listFiles()?.filter { it.isFile }.orEmpty()
        val thumbBytes = thumbFiles.sumOf { it.length() }
        val cacheBytes = computeDirBytes(context.cacheDir) - thumbBytes

        val orphans = if (includeOrphanScan) scanOrphanFiles(context, db, settings) else emptyList()

        StorageOptimizationStats(
            totalTrackedFiles = existingManaged.size,
            optimizedFilesCount = optimizedCount,
            duplicateHitsCount = dedupHits,
            totalOriginalBytes = totalOrig,
            totalCurrentBytes = totalCurr,
            totalSavedBytes = totalSaved,
            savingsPercent = savingsPct,
            cacheSizeBytes = cacheBytes.coerceAtLeast(0L),
            thumbnailsSizeBytes = thumbBytes,
            thumbnailsCount = thumbFiles.size,
            orphanFilesCount = orphans.size,
            orphanFilesBytes = orphans.sumOf { it.sizeBytes },
            orphanCandidates = orphans
        )
    }

    suspend fun optimizeExistingManagedFiles(
        context: Context,
        db: AppDatabase,
        settings: CompanySettings
    ): BatchOptimizationReport = withContext(Dispatchers.IO) {
        val managedDao = db.managedFileDao()
        val all = managedDao.getAllManagedFilesOnce()
        var optimizedCount = 0
        var failedCount = 0
        var bytesSaved = 0L

        for (entry in all) {
            val file = File(entry.filePath)
            if (!file.exists() || !file.isFile) continue
            val category = classifyFile(file.name, entry.mimeType)
            val needsImageOpt = category == FileCategory.IMAGE && !entry.isOptimized
            val needsEncrypt = settings.compressBeforeEncryptLocal && !LocalFileCryptoEngine.isEncryptedFile(file)
            if (!needsImageOpt && !needsEncrypt) continue

            val beforeDiskBytes = file.readBytes()
            val backupFile = File(file.parentFile, "${file.name}.bak_opt")
            try {
                backupFile.writeBytes(beforeDiskBytes)
                val plainBytes = LocalFileCryptoEngine.readDecryptedOrPlaintextBytes(file)
                    ?: throw IllegalStateException("Unable to read source file for optimization")

                var nextPlain = plainBytes
                var didOpt = entry.isOptimized
                if (needsImageOpt) {
                    val compressed = compressImageBytes(plainBytes, preferJpeg = !file.extension.equals("png", ignoreCase = true))
                    if (compressed != null && compressed.size < plainBytes.size) {
                        nextPlain = compressed
                        didOpt = true
                    }
                }

                val keepOrEnableEncrypt = entry.isEncryptedAtRest || settings.compressBeforeEncryptLocal
                val isNowEncrypted = if (keepOrEnableEncrypt) {
                    val ok = LocalFileCryptoEngine.encryptAndWriteAtomically(
                        targetFile = file,
                        plaintext = nextPlain,
                        compressBeforeEncrypt = true
                    )
                    if (!ok) throw IllegalStateException("AES-GCM encryption failed during optimization")
                    true
                } else {
                    file.writeBytes(nextPlain)
                    false
                }

                val newDiskSize = file.length()
                val newSha = sha256Hex(nextPlain)
                val saved = (beforeDiskBytes.size.toLong() - newDiskSize).coerceAtLeast(0L)
                bytesSaved += saved
                if (didOpt && !entry.isOptimized) optimizedCount++
                val thumb = if (category == FileCategory.IMAGE) {
                    generateThumbnailFromBytes(context, file, nextPlain)
                } else null
                managedDao.upsertManagedFile(
                    entry.copy(
                        thumbnailPath = thumb?.absolutePath ?: entry.thumbnailPath,
                        currentSha256 = newSha,
                        optimizedSizeBytes = newDiskSize,
                        isOptimized = didOpt,
                        isCompressedBeforeEncrypt = settings.compressBeforeEncryptLocal || entry.isCompressedBeforeEncrypt,
                        isEncryptedAtRest = isNowEncrypted && LocalFileCryptoEngine.isEncryptedFile(file),
                        lastError = "",
                        updatedAtMillis = System.currentTimeMillis()
                    )
                )
                backupFile.delete()
            } catch (t: Throwable) {
                failedCount++
                runCatching {
                    if (backupFile.exists()) {
                        backupFile.copyTo(file, overwrite = true)
                        backupFile.delete()
                    }
                }
                managedDao.upsertManagedFile(
                    entry.copy(
                        lastError = t.localizedMessage.orEmpty(),
                        updatedAtMillis = System.currentTimeMillis()
                    )
                )
            }
        }

        BatchOptimizationReport(
            optimizedCount = optimizedCount,
            failedCount = failedCount,
            bytesSaved = bytesSaved
        )
    }

    suspend fun scanOrphanFiles(
        context: Context,
        db: AppDatabase,
        settings: CompanySettings
    ): List<OrphanFileCandidate> = withContext(Dispatchers.IO) {
        val referenced = collectReferencedFilePaths(db, settings)
        val dirs = listOf(
            File(context.filesDir, "documents"),
            File(context.filesDir, "smart_form_attachments")
        )
        val orphans = mutableListOf<OrphanFileCandidate>()
        for (dir in dirs) {
            if (!dir.exists() || !dir.isDirectory) continue
            dir.walkTopDown().filter { it.isFile }.forEach { f ->
                val abs = f.absolutePath
                val canonical = runCatching { f.canonicalPath }.getOrDefault(abs)
                if (abs !in referenced && canonical !in referenced) {
                    orphans.add(
                        OrphanFileCandidate(
                            filePath = abs,
                            fileName = f.name,
                            sizeBytes = f.length(),
                            lastModifiedMillis = f.lastModified()
                        )
                    )
                }
            }
        }
        orphans.sortedByDescending { it.sizeBytes }
    }

    suspend fun cleanOrphanFiles(
        context: Context,
        db: AppDatabase,
        settings: CompanySettings,
        paths: List<String>
    ): Int = withContext(Dispatchers.IO) {
        val referenced = collectReferencedFilePaths(db, settings)
        val managedDao = db.managedFileDao()
        var deleted = 0
        for (path in paths) {
            if (path.isBlank()) continue
            val f = File(path)
            val canonical = runCatching { f.canonicalPath }.getOrDefault(path)
            if (path in referenced || canonical in referenced) continue
            if (f.exists() && f.isFile && f.delete()) {
                deleted++
                managedDao.getByFilePath(path)?.let {
                    if (it.thumbnailPath.isNotBlank()) runCatching { File(it.thumbnailPath).delete() }
                }
                runCatching { thumbnailFileForSource(context, f).delete() }
            }
        }
        deleted
    }

    suspend fun clearNonCriticalCaches(context: Context): Long = withContext(Dispatchers.IO) {
        var freed = 0L
        val dirs = listOfNotNull(
            context.cacheDir,
            context.externalCacheDir
        )
        dirs.forEach { cacheRoot ->
            cacheRoot.listFiles()?.forEach { child ->
                freed += deleteRecursivelyCountingBytes(child)
            }
        }
        freed
    }

    suspend fun safeDeleteFileIfUnreferenced(
        context: Context,
        db: AppDatabase,
        settings: CompanySettings,
        path: String
    ): Boolean = withContext(Dispatchers.IO) {
        if (path.isBlank()) return@withContext false
        val referenced = collectReferencedFilePaths(db, settings)
        val f = File(path)
        val canonical = runCatching { f.canonicalPath }.getOrDefault(path)
        if (path in referenced || canonical in referenced) return@withContext false
        if (f.exists() && f.isFile && f.delete()) {
            db.managedFileDao().getByFilePath(path)?.let {
                if (it.thumbnailPath.isNotBlank()) runCatching { File(it.thumbnailPath).delete() }
            }
            runCatching { thumbnailFileForSource(context, f).delete() }
            true
        } else false
    }

    private suspend fun collectReferencedFilePaths(
        db: AppDatabase,
        settings: CompanySettings
    ): Set<String> {
        val refs = hashSetOf<String>()
        fun addPath(raw: String) {
            val trimmed = raw.trim()
            if (trimmed.isNotBlank()) {
                refs.add(trimmed)
                runCatching { File(trimmed).canonicalPath }.getOrNull()?.let { refs.add(it) }
            }
        }
        fun addJoined(joined: String) {
            if (joined.isBlank()) return
            DelimitedPathCodec.extractAllPaths(joined).forEach { clean ->
                if (clean.startsWith("/")) addPath(clean)
            }
        }

        addPath(settings.logoPath)
        addPath(settings.customFontPath)

        db.propertyDao().getAllPropertiesOnce().forEach { addPath(it.imagePath) }
        db.tenantDao().getAllTenantsOnce().forEach { t ->
            addPath(t.idDocumentPath)
            addPath(t.contractDocumentPath)
            addJoined(t.idDocumentPathsJoined)
            addJoined(t.contractDocumentPathsJoined)
            addJoined(t.commercialRegistrationPathsJoined)
            addJoined(t.extraDocumentsJoined)
        }
        db.marketingOfferDao().getAllOffersOnce().forEach { o ->
            addPath(o.videoPath)
            addJoined(o.photoPathsJoined)
            addJoined(o.orderedMediaPathsJoined)
        }
        db.marketingLeadDao().getAllLeadsOnce().forEach { l ->
            addPath(l.idDocumentPath)
        }
        db.importedAttachmentDao().getAllAttachmentsOnce().forEach { a ->
            addPath(a.localPath)
        }
        db.legalActionDao().getAllLegalActionsOnce().forEach { a ->
            addJoined(a.attachmentsJoined)
        }
        db.legalActionEventDao().getAllEventsOnce().forEach { e ->
            addJoined(e.attachmentsJoined)
        }
        db.formDraftDao().getAllDraftsOnce().forEach { d ->
            Regex("\"(/[^\"]+)\"").findAll(d.attachmentsJson).forEach { m ->
                addPath(m.groupValues[1])
            }
        }
        return refs
    }

    private fun hasValidImageSignature(bytes: ByteArray): Boolean {
        if (bytes.size < 4) return false
        // JPEG: FF D8 FF
        if (bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() && bytes[2] == 0xFF.toByte()) return true
        // PNG: 89 50 4E 47 0D 0A 1A 0A
        if (bytes.size >= 8 &&
            bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte() &&
            bytes[4] == 0x0D.toByte() && bytes[5] == 0x0A.toByte() &&
            bytes[6] == 0x1A.toByte() && bytes[7] == 0x0A.toByte()
        ) return true
        // GIF87a / GIF89a
        if (bytes.size >= 6 &&
            bytes[0] == 'G'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() && bytes[3] == '8'.code.toByte() &&
            (bytes[4] == '7'.code.toByte() || bytes[4] == '9'.code.toByte()) &&
            bytes[5] == 'a'.code.toByte()
        ) return true
        // WEBP: RIFF....WEBP
        if (bytes.size >= 12 &&
            bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() && bytes[3] == 'F'.code.toByte() &&
            bytes[8] == 'W'.code.toByte() && bytes[9] == 'E'.code.toByte() &&
            bytes[10] == 'B'.code.toByte() && bytes[11] == 'P'.code.toByte()
        ) return true
        // BMP: BM
        if (bytes[0] == 'B'.code.toByte() && bytes[1] == 'M'.code.toByte()) return true
        // TIFF: II*\0 or MM\0*
        if ((bytes[0] == 0x49.toByte() && bytes[1] == 0x49.toByte() && bytes[2] == 0x2A.toByte() && bytes[3] == 0x00.toByte()) ||
            (bytes[0] == 0x4D.toByte() && bytes[1] == 0x4D.toByte() && bytes[2] == 0x00.toByte() && bytes[3] == 0x2A.toByte())
        ) return true
        // HEIC / HEIF / AVIF (ISOBMFF 'ftyp' box at offset 4)
        if (bytes.size >= 12 &&
            bytes[4] == 'f'.code.toByte() && bytes[5] == 't'.code.toByte() &&
            bytes[6] == 'y'.code.toByte() && bytes[7] == 'p'.code.toByte()
        ) return true
        // ICO / CUR
        if (bytes[0] == 0x00.toByte() && bytes[1] == 0x00.toByte() &&
            (bytes[2] == 0x01.toByte() || bytes[2] == 0x02.toByte()) && bytes[3] == 0x00.toByte()
        ) return true
        return false
    }

    private fun compressImageBytes(bytes: ByteArray, preferJpeg: Boolean): ByteArray? {
        if (!hasValidImageSignature(bytes)) return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null

            var sampleSize = 1
            while (
                (bounds.outWidth / sampleSize) > MAX_IMAGE_DIMENSION * 2 &&
                (bounds.outHeight / sampleSize) > MAX_IMAGE_DIMENSION * 2
            ) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts) ?: return@runCatching null
            try {
                val maxSide = maxOf(decoded.width, decoded.height)
                val scaled = if (maxSide > MAX_IMAGE_DIMENSION) {
                    val ratio = MAX_IMAGE_DIMENSION.toFloat() / maxSide.toFloat()
                    Bitmap.createScaledBitmap(
                        decoded,
                        (decoded.width * ratio).toInt().coerceAtLeast(1),
                        (decoded.height * ratio).toInt().coerceAtLeast(1),
                        true
                    )
                } else {
                    decoded
                }
                try {
                    val out = ByteArrayOutputStream()
                    val format = if (preferJpeg) Bitmap.CompressFormat.JPEG else Bitmap.CompressFormat.PNG
                    val quality = if (preferJpeg) 82 else 100
                    scaled.compress(format, quality, out)
                    out.toByteArray()
                } finally {
                    if (scaled !== decoded) scaled.recycle()
                }
            } finally {
                decoded.recycle()
            }
        }.getOrNull()
    }

    private fun resolveExtension(displayName: String, mime: String, prefix: String): String {
        val fromName = displayName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        if (fromName.isNotBlank() && fromName.length <= 6) return fromName
        return when {
            mime.contains("pdf") -> "pdf"
            mime.contains("png") -> "png"
            mime.contains("webp") -> "webp"
            mime.startsWith("video/") || prefix.contains("vid", ignoreCase = true) -> "mp4"
            mime.startsWith("image/") -> "jpg"
            else -> "bin"
        }
    }

    private fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun computeDirBytes(dir: File?): Long {
        if (dir == null || !dir.exists()) return 0L
        if (dir.isFile) return dir.length()
        return dir.listFiles()?.sumOf { computeDirBytes(it) } ?: 0L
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
