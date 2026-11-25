package com.example.migration.mstodo

import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.StringReader
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.security.MessageDigest
import java.util.zip.Inflater
import java.util.zip.ZipInputStream

/**
 * Local-only text inspection and extraction utility for Microsoft To Do attachments.
 *
 * Scope & Boundaries:
 * - Supports local extraction strictly for TXT, CSV, JSON, DOCX, and PDFs with an extractable text layer.
 * - Detects file format by actual bytes and internal structure rather than trusting file extension alone.
 * - Does NOT run image OCR and never claims scanned/image-only PDFs are supported; marks them clearly
 *   for future OCR while preserving the original file, SHA-256, and Microsoft provenance.
 * - Independent from the central Smart Document Intelligence Engine planned across all AqarPlus screens.
 */
object AttachmentTextExtractor {

    const val MAX_EXTRACT_FILE_BYTES: Long = 15L * 1024L * 1024L
    private const val MAX_EXTRACTED_CHARS = 120_000
    private const val MAX_ZIP_ENTRIES = 250
    private const val MAX_ZIP_XML_BYTES = 5 * 1024 * 1024
    private const val MAX_PDF_STREAM_BYTES = 8 * 1024 * 1024

    fun extractFromFile(
        file: File,
        fileName: String = file.name,
        declaredMimeType: String = "application/octet-stream",
        sha256: String = "",
        sourceListId: String = "",
        sourceTaskId: String = "",
        sourceAttachmentId: String = ""
    ): AttachmentExtractionResult {
        val ext = extractExtension(fileName)
        if (!file.exists()) {
            return AttachmentExtractionResult(
                sourceListId = sourceListId,
                sourceTaskId = sourceTaskId,
                sourceAttachmentId = sourceAttachmentId,
                fileName = fileName,
                declaredMimeType = declaredMimeType,
                declaredExtension = ext,
                actualFormat = AttachmentActualFormat.EMPTY,
                actualMimeType = declaredMimeType,
                extensionMismatch = false,
                status = AttachmentExtractionStatus.FAILED,
                failureReasonAr = "الملف غير موجود على القرص لاستخراج النص",
                failureReasonEn = "Attachment file does not exist on disk",
                sha256 = sha256,
                localPath = file.absolutePath,
                sizeBytes = 0L
            )
        }
        val length = file.length()
        if (length <= 0L) {
            return AttachmentExtractionResult(
                sourceListId = sourceListId,
                sourceTaskId = sourceTaskId,
                sourceAttachmentId = sourceAttachmentId,
                fileName = fileName,
                declaredMimeType = declaredMimeType,
                declaredExtension = ext,
                actualFormat = AttachmentActualFormat.EMPTY,
                actualMimeType = "application/octet-stream",
                extensionMismatch = ext.isNotBlank(),
                status = AttachmentExtractionStatus.EMPTY_FILE,
                failureReasonAr = "الملف فارغ (0 بايت)",
                failureReasonEn = "Attachment file is empty (0 bytes)",
                sha256 = sha256,
                localPath = file.absolutePath,
                sizeBytes = 0L
            )
        }
        if (length > MAX_EXTRACT_FILE_BYTES) {
            val header = ByteArray(1024)
            val read = runCatching { file.inputStream().use { it.read(header) } }.getOrDefault(0).coerceAtLeast(0)
            val coarseFormat = detectFormatFromBytes(header.copyOf(read), ext, inspectZipEntries = false)
            return AttachmentExtractionResult(
                sourceListId = sourceListId,
                sourceTaskId = sourceTaskId,
                sourceAttachmentId = sourceAttachmentId,
                fileName = fileName,
                declaredMimeType = declaredMimeType,
                declaredExtension = ext,
                actualFormat = coarseFormat,
                actualMimeType = coarseFormat.defaultMimeType,
                extensionMismatch = isExtensionMismatch(ext, coarseFormat),
                status = AttachmentExtractionStatus.TOO_LARGE,
                failureReasonAr = "حجم الملف (${length / (1024 * 1024)} MB) يتجاوز حد الاستخراج النصي المحلي",
                failureReasonEn = "File size ($length bytes) exceeds local text extraction limit",
                needsOcr = coarseFormat.isImageFormat(),
                sha256 = sha256,
                localPath = file.absolutePath,
                sizeBytes = length
            )
        }
        val bytes = runCatching { file.readBytes() }.getOrElse { err ->
            return AttachmentExtractionResult(
                sourceListId = sourceListId,
                sourceTaskId = sourceTaskId,
                sourceAttachmentId = sourceAttachmentId,
                fileName = fileName,
                declaredMimeType = declaredMimeType,
                declaredExtension = ext,
                actualFormat = AttachmentActualFormat.CORRUPT,
                actualMimeType = declaredMimeType,
                extensionMismatch = false,
                status = AttachmentExtractionStatus.FAILED,
                failureReasonAr = "تعذر قراءة الملف: ${err.localizedMessage ?: "خطأ إدخال/إخراج"}",
                failureReasonEn = "Unable to read attachment file: ${err.localizedMessage ?: "I/O error"}",
                sha256 = sha256,
                localPath = file.absolutePath,
                sizeBytes = length
            )
        }
        val effectiveSha = sha256.ifBlank { sha256Hex(bytes) }
        return extractFromBytes(
            bytes = bytes,
            fileName = fileName,
            declaredMimeType = declaredMimeType,
            sha256 = effectiveSha,
            localPath = file.absolutePath,
            sourceListId = sourceListId,
            sourceTaskId = sourceTaskId,
            sourceAttachmentId = sourceAttachmentId
        )
    }

    fun inspectReferenceAttachment(draft: DraftAttachmentItem): AttachmentExtractionResult =
        AttachmentExtractionResult(
            sourceListId = draft.sourceListId,
            sourceTaskId = draft.sourceTaskId,
            sourceAttachmentId = draft.sourceAttachmentId,
            fileName = draft.fileName,
            declaredMimeType = draft.contentType,
            declaredExtension = extractExtension(draft.fileName),
            actualFormat = AttachmentActualFormat.CLOUD_REFERENCE,
            actualMimeType = draft.contentType,
            status = AttachmentExtractionStatus.CLOUD_REFERENCE_UNAVAILABLE,
            failureReasonAr = "مرفق سحابي مرتبط (OneDrive/SharePoint) لم يُنزّل تلقائياً؛ الرابط محفوظ للمراجعة",
            failureReasonEn = "Cloud reference attachment (OneDrive/SharePoint); external link preserved without download",
            sizeBytes = draft.sizeBytes
        )

    fun inspectInlineBase64Attachment(att: MsTaskAttachment, listId: String, taskId: String): AttachmentExtractionResult? {
        if (att.isReferenceAttachment) {
            return AttachmentExtractionResult(
                sourceListId = listId,
                sourceTaskId = taskId,
                sourceAttachmentId = att.id,
                fileName = att.name,
                declaredMimeType = att.contentType,
                declaredExtension = extractExtension(att.name),
                actualFormat = AttachmentActualFormat.CLOUD_REFERENCE,
                actualMimeType = att.contentType,
                status = AttachmentExtractionStatus.CLOUD_REFERENCE_UNAVAILABLE,
                failureReasonAr = "مرفق سحابي مرتبط (OneDrive/SharePoint) محفوظ كرابط مرجعي",
                failureReasonEn = "Cloud reference attachment preserved as external link",
                sizeBytes = att.size
            )
        }
        if (att.contentBytesBase64.isBlank()) return null
        val decoded = runCatching { Base64.decode(att.contentBytesBase64, Base64.DEFAULT) }.getOrNull()
            ?: return AttachmentExtractionResult(
                sourceListId = listId,
                sourceTaskId = taskId,
                sourceAttachmentId = att.id,
                fileName = att.name,
                declaredMimeType = att.contentType,
                declaredExtension = extractExtension(att.name),
                actualFormat = AttachmentActualFormat.CORRUPT,
                actualMimeType = att.contentType,
                status = AttachmentExtractionStatus.FAILED,
                failureReasonAr = "تعذر فك ترميز Base64 للمرفق مع الاحتفاظ ببيانات المصدر",
                failureReasonEn = "Unable to decode attachment Base64 payload; source metadata preserved",
                sizeBytes = att.size
            )
        return extractFromBytes(
            bytes = decoded,
            fileName = att.name,
            declaredMimeType = att.contentType,
            sha256 = sha256Hex(decoded),
            sourceListId = listId,
            sourceTaskId = taskId,
            sourceAttachmentId = att.id
        )
    }

    fun extractFromBytes(
        bytes: ByteArray,
        fileName: String,
        declaredMimeType: String = "application/octet-stream",
        sha256: String = sha256Hex(bytes),
        localPath: String = "",
        sourceListId: String = "",
        sourceTaskId: String = "",
        sourceAttachmentId: String = ""
    ): AttachmentExtractionResult {
        val ext = extractExtension(fileName)
        if (bytes.isEmpty()) {
            return AttachmentExtractionResult(
                sourceListId = sourceListId,
                sourceTaskId = sourceTaskId,
                sourceAttachmentId = sourceAttachmentId,
                fileName = fileName,
                declaredMimeType = declaredMimeType,
                declaredExtension = ext,
                actualFormat = AttachmentActualFormat.EMPTY,
                actualMimeType = "application/octet-stream",
                extensionMismatch = ext.isNotBlank(),
                status = AttachmentExtractionStatus.EMPTY_FILE,
                failureReasonAr = "الملف فارغ (0 بايت)",
                failureReasonEn = "File is empty (0 bytes)",
                sha256 = sha256,
                localPath = localPath,
                sizeBytes = 0L
            )
        }
        if (bytes.size.toLong() > MAX_EXTRACT_FILE_BYTES) {
            val coarse = detectFormatFromBytes(bytes.copyOf(bytes.size.coerceAtMost(2048)), ext, inspectZipEntries = false)
            return AttachmentExtractionResult(
                sourceListId = sourceListId,
                sourceTaskId = sourceTaskId,
                sourceAttachmentId = sourceAttachmentId,
                fileName = fileName,
                declaredMimeType = declaredMimeType,
                declaredExtension = ext,
                actualFormat = coarse,
                actualMimeType = coarse.defaultMimeType,
                extensionMismatch = isExtensionMismatch(ext, coarse),
                status = AttachmentExtractionStatus.TOO_LARGE,
                failureReasonAr = "حجم الملف يتجاوز الحد المسموح للاستخراج النصي المحلي",
                failureReasonEn = "File exceeds local text extraction size limit",
                needsOcr = coarse.isImageFormat(),
                sha256 = sha256,
                localPath = localPath,
                sizeBytes = bytes.size.toLong()
            )
        }

        val detected = detectFormatFromBytes(bytes, ext, inspectZipEntries = true)
        val mismatch = isExtensionMismatch(ext, detected)

        fun buildResult(
            format: AttachmentActualFormat,
            status: AttachmentExtractionStatus,
            text: String = "",
            reasonAr: String = "",
            reasonEn: String = "",
            needsOcr: Boolean = false
        ): AttachmentExtractionResult = AttachmentExtractionResult(
            sourceListId = sourceListId,
            sourceTaskId = sourceTaskId,
            sourceAttachmentId = sourceAttachmentId,
            fileName = fileName,
            declaredMimeType = declaredMimeType,
            declaredExtension = ext,
            actualFormat = format,
            actualMimeType = format.defaultMimeType,
            extensionMismatch = isExtensionMismatch(ext, format) || mismatch,
            status = status,
            extractedText = text.take(MAX_EXTRACTED_CHARS),
            failureReasonAr = reasonAr,
            failureReasonEn = reasonEn,
            needsOcr = needsOcr,
            sha256 = sha256,
            localPath = localPath,
            sizeBytes = bytes.size.toLong()
        )

        return when (detected) {
            AttachmentActualFormat.EMPTY -> buildResult(
                detected, AttachmentExtractionStatus.EMPTY_FILE,
                reasonAr = "الملف فارغ (0 بايت)",
                reasonEn = "File is empty (0 bytes)"
            )
            AttachmentActualFormat.HTML_OR_ERROR_PAGE -> buildResult(
                detected, AttachmentExtractionStatus.FAILED,
                reasonAr = "المحتوى الفعلي صفحة HTML أو استجابة خطأ وليس مستنداً صالحاً",
                reasonEn = "Actual content is an HTML/error payload rather than a valid document"
            )
            AttachmentActualFormat.IMAGE_JPEG,
            AttachmentActualFormat.IMAGE_PNG,
            AttachmentActualFormat.IMAGE_GIF,
            AttachmentActualFormat.IMAGE_WEBP -> buildResult(
                detected, AttachmentExtractionStatus.NEEDS_OCR_IMAGE,
                reasonAr = "صورة فعلية (${detected.name})؛ استخراج النص عبر OCR غير مفعّل في هذه المرحلة ومؤجل للمرحلة اللاحقة",
                reasonEn = "Actual file is an image (${detected.name}); image OCR is deferred and not enabled yet",
                needsOcr = true
            )
            AttachmentActualFormat.LEGACY_BINARY_OFFICE -> buildResult(
                detected, AttachmentExtractionStatus.UNSUPPORTED_FORMAT,
                reasonAr = "صيغة Office الثنائية القديمة (.doc/.xls) غير مدعومة للاستخراج النصي المحلي؛ يُحفظ الملف الأصلي كما هو",
                reasonEn = "Legacy binary Office format (.doc/.xls) is unsupported for local text extraction; original file preserved"
            )
            AttachmentActualFormat.UNSUPPORTED_OFFICE_OPENXML,
            AttachmentActualFormat.UNSUPPORTED_ZIP,
            AttachmentActualFormat.UNKNOWN_BINARY -> buildResult(
                detected, AttachmentExtractionStatus.UNSUPPORTED_FORMAT,
                reasonAr = "محتوى الملف غير نصي أو صيغة غير مدعومة للاستخراج (${detected.arabicLabel})",
                reasonEn = "File content is non-text or an unsupported format (${detected.englishLabel})"
            )
            AttachmentActualFormat.CORRUPT -> buildResult(
                detected, AttachmentExtractionStatus.FAILED,
                reasonAr = "تلف في بنية الملف أو تعذر فك الأرشيف الداخلي؛ تم الحفاظ على الملف الأصلي وSHA-256",
                reasonEn = "Corrupt file structure or unreadable container; original file and SHA-256 preserved"
            )
            AttachmentActualFormat.DOCX -> extractDocx(bytes)?.let { text ->
                if (text.isBlank()) {
                    buildResult(
                        AttachmentActualFormat.DOCX, AttachmentExtractionStatus.FAILED,
                        reasonAr = "مستند DOCX لا يحتوي على نص مقروء داخل word/document.xml",
                        reasonEn = "DOCX document contains no readable text inside word/document.xml"
                    )
                } else {
                    buildResult(AttachmentActualFormat.DOCX, AttachmentExtractionStatus.EXTRACTED, text = text)
                }
            } ?: buildResult(
                AttachmentActualFormat.CORRUPT, AttachmentExtractionStatus.FAILED,
                reasonAr = "ملف DOCX تالف أو غير صالح البنية؛ تم الحفاظ على الملف الأصلي وSHA-256",
                reasonEn = "Corrupt or malformed DOCX XML/ZIP; original file and SHA-256 preserved"
            )
            AttachmentActualFormat.PDF_TEXT,
            AttachmentActualFormat.PDF_SCANNED_OR_IMAGE_ONLY,
            AttachmentActualFormat.PDF_ENCRYPTED,
            AttachmentActualFormat.PDF_CORRUPT -> when (val pdf = extractPdf(bytes)) {
                is PdfOutcome.Extracted -> buildResult(
                    AttachmentActualFormat.PDF_TEXT,
                    AttachmentExtractionStatus.EXTRACTED,
                    text = pdf.text
                )
                is PdfOutcome.ScannedNeedsOcr -> buildResult(
                    AttachmentActualFormat.PDF_SCANNED_OR_IMAGE_ONLY,
                    AttachmentExtractionStatus.NEEDS_OCR_SCANNED_PDF,
                    reasonAr = "ملف PDF ممسوح ضوئياً أو يعتمد على صور دون طبقة نصية قابلة للاستخراج؛ يحتاج OCR مستقبلاً",
                    reasonEn = "Scanned/image-only PDF without an extractable text layer; requires future OCR",
                    needsOcr = true
                )
                is PdfOutcome.Encrypted -> buildResult(
                    AttachmentActualFormat.PDF_ENCRYPTED,
                    AttachmentExtractionStatus.FAILED,
                    reasonAr = "ملف PDF مشفر أو محمي بكلمة مرور؛ تم الحفاظ على الملف الأصلي",
                    reasonEn = "PDF is encrypted or password-protected; original file preserved"
                )
                is PdfOutcome.Corrupt -> buildResult(
                    AttachmentActualFormat.PDF_CORRUPT,
                    AttachmentExtractionStatus.FAILED,
                    reasonAr = "ملف PDF تالف أو مبتور البنية؛ تم الحفاظ على الملف الأصلي وSHA-256",
                    reasonEn = "Corrupt or truncated PDF; original file and SHA-256 preserved"
                )
            }
            AttachmentActualFormat.JSON -> {
                val decoded = decodeTextBytes(bytes)
                if (decoded == null) {
                    buildResult(
                        AttachmentActualFormat.CORRUPT, AttachmentExtractionStatus.FAILED,
                        reasonAr = "ملف JSON بترميز تالف",
                        reasonEn = "JSON file has invalid text encoding"
                    )
                } else {
                    extractFormattedJson(decoded)?.let { formatted ->
                        buildResult(AttachmentActualFormat.JSON, AttachmentExtractionStatus.EXTRACTED, text = formatted)
                    } ?: buildResult(
                        AttachmentActualFormat.CORRUPT, AttachmentExtractionStatus.FAILED,
                        reasonAr = "ملف JSON تالف أو غير مكتمل الصياغة؛ تم الحفاظ على الملف الأصلي",
                        reasonEn = "Malformed or truncated JSON syntax; original file preserved"
                    )
                }
            }
            AttachmentActualFormat.CSV -> {
                val decoded = decodeTextBytes(bytes)
                if (decoded == null) {
                    buildResult(
                        AttachmentActualFormat.CORRUPT, AttachmentExtractionStatus.FAILED,
                        reasonAr = "ملف CSV بترميز تالف",
                        reasonEn = "CSV file has invalid encoding"
                    )
                } else {
                    val normalized = normalizeCsvText(decoded)
                    if (normalized.isBlank()) {
                        buildResult(
                            AttachmentActualFormat.EMPTY, AttachmentExtractionStatus.EMPTY_FILE,
                            reasonAr = "ملف CSV لا يحتوي على بيانات",
                            reasonEn = "CSV file contains no readable rows"
                        )
                    } else {
                        buildResult(AttachmentActualFormat.CSV, AttachmentExtractionStatus.EXTRACTED, text = normalized)
                    }
                }
            }
            AttachmentActualFormat.TXT -> {
                val decoded = decodeTextBytes(bytes)
                if (decoded == null) {
                    buildResult(
                        AttachmentActualFormat.UNKNOWN_BINARY, AttachmentExtractionStatus.UNSUPPORTED_FORMAT,
                        reasonAr = "المحتوى ثنائي غير صالح كملف نصي",
                        reasonEn = "Binary payload cannot be decoded as plain text"
                    )
                } else {
                    val cleaned = decoded.replace("\r\n", "\n").replace('\r', '\n').trim()
                    if (cleaned.isBlank()) {
                        buildResult(
                            AttachmentActualFormat.EMPTY, AttachmentExtractionStatus.EMPTY_FILE,
                            reasonAr = "الملف النصي فارغ أو يحتوي على مسافات فقط",
                            reasonEn = "Plain text file contains only whitespace"
                        )
                    } else {
                        buildResult(AttachmentActualFormat.TXT, AttachmentExtractionStatus.EXTRACTED, text = cleaned)
                    }
                }
            }
            AttachmentActualFormat.CLOUD_REFERENCE -> buildResult(
                AttachmentActualFormat.CLOUD_REFERENCE,
                AttachmentExtractionStatus.CLOUD_REFERENCE_UNAVAILABLE,
                reasonAr = "مرفق سحابي مرتبط دون محتوى محلي",
                reasonEn = "Cloud reference attachment without local bytes"
            )
        }
    }

    fun detectFormatFromBytes(
        bytes: ByteArray,
        declaredExtension: String = "",
        inspectZipEntries: Boolean = true
    ): AttachmentActualFormat {
        if (bytes.isEmpty()) return AttachmentActualFormat.EMPTY

        val headSample = bytes.copyOf(bytes.size.coerceAtMost(512))
            .toString(Charsets.UTF_8)
            .trimStart('\uFEFF', ' ', '\t', '\r', '\n')
            .lowercase()

        if (headSample.startsWith("<!doctype") || headSample.startsWith("<html") || headSample.startsWith("{\"error\"")) {
            return AttachmentActualFormat.HTML_OR_ERROR_PAGE
        }
        if (bytes.size >= 5 &&
            bytes[0] == 0x25.toByte() && bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x44.toByte() && bytes[3] == 0x46.toByte() && bytes[4] == 0x2D.toByte()
        ) {
            return AttachmentActualFormat.PDF_TEXT
        }
        if (bytes.size >= 3 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() && bytes[2] == 0xFF.toByte()) {
            return AttachmentActualFormat.IMAGE_JPEG
        }
        if (bytes.size >= 8 &&
            bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() && bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte()
        ) {
            return AttachmentActualFormat.IMAGE_PNG
        }
        if (bytes.size >= 6 &&
            bytes[0] == 'G'.code.toByte() && bytes[1] == 'I'.code.toByte() && bytes[2] == 'F'.code.toByte()
        ) {
            return AttachmentActualFormat.IMAGE_GIF
        }
        if (bytes.size >= 12 &&
            bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() && bytes[3] == 'F'.code.toByte() &&
            bytes[8] == 'W'.code.toByte() && bytes[9] == 'E'.code.toByte() &&
            bytes[10] == 'B'.code.toByte() && bytes[11] == 'P'.code.toByte()
        ) {
            return AttachmentActualFormat.IMAGE_WEBP
        }
        if (bytes.size >= 8 &&
            bytes[0] == 0xD0.toByte() && bytes[1] == 0xCF.toByte() &&
            bytes[2] == 0x11.toByte() && bytes[3] == 0xE0.toByte()
        ) {
            return AttachmentActualFormat.LEGACY_BINARY_OFFICE
        }
        if (bytes.size >= 4 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte() &&
            ((bytes[2] == 0x03.toByte() && bytes[3] == 0x04.toByte()) ||
                (bytes[2] == 0x05.toByte() && bytes[3] == 0x06.toByte()))
        ) {
            return if (inspectZipEntries) classifyZipContainer(bytes) else AttachmentActualFormat.DOCX
        }
        if ((bytes.size >= 2 && bytes[0] == 0x4D.toByte() && bytes[1] == 0x5A.toByte()) ||
            (bytes.size >= 4 && bytes[0] == 0x7F.toByte() && bytes[1] == 'E'.code.toByte() &&
                bytes[2] == 'L'.code.toByte() && bytes[3] == 'F'.code.toByte())
        ) {
            return AttachmentActualFormat.UNKNOWN_BINARY
        }

        val text = decodeTextBytes(bytes) ?: return AttachmentActualFormat.UNKNOWN_BINARY
        val trimmed = text.trimStart('\uFEFF').trim()
        if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            if (extractFormattedJson(trimmed) != null) return AttachmentActualFormat.JSON
            if (declaredExtension.equals("json", ignoreCase = true)) return AttachmentActualFormat.JSON
        }
        if (declaredExtension.equals("csv", ignoreCase = true) || looksLikeCsv(trimmed)) {
            return AttachmentActualFormat.CSV
        }
        return AttachmentActualFormat.TXT
    }

    internal fun isExtensionMismatch(declaredExt: String, actual: AttachmentActualFormat): Boolean {
        val ext = declaredExt.lowercase().trim()
        if (ext.isBlank()) return false
        return when (ext) {
            "txt", "log", "md" -> actual != AttachmentActualFormat.TXT
            "csv", "tsv" -> actual != AttachmentActualFormat.CSV
            "json" -> actual != AttachmentActualFormat.JSON
            "docx" -> actual != AttachmentActualFormat.DOCX
            "pdf" -> actual !in setOf(
                AttachmentActualFormat.PDF_TEXT,
                AttachmentActualFormat.PDF_SCANNED_OR_IMAGE_ONLY,
                AttachmentActualFormat.PDF_ENCRYPTED,
                AttachmentActualFormat.PDF_CORRUPT
            )
            "jpg", "jpeg" -> actual != AttachmentActualFormat.IMAGE_JPEG
            "png" -> actual != AttachmentActualFormat.IMAGE_PNG
            "gif" -> actual != AttachmentActualFormat.IMAGE_GIF
            "webp" -> actual != AttachmentActualFormat.IMAGE_WEBP
            "doc", "xls" -> actual != AttachmentActualFormat.LEGACY_BINARY_OFFICE
            else -> false
        }
    }

    internal fun extractExtension(fileName: String): String {
        val dot = fileName.lastIndexOf('.')
        if (dot < 0 || dot == fileName.length - 1) return ""
        return fileName.substring(dot + 1).lowercase().trim()
    }

    internal fun AttachmentActualFormat.isImageFormat(): Boolean =
        this == AttachmentActualFormat.IMAGE_JPEG ||
            this == AttachmentActualFormat.IMAGE_PNG ||
            this == AttachmentActualFormat.IMAGE_GIF ||
            this == AttachmentActualFormat.IMAGE_WEBP

    internal fun AttachmentActualFormat.isValidNonErrorContent(): Boolean =
        this != AttachmentActualFormat.EMPTY &&
            this != AttachmentActualFormat.HTML_OR_ERROR_PAGE &&
            this != AttachmentActualFormat.CORRUPT &&
            this != AttachmentActualFormat.UNKNOWN_BINARY

    private fun classifyZipContainer(bytes: ByteArray): AttachmentActualFormat {
        return try {
            var hasDocumentXml = false
            var hasOtherOfficeXml = false
            var entryCount = 0
            ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
                while (entryCount < MAX_ZIP_ENTRIES) {
                    val entry = zis.nextEntry ?: break
                    entryCount++
                    val name = entry.name.lowercase()
                    if (name == "word/document.xml") hasDocumentXml = true
                    if (name == "xl/workbook.xml" || name == "ppt/presentation.xml") hasOtherOfficeXml = true
                }
            }
            when {
                entryCount == 0 -> AttachmentActualFormat.CORRUPT
                hasDocumentXml -> AttachmentActualFormat.DOCX
                hasOtherOfficeXml -> AttachmentActualFormat.UNSUPPORTED_OFFICE_OPENXML
                else -> AttachmentActualFormat.UNSUPPORTED_ZIP
            }
        } catch (_: Throwable) {
            AttachmentActualFormat.CORRUPT
        }
    }

    private fun extractDocx(bytes: ByteArray): String? {
        return try {
            val xmlParts = linkedMapOf<String, String>()
            var entryCount = 0
            ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
                while (entryCount < MAX_ZIP_ENTRIES) {
                    val entry = zis.nextEntry ?: break
                    entryCount++
                    val name = entry.name.lowercase()
                    if (name == "word/document.xml" ||
                        (name.startsWith("word/header") && name.endsWith(".xml")) ||
                        (name.startsWith("word/footer") && name.endsWith(".xml"))
                    ) {
                        val content = readBoundedZipEntryBytes(zis, MAX_ZIP_XML_BYTES) ?: return null
                        xmlParts[name] = content.toString(Charsets.UTF_8)
                    }
                }
            }
            val mainXml = xmlParts["word/document.xml"] ?: return null
            val orderedKeys = buildList {
                xmlParts.keys.filter { it.startsWith("word/header") }.sorted().forEach { add(it) }
                add("word/document.xml")
                xmlParts.keys.filter { it.startsWith("word/footer") }.sorted().forEach { add(it) }
            }
            val sb = StringBuilder()
            for (key in orderedKeys) {
                val parsed = parseWordProcessingMl(xmlParts[key].orEmpty()) ?: return null
                if (parsed.isNotBlank()) {
                    if (sb.isNotEmpty()) sb.append('\n')
                    sb.append(parsed)
                }
            }
            sb.toString().trim()
        } catch (_: Throwable) {
            null
        }
    }

    private fun readBoundedZipEntryBytes(zis: ZipInputStream, maxBytes: Int): ByteArray? {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (true) {
            val read = zis.read(buf)
            if (read <= 0) break
            total += read
            if (total > maxBytes) return null
            out.write(buf, 0, read)
        }
        return out.toByteArray()
    }

    private fun parseWordProcessingMl(xml: String): String? {
        return try {
            val factory = XmlPullParserFactory.newInstance().apply {
                isNamespaceAware = true
                runCatching { setFeature("http://xmlpull.org/v1/doc/features.html#process-docdecl", false) }
            }
            val parser = factory.newPullParser()
            parser.setInput(StringReader(xml))
            val out = StringBuilder()
            val rowStack = ArrayDeque<MutableList<String>>()
            val cellBufferStack = ArrayDeque<StringBuilder>()
            fun activeTarget(): StringBuilder = cellBufferStack.lastOrNull() ?: out
            var skipDeletedText = false
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> {
                        val local = parser.name?.substringAfter(':') ?: ""
                        when (local) {
                            "delText" -> skipDeletedText = true
                            "tab" -> if (!skipDeletedText) activeTarget().append('\t')
                            "br", "cr" -> if (!skipDeletedText) activeTarget().append('\n')
                            "tr" -> rowStack.addLast(mutableListOf())
                            "tc" -> cellBufferStack.addLast(StringBuilder())
                        }
                    }
                    XmlPullParser.TEXT -> {
                        if (!skipDeletedText) {
                            val text = parser.text.orEmpty()
                            val betweenRowAndCell = rowStack.isNotEmpty() && cellBufferStack.isEmpty()
                            if (!(betweenRowAndCell && text.isBlank())) {
                                activeTarget().append(text)
                            }
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        val local = parser.name?.substringAfter(':') ?: ""
                        when (local) {
                            "delText" -> skipDeletedText = false
                            "p" -> {
                                val target = activeTarget()
                                if (target.isNotEmpty() && !target.endsWith("\n")) {
                                    target.append('\n')
                                }
                            }
                            "tc" -> {
                                val cellText = cellBufferStack.removeLastOrNull()
                                    ?.toString()
                                    ?.replace(Regex("""\n{3,}"""), "\n\n")
                                    ?.trim()
                                    .orEmpty()
                                if (rowStack.isNotEmpty()) {
                                    rowStack.last().add(cellText)
                                } else if (cellText.isNotEmpty()) {
                                    val target = activeTarget()
                                    if (target.isNotEmpty() && !target.endsWith("\n")) {
                                        target.append('\n')
                                    }
                                    target.append(cellText).append('\n')
                                }
                            }
                            "tr" -> {
                                val cells = rowStack.removeLastOrNull().orEmpty()
                                val trimmedRowCells = cells.dropLastWhile { it.isBlank() }
                                if (trimmedRowCells.isNotEmpty()) {
                                    val target = activeTarget()
                                    if (target.isNotEmpty() && !target.endsWith("\n")) {
                                        target.append('\n')
                                    }
                                    target.append(trimmedRowCells.joinToString(" | ")).append('\n')
                                }
                            }
                        }
                    }
                }
                event = parser.next()
            }
            out.toString().replace(Regex("""\n{3,}"""), "\n\n").trim()
        } catch (_: Throwable) {
            null
        }
    }

    private sealed class PdfOutcome {
        data class Extracted(val text: String) : PdfOutcome()
        data object ScannedNeedsOcr : PdfOutcome()
        data object Encrypted : PdfOutcome()
        data object Corrupt : PdfOutcome()
    }

    private fun extractPdf(bytes: ByteArray): PdfOutcome {
        val rawLatin = String(bytes, Charsets.ISO_8859_1)
        if (!rawLatin.startsWith("%PDF-")) return PdfOutcome.Corrupt
        if (rawLatin.contains("/Encrypt")) return PdfOutcome.Encrypted

        val hasTrailerOrObj = rawLatin.contains("obj") && (rawLatin.contains("endobj") || rawLatin.contains("%%EOF"))
        if (!hasTrailerOrObj) return PdfOutcome.Corrupt

        var hasImageSignals = rawLatin.contains("/Subtype /Image") ||
            rawLatin.contains("/Subtype/Image") ||
            rawLatin.contains("/DCTDecode") ||
            rawLatin.contains("/CCITTFaxDecode") ||
            rawLatin.contains("/JPXDecode") ||
            rawLatin.contains("/JBIG2Decode")

        val toUnicodeMap = mutableMapOf<Int, String>()
        val contentCandidates = mutableListOf<String>()
        var streamErrors = 0
        var totalStreams = 0

        var searchFrom = 0
        while (true) {
            val streamIdx = rawLatin.indexOf("stream", startIndex = searchFrom)
            if (streamIdx < 0) break
            // Confirm it is a stream keyword (preceded by >> or whitespace, followed by \r\n or \n)
            val afterKeyword = streamIdx + 6
            val dataStart = when {
                rawLatin.startsWith("\r\n", afterKeyword) -> afterKeyword + 2
                rawLatin.startsWith("\n", afterKeyword) -> afterKeyword + 1
                else -> {
                    searchFrom = afterKeyword
                    continue
                }
            }
            val endStreamIdx = rawLatin.indexOf("endstream", startIndex = dataStart)
            if (endStreamIdx < 0) {
                streamErrors++
                break
            }
            totalStreams++
            val dictWindowStart = (streamIdx - 600).coerceAtLeast(0)
            val dictHeader = rawLatin.substring(dictWindowStart, streamIdx)
            val isImageStream = dictHeader.contains("/Image") ||
                dictHeader.contains("/DCTDecode") ||
                dictHeader.contains("/CCITTFaxDecode") ||
                dictHeader.contains("/JPXDecode") ||
                dictHeader.contains("/JBIG2Decode")
            if (isImageStream) {
                hasImageSignals = true
                searchFrom = endStreamIdx + 9
                continue
            }

            var dataEnd = endStreamIdx
            while (dataEnd > dataStart && (bytes[dataEnd - 1] == '\n'.code.toByte() || bytes[dataEnd - 1] == '\r'.code.toByte())) {
                dataEnd--
            }
            val streamBytes = bytes.copyOfRange(dataStart, dataEnd)
            val decodedBytes = if (dictHeader.contains("/FlateDecode")) {
                inflatePdfStream(streamBytes) ?: run {
                    streamErrors++
                    null
                }
            } else {
                streamBytes
            }
            if (decodedBytes != null) {
                val decodedText = String(decodedBytes, Charsets.ISO_8859_1)
                if (decodedText.contains("beginbfchar") || decodedText.contains("beginbfrange")) {
                    parseToUnicodeCMap(decodedText, toUnicodeMap)
                }
                if (decodedText.contains("BT") || decodedText.contains("Tj") || decodedText.contains("TJ")) {
                    contentCandidates.add(decodedText)
                } else if (decodedText.contains(" Do")) {
                    hasImageSignals = true
                }
            }
            searchFrom = endStreamIdx + 9
        }

        // Also inspect inline uncompressed content streams outside compressed streams if none extracted
        if (contentCandidates.isEmpty() && (rawLatin.contains("BT") && rawLatin.contains("ET"))) {
            contentCandidates.add(rawLatin)
        }

        if (totalStreams > 0 && streamErrors == totalStreams && contentCandidates.isEmpty() && !hasImageSignals) {
            return PdfOutcome.Corrupt
        }

        val extractedChunks = contentCandidates.mapNotNull { streamText ->
            extractTextFromPdfContentStream(streamText, toUnicodeMap).takeIf { it.isNotBlank() }
        }
        val combined = extractedChunks.joinToString("\n").replace(Regex("""\n{3,}"""), "\n\n").trim()
        if (hasMeaningfulPdfText(combined)) {
            return PdfOutcome.Extracted(combined)
        }
        if (hasImageSignals || totalStreams > 0 || rawLatin.contains("/Type /Page")) {
            return PdfOutcome.ScannedNeedsOcr
        }
        return PdfOutcome.Corrupt
    }

    private fun inflatePdfStream(compressed: ByteArray): ByteArray? {
        if (compressed.isEmpty()) return ByteArray(0)
        val inflater = Inflater()
        return try {
            inflater.setInput(compressed)
            val out = ByteArrayOutputStream()
            val buf = ByteArray(8192)
            while (!inflater.finished() && out.size() < MAX_PDF_STREAM_BYTES) {
                val count = inflater.inflate(buf)
                if (count == 0) {
                    if (inflater.needsInput() || inflater.needsDictionary()) break
                } else {
                    out.write(buf, 0, count)
                }
            }
            val result = out.toByteArray()
            if (result.isEmpty() && compressed.size > 4) null else result
        } catch (_: Throwable) {
            null
        } finally {
            inflater.end()
        }
    }

    private fun parseToUnicodeCMap(cmapText: String, out: MutableMap<Int, String>) {
        val bfCharRegex = Regex("""beginbfchar\s*(.*?)\s*endbfchar""", RegexOption.DOT_MATCHES_ALL)
        val pairRegex = Regex("""<([0-9A-Fa-f]+)>\s*<([0-9A-Fa-f]+)>""")
        bfCharRegex.findAll(cmapText).forEach { block ->
            pairRegex.findAll(block.groupValues[1]).forEach { m ->
                val src = m.groupValues[1].toIntOrNull(16)
                val dst = decodeUtf16BeHex(m.groupValues[2])
                if (src != null && dst.isNotEmpty()) out[src] = dst
            }
        }
        val bfRangeRegex = Regex("""beginbfrange\s*(.*?)\s*endbfrange""", RegexOption.DOT_MATCHES_ALL)
        val rangeRegex = Regex("""<([0-9A-Fa-f]+)>\s*<([0-9A-Fa-f]+)>\s*<([0-9A-Fa-f]+)>""")
        bfRangeRegex.findAll(cmapText).forEach { block ->
            rangeRegex.findAll(block.groupValues[1]).forEach { m ->
                val start = m.groupValues[1].toIntOrNull(16) ?: return@forEach
                val end = m.groupValues[2].toIntOrNull(16) ?: return@forEach
                val dstStart = m.groupValues[3].toIntOrNull(16) ?: return@forEach
                val span = (end - start).coerceAtMost(512)
                for (offset in 0..span) {
                    val codePoint = dstStart + offset
                    if (Character.isValidCodePoint(codePoint)) {
                        out[start + offset] = String(Character.toChars(codePoint))
                    }
                }
            }
        }
    }

    private fun extractTextFromPdfContentStream(
        streamText: String,
        toUnicodeMap: Map<Int, String>
    ): String {
        val out = StringBuilder()
        val btBlocks = Regex("""\bBT\b(.*?)\bET\b""", RegexOption.DOT_MATCHES_ALL).findAll(streamText)
        for (block in btBlocks) {
            val body = block.groupValues[1]
            var i = 0
            val len = body.length
            while (i < len) {
                when (val ch = body[i]) {
                    '(' -> {
                        val (literal, nextIdx) = readPdfLiteralString(body, i)
                        if (literal.isNotEmpty()) out.append(literal)
                        i = nextIdx
                    }
                    '<' -> {
                        if (i + 1 < len && body[i + 1] == '<') {
                            i += 2
                        } else {
                            val endHex = body.indexOf('>', i + 1)
                            if (endHex > i) {
                                val hex = body.substring(i + 1, endHex).replace(Regex("""\s+"""), "")
                                out.append(decodePdfHexString(hex, toUnicodeMap))
                                i = endHex + 1
                            } else {
                                i++
                            }
                        }
                    }
                    '[' -> {
                        val (arrayText, nextIdx) = readPdfTjArray(body, i, toUnicodeMap)
                        if (arrayText.isNotEmpty()) out.append(arrayText)
                        i = nextIdx
                    }
                    'T' -> {
                        if (i + 1 < len && (body[i + 1] == '*' || body[i + 1] == 'd' || body[i + 1] == 'D')) {
                            if (out.isNotEmpty() && !out.endsWith("\n")) out.append('\n')
                            i += 2
                        } else {
                            i++
                        }
                    }
                    '\'', '"' -> {
                        if (out.isNotEmpty() && !out.endsWith("\n")) out.append('\n')
                        i++
                    }
                    else -> {
                        val _unused = ch
                        i++
                    }
                }
            }
            if (out.isNotEmpty() && !out.endsWith("\n")) out.append('\n')
        }
        return out.toString().trim()
    }

    private fun readPdfTjArray(
        body: String,
        startIdx: Int,
        toUnicodeMap: Map<Int, String>
    ): Pair<String, Int> {
        val sb = StringBuilder()
        var i = startIdx + 1
        val len = body.length
        while (i < len && body[i] != ']') {
            when (body[i]) {
                '(' -> {
                    val (lit, nextIdx) = readPdfLiteralString(body, i)
                    sb.append(lit)
                    i = nextIdx
                }
                '<' -> {
                    val endHex = body.indexOf('>', i + 1)
                    if (endHex > i) {
                        val hex = body.substring(i + 1, endHex).replace(Regex("""\s+"""), "")
                        sb.append(decodePdfHexString(hex, toUnicodeMap))
                        i = endHex + 1
                    } else {
                        i++
                    }
                }
                '-', in '0'..'9' -> {
                    val numStart = i
                    i++
                    while (i < len && (body[i].isDigit() || body[i] == '.')) i++
                    val adjustment = body.substring(numStart, i).toDoubleOrNull() ?: 0.0
                    if (adjustment <= -120.0 && sb.isNotEmpty() && !sb.endsWith(" ")) {
                        sb.append(' ')
                    }
                }
                else -> i++
            }
        }
        return sb.toString() to (if (i < len && body[i] == ']') i + 1 else len)
    }

    private fun readPdfLiteralString(text: String, startIdx: Int): Pair<String, Int> {
        val sb = StringBuilder()
        var i = startIdx + 1
        var depth = 1
        val len = text.length
        while (i < len && depth > 0) {
            val c = text[i]
            if (c == '\\' && i + 1 < len) {
                val next = text[i + 1]
                when (next) {
                    'n' -> { sb.append('\n'); i += 2 }
                    'r' -> { sb.append('\r'); i += 2 }
                    't' -> { sb.append('\t'); i += 2 }
                    'b' -> { sb.append('\b'); i += 2 }
                    'f' -> { sb.append('\u000C'); i += 2 }
                    '(', ')', '\\' -> { sb.append(next); i += 2 }
                    '\r', '\n' -> {
                        i += 2
                        if (next == '\r' && i < len && text[i] == '\n') i++
                    }
                    in '0'..'7' -> {
                        var octEnd = i + 2
                        while (octEnd < len && octEnd < i + 4 && text[octEnd] in '0'..'7') octEnd++
                        val code = text.substring(i + 1, octEnd).toIntOrNull(8) ?: 32
                        sb.append(code.toChar())
                        i = octEnd
                    }
                    else -> { sb.append(next); i += 2 }
                }
            } else if (c == '(') {
                depth++
                sb.append(c)
                i++
            } else if (c == ')') {
                depth--
                if (depth > 0) sb.append(c)
                i++
            } else {
                sb.append(c)
                i++
            }
        }
        return sb.toString() to i
    }

    private fun decodePdfHexString(hex: String, toUnicodeMap: Map<Int, String>): String {
        if (hex.isBlank()) return ""
        val normalized = if (hex.length % 2 != 0) "${hex}0" else hex
        if (normalized.uppercase().startsWith("FEFF")) {
            return decodeUtf16BeHex(normalized.substring(4))
        }
        if (toUnicodeMap.isNotEmpty()) {
            val sb = StringBuilder()
            val step = if (normalized.length % 4 == 0 && normalized.length >= 4) 4 else 2
            var idx = 0
            var matched = false
            while (idx + step <= normalized.length) {
                val code = normalized.substring(idx, idx + step).toIntOrNull(16)
                val mapped = code?.let { toUnicodeMap[it] }
                if (mapped != null) {
                    sb.append(mapped)
                    matched = true
                }
                idx += step
            }
            if (matched) return sb.toString()
        }
        val bytes = ByteArray(normalized.length / 2) { idx ->
            normalized.substring(idx * 2, idx * 2 + 2).toInt(16).toByte()
        }
        return String(bytes, Charsets.ISO_8859_1)
    }

    private fun decodeUtf16BeHex(hex: String): String {
        if (hex.isBlank()) return ""
        val clean = hex.replace(Regex("""\s+"""), "")
        if (clean.length < 4) {
            val cp = clean.toIntOrNull(16) ?: return ""
            return if (Character.isValidCodePoint(cp)) String(Character.toChars(cp)) else ""
        }
        val bytes = ByteArray(clean.length / 2) { idx ->
            clean.substring(idx * 2, idx * 2 + 2).toInt(16).toByte()
        }
        return String(bytes, Charsets.UTF_16BE)
    }

    private fun hasMeaningfulPdfText(text: String): Boolean {
        if (text.isBlank()) return false
        return text.any { it.isLetterOrDigit() }
    }

    private fun extractFormattedJson(raw: String): String? {
        val trimmed = raw.trimStart('\uFEFF').trim()
        return runCatching {
            when {
                trimmed.startsWith("{") -> JSONObject(trimmed).toString(2)
                trimmed.startsWith("[") -> JSONArray(trimmed).toString(2)
                else -> null
            }
        }.getOrNull()
    }

    private fun looksLikeCsv(text: String): Boolean {
        val lines = text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.take(5).toList()
        if (lines.size < 2) return false
        val delimiter = listOf(',', ';', '\t').firstOrNull { d -> lines[0].count { it == d } >= 1 } ?: return false
        val firstCount = lines[0].count { it == delimiter }
        return firstCount >= 1 && lines.drop(1).all { it.count { c -> c == delimiter } == firstCount }
    }

    private fun normalizeCsvText(raw: String): String {
        val lines = raw.replace("\r\n", "\n").replace('\r', '\n')
            .lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toList()
        if (lines.isEmpty()) return ""
        val delimiter = listOf(',', ';', '\t').maxByOrNull { d -> lines[0].count { it == d } } ?: ','
        return lines.joinToString("\n") { line ->
            parseCsvRow(line, delimiter).joinToString(" | ")
        }
    }

    private fun parseCsvRow(line: String, delimiter: Char): List<String> {
        val cells = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            if (c == '"') {
                if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                    current.append('"')
                    i += 2
                    continue
                }
                inQuotes = !inQuotes
            } else if (c == delimiter && !inQuotes) {
                cells.add(current.toString().trim())
                current.clear()
            } else {
                current.append(c)
            }
            i++
        }
        cells.add(current.toString().trim())
        return cells
    }

    private fun decodeTextBytes(bytes: ByteArray): String? {
        if (bytes.isEmpty()) return ""
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
        }
        val offset = if (bytes.size >= 3 &&
            bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()
        ) 3 else 0
        if (bytes.copyOfRange(offset, bytes.size).any { it == 0.toByte() }) return null

        val utf8Strict = runCatching {
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes, offset, bytes.size - offset))
                .toString()
        }.getOrNull()

        val candidate = utf8Strict ?: runCatching {
            val cp1256 = Charset.forName("windows-1256")
            cp1256.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes, offset, bytes.size - offset))
                .toString()
        }.getOrNull() ?: return null

        val controlCount = candidate.count { it.code < 32 && it != '\n' && it != '\r' && it != '\t' }
        if (controlCount > 0 && controlCount * 20 > candidate.length.coerceAtLeast(1)) return null
        return candidate
    }

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }
}
