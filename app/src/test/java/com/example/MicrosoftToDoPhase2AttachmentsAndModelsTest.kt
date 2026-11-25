package com.example

import android.app.Application
import android.util.Base64
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.migration.mstodo.AttachmentActualFormat
import com.example.migration.mstodo.AttachmentExtractionStatus
import com.example.migration.mstodo.AttachmentTextExtractor
import com.example.migration.mstodo.AttachmentTransferManager
import com.example.migration.mstodo.AttachmentTransferResult
import com.example.migration.mstodo.DraftAttachmentCategory
import com.example.migration.mstodo.DraftAttachmentItem
import com.example.migration.mstodo.MicrosoftOAuthManager
import com.example.migration.mstodo.MicrosoftToDoParser
import com.example.migration.mstodo.MicrosoftTokenStore
import com.example.migration.mstodo.MsGraphUser
import com.example.migration.mstodo.MsTaskAttachment
import com.example.migration.mstodo.MsToDoRawListBundle
import com.example.migration.mstodo.MsToDoRawSnapshot
import com.example.migration.mstodo.MsTodoList
import com.example.migration.mstodo.MsTodoTask
import com.example.migration.mstodo.OkHttpMicrosoftGraphClient
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MicrosoftToDoPhase2AttachmentsAndModelsTest {

    private lateinit var context: Application
    private lateinit var db: AppDatabase

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `1_and_2_and_3_and_8 - Graph model reads completedDateTime independently recurrence pattern range categories and preserves all fields on roundtrip`() {
        val graphTaskJson = JSONObject().apply {
            put("id", "TASK-PH2-01")
            put("title", "إيجار شقة 1 الضباب - شهر مارس")
            put("status", "completed")
            put("importance", "high")
            put("isReminderOn", true)
            put("body", JSONObject().put("content", "دفعة شهر مارس").put("contentType", "html"))
            put("dueDateTime", JSONObject().put("dateTime", "2026-03-01T00:00:00.0000000").put("timeZone", "Asia/Riyadh"))
            put("completedDateTime", JSONObject().put("dateTime", "2026-03-04T14:25:00.0000000").put("timeZone", "UTC"))
            put("reminderDateTime", JSONObject().put("dateTime", "2026-03-01T09:00:00.0000000").put("timeZone", "Asia/Riyadh"))
            put("startDateTime", JSONObject().put("dateTime", "2026-02-25T08:00:00.0000000").put("timeZone", "Asia/Riyadh"))
            put(
                "recurrence",
                JSONObject()
                    .put(
                        "pattern",
                        JSONObject()
                            .put("type", "relativeMonthly")
                            .put("interval", 3)
                            .put("dayOfMonth", 1)
                            .put("month", 3)
                            .put("daysOfWeek", JSONArray().put("sunday").put("wednesday"))
                            .put("firstDayOfWeek", "sunday")
                            .put("index", "first")
                    )
                    .put(
                        "range",
                        JSONObject()
                            .put("type", "endDate")
                            .put("startDate", "2026-01-01")
                            .put("endDate", "2026-12-31")
                            .put("numberOfOccurrences", 4)
                            .put("recurrenceTimeZone", "Arab Standard Time")
                    )
            )
            put("categories", JSONArray().put("إيجارات").put("مستعجل"))
            put("createdDateTime", "2026-01-01T10:00:00Z")
            put("lastModifiedDateTime", "2026-03-04T14:25:01Z")
            put("@odata.etag", "W/\"etag-123\"")
            put("checklistItems", JSONArray().put(JSONObject().put("id", "ck1").put("displayName", "مراجعة التحويل")))
            put("hasAttachments", true)
            put(
                "attachments",
                JSONArray().put(
                    JSONObject()
                        .put("id", "ATT-REF-1")
                        .put("@odata.type", "#microsoft.graph.referenceAttachment")
                        .put("name", "Lease_Folder_OneDrive")
                        .put("contentType", "application/octet-stream")
                        .put("sourceUrl", "https://onedrive.live.com/view/lease1")
                        .put("providerType", "oneDriveConsumer")
                        .put("previewUrl", "https://onedrive.live.com/preview/lease1")
                        .put("isFolder", true)
                        .put("permission", "view")
                )
            )
        }

        val listJson = JSONObject()
            .put("id", "LIST-DABAB")
            .put("displayName", "شقة 1 الضباب")
            .put("isOwner", true)
            .put("isShared", true)
            .put("customTag", "keep-me")

        val parsedList = MsTodoList.fromJson(listJson)
        val parsedTask = MsTodoTask.fromGraphJson("LIST-DABAB", graphTaskJson)

        // Check independent completedDateTime vs dueDateTime
        assertEquals("2026-03-01T00:00:00.0000000", parsedTask.dueDateIso)
        assertEquals("Asia/Riyadh", parsedTask.dueDateTimeZone)
        assertEquals("2026-03-04T14:25:00.0000000", parsedTask.completedDateTimeIso)
        assertEquals("UTC", parsedTask.completedDateTimeZone)
        assertFalse(parsedTask.dueDateIso == parsedTask.completedDateTimeIso)

        // Check recurrence pattern & range
        assertEquals("relativeMonthly", parsedTask.recurrencePatternType)
        assertEquals(3, parsedTask.recurrenceInterval)
        assertEquals(1, parsedTask.recurrenceDayOfMonth)
        assertEquals(3, parsedTask.recurrenceMonth)
        assertEquals(listOf("sunday", "wednesday"), parsedTask.recurrenceDaysOfWeek)
        assertEquals("sunday", parsedTask.recurrenceFirstDayOfWeek)
        assertEquals("first", parsedTask.recurrenceIndex)
        assertEquals("endDate", parsedTask.recurrenceRangeType)
        assertEquals("2026-01-01", parsedTask.recurrenceStartDate)
        assertEquals("2026-12-31", parsedTask.recurrenceEndDate)
        assertEquals(4, parsedTask.recurrenceNumberOfOccurrences)
        assertEquals("Arab Standard Time", parsedTask.recurrenceTimeZone)

        // Check categories & lossless raw extra fields
        assertEquals(listOf("إيجارات", "مستعجل"), parsedTask.categories)
        assertTrue(parsedTask.isReminderOn)
        assertEquals("html", parsedTask.bodyContentType)
        assertEquals("2026-02-25T08:00:00.0000000", parsedTask.startDateTimeIso)
        assertTrue(parsedTask.rawExtraJson.contains("checklistItems"))
        assertTrue(parsedTask.rawExtraJson.contains("etag-123"))

        // Roundtrip via MsToDoRawSnapshot.toJsonString() -> fromJsonString()
        val snapshot = MsToDoRawSnapshot(
            user = MsGraphUser("u1", "مالك العقار", "owner@aqarplus.sa"),
            lists = listOf(MsToDoRawListBundle(parsedList, listOf(parsedTask)))
        )
        val encodedJson = snapshot.toJsonString()
        val restored = MsToDoRawSnapshot.fromJsonString(encodedJson)
        val restoredList = restored.lists.single().list
        val restoredTask = restored.lists.single().tasks.single()

        assertEquals(parsedList, restoredList)
        assertEquals(parsedTask, restoredTask)
        assertTrue(restoredTask.attachments.single().isReferenceAttachment)
        assertEquals("https://onedrive.live.com/view/lease1", restoredTask.attachments.single().sourceUrl)
        assertEquals("oneDriveConsumer", restoredTask.attachments.single().providerType)
        assertTrue(restoredTask.attachments.single().isFolder)

        // Ensure content hash changes if completedDateTime or recurrence range or categories change
        val hash1 = MicrosoftToDoParser.computeTaskContentHash(parsedTask)
        val hash2 = MicrosoftToDoParser.computeTaskContentHash(parsedTask.copy(recurrenceEndDate = "2027-06-30"))
        val hash3 = MicrosoftToDoParser.computeTaskContentHash(parsedTask.copy(categories = listOf("إيجارات")))
        assertFalse(hash1 == hash2)
        assertFalse(hash1 == hash3)
    }

    @Test
    fun `4 - extracts text locally from TXT CSV JSON DOCX and text-layer PDF`() {
        // TXT
        val txtBytes = "مستأجر: خالد العتيبي\nعداد الكهرباء: 300991122".toByteArray(Charsets.UTF_8)
        val txtRes = AttachmentTextExtractor.extractFromBytes(txtBytes, "notes.txt", "text/plain")
        assertEquals(AttachmentActualFormat.TXT, txtRes.actualFormat)
        assertEquals(AttachmentExtractionStatus.EXTRACTED, txtRes.status)
        assertTrue(txtRes.extractedText.contains("300991122"))
        assertFalse(txtRes.needsOcr)

        // CSV
        val csvBytes = "الوحدة,المستأجر,الإيجار\n\"شقة 1, الدور الأرضي\",سعيد محمد,2500\nشقة 2,فهد علي,2200"
            .toByteArray(Charsets.UTF_8)
        val csvRes = AttachmentTextExtractor.extractFromBytes(csvBytes, "units.csv", "text/csv")
        assertEquals(AttachmentActualFormat.CSV, csvRes.actualFormat)
        assertEquals(AttachmentExtractionStatus.EXTRACTED, csvRes.status)
        assertTrue(csvRes.extractedText.contains("شقة 1, الدور الأرضي | سعيد محمد | 2500"))

        // JSON
        val jsonBytes = """{"unit":"شقة 1 الضباب","rent":2500,"waterMeter":"W-7788"}""".toByteArray(Charsets.UTF_8)
        val jsonRes = AttachmentTextExtractor.extractFromBytes(jsonBytes, "details.json", "application/json")
        assertEquals(AttachmentActualFormat.JSON, jsonRes.actualFormat)
        assertEquals(AttachmentExtractionStatus.EXTRACTED, jsonRes.status)
        assertTrue(jsonRes.extractedText.contains("W-7788"))

        // DOCX (real ZIP package with word/document.xml + table + delText ignored)
        val docxXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
              <w:body>
                <w:p><w:r><w:t>عقد إيجار شقة 1 الضباب</w:t></w:r></w:p>
                <w:p><w:r><w:delText>نص محذوف</w:delText><w:t>الإيجار الشهري: 2800 ريال</w:t></w:r></w:p>
                <w:tbl><w:tr><w:tc><w:p><w:r><w:t>عداد الكهرباء</w:t></w:r></w:p></w:tc><w:tc><w:p><w:r><w:t>EL-554433</w:t></w:r></w:p></w:tc></w:tr></w:tbl>
              </w:body>
            </w:document>
        """.trimIndent()
        val docxBytes = buildMinimalDocxBytes(docxXml)
        val docxRes = AttachmentTextExtractor.extractFromBytes(
            docxBytes,
            "lease.docx",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        )
        assertEquals(AttachmentActualFormat.DOCX, docxRes.actualFormat)
        assertEquals(AttachmentExtractionStatus.EXTRACTED, docxRes.status)
        assertTrue(docxRes.extractedText.contains("عقد إيجار شقة 1 الضباب"))
        assertTrue(docxRes.extractedText.contains("2800"))
        assertTrue(docxRes.extractedText.contains("عداد الكهرباء | EL-554433"))
        assertFalse(docxRes.extractedText.contains("نص محذوف"))

        // Text-layer PDF (FlateDecode compressed content stream + ToUnicode UTF-16BE)
        val pdfBytes = buildTextLayerFlatePdf("Lease Rent 3200 SAR Unit 4")
        val pdfRes = AttachmentTextExtractor.extractFromBytes(pdfBytes, "contract_text.pdf", "application/pdf")
        assertEquals(AttachmentActualFormat.PDF_TEXT, pdfRes.actualFormat)
        assertEquals(AttachmentExtractionStatus.EXTRACTED, pdfRes.status)
        assertTrue(pdfRes.extractedText.contains("Lease Rent 3200 SAR Unit 4"))
        assertFalse(pdfRes.needsOcr)
    }

    @Test
    fun `5 - detects scanned image-only PDF and image files clearly as needing future OCR`() {
        val scannedPdf = buildScannedImageOnlyPdf()
        val scannedRes = AttachmentTextExtractor.extractFromBytes(scannedPdf, "scanned_id.pdf", "application/pdf")
        assertEquals(AttachmentActualFormat.PDF_SCANNED_OR_IMAGE_ONLY, scannedRes.actualFormat)
        assertEquals(AttachmentExtractionStatus.NEEDS_OCR_SCANNED_PDF, scannedRes.status)
        assertTrue(scannedRes.needsOcr)
        assertTrue(scannedRes.extractedText.isBlank())
        assertTrue(scannedRes.failureReasonAr.contains("OCR"))

        // Valid PNG image -> marked NEEDS_OCR_IMAGE, OCR NOT executed
        val validPng = byteArrayOf(
            0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
            0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52
        )
        val pngRes = AttachmentTextExtractor.extractFromBytes(validPng, "meter_photo.png", "image/png")
        assertEquals(AttachmentActualFormat.IMAGE_PNG, pngRes.actualFormat)
        assertEquals(AttachmentExtractionStatus.NEEDS_OCR_IMAGE, pngRes.status)
        assertTrue(pngRes.needsOcr)
        assertTrue(pngRes.extractedText.isBlank())
    }

    @Test
    fun `6 - safely handles empty corrupt oversized and extension-mismatched files by inspecting actual content`() {
        // Empty file
        val emptyRes = AttachmentTextExtractor.extractFromBytes(ByteArray(0), "empty.txt", "text/plain")
        assertEquals(AttachmentActualFormat.EMPTY, emptyRes.actualFormat)
        assertEquals(AttachmentExtractionStatus.EMPTY_FILE, emptyRes.status)

        // Misleading extension: PNG image named "fake_contract.pdf"
        val validPng = byteArrayOf(
            0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
            0x00, 0x00, 0x00, 0x0D
        )
        val mismatchImageRes = AttachmentTextExtractor.extractFromBytes(validPng, "fake_contract.pdf", "application/pdf")
        assertEquals(AttachmentActualFormat.IMAGE_PNG, mismatchImageRes.actualFormat)
        assertEquals("image/png", mismatchImageRes.actualMimeType)
        assertTrue(mismatchImageRes.extensionMismatch)
        assertEquals(AttachmentExtractionStatus.NEEDS_OCR_IMAGE, mismatchImageRes.status)
        assertTrue(mismatchImageRes.needsOcr)

        // Misleading extension: DOCX archive named "memo.txt"
        val docxBytes = buildMinimalDocxBytes(
            "<w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"><w:body><w:p><w:r><w:t>محتوى وورد فعلي</w:t></w:r></w:p></w:body></w:document>"
        )
        val mismatchDocxRes = AttachmentTextExtractor.extractFromBytes(docxBytes, "memo.txt", "text/plain")
        assertEquals(AttachmentActualFormat.DOCX, mismatchDocxRes.actualFormat)
        assertTrue(mismatchDocxRes.extensionMismatch)
        assertEquals(AttachmentExtractionStatus.EXTRACTED, mismatchDocxRes.status)
        assertTrue(mismatchDocxRes.extractedText.contains("محتوى وورد فعلي"))

        // Corrupt JSON
        val badJson = """{"rent": 2500, "broken": ["""
        val badJsonRes = AttachmentTextExtractor.extractFromBytes(badJson.toByteArray(), "broken.json", "application/json")
        assertEquals(AttachmentExtractionStatus.FAILED, badJsonRes.status)
        assertTrue(badJsonRes.failureReasonAr.contains("JSON"))

        // Corrupt DOCX (valid PK header, broken ZIP body)
        val corruptZip = byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0x14, 0x00, 0x00, 0x00, 0x99.toByte(), 0x77)
        val corruptZipRes = AttachmentTextExtractor.extractFromBytes(corruptZip, "corrupt.docx", "application/octet-stream")
        assertEquals(AttachmentExtractionStatus.FAILED, corruptZipRes.status)
        assertTrue(corruptZipRes.failureReasonAr.isNotBlank())

        // Corrupt PDF
        val corruptPdf = "%PDF-1.4\nGARBAGE_NO_END_OBJECT".toByteArray()
        val corruptPdfRes = AttachmentTextExtractor.extractFromBytes(corruptPdf, "corrupt.pdf", "application/pdf")
        assertEquals(AttachmentExtractionStatus.FAILED, corruptPdfRes.status)

        // Legacy OLE2 .doc binary -> explicitly unsupported without crashing
        val legacyDoc = byteArrayOf(0xD0.toByte(), 0xCF.toByte(), 0x11, 0xE0.toByte(), 0xA1.toByte(), 0xB1.toByte(), 0x1A, 0xE1.toByte())
        val legacyRes = AttachmentTextExtractor.extractFromBytes(legacyDoc, "old_contract.doc", "application/msword")
        assertEquals(AttachmentActualFormat.LEGACY_BINARY_OFFICE, legacyRes.actualFormat)
        assertEquals(AttachmentExtractionStatus.UNSUPPORTED_FORMAT, legacyRes.status)

        // Oversized file -> safely flagged TOO_LARGE
        val hugeFile = File(context.cacheDir, "oversized_test.txt")
        hugeFile.outputStream().use { out ->
            out.write("hello".toByteArray())
        }
        val raf = java.io.RandomAccessFile(hugeFile, "rw")
        raf.setLength(AttachmentTextExtractor.MAX_EXTRACT_FILE_BYTES + 1024L)
        raf.close()
        val oversizedRes = AttachmentTextExtractor.extractFromFile(hugeFile, "oversized_test.txt", "text/plain")
        hugeFile.delete()
        assertEquals(AttachmentExtractionStatus.TOO_LARGE, oversizedRes.status)
    }

    @Test
    fun `7 - AttachmentTransferManager preserves original file SHA-256 and provenance when extraction fails or detects mismatch`() = runBlocking {
        val store = MicrosoftTokenStore(context)
        val oauth = MicrosoftOAuthManager(context, store)
        val graph = OkHttpMicrosoftGraphClient(store, oauth)
        val manager = AttachmentTransferManager(context, graph, db.importedAttachmentDao())

        // Case A: Corrupt DOCX (valid PK header, broken XML inside) -> File + SHA-256 + sourceAttachmentId MUST stay preserved
        val corruptDocxBytes = buildZipWithCustomEntry("word/document.xml", "<w:document><broken".toByteArray())
        val expectedDocxSha = AttachmentTextExtractor.sha256Hex(corruptDocxBytes)
        val resCorruptDocx = manager.transferAndVerify(
            draft = DraftAttachmentItem(
                sourceListId = "L-PH2",
                sourceTaskId = "T-CORRUPT",
                sourceAttachmentId = "ATT-CORRUPT-DOCX",
                fileName = "corrupt_lease.docx",
                contentType = "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                category = DraftAttachmentCategory.CONTRACT,
                contentBytesBase64 = Base64.encodeToString(corruptDocxBytes, Base64.NO_WRAP)
            ),
            propertyId = 1L,
            unitId = 2L,
            tenantId = 3L,
            leaseGroupId = null
        ) as AttachmentTransferResult.Verified

        assertEquals("VERIFIED", resCorruptDocx.entity.validationStatus)
        assertEquals(expectedDocxSha, resCorruptDocx.entity.sha256)
        assertEquals("ATT-CORRUPT-DOCX", resCorruptDocx.entity.sourceAttachmentId)
        assertEquals("att:L-PH2:T-CORRUPT:ATT-CORRUPT-DOCX", resCorruptDocx.entity.sourceKey)
        assertTrue(File(resCorruptDocx.entity.localPath).exists())
        assertNotNull(resCorruptDocx.extraction)
        assertEquals(AttachmentExtractionStatus.FAILED, resCorruptDocx.extraction!!.status)
        assertEquals(expectedDocxSha, resCorruptDocx.extraction!!.sha256)
        assertEquals("ATT-CORRUPT-DOCX", resCorruptDocx.extraction!!.sourceAttachmentId)

        // Case B: Valid PNG saved with wrong .pdf extension -> preserved & reclassified by actual bytes
        val validPng = byteArrayOf(
            0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
            0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52
        )
        val expectedPngSha = AttachmentTextExtractor.sha256Hex(validPng)
        val resMismatch = manager.transferAndVerify(
            draft = DraftAttachmentItem(
                sourceListId = "L-PH2",
                sourceTaskId = "T-MISMATCH",
                sourceAttachmentId = "ATT-MISMATCH-PNG",
                fileName = "id_scan.pdf",
                contentType = "application/pdf",
                category = DraftAttachmentCategory.ID_DOCUMENT,
                contentBytesBase64 = Base64.encodeToString(validPng, Base64.NO_WRAP)
            ),
            propertyId = 1L,
            unitId = 2L,
            tenantId = 3L,
            leaseGroupId = null
        ) as AttachmentTransferResult.Verified

        assertEquals("image/png", resMismatch.entity.mimeType)
        assertEquals(expectedPngSha, resMismatch.entity.sha256)
        assertEquals("ATT-MISMATCH-PNG", resMismatch.entity.sourceAttachmentId)
        assertTrue(resMismatch.extraction!!.extensionMismatch)
        assertEquals(AttachmentActualFormat.IMAGE_PNG, resMismatch.extraction!!.actualFormat)
        assertEquals(AttachmentExtractionStatus.NEEDS_OCR_IMAGE, resMismatch.extraction!!.status)
        assertTrue(resMismatch.extraction!!.needsOcr)

        // Case C: Parser extractAttachments exposes inline extraction metadata cleanly on DraftAttachmentItem
        val taskWithTxt = MsTodoTask(
            id = "T-INLINE-TXT",
            listId = "L-PH2",
            title = "مرفق نصي",
            attachments = listOf(
                MsTaskAttachment(
                    id = "ATT-TXT-1",
                    name = "meter_info.txt",
                    contentType = "text/plain",
                    contentBytesBase64 = Base64.encodeToString("عداد ماء 990011".toByteArray(), Base64.NO_WRAP)
                )
            )
        )
        val parsedTask = MicrosoftToDoParser.parseTask(taskWithTxt)
        val attDraft = parsedTask.attachments.single()
        assertEquals(AttachmentExtractionStatus.EXTRACTED, attDraft.extractionStatus)
        assertEquals(AttachmentActualFormat.TXT, attDraft.detectedFormat)
        assertTrue(attDraft.extractedText.contains("990011"))
        assertFalse(attDraft.needsOcr)

        // Case D: OneDrive/SharePoint referenceAttachment preserves externalUrl cleanly
        val refResult = manager.transferAndVerify(
            draft = DraftAttachmentItem(
                sourceListId = "L-PH2",
                sourceTaskId = "T-REF",
                sourceAttachmentId = "ATT-ONEDRIVE",
                fileName = "SharePointContract.pdf",
                isReferenceAttachment = true,
                externalUrl = "https://tenant.sharepoint.com/sites/aqar/contract.pdf"
            ),
            propertyId = 1L,
            unitId = 2L,
            tenantId = 3L,
            leaseGroupId = null
        ) as AttachmentTransferResult.Failed
        assertEquals("https://tenant.sharepoint.com/sites/aqar/contract.pdf", refResult.entity.externalUrl)
        assertEquals(AttachmentExtractionStatus.CLOUD_REFERENCE_UNAVAILABLE, refResult.extraction!!.status)
    }

    private fun buildMinimalDocxBytes(documentXml: String): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry("[Content_Types].xml"))
            zos.write("<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\"/>".toByteArray())
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("word/document.xml"))
            zos.write(documentXml.toByteArray(Charsets.UTF_8))
            zos.closeEntry()
        }
        return baos.toByteArray()
    }

    private fun buildZipWithCustomEntry(entryName: String, content: ByteArray): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry(entryName))
            zos.write(content)
            zos.closeEntry()
        }
        return baos.toByteArray()
    }

    private fun buildTextLayerFlatePdf(text: String): ByteArray {
        val streamBody = "BT\n/F1 12 Tf\n72 720 Td\n($text) Tj\nET\n".toByteArray(Charsets.ISO_8859_1)
        val compressed = deflateBytes(streamBody)
        val out = ByteArrayOutputStream()
        out.write("%PDF-1.4\n".toByteArray())
        out.write("1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n".toByteArray())
        out.write("2 0 obj\n<< /Type /Pages /Kids [3 0 R] /Count 1 >>\nendobj\n".toByteArray())
        out.write("3 0 obj\n<< /Type /Page /Parent 2 0 R /Contents 4 0 R >>\nendobj\n".toByteArray())
        out.write("4 0 obj\n<< /Length ${compressed.size} /Filter /FlateDecode >>\nstream\n".toByteArray())
        out.write(compressed)
        out.write("\nendstream\nendobj\n%%EOF\n".toByteArray())
        return out.toByteArray()
    }

    private fun buildScannedImageOnlyPdf(): ByteArray {
        val pageOps = "q\n595 0 0 842 0 0 cm\n/Im1 Do\nQ\n".toByteArray(Charsets.ISO_8859_1)
        val fakeJpegStream = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xD9.toByte())
        val out = ByteArrayOutputStream()
        out.write("%PDF-1.4\n".toByteArray())
        out.write("1 0 obj\n<< /Type /Page /Resources << /XObject << /Im1 2 0 R >> >> /Contents 3 0 R >>\nendobj\n".toByteArray())
        out.write("2 0 obj\n<< /Type /XObject /Subtype /Image /Filter /DCTDecode /Width 595 /Height 842 /Length ${fakeJpegStream.size} >>\nstream\n".toByteArray())
        out.write(fakeJpegStream)
        out.write("\nendstream\nendobj\n".toByteArray())
        out.write("3 0 obj\n<< /Length ${pageOps.size} >>\nstream\n".toByteArray())
        out.write(pageOps)
        out.write("\nendstream\nendobj\n%%EOF\n".toByteArray())
        return out.toByteArray()
    }

    private fun deflateBytes(input: ByteArray): ByteArray {
        val deflater = Deflater()
        deflater.setInput(input)
        deflater.finish()
        val out = ByteArrayOutputStream()
        val buf = ByteArray(1024)
        while (!deflater.finished()) {
            val count = deflater.deflate(buf)
            out.write(buf, 0, count)
        }
        deflater.end()
        return out.toByteArray()
    }
}
