package com.example

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.ExifInterface
import android.net.Uri
import android.os.Looper
import androidx.core.content.FileProvider
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.CompanySettings
import com.example.data.local.FormDraftEntity
import com.example.data.local.PropertyEntity
import com.example.data.local.SettingsDataStore
import com.example.storage.FileOptimizationEngine
import com.example.storage.LocalFileCryptoEngine
import com.example.ui.MainViewModel
import com.example.utils.BackupManager
import com.example.utils.BackupSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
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
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.security.MessageDigest
import java.util.UUID
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.crypto.spec.SecretKeySpec

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h840dp")
class Phase3BCDHardeningTest {

    private lateinit var context: Application
    private lateinit var settingsStore: SettingsDataStore
    private lateinit var workDir: File
    private val dataStoreScopes = mutableListOf<CoroutineScope>()
    private val activeViewModels = mutableListOf<MainViewModel>()

    @Before
    fun setUp() {
        resetFileProviderCache()
        context = ApplicationProvider.getApplicationContext()
        workDir = Files.createTempDirectory("phase3bcd_test").toFile()
        val dsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        dataStoreScopes += dsScope
        val dsFile = File(workDir, "prefs_${UUID.randomUUID()}.preferences_pb")
        val ds = PreferenceDataStoreFactory.create(scope = dsScope) { dsFile }
        settingsStore = SettingsDataStore(context, ds)
        LocalFileCryptoEngine.testKeyProvider = {
            SecretKeySpec(ByteArray(32) { (it + 42).toByte() }, "AES")
        }
        runBlocking(Dispatchers.IO) {
            AppDatabase.initializeAndVerify(context)
            AppDatabase.getInstance(context).clearAllTables()
        }
    }

    @After
    fun tearDown() {
        BackupManager.freeSpaceOverrideBytesForTest = null
        BackupManager.maxSingleEntryBytesOverrideForTest = null
        BackupManager.maxTotalDecompressedBytesOverrideForTest = null
        BackupManager.maxZipCompressionRatioOverrideForTest = null
        LocalFileCryptoEngine.midWriteSwapFailureHook = null
        LocalFileCryptoEngine.testKeyProvider = null

        activeViewModels.forEach { vm ->
            val parentJob = runCatching { vm.javaClass.superclass }.getOrNull()
            runCatching {
                val method = vm.javaClass.getDeclaredMethod("onCleared")
                method.isAccessible = true
                method.invoke(vm)
            }
            if (parentJob != null) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
            }
        }
        activeViewModels.clear()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        dataStoreScopes.forEach { it.cancel() }
        dataStoreScopes.clear()
        runCatching { AppDatabase.resetInstanceForTest() }
        context.deleteDatabase(AppDatabase.DATABASE_NAME)
        File(context.filesDir, "restored_backup_files").deleteRecursively()
        File(context.filesDir, "documents").deleteRecursively()
        LocalFileCryptoEngine.clearDecryptedViewCache(context)
        workDir.deleteRecursively()
        resetFileProviderCache()
    }

    private fun createTestViewModel(): MainViewModel =
        MainViewModel.createForTest(context, settingsStore).also { activeViewModels += it }

    private fun resetFileProviderCache() {
        runCatching {
            val field = FileProvider::class.java.getDeclaredField("sCache")
            field.isAccessible = true
            val cache = field.get(null) as? MutableMap<*, *>
            cache?.clear()
        }
    }

    private fun awaitCondition(timeoutMs: Long = 10_000L, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            if (predicate()) return
            Thread.sleep(25L)
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertTrue("Condition timed out after ${timeoutMs}ms", predicate())
    }

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun writeCustomZip(zipFile: File, entries: List<Pair<String, ByteArray>>) {
        ZipOutputStream(zipFile.outputStream().buffered()).use { zip ->
            entries.forEach { (name, data) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(data)
                zip.closeEntry()
            }
        }
    }

    private fun minimalValidBackupJsonBytes(schemaVersion: Int = BackupManager.CURRENT_SCHEMA_VERSION): ByteArray {
        return JSONObject().apply {
            put("schemaVersion", schemaVersion)
            put("exportedAtMillis", 1_765_000_000_000L)
            put("settings", JSONObject().apply { put("officeName", "اختبار صلب") })
            put("properties", JSONArray())
            put("units", JSONArray())
            put("tenants", JSONArray())
            put("customSchedules", JSONArray())
            put("payments", JSONArray())
            put("expenses", JSONArray())
            put("paymentSchedules", JSONArray())
            put("scheduledInstallments", JSONArray())
            put("paymentCollectionTransactions", JSONArray())
        }.toString().toByteArray(Charsets.UTF_8)
    }

    // --- PHASE 3B TESTS ---

    @Test
    fun phase3B_exportBlocksFalseSuccessWhenAttachmentMissingAndCleansPartialFile() {
        val db = AppDatabase.getInstance(context)
        val missingImg = File(workDir, "never_existed.jpg")
        runBlocking(Dispatchers.IO) {
            db.propertyDao().insertProperty(
                PropertyEntity(
                    id = 11L,
                    name = "برج المرفق المفقود",
                    location = "الرياض",
                    imagePath = missingImg.absolutePath
                )
            )
        }
        val beforeLastBackup = runBlocking(Dispatchers.IO) { settingsStore.settingsFlow.first().lastBackupMillis }
        val vm = createTestViewModel()
        val destZip = File(workDir, "blocked_export.zip")

        vm.exportBackupToUri(Uri.fromFile(destZip))
        awaitCondition { !vm.backupProgress.value.isActive && vm.backupErrorMessage.value != null }

        assertNull("Export with missing attachment must NOT record a success result", vm.lastBackupExportResult.value)
        assertNotNull("Export failure message must be surfaced", vm.backupErrorMessage.value)
        assertFalse("Failed export must not leave partial archive on disk", destZip.exists() && destZip.length() > 0L)
        val afterLastBackup = runBlocking(Dispatchers.IO) { settingsStore.settingsFlow.first().lastBackupMillis }
        assertEquals("lastBackupMillis must not advance on failed export", beforeLastBackup, afterLastBackup)
    }

    @Test
    fun phase3B_postWriteVerificationDetectsTamperingAndRejectsFutureSchemaVersion() {
        val attachment = File(workDir, "deed.pdf").apply { writeBytes("%PDF-1.4 verified payload".toByteArray()) }
        val snapshot = BackupSnapshot(
            exportedAtMillis = 1_765_000_000_000L,
            settings = CompanySettings(officeName = "مكتب التحقق"),
            properties = listOf(
                PropertyEntity(id = 1L, name = "عقار التوثيق", location = "جدة", imagePath = attachment.absolutePath)
            ),
            units = emptyList(),
            tenants = emptyList(),
            customSchedules = emptyList(),
            payments = emptyList(),
            expenses = emptyList()
        )
        val plainZip = File(workDir, "verified_plain.zip")
        val exportRes = plainZip.outputStream().use { BackupManager.writeBackupArchive(it, snapshot) }
        assertEquals(0, exportRes.missingFilesCount)
        assertEquals(1, exportRes.includedFilesCount)

        BackupManager.verifyWrittenBackupArchive(plainZip, expectManifestFileCount = 1)

        try {
            BackupManager.verifyWrittenBackupArchive(plainZip, expectManifestFileCount = 99)
            fail("Expected attachment count mismatch to fail")
        } catch (_: IllegalStateException) {
            // expected
        }

        val futureJson = minimalValidBackupJsonBytes(schemaVersion = BackupManager.CURRENT_SCHEMA_VERSION + 5)
            .toString(Charsets.UTF_8)
        try {
            BackupManager.inspectJson(futureJson)
            fail("Future schemaVersion must be rejected")
        } catch (_: IllegalStateException) {
            // expected
        }
        try {
            BackupManager.decodeFromJson(futureJson)
            fail("Decoding future schemaVersion must be rejected")
        } catch (_: IllegalStateException) {
            // expected
        }
    }

    @Test
    fun phase3B_failedRestoreCleansNewlyExtractedFilesAndPreservesLiveDbAndSettings() {
        val db = AppDatabase.getInstance(context)
        runBlocking(Dispatchers.IO) {
            db.propertyDao().insertProperty(PropertyEntity(id = 77L, name = "العقار الحي الثابت", location = "الدمام"))
            settingsStore.updateCompanyInfo("الشركة الحية الأصلية", "", "", "", "", "SA", "SAR", "ر.س", "", "", 15.0, "")
        }

        val payload = "CORRUPTIBLE_RESTORE_BYTES".toByteArray()
        val tamperedManifest = JSONObject().apply {
            put("schemaVersion", BackupManager.CURRENT_SCHEMA_VERSION)
            put("fileCount", 1)
            put("files", JSONArray().put(JSONObject().apply {
                put("token", "aqar_backup_files/properties/1_doc.pdf")
                put("zipEntry", "files/properties/1_doc.pdf")
                put("sha256", "0000000000000000000000000000000000000000000000000000000000000000")
                put("sizeBytes", payload.size.toLong())
            }))
        }.toString().toByteArray(Charsets.UTF_8)
        val brokenZip = File(workDir, "corrupted_manifest_restore.zip")
        writeCustomZip(
            brokenZip,
            listOf(
                BackupManager.BACKUP_JSON_ENTRY to minimalValidBackupJsonBytes(),
                BackupManager.BACKUP_MANIFEST_ENTRY to tamperedManifest,
                "files/properties/1_doc.pdf" to payload
            )
        )

        val existingBatches = File(context.filesDir, "restored_backup_files").listFiles()?.map { it.name }?.toSet().orEmpty()
        val vm = createTestViewModel()
        vm.restoreBackupFromUri(Uri.fromFile(brokenZip))
        awaitCondition { !vm.backupProgress.value.isActive && vm.backupErrorMessage.value != null }

        runBlocking(Dispatchers.IO) {
            val props = db.propertyDao().getAllPropertiesOnce()
            assertEquals(1, props.size)
            assertEquals("العقار الحي الثابت", props.first().name)
            assertEquals("الشركة الحية الأصلية", settingsStore.settingsFlow.first().officeName)
        }
        val afterBatches = File(context.filesDir, "restored_backup_files").listFiles()?.map { it.name }?.toSet().orEmpty()
        assertEquals("Failed restore must not leak newly extracted restored_backup_files dir", existingBatches, afterBatches)
    }

    // --- PHASE 3C TESTS ---

    @Test
    fun phase3C_streamingCryptoHandlesMultiMbFileAndStrictTagTamperDetection() {
        val payload = ByteArray(2_600_000) { ((it * 13) xor (it ushr 7)).toByte() }
        val src = File(workDir, "large_plain.bin").apply { writeBytes(payload) }
        val encrypted = File(workDir, "large_sealed.bin")
        assertTrue(src.copyTo(encrypted, overwrite = true).exists())

        assertTrue(LocalFileCryptoEngine.encryptFileAtomically(src, encrypted, compressBeforeEncrypt = true))
        assertTrue(LocalFileCryptoEngine.isEncryptedFile(encrypted))
        assertTrue(LocalFileCryptoEngine.verifyEncryptedFile(encrypted))

        val decryptedOut = File(workDir, "large_dec.bin")
        assertTrue(LocalFileCryptoEngine.decryptFileToStagingFile(encrypted, decryptedOut))
        assertArrayEquals(payload, decryptedOut.readBytes())

        val tampered = encrypted.readBytes()
        tampered[tampered.size - 10] = (tampered[tampered.size - 10].toInt() xor 0x55).toByte()
        encrypted.writeBytes(tampered)

        assertFalse("Tampered encrypted file must fail verification", LocalFileCryptoEngine.verifyEncryptedFile(encrypted))
        val badDecOut = File(workDir, "bad_dec.bin")
        assertFalse("Tampered file must never output plaintext", LocalFileCryptoEngine.decryptFileToStagingFile(encrypted, badDecOut))
        assertFalse("Failed decrypt must not leave staging file", badDecOut.exists() && badDecOut.length() > 0L)
    }

    @Test
    fun phase3C_exifOrientationAppliedDuringImageOptimizationAndLockClearsViewCache() {
        val jpegFile = File(workDir, "rotated_photo.jpg")
        val bmp = Bitmap.createBitmap(2400, 1200, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(android.graphics.Color.BLUE)
        FileOutputStream(jpegFile).use { out ->
            bmp.compress(Bitmap.CompressFormat.JPEG, 92, out)
        }
        bmp.recycle()
        ExifInterface(jpegFile.absolutePath).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
            saveAttributes()
        }

        val db = AppDatabase.getInstance(context)
        val ingested = runBlocking {
            FileOptimizationEngine.ingestUri(
                context = context,
                db = db,
                uri = Uri.fromFile(jpegFile),
                prefix = "property_photo",
                subDirName = "documents",
                autoOptimize = true,
                compressBeforeEncrypt = false
            )
        }
        assertNotNull(ingested)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(ingested!!.filePath, bounds)
        assertTrue("Optimized image max dimension <= 1280", maxOf(bounds.outWidth, bounds.outHeight) <= 1280)
        val readOrientation = ExifInterface(jpegFile.absolutePath)
            .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        if (readOrientation == ExifInterface.ORIENTATION_ROTATE_90) {
            assertTrue("Portrait rotation should result in height > width (${bounds.outWidth}x${bounds.outHeight})", bounds.outHeight > bounds.outWidth)
        }

        val decCacheDir = File(context.cacheDir, "decrypted_view_cache").apply { mkdirs() }
        val sharedMediaDir = File(context.cacheDir, "shared_media").apply { mkdirs() }
        val cachedDec = File(decCacheDir, "secret_view.pdf").apply { writeText("sensitive") }
        val cachedShare = File(sharedMediaDir, "share_doc.jpg").apply { writeText("sensitive") }
        runBlocking(Dispatchers.IO) {
            settingsStore.enablePin("1234")
        }
        val vm = createTestViewModel()
        awaitCondition { vm.uiState.value.settings.pinEnabled }
        vm.lockApp()
        awaitCondition { !cachedDec.exists() && !cachedShare.exists() }
        assertFalse(cachedDec.exists())
        assertFalse(cachedShare.exists())

        val draftProtectedFile = File(File(context.filesDir, "documents").apply { mkdirs() }, "draft_keep.pdf").apply {
            writeText("DRAFT_PDF")
        }
        val unrefFile = File(File(context.filesDir, "documents"), "orphan_remove.pdf").apply {
            writeText("ORPHAN_PDF")
        }
        runBlocking(Dispatchers.IO) {
            db.formDraftDao().insertDraft(
                FormDraftEntity(
                    draftUuid = "draft_uuid_1",
                    formType = "TENANT",
                    displayTitle = "Draft",
                    payloadJson = "{}",
                    attachmentsJson = """{"idDocs":[{"uriOrPath":"${draftProtectedFile.absolutePath}"}]}"""
                )
            )
            val currentSettings = settingsStore.settingsFlow.first()
            assertFalse(FileOptimizationEngine.safeDeleteFileIfUnreferenced(context, db, currentSettings, draftProtectedFile.absolutePath))
            assertTrue(draftProtectedFile.exists())
            assertTrue(FileOptimizationEngine.safeDeleteFileIfUnreferenced(context, db, currentSettings, unrefFile.absolutePath))
            assertFalse(unrefFile.exists())
        }
    }

    // --- PHASE 3D TESTS ---

    @Test
    fun phase3D_rejectsPathTraversalUnexpectedRootAndDuplicateZipEntries() {
        val targetFilesDir = File(workDir, "restore_dst").apply { mkdirs() }
        val jsonBytes = minimalValidBackupJsonBytes()

        val traversalZip = File(workDir, "traversal.zip")
        writeCustomZip(
            traversalZip,
            listOf(
                BackupManager.BACKUP_JSON_ENTRY to jsonBytes,
                "files/../../outside_pwn.txt" to "pwn".toByteArray()
            )
        )
        try {
            BackupManager.readBackupArchiveFromFile(traversalZip, targetFilesDir)
            fail("Path traversal entry must be rejected")
        } catch (_: SecurityException) {
            // expected
        }
        assertFalse(File(workDir, "outside_pwn.txt").exists())

        val unexpectedZip = File(workDir, "unexpected.zip")
        writeCustomZip(
            unexpectedZip,
            listOf(
                BackupManager.BACKUP_JSON_ENTRY to jsonBytes,
                "evil.sh" to "#!/bin/sh".toByteArray()
            )
        )
        try {
            BackupManager.readBackupArchiveFromFile(unexpectedZip, targetFilesDir)
            fail("Unexpected archive entry outside files/ must be rejected")
        } catch (_: SecurityException) {
            // expected
        }

        val dupNormZip = File(workDir, "dup_norm.zip")
        writeCustomZip(
            dupNormZip,
            listOf(
                BackupManager.BACKUP_JSON_ENTRY to jsonBytes,
                "files/properties/a.txt" to "one".toByteArray(),
                "files\\properties\\a.txt" to "two".toByteArray()
            )
        )
        try {
            BackupManager.readBackupArchiveFromFile(dupNormZip, targetFilesDir)
            fail("Normalized duplicate ZIP entry must be rejected")
        } catch (_: SecurityException) {
            // expected
        }
    }

    @Test
    fun phase3D_rejectsZipBombCompressionRatioSizeBoundsUnmanifestedFilesAndLowDiskSpace() {
        val targetFilesDir = File(workDir, "bomb_dst").apply { mkdirs() }
        val jsonBytes = minimalValidBackupJsonBytes()

        val zeroBombPayload = ByteArray(512 * 1024)
        val zeroSha = sha256Hex(zeroBombPayload)
        val manifestBomb = JSONObject().apply {
            put("schemaVersion", BackupManager.CURRENT_SCHEMA_VERSION)
            put("fileCount", 1)
            put("files", JSONArray().put(JSONObject().apply {
                put("token", "aqar_backup_files/properties/bomb.bin")
                put("zipEntry", "files/properties/bomb.bin")
                put("sha256", zeroSha)
                put("sizeBytes", zeroBombPayload.size.toLong())
            }))
        }.toString().toByteArray(Charsets.UTF_8)
        val bombZip = File(workDir, "bomb.zip")
        ZipOutputStream(bombZip.outputStream().buffered()).use { zos ->
            zos.setLevel(Deflater.BEST_COMPRESSION)
            zos.putNextEntry(ZipEntry(BackupManager.BACKUP_JSON_ENTRY))
            zos.write(jsonBytes)
            zos.closeEntry()
            zos.putNextEntry(ZipEntry(BackupManager.BACKUP_MANIFEST_ENTRY))
            zos.write(manifestBomb)
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("files/properties/bomb.bin"))
            zos.write(zeroBombPayload)
            zos.closeEntry()
        }

        BackupManager.maxZipCompressionRatioOverrideForTest = 50L
        try {
            BackupManager.readBackupArchiveFromFile(bombZip, targetFilesDir)
            fail("High compression-ratio ZIP bomb must be rejected")
        } catch (_: SecurityException) {
            // expected
        } finally {
            BackupManager.maxZipCompressionRatioOverrideForTest = null
        }

        BackupManager.maxSingleEntryBytesOverrideForTest = 128L * 1024L
        try {
            BackupManager.readBackupArchiveFromFile(bombZip, targetFilesDir)
            fail("Single-entry uncompressed size cap must be enforced")
        } catch (_: SecurityException) {
            // expected
        } finally {
            BackupManager.maxSingleEntryBytesOverrideForTest = null
        }

        val extraPayload = "ok".toByteArray()
        val extraZip = File(workDir, "unmanifested.zip")
        val manifestSingle = JSONObject().apply {
            put("schemaVersion", BackupManager.CURRENT_SCHEMA_VERSION)
            put("fileCount", 1)
            put("files", JSONArray().put(JSONObject().apply {
                put("token", "aqar_backup_files/properties/known.txt")
                put("zipEntry", "files/properties/known.txt")
                put("sha256", sha256Hex(extraPayload))
                put("sizeBytes", extraPayload.size.toLong())
            }))
        }.toString().toByteArray(Charsets.UTF_8)
        writeCustomZip(
            extraZip,
            listOf(
                BackupManager.BACKUP_JSON_ENTRY to jsonBytes,
                BackupManager.BACKUP_MANIFEST_ENTRY to manifestSingle,
                "files/properties/known.txt" to extraPayload,
                "files/properties/rogue_unlisted.txt" to "rogue".toByteArray()
            )
        )
        try {
            BackupManager.readBackupArchiveFromFile(extraZip, targetFilesDir)
            fail("Unmanifested extra file inside files/ must be rejected")
        } catch (_: SecurityException) {
            // expected
        }

        BackupManager.freeSpaceOverrideBytesForTest = 1024L
        try {
            BackupManager.readBackupArchiveFromFile(bombZip, targetFilesDir)
            fail("Insufficient usableSpace must abort restore cleanly")
        } catch (_: IllegalStateException) {
            // expected
        } finally {
            BackupManager.freeSpaceOverrideBytesForTest = null
        }
    }
}
