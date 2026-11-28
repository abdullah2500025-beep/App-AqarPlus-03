package com.example

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.CompanySettings
import com.example.data.local.ManagedFileEntity
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentMethod
import com.example.data.local.PaymentStatus
import com.example.data.local.PropertyEntity
import com.example.data.local.PropertyRepository
import com.example.data.local.SettingsDataStore
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.data.local.UnitStatus
import com.example.domain.receipts.ReceiptDocumentBuilder
import com.example.domain.receipts.ReceiptTemplateType
import com.example.storage.FileOptimizationEngine
import com.example.storage.LocalFileCryptoEngine
import com.example.utils.BackupManager
import com.example.utils.BackupSnapshot
import com.example.utils.ReceiptCanvasRenderer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class BackupAndSettingsConsistencyTest {

    private lateinit var context: Application
    private lateinit var db: AppDatabase
    private lateinit var settingsDataStore: SettingsDataStore
    private lateinit var repository: PropertyRepository
    private lateinit var tempDir: File
    private lateinit var deviceAKey: SecretKey
    private lateinit var deviceBKey: SecretKey

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        settingsDataStore = SettingsDataStore(context)
        repository = PropertyRepository(
            context = context,
            database = db,
            settingsDataStore = settingsDataStore
        )
        tempDir = File(context.filesDir, "backup_consistency_test_${System.nanoTime()}").apply { mkdirs() }
        val kg = KeyGenerator.getInstance("AES").apply { init(256) }
        deviceAKey = kg.generateKey()
        deviceBKey = kg.generateKey()
        LocalFileCryptoEngine.testKeyProvider = { deviceAKey }
    }

    @After
    fun tearDown() {
        LocalFileCryptoEngine.testKeyProvider = null
        LocalFileCryptoEngine.midWriteSwapFailureHook = null
        repository.midRestoreFailureHook = null
        runBlocking {
            settingsDataStore.updateStorageOptimizationPrefs(
                autoOptimizeMediaOnImport = true,
                compressBeforeEncryptLocal = false
            )
        }
        tempDir.deleteRecursively()
        db.close()
    }

    private fun samplePngBytes(color: Int = Color.GREEN): ByteArray {
        val bmp = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(color)
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        bmp.recycle()
        return out.toByteArray()
    }

    @Test
    fun `portable backup decrypts device-sealed files on export and re-seals under new device key on restore`() = runBlocking {
        val logoBytes = samplePngBytes(Color.BLUE)
        val docBytes = "CONTRACT_PDF_PORTABLE_PAYLOAD".toByteArray(Charsets.UTF_8)

        val sealedLogo = File(tempDir, "company_logo.png")
        val sealedDoc = File(tempDir, "lease_contract.pdf")
        LocalFileCryptoEngine.encryptAndWriteAtomically(sealedLogo, logoBytes, compressBeforeEncrypt = true)
        LocalFileCryptoEngine.encryptAndWriteAtomically(sealedDoc, docBytes, compressBeforeEncrypt = true)

        assertTrue(LocalFileCryptoEngine.isEncryptedFile(sealedLogo))
        assertTrue(LocalFileCryptoEngine.isEncryptedFile(sealedDoc))

        val propId = db.propertyDao().insertProperty(
            PropertyEntity(
                name = "برج الأمانة",
                location = "الرياض - العليا",
                imagePath = sealedLogo.absolutePath
            )
        )
        db.tenantDao().insertTenant(
            TenantEntity(
                fullName = "أحمد السالم",
                primaryPhone = "0501112233",
                propertyId = propId,
                leaseStartMillis = 1_750_000_000_000L,
                leaseEndMillis = 1_780_000_000_000L,
                rentAmount = 24000.0,
                contractDocumentPath = sealedDoc.absolutePath
            )
        )

        val exportedSettings = CompanySettings(
            officeName = "شركة الأمانة العقارية",
            logoPath = sealedLogo.absolutePath,
            receiptTemplateStyle = "MODERN_FINANCIAL",
            autoOptimizeMediaOnImport = false,
            compressBeforeEncryptLocal = true
        )
        val snapshot = BackupSnapshot(
            exportedAtMillis = 1_760_000_000_000L,
            settings = exportedSettings,
            properties = db.propertyDao().getAllPropertiesOnce(),
            units = emptyList(),
            tenants = db.tenantDao().getAllTenantsOnce(),
            customSchedules = emptyList(),
            payments = emptyList(),
            expenses = emptyList()
        )

        val plainZipArchive = File(tempDir, "portable_backup.aqar")
        FileOutputStream(plainZipArchive).use { out ->
            val res = BackupManager.writeBackupArchive(out, snapshot)
            assertEquals(0, res.missingFilesCount)
            assertTrue(res.includedFilesCount >= 2)
        }

        // Verify ZIP entries contain portable plaintext bytes (not AQENC1 hardware-bound ciphertext)
        ZipFile(plainZipArchive).use { zip ->
            val fileEntries = zip.entries().asSequence().filter { it.name.startsWith("files/") }.toList()
            assertTrue(fileEntries.isNotEmpty())
            fileEntries.forEach { entry ->
                val payload = zip.getInputStream(entry).readBytes()
                val header = if (payload.size >= 6) String(payload, 0, 6, Charsets.US_ASCII) else ""
                assertFalse("ZIP archive must store portable plaintext, not AQENC1", header.startsWith("AQENC"))
            }
        }

        // Simulate Device B: delete Device A files and switch Keystore key to deviceBKey
        sealedLogo.delete()
        sealedDoc.delete()
        LocalFileCryptoEngine.testKeyProvider = { deviceBKey }

        val restoreRoot = File(tempDir, "device_b_files").apply { mkdirs() }
        val restoredSnapshot = BackupManager.readBackupArchiveFromFile(
            file = plainZipArchive,
            targetFilesDir = restoreRoot
        )
        repository.restoreBackupSnapshot(restoredSnapshot)

        val restoredProp = db.propertyDao().getAllPropertiesOnce().single()
        val restoredTenant = db.tenantDao().getAllTenantsOnce().single()
        val restoredSettings = settingsDataStore.settingsFlow.first()

        assertFalse(restoredSettings.autoOptimizeMediaOnImport)
        assertTrue(restoredSettings.compressBeforeEncryptLocal)
        assertEquals("MODERN_FINANCIAL", restoredSettings.receiptTemplateStyle)

        val restoredLogoFile = File(restoredSettings.logoPath)
        val restoredDocFile = File(restoredTenant.contractDocumentPath)
        assertTrue(restoredLogoFile.exists())
        assertTrue(restoredDocFile.exists())
        assertTrue(restoredProp.imagePath.isNotBlank())

        // Re-sealed locally under Device B's key
        assertTrue(LocalFileCryptoEngine.isEncryptedFile(restoredLogoFile))
        assertTrue(LocalFileCryptoEngine.isEncryptedFile(restoredDocFile))
        assertArrayEquals(logoBytes, LocalFileCryptoEngine.readDecryptedOrPlaintextBytes(restoredLogoFile))
        assertArrayEquals(docBytes, LocalFileCryptoEngine.readDecryptedOrPlaintextBytes(restoredDocFile))

        // Device A's key MUST NOT decrypt Device B's re-sealed files
        LocalFileCryptoEngine.testKeyProvider = { deviceAKey }
        assertNull(LocalFileCryptoEngine.readDecryptedOrPlaintextBytes(restoredDocFile))
    }

    @Test
    fun `encrypted backup with passphrase roundtrips and legacy CLASSIC_EMERALD maps cleanly`() = runBlocking {
        val rawLogo = samplePngBytes(Color.RED)
        val logoFile = File(tempDir, "enc_logo.png").apply {
            LocalFileCryptoEngine.encryptAndWriteAtomically(this, rawLogo, compressBeforeEncrypt = false)
        }
        val snapshot = BackupSnapshot(
            exportedAtMillis = 1_760_000_000_000L,
            settings = CompanySettings(
                officeName = "مكتب النخيل",
                logoPath = logoFile.absolutePath,
                receiptTemplateStyle = "CLASSIC_EMERALD",
                autoOptimizeMediaOnImport = false,
                compressBeforeEncryptLocal = false
            ),
            properties = emptyList(),
            units = emptyList(),
            tenants = emptyList(),
            customSchedules = emptyList(),
            payments = emptyList(),
            expenses = emptyList()
        )

        val encryptedBak = File(tempDir, "backup.aqarenc1")
        FileOutputStream(encryptedBak).use { out ->
            val exportRes = BackupManager.writeEncryptedBackupArchive(out, snapshot, "Pass#2026!")
            assertTrue(exportRes.isEncrypted)
        }

        val restoreDir = File(tempDir, "restored_enc").apply { mkdirs() }
        val restored = BackupManager.readBackupArchiveFromFile(encryptedBak, restoreDir, "Pass#2026!")
        repository.restoreBackupSnapshot(restored)

        val settings = settingsDataStore.settingsFlow.first()
        assertFalse(settings.autoOptimizeMediaOnImport)
        assertFalse(settings.compressBeforeEncryptLocal)
        assertEquals(ReceiptTemplateType.MODERN_FINANCIAL, ReceiptTemplateType.resolve(settings.receiptTemplateStyle))

        val model = FileOptimizationEngine.resolveDisplayImageModel(context, settings.logoPath, preferThumbnail = false)
        assertTrue(model is File)
        assertArrayEquals(rawLogo, (model as File).readBytes())
    }

    @Test
    fun `decodeFromJson rejects malformed JSON and archive reader rejects corrupted checksums`() {
        val emptyObj = runCatching { BackupManager.decodeFromJson("{}") }
        assertTrue(emptyObj.isFailure)

        val badVersion = runCatching {
            BackupManager.decodeFromJson("""{"schemaVersion":0,"properties":[]}""")
        }
        assertTrue(badVersion.isFailure)

        val tamperedZip = File(tempDir, "tampered.aqar")
        ZipOutputStream(FileOutputStream(tamperedZip)).use { zip ->
            val backupJson = BackupManager.encodeToJson(
                BackupSnapshot(
                    exportedAtMillis = 1L,
                    settings = CompanySettings(),
                    properties = emptyList(),
                    units = emptyList(),
                    tenants = emptyList(),
                    customSchedules = emptyList(),
                    payments = emptyList(),
                    expenses = emptyList()
                )
            )
            zip.putNextEntry(ZipEntry("backup.json"))
            zip.write(backupJson.toByteArray(Charsets.UTF_8))
            zip.closeEntry()

            val fileBytes = "TAMPERED_DATA".toByteArray()
            zip.putNextEntry(ZipEntry("files/photo.jpg"))
            zip.write(fileBytes)
            zip.closeEntry()

            val manifestJson = """{"formatVersion":1,"files":[{"token":"archive://files/photo.jpg","zipEntry":"files/photo.jpg","sha256":"0000000000000000000000000000000000000000000000000000000000000000"}]}"""
            zip.putNextEntry(ZipEntry("manifest.json"))
            zip.write(manifestJson.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }

        val targetDir = File(tempDir, "tamper_restore").apply { mkdirs() }
        val result = runCatching { BackupManager.readBackupArchiveFromFile(tamperedZip, targetDir) }
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message?.contains("Checksum mismatch", ignoreCase = true) == true)
    }

    @Test
    fun `restoreBackupSnapshot rolls back on failure and clears stale managed files on success`() = runBlocking {
        val oldPropId = db.propertyDao().insertProperty(PropertyEntity(name = "قديم", location = "جدة"))
        db.managedFileDao().upsertManagedFile(
            ManagedFileEntity(
                filePath = "/tmp/old.jpg",
                originalSha256 = "abc",
                currentSha256 = "abc"
            )
        )
        assertEquals(1, db.managedFileDao().getAllManagedFilesOnce().size)

        val incoming = BackupSnapshot(
            exportedAtMillis = 2L,
            settings = CompanySettings(officeName = "جديد"),
            properties = listOf(PropertyEntity(id = 55L, name = "عقار مستعاد", location = "الدمام")),
            units = emptyList(),
            tenants = emptyList(),
            customSchedules = emptyList(),
            payments = emptyList(),
            expenses = emptyList()
        )

        repository.midRestoreFailureHook = { throw IllegalStateException("Simulated mid-restore crash") }
        val failedRestore = runCatching { repository.restoreBackupSnapshot(incoming) }
        assertTrue(failedRestore.isFailure)

        // Pre-existing property & managed file must remain intact after rollback
        assertEquals(1, db.propertyDao().getAllPropertiesOnce().size)
        assertEquals(oldPropId, db.propertyDao().getAllPropertiesOnce().single().id)
        assertEquals(1, db.managedFileDao().getAllManagedFilesOnce().size)

        repository.midRestoreFailureHook = null
        repository.restoreBackupSnapshot(incoming)

        val propsAfter = db.propertyDao().getAllPropertiesOnce()
        assertEquals(1, propsAfter.size)
        assertEquals("عقار مستعاد", propsAfter.single().name)
        assertTrue(db.managedFileDao().getAllManagedFilesOnce().isEmpty())
    }

    @Test
    fun `encrypted company logo decodes cleanly in ReceiptCanvasRenderer`() {
        val rawLogo = samplePngBytes(Color.CYAN)
        val sealedLogo = File(tempDir, "sealed_receipt_logo.png")
        LocalFileCryptoEngine.encryptAndWriteAtomically(sealedLogo, rawLogo, compressBeforeEncrypt = true)

        val settings = CompanySettings(
            officeName = "شركة الرؤية",
            logoPath = sealedLogo.absolutePath,
            receiptShowLogo = true,
            receiptTemplateStyle = "MODERN_FINANCIAL"
        )
        val payment = PaymentEntity(
            id = 101L,
            tenantId = 1L,
            tenantNameSnapshot = "خالد",
            propertyId = 1L,
            unitId = 1L,
            amount = 2500.0,
            dueDateMillis = 1_760_000_000_000L,
            paidDateMillis = 1_760_000_000_000L,
            status = PaymentStatus.PAID.name,
            paymentMethod = PaymentMethod.BANK_TRANSFER.name,
            receiptNumber = "REC-101"
        )
        val data = ReceiptDocumentBuilder.build(
            payment = payment,
            settings = settings,
            tenant = TenantEntity(
                id = 1L,
                fullName = "خالد",
                primaryPhone = "0500000000",
                leaseStartMillis = 1_750_000_000_000L,
                leaseEndMillis = 1_780_000_000_000L,
                rentAmount = 2500.0
            ),
            property = PropertyEntity(id = 1L, name = "برج الرياض", location = "الرياض"),
            unit = UnitEntity(id = 1L, propertyId = 1L, unitNumber = "101", status = UnitStatus.OCCUPIED.name, rentAmount = 2500.0)
        )
        val bmp = ReceiptCanvasRenderer.renderToBitmap(context, settings, data)
        assertNotNull(bmp)
        assertTrue(bmp.width > 0 && bmp.height > 0)
        bmp.recycle()
    }

    private fun sha256Hex(bytes: ByteArray): String {
        return MessageDigest.getInstance("SHA-256")
            .digest(bytes)
            .joinToString("") { "%02x".format(it) }
    }

    @Test
    fun `restore aborts and cleans up extracted files when encryption key is unavailable`() = runBlocking {
        val logoBytes = samplePngBytes(Color.MAGENTA)
        val docBytes = "SENSITIVE_CONTRACT_PAYLOAD".toByteArray(Charsets.UTF_8)
        val srcLogo = File(tempDir, "src_logo.png")
        val srcDoc = File(tempDir, "src_doc.pdf")
        LocalFileCryptoEngine.encryptAndWriteAtomically(srcLogo, logoBytes, compressBeforeEncrypt = true)
        LocalFileCryptoEngine.encryptAndWriteAtomically(srcDoc, docBytes, compressBeforeEncrypt = true)

        val existingPropId = db.propertyDao().insertProperty(
            PropertyEntity(name = "عقار حالي محفوظ", location = "الرياض")
        )
        settingsDataStore.restoreFromBackup(
            CompanySettings(officeName = "المكتب الحالي", compressBeforeEncryptLocal = false)
        )

        val snapshot = BackupSnapshot(
            exportedAtMillis = 1_760_000_100_000L,
            settings = CompanySettings(
                officeName = "مكتب من نسخة احتياطية",
                logoPath = srcLogo.absolutePath,
                compressBeforeEncryptLocal = true
            ),
            properties = listOf(PropertyEntity(id = 900L, name = "عقار مستورد", location = "جدة", imagePath = srcLogo.absolutePath)),
            units = emptyList(),
            tenants = listOf(
                TenantEntity(
                    id = 901L,
                    fullName = "سعيد",
                    primaryPhone = "0509998877",
                    propertyId = 900L,
                    leaseStartMillis = 1_750_000_000_000L,
                    leaseEndMillis = 1_780_000_000_000L,
                    rentAmount = 18000.0,
                    contractDocumentPath = srcDoc.absolutePath
                )
            ),
            customSchedules = emptyList(),
            payments = emptyList(),
            expenses = emptyList()
        )

        val encryptedArchive = File(tempDir, "key_fail_backup.aqarenc1")
        FileOutputStream(encryptedArchive).use { out ->
            val exportRes = BackupManager.writeEncryptedBackupArchive(out, snapshot, "StrongPass#1")
            assertTrue(exportRes.isEncrypted)
        }

        // Simulate AndroidKeyStore key loss/failure on target device
        LocalFileCryptoEngine.testKeyProvider = { null }
        val restoreRoot = File(tempDir, "restore_key_failure").apply { mkdirs() }

        var snapshotReturned: BackupSnapshot? = null
        val restoreResult = runCatching {
            val s = BackupManager.readBackupArchiveFromFile(
                file = encryptedArchive,
                targetFilesDir = restoreRoot,
                passphrase = "StrongPass#1"
            )
            snapshotReturned = s
            repository.restoreBackupSnapshot(s)
            s
        }

        assertTrue(restoreResult.isFailure)
        assertNull("BackupSnapshot must not be returned on encryption failure", snapshotReturned)
        assertTrue(
            "All extracted and temporary restore files must be cleaned up",
            restoreRoot.walkTopDown().none { it.isFile }
        )

        // Pre-existing database and settings must remain untouched
        val propsAfter = db.propertyDao().getAllPropertiesOnce()
        assertEquals(1, propsAfter.size)
        assertEquals(existingPropId, propsAfter.single().id)
        assertEquals("عقار حالي محفوظ", propsAfter.single().name)
        val settingsAfter = settingsDataStore.settingsFlow.first()
        assertEquals("المكتب الحالي", settingsAfter.officeName)
        assertFalse(settingsAfter.compressBeforeEncryptLocal)
    }

    @Test
    fun `restore aborts and cleans up all batch files when atomicSwap fails mid-restore`() = runBlocking {
        val logoBytes = samplePngBytes(Color.YELLOW)
        val docBytes = "SECOND_ATTACHMENT_SENSITIVE_DATA".toByteArray(Charsets.UTF_8)
        val srcLogo = File(tempDir, "swap_logo.png")
        val srcDoc = File(tempDir, "swap_doc.pdf")
        LocalFileCryptoEngine.encryptAndWriteAtomically(srcLogo, logoBytes, compressBeforeEncrypt = true)
        LocalFileCryptoEngine.encryptAndWriteAtomically(srcDoc, docBytes, compressBeforeEncrypt = true)

        val existingPropId = db.propertyDao().insertProperty(
            PropertyEntity(name = "عقار قبل الاستعادة", location = "الدمام")
        )
        settingsDataStore.restoreFromBackup(
            CompanySettings(officeName = "مكتب قبل الاستعادة", compressBeforeEncryptLocal = false)
        )

        val snapshot = BackupSnapshot(
            exportedAtMillis = 1_760_000_200_000L,
            settings = CompanySettings(
                officeName = "مكتب جديد",
                logoPath = srcLogo.absolutePath,
                compressBeforeEncryptLocal = true
            ),
            properties = listOf(PropertyEntity(id = 777L, name = "عقار جديد", location = "الخبر", imagePath = srcLogo.absolutePath)),
            units = emptyList(),
            tenants = listOf(
                TenantEntity(
                    id = 778L,
                    fullName = "فهد",
                    primaryPhone = "0551234567",
                    propertyId = 777L,
                    leaseStartMillis = 1_750_000_000_000L,
                    leaseEndMillis = 1_780_000_000_000L,
                    rentAmount = 32000.0,
                    contractDocumentPath = srcDoc.absolutePath
                )
            ),
            customSchedules = emptyList(),
            payments = emptyList(),
            expenses = emptyList()
        )

        val portableArchive = File(tempDir, "swap_fail_portable.aqar")
        FileOutputStream(portableArchive).use { out ->
            val res = BackupManager.writeBackupArchive(out, snapshot)
            assertTrue(res.includedFilesCount >= 2)
        }

        // First attachment encrypts cleanly; second attachment fails during atomic swap
        LocalFileCryptoEngine.testKeyProvider = { deviceBKey }
        var encryptAttempts = 0
        LocalFileCryptoEngine.midWriteSwapFailureHook = {
            encryptAttempts += 1
            if (encryptAttempts >= 2) {
                throw IllegalStateException("Simulated atomicSwap I/O failure")
            }
        }

        val restoreRoot = File(tempDir, "restore_swap_failure").apply { mkdirs() }
        var snapshotReturned: BackupSnapshot? = null
        val restoreResult = runCatching {
            val s = BackupManager.readBackupArchiveFromFile(
                file = portableArchive,
                targetFilesDir = restoreRoot
            )
            snapshotReturned = s
            repository.restoreBackupSnapshot(s)
            s
        }

        assertTrue(restoreResult.isFailure)
        assertTrue("Expected failure on second attachment encryption", encryptAttempts >= 2)
        assertNull("BackupSnapshot must not be returned when swap fails", snapshotReturned)
        assertTrue(
            "Both first encrypted file, second plaintext file, and temp staging files must be deleted",
            restoreRoot.walkTopDown().none { it.isFile }
        )

        val propsAfter = db.propertyDao().getAllPropertiesOnce()
        assertEquals(1, propsAfter.size)
        assertEquals(existingPropId, propsAfter.single().id)
        assertEquals("مكتب قبل الاستعادة", settingsDataStore.settingsFlow.first().officeName)
    }

    @Test
    fun `empty file in archive restores cleanly as valid 36-byte encrypted file when compressBeforeEncryptLocal is enabled`() = runBlocking {
        val emptyArchive = File(tempDir, "empty_entry_backup.aqar")
        val emptyPayload = ByteArray(0)
        val emptySha = sha256Hex(emptyPayload)
        val backupJson = BackupManager.encodeToJson(
            BackupSnapshot(
                exportedAtMillis = 1_760_000_300_000L,
                settings = CompanySettings(
                    officeName = "مكتب اختبار الملف الفارغ",
                    logoPath = "archive://files/empty_attachment.bin",
                    compressBeforeEncryptLocal = true
                ),
                properties = emptyList(),
                units = emptyList(),
                tenants = emptyList(),
                customSchedules = emptyList(),
                payments = emptyList(),
                expenses = emptyList()
            )
        )
        ZipOutputStream(FileOutputStream(emptyArchive)).use { zip ->
            zip.putNextEntry(ZipEntry("backup.json"))
            zip.write(backupJson.toByteArray(Charsets.UTF_8))
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("files/empty_attachment.bin"))
            zip.write(emptyPayload)
            zip.closeEntry()

            val manifestJson = """{"formatVersion":1,"files":[{"token":"archive://files/empty_attachment.bin","zipEntry":"files/empty_attachment.bin","sha256":"$emptySha"}]}"""
            zip.putNextEntry(ZipEntry("manifest.json"))
            zip.write(manifestJson.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }

        val restoreRoot = File(tempDir, "restore_empty_file_ok").apply { mkdirs() }
        val restoredSnapshot = BackupManager.readBackupArchiveFromFile(
            file = emptyArchive,
            targetFilesDir = restoreRoot
        )
        repository.restoreBackupSnapshot(restoredSnapshot)

        val restoredEmptyFile = File(restoredSnapshot.settings.logoPath)
        assertTrue(restoredEmptyFile.exists())
        assertEquals(36L, restoredEmptyFile.length())
        assertTrue(LocalFileCryptoEngine.isEncryptedFile(restoredEmptyFile))
        val decrypted = LocalFileCryptoEngine.readDecryptedOrPlaintextBytes(restoredEmptyFile)
        assertNotNull(decrypted)
        assertEquals(0, decrypted!!.size)
        assertTrue(settingsDataStore.settingsFlow.first().compressBeforeEncryptLocal)

        // Empty file still must not bypass encryption when key is unavailable
        LocalFileCryptoEngine.testKeyProvider = { null }
        val restoreRootFail = File(tempDir, "restore_empty_file_nokey").apply { mkdirs() }
        val failedWithoutKey = runCatching {
            BackupManager.readBackupArchiveFromFile(
                file = emptyArchive,
                targetFilesDir = restoreRootFail
            )
        }
        assertTrue(failedWithoutKey.isFailure)
        assertTrue(restoreRootFail.walkTopDown().none { it.isFile })
    }

    @Test
    fun `already encrypted entry is validated without unnecessary re-encryption and corrupt or wrong-key entry aborts restore`() {
        val payload = "ALREADY_SEALED_DOCUMENT_CONTENT".toByteArray(Charsets.UTF_8)

        // Case 1: Entry already sealed under Device B's key -> validated without calling encryptAndWriteAtomically
        LocalFileCryptoEngine.testKeyProvider = { deviceBKey }
        val sealedBytesDeviceB = requireNotNull(
            LocalFileCryptoEngine.encryptBytes(payload, compressBeforeEncrypt = true)
        )
        val validSealedArchive = File(tempDir, "already_sealed_valid.aqar")
        val backupJson = BackupManager.encodeToJson(
            BackupSnapshot(
                exportedAtMillis = 1_760_000_400_000L,
                settings = CompanySettings(
                    officeName = "مكتب المشفر مسبقاً",
                    logoPath = "archive://files/sealed_doc.pdf",
                    compressBeforeEncryptLocal = true
                ),
                properties = emptyList(),
                units = emptyList(),
                tenants = emptyList(),
                customSchedules = emptyList(),
                payments = emptyList(),
                expenses = emptyList()
            )
        )
        ZipOutputStream(FileOutputStream(validSealedArchive)).use { zip ->
            zip.putNextEntry(ZipEntry("backup.json"))
            zip.write(backupJson.toByteArray(Charsets.UTF_8))
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("files/sealed_doc.pdf"))
            zip.write(sealedBytesDeviceB)
            zip.closeEntry()

            val manifestJson = """{"formatVersion":1,"files":[{"token":"archive://files/sealed_doc.pdf","zipEntry":"files/sealed_doc.pdf","sha256":"${sha256Hex(sealedBytesDeviceB)}"}]}"""
            zip.putNextEntry(ZipEntry("manifest.json"))
            zip.write(manifestJson.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }

        var reencryptTriggered = false
        LocalFileCryptoEngine.midWriteSwapFailureHook = {
            reencryptTriggered = true
            throw AssertionError("Already-encrypted file should not be re-encrypted")
        }
        val restoreRootValid = File(tempDir, "restore_already_sealed_valid").apply { mkdirs() }
        val restoredValid = BackupManager.readBackupArchiveFromFile(validSealedArchive, restoreRootValid)
        assertFalse("Already-encrypted file must not trigger re-encryption", reencryptTriggered)
        val restoredFile = File(restoredValid.settings.logoPath)
        assertTrue(LocalFileCryptoEngine.isEncryptedFile(restoredFile))
        assertArrayEquals(payload, LocalFileCryptoEngine.readDecryptedOrPlaintextBytes(restoredFile))

        // Case 2: Entry sealed with a different key (Device A) -> verification fails, restore aborts & cleans up
        LocalFileCryptoEngine.midWriteSwapFailureHook = null
        LocalFileCryptoEngine.testKeyProvider = { deviceAKey }
        val sealedBytesDeviceA = requireNotNull(
            LocalFileCryptoEngine.encryptBytes(payload, compressBeforeEncrypt = true)
        )
        val wrongKeyArchive = File(tempDir, "already_sealed_wrong_key.aqar")
        ZipOutputStream(FileOutputStream(wrongKeyArchive)).use { zip ->
            zip.putNextEntry(ZipEntry("backup.json"))
            zip.write(backupJson.toByteArray(Charsets.UTF_8))
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("files/sealed_doc.pdf"))
            zip.write(sealedBytesDeviceA)
            zip.closeEntry()

            val manifestJson = """{"formatVersion":1,"files":[{"token":"archive://files/sealed_doc.pdf","zipEntry":"files/sealed_doc.pdf","sha256":"${sha256Hex(sealedBytesDeviceA)}"}]}"""
            zip.putNextEntry(ZipEntry("manifest.json"))
            zip.write(manifestJson.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }

        LocalFileCryptoEngine.testKeyProvider = { deviceBKey }
        val restoreRootInvalid = File(tempDir, "restore_already_sealed_invalid").apply { mkdirs() }
        val failedResult = runCatching {
            BackupManager.readBackupArchiveFromFile(wrongKeyArchive, restoreRootInvalid)
        }
        assertTrue("Wrong-key already-encrypted file must abort restore", failedResult.isFailure)
        assertTrue(
            "Failed restore must clean up all extracted files",
            restoreRootInvalid.walkTopDown().none { it.isFile }
        )
    }
}
