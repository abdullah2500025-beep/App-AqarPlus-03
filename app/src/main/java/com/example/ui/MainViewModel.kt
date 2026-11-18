package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.AppDatabase
import com.example.data.local.CommunicationTemplateEntity
import com.example.data.local.CompanySettings
import com.example.data.local.CustomScheduleDraft
import com.example.data.local.CustomScheduleItemEntity
import com.example.data.local.ExpenseEntity
import com.example.data.local.ExpenseStatus
import com.example.data.local.MarketingOfferEntity
import com.example.data.local.PaymentCategory
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentStatus
import com.example.data.local.PropertyEntity
import com.example.data.local.PropertyRepository
import com.example.data.local.SettingsDataStore
import com.example.data.local.TaskEventEntity
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.data.local.UnitStatus
import com.example.data.local.UserAccountEntity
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
    val occupiedUnits: Int = 0,
    val vacantUnits: Int = 0,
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
    val overduePaymentsCount: Int = 0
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
    val expenses: List<ExpenseEntity> = emptyList(),
    val marketingOffers: List<MarketingOfferEntity> = emptyList(),
    val tasks: List<TaskEventEntity> = emptyList(),
    val communicationTemplates: List<CommunicationTemplateEntity> = emptyList(),
    val userAccounts: List<UserAccountEntity> = emptyList(),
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

    private val _toastMessage = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val toastMessage = _toastMessage.asSharedFlow()

    init {
        viewModelScope.launch {
            repository.seedDefaultTemplatesIfEmpty()
            val initialSettings = repository.companySettings.first()
            if (initialSettings.hasCompletedOnboarding && !initialSettings.pinEnabled) {
                _isUnlocked.value = true
            }
        }
    }

    private val extraDataFlow = combine(
        repository.tasks,
        repository.communicationTemplates,
        repository.userAccounts
    ) { tasks, templates, users ->
        Triple(tasks, templates, users)
    }

    private val coreDataFlow = combine(
        repository.properties,
        repository.units,
        repository.tenants,
        repository.customSchedules,
        repository.payments,
        repository.expenses,
        repository.marketingOffers,
        extraDataFlow
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val extra = values[7] as Triple<List<TaskEventEntity>, List<CommunicationTemplateEntity>, List<UserAccountEntity>>
        @Suppress("UNCHECKED_CAST")
        CoreDataBundle(
            properties = values[0] as List<PropertyEntity>,
            units = values[1] as List<UnitEntity>,
            tenants = values[2] as List<TenantEntity>,
            customSchedules = values[3] as List<CustomScheduleItemEntity>,
            payments = values[4] as List<PaymentEntity>,
            expenses = values[5] as List<ExpenseEntity>,
            marketingOffers = values[6] as List<MarketingOfferEntity>,
            tasks = extra.first,
            communicationTemplates = extra.second,
            userAccounts = extra.third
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
        val expenses = bundle.expenses

        val totalUnits = units.size
        val occupiedUnits = units.count { it.statusEnum == UnitStatus.OCCUPIED }
        val vacantUnits = totalUnits - occupiedUnits
        val occupancyRate = if (totalUnits > 0) occupiedUnits.toFloat() / totalUnits.toFloat() else 0f

        val cal = Calendar.getInstance()
        val currentMonth = cal.get(Calendar.MONTH)
        val currentYear = cal.get(Calendar.YEAR)

        fun isSameMonth(millis: Long): Boolean {
            val c = Calendar.getInstance().apply { timeInMillis = millis }
            return c.get(Calendar.MONTH) == currentMonth && c.get(Calendar.YEAR) == currentYear
        }

        val paid = payments.filter { it.statusEnum == PaymentStatus.PAID }
        val pending = payments.filter { it.statusEnum == PaymentStatus.PENDING }
        val overdue = payments.filter { it.statusEnum == PaymentStatus.OVERDUE }

        val monthlyCollected = paid
            .filter { isSameMonth(it.paidDateMillis ?: it.dueDateMillis) }
            .sumOf { it.amount }
        val monthlyDueOrOverdue = (pending + overdue)
            .filter { isSameMonth(it.dueDateMillis) || it.statusEnum == PaymentStatus.OVERDUE }
            .sumOf { it.amount }

        val paidExpenses = expenses.filter { it.statusEnum == ExpenseStatus.PAID }.sumOf { it.amount }
        val pendingExpenses = expenses.filter { it.statusEnum == ExpenseStatus.PENDING }.sumOf { it.amount }
        val totalExpenses = expenses.sumOf { it.amount }
        val monthlyExpenses = expenses
            .filter { isSameMonth(it.dateMillis) }
            .sumOf { it.amount }

        val totalCollected = paid.sumOf { it.amount }
        val totalPending = pending.sumOf { it.amount }
        val totalOverdue = overdue.sumOf { it.amount }

        val now = System.currentTimeMillis()
        val thirtyDaysMillis = 30L * 86_400_000L
        val activeTenants = tenants.filter { it.isActive }
        val expiringSoonCount = activeTenants.count {
            it.leaseEndMillis >= now && (it.leaseEndMillis - now) <= thirtyDaysMillis
        }
        val expiredCount = tenants.count { !it.isActive || it.leaseEndMillis < now }

        val metrics = DashboardMetrics(
            totalProperties = properties.size,
            totalUnits = totalUnits,
            occupiedUnits = occupiedUnits,
            vacantUnits = vacantUnits,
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
            expectedTotalCollections = totalPending + totalOverdue,
            totalBrokerageFees = payments.filter { it.categoryEnum == PaymentCategory.BROKERAGE_FEE }.sumOf { it.amount },
            totalCancellationFees = payments.filter { it.categoryEnum == PaymentCategory.CANCELLATION_FEE }.sumOf { it.amount },
            activeTenantsCount = activeTenants.size,
            expiringSoonContractsCount = expiringSoonCount,
            expiredContractsCount = expiredCount,
            overduePaymentsCount = overdue.size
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
            expenses = expenses,
            marketingOffers = bundle.marketingOffers,
            tasks = bundle.tasks,
            communicationTemplates = bundle.communicationTemplates,
            userAccounts = bundle.userAccounts,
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
    fun saveProperty(property: PropertyEntity) {
        viewModelScope.launch {
            repository.saveProperty(property)
            _toastMessage.emit(if (property.id == 0L) "تمت إضافة العقار بنجاح" else "تم تحديث بيانات العقار")
        }
    }

    fun deleteProperty(property: PropertyEntity) {
        viewModelScope.launch {
            repository.deleteProperty(property)
            _toastMessage.emit("تم حذف العقار")
        }
    }

    fun saveUnit(unit: UnitEntity) {
        viewModelScope.launch {
            repository.saveUnit(unit)
            _toastMessage.emit(if (unit.id == 0L) "تمت إضافة الوحدة بنجاح" else "تم تحديث بيانات الوحدة")
        }
    }

    fun deleteUnit(unit: UnitEntity) {
        viewModelScope.launch {
            repository.deleteUnit(unit)
            _toastMessage.emit("تم حذف الوحدة")
        }
    }

    // --- Tenants & Schedules ---
    fun saveTenant(
        tenant: TenantEntity,
        customItems: List<CustomScheduleDraft>,
        generateInitialPayments: Boolean
    ) {
        viewModelScope.launch {
            repository.saveTenantWithSchedule(tenant, customItems, generateInitialPayments)
            _toastMessage.emit(if (tenant.id == 0L) "تم تسجيل المستأجر والعقد بنجاح" else "تم تحديث بيانات المستأجر")
        }
    }

    fun renewTenantContract(tenant: TenantEntity, newEndMillis: Long, newRentAmount: Double) {
        viewModelScope.launch {
            repository.renewTenantContract(tenant, newEndMillis, newRentAmount)
            _toastMessage.emit("تم تجديد عقد ${tenant.fullName} بنجاح")
        }
    }

    fun deleteTenant(tenant: TenantEntity) {
        viewModelScope.launch {
            repository.deleteTenant(tenant)
            _toastMessage.emit("تم حذف سجل المستأجر وتحرير الوحدة")
        }
    }

    fun terminateContractWithPenalty(tenant: TenantEntity, applyFee: Boolean) {
        vacateTenantUnit(tenant, "", applyFee)
    }

    fun vacateTenantUnit(tenant: TenantEntity, reason: String, applyFee: Boolean) {
        viewModelScope.launch {
            repository.vacateTenantUnit(tenant, reason, applyFee)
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
            _toastMessage.emit(if (payment.id == 0L) "تم تسجيل السند بنجاح" else "تم تحديث السند")
        }
    }

    fun markPaymentPaid(payment: PaymentEntity) {
        viewModelScope.launch {
            repository.markPaymentPaid(payment)
            _toastMessage.emit("تم تأكيد سداد السند ${payment.receiptNumber}")
        }
    }

    fun deletePayment(payment: PaymentEntity) {
        viewModelScope.launch {
            repository.deletePayment(payment)
            _toastMessage.emit("تم حذف السند")
        }
    }

    // --- Maintenance & Expenses ---
    fun saveExpense(expense: ExpenseEntity) {
        viewModelScope.launch {
            repository.saveExpense(expense)
            _toastMessage.emit(if (expense.id == 0L) "تم تسجيل المصروف / الصيانة بنجاح" else "تم تحديث المصروف")
        }
    }

    fun markExpensePaid(expense: ExpenseEntity) {
        viewModelScope.launch {
            repository.markExpensePaid(expense)
            _toastMessage.emit("تم اعتماد سداد المصروف")
        }
    }

    fun deleteExpense(expense: ExpenseEntity) {
        viewModelScope.launch {
            repository.deleteExpense(expense)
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

    // --- Calendar & Tasks ---
    fun saveTask(task: TaskEventEntity) {
        viewModelScope.launch {
            repository.saveTask(task)
            _toastMessage.emit(if (task.id == 0L) "تمت إضافة المهمة للتقويم" else "تم تحديث المهمة")
        }
    }

    fun toggleTaskCompleted(task: TaskEventEntity) {
        viewModelScope.launch {
            repository.toggleTaskCompleted(task)
        }
    }

    fun deleteTask(task: TaskEventEntity) {
        viewModelScope.launch {
            repository.deleteTask(task)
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
                _toastMessage.emit("تم إرفاق المستند بنجاح")
            } else {
                _toastMessage.emit("تعذر قراءة الملف المحدد")
            }
        }
    }

    fun loadDemoData() {
        viewModelScope.launch {
            repository.seedDemoPortfolio()
            _toastMessage.emit("تم تحميل البيانات النموذجية بنجاح")
        }
    }

    fun clearAllData() {
        viewModelScope.launch {
            repository.clearAllData()
            _toastMessage.emit("تم مسح جميع البيانات")
        }
    }

    fun deleteAllDataAndAccounts() {
        viewModelScope.launch {
            repository.wipeAllDataAndAccounts()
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
                            tasks = state.tasks,
                            communicationTemplates = state.communicationTemplates,
                            userAccounts = state.userAccounts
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
                            tasks = state.tasks,
                            communicationTemplates = state.communicationTemplates,
                            userAccounts = state.userAccounts
                        )
                    )
                }
                val file = withContext(Dispatchers.IO) {
                    val dir = File(context.cacheDir, "backups").apply { if (!exists()) mkdirs() }
                    File(dir, "Emerald_Estate_Backup_${now}.json").apply {
                        writeText(json, Charsets.UTF_8)
                    }
                }
                repository.updateLastBackupMillis(now)
                ReportExporter.shareToGoogleDriveOrChooser(
                    context = context,
                    file = file,
                    title = "نسخة احتياطية - ${state.settings.officeName}"
                )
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
                _toastMessage.emit("تمت استعادة النسخة الاحتياطية بنجاح")
            } catch (_: Exception) {
                _toastMessage.emit("ملف النسخة الاحتياطية غير صالح أو تالف")
            } finally {
                _isExporting.value = false
            }
        }
    }

    // --- Reports Export & Sharing ---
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
                when {
                    viaWhatsApp -> {
                        ReportExporter.shareToWhatsAppOrChooser(
                            context = context,
                            file = file,
                            mimeType = "application/pdf",
                            message = "التقرير المالي - ${state.settings.officeName}"
                        )
                    }
                    viaEmail -> {
                        ReportExporter.shareViaEmail(
                            context = context,
                            file = file,
                            mimeType = "application/pdf",
                            subject = "التقرير المالي الشامل - ${state.settings.officeName}",
                            body = "مرفق لكم التقرير المالي الشامل الصادر بتاريخ ${Formatters.formatDate(System.currentTimeMillis())}.",
                            recipientEmail = state.settings.companyEmail
                        )
                    }
                    else -> {
                        ReportExporter.shareFile(
                            context = context,
                            file = file,
                            mimeType = "application/pdf",
                            title = "مشاركة التقرير المالي PDF"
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
                when {
                    viaWhatsApp -> {
                        ReportExporter.shareToWhatsAppOrChooser(
                            context = context,
                            file = file,
                            mimeType = "application/pdf",
                            message = "ملخص العقود الإيجارية - ${state.settings.officeName}"
                        )
                    }
                    viaEmail -> {
                        ReportExporter.shareViaEmail(
                            context = context,
                            file = file,
                            mimeType = "application/pdf",
                            subject = "ملخص العقود الإيجارية - ${state.settings.officeName}",
                            body = "مرفق لكم ملخص العقود السارية والمنتهية والضمانات بتاريخ ${Formatters.formatDate(System.currentTimeMillis())}.",
                            recipientEmail = state.settings.companyEmail
                        )
                    }
                    else -> {
                        ReportExporter.shareFile(
                            context = context,
                            file = file,
                            mimeType = "application/pdf",
                            title = "مشاركة ملخص العقود PDF"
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
                val mime = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                if (viaWhatsApp) {
                    ReportExporter.shareToWhatsAppOrChooser(
                        context = context,
                        file = file,
                        mimeType = mime,
                        message = "كشف الحسابات Excel - ${state.settings.officeName}"
                    )
                } else {
                    ReportExporter.shareFile(
                        context = context,
                        file = file,
                        mimeType = mime,
                        title = "مشاركة ملف Excel"
                    )
                }
            } catch (_: Exception) {
                _toastMessage.emit("حدث خطأ أثناء إنشاء ملف Excel")
            } finally {
                _isExporting.value = false
            }
        }
    }

    fun exportSingleReceiptPdf(payment: PaymentEntity, viaWhatsApp: Boolean = false) {
        val state = uiState.value
        val context = getApplication<Application>()
        val tenantPhone = payment.tenantId?.let { tid -> state.tenants.find { it.id == tid }?.primaryPhone } ?: ""
        viewModelScope.launch {
            _isExporting.value = true
            try {
                val file = ReportExporter.generateSingleReceiptPdf(
                    context = context,
                    settings = state.settings,
                    payment = payment,
                    tenantPhone = tenantPhone
                )
                if (viaWhatsApp) {
                    ReportExporter.shareToWhatsAppOrChooser(
                        context = context,
                        file = file,
                        mimeType = "application/pdf",
                        message = "سند قبض رقم ${payment.receiptNumber} - ${payment.tenantNameSnapshot}"
                    )
                } else {
                    ReportExporter.shareFile(
                        context = context,
                        file = file,
                        mimeType = "application/pdf",
                        title = "مشاركة سند القبض ${payment.receiptNumber}"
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
    val tasks: List<TaskEventEntity>,
    val communicationTemplates: List<CommunicationTemplateEntity>,
    val userAccounts: List<UserAccountEntity>
)
