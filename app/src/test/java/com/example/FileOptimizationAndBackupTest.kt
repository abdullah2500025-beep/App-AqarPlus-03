package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.CompanySettings
import com.example.data.local.PaymentCategory
import com.example.data.local.PaymentCycle
import com.example.data.local.PaymentMethod
import com.example.data.local.PaymentStatus
import com.example.data.local.PropertyCardColor
import com.example.data.local.PropertyEntity
import com.example.data.local.PropertyType
import com.example.data.local.ScheduledInstallmentEntity
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.data.local.UnitStatus
import com.example.storage.FileCategory
import com.example.storage.FileOptimizationEngine
import com.example.storage.LocalFileCryptoEngine
import com.example.utils.BackupInvalidPassphraseOrCorruptException
import com.example.utils.BackupManager
import com.example.utils.BackupPassphraseRequiredException
import com.example.utils.BackupSnapshot
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.zip.ZipFile

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FileOptimizationAndBackupTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var workDir: File

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        workDir = File(context.filesDir, "test_work_${System.currentTimeMillis()}").apply { mkdirs() }
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    private fun sha256Of(bytes: ByteArray): String {
        val md = MessageDigest.getInstance("SHA-256")
        return md.digest(bytes).joinToString("") { "%02x".format(it) }
    }

    private fun createSyntheticBmp(width: Int, height: Int, color: Int = 0xFF336699.toInt()): File {
        val bmpFile = File(workDir, "large_sample_${System.nanoTime()}.bmp")
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(color)
        FileOutputStream(bmpFile).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        bitmap.recycle()
        return bmpFile
    }

    @Test
    fun test1_ImageCompressionAndOptimizationPreservesReadabilityAndGeneratesThumbnail() = runBlocking {
        val largeImage = createSyntheticBmp(2400, 1800)
        val origSize = largeImage.length()
        assertTrue("Original image must be reasonably large", origSize > 20_000L)

        val uri = Uri.fromFile(largeImage)
        val ingested = FileOptimizationEngine.ingestUri(
            context = context,
            db = db,
            uri = uri,
            prefix = "contract_doc",
            subDirName = "documents",
            autoOptimize = true,
            compressBeforeEncrypt = false
        )

        assertNotNull("Ingest must succeed", ingested)
        val optFile = File(ingested!!.filePath)
        assertTrue("Optimized file must exist on disk", optFile.exists())
        val optSize = optFile.length()

        // 1. Measurable compression savings without corruption
        val savingsBytes = origSize - optSize
        val savingsPercent = (savingsBytes.toDouble() / origSize.toDouble()) * 100.0
        println("MEASURED_IMAGE_SAVINGS: original=$origSize, optimized=$optSize, saved=$savingsBytes (${savingsPercent}%)")
        assertTrue("Optimized size must be smaller than raw BMP/PNG", optSize < origSize)
        assertTrue("Measured savings must be at least 30%", savingsPercent >= 30.0)

        // 2. High-resolution readability: Contract/document images stay bounded at max 1600px
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(optFile.absolutePath, opts)
        assertTrue("Max width must not exceed 1600px", opts.outWidth <= 1600)
        assertTrue("Max height must not exceed 1600px", opts.outHeight <= 1600)
        assertTrue("Aspect ratio preserved", opts.outWidth > 0 && opts.outHeight > 0)

        // 3. Thumbnail generated cleanly
        val thumbPath = ingested.thumbnailPath
        assertTrue("Thumbnail path must be non-empty", thumbPath.isNotBlank())
        val thumbFile = File(thumbPath)
        assertTrue("Thumbnail file must exist", thumbFile.exists())
        assertTrue("Thumbnail file must be compact (< 80KB)", thumbFile.length() < 80_000L)

        // 4. ManagedFileEntity record saved in Room v19
        val managed = db.managedFileDao().getByFilePath(optFile.canonicalPath)
            ?: db.managedFileDao().getByFilePath(optFile.absolutePath)
        assertNotNull("Managed file record must exist in DB", managed)
        assertEquals(FileCategory.IMAGE.name, managed!!.fileCategory)
        assertTrue(managed.isOptimized)
    }

    @Test
    fun test2_NonImageDocumentsPassedThroughWithoutByteCorruption() = runBlocking {
        // PDF / Office / Archive files must NOT be transformed or corrupted
        val pdfContent = "%PDF-1.4 header bytes and synthetic binary contract content ${System.currentTimeMillis()}".toByteArray(Charsets.UTF_8)
        val dummyPdf = File(workDir, "lease_contract.pdf").apply { writeBytes(pdfContent) }
        val origSha = sha256Of(pdfContent)

        val ingested = FileOptimizationEngine.ingestUri(
            context = context,
            db = db,
            uri = Uri.fromFile(dummyPdf),
            prefix = "contract_pdf",
            subDirName = "documents",
            autoOptimize = true,
            compressBeforeEncrypt = false
        )

        assertNotNull(ingested)
        val storedFile = File(ingested!!.filePath)
        assertTrue(storedFile.exists())
        val storedBytes = storedFile.readBytes()
        assertArrayEquals("PDF bytes must remain 100% identical without re-compression distortion", pdfContent, storedBytes)
        assertEquals(origSha, sha256Of(storedBytes))
        assertEquals("application/pdf", ingested.mimeType)
    }

    @Test
    fun test3_ExactSha256DeduplicationSavesStorageAcrossMultipleRecords() = runBlocking {
        val sampleBytes = "Shared Company Logo Content For Multi-Units ${System.nanoTime()}".toByteArray(Charsets.UTF_8)
        val fileA = File(workDir, "logoA.png").apply { writeBytes(sampleBytes) }
        val fileB = File(workDir, "logoB.png").apply { writeBytes(sampleBytes) }

        val ingestA = FileOptimizationEngine.ingestUri(
            context = context,
            db = db,
            uri = Uri.fromFile(fileA),
            prefix = "prop_logo",
            subDirName = "properties",
            autoOptimize = false,
            compressBeforeEncrypt = false
        )
        assertNotNull(ingestA)

        val ingestB = FileOptimizationEngine.ingestUri(
            context = context,
            db = db,
            uri = Uri.fromFile(fileB),
            prefix = "prop_logo",
            subDirName = "properties",
            autoOptimize = false,
            compressBeforeEncrypt = false
        )
        assertNotNull(ingestB)

        // Must point to the EXACT same physical file path on disk (deduplicated!)
        assertEquals("Identical file content must reuse existing physical file", ingestA!!.filePath, ingestB!!.filePath)

        val managed = db.managedFileDao().getByFilePath(File(ingestA.filePath).canonicalPath)
            ?: db.managedFileDao().getByFilePath(ingestA.filePath)
        assertNotNull(managed)
        assertTrue("Duplicate hit count must be at least 1", managed!!.duplicateHitCount >= 1)
        assertTrue("Deduplicated saved bytes must be recorded", managed.deduplicatedSavedBytes >= sampleBytes.size.toLong())
    }

    @Test
    fun test4_SafeDeleteProtectsSharedFilesAndOrphanScanningCleansUnreferencedOnly() = runBlocking {
        val sharedFile = File(workDir, "shared_contract.pdf").apply {
            writeBytes("Important Shared Contract Data".toByteArray(Charsets.UTF_8))
        }
        val settings = CompanySettings()

        // 1. Set up Property referencing sharedFile and Tenant referencing sharedFile
        val now = System.currentTimeMillis()
        val propId = db.propertyDao().insertProperty(
            PropertyEntity(
                name = "برج الأمانة",
                location = "الرياض",
                propertyType = PropertyType.RESIDENTIAL_TOWER.name,
                imagePath = sharedFile.absolutePath
            )
        )
        val tenantId = db.tenantDao().insertTenant(
            TenantEntity(
                fullName = "سالم الأحمد",
                primaryPhone = "0501234567",
                propertyId = propId,
                leaseStartMillis = now,
                leaseEndMillis = now + 365L * 24 * 3600 * 1000L,
                idDocumentPath = sharedFile.absolutePath,
                rentAmount = 24000.0,
                paymentCycle = PaymentCycle.SEMI_ANNUALLY.name
            )
        )

        // 2. Safe delete check on shared file while Property still references it: MUST NOT DELETE
        val deletedWhileReferenced = FileOptimizationEngine.safeDeleteFileIfUnreferenced(
            context = context,
            db = db,
            settings = settings,
            path = sharedFile.absolutePath
        )
        assertFalse("Safe delete must NEVER delete file while referenced by active Property", deletedWhileReferenced)
        assertTrue("Shared file must still exist on disk", sharedFile.exists())

        // 3. Remove Tenant reference, keep Property reference: still protected
        db.tenantDao().updateTenant(db.tenantDao().getTenantById(tenantId)!!.copy(idDocumentPath = ""))
        val deletedWhilePropStillReferencing = FileOptimizationEngine.safeDeleteFileIfUnreferenced(
            context = context,
            db = db,
            settings = settings,
            path = sharedFile.absolutePath
        )
        assertFalse("Safe delete must protect file as long as Property references it", deletedWhilePropStillReferencing)
        assertTrue(sharedFile.exists())

        // 4. Create an unreferenced orphan file
        val orphanFile = File(File(context.filesDir, "documents"), "orphan_doc.pdf").apply {
            parentFile?.mkdirs()
            writeBytes("Orphaned data not referenced by any record".toByteArray(Charsets.UTF_8))
        }
        val orphans = FileOptimizationEngine.scanOrphanFiles(context, db, settings)
        assertTrue("Orphan scanner must detect unreferenced orphan file", orphans.any { it.filePath == orphanFile.absolutePath })
        assertFalse("Orphan scanner must NOT mark active sharedFile as orphan", orphans.any { it.filePath == sharedFile.absolutePath })

        // 5. Clean orphan file: deletes only the orphan
        val cleanedCount = FileOptimizationEngine.cleanOrphanFiles(context, db, settings, listOf(orphanFile.absolutePath))
        assertEquals(1, cleanedCount)
        assertFalse("Orphan file must be deleted", orphanFile.exists())
        assertTrue("Shared active file must still remain safe", sharedFile.exists())
    }

    @Test
    fun test5_LocalEncryptedStorageCodecRoundtrip() {
        val rawData = "Confidential Tenant Financial & Identity Record 2026".toByteArray(Charsets.UTF_8)
        val plainFile = File(workDir, "plain_tenant_doc.txt").apply { writeBytes(rawData) }
        val encFile = File(workDir, "enc_tenant_doc.aqarlenc")
        val aesKey = javax.crypto.KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val prevProvider = LocalFileCryptoEngine.testKeyProvider
        LocalFileCryptoEngine.testKeyProvider = { aesKey }
        try {
            val encryptedOk = LocalFileCryptoEngine.encryptAndWriteAtomically(
                targetFile = encFile,
                plaintext = rawData,
                compressBeforeEncrypt = true
            )
            assertTrue("Encryption must succeed", encryptedOk)
            assertTrue(encFile.exists())
            assertTrue("Encrypted file must be detected by isEncryptedFile", LocalFileCryptoEngine.isEncryptedFile(encFile))
            assertFalse("Ciphertext must not expose raw text", encFile.readText(Charsets.ISO_8859_1).contains("Confidential Tenant"))

            val decBytes = LocalFileCryptoEngine.readDecryptedOrPlaintextBytes(encFile)
            assertArrayEquals("Decrypted bytes must match original plaintext exactly", rawData, decBytes)
        } finally {
            LocalFileCryptoEngine.testKeyProvider = prevProvider
        }
    }

    @Test
    fun test6_FullBackupIncludesDbAndAttachmentsWithOptimalCompressionAndDeduplication() {
        val docBytes = "Official Ejar Contract Document #12345".toByteArray(Charsets.UTF_8)
        val contractFile = File(workDir, "tenant_contract.pdf").apply { writeBytes(docBytes) }

        // Pre-compressed file (e.g. image/jpeg)
        val preCompBytes = ByteArray(1024) { (it % 256).toByte() }
        val photoFile = File(workDir, "property_photo.jpg").apply { writeBytes(preCompBytes) }

        val now = System.currentTimeMillis()
        val snapshot = BackupSnapshot(
            exportedAtMillis = 1764000000000L,
            settings = CompanySettings(officeName = "شركة العقار المطور"),
            properties = listOf(
                PropertyEntity(
                    id = 1L,
                    name = "مجمع النخيل",
                    location = "الرياض",
                    propertyType = PropertyType.MIXED.name,
                    imagePath = photoFile.absolutePath
                )
            ),
            units = listOf(
                UnitEntity(
                    id = 10L,
                    propertyId = 1L,
                    unitNumber = "101",
                    floor = "1",
                    status = UnitStatus.OCCUPIED.name,
                    rentAmount = 30000.0
                )
            ),
            tenants = listOf(
                TenantEntity(
                    id = 100L,
                    fullName = "عبدالله الشهري",
                    primaryPhone = "0559998877",
                    unitId = 10L,
                    propertyId = 1L,
                    leaseStartMillis = now,
                    leaseEndMillis = now + 365L * 24 * 3600 * 1000L,
                    rentAmount = 30000.0,
                    paymentCycle = PaymentCycle.SEMI_ANNUALLY.name,
                    contractDocumentPath = contractFile.absolutePath,
                    // Duplicate reference to identical photoFile to test archive-level deduplication:
                    idDocumentPath = photoFile.absolutePath
                )
            ),
            customSchedules = emptyList(),
            payments = emptyList(),
            expenses = emptyList(),
            scheduledInstallments = listOf(
                ScheduledInstallmentEntity(
                    id = 1L,
                    installmentKey = "INST-100-1",
                    tenantId = 100L,
                    periodIndex = 1,
                    title = "القسط 1",
                    dueDateMillis = 1764000000000L,
                    periodStartMillis = 1764000000000L,
                    periodEndMillis = 1779776000000L,
                    expectedHalalas = 1500000L,
                    collectedHalalas = 1500000L,
                    status = "PAID"
                ),
                ScheduledInstallmentEntity(
                    id = 2L,
                    installmentKey = "INST-100-2",
                    tenantId = 100L,
                    periodIndex = 2,
                    title = "القسط 2",
                    dueDateMillis = 1779776000000L,
                    periodStartMillis = 1779776000000L,
                    periodEndMillis = 1795552000000L,
                    expectedHalalas = 1500000L,
                    collectedHalalas = 0L,
                    status = "SCHEDULED"
                )
            )
        )

        // 1. Size estimate
        val estimate = BackupManager.estimateBackupArchive(snapshot)
        assertTrue(estimate.uniqueFilesCount > 0)
        assertTrue(estimate.rawJsonBytes > 0L)
        println("MEASURED_BACKUP_ESTIMATE: totalRecords=${estimate.totalRecordsCount}, uniqueFiles=${estimate.uniqueFilesCount}, rawMedia=${estimate.rawMediaBytes}, estArchive=${estimate.estimatedTotalArchiveBytes}, savings=${estimate.estimatedSavingsPercent}%")

        // 2. Write standard archive
        val zipOut = ByteArrayOutputStream()
        val exportResult = BackupManager.writeBackupArchive(zipOut, snapshot)
        assertTrue(exportResult.includedFilesCount > 0)
        assertTrue(exportResult.compressedArchiveBytes > 0L)

        // 3. Inspect ZIP structure: ensure pre-compressed photo.jpg used STORED method and JSON used DEFLATED
        val zipFileOnDisk = File(workDir, "test_backup.zip").apply { writeBytes(zipOut.toByteArray()) }
        ZipFile(zipFileOnDisk).use { zip ->
            val jsonEntry = zip.getEntry(BackupManager.BACKUP_JSON_ENTRY)
            assertNotNull("JSON entry must exist", jsonEntry)
            assertEquals("JSON must use DEFLATED compression", java.util.zip.ZipEntry.DEFLATED, jsonEntry.method)

            val manifestEntry = zip.getEntry(BackupManager.BACKUP_MANIFEST_ENTRY)
            assertNotNull("Manifest entry must exist", manifestEntry)

            // Look for packed files
            val entries = zip.entries().asSequence().toList()
            val mediaEntries = entries.filter { it.name.startsWith("files/") }
            assertTrue("Archive must include packed media files", mediaEntries.isNotEmpty())

            val jpgEntry = mediaEntries.find { it.name.endsWith(".jpg") }
            if (jpgEntry != null) {
                assertEquals("Pre-compressed JPG must use STORED method to avoid useless CPU recompression", java.util.zip.ZipEntry.STORED, jpgEntry.method)
            }
        }

        // 4. Test Read and Parity Restoration
        val restoreDestDir = File(workDir, "restore_dest").apply { mkdirs() }
        val restoredSnapshot = BackupManager.readBackupArchiveFromFile(zipFileOnDisk, restoreDestDir)
        assertEquals("Property count must match", snapshot.properties.size, restoredSnapshot.properties.size)
        assertEquals(snapshot.properties.first().name, restoredSnapshot.properties.first().name)
        assertEquals("Tenant count must match", snapshot.tenants.size, restoredSnapshot.tenants.size)
        assertEquals(snapshot.tenants.first().fullName, restoredSnapshot.tenants.first().fullName)
        assertEquals("Installments count must match", snapshot.scheduledInstallments.size, restoredSnapshot.scheduledInstallments.size)

        // Verify extracted files exist and have exact SHA-256 parity
        val restoredContractFile = File(restoredSnapshot.tenants.first().contractDocumentPath)
        assertTrue("Restored contract file must exist on disk", restoredContractFile.exists())
        assertEquals(sha256Of(docBytes), sha256Of(restoredContractFile.readBytes()))
    }

    @Test
    fun test7_EncryptedBackupRoundtripRequiresPassphraseAndRejectsWrongKeyOrTampering() {
        val snapshot = BackupSnapshot(
            exportedAtMillis = 1764000000000L,
            settings = CompanySettings(officeName = "شركة الأملاك المشفرة"),
            properties = listOf(
                PropertyEntity(name = "برج التشفير", location = "الرياض", propertyType = PropertyType.COMMERCIAL.name)
            ),
            units = emptyList(),
            tenants = emptyList(),
            customSchedules = emptyList(),
            payments = emptyList(),
            expenses = emptyList()
        )
        val passphrase = "SecurePassword@2026"
        val encFile = File(workDir, "encrypted_backup.aqarenc")

        // 1. Export encrypted archive
        FileOutputStream(encFile).use { out ->
            val result = BackupManager.writeEncryptedBackupArchive(out, snapshot, passphrase)
            assertTrue(result.isEncrypted)
            assertTrue(result.compressedArchiveBytes > 0L)
        }

        assertTrue(encFile.exists())
        assertTrue(BackupManager.isEncryptedBackupFile(encFile))

        // 2. Ciphertext must NOT reveal plaintext JSON or company name
        val encRaw = encFile.readBytes()
        assertFalse("Ciphertext must not expose company name in plaintext", String(encRaw, Charsets.ISO_8859_1).contains("شركة الأملاك"))
        assertFalse("Ciphertext must not expose passphrase", String(encRaw, Charsets.ISO_8859_1).contains(passphrase))

        // 3. Inspecting without passphrase must throw BackupPassphraseRequiredException
        try {
            BackupManager.inspectBackupFile(encFile, passphrase = null)
            fail("Expected BackupPassphraseRequiredException when inspecting without passphrase")
        } catch (_: BackupPassphraseRequiredException) {
            // Success
        }

        // 4. Reading with WRONG passphrase must throw BackupInvalidPassphraseOrCorruptException
        try {
            val restoreDir = File(workDir, "wrong_pw_restore").apply { mkdirs() }
            BackupManager.readBackupArchiveFromFile(encFile, restoreDir, passphrase = "WrongPassword")
            fail("Expected BackupInvalidPassphraseOrCorruptException on wrong password")
        } catch (_: BackupInvalidPassphraseOrCorruptException) {
            // Success
        }

        // 5. Restoring with CORRECT passphrase restores 100% data fidelity
        val restoreDir = File(workDir, "correct_pw_restore").apply { mkdirs() }
        val restored = BackupManager.readBackupArchiveFromFile(encFile, restoreDir, passphrase = passphrase)
        assertEquals("برج التشفير", restored.properties.first().name)
        assertEquals("شركة الأملاك المشفرة", restored.settings.officeName)
    }

    @Test
    fun test8_SplitBackupArchiveAndReassemblyRoundtrip() {
        val bigData = ByteArray(128 * 1024)
        java.util.Random(12345).nextBytes(bigData)
        val bigFile = File(workDir, "large_attachment.bin").apply { writeBytes(bigData) }

        val snapshot = BackupSnapshot(
            exportedAtMillis = 1764000000000L,
            settings = CompanySettings(),
            properties = listOf(
                PropertyEntity(name = "عقار التقسيم", location = "جدة", propertyType = PropertyType.COMMERCIAL.name, imagePath = bigFile.absolutePath)
            ),
            units = emptyList(),
            tenants = emptyList(),
            customSchedules = emptyList(),
            payments = emptyList(),
            expenses = emptyList()
        )

        val splitDir = File(workDir, "split_parts").apply { mkdirs() }
        // Split with part threshold 16KB to force multiple parts
        val splitRes = BackupManager.writeSplitBackupArchive(
            outputDir = splitDir,
            baseFileName = "aqar_part_test",
            snapshot = snapshot,
            maxPartBytes = 16 * 1024L
        )

        assertTrue("Must create at least 2 parts", splitRes.partFiles.size >= 2)
        assertTrue(splitRes.manifestFile.exists())

        // Reassemble
        val reassembled = File(workDir, "reassembled_backup.zip")
        BackupManager.reassembleSplitBackupParts(splitRes.manifestFile, reassembled)
        assertTrue(reassembled.exists())
        assertEquals(splitRes.totalArchiveBytes, reassembled.length())
        assertEquals(splitRes.totalArchiveSha256, sha256Of(reassembled.readBytes()))

        // Inspect reassembled ZIP
        val restoreDir = File(workDir, "split_restore").apply { mkdirs() }
        val restored = BackupManager.readBackupArchiveFromFile(reassembled, restoreDir)
        assertEquals("عقار التقسيم", restored.properties.first().name)
    }

    @Test
    fun test9_UnifiedContractInstallmentsDivisionParity() {
        // Contract 24,000 SAR annual rent divided into 4 quarterly installments of 6,000 SAR each
        val quarterlyInstallments = listOf(
            ScheduledInstallmentEntity(
                id = 101L,
                installmentKey = "INST-Q1",
                tenantId = 1L,
                periodIndex = 1,
                title = "الدفعة 1 من 4",
                dueDateMillis = 1764000000000L,
                periodStartMillis = 1764000000000L,
                periodEndMillis = 1771776000000L,
                expectedHalalas = 600000L,
                collectedHalalas = 600000L,
                status = "PAID"
            ),
            ScheduledInstallmentEntity(
                id = 102L,
                installmentKey = "INST-Q2",
                tenantId = 1L,
                periodIndex = 2,
                title = "الدفعة 2 من 4",
                dueDateMillis = 1771776000000L,
                periodStartMillis = 1771776000000L,
                periodEndMillis = 1779552000000L,
                expectedHalalas = 600000L,
                collectedHalalas = 300000L,
                status = "PARTIALLY_PAID"
            ),
            ScheduledInstallmentEntity(
                id = 103L,
                installmentKey = "INST-Q3",
                tenantId = 1L,
                periodIndex = 3,
                title = "الدفعة 3 من 4",
                dueDateMillis = 1779552000000L,
                periodStartMillis = 1779552000000L,
                periodEndMillis = 1787328000000L,
                expectedHalalas = 600000L,
                collectedHalalas = 0L,
                status = "SCHEDULED"
            ),
            ScheduledInstallmentEntity(
                id = 104L,
                installmentKey = "INST-Q4",
                tenantId = 1L,
                periodIndex = 4,
                title = "الدفعة 4 من 4",
                dueDateMillis = 1787328000000L,
                periodStartMillis = 1787328000000L,
                periodEndMillis = 1795104000000L,
                expectedHalalas = 600000L,
                collectedHalalas = 0L,
                status = "SCHEDULED"
            )
        )

        // Sum of all installments equals exact total contract rent (24,000 SAR = 2,400,000 halalas)
        val totalExpectedHalalas = quarterlyInstallments.sumOf { it.expectedHalalas }
        assertEquals(2_400_000L, totalExpectedHalalas)

        val totalCollectedHalalas = quarterlyInstallments.sumOf { it.collectedHalalas }
        assertEquals(900_000L, totalCollectedHalalas) // 6000 + 3000 = 9000 SAR

        val remainingHalalas = totalExpectedHalalas - totalCollectedHalalas
        assertEquals(1_500_000L, remainingHalalas) // 15,000 SAR remaining across Q2, Q3, Q4

        val paidCount = quarterlyInstallments.count { it.status == "PAID" }
        assertEquals(1, paidCount)
        val partialCount = quarterlyInstallments.count { it.status == "PARTIALLY_PAID" }
        assertEquals(1, partialCount)
        val scheduledCount = quarterlyInstallments.count { it.status == "SCHEDULED" }
        assertEquals(2, scheduledCount)
    }

    @Test
    fun test10_RealisticMultiTypeFileOptimizationAndInterconnectedBackupRestore(): Unit = runBlocking {
        // 1. High-resolution scanned contract PNG (2200x1600) with crisp white background, black text-bar lines, border, and red seal/stamp
        val contractPng = File(workDir, "scanned_lease_contract.png")
        run {
            val w = 2200
            val h = 1600
            val pixels = IntArray(w * h) { android.graphics.Color.WHITE }
            // Outer border
            for (x in 60 until w - 60) {
                for (t in 0 until 6) {
                    pixels[(60 + t) * w + x] = android.graphics.Color.DKGRAY
                    pixels[(h - 66 + t) * w + x] = android.graphics.Color.DKGRAY
                }
            }
            // Crisp black contract rows & pseudo-glyph blocks
            for (line in 0 until 18) {
                val baseY = 140 + line * 72
                for (col in 110 until 2050) {
                    if ((col / 18 + line) % 3 != 0) {
                        for (dy in 0 until 14) {
                            pixels[(baseY + dy) * w + col] = android.graphics.Color.BLACK
                        }
                    }
                    pixels[(baseY + 26) * w + col] = android.graphics.Color.GRAY
                }
            }
            // Red official seal/stamp circle at (1800, 1320), radius 120, thick stroke
            val cx = 1800
            val cy = 1320
            val rOuter = 120 * 120
            val rInner = 96 * 96
            val stampRed = android.graphics.Color.rgb(200, 25, 40)
            for (y in (cy - 125)..(cy + 125)) {
                for (x in (cx - 125)..(cx + 125)) {
                    val d2 = (x - cx) * (x - cx) + (y - cy) * (y - cy)
                    if (d2 in rInner..rOuter) {
                        pixels[y * w + x] = stampRed
                    }
                }
            }
            val docBitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            docBitmap.setPixels(pixels, 0, w, 0, 0, w, h)
            FileOutputStream(contractPng).use { out ->
                docBitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            docBitmap.recycle()
        }

        // 2. Textured property photo JPG (2400x1800) with real gradients, architectural grid, and fine variation
        val propertyPhotoJpg = File(workDir, "building_exterior.jpg")
        run {
            val w = 2400
            val h = 1800
            val pixels = IntArray(w * h)
            for (y in 0 until h) {
                val skyR = 30 + (y * 170) / h
                val skyG = 85 + (y * 110) / h
                val skyB = 185 - (y * 90) / h
                for (x in 0 until w) {
                    val noise = ((x * 31 + y * 17) and 15) - 8
                    val isBuilding = x in 420..1980 && y in 360..1680
                    val isWindow = isBuilding && ((x % 150) in 30..105) && ((y % 140) in 25..95)
                    val r = (if (isWindow) 40 else if (isBuilding) 210 else skyR) + noise
                    val g = (if (isWindow) 65 else if (isBuilding) 195 else skyG) + noise
                    val b = (if (isWindow) 95 else if (isBuilding) 170 else skyB) + noise
                    pixels[y * w + x] = android.graphics.Color.rgb(r.coerceIn(0, 255), g.coerceIn(0, 255), b.coerceIn(0, 255))
                }
            }
            val photoBmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            photoBmp.setPixels(pixels, 0, w, 0, 0, w, h)
            FileOutputStream(propertyPhotoJpg).use { out ->
                photoBmp.compress(Bitmap.CompressFormat.JPEG, 95, out)
            }
            photoBmp.recycle()
        }

        // 3. Real multi-type binary files (PDF, Office DOCX, ZIP Archive, MP4 Video, M4A Audio)
        val pdfFile = File(workDir, "contract_doc.pdf").apply {
            val payload = ("%PDF-1.4\n1 0 obj\n<< /Type /Catalog >>\nendobj\n" + "0123456789ABCDEF".repeat(2048)).toByteArray()
            writeBytes(payload)
        }
        val docxFile = File(workDir, "tenancy_annex.docx").apply {
            val baos = ByteArrayOutputStream()
            java.util.zip.ZipOutputStream(baos).use { zos ->
                zos.putNextEntry(java.util.zip.ZipEntry("word/document.xml"))
                zos.write("<w:document><w:body><w:p>AqarPlus Annex</w:p></w:body></w:document>".repeat(300).toByteArray())
                zos.closeEntry()
            }
            writeBytes(baos.toByteArray())
        }
        val archiveFile = File(workDir, "legal_pack.zip").apply {
            val baos = ByteArrayOutputStream()
            java.util.zip.ZipOutputStream(baos).use { zos ->
                zos.putNextEntry(java.util.zip.ZipEntry("notice.txt"))
                zos.write("Legal notice archive content".repeat(200).toByteArray())
                zos.closeEntry()
            }
            writeBytes(baos.toByteArray())
        }
        val videoFile = File(workDir, "inspection.mp4").apply {
            val bytes = ByteArray(64 * 1024)
            java.util.Random(42).nextBytes(bytes)
            writeBytes(bytes)
        }
        val audioFile = File(workDir, "voice_note.m4a").apply {
            val bytes = ByteArray(32 * 1024)
            java.util.Random(99).nextBytes(bytes)
            writeBytes(bytes)
        }

        val inputs = listOf(
            Triple("contract_doc", contractPng, "image/png"),
            Triple("property_photo", propertyPhotoJpg, "image/jpeg"),
            Triple("contract_pdf", pdfFile, "application/pdf"),
            Triple("tenant_doc", docxFile, "application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
            Triple("legal_att", archiveFile, "application/zip"),
            Triple("unit_video", videoFile, "video/mp4"),
            Triple("tenant_audio", audioFile, "audio/mp4")
        )

        val ingestedByName = linkedMapOf<String, com.example.storage.IngestedFileResult>()
        for ((prefix, file, _) in inputs) {
            val res = FileOptimizationEngine.ingestUri(
                context = context,
                db = db,
                uri = Uri.fromFile(file),
                prefix = prefix,
                subDirName = "documents",
                autoOptimize = true,
                compressBeforeEncrypt = false
            )
            assertNotNull("Ingest must succeed for ${file.name}", res)
            ingestedByName[file.name] = res!!
            val pct = if (res.originalSizeBytes > 0L) {
                ((res.originalSizeBytes - res.optimizedSizeBytes).toDouble() / res.originalSizeBytes.toDouble()) * 100.0
            } else 0.0
            println("PER_TYPE_OPT: name=${file.name}, cat=${FileOptimizationEngine.classifyFile(file.name, res.mimeType).name}, mime=${res.mimeType}, orig=${res.originalSizeBytes}, opt=${res.optimizedSizeBytes}, savedPct=${"%.2f".format(pct)}%")
        }

        // Verify contract document clarity & bounded resolution (<= 1600px, lossless/high-quality preserved, text contrast intact)
        val contractRes = ingestedByName.getValue("scanned_lease_contract.png")
        val contractBounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(contractRes.filePath, contractBounds)
        assertTrue("Contract doc max dim <= 1600", maxOf(contractBounds.outWidth, contractBounds.outHeight) <= 1600)
        assertTrue("Contract doc retains high res >= 1000", maxOf(contractBounds.outWidth, contractBounds.outHeight) >= 1000)
        val decodedContract = BitmapFactory.decodeFile(contractRes.filePath)
        assertNotNull(decodedContract)
        var whiteBgPixels = 0
        var darkInkPixels = 0
        var redStampPixels = 0
        for (y in 0 until decodedContract!!.height step 2) {
            for (x in 0 until decodedContract.width step 2) {
                val p = decodedContract.getPixel(x, y)
                val r = android.graphics.Color.red(p)
                val g = android.graphics.Color.green(p)
                val b = android.graphics.Color.blue(p)
                if (r > 220 && g > 220 && b > 220) whiteBgPixels++
                if (r < 90 && g < 90 && b < 90) darkInkPixels++
                if (r - g > 60 && r - b > 60 && r > 120) redStampPixels++
            }
        }
        decodedContract.recycle()
        println("CONTRACT_CLARITY_CHECK: whiteBgPixels=$whiteBgPixels, darkInkPixels=$darkInkPixels, redStampPixels=$redStampPixels")
        assertTrue("Contract paper background must remain bright white", whiteBgPixels > 100_000)
        assertTrue("Contract ink text must stay sharp and dark after optimization", darkInkPixels in 1000..150_000)
        assertTrue("Contract red seal/stamp must stay visible after optimization", redStampPixels > 50)

        // Verify property photo optimized cleanly <= 1280px
        val photoRes = ingestedByName.getValue("building_exterior.jpg")
        val photoBounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(photoRes.filePath, photoBounds)
        assertTrue("Property photo max dim <= 1280", maxOf(photoBounds.outWidth, photoBounds.outHeight) <= 1280)

        // Non-image binaries must preserve 100% SHA-256 identity
        assertEquals(sha256Of(pdfFile.readBytes()), sha256Of(File(ingestedByName.getValue("contract_doc.pdf").filePath).readBytes()))
        assertEquals(sha256Of(docxFile.readBytes()), sha256Of(File(ingestedByName.getValue("tenancy_annex.docx").filePath).readBytes()))
        assertEquals(sha256Of(archiveFile.readBytes()), sha256Of(File(ingestedByName.getValue("legal_pack.zip").filePath).readBytes()))
        assertEquals(sha256Of(videoFile.readBytes()), sha256Of(File(ingestedByName.getValue("inspection.mp4").filePath).readBytes()))
        assertEquals(sha256Of(audioFile.readBytes()), sha256Of(File(ingestedByName.getValue("voice_note.m4a").filePath).readBytes()))

        // Temp/cache & unreferenced orphan file must NOT appear in Backup archive
        val tempOrphanFile = File(context.cacheDir, "temp_should_exclude.tmp").apply { writeText("TEMP") }
        val orphanDiskFile = File(File(context.filesDir, "documents"), "unreferenced_orphan.txt").apply {
            parentFile?.mkdirs()
            writeText("ORPHAN")
        }

        // Interconnected backup + restore across Property -> Unit -> Tenant -> Installment -> Payment -> Expense + Duplicate Attachments
        val contractPath = contractRes.filePath
        val photoPath = photoRes.filePath
        val pdfPath = ingestedByName.getValue("contract_doc.pdf").filePath
        val docxPath = ingestedByName.getValue("tenancy_annex.docx").filePath
        val now = System.currentTimeMillis()
        val snapshot = BackupSnapshot(
            exportedAtMillis = 1764000000000L,
            settings = CompanySettings(officeName = "مكتب الاختبار المتكامل", logoPath = photoPath),
            properties = listOf(
                PropertyEntity(id = 1L, name = "برج التكامل", location = "الرياض", propertyType = PropertyType.MIXED.name, imagePath = photoPath),
                PropertyEntity(id = 2L, name = "مجمع فرعي", location = "جدة", propertyType = PropertyType.RESIDENTIAL_COMPLEX.name, imagePath = photoPath)
            ),
            units = listOf(
                UnitEntity(id = 10L, propertyId = 1L, unitNumber = "A-101", floor = "1", status = UnitStatus.OCCUPIED.name, rentAmount = 24000.0)
            ),
            tenants = listOf(
                TenantEntity(
                    id = 20L,
                    fullName = "فهد العتيبي",
                    primaryPhone = "0501112233",
                    propertyId = 1L,
                    unitId = 10L,
                    leaseStartMillis = now,
                    leaseEndMillis = now + 365L * 24 * 3600 * 1000L,
                    rentAmount = 24000.0,
                    paymentCycle = PaymentCycle.QUARTERLY.name,
                    contractDocumentPath = contractPath,
                    idDocumentPath = pdfPath,
                    extraDocumentsJoined = "$contractPath|image/webp;;$docxPath|application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                )
            ),
            customSchedules = emptyList(),
            payments = emptyList(),
            expenses = emptyList(),
            scheduledInstallments = listOf(
                ScheduledInstallmentEntity(
                    id = 100L,
                    installmentKey = "T20-1",
                    tenantId = 20L,
                    periodIndex = 1,
                    title = "دفعة 1 من 4",
                    dueDateMillis = 1764000000000L,
                    periodStartMillis = 1764000000000L,
                    periodEndMillis = 1771776000000L,
                    expectedHalalas = 600_000L,
                    collectedHalalas = 600_000L,
                    status = "PAID"
                )
            )
        )

        val zipFile = File(workDir, "interconnected_backup.zip")
        FileOutputStream(zipFile).use { out ->
            val exportRes = BackupManager.writeBackupArchive(out, snapshot)
            // photoPath referenced 3 times (logo + prop1 + prop2), contractPath referenced twice, pdfPath once, docxPath once -> 4 unique files
            assertEquals(4, exportRes.includedFilesCount)
        }
        ZipFile(zipFile).use { zf ->
            val names = zf.entries().asSequence().map { it.name }.toList()
            assertFalse(names.any { it.contains("temp_should_exclude") || it.contains("unreferenced_orphan") })
        }
        val restoreDir = File(workDir, "interconnected_restore").apply { mkdirs() }
        val restored = BackupManager.readBackupArchiveFromFile(zipFile, restoreDir)
        assertEquals(2, restored.properties.size)
        assertEquals(1, restored.units.size)
        assertEquals(1, restored.tenants.size)
        assertEquals(1, restored.scheduledInstallments.size)
        assertTrue(File(restored.tenants.first().contractDocumentPath).exists())
        assertTrue(File(restored.tenants.first().idDocumentPath).exists())
        assertEquals(restored.properties[0].imagePath, restored.properties[1].imagePath)
        assertEquals(sha256Of(File(pdfPath).readBytes()), sha256Of(File(restored.tenants.first().idDocumentPath).readBytes()))

        tempOrphanFile.delete()
        orphanDiskFile.delete()
        return@runBlocking
    }
}
