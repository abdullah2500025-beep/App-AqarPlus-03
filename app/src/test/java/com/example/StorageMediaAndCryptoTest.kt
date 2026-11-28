package com.example

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.CompanySettings
import com.example.data.local.PropertyEntity
import com.example.data.local.PropertyRepository
import com.example.data.local.SettingsDataStore
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.data.local.UnitStatus
import com.example.forms.AttachmentHelper
import com.example.storage.FileCategory
import com.example.storage.FileOptimizationEngine
import com.example.storage.LocalFileCryptoEngine
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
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
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class StorageMediaAndCryptoTest {

    private lateinit var context: Application
    private lateinit var db: AppDatabase
    private lateinit var settingsDataStore: SettingsDataStore
    private lateinit var repository: PropertyRepository
    private lateinit var tempDir: File
    private lateinit var primaryKey: SecretKey
    private lateinit var secondaryKey: SecretKey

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
        tempDir = File(context.cacheDir, "crypto_media_test_${System.nanoTime()}").apply { mkdirs() }
        val kg = KeyGenerator.getInstance("AES").apply { init(256) }
        primaryKey = kg.generateKey()
        secondaryKey = kg.generateKey()
        LocalFileCryptoEngine.testKeyProvider = { primaryKey }
        runBlocking {
            settingsDataStore.updateStorageOptimizationPrefs(
                autoOptimizeMediaOnImport = true,
                compressBeforeEncryptLocal = false
            )
        }
    }

    @After
    fun tearDown() {
        LocalFileCryptoEngine.testKeyProvider = null
        LocalFileCryptoEngine.midWriteSwapFailureHook = null
        runBlocking {
            settingsDataStore.updateStorageOptimizationPrefs(
                autoOptimizeMediaOnImport = true,
                compressBeforeEncryptLocal = false
            )
        }
        tempDir.deleteRecursively()
        db.close()
    }

    private fun createSamplePngBytes(color: Int = Color.BLUE, width: Int = 64, height: Int = 64): ByteArray {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(color)
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        bmp.recycle()
        return out.toByteArray()
    }

    @Test
    fun `aes gcm roundtrip compression unique iv tamper and wrong key rejection`() {
        val repetitivePlain = "AqarPlus Confidential Lease Contract 2026 - ".repeat(40).toByteArray()

        val encryptedA = LocalFileCryptoEngine.encryptBytes(repetitivePlain, compressBeforeEncrypt = true)
        val encryptedB = LocalFileCryptoEngine.encryptBytes(repetitivePlain, compressBeforeEncrypt = true)
        assertNotNull(encryptedA)
        assertNotNull(encryptedB)
        encryptedA!!
        encryptedB!!

        assertTrue(LocalFileCryptoEngine.isEncryptedPayload(encryptedA))
        assertTrue(encryptedA.size < repetitivePlain.size)

        // Unique 12-byte random IV at bytes [8..19]
        val ivA = encryptedA.copyOfRange(8, 20)
        val ivB = encryptedB.copyOfRange(8, 20)
        assertFalse(ivA.contentEquals(ivB))

        // Valid roundtrip
        assertArrayEquals(repetitivePlain, LocalFileCryptoEngine.decryptBytes(encryptedA))

        // Tamper ciphertext byte -> authentication tag must reject cleanly
        val tampered = encryptedA.copyOf()
        tampered[tampered.lastIndex] = (tampered[tampered.lastIndex].toInt() xor 0xFF).toByte()
        assertNull(LocalFileCryptoEngine.decryptBytes(tampered))

        // Wrong key -> must reject cleanly
        LocalFileCryptoEngine.testKeyProvider = { secondaryKey }
        assertNull(LocalFileCryptoEngine.decryptBytes(encryptedA))
    }

    @Test
    fun `atomic write swap failure preserves existing target and missing key never writes plaintext`() {
        val target = File(tempDir, "sealed_doc.pdf")
        val initialPlain = "ORIGINAL_VERSION".toByteArray()
        assertTrue(LocalFileCryptoEngine.encryptAndWriteAtomically(target, initialPlain, compressBeforeEncrypt = false))
        assertTrue(LocalFileCryptoEngine.isEncryptedFile(target))

        // Simulate crash/IO failure before swap
        LocalFileCryptoEngine.midWriteSwapFailureHook = {
            throw RuntimeException("Simulated mid-swap IO failure")
        }
        val secondAttempt = LocalFileCryptoEngine.encryptAndWriteAtomically(
            target,
            "OVERWRITTEN_BAD".toByteArray(),
            compressBeforeEncrypt = false
        )
        assertFalse(secondAttempt)
        LocalFileCryptoEngine.midWriteSwapFailureHook = null

        // Temp files cleaned & original content intact
        val leftoverTemps = tempDir.listFiles()?.filter { it.name.contains("tmp_enc") }.orEmpty()
        assertTrue(leftoverTemps.isEmpty())
        assertArrayEquals(initialPlain, LocalFileCryptoEngine.readDecryptedOrPlaintextBytes(target))

        // Missing key -> refuse write and never leave plaintext on disk
        val noFallbackTarget = File(tempDir, "never_plaintext.txt")
        LocalFileCryptoEngine.testKeyProvider = { null }
        assertFalse(LocalFileCryptoEngine.encryptAndWriteAtomically(noFallbackTarget, "SECRET".toByteArray()))
        assertFalse(noFallbackTarget.exists())
    }

    @Test
    fun `legacy unencrypted file remains readable non destructively`() {
        val legacyFile = File(tempDir, "legacy_contract.txt")
        val legacyBytes = "Legacy plaintext file before encryption".toByteArray()
        legacyFile.writeBytes(legacyBytes)

        assertFalse(LocalFileCryptoEngine.isEncryptedFile(legacyFile))
        assertArrayEquals(legacyBytes, LocalFileCryptoEngine.readDecryptedOrPlaintextBytes(legacyFile))
        val materialized = LocalFileCryptoEngine.materializeReadableFile(context, legacyFile)
        assertEquals(legacyFile.absolutePath, materialized?.absolutePath)
    }

    @Test
    fun `ingestUri seals when enabled unifies thumbnail lookup and cleans orphans safely`() {
        runBlocking {
            val sourceDirA = File(tempDir, "dirA").apply { mkdirs() }
            val sourceDirB = File(tempDir, "dirB").apply { mkdirs() }
            val sourceImgA = File(sourceDirA, "صورة_واجهة_٢٠٢٦.png").apply {
                writeBytes(createSamplePngBytes(Color.GREEN, 80, 80))
            }
            val sameNameFileB = File(sourceDirB, "صورة_واجهة_٢٠٢٦.png").apply {
                writeBytes(createSamplePngBytes(Color.RED, 80, 80))
            }

            // Different directories with identical filenames must map to distinct thumbnail cache keys
            val thumbKeyA = FileOptimizationEngine.thumbnailFileForSource(context, sourceImgA)
            val thumbKeyB = FileOptimizationEngine.thumbnailFileForSource(context, sameNameFileB)
            assertNotEquals(thumbKeyA.absolutePath, thumbKeyB.absolutePath)

            val result = FileOptimizationEngine.ingestUri(
                context = context,
                db = db,
                uri = Uri.fromFile(sourceImgA),
                prefix = "prop_photo",
                subDirName = "documents",
                autoOptimize = false,
                compressBeforeEncrypt = true
            )
            assertNotNull(result)
            result!!
            val storedFile = File(result.filePath)
            assertTrue(storedFile.exists())
            assertTrue(LocalFileCryptoEngine.isEncryptedFile(storedFile))

            val managed = db.managedFileDao().getByFilePath(result.filePath)
            assertNotNull(managed)
            assertTrue(managed!!.isEncryptedAtRest)
            assertTrue(managed.isCompressedBeforeEncrypt)

            // preferThumbnail -> returns unified thumbnail
            val thumbModel = FileOptimizationEngine.resolveDisplayImageModel(context, result.filePath, preferThumbnail = true)
            assertTrue(thumbModel is File)
            assertEquals(
                FileOptimizationEngine.thumbnailFileForSource(context, storedFile).absolutePath,
                (thumbModel as File).absolutePath
            )

            // preferThumbnail = false -> materializes readable decrypted copy
            val fullModel = FileOptimizationEngine.resolveDisplayImageModel(context, result.filePath, preferThumbnail = false)
            assertTrue(fullModel is File)
            val fullFile = fullModel as File
            assertNotEquals(storedFile.absolutePath, fullFile.absolutePath)
            val decoded = BitmapFactory.decodeFile(fullFile.absolutePath)
            assertNotNull(decoded)
            assertEquals(80, decoded!!.width)
            decoded.recycle()

            // Unreferenced file -> cleanOrphanFiles deletes both file and thumbnail
            val orphans = FileOptimizationEngine.scanOrphanFiles(context, db, CompanySettings())
            assertTrue(orphans.any { it.filePath == storedFile.absolutePath })
            val cleaned = FileOptimizationEngine.cleanOrphanFiles(context, db, CompanySettings(), listOf(storedFile.absolutePath))
            assertEquals(1, cleaned)
            assertFalse(storedFile.exists())
            assertFalse((thumbModel).exists())

            // Zero-byte / corrupt file handling returns null cleanly
            val zeroFile = File(tempDir, "empty.jpg").apply { writeBytes(ByteArray(0)) }
            val corruptImg = File(tempDir, "corrupt.jpg").apply { writeBytes("NOT_A_JPEG".toByteArray()) }
            assertNull(FileOptimizationEngine.generateThumbnailForFile(context, zeroFile, "0", FileCategory.IMAGE))
            assertNull(FileOptimizationEngine.generateThumbnailForFile(context, corruptImg, "1", FileCategory.IMAGE))
            assertNull(FileOptimizationEngine.resolveDisplayImageModel(context, zeroFile.absolutePath))
        }
    }

    @Test
    fun `appendTenantDocuments preserves selection order deduplicates and honors encryption setting`() {
        runBlocking {
            settingsDataStore.updateStorageOptimizationPrefs(
                autoOptimizeMediaOnImport = false,
                compressBeforeEncryptLocal = true
            )

            val propId = db.propertyDao().insertProperty(PropertyEntity(name = "مجمع النخيل", location = "جدة"))
            val unitId = db.unitDao().insertUnit(
                UnitEntity(propertyId = propId, unitNumber = "202", status = UnitStatus.VACANT.name, rentAmount = 2000.0)
            )
            val tenantId = repository.saveTenantWithSchedule(
                tenant = TenantEntity(
                    propertyId = propId,
                    unitId = unitId,
                    fullName = "خالد العتيبي",
                    primaryPhone = "0551234567",
                    leaseStartMillis = 1_700_000_000_000L,
                    leaseEndMillis = 1_730_000_000_000L,
                    rentAmount = 2000.0
                ),
                customItems = emptyList(),
                generateInitialSchedulePayments = false,
                languageCode = "ar"
            )

            val inputs = (1..4).map { idx ->
                val f = File(tempDir, "doc_$idx.txt")
                f.writeText("Document payload number #$idx " + "X".repeat(idx * 15))
                Uri.fromFile(f)
            }

            // Pick 1..3 with duplicate of 2, then append 4 sequentially
            val batch1 = repository.appendTenantDocuments(
                tenantId = tenantId,
                field = PropertyRepository.TenantDocumentField.EXTRA,
                uris = listOf(inputs[0], inputs[1], inputs[2], inputs[1])
            )
            assertEquals(3, batch1.size)

            val batch2 = repository.appendTenantDocuments(
                tenantId = tenantId,
                field = PropertyRepository.TenantDocumentField.EXTRA,
                uris = listOf(inputs[3])
            )
            assertEquals(1, batch2.size)

            val updatedTenant = db.tenantDao().getTenantById(tenantId)!!
            val docs = updatedTenant.extraDocuments
            assertEquals(4, docs.size)

            // Order must match exact selection order 1, 2, 3, 4 and every stored file must be encrypted at rest
            docs.forEachIndexed { idx, (path, _) ->
                val file = File(path)
                assertTrue("Expected encrypted file at index $idx", LocalFileCryptoEngine.isEncryptedFile(file))
                val decrypted = LocalFileCryptoEngine.readDecryptedOrPlaintextBytes(file)?.toString(Charsets.UTF_8)
                assertTrue("Expected payload #${idx + 1} at index $idx", decrypted?.contains("#${idx + 1} ") == true)
            }

            // Also verify AttachmentHelper reads SettingsDataStore encryption toggle
            val formDoc = File(tempDir, "form_note.txt").apply { writeText("Smart Form Attachment Secret") }
            val formAttachment = AttachmentHelper.copyUriToInternalAttachmentsAsync(context, Uri.fromFile(formDoc), "test_form")
            assertNotNull(formAttachment)
            assertTrue(LocalFileCryptoEngine.isEncryptedFile(File(formAttachment!!.uriOrPath)))

            // Verify safeDeleteFileIfUnreferenced protects files referenced by tenant
            assertFalse(
                FileOptimizationEngine.safeDeleteFileIfUnreferenced(
                    context,
                    db,
                    CompanySettings(),
                    docs.first().first
                )
            )
        }
    }

    @Test
    fun `empty file encrypts to 36 bytes recognizes as encrypted decrypts to zero bytes and rejects truncated invalid header or bad tag`() {
        val emptyTarget = File(tempDir, "empty_sealed.bin")

        // 1. Encrypt empty 0-byte file successfully (8 header + 12 IV + 16 GCM tag = 36 bytes)
        assertTrue(
            LocalFileCryptoEngine.encryptAndWriteAtomically(
                targetFile = emptyTarget,
                plaintext = ByteArray(0),
                compressBeforeEncrypt = true
            )
        )
        assertEquals(36L, emptyTarget.length())
        val sealedBytes = emptyTarget.readBytes()
        assertEquals(36, sealedBytes.size)

        // 2. Recognized as encrypted both as file and payload
        assertTrue(LocalFileCryptoEngine.isEncryptedFile(emptyTarget))
        assertTrue(LocalFileCryptoEngine.isEncryptedPayload(sealedBytes))

        // 3. Decrypts back to 0 bytes cleanly
        val decryptedPayload = LocalFileCryptoEngine.decryptBytes(sealedBytes)
        assertNotNull(decryptedPayload)
        assertEquals(0, decryptedPayload!!.size)
        val decryptedFileBytes = LocalFileCryptoEngine.readDecryptedOrPlaintextBytes(emptyTarget)
        assertNotNull(decryptedFileBytes)
        assertEquals(0, decryptedFileBytes!!.size)
        val materialized = LocalFileCryptoEngine.materializeReadableFile(context, emptyTarget)
        assertNotNull(materialized)
        assertEquals(0L, materialized!!.length())

        // 4. Reject truncated encrypted payloads and files (35, 20, 8 bytes)
        for (truncatedLen in listOf(35, 20, 8)) {
            val truncatedPayload = sealedBytes.copyOf(truncatedLen)
            val truncatedFile = File(tempDir, "truncated_$truncatedLen.bin").apply {
                writeBytes(truncatedPayload)
            }
            assertFalse("Truncated $truncatedLen-byte payload must be rejected", LocalFileCryptoEngine.isEncryptedPayload(truncatedPayload))
            assertFalse("Truncated $truncatedLen-byte file must be rejected", LocalFileCryptoEngine.isEncryptedFile(truncatedFile))
            assertNull("Truncated $truncatedLen-byte payload must fail decryption", LocalFileCryptoEngine.decryptBytes(truncatedPayload))
            assertNull("Truncated $truncatedLen-byte file must fail readDecryptedOrPlaintextBytes", LocalFileCryptoEngine.readDecryptedOrPlaintextBytes(truncatedFile))
        }

        // 5. Reject invalid magic header and invalid IV length
        val badMagic = sealedBytes.copyOf().apply { this[5] = 2 }
        val badMagicFile = File(tempDir, "bad_magic.bin").apply { writeBytes(badMagic) }
        assertFalse(LocalFileCryptoEngine.isEncryptedPayload(badMagic))
        assertFalse(LocalFileCryptoEngine.isEncryptedFile(badMagicFile))
        assertNull(LocalFileCryptoEngine.decryptBytes(badMagic))

        val badIvLen = sealedBytes.copyOf().apply { this[7] = 11 }
        val badIvLenFile = File(tempDir, "bad_ivlen.bin").apply { writeBytes(badIvLen) }
        assertFalse(LocalFileCryptoEngine.isEncryptedPayload(badIvLen))
        assertFalse(LocalFileCryptoEngine.isEncryptedFile(badIvLenFile))
        assertNull(LocalFileCryptoEngine.decryptBytes(badIvLen))
        assertNull(LocalFileCryptoEngine.readDecryptedOrPlaintextBytes(badIvLenFile))

        // 6. Reject invalid GCM authentication tag or wrong key on 36-byte encrypted empty file
        val badTag = sealedBytes.copyOf().apply { this[35] = (this[35].toInt() xor 0xFF).toByte() }
        val badTagFile = File(tempDir, "bad_tag_empty.bin").apply { writeBytes(badTag) }
        assertTrue("Header structure check stays true before AEAD verification", LocalFileCryptoEngine.isEncryptedFile(badTagFile))
        assertNull("Tampered GCM tag must fail decryption", LocalFileCryptoEngine.decryptBytes(badTag))
        assertNull("Tampered GCM tag file must return null without plaintext fallback", LocalFileCryptoEngine.readDecryptedOrPlaintextBytes(badTagFile))

        LocalFileCryptoEngine.testKeyProvider = { secondaryKey }
        assertNull("Wrong key must reject 36-byte encrypted empty file", LocalFileCryptoEngine.readDecryptedOrPlaintextBytes(emptyTarget))
    }
}
