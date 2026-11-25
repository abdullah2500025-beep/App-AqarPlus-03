package com.example.migration.mstodo

import android.app.Activity
import android.content.Context
import com.example.data.local.AppDatabase
import com.example.data.local.ImportBatchEntity
import com.example.data.local.PaymentCycle
import com.example.data.local.PropertyEntity
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.data.local.UnitPersonRole
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient

data class MsToDoUiState(
    val stage: MsToDoMigrationStage = MsToDoMigrationStage.CONNECT,
    val isBusy: Boolean = false,
    val isSignedIn: Boolean = false,
    val isClientConfigured: Boolean = false,
    val isUsingEnvironmentClientId: Boolean = false,
    val customClientIdInput: String = "",
    val accountEmail: String = "",
    val accountName: String = "",
    val statusMessage: String = "",
    val errorMessage: String? = null,
    val activeBatchId: Long = 0L,
    val resumableBatch: ImportBatchEntity? = null,
    val preview: MsToDoPreviewState = MsToDoPreviewState(),
    val progress: MsToDoImportProgress = MsToDoImportProgress(),
    val report: MsToDoImportReport? = null,
    val auditReport: ExistingDuplicateAuditReport? = null,
    val isAuditScanning: Boolean = false,
    val auditMessage: String? = null,
    val diagnostics: List<MsToDoDiagnosticEntry> = emptyList()
)

class MsToDoImportCoordinator(
    private val context: Context,
    private val database: AppDatabase,
    private val scope: CoroutineScope,
    httpClient: OkHttpClient = OkHttpClient(),
    authBackend: MsalAuthBackend = AndroidMsalAuthBackend(context.applicationContext),
    private val languageProvider: () -> String = { "ar" },
    private val existingDataProvider: () -> Triple<List<PropertyEntity>, List<UnitEntity>, List<TenantEntity>>
) {
    val tokenStore = MicrosoftTokenStore(context)
    val oauthManager = MicrosoftOAuthManager(
        context = context,
        tokenStore = tokenStore,
        authBackend = authBackend
    )
    val graphClient = OkHttpMicrosoftGraphClient(tokenStore, oauthManager, httpClient)
    private val importRepository = MicrosoftToDoImportRepository(context, database, graphClient)

    private val _state = MutableStateFlow(MsToDoUiState())
    val state: StateFlow<MsToDoUiState> = _state.asStateFlow()

    init {
        refreshSessionStatus()
    }

    private fun isEnglish(): Boolean = languageProvider().equals("en", ignoreCase = true)

    private fun appendDiagnostic(
        level: String,
        code: String,
        summaryAr: String,
        summaryEn: String
    ) {
        val entry = MsToDoDiagnosticEntry(
            timestampMillis = System.currentTimeMillis(),
            level = level,
            code = code,
            summaryAr = summaryAr,
            summaryEn = summaryEn
        )
        _state.update { current ->
            current.copy(diagnostics = (listOf(entry) + current.diagnostics).take(40))
        }
    }

    fun refreshSessionStatus() {
        val session = tokenStore.loadSession()
        val storedCustomId = tokenStore.loadCustomClientId()
        val configured = oauthManager.isClientConfigured()
        val envBound = oauthManager.isUsingEnvironmentClientId()
        _state.update {
            it.copy(
                isSignedIn = session != null,
                isClientConfigured = configured,
                isUsingEnvironmentClientId = envBound,
                customClientIdInput = storedCustomId,
                accountEmail = session?.accountEmail.orEmpty(),
                accountName = session?.accountName.orEmpty()
            )
        }
        appendDiagnostic(
            level = "INFO",
            code = "CONFIG_CHECK",
            summaryAr = "حالة تهيئة الربط: مهيأ=$configured • من البيئة=$envBound • الصلاحيات: User.Read, Tasks.Read",
            summaryEn = "Auth config: configured=$configured, env=$envBound, scopes=User.Read Tasks.Read, redirect=${MicrosoftOAuthManager.REDIRECT_URI}"
        )
        scope.launch {
            val resumable = runCatching { importRepository.getLatestInProgressBatch() }.getOrNull()
            val audit = runCatching { importRepository.scanExistingDataAudit() }.getOrNull()
            _state.update { it.copy(resumableBatch = resumable, auditReport = audit) }
            if (session == null || session.isExpiredOrNearExpiry) {
                val synced = runCatching { oauthManager.syncAccountStatus() }.getOrNull()
                if (synced != null) {
                    _state.update {
                        it.copy(
                            isSignedIn = true,
                            accountEmail = synced.accountEmail,
                            accountName = synced.accountName
                        )
                    }
                }
            }
        }
    }

    fun updateCustomClientId(clientId: String) {
        oauthManager.saveCustomClientId(clientId)
        _state.update {
            it.copy(
                customClientIdInput = clientId.trim(),
                isClientConfigured = oauthManager.isClientConfigured(),
                isUsingEnvironmentClientId = oauthManager.isUsingEnvironmentClientId(),
                errorMessage = null
            )
        }
    }

    fun signInWithMicrosoft(activity: Activity?, overrideClientId: String = "") {
        if (_state.value.isBusy) return
        if (!oauthManager.isClientConfigured(overrideClientId)) {
            appendDiagnostic(
                level = "ERROR",
                code = "CLIENT_ID_MISSING",
                summaryAr = "لم يتم العثور على معرّف تطبيق Microsoft في إعدادات البناء.",
                summaryEn = "MICROSOFT_CLIENT_ID is not configured in BuildConfig or MSAL config."
            )
            _state.update {
                it.copy(
                    errorMessage = if (isEnglish()) {
                        "Microsoft integration is currently unavailable in this build. Contact support or check developer diagnostics."
                    } else {
                        "تعذر تفعيل الربط مع Microsoft في هذه النسخة حالياً؛ يرجى التحقق من سجل تشخيص المطور."
                    }
                )
            }
            return
        }
        if (activity == null) {
            _state.update {
                it.copy(
                    errorMessage = if (isEnglish()) {
                        "Unable to open Microsoft sign-in from the current screen context."
                    } else {
                        "تعذر فتح نافذة تسجيل الدخول من السياق الحالي للتطبيق."
                    }
                )
            }
            return
        }
        scope.launch {
            _state.update {
                it.copy(
                    isBusy = true,
                    errorMessage = null,
                    statusMessage = if (isEnglish()) {
                        "Opening Microsoft sign-in..."
                    } else {
                        "جاري فتح شاشة تسجيل الدخول..."
                    }
                )
            }
            when (val res = oauthManager.signIn(activity, overrideClientId)) {
                is OAuthExchangeResult.Error -> {
                    val diagSuffix = if (res.diagnosticDetail.isNotBlank()) " [${res.diagnosticDetail}]" else ""
                    appendDiagnostic("ERROR", "SIGNIN_FAILED", "${res.messageAr}$diagSuffix", "${res.messageEn}$diagSuffix")
                    _state.update {
                        it.copy(
                            isBusy = false,
                            stage = MsToDoMigrationStage.CONNECT,
                            errorMessage = if (isEnglish()) res.messageEn else res.messageAr
                        )
                    }
                }
                is OAuthExchangeResult.Success -> {
                    appendDiagnostic(
                        "INFO",
                        "SIGNIN_OK",
                        "تم تسجيل الدخول بنجاح للحساب: ${res.session.accountEmail}",
                        "Signed in cleanly for ${res.session.accountEmail}"
                    )
                    _state.update {
                        it.copy(
                            isSignedIn = true,
                            accountEmail = res.session.accountEmail,
                            accountName = res.session.accountName
                        )
                    }
                    fetchAndAnalyzeInternal()
                }
            }
        }
    }

    fun fetchAndAnalyze() {
        if (_state.value.isBusy) return
        scope.launch {
            fetchAndAnalyzeInternal()
        }
    }

    private suspend fun fetchAndAnalyzeInternal() {
        val isEn = isEnglish()
        _state.update {
            it.copy(
                isBusy = true,
                errorMessage = null,
                stage = MsToDoMigrationStage.FETCHING_ANALYZING,
                statusMessage = if (isEn) {
                    "Fetching lists and tasks from Microsoft To Do..."
                } else {
                    "جاري جلب القوائم والمهام من Microsoft To Do..."
                }
            )
        }
        try {
            val (props, units, tenants) = existingDataProvider()
            val (batch, preview) = importRepository.fetchAndBuildPreview(
                existingProperties = props,
                existingUnits = units,
                existingTenants = tenants,
                onStatusMessage = { label ->
                    _state.update {
                        it.copy(
                            statusMessage = if (isEn) {
                                "Reading and analyzing: $label"
                            } else {
                                "جاري قراءة وتحليل: $label"
                            }
                        )
                    }
                }
            )
            appendDiagnostic(
                level = "INFO",
                code = "FETCH_OK",
                summaryAr = "تم تحليل ${preview.discoveredListsCount} قوائم و${preview.discoveredTasksCount} مهام.",
                summaryEn = "Analyzed ${preview.discoveredListsCount} lists and ${preview.discoveredTasksCount} tasks."
            )
            _state.update {
                it.copy(
                    isBusy = false,
                    isSignedIn = true,
                    accountEmail = preview.accountEmail,
                    accountName = preview.accountName,
                    activeBatchId = batch.id,
                    preview = preview,
                    stage = MsToDoMigrationStage.PREVIEW,
                    errorMessage = null
                )
            }
        } catch (e: MicrosoftGraphException) {
            appendDiagnostic("ERROR", "GRAPH_${e.httpStatus}", e.messageAr, e.messageEn)
            val friendlyMessage = when (e.httpStatus) {
                401 -> if (isEn) {
                    "Your Microsoft session expired. Please sign in again."
                } else {
                    "انتهت صلاحية الجلسة؛ يرجى إعادة تسجيل الدخول بحساب Microsoft."
                }
                403 -> if (isEn) {
                    "Permission denied while reading Microsoft To Do (403)."
                } else {
                    "صلاحية القراءة من Microsoft To Do غير مكتملة أو مرفوضة."
                }
                0 -> if (isEn) {
                    "No internet connection or Microsoft server unreachable."
                } else {
                    "تعذر الاتصال بالإنترنت أو بخوادم Microsoft؛ تأكد من الاتصال وحاول مجدداً."
                }
                else -> if (isEn) e.messageEn else e.messageAr
            }
            _state.update {
                it.copy(
                    isBusy = false,
                    stage = MsToDoMigrationStage.CONNECT,
                    errorMessage = friendlyMessage
                )
            }
        } catch (t: Throwable) {
            val rawMsg = t.localizedMessage.orEmpty()
            appendDiagnostic("ERROR", "FETCH_ERR", rawMsg, rawMsg)
            val offlineLike = t is java.io.IOException || rawMsg.contains("Unable to resolve host", ignoreCase = true)
            _state.update {
                it.copy(
                    isBusy = false,
                    stage = MsToDoMigrationStage.CONNECT,
                    errorMessage = when {
                        offlineLike && isEn -> "Unable to reach Microsoft servers; please check your internet connection."
                        offlineLike -> "تعذر الاتصال بخوادم Microsoft؛ يرجى التحقق من اتصال الإنترنت."
                        isEn -> "Unable to fetch and analyze your lists right now. Please try again."
                        else -> "تعذر قراءة وتحليل البيانات حالياً؛ يرجى المحاولة مجدداً."
                    }
                )
            }
        }
    }

    fun resumeInterruptedBatch() {
        val batch = _state.value.resumableBatch ?: return
        scope.launch {
            _state.update {
                it.copy(
                    isBusy = true,
                    errorMessage = null,
                    stage = MsToDoMigrationStage.IMPORTING
                )
            }
            try {
                val (props, units, tenants) = existingDataProvider()
                val preview = importRepository.buildPreviewFromBatch(batch, props, units, tenants)
                    ?: throw IllegalStateException(
                        if (isEnglish()) "Preview data unavailable to resume"
                        else "بيانات المعاينة غير متوفرة للاستئناف"
                    )
                val report = importRepository.commitImport(batch.id, preview) { prog ->
                    _state.update { it.copy(progress = prog) }
                }
                val audit = runCatching { importRepository.scanExistingDataAudit() }.getOrNull()
                _state.update {
                    it.copy(
                        isBusy = false,
                        resumableBatch = null,
                        preview = MsToDoPreviewState(),
                        report = report,
                        auditReport = audit ?: it.auditReport,
                        stage = MsToDoMigrationStage.REPORT
                    )
                }
            } catch (t: Throwable) {
                val rawMsg = t.localizedMessage.orEmpty()
                appendDiagnostic("ERROR", "RESUME_ERR", rawMsg, rawMsg)
                _state.update {
                    it.copy(
                        isBusy = false,
                        stage = MsToDoMigrationStage.CONNECT,
                        errorMessage = if (isEnglish()) {
                            "Unable to resume the interrupted import cleanly. Please try fetching lists again."
                        } else {
                            "تعذر استئناف عملية الاستيراد المتوقفة؛ يرجى المحاولة مرة أخرى."
                        }
                    )
                }
            }
        }
    }

    fun scanExistingDuplicates() {
        if (_state.value.isAuditScanning) return
        scope.launch {
            _state.update { it.copy(isAuditScanning = true, auditMessage = null) }
            val result = runCatching { importRepository.scanExistingDataAudit() }
            _state.update { current ->
                current.copy(
                    isAuditScanning = false,
                    auditReport = result.getOrNull(),
                    auditMessage = result.exceptionOrNull()?.localizedMessage
                )
            }
        }
    }

    fun approveAndMergeDuplicateGroup(group: DuplicateCandidateGroup, keepRecordId: Long) {
        if (_state.value.isAuditScanning) return
        scope.launch {
            _state.update { it.copy(isAuditScanning = true, auditMessage = null) }
            val removed = runCatching {
                importRepository.approveAndMergeDuplicateGroup(group, keepRecordId)
            }.getOrDefault(0)
            val refreshedAudit = runCatching { importRepository.scanExistingDataAudit() }.getOrNull()
            _state.update { current ->
                current.copy(
                    isAuditScanning = false,
                    auditReport = refreshedAudit ?: current.auditReport,
                    auditMessage = if (removed > 0) {
                        if (isEnglish()) "Merged and removed $removed duplicate record(s)."
                        else "تم دمج وتنظيف $removed سجل مكرر بنجاح بناءً على موافقتك."
                    } else null
                )
            }
        }
    }

    fun togglePropertyIncluded(sourceListId: String, included: Boolean) {
        updatePreview { prev ->
            prev.copy(
                propertyGroups = prev.propertyGroups.map { g ->
                    if (g.sourceListId == sourceListId) g.copy(includeInImport = included) else g
                }
            )
        }
    }

    fun renameProperty(sourceListId: String, newName: String) {
        updatePreview { prev ->
            prev.copy(
                propertyGroups = prev.propertyGroups.map { g ->
                    if (g.sourceListId == sourceListId) g.copy(propertyName = newName) else g
                }
            )
        }
    }

    fun setListClassification(sourceListId: String, classification: MsListClassification) {
        updatePreview { prev ->
            prev.copy(
                propertyGroups = prev.propertyGroups.map { g ->
                    if (g.sourceListId == sourceListId) g.copy(listClassification = classification) else g
                }
            )
        }
    }

    fun setPropertyConflictChoice(sourceListId: String, choice: ConflictResolutionChoice) {
        updatePreview { prev ->
            prev.copy(
                propertyGroups = prev.propertyGroups.map { g ->
                    if (g.sourceListId == sourceListId) g.copy(conflictChoice = choice) else g
                }
            )
        }
    }

    fun toggleTaskIncluded(sourceListId: String, sourceTaskId: String, included: Boolean) {
        updateTask(sourceListId, sourceTaskId) { it.copy(includeInImport = included) }
    }

    fun updateTaskRecordKind(sourceListId: String, sourceTaskId: String, recordKind: MsTaskRecordKind) {
        updateTask(sourceListId, sourceTaskId) { task ->
            val resolvedNeedsReview = recordKind == MsTaskRecordKind.NEEDS_REVIEW ||
                (recordKind == MsTaskRecordKind.UNIT_RENT_RECORD && task.unitNumbers.isEmpty())
            task.copy(
                recordKind = recordKind,
                needsReview = resolvedNeedsReview
            )
        }
    }

    fun updateTaskSyncAction(sourceListId: String, sourceTaskId: String, syncAction: SyncItemAction) {
        updateTask(sourceListId, sourceTaskId) { task ->
            task.copy(syncAction = syncAction)
        }
    }

    fun updateTaskRentAndCycle(
        sourceListId: String,
        sourceTaskId: String,
        rentAmount: Double?,
        cycle: PaymentCycle,
        unitsJoined: String
    ) {
        val parsedUnits = unitsJoined.split(",", "،", "+")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        updateTask(sourceListId, sourceTaskId) { task ->
            val updatedKind = if (parsedUnits.isNotEmpty() && rentAmount != null && rentAmount > 0.0) {
                MsTaskRecordKind.UNIT_RENT_RECORD
            } else {
                task.recordKind
            }
            val confirmedLease = parsedUnits.isNotEmpty() && rentAmount != null && rentAmount > 0.0
            task.copy(
                recordKind = updatedKind,
                rentAmount = rentAmount,
                paymentCycle = cycle,
                unitNumbers = if (parsedUnits.isNotEmpty()) parsedUnits else task.unitNumbers,
                hasConfirmedLeaseEvidence = confirmedLease || task.hasConfirmedLeaseEvidence,
                needsReview = updatedKind == MsTaskRecordKind.UNIT_RENT_RECORD &&
                    (parsedUnits.isEmpty() || rentAmount == null || rentAmount <= 0.0)
            )
        }
    }

    fun updatePersonRole(
        sourceListId: String,
        sourceTaskId: String,
        personTempId: String,
        role: UnitPersonRole
    ) {
        updateTask(sourceListId, sourceTaskId) { task ->
            task.copy(
                people = task.people.map { p ->
                    if (p.tempId == personTempId) p.copy(role = role) else p
                }
            )
        }
    }

    fun startImport() {
        val current = _state.value
        if (current.isBusy) return
        scope.launch {
            _state.update {
                it.copy(
                    isBusy = true,
                    errorMessage = null,
                    stage = MsToDoMigrationStage.IMPORTING,
                    progress = MsToDoImportProgress(totalItems = current.preview.includedTasksCount)
                )
            }
            try {
                val report = importRepository.commitImport(
                    batchId = current.activeBatchId,
                    preview = current.preview,
                    onProgress = { prog ->
                        _state.update { it.copy(progress = prog) }
                    }
                )
                val audit = runCatching { importRepository.scanExistingDataAudit() }.getOrNull()
                _state.update {
                    it.copy(
                        isBusy = false,
                        resumableBatch = null,
                        preview = MsToDoPreviewState(),
                        report = report,
                        auditReport = audit ?: it.auditReport,
                        stage = MsToDoMigrationStage.REPORT
                    )
                }
            } catch (t: Throwable) {
                val resumable = runCatching { importRepository.getLatestInProgressBatch() }.getOrNull()
                val rawMsg = t.localizedMessage.orEmpty()
                appendDiagnostic("ERROR", "COMMIT_ERR", rawMsg, rawMsg)
                _state.update {
                    it.copy(
                        isBusy = false,
                        resumableBatch = resumable,
                        stage = MsToDoMigrationStage.PREVIEW,
                        errorMessage = if (isEnglish()) {
                            "An error occurred while saving imported data. No incomplete record was kept; you can resume safely."
                        } else {
                            "حدث خطأ أثناء حفظ البيانات المستوردة؛ لم يتم حفظ أي سجل ناقص ويمكنك المتابعة بأمان."
                        }
                    )
                }
            }
        }
    }

    fun disconnectAccount() {
        scope.launch {
            oauthManager.signOut()
            _state.update { current ->
                MsToDoUiState(
                    stage = MsToDoMigrationStage.CONNECT,
                    isSignedIn = false,
                    isClientConfigured = oauthManager.isClientConfigured(),
                    isUsingEnvironmentClientId = oauthManager.isUsingEnvironmentClientId(),
                    customClientIdInput = tokenStore.loadCustomClientId(),
                    auditReport = current.auditReport,
                    diagnostics = current.diagnostics
                )
            }
        }
    }

    fun resetToStart() {
        refreshSessionStatus()
        _state.update {
            it.copy(
                stage = MsToDoMigrationStage.CONNECT,
                preview = MsToDoPreviewState(),
                errorMessage = null,
                report = null
            )
        }
    }

    private fun updatePreview(transform: (MsToDoPreviewState) -> MsToDoPreviewState) {
        _state.update { it.copy(preview = transform(it.preview)) }
    }

    private fun updateTask(
        sourceListId: String,
        sourceTaskId: String,
        transform: (DraftTaskLeaseItem) -> DraftTaskLeaseItem
    ) {
        updatePreview { prev ->
            prev.copy(
                propertyGroups = prev.propertyGroups.map { g ->
                    if (g.sourceListId != sourceListId) g
                    else g.copy(
                        items = g.items.map { t ->
                            if (t.sourceTaskId == sourceTaskId) transform(t) else t
                        }
                    )
                }
            )
        }
    }
}
