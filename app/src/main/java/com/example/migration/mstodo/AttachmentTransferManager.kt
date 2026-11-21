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
    data class Verified(val entity: ImportedAttachmentEntity, val deduplicated: Boolean) : AttachmentTransferResult()
    data class Failed(val entity: ImportedAttachmentEntity) : AttachmentTransferResult()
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
            return@withContext AttachmentTransferResult.Verified(existingBySource, deduplicated = true)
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
            return@withContext AttachmentTransferResult.Failed(entity.copy(id = id))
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

        val headerBytes = readHeaderBytes(tempFile, 64)
        val validationError = validateMagicBytes(headerBytes, draft.fileName, effectiveMime)
        if (validationError != null) {
            val fileSize = tempFile.length()
            tempFile.delete()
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
                sizeBytes = fileSize,
                sha256 = "",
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
            return@withContext AttachmentTransferResult.Failed(entity.copy(id = id))
        }

        val sha256 = computeSha256(tempFile)
        val existingByHash = attachmentDao.getVerifiedBySha256(sha256)
        if (existingByHash != null &&
            existingByHash.localPath.isNotBlank() &&
            File(existingByHash.localPath).let { it.exists() && it.length() > 0L }
        ) {
            tempFile.delete()
            val linkedCopy = ImportedAttachmentEntity(
                id = existingRowId,
                propertyId = propertyId,
                unitId = unitId,
                tenantId = tenantId,
                leaseGroupId = leaseGroupId,
                fileName = draft.fileName,
                localPath = existingByHash.localPath,
                mimeType = existingByHash.mimeType,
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
            return@withContext AttachmentTransferResult.Verified(linkedCopy.copy(id = id), deduplicated = true)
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

            val verifiedEntity = ImportedAttachmentEntity(
                id = existingRowId,
                propertyId = propertyId,
                unitId = unitId,
                tenantId = tenantId,
                leaseGroupId = leaseGroupId,
                fileName = draft.fileName,
                localPath = targetFile.absolutePath,
                mimeType = effectiveMime,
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
            AttachmentTransferResult.Verified(verifiedEntity.copy(id = id), deduplicated = false)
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

    internal fun validateMagicBytes(bytes: ByteArray, fileName: String, mimeType: String): String? {
        if (bytes.isEmpty()) return "الملف فارغ (0 بايت)"

        val headText = bytes.take(64).toByteArray().toString(Charsets.UTF_8).trimStart().lowercase()
        if (headText.startsWith("<!doctype") || headText.startsWith("<html") || headText.startsWith("{\"error\"")) {
            return "الاستجابة الواردة ليست ملفاً صالحاً (صفحة خطأ أو HTML)"
        }

        val lowerName = fileName.lowercase()
        val lowerMime = mimeType.lowercase()

        if (lowerMime.contains("pdf") || lowerName.endsWith(".pdf")) {
            val isPdf = bytes.size >= 5 &&
                bytes[0] == 0x25.toByte() &&
                bytes[1] == 0x50.toByte() &&
                bytes[2] == 0x44.toByte() &&
                bytes[3] == 0x46.toByte() &&
                bytes[4] == 0x2D.toByte()
            return if (isPdf) null else "ترويسة ملف PDF غير صالحة أو تالفة"
        }

        if (lowerMime.contains("jpeg") || lowerMime.contains("jpg") || lowerName.endsWith(".jpg") || lowerName.endsWith(".jpeg")) {
            val isJpeg = bytes.size >= 3 &&
                bytes[0] == 0xFF.toByte() &&
                bytes[1] == 0xD8.toByte() &&
                bytes[2] == 0xFF.toByte()
            return if (isJpeg) null else "ترويسة صورة JPEG غير صالحة أو تالفة"
        }

        if (lowerMime.contains("png") || lowerName.endsWith(".png")) {
            val isPng = bytes.size >= 8 &&
                bytes[0] == 0x89.toByte() &&
                bytes[1] == 0x50.toByte() &&
                bytes[2] == 0x4E.toByte() &&
                bytes[3] == 0x47.toByte()
            return if (isPng) null else "ترويسة صورة PNG غير صالحة أو تالفة"
        }

        if (lowerMime.contains("gif") || lowerName.endsWith(".gif")) {
            val isGif = bytes.size >= 6 &&
                bytes[0] == 'G'.code.toByte() &&
                bytes[1] == 'I'.code.toByte() &&
                bytes[2] == 'F'.code.toByte()
            return if (isGif) null else "ترويسة صورة GIF غير صالحة"
        }

        if (lowerMime.contains("webp") || lowerName.endsWith(".webp")) {
            val isWebp = bytes.size >= 12 &&
                bytes[0] == 'R'.code.toByte() &&
                bytes[1] == 'I'.code.toByte() &&
                bytes[2] == 'F'.code.toByte() &&
                bytes[3] == 'F'.code.toByte() &&
                bytes[8] == 'W'.code.toByte() &&
                bytes[9] == 'E'.code.toByte() &&
                bytes[10] == 'B'.code.toByte() &&
                bytes[11] == 'P'.code.toByte()
            return if (isWebp) null else "ترويسة صورة WEBP غير صالحة"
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
