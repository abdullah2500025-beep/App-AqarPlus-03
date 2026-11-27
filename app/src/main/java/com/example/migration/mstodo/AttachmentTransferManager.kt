package com.example.migration.mstodo

import android.content.Context
import android.util.Base64
import com.example.data.local.ImportedAttachmentDao
import com.example.data.local.ImportedAttachmentEntity
import com.example.utils.Formatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.UUID

sealed class AttachmentTransferResult {
    data class Verified(
        val entity: ImportedAttachmentEntity,
        val deduplicated: Boolean,
        val extraction: AttachmentExtractionResult? = null
    ) : AttachmentTransferResult()

    data class Failed(
        val entity: ImportedAttachmentEntity,
        val extraction: AttachmentExtractionResult? = null
    ) : AttachmentTransferResult()
}

class AttachmentTransferManager(
    private val context: Context,
    private val graphClient: MicrosoftGraphClient,
    private val attachmentDao: ImportedAttachmentDao
) {
    private val storageDir: File by lazy {
        File(context.filesDir, "ms_todo_attachments").apply { if (!exists()) mkdirs() }
    }

    suspend fun transferAndVerify(
        draft: DraftAttachmentItem,
        propertyId: Long?,
        unitId: Long?,
        tenantId: Long?,
        leaseGroupId: Long?
    ): AttachmentTransferResult = withContext(Dispatchers.IO) {
        val attSourceKey = if (draft.sourceAttachmentId.isNotBlank()) {
            "att:${draft.sourceListId}:${draft.sourceTaskId}:${draft.sourceAttachmentId}"
        } else null

        val existingBySource = if (attSourceKey != null) {
            attachmentDao.getBySourceKey("MICROSOFT_TODO", attSourceKey)
        } else {
            null
        } ?: if (draft.sourceAttachmentId.isNotBlank()) {
            attachmentDao.getBySourceAttachmentId(draft.sourceAttachmentId)
        } else {
            null
        }

        if (existingBySource != null &&
            existingBySource.validationStatus == "VERIFIED" &&
            existingBySource.localPath.isNotBlank() &&
            File(existingBySource.localPath).let { it.exists() && it.length() > 0L }
        ) {
            val extraction = AttachmentTextExtractor.extractFromFile(
                file = File(existingBySource.localPath),
                fileName = draft.fileName,
                declaredMimeType = draft.contentType,
                sha256 = existingBySource.sha256,
                sourceListId = draft.sourceListId,
                sourceTaskId = draft.sourceTaskId,
                sourceAttachmentId = draft.sourceAttachmentId
            )
            return@withContext AttachmentTransferResult.Verified(
                entity = existingBySource,
                deduplicated = true,
                extraction = extraction
            )
        }

        val existingRowId = existingBySource?.id ?: 0L

        if (draft.isReferenceAttachment) {
            val entity = ImportedAttachmentEntity(
                id = existingRowId,
                propertyId = propertyId,
                unitId = unitId,
                tenantId = tenantId,
                leaseGroupId = leaseGroupId,
                fileName = draft.fileName,
                localPath = "",
                mimeType = draft.contentType,
                category = draft.category.name,
                sizeBytes = 0L,
                sha256 = "",
                validationStatus = "FAILED",
                failureReason = "مرفق سحابي مرتبط (OneDrive/SharePoint) يتطلب تحميلاً يدوياً أو صلاحية وصول إضافية",
                externalUrl = draft.externalUrl,
                sourceSystem = "MICROSOFT_TODO",
                sourceListId = draft.sourceListId,
                sourceTaskId = draft.sourceTaskId,
                sourceAttachmentId = draft.sourceAttachmentId,
                sourceKey = attSourceKey
            )
            val id = attachmentDao.insertAttachment(entity)
            return@withContext AttachmentTransferResult.Failed(
                entity = entity.copy(id = id),
                extraction = AttachmentTextExtractor.inspectReferenceAttachment(draft)
            )
        }

        val safeName = Formatters.sanitizeFileName(draft.fileName, "attachment")
        val tempFile = File(storageDir, "tmp_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}_$safeName")
        var effectiveMime = draft.contentType.ifBlank { "application/octet-stream" }
        var downloadError = ""

        if (draft.contentBytesBase64.isNotBlank()) {
            val rawBytes = try {
                Base64.decode(draft.contentBytesBase64, Base64.DEFAULT)
            } catch (_: Throwable) {
                downloadError = "تعذر فك ترميز المرفق (Base64 تالف)"
                null
            }
            if (rawBytes != null && rawBytes.isNotEmpty()) {
                try {
                    FileOutputStream(tempFile).use { it.write(rawBytes) }
                } catch (e: Exception) {
                    tempFile.delete()
                    downloadError = "تعذر كتابة الملف محلياً: ${e.localizedMessage ?: "خطأ"}"
                }
            }
        } else {
            val resp = graphClient.downloadAttachmentToFile(
                listId = draft.sourceListId,
                taskId = draft.sourceTaskId,
                attachmentId = draft.sourceAttachmentId,
                destFile = tempFile,
                fallbackUrl = draft.externalUrl
            )
            if (resp.mimeType.isNotBlank() && resp.mimeType != "application/octet-stream") {
                effectiveMime = resp.mimeType
            }
            if (!resp.success) {
                tempFile.delete()
                downloadError = when (resp.httpStatus) {
                    401, 403 -> "صلاحية الوصول للمرفق مرفوضة (HTTP ${resp.httpStatus})"
                    404 -> "الملف غير موجود في خادم Microsoft (HTTP 404)"
                    else -> resp.errorMessage.ifBlank { "فشل تنزيل المرفق من Microsoft Graph" }
                }
            }
        }

        if (!tempFile.exists() || tempFile.length() <= 0L) {
            tempFile.delete()
            val reason = downloadError.ifBlank { "الملف فارغ (0 بايت) أو تعذر تحميله" }
            val entity = ImportedAttachmentEntity(
                id = existingRowId,
                propertyId = propertyId,
                unitId = unitId,
                tenantId = tenantId,
                leaseGroupId = leaseGroupId,
                fileName = draft.fileName,
                localPath = "",
                mimeType = effectiveMime,
                category = draft.category.name,
                sizeBytes = 0L,
                sha256 = "",
                validationStatus = "FAILED",
                failureReason = reason,
                externalUrl = draft.externalUrl,
                sourceSystem = "MICROSOFT_TODO",
                sourceListId = draft.sourceListId,
                sourceTaskId = draft.sourceTaskId,
                sourceAttachmentId = draft.sourceAttachmentId,
                sourceKey = attSourceKey
            )
            val id = attachmentDao.insertAttachment(entity)
            return@withContext AttachmentTransferResult.Failed(entity.copy(id = id))
        }

        val headerBytes = readHeaderBytes(tempFile, 4096)
        val sha256 = computeSha256(tempFile)
        val ext = AttachmentTextExtractor.extractExtension(draft.fileName)
        val detectedContentFormat = AttachmentTextExtractor.detectFormatFromBytes(
            bytes = headerBytes,
            declaredExtension = ext,
            inspectZipEntries = false
        )
        val validationError = validateMagicBytes(headerBytes, draft.fileName, effectiveMime, detectedContentFormat)
        if (validationError != null) {
            val fileSize = tempFile.length()
            val failedExtraction = AttachmentTextExtractor.extractFromFile(
                file = tempFile,
                fileName = draft.fileName,
                declaredMimeType = effectiveMime,
                sha256 = sha256,
                sourceListId = draft.sourceListId,
                sourceTaskId = draft.sourceTaskId,
                sourceAttachmentId = draft.sourceAttachmentId
            ).copy(localPath = "")
            tempFile.delete()
            val entity = ImportedAttachmentEntity(
                id = existingRowId,
                propertyId = propertyId,
                unitId = unitId,
                tenantId = tenantId,
                leaseGroupId = leaseGroupId,
                fileName = draft.fileName,
                localPath = "",
                mimeType = detectedContentFormat.defaultMimeType.ifBlank { effectiveMime },
                category = draft.category.name,
                sizeBytes = fileSize,
                sha256 = sha256,
                validationStatus = "FAILED",
                failureReason = validationError,
                externalUrl = draft.externalUrl,
                sourceSystem = "MICROSOFT_TODO",
                sourceListId = draft.sourceListId,
                sourceTaskId = draft.sourceTaskId,
                sourceAttachmentId = draft.sourceAttachmentId,
                sourceKey = attSourceKey
            )
            val id = attachmentDao.insertAttachment(entity)
            return@withContext AttachmentTransferResult.Failed(
                entity = entity.copy(id = id),
                extraction = failedExtraction
            )
        }

        // Content-based MIME resolution (not blindly trusting file extension)
        val existingByHash = attachmentDao.getVerifiedBySha256(sha256)
        if (existingByHash != null &&
            existingByHash.localPath.isNotBlank() &&
            File(existingByHash.localPath).let { it.exists() && it.length() > 0L }
        ) {
            tempFile.delete()
            val extraction = AttachmentTextExtractor.extractFromFile(
                file = File(existingByHash.localPath),
                fileName = draft.fileName,
                declaredMimeType = effectiveMime,
                sha256 = sha256,
                sourceListId = draft.sourceListId,
                sourceTaskId = draft.sourceTaskId,
                sourceAttachmentId = draft.sourceAttachmentId
            )
            val resolvedMime = extraction.actualMimeType.ifBlank { existingByHash.mimeType }
            val linkedCopy = ImportedAttachmentEntity(
                id = existingRowId,
                propertyId = propertyId,
                unitId = unitId,
                tenantId = tenantId,
                leaseGroupId = leaseGroupId,
                fileName = draft.fileName,
                localPath = existingByHash.localPath,
                mimeType = resolvedMime,
                category = draft.category.name,
                sizeBytes = existingByHash.sizeBytes,
                sha256 = sha256,
                validationStatus = "VERIFIED",
                failureReason = "",
                externalUrl = draft.externalUrl,
                sourceSystem = "MICROSOFT_TODO",
                sourceListId = draft.sourceListId,
                sourceTaskId = draft.sourceTaskId,
                sourceAttachmentId = draft.sourceAttachmentId,
                sourceKey = attSourceKey
            )
            val id = attachmentDao.insertAttachment(linkedCopy)
            return@withContext AttachmentTransferResult.Verified(
                entity = linkedCopy.copy(id = id),
                deduplicated = true,
                extraction = extraction
            )
        }

        val targetFile = File(storageDir, "${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}_$safeName")
        try {
            if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
            }
            if (!targetFile.exists() || targetFile.length() <= 0L) {
                targetFile.delete()
                val failEntity = ImportedAttachmentEntity(
                    id = existingRowId,
                    propertyId = propertyId,
                    unitId = unitId,
                    tenantId = tenantId,
                    leaseGroupId = leaseGroupId,
                    fileName = draft.fileName,
                    localPath = "",
                    mimeType = effectiveMime,
                    category = draft.category.name,
                    sizeBytes = 0L,
                    sha256 = "",
                    validationStatus = "FAILED",
                    failureReason = "فشل التحقق من حفظ الملف على ذاكرة الجهاز",
                    externalUrl = draft.externalUrl,
                    sourceSystem = "MICROSOFT_TODO",
                    sourceListId = draft.sourceListId,
                    sourceTaskId = draft.sourceTaskId,
                    sourceAttachmentId = draft.sourceAttachmentId,
                    sourceKey = attSourceKey
                )
                val id = attachmentDao.insertAttachment(failEntity)
                return@withContext AttachmentTransferResult.Failed(failEntity.copy(id = id))
            }

            val extraction = AttachmentTextExtractor.extractFromFile(
                file = targetFile,
                fileName = draft.fileName,
                declaredMimeType = effectiveMime,
                sha256 = sha256,
                sourceListId = draft.sourceListId,
                sourceTaskId = draft.sourceTaskId,
                sourceAttachmentId = draft.sourceAttachmentId
            )
            val resolvedMime = extraction.actualMimeType
                .takeIf { it.isNotBlank() && it != "application/octet-stream" }
                ?: effectiveMime

            runCatching {
                val category = com.example.storage.FileOptimizationEngine.classifyFile(targetFile.name, resolvedMime)
                com.example.storage.FileOptimizationEngine.generateThumbnailForFile(context, targetFile, sha256, category)
            }

            val verifiedEntity = ImportedAttachmentEntity(
                id = existingRowId,
                propertyId = propertyId,
                unitId = unitId,
                tenantId = tenantId,
                leaseGroupId = leaseGroupId,
                fileName = draft.fileName,
                localPath = targetFile.absolutePath,
                mimeType = resolvedMime,
                category = draft.category.name,
                sizeBytes = targetFile.length(),
                sha256 = sha256,
                validationStatus = "VERIFIED",
                failureReason = "",
                externalUrl = draft.externalUrl,
                sourceSystem = "MICROSOFT_TODO",
                sourceListId = draft.sourceListId,
                sourceTaskId = draft.sourceTaskId,
                sourceAttachmentId = draft.sourceAttachmentId,
                sourceKey = attSourceKey
            )
            val id = attachmentDao.insertAttachment(verifiedEntity)
            AttachmentTransferResult.Verified(
                entity = verifiedEntity.copy(id = id),
                deduplicated = false,
                extraction = extraction
            )
        } catch (e: Exception) {
            tempFile.delete()
            targetFile.delete()
            val failEntity = ImportedAttachmentEntity(
                id = existingRowId,
                propertyId = propertyId,
                unitId = unitId,
                tenantId = tenantId,
                leaseGroupId = leaseGroupId,
                fileName = draft.fileName,
                localPath = "",
                mimeType = effectiveMime,
                category = draft.category.name,
                sizeBytes = 0L,
                sha256 = "",
                validationStatus = "FAILED",
                failureReason = "تعذر كتابة الملف محلياً: ${e.localizedMessage ?: "خطأ"}",
                externalUrl = draft.externalUrl,
                sourceSystem = "MICROSOFT_TODO",
                sourceListId = draft.sourceListId,
                sourceTaskId = draft.sourceTaskId,
                sourceAttachmentId = draft.sourceAttachmentId,
                sourceKey = attSourceKey
            )
            val id = attachmentDao.insertAttachment(failEntity)
            AttachmentTransferResult.Failed(failEntity.copy(id = id))
        }
    }

    private fun readHeaderBytes(file: File, maxCount: Int): ByteArray {
        val buf = ByteArray(maxCount)
        val read = FileInputStream(file).use { it.read(buf) }
        return if (read <= 0) ByteArray(0) else buf.copyOf(read)
    }

    internal fun validateMagicBytes(
        bytes: ByteArray,
        fileName: String,
        mimeType: String,
        detectedFormat: AttachmentActualFormat = AttachmentTextExtractor.detectFormatFromBytes(
            bytes = bytes,
            declaredExtension = AttachmentTextExtractor.extractExtension(fileName),
            inspectZipEntries = false
        )
    ): String? {
        if (bytes.isEmpty()) return "الملف فارغ (0 بايت)"

        if (detectedFormat == AttachmentActualFormat.HTML_OR_ERROR_PAGE) {
            return "الاستجابة الواردة ليست ملفاً صالحاً (صفحة خطأ أو HTML)"
        }

        // Reject unrecognized/corrupt non-text binary garbage claiming to be a document or image
        val isRecognizedActualFormat = detectedFormat != AttachmentActualFormat.UNKNOWN_BINARY &&
            detectedFormat != AttachmentActualFormat.CORRUPT
        if (isRecognizedActualFormat) {
            return null
        }

        val lowerName = fileName.lowercase()
        val lowerMime = mimeType.lowercase()

        if (lowerMime.contains("pdf") || lowerName.endsWith(".pdf")) {
            return "ترويسة ملف PDF غير صالحة أو تالفة"
        }
        if (lowerMime.contains("jpeg") || lowerMime.contains("jpg") || lowerName.endsWith(".jpg") || lowerName.endsWith(".jpeg")) {
            return "ترويسة صورة JPEG غير صالحة أو تالفة"
        }
        if (lowerMime.contains("png") || lowerName.endsWith(".png")) {
            return "ترويسة صورة PNG غير صالحة أو تالفة"
        }
        if (lowerMime.contains("gif") || lowerName.endsWith(".gif")) {
            return "ترويسة صورة GIF غير صالحة"
        }
        if (lowerMime.contains("webp") || lowerName.endsWith(".webp")) {
            return "ترويسة صورة WEBP غير صالحة"
        }
        return null
    }

    private fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(8192)
        FileInputStream(file).use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
