package com.example.storage

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.local.AppDatabase
import com.example.data.local.CompanySettings
import com.example.data.local.DelimitedPathCodec
import com.example.data.local.ManagedFileEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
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
    private const val MAX_DOCUMENT_IMAGE_DIMENSION = 1600
    private const val MAX_PHOTO_IMAGE_DIMENSION = 1280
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

    private const val IO_BUFFER_SIZE = 16 * 1024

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

            if (!LocalFileCryptoEngine.isEncryptedFile(sourceFile)) {
                return@runCatching generateThumbnailFromPlainFile(sourceFile, thumbFile)
            }

            val stageDir = File(context.cacheDir, "thumb_stage").apply { mkdirs() }
            val tempPlain = File(stageDir, ".thumb_src_${System.nanoTime()}.img")
            try {
                if (!LocalFileCryptoEngine.decryptFileToStagingFile(sourceFile, tempPlain) ||
                    !tempPlain.exists() || tempPlain.length() == 0L
                ) {
                    return@runCatching null
                }
                generateThumbnailFromPlainFile(tempPlain, thumbFile)
            } finally {
                if (tempPlain.exists()) runCatching { tempPlain.delete() }
            }
        }.getOrNull()
    }

    private fun generateThumbnailFromPlainFile(
        plainFile: File,
        thumbFile: File
    ): File? {
        if (!plainFile.exists() || !plainFile.isFile || plainFile.length() == 0L) return null
        if (!hasValidImageSignature(plainFile)) return null
        return runCatching {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(plainFile.absolutePath, boundsOpts)
            if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return@runCatching null

            var sampleSize = 1
            while (
                (boundsOpts.outWidth / sampleSize) > THUMB_DIMENSION * 2 &&
                (boundsOpts.outHeight / sampleSize) > THUMB_DIMENSION * 2
            ) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = BitmapFactory.decodeFile(plainFile.absolutePath, decodeOpts) ?: return@runCatching null
            val oriented = applyExifOrientationIfNeeded(plainFile, decoded)
            val tmpThumb = File(thumbFile.parentFile, ".${thumbFile.name}.${System.nanoTime()}.tmp")
            try {
                val scale = minOf(
                    THUMB_DIMENSION.toFloat() / oriented.width.coerceAtLeast(1),
                    THUMB_DIMENSION.toFloat() / oriented.height.coerceAtLeast(1),
                    1f
                )
                val targetW = (oriented.width * scale).toInt().coerceAtLeast(1)
                val targetH = (oriented.height * scale).toInt().coerceAtLeast(1)
                val scaled = if (targetW != oriented.width || targetH != oriented.height) {
                    Bitmap.createScaledBitmap(oriented, targetW, targetH, true)
                } else {
                    oriented
                }
                try {
                    BufferedOutputStream(FileOutputStream(tmpThumb), IO_BUFFER_SIZE).use { out ->
                        scaled.compress(Bitmap.CompressFormat.JPEG, 78, out)
                        out.flush()
                    }
                } finally {
                    if (scaled !== oriented) scaled.recycle()
                }
                if (tmpThumb.exists() && tmpThumb.length() > 0L) {
                    if (thumbFile.exists()) thumbFile.delete()
                    tmpThumb.renameTo(thumbFile)
                }
            } finally {
                if (oriented !== decoded) oriented.recycle()
                decoded.recycle()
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
        val stageDir = File(context.cacheDir, "ingest_stage").apply { mkdirs() }
        val stagedInput = File(stageDir, "raw_${System.nanoTime()}.tmp")
        val stagedOptimized = File(stageDir, "opt_${System.nanoTime()}.tmp")
        try {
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

            val digest = MessageDigest.getInstance("SHA-256")
            var originalSizeBytes = 0L
            val buf = ByteArray(IO_BUFFER_SIZE)
            val streamOpened = resolver.openInputStream(uri)?.use { input ->
                BufferedOutputStream(FileOutputStream(stagedInput), IO_BUFFER_SIZE).use { out ->
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        digest.update(buf, 0, read)
                        out.write(buf, 0, read)
                        originalSizeBytes += read
                    }
                }
                true
            } ?: false
            if (!streamOpened || originalSizeBytes <= 0L) return@withContext null

            val ext = resolveExtension(displayName, rawMime, prefix)
            val resolvedMime = resolveMimeType(rawMime, ext)
            val category = classifyFile(displayName.ifBlank { "$prefix.$ext" }, resolvedMime)
            val originalSha = digest.digest().joinToString("") { "%02x".format(it) }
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
                        deduplicatedSavedBytes = existing.deduplicatedSavedBytes + originalSizeBytes,
                        updatedAtMillis = System.currentTimeMillis()
                    )
                    managedDao.upsertManagedFile(updated)
                    return@withContext IngestedFileResult(
                        filePath = existing.filePath,
                        thumbnailPath = refreshedThumb,
                        mimeType = existing.mimeType.ifBlank { resolvedMime },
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

                var plainSourceFile = stagedInput
                var optimized = false
                if (autoOptimize && category == FileCategory.IMAGE && resolvedMime != "image/gif") {
                    val maxDim = targetMaxDimensionFor(prefix, displayName, subDirName)
                    if (compressImageFile(
                            sourceFile = stagedInput,
                            destFile = stagedOptimized,
                            preferJpeg = !ext.equals("png", ignoreCase = true),
                            maxDimension = maxDim
                        ) &&
                        stagedOptimized.exists() &&
                        stagedOptimized.length() in 1L until originalSizeBytes
                    ) {
                        plainSourceFile = stagedOptimized
                        optimized = true
                    }
                }

                val currentSha = sha256File(plainSourceFile)
                val encryptedOnDisk = if (compressBeforeEncrypt) {
                    val sealed = LocalFileCryptoEngine.encryptFileAtomically(
                        sourceFile = plainSourceFile,
                        targetFile = targetFile,
                        compressBeforeEncrypt = true
                    )
                    if (!sealed || !LocalFileCryptoEngine.isEncryptedFile(targetFile)) {
                        runCatching { targetFile.delete() }
                        return@withContext null
                    }
                    true
                } else {
                    if (!copyFileStreaming(plainSourceFile, targetFile)) {
                        runCatching { targetFile.delete() }
                        return@withContext null
                    }
                    false
                }

                val thumbFile = if (category == FileCategory.IMAGE) {
                    generateThumbnailFromPlainFile(plainSourceFile, thumbnailFileForSource(context, targetFile))
                } else null
                val now = System.currentTimeMillis()
                val diskBytes = targetFile.length()

                managedDao.upsertManagedFile(
                    ManagedFileEntity(
                        filePath = targetFile.absolutePath,
                        thumbnailPath = thumbFile?.absolutePath.orEmpty(),
                        originalSha256 = originalSha,
                        currentSha256 = currentSha,
                        mimeType = resolvedMime,
                        fileCategory = category.name,
                        originalSizeBytes = originalSizeBytes,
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
                    mimeType = resolvedMime,
                    originalSha256 = originalSha,
                    currentSha256 = currentSha,
                    originalSizeBytes = originalSizeBytes,
                    optimizedSizeBytes = diskBytes,
                    isOptimized = optimized,
                    wasDeduplicated = false
                )
            } finally {
                INGEST_MUTEX.unlock()
            }
        } catch (_: Throwable) {
            null
        } finally {
            if (stagedInput.exists()) runCatching { stagedInput.delete() }
            if (stagedOptimized.exists()) runCatching { stagedOptimized.delete() }
        }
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
        val optStageDir = File(context.cacheDir, "opt_stage").apply { mkdirs() }

        for (entry in all) {
            val file = File(entry.filePath)
            if (!file.exists() || !file.isFile) continue
            val category = classifyFile(file.name, entry.mimeType)
            val needsImageOpt = category == FileCategory.IMAGE && !entry.isOptimized
            val needsEncrypt = settings.compressBeforeEncryptLocal && !LocalFileCryptoEngine.isEncryptedFile(file)
            if (!needsImageOpt && !needsEncrypt) continue

            val beforeDiskSize = file.length()
            val backupFile = File(file.parentFile, ".${file.name}.${System.nanoTime()}.bak_opt")
            val stagePlain = File(optStageDir, "plain_${System.nanoTime()}.tmp")
            val stageCompressed = File(optStageDir, "comp_${System.nanoTime()}.tmp")
            try {
                if (!copyFileStreaming(file, backupFile)) {
                    throw IllegalStateException("Unable to snapshot file before optimization")
                }
                if (!LocalFileCryptoEngine.decryptFileToStagingFile(file, stagePlain)) {
                    throw IllegalStateException("Unable to read source file for optimization")
                }

                var finalPlainFile = stagePlain
                var didOpt = entry.isOptimized
                if (needsImageOpt) {
                    val maxDim = targetMaxDimensionFor(file.name, entry.filePath, file.parentFile?.name.orEmpty())
                    if (compressImageFile(
                            sourceFile = stagePlain,
                            destFile = stageCompressed,
                            preferJpeg = !file.extension.equals("png", ignoreCase = true),
                            maxDimension = maxDim
                        ) &&
                        stageCompressed.exists() &&
                        stageCompressed.length() in 1L until stagePlain.length()
                    ) {
                        finalPlainFile = stageCompressed
                        didOpt = true
                    }
                }

                val keepOrEnableEncrypt = entry.isEncryptedAtRest || settings.compressBeforeEncryptLocal
                val isNowEncrypted = if (keepOrEnableEncrypt) {
                    val ok = LocalFileCryptoEngine.encryptFileAtomically(
                        sourceFile = finalPlainFile,
                        targetFile = file,
                        compressBeforeEncrypt = true
                    )
                    if (!ok) throw IllegalStateException("AES-GCM encryption failed during optimization")
                    true
                } else {
                    if (!copyFileStreaming(finalPlainFile, file)) {
                        throw IllegalStateException("Failed to write optimized image file")
                    }
                    false
                }

                val newDiskSize = file.length()
                val newSha = sha256File(finalPlainFile)
                val saved = (beforeDiskSize - newDiskSize).coerceAtLeast(0L)
                bytesSaved += saved
                if (didOpt && !entry.isOptimized) optimizedCount++
                val thumb = if (category == FileCategory.IMAGE) {
                    generateThumbnailFromPlainFile(finalPlainFile, thumbnailFileForSource(context, file))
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
            } catch (t: Throwable) {
                failedCount++
                runCatching {
                    if (backupFile.exists()) {
                        copyFileStreaming(backupFile, file)
                    }
                }
                managedDao.upsertManagedFile(
                    entry.copy(
                        lastError = t.localizedMessage.orEmpty(),
                        updatedAtMillis = System.currentTimeMillis()
                    )
                )
            } finally {
                if (backupFile.exists()) runCatching { backupFile.delete() }
                if (stagePlain.exists()) runCatching { stagePlain.delete() }
                if (stageCompressed.exists()) runCatching { stageCompressed.delete() }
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

    private fun hasValidImageSignature(file: File): Boolean {
        val head = ByteArray(16)
        val n = runCatching {
            FileInputStream(file).use { it.read(head) }
        }.getOrDefault(0)
        return n >= 4 && hasValidImageSignature(head.copyOf(n))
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

    private fun applyExifOrientationIfNeeded(sourceFile: File, bitmap: Bitmap): Bitmap {
        val orientation = runCatching {
            ExifInterface(sourceFile.absolutePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }
        return runCatching {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        }.getOrDefault(bitmap)
    }

    private fun targetMaxDimensionFor(prefix: String, nameOrPath: String, subDir: String): Int {
        val combined = "$prefix $nameOrPath $subDir".lowercase(Locale.ROOT)
        val isPhoto = combined.contains("photo") ||
            combined.contains("offer") ||
            combined.contains("logo") ||
            combined.contains("property") ||
            combined.contains("thumb")
        val isDocScan = combined.contains("contract") ||
            combined.contains("lease") ||
            combined.contains("legal") ||
            combined.contains("id_doc") ||
            combined.contains("cr_") ||
            combined.contains("_doc")
        return if (isPhoto && !isDocScan) MAX_PHOTO_IMAGE_DIMENSION else MAX_DOCUMENT_IMAGE_DIMENSION
    }

    private fun resolveMimeType(rawMime: String, ext: String): String {
        if (rawMime.isNotBlank() && rawMime != "application/octet-stream") {
            return rawMime
        }
        return when (ext.lowercase(Locale.ROOT)) {
            "pdf" -> "application/pdf"
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "webp" -> "image/webp"
            "gif" -> "image/gif"
            "heic" -> "image/heic"
            "heif" -> "image/heif"
            "mp4" -> "video/mp4"
            "mov" -> "video/quicktime"
            "mkv" -> "video/x-matroska"
            "webm" -> "video/webm"
            "mp3" -> "audio/mpeg"
            "m4a" -> "audio/mp4"
            "wav" -> "audio/wav"
            "ogg" -> "audio/ogg"
            "doc" -> "application/msword"
            "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            "xls" -> "application/vnd.ms-excel"
            "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            "zip" -> "application/zip"
            "txt" -> "text/plain"
            else -> android.webkit.MimeTypeMap.getSingleton()
                .getMimeTypeFromExtension(ext.lowercase(Locale.ROOT))
                ?.takeIf { it.isNotBlank() }
                ?: "application/octet-stream"
        }
    }

    private fun compressImageFile(
        sourceFile: File,
        destFile: File,
        preferJpeg: Boolean,
        maxDimension: Int = MAX_DOCUMENT_IMAGE_DIMENSION
    ): Boolean {
        if (!hasValidImageSignature(sourceFile)) return false
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(sourceFile.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching false

            var sampleSize = 1
            while (
                (bounds.outWidth / sampleSize) > maxDimension * 2 &&
                (bounds.outHeight / sampleSize) > maxDimension * 2
            ) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = BitmapFactory.decodeFile(sourceFile.absolutePath, decodeOpts) ?: return@runCatching false
            val oriented = applyExifOrientationIfNeeded(sourceFile, decoded)
            try {
                val maxSide = maxOf(oriented.width, oriented.height)
                val scaled = if (maxSide > maxDimension) {
                    val ratio = maxDimension.toFloat() / maxSide.toFloat()
                    Bitmap.createScaledBitmap(
                        oriented,
                        (oriented.width * ratio).toInt().coerceAtLeast(1),
                        (oriented.height * ratio).toInt().coerceAtLeast(1),
                        true
                    )
                } else {
                    oriented
                }
                try {
                    BufferedOutputStream(FileOutputStream(destFile), IO_BUFFER_SIZE).use { out ->
                        val format = if (preferJpeg) Bitmap.CompressFormat.JPEG else Bitmap.CompressFormat.PNG
                        val quality = if (preferJpeg) 85 else 100
                        scaled.compress(format, quality, out)
                        out.flush()
                    }
                } finally {
                    if (scaled !== oriented) scaled.recycle()
                }
                destFile.exists() && destFile.length() > 0L
            } finally {
                if (oriented !== decoded) oriented.recycle()
                decoded.recycle()
            }
        }.getOrDefault(false)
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

    private fun sha256File(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(IO_BUFFER_SIZE)
        BufferedInputStream(FileInputStream(file), IO_BUFFER_SIZE).use { input ->
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                digest.update(buf, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun copyFileStreaming(src: File, dst: File): Boolean {
        dst.parentFile?.mkdirs()
        val tmp = File(dst.parentFile, ".${dst.name}.${System.nanoTime()}.copy")
        return try {
            val buf = ByteArray(IO_BUFFER_SIZE)
            BufferedInputStream(FileInputStream(src), IO_BUFFER_SIZE).use { input ->
                BufferedOutputStream(FileOutputStream(tmp), IO_BUFFER_SIZE).use { out ->
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        out.write(buf, 0, read)
                    }
                    out.flush()
                }
            }
            if (dst.exists()) dst.delete()
            tmp.renameTo(dst)
        } catch (_: Throwable) {
            false
        } finally {
            if (tmp.exists()) runCatching { tmp.delete() }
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
