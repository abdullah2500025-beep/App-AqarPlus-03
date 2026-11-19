package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.AppDatabase
import com.example.data.local.CommunicationTemplateEntity
import com.example.data.local.CompanySettings
import com.example.data.local.ContractAuditLogEntity
import com.example.data.local.CustomScheduleDraft
import com.example.data.local.CustomScheduleItemEntity
import com.example.data.local.ExpenseEntity
import com.example.data.local.ExpenseStatus
import com.example.data.local.InstallmentEditResult
import com.example.data.local.LeadApprovalResult
import com.example.data.local.LeadSaveResult
import com.example.data.local.LeadStatus
import com.example.data.local.MarketingLeadEntity
import com.example.data.local.MarketingOfferEntity
import com.example.data.local.MediaBatchCopyResult
import com.example.data.local.NotificationLogEntity
import com.example.data.local.PaymentCategory
import com.example.data.local.PaymentCollectionEntity
import com.example.data.local.PaymentCollectionResult
import com.example.data.local.PaymentCycle
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentMethod
import com.example.data.local.PaymentStatus
import com.example.data.local.PropertyEntity
import com.example.data.local.PropertyRepository
import com.example.data.local.RentBasis
import com.example.data.local.SettingsDataStore
import com.example.data.local.TaskEventEntity
import com.example.data.local.TenantEntity
import com.example.data.local.TenantSaveResult
import com.example.data.local.UnitEntity
import com.example.data.local.UnitSaveResult
import com.example.data.local.UnitStatus
import com.example.data.local.UserAccountEntity
import com.example.domain.payments.PaymentScheduleEngine
import com.example.domain.payments.PlannedInstallment
import com.example.domain.payments.RentInputMode
import com.example.domain.payments.SaudiCalendar
import com.example.notifications.LocalNotificationScheduler
import com.example.notifications.NotificationPermissionHelper
import com.example.utils.BackupManager
import com.example.utils.BackupSnapshot
import com.example.utils.Formatters
import com.example.utils.ReportExporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Calendar

data class DashboardMetrics(
    val totalProperties: Int = 0,
    val totalUnits: Int = 0,
    val leasableUnits: Int = 0,
    val occupiedUnits: Int = 0,
    val vacantUnits: Int = 0,
    val maintenanceUnits: Int = 0,
    val notEligibleUnits: Int = 0,
    val occupancyRate: Float = 0f,
    val totalCollected: Double = 0.0,
    val totalPending: Double = 0.0,
    val totalOverdue: Double = 0.0,
    val monthlyCollected: Double = 0.0,
    val monthlyDueOrOverdue: Double = 0.0,
    val totalExpenses: Double = 0.0,
    val monthlyExpenses: Double = 0.0,
    val pendingExpenses: Double = 0.0,
    val netProfit: Double = 0.0,
    val expectedTotalCollections: Double = 0.0,
    val totalBrokerageFees: Double = 0.0,
    val totalCancellationFees: Double = 0.0,
    val activeTenantsCount: Int = 0,
    val expiringSoonContractsCount: Int = 0,
    val expiredContractsCount: Int = 0,
    val overduePaymentsCount: Int = 0,
    val totalScheduled: Double = 0.0,
    val totalDueToday: Double = 0.0,
    val totalPartiallyPaidRemaining: Double = 0.0,
    val totalContractRent: Double = 0.0
)

data class ExportedFileInfo(
    val file: File,
    val mimeType: String,
    val title: String,
    val formatLabel: String,
    val shareMessage: String,
    val emailSubject: String = title,
    val emailBody: String = "",
    val recipientEmail: String = ""
)

data class MainUiState(
    val isReady: Boolean = false,
    val isUnlocked: Boolean = false,
    val pinError: String? = null,
    val properties: List<PropertyEntity> = emptyList(),
    val units: List<UnitEntity> = emptyList(),
    val tenants: List<TenantEntity> = emptyList(),
    val customSchedules: List<CustomScheduleItemEntity> = emptyList(),
    val payments: List<PaymentEntity> = emptyList(),
    val paymentCollections: List<PaymentCollectionEntity> = emptyList(),
    val contractAuditLogs: List<ContractAuditLogEntity> = emptyList(),
    val expenses: List<ExpenseEntity> = emptyList(),
    val marketingOffers: List<MarketingOfferEntity> = emptyList(),
    val marketingLeads: List<MarketingLeadEntity> = emptyList(),
    val tasks: List<TaskEventEntity> = emptyList(),
    val communicationTemplates: List<CommunicationTemplateEntity> = emptyList(),
    val userAccounts: List<UserAccountEntity> = emptyList(),
    val notificationLogs: List<NotificationLogEntity> = emptyList(),
    val settings: CompanySettings = CompanySettings(),
    val metrics: DashboardMetrics = DashboardMetrics(),
    val isExporting: Boolean = false
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val database = AppDatabase.getInstance(application)
    private val settingsStore = SettingsDataStore(application)
    private val repository = PropertyRepository(application, database, settingsStore)

    private val _isUnlocked = MutableStateFlow(false)
    private val _pinError = MutableStateFlow<String?>(null)
    private val _isExporting = MutableStateFlow(false)
    private val _exportedFileSheet = MutableStateFlow<ExportedFileInfo?>(null)
    val exportedFileSheet: StateFlow<ExportedFileInfo?> = _exportedFileSheet

    private val _toastMessage = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val toastMessage = _toastMessage.asSharedFlow()

    init {
        LocalNotificationScheduler.ensurePeriodicWork(application)
        viewModelScope.launch {
            repository.seedDefaultTemplatesIfEmpty()
            repository.refreshAllPaymentStatuses()
            val initialSettings = repository.companySettings.first()
            if (initialSettings.hasCompletedOnboarding && !initialSettings.pinEnabled) {
                _isUnlocked.value = true
            }
            if (initialSettings.hasCompletedOnboarding) {
                withContext(Dispatchers.IO) {
                    LocalNotificationScheduler.syncAndDispatch(
                        context = getApplication(),
                        triggerSource = "app_init"
                    )
                }
            }
        }
    }

    fun syncStatusesAndNotificationsOnResume() {
        viewModelScope.launch(Dispatchers.IO) {
            repository.refreshAllPaymentStatuses()
            val settings = repository.companySettings.first()
            if (settings.hasCompletedOnboarding) {
                LocalNotificationScheduler.syncAndDispatch(
                    context = getApplication(),
                    triggerSource = "lifecycle_resume"
                )
            }
        }
    }

    private fun triggerNotificationResync(
        cancelPrefixes: List<String> = emptyList(),
        triggerSource: String = "mutation"
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val app = getApplication<Application>()
            if (cancelPrefixes.isNotEmpty()) {
                LocalNotificationScheduler.cancelNotificationsForPrefixes(
                    context = app,
                    prefixes = cancelPrefixes,
                    database = database
                )
            }
            LocalNotificationScheduler.syncAndDispatch(
                context = app,
                triggerSource = triggerSource
            )
            LocalNotificationScheduler.enqueueImmediateSync(app)
        }
    }

    private data class ExtraDataQuint(
        val tasks: List<TaskEventEntity>,
        val templates: List<CommunicationTemplateEntity>,
        val users: List<UserAccountEntity>,
        val leads: List<MarketingLeadEntity>,
        val notificationLogs: List<NotificationLogEntity>
    )

    private val extraDataFlow = combine(
        repository.tasks,
        repository.communicationTemplates,
        repository.userAccounts,
        repository.marketingLeads,
        repository.notificationLogs
    ) { tasks, templates, users, leads, logs ->
        ExtraDataQuint(tasks, templates, users, leads, logs)
    }

    private val ledgerDataFlow = combine(
        repository.paymentCollections,
        repository.contractAuditLogs
    ) { collections, logs ->
        collections to logs
    }

    private val coreDataFlow = combine(
        repository.properties,
        repository.units,
        repository.tenants,
        repository.customSchedules,
        repository.payments,
        repository.expenses,
        repository.marketingOffers,
        extraDataFlow,
        ledgerDataFlow
    ) { values ->
        val extra = values[7] as ExtraDataQuint
        @Suppress("UNCHECKED_CAST")
        val ledger = values[8] as Pair<List<PaymentCollectionEntity>, List<ContractAuditLogEntity>>
        @Suppress("UNCHECKED_CAST")
        CoreDataBundle(
            properties = values[0] as List<PropertyEntity>,
            units = values[1] as List<UnitEntity>,
            tenants = values[2] as List<TenantEntity>,
            customSchedules = values[3] as List<CustomScheduleItemEntity>,
            payments = values[4] as List<PaymentEntity>,
            expenses = values[5] as List<ExpenseEntity>,
            marketingOffers = values[6] as List<MarketingOfferEntity>,
            marketingLeads = extra.leads,
            tasks = extra.tasks,
            communicationTemplates = extra.templates,
            userAccounts = extra.users,
            notificationLogs = extra.notificationLogs,
            paymentCollections = ledger.first,
            contractAuditLogs = ledger.second
        )
    }

    val uiState: StateFlow<MainUiState> = combine(
        coreDataFlow,
        repository.companySettings,
        _isUnlocked,
        _pinError,
        _isExporting
    ) { bundle, settings, unlocked, pinError, exporting ->
        Formatters.configure(
            dateFormatKey = settings.dateFormatPattern,
            numberFormatKey = settings.numberFormatMode,
            languageCode = settings.languageCode
        )

        val properties = bundle.properties
        val units = bundle.units
        val tenants = bundle.tenants
        val customSchedules = bundle.customSchedules
        val payments = bundle.payments
        val paymentCollections = bundle.paymentCollections
        val contractAuditLogs = bundle.contractAuditLogs
        val expenses = bundle.expenses

        val totalUnits = units.size
        val occupiedUnits = units.count { it.statusEnum == UnitStatus.OCCUPIED }
        val vacantUnits = units.count { it.statusEnum == UnitStatus.VACANT }
        val maintenanceUnits = units.count { it.statusEnum == UnitStatus.MAINTENANCE }
        val notEligibleUnits = units.count { it.statusEnum == UnitStatus.NOT_ELIGIBLE }
        val leasableUnits = (totalUnits - notEligibleUnits).coerceAtLeast(0)
        val occupancyRate = if (leasableUnits > 0) {
            (occupiedUnits.toFloat() / leasableUnits.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }

        val now = System.currentTimeMillis()
        fun isSameMonth(millis: Long): Boolean = SaudiCalendar.isSameMonth(millis, now)

        val activePayments = payments.filter { !it.isCancelled }
        val collectionsByPaymentId = paymentCollections.groupBy { it.paymentId }

        val totalCollected = activePayments.sumOf { it.effectivePaidAmount }
        val overdueActivePayments = activePayments.filter { PaymentScheduleEngine.isPaymentOverdue(it, now) }
        val totalOverdue = overdueActivePayments.sumOf { it.effectiveRemainingAmount }
        val totalDueToday = activePayments
            .filter { !PaymentScheduleEngine.isPaymentOverdue(it, now) && PaymentScheduleEngine.isPaymentDueToday(it, now) }
            .sumOf { it.effectiveRemainingAmount }
        val totalPartiallyPaidRemaining = activePayments
            .filter { it.statusEnum == PaymentStatus.PARTIALLY_PAID }
            .sumOf { it.effectiveRemainingAmount }
        val totalScheduled = activePayments
            .filter {
                it.statusEnum == PaymentStatus.SCHEDULED &&
                    !PaymentScheduleEngine.isPaymentOverdue(it, now) &&
                    !PaymentScheduleEngine.isPaymentDueToday(it, now)
            }
            .sumOf { it.effectiveRemainingAmount }
        val expectedTotalCollections = activePayments
            .filter { !it.isPaidInFull }
            .sumOf { it.effectiveRemainingAmount }
        val totalPending = (expectedTotalCollections - totalOverdue).coerceAtLeast(0.0)

        val monthlyCollected = activePayments.sumOf { p ->
            val cols = collectionsByPaymentId[p.id]
            if (!cols.isNullOrEmpty()) {
                cols.filter { isSameMonth(it.collectedAtMillis) }.sumOf { it.amount }
            } else if (p.effectivePaidAmount > 0.0 && isSameMonth(p.paidDateMillis ?: p.dueDateMillis)) {
                p.effectivePaidAmount
            } else {
                0.0
            }
        }
        val monthlyDueOrOverdue = activePayments
            .filter { !it.isPaidInFull && it.effectiveRemainingAmount > 0.0 && (isSameMonth(it.dueDateMillis) || PaymentScheduleEngine.isPaymentOverdue(it, now)) }
            .sumOf { it.effectiveRemainingAmount }

        val paidExpenses = expenses.filter { it.statusEnum == ExpenseStatus.PAID }.sumOf { it.amount }
        val pendingExpenses = expenses.filter { it.statusEnum == ExpenseStatus.PENDING }.sumOf { it.amount }
        val totalExpenses = expenses.sumOf { it.amount }
        val monthlyExpenses = expenses
            .filter { isSameMonth(it.dateMillis) }
            .sumOf { it.amount }

        val thirtyDaysMillis = 30L * SaudiCalendar.DAY_MILLIS
        val activeTenants = tenants.filter { it.isActive }
        val expiringSoonCount = activeTenants.count {
            it.leaseEndMillis >= now && (it.leaseEndMillis - now) <= thirtyDaysMillis
        }
        val expiredCount = tenants.count { !it.isActive || it.leaseEndMillis < now }

        val totalContractRent = activeTenants.sumOf { tenant ->
            if (tenant.totalContractRent > 0.0) {
                tenant.totalContractRent
            } else {
                activePayments
                    .filter { it.tenantId == tenant.id && it.categoryEnum == PaymentCategory.RENT }
                    .sumOf { it.amount }
            }
        }

        val metrics = DashboardMetrics(
            totalProperties = properties.size,
            totalUnits = totalUnits,
            leasableUnits = leasableUnits,
            occupiedUnits = occupiedUnits,
            vacantUnits = vacantUnits,
            maintenanceUnits = maintenanceUnits,
            notEligibleUnits = notEligibleUnits,
            occupancyRate = occupancyRate,
            totalCollected = totalCollected,
            totalPending = totalPending,
            totalOverdue = totalOverdue,
            monthlyCollected = monthlyCollected,
            monthlyDueOrOverdue = monthlyDueOrOverdue,
            totalExpenses = totalExpenses,
            monthlyExpenses = monthlyExpenses,
            pendingExpenses = pendingExpenses,
            netProfit = totalCollected - paidExpenses,
            expectedTotalCollections = expectedTotalCollections,
            totalBrokerageFees = activePayments.filter { it.categoryEnum == PaymentCategory.BROKERAGE_FEE }.sumOf { it.amount },
            totalCancellationFees = activePayments.filter { it.categoryEnum == PaymentCategory.CANCELLATION_FEE }.sumOf { it.amount },
            activeTenantsCount = activeTenants.size,
            expiringSoonContractsCount = expiringSoonCount,
            expiredContractsCount = expiredCount,
            overduePaymentsCount = overdueActivePayments.size,
            totalScheduled = totalScheduled,
            totalDueToday = totalDueToday,
            totalPartiallyPaidRemaining = totalPartiallyPaidRemaining,
            totalContractRent = totalContractRent
        )

        MainUiState(
            isReady = true,
            isUnlocked = unlocked,
            pinError = pinError,
            properties = properties,
            units = units,
            tenants = tenants,
            customSchedules = customSchedules,
            payments = payments,
            paymentCollections = paymentCollections,
            contractAuditLogs = contractAuditLogs,
            expenses = expenses,
            marketingOffers = bundle.marketingOffers,
            marketingLeads = bundle.marketingLeads,
            tasks = bundle.tasks,
            communicationTemplates = bundle.communicationTemplates,
            userAccounts = bundle.userAccounts,
            notificationLogs = bundle.notificationLogs,
            settings = settings,
            metrics = metrics,
            isExporting = exporting
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = MainUiState()
    )

    // --- Authentication / Local Security ---
    fun completeOnboarding(
        ownerName: String,
        officeName: String,
        pinEnabled: Boolean,
        pinCode: String,
        loadDemoData: Boolean
    ) {
        viewModelScope.launch {
            repository.completeOnboarding(ownerName, officeName, pinEnabled, pinCode)
            if (loadDemoData) {
                repository.seedDemoPortfolio()
            }
            _isUnlocked.value = true
            _pinError.value = null
            triggerNotificationResync(triggerSource = "onboarding_complete")
        }
    }

    fun verifyPin(enteredPin: String) {
        val expected = uiState.value.settings.pinCode
        if (enteredPin == expected || expected.isBlank()) {
            _isUnlocked.value = true
            _pinError.value = null
        } else {
            _pinError.value = "رمز الدخول غير صحيح، حاول مرة أخرى"
        }
    }

    fun clearPinError() {
        _pinError.value = null
    }

    fun lockApp() {
        if (uiState.value.settings.pinEnabled) {
            _isUnlocked.value = false
            _pinError.value = null
        } else {
            _toastMessage.tryEmit("فعّل رمز الحماية أولاً من الإعدادات لقفل التطبيق")
        }
    }

    fun logout() {
        _isUnlocked.value = false
        _pinError.value = null
    }

    fun unlockWithoutPin() {
        _isUnlocked.value = true
        _pinError.value = null
    }

    // --- Properties & Units ---
    fun saveProperty(
        property: PropertyEntity,
        autoGenerateUnits: Boolean = property.id == 0L,
        defaultRentAmount: Double = 0.0,
        defaultRentBasis: RentBasis = RentBasis.ANNUAL
    ) {
        viewModelScope.launch {
            val result = repository.savePropertyWithUnits(
                property = property,
                autoGenerateUnits = autoGenerateUnits,
                defaultRentAmount = defaultRentAmount,
                defaultRentBasis = defaultRentBasis
            )
            val msg = when {
                property.id == 0L && result.generatedUnitsCount > 0 ->
                    "تمت إضافة العقار وتوليد ${result.generatedUnitsCount} وحدة تلقائياً"
                property.id == 0L -> "تمت إضافة العقار بنجاح"
                result.generatedUnitsCount > 0 ->
                    "تم تحديث العقار وتوليد ${result.generatedUnitsCount} وحدة إضافية"
                else -> "تم تحديث بيانات العقار"
            }
            _toastMessage.emit(msg)
        }
    }

    fun deleteProperty(property: PropertyEntity) {
        viewModelScope.launch {
            repository.deleteProperty(property)
            triggerNotificationResync(triggerSource = "delete_property")
            _toastMessage.emit("تم حذف العقار")
        }
    }

    fun saveUnit(unit: UnitEntity, onSaved: ((Boolean) -> Unit)? = null) {
        viewModelScope.launch {
            when (val result = repository.saveUnitChecked(unit)) {
                is UnitSaveResult.Success -> {
                    val cancel = if (unit.id != 0L && unit.statusEnum != UnitStatus.MAINTENANCE) {
                        listOf("unit_maint_${unit.id}_")
                    } else emptyList()
                    triggerNotificationResync(cancelPrefixes = cancel, triggerSource = "save_unit")
                    _toastMessage.emit(if (unit.id == 0L) "تمت إضافة الوحدة بنجاح" else "تم تحديث بيانات الوحدة")
                    onSaved?.invoke(true)
                }
                is UnitSaveResult.DuplicateNumber -> {
                    _toastMessage.emit("رقم الوحدة \"${result.unitNumber}\" موجود مسبقاً في هذا العقار")
                    onSaved?.invoke(false)
                }
            }
        }
    }

    fun updateUnitStatus(unit: UnitEntity, newStatus: UnitStatus) {
        viewModelScope.launch {
            repository.updateUnitStatus(unit.id, newStatus)
            val cancel = if (newStatus != UnitStatus.MAINTENANCE) listOf("unit_maint_${unit.id}_") else emptyList()
            triggerNotificationResync(cancelPrefixes = cancel, triggerSource = "unit_status")
            _toastMessage.emit("تم تحديث حالة الوحدة ${unit.unitNumber} إلى: ${newStatus.arabicLabel}")
        }
    }

    fun deleteUnit(unit: UnitEntity) {
        viewModelScope.launch {
            repository.deleteUnit(unit)
            triggerNotificationResync(cancelPrefixes = listOf("unit_maint_${unit.id}_"), triggerSource = "delete_unit")
            _toastMessage.emit("تم حذف الوحدة")
        }
    }

    // --- Tenants & Schedules ---
    fun saveTenant(
        tenant: TenantEntity,
        customItems: List<CustomScheduleDraft>,
        generateInitialPayments: Boolean,
        onSaved: ((Boolean) -> Unit)? = null
    ) {
        saveTenantWithScheduleOverride(
            tenant = tenant,
            customItems = customItems,
            generateInitialPayments = generateInitialPayments,
            plannedInstallmentsOverride = null,
            rentInputMode = null,
            onSaved = onSaved
        )
    }

    fun saveTenantWithScheduleOverride(
        tenant: TenantEntity,
        customItems: List<CustomScheduleDraft>,
        generateInitialPayments: Boolean,
        plannedInstallmentsOverride: List<PlannedInstallment>? = null,
        rentInputMode: RentInputMode? = null,
        onSaved: ((Boolean) -> Unit)? = null
    ) {
        viewModelScope.launch {
            when (
                val result = repository.saveTenantChecked(
                    tenant = tenant,
                    customItems = customItems,
                    generateInitialSchedulePayments = generateInitialPayments,
                    plannedInstallmentsOverride = plannedInstallmentsOverride,
                    rentInputMode = rentInputMode
                )
            ) {
                is TenantSaveResult.Success -> {
                    triggerNotificationResync(triggerSource = "save_tenant")
                    _toastMessage.emit(if (tenant.id == 0L) "تم تسجيل المستأجر وجدول الدفعات بنجاح" else "تم تحديث بيانات المستأجر والجدول")
                    onSaved?.invoke(true)
                }
                is TenantSaveResult.DuplicateTenant -> {
                    _toastMessage.emit(result.reason)
                    onSaved?.invoke(false)
                }
            }
        }
    }

    fun renewTenantContract(
        tenant: TenantEntity,
        newEndMillis: Long,
        newRentAmount: Double,
        firstDueDateMillis: Long? = null,
        cycleOverride: PaymentCycle? = null,
        rentInputMode: RentInputMode = RentInputMode.PER_INSTALLMENT
    ) {
        viewModelScope.launch {
            repository.renewTenantContract(
                tenant = tenant,
                newEndMillis = newEndMillis,
                newRentAmount = newRentAmount,
                firstDueDateMillis = firstDueDateMillis,
                cycleOverride = cycleOverride,
                rentInputMode = rentInputMode
            )
            triggerNotificationResync(
                cancelPrefixes = listOf("contract_${tenant.id}_", "contract_expired_${tenant.id}_"),
                triggerSource = "renew_contract"
            )
            _toastMessage.emit("تم تجديد عقد ${tenant.fullName} وتوليد دفعات الفترة الجديدة")
        }
    }

    fun deleteTenant(tenant: TenantEntity) {
        viewModelScope.launch {
            repository.deleteTenant(tenant)
            triggerNotificationResync(
                cancelPrefixes = listOf("contract_${tenant.id}_", "contract_expired_${tenant.id}_"),
                triggerSource = "delete_tenant"
            )
            _toastMessage.emit("تم حذف سجل المستأجر وتحرير الوحدة")
        }
    }

    fun terminateContractWithPenalty(tenant: TenantEntity, applyFee: Boolean) {
        vacateTenantUnit(tenant, "", applyFee)
    }

    fun vacateTenantUnit(tenant: TenantEntity, reason: String, applyFee: Boolean) {
        viewModelScope.launch {
            repository.vacateTenantUnit(tenant, reason, applyFee)
            triggerNotificationResync(
                cancelPrefixes = listOf("contract_${tenant.id}_", "contract_expired_${tenant.id}_"),
                triggerSource = "vacate_unit"
            )
            _toastMessage.emit(
                if (applyFee && tenant.earlyCancellationFee > 0)
                    "تم إخلاء الوحدة وتسجيل السبب وإصدار مطالبة الشرط الجزائي"
                else
                    "تم إخلاء الوحدة وتحريرها بنجاح"
            )
        }
    }

    // --- Payments & Receipts ---
    fun savePayment(payment: PaymentEntity) {
        viewModelScope.launch {
            repository.savePayment(payment)
            val cancel = if (payment.id != 0L && payment.isPaidInFull) {
                listOf("pay_upcoming_${payment.id}_", "pay_due_${payment.id}_", "pay_overdue_${payment.id}_")
            } else emptyList()
            triggerNotificationResync(cancelPrefixes = cancel, triggerSource = "save_payment")
            _toastMessage.emit(if (payment.id == 0L) "تم تسجيل السند بنجاح" else "تم تحديث السند")
        }
    }

    fun markPaymentPaid(payment: PaymentEntity) {
        viewModelScope.launch {
            repository.markPaymentPaid(payment)
            triggerNotificationResync(
                cancelPrefixes = listOf(
                    "pay_upcoming_${payment.id}_",
                    "pay_due_${payment.id}_",
                    "pay_overdue_${payment.id}_"
                ),
                triggerSource = "mark_payment_paid"
            )
            _toastMessage.emit("تم تأكيد سداد السند ${payment.receiptNumber}")
        }
    }

    fun recordPaymentCollection(
        paymentId: Long,
        amount: Double,
        method: PaymentMethod,
        collectedAtMillis: Long = System.currentTimeMillis(),
        notes: String = "",
        onResult: ((PaymentCollectionResult) -> Unit)? = null
    ) {
        viewModelScope.launch {
            val result = repository.recordPaymentCollection(
                paymentId = paymentId,
                amount = amount,
                method = method,
                collectedAtMillis = collectedAtMillis,
                notes = notes
            )
            val cur = uiState.value.settings.currencySymbol
            when (result) {
                is PaymentCollectionResult.Success -> {
                    val cancel = if (result.updatedPayment.isPaidInFull) {
                        listOf(
                            "pay_upcoming_${paymentId}_",
                            "pay_due_${paymentId}_",
                            "pay_overdue_${paymentId}_"
                        )
                    } else emptyList()
                    triggerNotificationResync(cancelPrefixes = cancel, triggerSource = "record_collection")
                    val msg = if (result.updatedPayment.isPaidInFull) {
                        "تم السداد الكامل للدفعة وإصدار إيصال ${result.receiptNumber}"
                    } else {
                        "تم تسجيل تحصيل جزئي (${result.receiptNumber}) • المتبقي: ${Formatters.formatAmount(result.updatedPayment.effectiveRemainingAmount, cur)}"
                    }
                    _toastMessage.emit(msg)
                }
                is PaymentCollectionResult.OverpaymentBlocked -> {
                    _toastMessage.emit("لا يمكن تحصيل مبلغ يتجاوز المتبقي (${Formatters.formatAmount(result.remainingAmount, cur)})")
                }
                is PaymentCollectionResult.ValidationError -> _toastMessage.emit(result.message)
                is PaymentCollectionResult.CancelledBlocked -> _toastMessage.emit("لا يمكن تحصيل دفعة ملغاة")
                is PaymentCollectionResult.NotFound -> _toastMessage.emit("الدفعة غير موجودة")
            }
            onResult?.invoke(result)
        }
    }

    fun editSingleInstallment(
        paymentId: Long,
        newDueDateMillis: Long,
        newAmount: Double,
        newNotes: String,
        onResult: ((InstallmentEditResult) -> Unit)? = null
    ) {
        viewModelScope.launch {
            val result = repository.editSingleInstallment(
                paymentId = paymentId,
                newDueDateMillis = newDueDateMillis,
                newAmount = newAmount,
                newNotes = newNotes
            )
            when (result) {
                is InstallmentEditResult.Success -> {
                    triggerNotificationResync(triggerSource = "edit_installment")
                    _toastMessage.emit("تم تحديث موعد وقيمة الدفعة بنجاح")
                }
                is InstallmentEditResult.CollectedLocked -> {
                    _toastMessage.emit("لا يمكن تعديل مبلغ/موعد دفعة تم تحصيلها أو إلغاؤها")
                }
                is InstallmentEditResult.ValidationError -> _toastMessage.emit(result.message)
                is InstallmentEditResult.NotFound -> _toastMessage.emit("الدفعة غير موجودة")
            }
            onResult?.invoke(result)
        }
    }

    fun cancelInstallment(paymentId: Long, reason: String = "") {
        viewModelScope.launch {
            val ok = repository.cancelInstallment(paymentId, reason)
            if (ok) {
                triggerNotificationResync(
                    cancelPrefixes = listOf(
                        "pay_upcoming_${paymentId}_",
                        "pay_due_${paymentId}_",
                        "pay_overdue_${paymentId}_"
                    ),
                    triggerSource = "cancel_installment"
                )
                _toastMessage.emit("تم إلغاء الدفعة مع حفظها في السجل التاريخي")
            } else {
                _toastMessage.emit("لا يمكن إلغاء دفعة محصلة بالكامل أو جزئياً")
            }
        }
    }

    fun addFutureInstallment(
        tenant: TenantEntity,
        dueDateMillis: Long,
        amount: Double,
        category: PaymentCategory = PaymentCategory.RENT,
        notes: String = ""
    ) {
        viewModelScope.launch {
            repository.addFutureInstallment(
                tenant = tenant,
                dueDateMillis = dueDateMillis,
                amount = amount,
                category = category,
                notes = notes
            )
            triggerNotificationResync(triggerSource = "add_installment")
            _toastMessage.emit("تمت إضافة الدفعة الجديدة لجدول ${tenant.fullName}")
        }
    }

    fun deletePayment(payment: PaymentEntity) {
        viewModelScope.launch {
            repository.deletePayment(payment)
            triggerNotificationResync(
                cancelPrefixes = listOf(
                    "pay_upcoming_${payment.id}_",
                    "pay_due_${payment.id}_",
                    "pay_overdue_${payment.id}_"
                ),
                triggerSource = "delete_payment"
            )
            _toastMessage.emit("تم حذف السند")
        }
    }

    // --- Maintenance & Expenses ---
    fun saveExpense(expense: ExpenseEntity) {
        viewModelScope.launch {
            repository.saveExpense(expense)
            val cancel = if (expense.id != 0L && expense.statusEnum == ExpenseStatus.PAID) {
                listOf("expense_${expense.id}_")
            } else emptyList()
            triggerNotificationResync(cancelPrefixes = cancel, triggerSource = "save_expense")
            _toastMessage.emit(if (expense.id == 0L) "تم تسجيل المصروف / الصيانة بنجاح" else "تم تحديث المصروف")
        }
    }

    fun markExpensePaid(expense: ExpenseEntity) {
        viewModelScope.launch {
            repository.markExpensePaid(expense)
            triggerNotificationResync(
                cancelPrefixes = listOf("expense_${expense.id}_"),
                triggerSource = "mark_expense_paid"
            )
            _toastMessage.emit("تم اعتماد سداد المصروف")
        }
    }

    fun deleteExpense(expense: ExpenseEntity) {
        viewModelScope.launch {
            repository.deleteExpense(expense)
            triggerNotificationResync(
                cancelPrefixes = listOf("expense_${expense.id}_"),
                triggerSource = "delete_expense"
            )
            _toastMessage.emit("تم حذف سجل المصروف")
        }
    }

    // --- Settings, Themes, Localization & Company Info ---
    fun updateCompanyInfo(
        officeName: String,
        ownerName: String,
        companyPhone: String,
        companyEmail: String,
        companyAddress: String,
        countryCode: String,
        currencyCode: String,
        currencySymbol: String,
        crNumber: String,
        vatNumber: String,
        taxRatePercent: Double,
        receiptFooterNote: String
    ) {
        viewModelScope.launch {
            repository.updateCompanyInfo(
                officeName = officeName,
                ownerName = ownerName,
                companyPhone = companyPhone,
                companyEmail = companyEmail,
                companyAddress = companyAddress,
                countryCode = countryCode,
                currencyCode = currencyCode,
                currencySymbol = currencySymbol,
                crNumber = crNumber,
                vatNumber = vatNumber,
                taxRatePercent = taxRatePercent,
                receiptFooterNote = receiptFooterNote
            )
            _toastMessage.emit("تم حفظ معلومات الشركة والضريبة بنجاح")
        }
    }

    fun updateAppPreferences(
        languageCode: String,
        dateFormatPattern: String,
        numberFormatMode: String,
        countryCode: String,
        currencyCode: String,
        currencySymbol: String
    ) {
        viewModelScope.launch {
            repository.updateAppPreferences(
                languageCode = languageCode,
                dateFormatPattern = dateFormatPattern,
                numberFormatMode = numberFormatMode,
                countryCode = countryCode,
                currencyCode = currencyCode,
                currencySymbol = currencySymbol
            )
            _toastMessage.emit("تم حفظ إعدادات اللغة والتنسيق والعملة")
        }
    }

    fun updatePinSecurity(enabled: Boolean, pinCode: String) {
        viewModelScope.launch {
            repository.updatePinSecurity(enabled, pinCode)
            _toastMessage.emit(if (enabled) "تم تفعيل رمز الحماية المحلي" else "تم إيقاف رمز الحماية")
        }
    }

    fun uploadCompanyLogo(uri: Uri) {
        viewModelScope.launch {
            val saved = repository.copyUriToInternalFile(uri, "company_logo")
            if (saved != null) {
                repository.updateLogoPath(saved.first)
                _toastMessage.emit("تم تحديث شعار الشركة بنجاح")
            } else {
                _toastMessage.emit("تعذر حفظ الشعار")
            }
        }
    }

    fun removeCompanyLogo() {
        viewModelScope.launch {
            repository.updateLogoPath("")
            _toastMessage.emit("تمت إزالة شعار الشركة")
        }
    }

    fun updateTheme(themeKey: String) {
        viewModelScope.launch {
            repository.updateTheme(themeKey)
        }
    }

    fun updateThemeMode(themeMode: String) {
        viewModelScope.launch {
            repository.updateThemeMode(themeMode)
        }
    }

    fun updateUseDynamicColor(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateUseDynamicColor(enabled)
        }
    }

    fun updateFontPreference(appFontKey: String) {
        viewModelScope.launch {
            if (appFontKey == "CUSTOM" && uiState.value.settings.customFontPath.isBlank()) {
                _toastMessage.emit("يرجى اختيار ملف خط (TTF / OTF) من جهازك أولاً")
                return@launch
            }
            repository.updateFontPreference(appFontKey = appFontKey)
            _toastMessage.emit("تم تحديث خط التطبيق")
        }
    }

    fun importCustomFontUri(uri: Uri) {
        viewModelScope.launch {
            val saved = repository.copyCustomFontFromUri(uri)
            if (saved != null) {
                repository.updateFontPreference(
                    appFontKey = "CUSTOM",
                    customFontPath = saved.first,
                    customFontName = saved.second
                )
                _toastMessage.emit("تم تثبيت وتفعيل الخط: ${saved.second}")
            } else {
                _toastMessage.emit("ملف الخط غير صالح، يرجى اختيار ملف TTF أو OTF")
            }
        }
    }

    fun removeCustomFont() {
        viewModelScope.launch {
            repository.updateFontPreference(
                appFontKey = "CAIRO",
                customFontPath = "",
                customFontName = ""
            )
            _toastMessage.emit("تمت إزالة الخط المخصص والعودة إلى خط القاهرة")
        }
    }

    fun updateLeadRoutingSettings(leadRecipientPhone: String, leadGroupLink: String) {
        viewModelScope.launch {
            repository.updateLeadRoutingSettings(leadRecipientPhone, leadGroupLink)
            _toastMessage.emit("تم حفظ إعدادات مستلم بيانات المهتمين ورابط الجروب")
        }
    }

    fun updateReceiptAndReportPreferences(
        receiptTemplateStyle: String,
        receiptShowLogo: Boolean,
        receiptShowTaxInfo: Boolean,
        receiptShowTenantPhone: Boolean,
        receiptShowUnitDetails: Boolean,
        receiptShowNotes: Boolean,
        reportShowSummaryCards: Boolean,
        reportShowExpensesSection: Boolean,
        reportShowContractsSection: Boolean
    ) {
        viewModelScope.launch {
            repository.updateReceiptAndReportPreferences(
                receiptTemplateStyle = receiptTemplateStyle,
                receiptShowLogo = receiptShowLogo,
                receiptShowTaxInfo = receiptShowTaxInfo,
                receiptShowTenantPhone = receiptShowTenantPhone,
                receiptShowUnitDetails = receiptShowUnitDetails,
                receiptShowNotes = receiptShowNotes,
                reportShowSummaryCards = reportShowSummaryCards,
                reportShowExpensesSection = reportShowExpensesSection,
                reportShowContractsSection = reportShowContractsSection
            )
            _toastMessage.emit("تم حفظ إعدادات تخصيص الإيصال والتقارير")
        }
    }

    // --- Local Notifications Management ---
    fun updateNotificationPreferences(
        notificationsEnabled: Boolean,
        notifyRentDue: Boolean,
        notifyContractExpiry: Boolean,
        notifyTasks: Boolean,
        notifyMaintenance: Boolean,
        rentReminderDaysBefore: Int,
        contractReminderDaysBefore: Int,
        reminderHourOfDay: Int
    ) {
        viewModelScope.launch {
            repository.updateNotificationPreferences(
                notificationsEnabled = notificationsEnabled,
                notifyRentDue = notifyRentDue,
                notifyContractExpiry = notifyContractExpiry,
                notifyTasks = notifyTasks,
                notifyMaintenance = notifyMaintenance,
                rentReminderDaysBefore = rentReminderDaysBefore,
                contractReminderDaysBefore = contractReminderDaysBefore,
                reminderHourOfDay = reminderHourOfDay
            )
            val app = getApplication<Application>()
            if (notificationsEnabled) {
                LocalNotificationScheduler.ensurePeriodicWork(app)
                triggerNotificationResync(triggerSource = "prefs_updated")
                _toastMessage.emit("تم حفظ إعدادات الإشعارات وتحديث الجدولة المحلية")
            } else {
                withContext(Dispatchers.IO) {
                    LocalNotificationScheduler.cancelScheduledAlarm(app)
                }
                _toastMessage.emit("تم إيقاف الإشعارات المحلية")
            }
        }
    }

    fun syncNotificationsNow(showFeedback: Boolean = true) {
        viewModelScope.launch {
            val summary = withContext(Dispatchers.IO) {
                LocalNotificationScheduler.syncAndDispatch(
                    context = getApplication(),
                    triggerSource = "manual_sync"
                )
            }
            if (showFeedback) {
                val msg = when {
                    !uiState.value.settings.notificationsEnabled ->
                        "الإشعارات معطلة من الإعدادات"
                    !NotificationPermissionHelper.canDispatchSystemNotifications(getApplication()) ->
                        "يرجى منح صلاحية الإشعارات من إعدادات النظام لعرضها"
                    summary.postedToSystemCount > 0 ->
                        "تم إرسال ${summary.postedToSystemCount} إشعار جديد وجدولة ${summary.scheduledFutureCount} تنبيه قادم"
                    summary.scheduledFutureCount > 0 ->
                        "لا توجد إشعارات جديدة الآن • مجدول ${summary.scheduledFutureCount} تنبيه قادم"
                    else ->
                        "جميع الاستحقاقات والمهام محدّثة ولا توجد تنبيهات جديدة"
                }
                _toastMessage.emit(msg)
            }
        }
    }

    fun sendTestNotification() {
        viewModelScope.launch {
            val app = getApplication<Application>()
            if (!NotificationPermissionHelper.canDispatchSystemNotifications(app)) {
                _toastMessage.emit("يرجى تفعيل صلاحية الإشعارات أولاً لإظهار الإشعار التجريبي")
                return@launch
            }
            val posted = withContext(Dispatchers.IO) {
                LocalNotificationScheduler.dispatchTestNotification(app)
            }
            _toastMessage.emit(
                if (posted) "تم إرسال إشعار تجريبي إلى شريط إشعارات الجهاز"
                else "تعذر إرسال الإشعار التجريبي، تحقق من صلاحية الإشعارات"
            )
        }
    }

    fun onNotificationPermissionResult(granted: Boolean) {
        viewModelScope.launch {
            if (granted) {
                triggerNotificationResync(triggerSource = "permission_granted")
                _toastMessage.emit("تم تفعيل صلاحية الإشعارات بنجاح")
            } else {
                _toastMessage.emit("تم رفض صلاحية الإشعارات؛ يمكنك تفعيلها لاحقاً من الإعدادات")
            }
        }
    }

    fun markNotificationRead(id: Long) {
        viewModelScope.launch {
            repository.markNotificationRead(id)
        }
    }

    fun markAllNotificationsRead() {
        viewModelScope.launch {
            repository.markAllNotificationsRead()
            _toastMessage.emit("تم تحديد جميع الإشعارات كمقروءة")
        }
    }

    fun dismissNotificationLog(id: Long) {
        viewModelScope.launch {
            repository.dismissNotificationLog(id)
        }
    }

    // --- User Accounts ---
    fun saveUserAccount(user: UserAccountEntity, makeCurrent: Boolean) {
        viewModelScope.launch {
            repository.saveUserAccount(user, makeCurrent)
            _toastMessage.emit(if (user.id == 0L) "تم تسجيل المستخدم الجديد بنجاح" else "تم تحديث بيانات المستخدم")
        }
    }

    fun switchActiveUser(user: UserAccountEntity) {
        viewModelScope.launch {
            repository.switchActiveUser(user)
            _toastMessage.emit("تم التبديل إلى حساب ${user.fullName}")
        }
    }

    fun deleteUserAccount(user: UserAccountEntity) {
        viewModelScope.launch {
            repository.deleteUserAccount(user)
            _toastMessage.emit("تم حذف حساب المستخدم")
        }
    }

    // --- Marketing Offers ---
    fun saveMarketingOffer(offer: MarketingOfferEntity) {
        viewModelScope.launch {
            repository.saveMarketingOffer(offer)
            _toastMessage.emit(if (offer.id == 0L) "تم حفظ قالب العرض العقاري" else "تم تحديث العرض العقاري")
        }
    }

    fun deleteMarketingOffer(offer: MarketingOfferEntity) {
        viewModelScope.launch {
            repository.deleteMarketingOffer(offer)
            _toastMessage.emit("تم حذف قالب العرض")
        }
    }

    // --- Marketing Leads & Conversion ---
    fun saveMarketingLead(
        lead: MarketingLeadEntity,
        onResult: ((LeadSaveResult) -> Unit)? = null
    ) {
        viewModelScope.launch {
            val result = repository.saveMarketingLeadChecked(lead)
            when (result) {
                is LeadSaveResult.Success -> {
                    _toastMessage.emit(if (lead.id == 0L) "تمت إضافة المهتم إلى القائمة بنجاح" else "تم تحديث بيانات المهتم")
                }
                is LeadSaveResult.ValidationError -> _toastMessage.emit(result.message)
                is LeadSaveResult.DuplicateLead -> _toastMessage.emit(result.reason)
                is LeadSaveResult.AlreadyApprovedLocked -> _toastMessage.emit("هذا المهتم معتمد مسبقاً ومحفوظ في سجل التحويل")
            }
            onResult?.invoke(result)
        }
    }

    fun updateMarketingLeadStatus(lead: MarketingLeadEntity, newStatus: LeadStatus) {
        viewModelScope.launch {
            val updated = repository.updateMarketingLeadStatus(lead, newStatus)
            if (updated) {
                _toastMessage.emit("تم تحديث حالة المهتم إلى: ${newStatus.arabicLabel}")
            }
        }
    }

    fun deleteMarketingLead(lead: MarketingLeadEntity) {
        viewModelScope.launch {
            val deleted = repository.deleteMarketingLead(lead)
            if (deleted) {
                _toastMessage.emit("تم حذف سجل المهتم")
            } else {
                _toastMessage.emit("لا يمكن حذف سجل مهتم معتمد حفاظاً على سجل التحويل")
            }
        }
    }

    fun approveLeadAndConvertToTenant(
        lead: MarketingLeadEntity,
        targetUnitId: Long?,
        leaseStartMillis: Long,
        leaseEndMillis: Long,
        rentAmountOverride: Double? = null,
        paymentCycle: PaymentCycle = lead.cycleEnum,
        brokerageFee: Double = lead.brokerageFee,
        securityDeposit: Double = lead.securityDeposit,
        earlyCancellationFee: Double = lead.earlyCancellationFee,
        approvalNote: String = "",
        onResult: ((LeadApprovalResult) -> Unit)? = null
    ) {
        viewModelScope.launch {
            val result = repository.approveLeadAndConvertToTenant(
                lead = lead,
                targetUnitId = targetUnitId,
                leaseStartMillis = leaseStartMillis,
                leaseEndMillis = leaseEndMillis,
                rentAmountOverride = rentAmountOverride,
                paymentCycle = paymentCycle,
                brokerageFee = brokerageFee,
                securityDeposit = securityDeposit,
                earlyCancellationFee = earlyCancellationFee,
                approvalNote = approvalNote
            )
            when (result) {
                is LeadApprovalResult.Success -> {
                    triggerNotificationResync(triggerSource = "lead_approved")
                    _toastMessage.emit("تم اعتماد المهتم وتحويله لمستأجر وتحديث حالة الوحدة ${result.unitNumber} إلى مؤجرة")
                }
                is LeadApprovalResult.ValidationError -> _toastMessage.emit(result.message)
                is LeadApprovalResult.DuplicateLead -> _toastMessage.emit(result.reason)
                is LeadApprovalResult.DuplicateTenant -> _toastMessage.emit(result.reason)
                is LeadApprovalResult.AlreadyApproved -> _toastMessage.emit("تم اعتماد هذا المهتم مسبقاً وحفظ سجل تحويله")
                is LeadApprovalResult.UnitNotAvailable -> _toastMessage.emit(result.reason)
            }
            onResult?.invoke(result)
        }
    }

    // --- Calendar & Tasks ---
    fun saveTask(task: TaskEventEntity) {
        viewModelScope.launch {
            repository.saveTask(task)
            val cancel = if (task.id != 0L && task.isCompleted) {
                listOf("task_due_${task.id}_", "task_overdue_${task.id}_")
            } else emptyList()
            triggerNotificationResync(cancelPrefixes = cancel, triggerSource = "save_task")
            _toastMessage.emit(if (task.id == 0L) "تمت إضافة المهمة وتفعيل تذكيرها المحلي" else "تم تحديث المهمة")
        }
    }

    fun toggleTaskCompleted(task: TaskEventEntity) {
        viewModelScope.launch {
            repository.toggleTaskCompleted(task)
            val cancel = if (!task.isCompleted) {
                listOf("task_due_${task.id}_", "task_overdue_${task.id}_")
            } else emptyList()
            triggerNotificationResync(cancelPrefixes = cancel, triggerSource = "toggle_task")
        }
    }

    fun deleteTask(task: TaskEventEntity) {
        viewModelScope.launch {
            repository.deleteTask(task)
            triggerNotificationResync(
                cancelPrefixes = listOf("task_due_${task.id}_", "task_overdue_${task.id}_"),
                triggerSource = "delete_task"
            )
            _toastMessage.emit("تم حذف المهمة")
        }
    }

    // --- Communication Templates ---
    fun saveCommunicationTemplate(template: CommunicationTemplateEntity) {
        viewModelScope.launch {
            repository.saveCommunicationTemplate(template)
            _toastMessage.emit(if (template.id == 0L) "تم حفظ قالب التواصل" else "تم تحديث القالب")
        }
    }

    fun deleteCommunicationTemplate(template: CommunicationTemplateEntity) {
        viewModelScope.launch {
            repository.deleteCommunicationTemplate(template)
            _toastMessage.emit("تم حذف قالب التواصل")
        }
    }

    fun copyDocumentUri(uri: Uri, prefix: String, onCopied: (String, String) -> Unit) {
        viewModelScope.launch {
            val result = repository.copyUriToInternalFile(uri, prefix)
            if (result != null) {
                onCopied(result.first, result.second)
                _toastMessage.emit("تم إرفاق الملف بنجاح")
            } else {
                _toastMessage.emit("فشل إرفاق الملف: تعذر قراءته أو الملف فارغ")
            }
        }
    }

    fun copyOrderedMediaUris(
        uris: List<Uri>,
        prefix: String,
        onComplete: (MediaBatchCopyResult) -> Unit
    ) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val batch = repository.copyOrderedMediaUris(uris, prefix)
            if (batch.failedItems.isNotEmpty()) {
                val firstFail = batch.failedItems.first()
                val summary = if (batch.copiedItems.isNotEmpty()) {
                    "تم إرفاق ${batch.copiedItems.size} ملف، وفشل ${batch.failedItems.size}: ${firstFail.reason}"
                } else {
                    firstFail.reason
                }
                _toastMessage.emit(summary)
            } else if (batch.copiedItems.isNotEmpty()) {
                _toastMessage.emit("تم إرفاق ${batch.copiedItems.size} وسائط بنجاح بالترتيب المحدد")
            }
            onComplete(batch)
        }
    }

    fun loadDemoData() {
        viewModelScope.launch {
            repository.seedDemoPortfolio()
            triggerNotificationResync(triggerSource = "load_demo")
            _toastMessage.emit("تم تحميل البيانات النموذجية بنجاح")
        }
    }

    fun clearAllData() {
        viewModelScope.launch {
            repository.clearAllData()
            withContext(Dispatchers.IO) {
                LocalNotificationScheduler.cancelScheduledAlarm(getApplication())
            }
            _toastMessage.emit("تم مسح جميع البيانات")
        }
    }

    fun deleteAllDataAndAccounts() {
        viewModelScope.launch {
            repository.wipeAllDataAndAccounts()
            withContext(Dispatchers.IO) {
                LocalNotificationScheduler.cancelScheduledAlarm(getApplication())
            }
            _isUnlocked.value = false
            _pinError.value = null
            _toastMessage.emit("تم حذف جميع البيانات والحسابات وإعادة ضبط التطبيق")
        }
    }

    // --- Backup & Restore (Device / Google Drive) ---
    fun exportBackupToUri(uri: Uri) {
        val state = uiState.value
        val context = getApplication<Application>()
        viewModelScope.launch {
            _isExporting.value = true
            try {
                val now = System.currentTimeMillis()
                val json = withContext(Dispatchers.Default) {
                    BackupManager.encodeToJson(
                        BackupSnapshot(
                            exportedAtMillis = now,
                            settings = state.settings,
                            properties = state.properties,
                            units = state.units,
                            tenants = state.tenants,
                            customSchedules = state.customSchedules,
                            payments = state.payments,
                            expenses = state.expenses,
                            marketingOffers = state.marketingOffers,
                            marketingLeads = state.marketingLeads,
                            tasks = state.tasks,
                            communicationTemplates = state.communicationTemplates,
                            userAccounts = state.userAccounts,
                            paymentCollections = state.paymentCollections,
                            contractAuditLogs = state.contractAuditLogs
                        )
                    )
                }
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                    } ?: error("Cannot open output stream")
                }
                repository.updateLastBackupMillis(now)
                _toastMessage.emit("تم حفظ النسخة الاحتياطية بنجاح")
            } catch (_: Exception) {
                _toastMessage.emit("تعذر حفظ النسخة الاحتياطية")
            } finally {
                _isExporting.value = false
            }
        }
    }

    fun shareBackupToGoogleDrive() {
        val state = uiState.value
        val context = getApplication<Application>()
        viewModelScope.launch {
            _isExporting.value = true
            try {
                val now = System.currentTimeMillis()
                val json = withContext(Dispatchers.Default) {
                    BackupManager.encodeToJson(
                        BackupSnapshot(
                            exportedAtMillis = now,
                            settings = state.settings,
                            properties = state.properties,
                            units = state.units,
                            tenants = state.tenants,
                            customSchedules = state.customSchedules,
                            payments = state.payments,
                            expenses = state.expenses,
                            marketingOffers = state.marketingOffers,
                            marketingLeads = state.marketingLeads,
                            tasks = state.tasks,
                            communicationTemplates = state.communicationTemplates,
                            userAccounts = state.userAccounts,
                            paymentCollections = state.paymentCollections,
                            contractAuditLogs = state.contractAuditLogs
                        )
                    )
                }
                val file = withContext(Dispatchers.IO) {
                    val dir = File(context.cacheDir, "backups").apply { if (!exists()) mkdirs() }
                    File(dir, "AqarPlus_Backup_${Formatters.formatFileTimestamp(now)}.json").apply {
                        writeText(json, Charsets.UTF_8)
                    }
                }
                repository.updateLastBackupMillis(now)
                val shared = ReportExporter.shareToGoogleDriveOrChooser(
                    context = context,
                    file = file,
                    title = "نسخة احتياطية - ${state.settings.officeName}"
                )
                if (!shared) {
                    _toastMessage.emit("تعذر فتح تطبيق المشاركة لرفع النسخة الاحتياطية")
                }
            } catch (_: Exception) {
                _toastMessage.emit("تعذر تجهيز ملف النسخة الاحتياطية")
            } finally {
                _isExporting.value = false
            }
        }
    }

    fun restoreBackupFromUri(uri: Uri) {
        val context = getApplication<Application>()
        viewModelScope.launch {
            _isExporting.value = true
            try {
                val json = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                        it.readText()
                    } ?: error("Cannot read backup file")
                }
                val snapshot = withContext(Dispatchers.Default) {
                    BackupManager.decodeFromJson(json)
                }
                repository.restoreBackupSnapshot(snapshot)
                triggerNotificationResync(triggerSource = "restore_backup")
                _toastMessage.emit("تمت استعادة النسخة الاحتياطية بنجاح")
            } catch (_: Exception) {
                _toastMessage.emit("ملف النسخة الاحتياطية غير صالح أو تالف")
            } finally {
                _isExporting.value = false
            }
        }
    }

    // --- Reports Export, Preview, Save & Sharing ---
    fun dismissExportedFileSheet() {
        _exportedFileSheet.value = null
    }

    fun openExportedFile(info: ExportedFileInfo) {
        val context = getApplication<Application>()
        val opened = ReportExporter.openFile(context, info.file, info.mimeType)
        if (!opened) {
            _toastMessage.tryEmit("لا يوجد تطبيق مثبت لفتح ملفات ${info.formatLabel}؛ يمكنك حفظ الملف أو مشاركته")
        }
    }

    fun shareExportedFile(info: ExportedFileInfo) {
        val context = getApplication<Application>()
        val shared = ReportExporter.shareFile(context, info.file, info.mimeType, info.title)
        if (!shared) {
            _toastMessage.tryEmit("تعذر فتح نافذة مشاركة الملف")
        }
    }

    fun shareExportedFileWhatsApp(info: ExportedFileInfo) {
        val context = getApplication<Application>()
        val shared = ReportExporter.shareToWhatsAppOrChooser(
            context = context,
            file = info.file,
            mimeType = info.mimeType,
            message = info.shareMessage
        )
        if (!shared) {
            _toastMessage.tryEmit("تعذر مشاركة الملف عبر واتساب")
        }
    }

    fun shareExportedFileEmail(info: ExportedFileInfo) {
        val context = getApplication<Application>()
        val shared = ReportExporter.shareViaEmail(
            context = context,
            file = info.file,
            mimeType = info.mimeType,
            subject = info.emailSubject,
            body = info.emailBody.ifBlank { info.shareMessage },
            recipientEmail = info.recipientEmail
        )
        if (!shared) {
            _toastMessage.tryEmit("تعذر فتح تطبيق البريد الإلكتروني")
        }
    }

    fun saveExportedFileToDownloads(info: ExportedFileInfo, onNeedSafPicker: (ExportedFileInfo) -> Unit) {
        val context = getApplication<Application>()
        viewModelScope.launch {
            val savedUri = ReportExporter.saveFileToDownloads(context, info.file, info.mimeType)
            if (savedUri != null) {
                _exportedFileSheet.value = null
                _toastMessage.emit("تم حفظ الملف في مجلد التنزيلات (Downloads/AqarPlus)")
            } else {
                onNeedSafPicker(info)
            }
        }
    }

    fun saveExportedFileToUri(info: ExportedFileInfo, destUri: Uri) {
        val context = getApplication<Application>()
        viewModelScope.launch {
            val saved = ReportExporter.saveFileToUri(context, info.file, destUri)
            if (saved) {
                _exportedFileSheet.value = null
                _toastMessage.emit("تم حفظ الملف بنجاح")
            } else {
                _toastMessage.emit("تعذر حفظ الملف في المسار المحدد")
            }
        }
    }

    fun exportAndSharePdf(viaWhatsApp: Boolean = false, viaEmail: Boolean = false) {
        val state = uiState.value
        val context = getApplication<Application>()
        viewModelScope.launch {
            _isExporting.value = true
            try {
                val file = ReportExporter.generateFinancialReportPdf(
                    context = context,
                    settings = state.settings,
                    properties = state.properties,
                    units = state.units,
                    tenants = state.tenants,
                    payments = state.payments,
                    expenses = state.expenses
                )
                val title = "التقرير المالي الشامل - ${state.settings.officeName}"
                val emailBody = "مرفق لكم التقرير المالي الشامل الصادر بتاريخ ${Formatters.formatDate(System.currentTimeMillis())}."
                when {
                    viaWhatsApp -> {
                        val ok = ReportExporter.shareToWhatsAppOrChooser(
                            context = context,
                            file = file,
                            mimeType = ReportExporter.MIME_PDF,
                            message = title
                        )
                        if (!ok) _toastMessage.emit("تعذر مشاركة ملف PDF عبر واتساب")
                    }
                    viaEmail -> {
                        val ok = ReportExporter.shareViaEmail(
                            context = context,
                            file = file,
                            mimeType = ReportExporter.MIME_PDF,
                            subject = title,
                            body = emailBody,
                            recipientEmail = state.settings.companyEmail
                        )
                        if (!ok) _toastMessage.emit("تعذر إرسال التقرير عبر البريد الإلكتروني")
                    }
                    else -> {
                        _exportedFileSheet.value = ExportedFileInfo(
                            file = file,
                            mimeType = ReportExporter.MIME_PDF,
                            title = "التقرير المالي الشامل PDF",
                            formatLabel = "PDF",
                            shareMessage = title,
                            emailSubject = title,
                            emailBody = emailBody,
                            recipientEmail = state.settings.companyEmail
                        )
                    }
                }
            } catch (_: Exception) {
                _toastMessage.emit("حدث خطأ أثناء إنشاء ملف PDF")
            } finally {
                _isExporting.value = false
            }
        }
    }

    fun exportContractsSummaryPdf(viaWhatsApp: Boolean = false, viaEmail: Boolean = false) {
        val state = uiState.value
        val context = getApplication<Application>()
        viewModelScope.launch {
            _isExporting.value = true
            try {
                val file = ReportExporter.generateContractsSummaryPdf(
                    context = context,
                    settings = state.settings,
                    properties = state.properties,
                    units = state.units,
                    tenants = state.tenants,
                    payments = state.payments
                )
                val title = "ملخص العقود الإيجارية - ${state.settings.officeName}"
                val emailBody = "مرفق لكم ملخص العقود السارية والمنتهية والضمانات بتاريخ ${Formatters.formatDate(System.currentTimeMillis())}."
                when {
                    viaWhatsApp -> {
                        val ok = ReportExporter.shareToWhatsAppOrChooser(
                            context = context,
                            file = file,
                            mimeType = ReportExporter.MIME_PDF,
                            message = title
                        )
                        if (!ok) _toastMessage.emit("تعذر مشاركة تقرير العقود عبر واتساب")
                    }
                    viaEmail -> {
                        val ok = ReportExporter.shareViaEmail(
                            context = context,
                            file = file,
                            mimeType = ReportExporter.MIME_PDF,
                            subject = title,
                            body = emailBody,
                            recipientEmail = state.settings.companyEmail
                        )
                        if (!ok) _toastMessage.emit("تعذر إرسال تقرير العقود عبر البريد الإلكتروني")
                    }
                    else -> {
                        _exportedFileSheet.value = ExportedFileInfo(
                            file = file,
                            mimeType = ReportExporter.MIME_PDF,
                            title = "ملخص العقود الإيجارية PDF",
                            formatLabel = "PDF",
                            shareMessage = title,
                            emailSubject = title,
                            emailBody = emailBody,
                            recipientEmail = state.settings.companyEmail
                        )
                    }
                }
            } catch (_: Exception) {
                _toastMessage.emit("حدث خطأ أثناء إنشاء تقرير العقود PDF")
            } finally {
                _isExporting.value = false
            }
        }
    }

    fun exportAndShareExcel(viaWhatsApp: Boolean = false) {
        val state = uiState.value
        val context = getApplication<Application>()
        viewModelScope.launch {
            _isExporting.value = true
            try {
                val file = ReportExporter.generateExcelWorkbook(
                    context = context,
                    settings = state.settings,
                    properties = state.properties,
                    units = state.units,
                    tenants = state.tenants,
                    payments = state.payments,
                    expenses = state.expenses
                )
                val title = "كشف الحسابات Excel - ${state.settings.officeName}"
                if (viaWhatsApp) {
                    val ok = ReportExporter.shareToWhatsAppOrChooser(
                        context = context,
                        file = file,
                        mimeType = ReportExporter.MIME_XLSX,
                        message = title
                    )
                    if (!ok) _toastMessage.emit("تعذر مشاركة ملف Excel عبر واتساب")
                } else {
                    _exportedFileSheet.value = ExportedFileInfo(
                        file = file,
                        mimeType = ReportExporter.MIME_XLSX,
                        title = "ملف الحسابات والبيانات Excel",
                        formatLabel = "XLSX",
                        shareMessage = title,
                        emailSubject = title,
                        emailBody = "مرفق لكم ملف البيانات المالية بصيغة Excel (XLSX).",
                        recipientEmail = state.settings.companyEmail
                    )
                }
            } catch (_: Exception) {
                _toastMessage.emit("حدث خطأ أثناء إنشاء ملف Excel")
            } finally {
                _isExporting.value = false
            }
        }
    }

    fun exportSingleReceiptPdf(
        payment: PaymentEntity,
        viaWhatsApp: Boolean = false,
        collection: PaymentCollectionEntity? = null
    ) {
        val state = uiState.value
        val context = getApplication<Application>()
        val tenantPhone = payment.tenantId?.let { tid -> state.tenants.find { it.id == tid }?.primaryPhone } ?: ""
        val receiptNo = collection?.receiptNumber?.ifBlank { payment.receiptNumber } ?: payment.receiptNumber
        viewModelScope.launch {
            _isExporting.value = true
            try {
                val file = ReportExporter.generateSingleReceiptPdf(
                    context = context,
                    settings = state.settings,
                    payment = payment,
                    tenantPhone = tenantPhone,
                    collection = collection
                )
                val msg = "سند قبض رقم $receiptNo - ${payment.tenantNameSnapshot}"
                if (viaWhatsApp) {
                    val ok = ReportExporter.shareToWhatsAppOrChooser(
                        context = context,
                        file = file,
                        mimeType = ReportExporter.MIME_PDF,
                        message = msg
                    )
                    if (!ok) _toastMessage.emit("تعذر مشاركة السند عبر واتساب")
                } else {
                    _exportedFileSheet.value = ExportedFileInfo(
                        file = file,
                        mimeType = ReportExporter.MIME_PDF,
                        title = "سند قبض رقم $receiptNo",
                        formatLabel = "PDF",
                        shareMessage = msg,
                        emailSubject = msg,
                        emailBody = "مرفق لكم إيصال الدفع المالي رقم $receiptNo.",
                        recipientEmail = state.settings.companyEmail
                    )
                }
            } catch (_: Exception) {
                _toastMessage.emit("تعذر إنشاء سند PDF")
            } finally {
                _isExporting.value = false
            }
        }
    }
}

private data class CoreDataBundle(
    val properties: List<PropertyEntity>,
    val units: List<UnitEntity>,
    val tenants: List<TenantEntity>,
    val customSchedules: List<CustomScheduleItemEntity>,
    val payments: List<PaymentEntity>,
    val expenses: List<ExpenseEntity>,
    val marketingOffers: List<MarketingOfferEntity>,
    val marketingLeads: List<MarketingLeadEntity>,
    val tasks: List<TaskEventEntity>,
    val communicationTemplates: List<CommunicationTemplateEntity>,
    val userAccounts: List<UserAccountEntity>,
    val notificationLogs: List<NotificationLogEntity>,
    val paymentCollections: List<PaymentCollectionEntity>,
    val contractAuditLogs: List<ContractAuditLogEntity>
)
