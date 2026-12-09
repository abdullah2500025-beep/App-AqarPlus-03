package com.example.ui

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import androidx.annotation.VisibleForTesting
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import com.example.data.local.AppDatabase
import com.example.data.local.CompanySettings
import com.example.data.local.PropertyRepository
import com.example.data.local.SecuritySettingsLoadResult
import com.example.data.local.SettingsDataStore
import com.example.utils.BackupInvalidPassphraseOrCorruptException
import com.example.utils.BackupManager
import com.example.utils.BackupPassphraseRequiredException
import com.example.utils.BackupRestoreInspection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicBoolean

sealed interface DatabaseStartupState {
    data object Checking : DatabaseStartupState
    data object Ready : DatabaseStartupState
    data class Failed(val diagnostics: AppDatabase.DatabaseRecoveryDiagnostics) : DatabaseStartupState
}

data class DatabaseRecoveryUiState(
    val isBusy: Boolean = false,
    val busyMessageAr: String = "",
    val busyMessageEn: String = "",
    val statusMessage: String? = null,
    val operationError: String? = null,
    val pendingPassphrasePrompt: Boolean = false,
    val pendingRestoreInspection: BackupRestoreInspection? = null
)

class DatabaseRecoveryViewModel(application: Application) : AndroidViewModel(application) {

    @VisibleForTesting
    internal var settingsStore = SettingsDataStore(application)
    private val operationLock = AtomicBoolean(false)

    private var pendingRestoreTempFile: File? = null
    private var pendingRestorePassphrase: String? = null

    @VisibleForTesting
    internal var postPromotionCommitHook: (() -> Unit)? = null

    @VisibleForTesting
    internal var afterDbPromotedHook: (() -> Unit)? = null

    @VisibleForTesting
    internal var afterAttachmentsPromotedHook: (() -> Unit)? = null

    @VisibleForTesting
    internal var afterSettingsCommittedHook: (() -> Unit)? = null

    @VisibleForTesting
    internal var crashRecoveryRollbackHook: ((AppDatabase.RestoreTxPhase) -> Unit)? = null

    @VisibleForTesting
    internal var stopAfterJournalPhaseForCrashTest: AppDatabase.RestoreTxPhase? = null

    @VisibleForTesting
    internal var restoreSettingsAtomicallyOverride: (suspend (SettingsDataStore, CompanySettings, Long) -> Unit)? = null

    @VisibleForTesting
    internal var activeRestoreJobForTest: Job? = null

    private class SimulatedProcessCrashForTest : RuntimeException("Simulated process crash during restore transaction")

    val themeAppearanceState: StateFlow<ThemeAppearanceState> = settingsStore.securityStateFlow
        .map { result ->
            val s = when (result) {
                is SecuritySettingsLoadResult.Loaded -> result.settings
                is SecuritySettingsLoadResult.Error -> CompanySettings()
            }
            ThemeAppearanceState(
                themeMode = s.themeMode,
                useDynamicColor = s.useDynamicColor,
                themeKey = s.themeKey,
                languageCode = s.languageCode,
                appFontKey = s.appFontKey,
                customFontPath = s.customFontPath,
                fontScale = s.fontScale,
                isLoaded = true
            )
        }
        .catch { emit(ThemeAppearanceState(isLoaded = true)) }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = ThemeAppearanceState()
        )

    private val _startupState = MutableStateFlow<DatabaseStartupState>(DatabaseStartupState.Checking)
    val startupState: StateFlow<DatabaseStartupState> = _startupState.asStateFlow()

    private val _recoveryUiState = MutableStateFlow(DatabaseRecoveryUiState())
    val recoveryUiState: StateFlow<DatabaseRecoveryUiState> = _recoveryUiState.asStateFlow()

    init {
        retryDatabaseInitialization(showCheckingState = false)
    }

    private fun isEn(): Boolean = themeAppearanceState.value.languageCode == "en"
    private fun m(ar: String, en: String): String = if (isEn()) en else ar

    fun clearFeedbackMessages() {
        _recoveryUiState.value = _recoveryUiState.value.copy(
            statusMessage = null,
            operationError = null
        )
    }

    fun reportOperationError(message: String) {
        _recoveryUiState.value = _recoveryUiState.value.copy(
            operationError = message
        )
    }

    fun retryDatabaseInitialization(showCheckingState: Boolean = true) {
        if (!operationLock.compareAndSet(false, true)) return
        if (showCheckingState) {
            _startupState.value = DatabaseStartupState.Checking
        }
        _recoveryUiState.value = _recoveryUiState.value.copy(
            isBusy = true,
            busyMessageAr = "جاري التحقق من سلامة قاعدة البيانات...",
            busyMessageEn = "Verifying database integrity...",
            statusMessage = null,
            operationError = null
        )
        viewModelScope.launch {
            val appContext = getApplication<Application>()
            try {
                withContext(Dispatchers.IO) {
                    if (AppDatabase.hasPendingRestoreTransaction(appContext)) {
                        resolveInterruptedRestoreTransaction(appContext)
                    }
                    AppDatabase.initializeAndVerify(appContext)
                }
                clearPendingRestoreArtifacts()
                _recoveryUiState.value = DatabaseRecoveryUiState()
                _startupState.value = DatabaseStartupState.Ready
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                val diagnostics = withContext(Dispatchers.IO) {
                    AppDatabase.inspectRecoveryDiagnostics(appContext, t)
                }
                _startupState.value = DatabaseStartupState.Failed(diagnostics)
                _recoveryUiState.value = _recoveryUiState.value.copy(
                    isBusy = false,
                    busyMessageAr = "",
                    busyMessageEn = "",
                    operationError = if (t is InterruptedRestoreResolvedException) t.message else _recoveryUiState.value.operationError
                )
            } finally {
                if (_recoveryUiState.value.isBusy) {
                    _recoveryUiState.value = _recoveryUiState.value.copy(
                        isBusy = false,
                        busyMessageAr = "",
                        busyMessageEn = ""
                    )
                }
                operationLock.set(false)
            }
        }
    }

    private class InterruptedRestoreResolvedException(message: String) : IllegalStateException(message)

    private suspend fun resolveInterruptedRestoreTransaction(appContext: Application) {
        val journal = AppDatabase.readRestoreTransactionJournal(appContext)
            ?: error("Pending restore transaction marker was present but unreadable.")
        val rollingBackJournal = journal.copy(phase = AppDatabase.RestoreTxPhase.ROLLING_BACK)
        AppDatabase.writeRestoreTransactionJournal(appContext, rollingBackJournal)

        crashRecoveryRollbackHook?.invoke(journal.phase)

        withContext(NonCancellable) {
            if (journal.previousSettingsSnapshotPath.isNotBlank()) {
                val snapshotFile = File(journal.previousSettingsSnapshotPath)
                if (!snapshotFile.exists() || !snapshotFile.isFile || snapshotFile.length() <= 0L) {
                    throw IllegalStateException("Persisted pre-restore settings snapshot is missing: ${snapshotFile.name}")
                }
                val prevSettings = SettingsDataStore.decodeSettingsSnapshotJson(snapshotFile.readText(Charsets.UTF_8))
                settingsStore.restoreFromBackupAtomically(prevSettings, prevSettings.lastBackupMillis)
            }

            if (journal.liveBatchDirPath.isNotBlank()) {
                val liveBatchDir = File(journal.liveBatchDirPath)
                if (liveBatchDir.exists()) {
                    liveBatchDir.deleteRecursively()
                }
                if (liveBatchDir.exists()) {
                    throw IllegalStateException("Failed removing interrupted restore attachment directory: ${liveBatchDir.name}")
                }
            }

            val archiveDir = File(journal.archiveDirPath)
            AppDatabase.rollbackPromotedRecoveryDatabase(appContext, archiveDir)
            // Keep archiveDir intact; only clear the active pending journal after ALL rollback steps succeed.
            AppDatabase.clearRestoreTransactionJournal(appContext)
        }

        val archiveName = File(journal.archiveDirPath).name
        throw InterruptedRestoreResolvedException(
            m(
                "تم اكتشاف معاملة استعادة سابقة غير مكتملة والتراجع عنها بأمان إلى الحالة المحفوظة (${archiveName}). أعد المحاولة للتحقق وفتح قاعدة البيانات.",
                "Interrupted backup restore transaction was detected and safely rolled back to archived state (${archiveName}). Retry verification to open the database."
            )
        )
    }

    fun exportPreservedDatabaseToUri(uri: Uri, preferStaging: Boolean = true) {
        if (!operationLock.compareAndSet(false, true)) return
        val appContext = getApplication<Application>()
        _recoveryUiState.value = _recoveryUiState.value.copy(
            isBusy = true,
            busyMessageAr = "جاري تجهيز وتصدير النسخة المحفوظة...",
            busyMessageEn = "Preparing and exporting preserved snapshot...",
            statusMessage = null,
            operationError = null
        )
        viewModelScope.launch {
            var tempExportCopy: File? = null
            try {
                val exportedBytes = withContext(Dispatchers.IO) {
                    val sourceFile = resolvePreservedSourceFile(appContext, preferStaging, forShare = false)
                    val exportDir = File(appContext.cacheDir, "recovery_exports").apply { mkdirs() }
                    tempExportCopy = File(
                        exportDir,
                        "tmp_export_${System.currentTimeMillis()}_${System.nanoTime()}.db"
                    )
                    val consistentCopy = AppDatabase.createConsistentDatabaseExportCopy(
                        sourceFile = sourceFile,
                        destFile = tempExportCopy!!
                    )
                    appContext.contentResolver.openOutputStream(uri)?.use { out ->
                        FileInputStream(consistentCopy).use { input ->
                            input.copyTo(out)
                        }
                        out.flush()
                    } ?: error(m("تعذر فتح وجهة الحفظ المحددة.", "Unable to open selected export destination."))
                    consistentCopy.length()
                }
                val sizeKb = ((exportedBytes + 1023L) / 1024L).coerceAtLeast(1L)
                _recoveryUiState.value = _recoveryUiState.value.copy(
                    isBusy = false,
                    busyMessageAr = "",
                    busyMessageEn = "",
                    statusMessage = m(
                        "تم تصدير النسخة المحفوظة بنجاح (${sizeKb} كيلوبايت) مع بقاء النسخة داخل التطبيق دون حذف.",
                        "Preserved snapshot exported successfully (${sizeKb} KB). Original recovery files remain untouched."
                    )
                )
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                _recoveryUiState.value = _recoveryUiState.value.copy(
                    isBusy = false,
                    busyMessageAr = "",
                    busyMessageEn = "",
                    operationError = m(
                        "فشل تصدير النسخة المحفوظة: ${t.message ?: t::class.java.simpleName}",
                        "Failed exporting preserved snapshot: ${t.message ?: t::class.java.simpleName}"
                    )
                )
            } finally {
                tempExportCopy?.delete()
                operationLock.set(false)
            }
        }
    }

    suspend fun prepareStagingShareCopy(preferStaging: Boolean = true): Result<File> {
        if (!operationLock.compareAndSet(false, true)) {
            return Result.failure(
                IllegalStateException(
                    m(
                        "يوجد إجراء استرداد أو مشاركة قيد التنفيذ حالياً، يُرجى الانتظار.",
                        "Another recovery or share operation is already in progress."
                    )
                )
            )
        }
        val appContext = getApplication<Application>()
        _recoveryUiState.value = _recoveryUiState.value.copy(
            isBusy = true,
            busyMessageAr = "جاري تجهيز نسخة مستقلة للمشاركة...",
            busyMessageEn = "Preparing self-contained copy for sharing...",
            statusMessage = null,
            operationError = null
        )
        return try {
            val shareFile = withContext(Dispatchers.IO) {
                val sourceFile = resolvePreservedSourceFile(appContext, preferStaging, forShare = true)
                val exportDir = File(appContext.cacheDir, "recovery_exports").apply { mkdirs() }
                pruneStaleShareExports(exportDir)
                val prefix = if (preferStaging) "aqarplus_staging" else "aqarplus_original_db"
                val copyFile = File(
                    exportDir,
                    "${prefix}_${System.currentTimeMillis()}_${System.nanoTime()}.db"
                )
                AppDatabase.createConsistentDatabaseExportCopy(sourceFile, copyFile)
            }
            _recoveryUiState.value = _recoveryUiState.value.copy(
                isBusy = false,
                busyMessageAr = "",
                busyMessageEn = ""
            )
            Result.success(shareFile)
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            val errMsg = t.message ?: t::class.java.simpleName
            _recoveryUiState.value = _recoveryUiState.value.copy(
                isBusy = false,
                busyMessageAr = "",
                busyMessageEn = "",
                operationError = errMsg
            )
            Result.failure(t)
        } finally {
            operationLock.set(false)
        }
    }

    private fun resolvePreservedSourceFile(
        appContext: Application,
        preferStaging: Boolean,
        forShare: Boolean
    ): File {
        return if (preferStaging) {
            AppDatabase.getPreservedStagingFileIfExists(appContext)
                ?: error(
                    if (forShare) {
                        m("لا توجد نسخة staging محفوظة للمشاركة.", "No preserved staging snapshot found to share.")
                    } else {
                        m("لا توجد نسخة staging محفوظة لتصديرها.", "No preserved staging snapshot found to export.")
                    }
                )
        } else {
            AppDatabase.getPreservedLiveDatabaseFileIfExists(appContext)
                ?: error(
                    if (forShare) {
                        m("لا توجد نسخة قاعدة بيانات أصلية محفوظة للمشاركة.", "No preserved original database found to share.")
                    } else {
                        m("لا توجد نسخة قاعدة بيانات أصلية محفوظة لتصديرها.", "No preserved original database found to export.")
                    }
                )
        }
    }

    private fun pruneStaleShareExports(exportDir: File) {
        val cutoffMillis = System.currentTimeMillis() - SHARE_FILE_RETENTION_MILLIS
        exportDir.listFiles()?.forEach { file ->
            if (file.isFile && file.name.startsWith("aqarplus_") && file.lastModified() < cutoffMillis) {
                file.delete()
            }
        }
    }

    fun beginRestoreFromUri(uri: Uri) {
        if (!operationLock.compareAndSet(false, true)) return
        val appContext = getApplication<Application>()
        clearPendingRestoreArtifacts()
        _recoveryUiState.value = _recoveryUiState.value.copy(
            isBusy = true,
            busyMessageAr = "جاري قراءة وفحص ملف النسخة الاحتياطية...",
            busyMessageEn = "Reading and inspecting backup file...",
            statusMessage = null,
            operationError = null,
            pendingPassphrasePrompt = false,
            pendingRestoreInspection = null
        )
        viewModelScope.launch {
            var tempFile: File? = null
            var keepTempForFlow = false
            try {
                tempFile = withContext(Dispatchers.IO) {
                    val stagingDir = File(appContext.cacheDir, "recovery_restore_staging").apply { mkdirs() }
                    val target = File(stagingDir, "recovery_restore_${System.currentTimeMillis()}.bak")
                    appContext.contentResolver.openInputStream(uri)?.use { input ->
                        target.outputStream().buffered(16 * 1024).use { out ->
                            input.copyTo(out)
                        }
                    } ?: error(m("تعذر قراءة ملف النسخة الاحتياطية المحدد.", "Cannot read selected backup file."))
                    if (target.length() <= 0L) {
                        error(m("ملف النسخة الاحتياطية فارغ.", "Selected backup file is empty."))
                    }
                    target
                }

                val archiveInspection = withContext(Dispatchers.IO) {
                    BackupManager.inspectBackupFile(tempFile, passphrase = null)
                }
                pendingRestoreTempFile = tempFile
                pendingRestorePassphrase = null
                keepTempForFlow = true
                _recoveryUiState.value = _recoveryUiState.value.copy(
                    isBusy = false,
                    busyMessageAr = "",
                    busyMessageEn = "",
                    pendingPassphrasePrompt = false,
                    pendingRestoreInspection = archiveInspection.inspection
                )
            } catch (_: BackupPassphraseRequiredException) {
                pendingRestoreTempFile = tempFile
                pendingRestorePassphrase = null
                keepTempForFlow = true
                _recoveryUiState.value = _recoveryUiState.value.copy(
                    isBusy = false,
                    busyMessageAr = "",
                    busyMessageEn = "",
                    pendingPassphrasePrompt = true,
                    pendingRestoreInspection = null
                )
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                _recoveryUiState.value = _recoveryUiState.value.copy(
                    isBusy = false,
                    busyMessageAr = "",
                    busyMessageEn = "",
                    operationError = buildBackupInspectionErrorMessage(t)
                )
            } finally {
                if (!keepTempForFlow) {
                    tempFile?.delete()
                }
                operationLock.set(false)
            }
        }
    }

    fun submitRestorePassphrase(passphrase: String) {
        if (!operationLock.compareAndSet(false, true)) return
        val tempFile = pendingRestoreTempFile ?: run {
            _recoveryUiState.value = _recoveryUiState.value.copy(pendingPassphrasePrompt = false)
            operationLock.set(false)
            return
        }
        _recoveryUiState.value = _recoveryUiState.value.copy(
            isBusy = true,
            busyMessageAr = "جاري فك تشفير وفحص النسخة الاحتياطية...",
            busyMessageEn = "Decrypting and inspecting backup...",
            operationError = null
        )
        viewModelScope.launch {
            try {
                val archiveInspection = withContext(Dispatchers.IO) {
                    BackupManager.inspectBackupFile(tempFile, passphrase = passphrase)
                }
                pendingRestorePassphrase = passphrase
                _recoveryUiState.value = _recoveryUiState.value.copy(
                    isBusy = false,
                    busyMessageAr = "",
                    busyMessageEn = "",
                    pendingPassphrasePrompt = false,
                    pendingRestoreInspection = archiveInspection.inspection
                )
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                _recoveryUiState.value = _recoveryUiState.value.copy(
                    isBusy = false,
                    busyMessageAr = "",
                    busyMessageEn = "",
                    pendingPassphrasePrompt = t is BackupPassphraseRequiredException || t is BackupInvalidPassphraseOrCorruptException,
                    operationError = buildBackupInspectionErrorMessage(t)
                )
            } finally {
                operationLock.set(false)
            }
        }
    }

    fun confirmPendingRestore() {
        if (!operationLock.compareAndSet(false, true)) return
        val tempFile = pendingRestoreTempFile ?: run {
            _recoveryUiState.value = _recoveryUiState.value.copy(pendingRestoreInspection = null)
            operationLock.set(false)
            return
        }
        val passphrase = pendingRestorePassphrase
        pendingRestoreTempFile = null
        pendingRestorePassphrase = null
        val appContext = getApplication<Application>()

        _recoveryUiState.value = _recoveryUiState.value.copy(
            isBusy = true,
            busyMessageAr = "جاري التحقق من النسخة الاحتياطية وبناء قاعدة بيانات سليمة...",
            busyMessageEn = "Verifying backup and rebuilding a clean database...",
            pendingRestoreInspection = null,
            pendingPassphrasePrompt = false,
            statusMessage = null,
            operationError = null
        )

        activeRestoreJobForTest = viewModelScope.launch {
            val tempRestoreDbName = "${AppDatabase.DATABASE_NAME}_recovery_restore_temp.db"
            val isolatedWorkspace = File(
                appContext.cacheDir,
                "recovery_restore_staging/extracted_${System.currentTimeMillis()}_${System.nanoTime()}"
            )
            try {
                withContext(Dispatchers.IO) {
                    // Stage 0: Require a reliable pre-restore settings snapshot BEFORE touching any DB, archive, or attachment files.
                    val previousSettingsSnapshot = settingsStore.readReliableSettingsSnapshot()

                    isolatedWorkspace.mkdirs()

                    // Stage 1: Extract & verify backup contents in an isolated staging workspace (never touching live filesDir or SettingsDataStore).
                    val stagedSnapshot = BackupManager.readBackupArchiveFromFile(
                        file = tempFile,
                        targetFilesDir = isolatedWorkspace,
                        passphrase = passphrase
                    )
                    val isolatedBatchDir = File(isolatedWorkspace, "restored_backup_files")
                        .listFiles()
                        ?.firstOrNull { it.isDirectory }

                    BackupManager.verifyRestoredSnapshotAttachments(
                        snapshot = stagedSnapshot,
                        expectedBatchDir = isolatedBatchDir
                    )

                    val hasExtractedFiles = isolatedBatchDir?.walkTopDown()?.any { it.isFile } == true
                    val finalLiveBatchDir = if (hasExtractedFiles && isolatedBatchDir != null) {
                        File(appContext.filesDir, "restored_backup_files/${isolatedBatchDir.name}")
                    } else {
                        null
                    }
                    val preparedLiveSnapshot = if (hasExtractedFiles && isolatedBatchDir != null && finalLiveBatchDir != null) {
                        BackupManager.rebaseSnapshotBatchDirectory(
                            snapshot = stagedSnapshot,
                            fromBatchDir = isolatedBatchDir,
                            toBatchDir = finalLiveBatchDir
                        )
                    } else {
                        stagedSnapshot
                    }

                    // Stage 2: Build & strictly verify temp database WITHOUT modifying live SettingsDataStore.
                    AppDatabase.closeAndClearCacheForRecovery()
                    appContext.deleteDatabase(tempRestoreDbName)

                    val tempDb = Room.databaseBuilder(
                        appContext,
                        AppDatabase::class.java,
                        tempRestoreDbName
                    )
                        .addCallback(AppDatabase.V14_INTEGRITY_CALLBACK)
                        .build()

                    try {
                        PropertyRepository(appContext, tempDb, settingsStore).restoreBackupSnapshot(
                            snapshot = preparedLiveSnapshot,
                            applySettingsToDataStore = false
                        )
                    } finally {
                        runCatching { tempDb.close() }
                    }

                    val tempDbFile = appContext.getDatabasePath(tempRestoreDbName)
                    SQLiteDatabase.openDatabase(
                        tempDbFile.path,
                        null,
                        SQLiteDatabase.OPEN_READWRITE
                    ).use { raw ->
                        raw.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { it.moveToFirst() }
                        raw.rawQuery("PRAGMA journal_mode=DELETE", null).use { it.moveToFirst() }
                        raw.rawQuery("PRAGMA foreign_key_check", null).use { c ->
                            if (c.moveToFirst()) {
                                throw IllegalStateException("Restored backup failed foreign_key_check on ${c.getString(0)}.")
                            }
                        }
                        raw.rawQuery("PRAGMA integrity_check", null).use { c ->
                            if (!c.moveToFirst() || !c.getString(0).equals("ok", ignoreCase = true) || c.moveToNext()) {
                                throw IllegalStateException("Restored backup failed PRAGMA integrity_check.")
                            }
                        }
                    }
                    File("${tempDbFile.path}-wal").delete()
                    File("${tempDbFile.path}-shm").delete()
                    File("${tempDbFile.path}-journal").delete()

                    // Stage 3: Prepare durable archive + persisted pre-restore settings snapshot + Transaction Journal
                    // BEFORE promoting live DB or mutating live files/SettingsDataStore.
                    val archiveDir = AppDatabase.prepareRecoveryArchiveDirectory(appContext)
                    val settingsSnapshotFile = writePersistedSettingsSnapshot(archiveDir, previousSettingsSnapshot)
                    val txId = "restore_${System.currentTimeMillis()}_${System.nanoTime()}"
                    var journal = AppDatabase.RestoreTransactionJournal(
                        txId = txId,
                        phase = AppDatabase.RestoreTxPhase.PROMOTING_DB,
                        archiveDirPath = archiveDir.absolutePath,
                        liveBatchDirPath = finalLiveBatchDir?.absolutePath.orEmpty(),
                        previousSettingsSnapshotPath = settingsSnapshotFile.absolutePath
                    )
                    AppDatabase.writeRestoreTransactionJournal(appContext, journal)

                    var settingsMutationAttempted = false
                    try {
                        AppDatabase.promoteVerifiedRecoveryDatabase(
                            context = appContext,
                            verifiedSourceDbFile = tempDbFile,
                            preparedArchiveDir = archiveDir
                        )
                        journal = journal.copy(phase = AppDatabase.RestoreTxPhase.DB_PROMOTED)
                        AppDatabase.writeRestoreTransactionJournal(appContext, journal)
                        if (stopAfterJournalPhaseForCrashTest == AppDatabase.RestoreTxPhase.DB_PROMOTED) {
                            AppDatabase.closeAndClearCacheForRecovery()
                            throw SimulatedProcessCrashForTest()
                        }
                        afterDbPromotedHook?.invoke()
                        ensureActive()

                        if (hasExtractedFiles && isolatedBatchDir != null && finalLiveBatchDir != null) {
                            promoteIsolatedAttachments(isolatedBatchDir, finalLiveBatchDir)
                            journal = journal.copy(phase = AppDatabase.RestoreTxPhase.ATTACHMENTS_PROMOTED)
                            AppDatabase.writeRestoreTransactionJournal(appContext, journal)
                            if (stopAfterJournalPhaseForCrashTest == AppDatabase.RestoreTxPhase.ATTACHMENTS_PROMOTED) {
                                AppDatabase.closeAndClearCacheForRecovery()
                                throw SimulatedProcessCrashForTest()
                            }
                            afterAttachmentsPromotedHook?.invoke()
                            ensureActive()
                        }

                        AppDatabase.initializeAndVerifyDuringRestoreTransaction(appContext)
                        journal = journal.copy(phase = AppDatabase.RestoreTxPhase.DB_VERIFIED)
                        AppDatabase.writeRestoreTransactionJournal(appContext, journal)
                        if (stopAfterJournalPhaseForCrashTest == AppDatabase.RestoreTxPhase.DB_VERIFIED) {
                            AppDatabase.closeAndClearCacheForRecovery()
                            throw SimulatedProcessCrashForTest()
                        }
                        postPromotionCommitHook?.invoke()
                        ensureActive()

                        val commitMillis = System.currentTimeMillis()
                        settingsMutationAttempted = true
                        val restoreAtomicAction = restoreSettingsAtomicallyOverride
                        if (restoreAtomicAction != null) {
                            restoreAtomicAction.invoke(settingsStore, preparedLiveSnapshot.settings, commitMillis)
                        } else {
                            settingsStore.restoreFromBackupAtomically(preparedLiveSnapshot.settings, commitMillis)
                        }
                        journal = journal.copy(phase = AppDatabase.RestoreTxPhase.SETTINGS_COMMITTED)
                        AppDatabase.writeRestoreTransactionJournal(appContext, journal)
                        if (stopAfterJournalPhaseForCrashTest == AppDatabase.RestoreTxPhase.SETTINGS_COMMITTED) {
                            AppDatabase.closeAndClearCacheForRecovery()
                            throw SimulatedProcessCrashForTest()
                        }
                        afterSettingsCommittedHook?.invoke()
                        ensureActive()

                        // Clear pending journal ONLY after all transaction stages completed & verified; keep archiveDir intact.
                        AppDatabase.clearRestoreTransactionJournal(appContext)
                    } catch (postErr: Throwable) {
                        if (postErr is SimulatedProcessCrashForTest) {
                            throw postErr
                        }
                        val rollbackFailure = withContext(NonCancellable) {
                            runCatching {
                                AppDatabase.writeRestoreTransactionJournal(
                                    appContext,
                                    journal.copy(phase = AppDatabase.RestoreTxPhase.ROLLING_BACK)
                                )
                            }
                            var settingsRollbackError: Throwable? = null
                            if (settingsMutationAttempted) {
                                val restorePrevResult = runCatching {
                                    settingsStore.restoreFromBackupAtomically(
                                        previousSettingsSnapshot,
                                        previousSettingsSnapshot.lastBackupMillis
                                    )
                                }
                                if (restorePrevResult.isFailure) {
                                    settingsRollbackError = restorePrevResult.exceptionOrNull()
                                }
                            }
                            val attachmentsRollbackResult = runCatching {
                                if (finalLiveBatchDir != null) {
                                    finalLiveBatchDir.deleteRecursively()
                                    if (finalLiveBatchDir.exists()) {
                                        throw IllegalStateException("Failed removing promoted attachment directory: ${finalLiveBatchDir.name}")
                                    }
                                }
                            }
                            val dbRollbackResult = runCatching {
                                AppDatabase.rollbackPromotedRecoveryDatabase(appContext, archiveDir)
                            }
                            if (settingsRollbackError == null &&
                                attachmentsRollbackResult.isSuccess &&
                                dbRollbackResult.isSuccess
                            ) {
                                // Only clear the pending journal when ALL rollback steps succeeded; archiveDir remains preserved.
                                runCatching { AppDatabase.clearRestoreTransactionJournal(appContext) }
                                null
                            } else {
                                settingsRollbackError
                                    ?: attachmentsRollbackResult.exceptionOrNull()
                                    ?: dbRollbackResult.exceptionOrNull()
                            }
                        }
                        if (postErr is CancellationException) {
                            throw postErr
                        }
                        if (rollbackFailure == null) {
                            throw IllegalStateException(
                                m(
                                    "تعذر إكمال تحديث المرفقات أو الإعدادات بعد الترقية، وتم التراجع واستعادة وضع الاسترداد السابق من الأرشيف (${archiveDir.name}).",
                                    "Post-promotion commit failed; rolled back cleanly to archived recovery state (${archiveDir.name})."
                                ),
                                postErr
                            )
                        } else {
                            postErr.addSuppressed(rollbackFailure)
                            throw IllegalStateException(
                                m(
                                    "تعذر إكمال التراجع بعد فشل الاستعادة، وتظل معاملة الاسترداد والأرشيف محفوظة داخل (${archiveDir.name}).",
                                    "Rollback after failed restore did not finish cleanly; pending journal and recovery artifacts remain preserved in (${archiveDir.name})."
                                ),
                                postErr
                            )
                        }
                    }
                }

                _recoveryUiState.value = DatabaseRecoveryUiState()
                _startupState.value = DatabaseStartupState.Ready
            } catch (_: SimulatedProcessCrashForTest) {
                // Intentionally leave on-disk journal/DB/attachments/settings in simulated crash state for restart recovery tests.
            } catch (t: Throwable) {
                if (t is CancellationException) {
                    _recoveryUiState.value = _recoveryUiState.value.copy(
                        isBusy = false,
                        busyMessageAr = "",
                        busyMessageEn = ""
                    )
                    throw t
                }
                val previousDiagnostics = (_startupState.value as? DatabaseStartupState.Failed)?.diagnostics
                val refreshed = withContext(Dispatchers.IO) {
                    AppDatabase.inspectRecoveryDiagnostics(appContext, t)
                }
                val mergedDiagnostics = if (previousDiagnostics != null) {
                    refreshed.copy(failureMessage = previousDiagnostics.failureMessage)
                } else {
                    refreshed
                }
                _startupState.value = DatabaseStartupState.Failed(mergedDiagnostics)
                _recoveryUiState.value = _recoveryUiState.value.copy(
                    isBusy = false,
                    busyMessageAr = "",
                    busyMessageEn = "",
                    operationError = buildBackupInspectionErrorMessage(t)
                )
            } finally {
                tempFile.delete()
                isolatedWorkspace.deleteRecursively()
                runCatching { appContext.deleteDatabase(tempRestoreDbName) }
                if (_recoveryUiState.value.isBusy) {
                    _recoveryUiState.value = _recoveryUiState.value.copy(
                        isBusy = false,
                        busyMessageAr = "",
                        busyMessageEn = ""
                    )
                }
                operationLock.set(false)
            }
        }
    }

    private fun writePersistedSettingsSnapshot(archiveDir: File, settings: CompanySettings): File {
        val target = File(archiveDir, "previous_settings_snapshot.json")
        val tmp = File(archiveDir, "previous_settings_snapshot.json.tmp")
        val payload = SettingsDataStore.encodeSettingsSnapshotJson(settings).toByteArray(Charsets.UTF_8)
        FileOutputStream(tmp).use { out ->
            out.write(payload)
            out.fd.sync()
        }
        if (target.exists()) {
            target.delete()
        }
        if (!tmp.renameTo(target)) {
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
        }
        return target
    }

    private fun promoteIsolatedAttachments(isolatedBatchDir: File, finalLiveBatchDir: File) {
        finalLiveBatchDir.mkdirs()
        val isolatedCanonical = runCatching { isolatedBatchDir.canonicalPath }.getOrDefault(isolatedBatchDir.absolutePath)
        isolatedBatchDir.walkTopDown()
            .filter { it.isFile }
            .forEach { src ->
                val srcCanonical = runCatching { src.canonicalPath }.getOrDefault(src.absolutePath)
                val rel = srcCanonical.removePrefix(isolatedCanonical).trimStart(File.separatorChar)
                val dest = File(finalLiveBatchDir, rel)
                dest.parentFile?.mkdirs()
                src.copyTo(dest, overwrite = true)
                if (!dest.exists() || !dest.isFile || !dest.canRead() || dest.length() != src.length()) {
                    throw IllegalStateException("Failed verifying promoted attachment file: ${dest.name}")
                }
            }
    }

    fun cancelPendingRestore() {
        if (operationLock.get()) return
        clearPendingRestoreArtifacts()
        _recoveryUiState.value = _recoveryUiState.value.copy(
            pendingPassphrasePrompt = false,
            pendingRestoreInspection = null,
            operationError = null
        )
    }

    private fun clearPendingRestoreArtifacts() {
        pendingRestoreTempFile?.delete()
        pendingRestoreTempFile = null
        pendingRestorePassphrase = null
    }

    private fun buildBackupInspectionErrorMessage(t: Throwable): String {
        return when (t) {
            is BackupInvalidPassphraseOrCorruptException -> m(
                "كلمة المرور غير صحيحة أو ملف النسخة المشفر تالف. بقيت ملفات الاسترداد كما هي.",
                "Incorrect passphrase or corrupted encrypted backup. Existing recovery files remain untouched."
            )
            else -> m(
                "تعذرت استعادة النسخة الاحتياطية وبقيت ملفاتك المحفوظة دون أي تغيير: ${t.message ?: t::class.java.simpleName}",
                "Backup restore failed; existing files remain untouched: ${t.message ?: t::class.java.simpleName}"
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        clearPendingRestoreArtifacts()
        postPromotionCommitHook = null
        afterDbPromotedHook = null
        afterAttachmentsPromotedHook = null
        afterSettingsCommittedHook = null
        crashRecoveryRollbackHook = null
        stopAfterJournalPhaseForCrashTest = null
        restoreSettingsAtomicallyOverride = null
        activeRestoreJobForTest = null
    }

    companion object {
        private const val SHARE_FILE_RETENTION_MILLIS = 24L * 60L * 60L * 1000L
    }
}
