package com.example.data.local

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.room.withTransaction
import com.example.utils.BackupSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Calendar

data class CustomScheduleDraft(
    val id: Long = 0,
    val dueDateMillis: Long,
    val amount: Double,
    val label: String
)

class PropertyRepository(
    private val context: Context,
    private val database: AppDatabase,
    private val settingsDataStore: SettingsDataStore
) {
    private val propertyDao = database.propertyDao()
    private val unitDao = database.unitDao()
    private val tenantDao = database.tenantDao()
    private val customScheduleDao = database.customScheduleDao()
    private val paymentDao = database.paymentDao()
    private val expenseDao = database.expenseDao()
    private val marketingOfferDao = database.marketingOfferDao()
    private val taskEventDao = database.taskEventDao()
    private val communicationTemplateDao = database.communicationTemplateDao()
    private val userAccountDao = database.userAccountDao()

    val properties: Flow<List<PropertyEntity>> = propertyDao.getAllProperties()
    val units: Flow<List<UnitEntity>> = unitDao.getAllUnits()
    val tenants: Flow<List<TenantEntity>> = tenantDao.getAllTenants()
    val customSchedules: Flow<List<CustomScheduleItemEntity>> = customScheduleDao.getAllSchedules()
    val payments: Flow<List<PaymentEntity>> = paymentDao.getAllPayments()
    val expenses: Flow<List<ExpenseEntity>> = expenseDao.getAllExpenses()
    val marketingOffers: Flow<List<MarketingOfferEntity>> = marketingOfferDao.getAllOffers()
    val tasks: Flow<List<TaskEventEntity>> = taskEventDao.getAllTasks()
    val communicationTemplates: Flow<List<CommunicationTemplateEntity>> = communicationTemplateDao.getAllTemplates()
    val userAccounts: Flow<List<UserAccountEntity>> = userAccountDao.getAllUsers()
    val companySettings: Flow<CompanySettings> = settingsDataStore.settingsFlow

    suspend fun saveProperty(property: PropertyEntity): Long {
        return if (property.id == 0L) {
            propertyDao.insertProperty(property)
        } else {
            propertyDao.updateProperty(property)
            property.id
        }
    }

    suspend fun deleteProperty(property: PropertyEntity) {
        propertyDao.deleteProperty(property)
    }

    suspend fun saveUnit(unit: UnitEntity): Long {
        return if (unit.id == 0L) {
            unitDao.insertUnit(unit)
        } else {
            unitDao.updateUnit(unit)
            unit.id
        }
    }

    suspend fun deleteUnit(unit: UnitEntity) {
        unitDao.deleteUnit(unit)
    }

    suspend fun saveTenantWithSchedule(
        tenant: TenantEntity,
        customItems: List<CustomScheduleDraft>,
        generateInitialSchedulePayments: Boolean
    ): Long {
        return database.withTransaction {
            val previousTenant = if (tenant.id != 0L) tenantDao.getTenantById(tenant.id) else null

            if (previousTenant?.unitId != null && (previousTenant.unitId != tenant.unitId || !tenant.isActive)) {
                unitDao.updateUnitStatus(previousTenant.unitId, UnitStatus.VACANT.name)
            }

            val savedId = if (tenant.id == 0L) {
                tenantDao.insertTenant(tenant)
            } else {
                tenantDao.updateTenant(tenant)
                tenant.id
            }

            if (tenant.unitId != null && tenant.isActive) {
                unitDao.updateUnitStatus(tenant.unitId, UnitStatus.OCCUPIED.name)
            }

            customScheduleDao.deleteForTenant(savedId)
            if (tenant.cycleEnum == PaymentCycle.CUSTOM && customItems.isNotEmpty()) {
                customScheduleDao.insertAll(
                    customItems.map {
                        CustomScheduleItemEntity(
                            tenantId = savedId,
                            dueDateMillis = it.dueDateMillis,
                            amount = it.amount,
                            label = it.label.ifBlank { "دفعة مجدولة" }
                        )
                    }
                )
            }

            if (generateInitialSchedulePayments) {
                val unit = tenant.unitId?.let { unitDao.getUnitById(it) }
                val propName = ""
                val unitNum = unit?.unitNumber ?: ""
                val now = System.currentTimeMillis()
                val newPayments = mutableListOf<PaymentEntity>()

                if (tenant.id == 0L) {
                    if (tenant.brokerageFee > 0.0) {
                        newPayments.add(
                            PaymentEntity(
                                receiptNumber = generateReceiptNumber("FEE"),
                                tenantId = savedId,
                                tenantNameSnapshot = tenant.fullName,
                                propertyId = tenant.propertyId,
                                propertyNameSnapshot = propName,
                                unitId = tenant.unitId,
                                unitNumberSnapshot = unitNum,
                                category = PaymentCategory.BROKERAGE_FEE.name,
                                amount = tenant.brokerageFee,
                                dueDateMillis = tenant.leaseStartMillis,
                                status = PaymentStatus.PENDING.name,
                                notes = "عمولة السعي / الوساطة للعقد"
                            )
                        )
                    }

                    if (tenant.cycleEnum == PaymentCycle.CUSTOM && customItems.isNotEmpty()) {
                        customItems.forEachIndexed { idx, item ->
                            val status = if (item.dueDateMillis < now - DAY_MILLIS) {
                                PaymentStatus.OVERDUE.name
                            } else {
                                PaymentStatus.PENDING.name
                            }
                            newPayments.add(
                                PaymentEntity(
                                    receiptNumber = generateReceiptNumber("SCH-${idx + 1}"),
                                    tenantId = savedId,
                                    tenantNameSnapshot = tenant.fullName,
                                    propertyId = tenant.propertyId,
                                    propertyNameSnapshot = propName,
                                    unitId = tenant.unitId,
                                    unitNumberSnapshot = unitNum,
                                    category = PaymentCategory.RENT.name,
                                    amount = item.amount,
                                    dueDateMillis = item.dueDateMillis,
                                    status = status,
                                    notes = item.label
                                )
                            )
                        }
                    } else if (tenant.rentAmount > 0.0) {
                        newPayments.add(
                            PaymentEntity(
                                receiptNumber = generateReceiptNumber("RNT"),
                                tenantId = savedId,
                                tenantNameSnapshot = tenant.fullName,
                                propertyId = tenant.propertyId,
                                propertyNameSnapshot = propName,
                                unitId = tenant.unitId,
                                unitNumberSnapshot = unitNum,
                                category = PaymentCategory.RENT.name,
                                amount = tenant.rentAmount,
                                dueDateMillis = tenant.leaseStartMillis,
                                status = PaymentStatus.PENDING.name,
                                notes = "دفعة إيجار (${tenant.cycleEnum.arabicLabel})"
                            )
                        )
                    }
                }

                if (newPayments.isNotEmpty()) {
                    paymentDao.insertPayments(newPayments)
                }
            }

            savedId
        }
    }

    suspend fun renewTenantContract(tenant: TenantEntity, newEndMillis: Long, newRentAmount: Double) {
        database.withTransaction {
            val updated = tenant.copy(
                leaseEndMillis = newEndMillis,
                rentAmount = newRentAmount,
                isActive = true,
                evictionReason = "",
                evictedAtMillis = null
            )
            tenantDao.updateTenant(updated)
            tenant.unitId?.let { unitDao.updateUnitStatus(it, UnitStatus.OCCUPIED.name) }
        }
    }

    suspend fun deleteTenant(tenant: TenantEntity) {
        database.withTransaction {
            tenant.unitId?.let { unitId ->
                unitDao.updateUnitStatus(unitId, UnitStatus.VACANT.name)
            }
            tenantDao.deleteTenant(tenant)
        }
    }

    suspend fun vacateTenantUnit(
        tenant: TenantEntity,
        reason: String,
        applyCancellationFee: Boolean
    ) {
        database.withTransaction {
            tenant.unitId?.let { unitDao.updateUnitStatus(it, UnitStatus.VACANT.name) }
            tenantDao.updateTenant(
                tenant.copy(
                    isActive = false,
                    evictionReason = reason.trim(),
                    evictedAtMillis = System.currentTimeMillis()
                )
            )
            if (applyCancellationFee && tenant.earlyCancellationFee > 0.0) {
                val unit = tenant.unitId?.let { unitDao.getUnitById(it) }
                paymentDao.insertPayment(
                    PaymentEntity(
                        receiptNumber = generateReceiptNumber("PEN"),
                        tenantId = tenant.id,
                        tenantNameSnapshot = tenant.fullName,
                        propertyId = tenant.propertyId,
                        unitId = tenant.unitId,
                        unitNumberSnapshot = unit?.unitNumber ?: "",
                        category = PaymentCategory.CANCELLATION_FEE.name,
                        amount = tenant.earlyCancellationFee,
                        dueDateMillis = System.currentTimeMillis(),
                        status = PaymentStatus.PENDING.name,
                        notes = if (reason.isNotBlank()) "رسوم إلغاء مبكر - سبب الإخلاء: ${reason.trim()}" else "شرط جزائي / رسوم إلغاء مبكر للعقد"
                    )
                )
            }
        }
    }

    suspend fun terminateContractWithPenalty(
        tenant: TenantEntity,
        applyCancellationFee: Boolean
    ) = vacateTenantUnit(tenant, "", applyCancellationFee)

    suspend fun savePayment(payment: PaymentEntity): Long {
        val normalized = if (payment.receiptNumber.isBlank()) {
            payment.copy(receiptNumber = generateReceiptNumber("REC"))
        } else {
            payment
        }
        return if (normalized.id == 0L) {
            paymentDao.insertPayment(normalized)
        } else {
            paymentDao.updatePayment(normalized)
            normalized.id
        }
    }

    suspend fun markPaymentPaid(payment: PaymentEntity) {
        paymentDao.updatePayment(
            payment.copy(
                status = PaymentStatus.PAID.name,
                paidDateMillis = System.currentTimeMillis()
            )
        )
    }

    suspend fun deletePayment(payment: PaymentEntity) {
        paymentDao.deletePayment(payment)
    }

    suspend fun saveExpense(expense: ExpenseEntity): Long {
        return if (expense.id == 0L) {
            expenseDao.insertExpense(expense)
        } else {
            expenseDao.updateExpense(expense)
            expense.id
        }
    }

    suspend fun markExpensePaid(expense: ExpenseEntity) {
        expenseDao.updateExpense(expense.copy(status = ExpenseStatus.PAID.name))
    }

    suspend fun deleteExpense(expense: ExpenseEntity) {
        expenseDao.deleteExpense(expense)
    }

    // --- Marketing Offers ---
    suspend fun saveMarketingOffer(offer: MarketingOfferEntity): Long {
        return if (offer.id == 0L) {
            marketingOfferDao.insertOffer(offer)
        } else {
            marketingOfferDao.updateOffer(offer)
            offer.id
        }
    }

    suspend fun deleteMarketingOffer(offer: MarketingOfferEntity) {
        marketingOfferDao.deleteOffer(offer)
    }

    // --- Calendar Tasks & Events ---
    suspend fun saveTask(task: TaskEventEntity): Long {
        return if (task.id == 0L) {
            taskEventDao.insertTask(task)
        } else {
            taskEventDao.updateTask(task)
            task.id
        }
    }

    suspend fun toggleTaskCompleted(task: TaskEventEntity) {
        taskEventDao.updateTask(task.copy(isCompleted = !task.isCompleted))
    }

    suspend fun deleteTask(task: TaskEventEntity) {
        taskEventDao.deleteTask(task)
    }

    // --- Communication Templates ---
    suspend fun saveCommunicationTemplate(template: CommunicationTemplateEntity): Long {
        return if (template.id == 0L) {
            communicationTemplateDao.insertTemplate(template)
        } else {
            communicationTemplateDao.updateTemplate(template)
            template.id
        }
    }

    suspend fun deleteCommunicationTemplate(template: CommunicationTemplateEntity) {
        communicationTemplateDao.deleteTemplate(template)
    }

    suspend fun seedDefaultTemplatesIfEmpty() {
        if (communicationTemplateDao.getTemplateCount() > 0) return
        communicationTemplateDao.insertTemplates(
            listOf(
                CommunicationTemplateEntity(
                    title = "تذكير بموعد سداد الإيجار",
                    category = TemplateCategory.RENT_REMINDER.name,
                    body = "السلام عليكم {الاسم}، نود تذكيركم بقرب موعد استحقاق دفعة الإيجار الخاصة بـ {العقار} - وحدة {الوحدة} بمبلغ {المبلغ}. شاكرين تعاونكم الدائم."
                ),
                CommunicationTemplateEntity(
                    title = "إشعار تأخر عن السداد",
                    category = TemplateCategory.OVERDUE_NOTICE.name,
                    body = "مرحباً {الاسم}، نلفت عنايتكم إلى وجود دفعة إيجار متأخرة لوحدة {الوحدة} في {العقار} بقيمة {المبلغ}. يرجى المبادرة بالسداد وإرسال إيصال التحويل."
                ),
                CommunicationTemplateEntity(
                    title = "دعوة لتجديد عقد الإيجار",
                    category = TemplateCategory.RENEWAL.name,
                    body = "عزيزي المستأجر {الاسم}، يقترب عقد الإيجار الخاص بـ {العقار} (وحدة {الوحدة}) من الانتهاء. نرجو التواصل معنا لتأكيد الرغبة في التجديد للفترة القادمة."
                ),
                CommunicationTemplateEntity(
                    title = "رسالة ترحيب بمستأجر جديد",
                    category = TemplateCategory.WELCOME.name,
                    body = "أهلاً بكم {الاسم} في {العقار} - وحدة {الوحدة}. نتمنى لكم إقامة مريحة وموفقة، ويسعدنا تواصلكم لأي استفسار أو طلب صيانة."
                ),
                CommunicationTemplateEntity(
                    title = "إشعار موعد صيانة دورية",
                    category = TemplateCategory.MAINTENANCE.name,
                    body = "السلام عليكم {الاسم}، نود إشعاركم بوجود زيارة لفريق الصيانة في {العقار} - وحدة {الوحدة}. يرجى تأكيد الموعد المناسب لتواجدكم."
                )
            )
        )
    }

    suspend fun updateCompanyInfo(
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
    ) = settingsDataStore.updateCompanyInfo(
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

    suspend fun updateAppPreferences(
        languageCode: String,
        dateFormatPattern: String,
        numberFormatMode: String,
        countryCode: String,
        currencyCode: String,
        currencySymbol: String
    ) = settingsDataStore.updateAppPreferences(
        languageCode = languageCode,
        dateFormatPattern = dateFormatPattern,
        numberFormatMode = numberFormatMode,
        countryCode = countryCode,
        currencyCode = currencyCode,
        currencySymbol = currencySymbol
    )

    suspend fun updateLogoPath(path: String) = settingsDataStore.updateLogoPath(path)

    suspend fun updatePinSecurity(enabled: Boolean, pinCode: String) =
        settingsDataStore.updatePinSecurity(enabled, pinCode)

    suspend fun updateTheme(themeKey: String) = settingsDataStore.updateTheme(themeKey)

    suspend fun updateThemeMode(themeMode: String) = settingsDataStore.updateThemeMode(themeMode)

    suspend fun updateUseDynamicColor(enabled: Boolean) = settingsDataStore.updateUseDynamicColor(enabled)

    suspend fun updateLastBackupMillis(millis: Long) = settingsDataStore.updateLastBackupMillis(millis)

    suspend fun updateLeadRoutingSettings(leadRecipientPhone: String, leadGroupLink: String) =
        settingsDataStore.updateLeadRoutingSettings(leadRecipientPhone, leadGroupLink)

    suspend fun updateFontPreference(
        appFontKey: String,
        customFontPath: String? = null,
        customFontName: String? = null
    ) = settingsDataStore.updateFontPreference(appFontKey, customFontPath, customFontName)

    suspend fun copyCustomFontFromUri(uri: Uri): Pair<String, String>? =
        withContext(Dispatchers.IO) {
            try {
                val resolver = context.contentResolver
                var displayName = "خط مخصص"
                resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) {
                            val rawName = cursor.getString(idx).orEmpty()
                            if (rawName.isNotBlank()) {
                                displayName = rawName.substringBeforeLast('.')
                            }
                        }
                    }
                }
                val ext = resolver.getType(uri)?.let { mime ->
                    when {
                        mime.contains("otf", ignoreCase = true) -> "otf"
                        else -> "ttf"
                    }
                } ?: "ttf"
                val dir = File(context.filesDir, "custom_fonts").apply {
                    if (!exists()) mkdirs()
                    listFiles()?.forEach { it.delete() }
                }
                val destFile = File(dir, "custom_font_${System.currentTimeMillis()}.$ext")
                resolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(destFile).use { output ->
                        input.copyTo(output)
                    }
                } ?: return@withContext null

                // Validate font file can be parsed into a Typeface
                val parsed = Typeface.createFromFile(destFile)
                if (parsed == null || destFile.length() == 0L) {
                    destFile.delete()
                    return@withContext null
                }
                destFile.absolutePath to displayName
            } catch (_: Exception) {
                null
            }
        }

    suspend fun updateReceiptAndReportPreferences(
        receiptTemplateStyle: String,
        receiptShowLogo: Boolean,
        receiptShowTaxInfo: Boolean,
        receiptShowTenantPhone: Boolean,
        receiptShowUnitDetails: Boolean,
        receiptShowNotes: Boolean,
        reportShowSummaryCards: Boolean,
        reportShowExpensesSection: Boolean,
        reportShowContractsSection: Boolean
    ) = settingsDataStore.updateReceiptAndReportPreferences(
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

    // --- User Accounts ---
    suspend fun saveUserAccount(user: UserAccountEntity, makeCurrent: Boolean): Long {
        val savedId = database.withTransaction {
            if (makeCurrent) {
                userAccountDao.clearCurrentFlags()
            }
            val entity = user.copy(isCurrent = makeCurrent || user.isCurrent)
            if (entity.id == 0L) {
                userAccountDao.insertUser(entity)
            } else {
                userAccountDao.updateUser(entity)
                entity.id
            }
        }
        if (makeCurrent) {
            settingsDataStore.updateOwnerName(user.fullName)
        }
        return savedId
    }

    suspend fun switchActiveUser(user: UserAccountEntity) {
        database.withTransaction {
            userAccountDao.clearCurrentFlags()
            userAccountDao.setCurrentUser(user.id)
        }
        settingsDataStore.updateOwnerName(user.fullName)
    }

    suspend fun deleteUserAccount(user: UserAccountEntity) {
        userAccountDao.deleteUser(user)
    }

    suspend fun restoreBackupSnapshot(snapshot: BackupSnapshot) {
        database.withTransaction {
            userAccountDao.deleteAll()
            communicationTemplateDao.deleteAll()
            taskEventDao.deleteAll()
            marketingOfferDao.deleteAll()
            expenseDao.deleteAll()
            paymentDao.deleteAll()
            customScheduleDao.deleteAll()
            tenantDao.deleteAll()
            unitDao.deleteAll()
            propertyDao.deleteAll()

            snapshot.properties.forEach { propertyDao.insertProperty(it) }
            if (snapshot.units.isNotEmpty()) unitDao.insertUnits(snapshot.units)
            snapshot.tenants.forEach { tenantDao.insertTenant(it) }
            if (snapshot.customSchedules.isNotEmpty()) customScheduleDao.insertAll(snapshot.customSchedules)
            if (snapshot.payments.isNotEmpty()) paymentDao.insertPayments(snapshot.payments)
            if (snapshot.expenses.isNotEmpty()) expenseDao.insertExpenses(snapshot.expenses)
            if (snapshot.marketingOffers.isNotEmpty()) marketingOfferDao.insertOffers(snapshot.marketingOffers)
            if (snapshot.tasks.isNotEmpty()) taskEventDao.insertTasks(snapshot.tasks)
            if (snapshot.communicationTemplates.isNotEmpty()) communicationTemplateDao.insertTemplates(snapshot.communicationTemplates)
            if (snapshot.userAccounts.isNotEmpty()) userAccountDao.insertUsers(snapshot.userAccounts)
        }
        settingsDataStore.restoreFromBackup(snapshot.settings)
        settingsDataStore.updateLastBackupMillis(System.currentTimeMillis())
    }

    suspend fun completeOnboarding(
        ownerName: String,
        officeName: String,
        pinEnabled: Boolean,
        pinCode: String
    ) {
        settingsDataStore.completeOnboarding(ownerName, officeName, pinEnabled, pinCode)
        if (ownerName.isNotBlank()) {
            database.withTransaction {
                userAccountDao.clearCurrentFlags()
                userAccountDao.insertUser(
                    UserAccountEntity(
                        fullName = ownerName.trim(),
                        phone = "",
                        role = UserRole.OWNER.name,
                        pinCode = if (pinEnabled) pinCode else "",
                        isCurrent = true
                    )
                )
            }
        }
    }

    suspend fun copyUriToInternalFile(uri: Uri, prefix: String): Pair<String, String>? =
        withContext(Dispatchers.IO) {
            try {
                val resolver = context.contentResolver
                val mimeType = resolver.getType(uri) ?: "application/octet-stream"
                val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType)
                    ?: if (mimeType.contains("pdf")) "pdf" else "jpg"
                val dir = File(context.filesDir, "documents").apply { if (!exists()) mkdirs() }
                val destFile = File(dir, "${prefix}_${System.currentTimeMillis()}.$ext")
                resolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(destFile).use { output ->
                        input.copyTo(output)
                    }
                } ?: return@withContext null
                destFile.absolutePath to mimeType
            } catch (_: Exception) {
                null
            }
        }

    suspend fun clearAllData() {
        database.withTransaction {
            communicationTemplateDao.deleteAll()
            taskEventDao.deleteAll()
            marketingOfferDao.deleteAll()
            expenseDao.deleteAll()
            paymentDao.deleteAll()
            customScheduleDao.deleteAll()
            tenantDao.deleteAll()
            unitDao.deleteAll()
            propertyDao.deleteAll()
        }
    }

    suspend fun wipeAllDataAndAccounts() {
        database.withTransaction {
            userAccountDao.deleteAll()
            communicationTemplateDao.deleteAll()
            taskEventDao.deleteAll()
            marketingOfferDao.deleteAll()
            expenseDao.deleteAll()
            paymentDao.deleteAll()
            customScheduleDao.deleteAll()
            tenantDao.deleteAll()
            unitDao.deleteAll()
            propertyDao.deleteAll()
        }
        withContext(Dispatchers.IO) {
            File(context.filesDir, "documents").deleteRecursively()
            File(context.filesDir, "custom_fonts").deleteRecursively()
            File(context.cacheDir, "reports").deleteRecursively()
            File(context.cacheDir, "backups").deleteRecursively()
        }
        settingsDataStore.clearAllSettings()
    }

    suspend fun seedDemoPortfolio() {
        database.withTransaction {
            taskEventDao.deleteAll()
            marketingOfferDao.deleteAll()
            expenseDao.deleteAll()
            paymentDao.deleteAll()
            customScheduleDao.deleteAll()
            tenantDao.deleteAll()
            unitDao.deleteAll()
            propertyDao.deleteAll()

            val p1Id = propertyDao.insertProperty(
                PropertyEntity(
                    name = "برج النخيل السكني",
                    location = "الرياض - حي الملقا",
                    propertyType = PropertyType.APARTMENT_BUILDING.name,
                    expectedUnitsCount = 4
                )
            )
            val p2Id = propertyDao.insertProperty(
                PropertyEntity(
                    name = "مجمع الياسمين فلل",
                    location = "جدة - حي الشاطئ",
                    propertyType = PropertyType.VILLA_COMPLEX.name,
                    expectedUnitsCount = 2
                )
            )

            val u1 = unitDao.insertUnit(
                UnitEntity(
                    propertyId = p1Id,
                    unitNumber = "101",
                    floor = "الأول",
                    status = UnitStatus.OCCUPIED.name,
                    rentAmount = 36000.0,
                    rentBasis = RentBasis.ANNUAL.name
                )
            )
            val u2 = unitDao.insertUnit(
                UnitEntity(
                    propertyId = p1Id,
                    unitNumber = "102",
                    floor = "الأول",
                    status = UnitStatus.OCCUPIED.name,
                    rentAmount = 3200.0,
                    rentBasis = RentBasis.MONTHLY.name
                )
            )
            unitDao.insertUnit(
                UnitEntity(
                    propertyId = p1Id,
                    unitNumber = "201",
                    floor = "الثاني",
                    status = UnitStatus.VACANT.name,
                    rentAmount = 38000.0,
                    rentBasis = RentBasis.ANNUAL.name
                )
            )
            val u4 = unitDao.insertUnit(
                UnitEntity(
                    propertyId = p2Id,
                    unitNumber = "فيلا 4",
                    floor = "أرضي + أول",
                    status = UnitStatus.OCCUPIED.name,
                    rentAmount = 85000.0,
                    rentBasis = RentBasis.ANNUAL.name
                )
            )

            val cal = Calendar.getInstance()
            val now = cal.timeInMillis
            val monthAgo = (cal.clone() as Calendar).apply { add(Calendar.MONTH, -2) }.timeInMillis
            val yearAgo = (cal.clone() as Calendar).apply { add(Calendar.MONTH, -13) }.timeInMillis
            val in15Days = (cal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 15) }.timeInMillis
            val in10Months = (cal.clone() as Calendar).apply { add(Calendar.MONTH, 10) }.timeInMillis
            val in4Months = (cal.clone() as Calendar).apply { add(Calendar.MONTH, 4) }.timeInMillis
            val nextMonth = (cal.clone() as Calendar).apply { add(Calendar.MONTH, 1) }.timeInMillis
            val tenDaysAgo = (cal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -10) }.timeInMillis

            val t1 = tenantDao.insertTenant(
                TenantEntity(
                    fullName = "عبدالله محمد العتيبي",
                    primaryPhone = "0551234567",
                    secondaryPhone = "0509876543",
                    nationalIdNumber = "1088442211",
                    ejarContractNumber = "EJ-102948571",
                    unitId = u1,
                    propertyId = p1Id,
                    leaseStartMillis = monthAgo,
                    leaseEndMillis = in15Days,
                    rentAmount = 18000.0,
                    paymentCycle = PaymentCycle.SEMI_ANNUALLY.name,
                    brokerageFee = 900.0,
                    earlyCancellationFee = 3000.0,
                    hasAc = true,
                    includesElectricity = false,
                    electricityMeterNumber = "ELEC-40192837",
                    includesWater = true,
                    waterMeterNumber = ""
                )
            )
            val t2 = tenantDao.insertTenant(
                TenantEntity(
                    fullName = "فهد خالد القحطاني",
                    primaryPhone = "0543322110",
                    secondaryPhone = "0567788990",
                    nationalIdNumber = "1099331122",
                    ejarContractNumber = "EJ-103847210",
                    unitId = u2,
                    propertyId = p1Id,
                    leaseStartMillis = monthAgo,
                    leaseEndMillis = in10Months,
                    rentAmount = 3200.0,
                    paymentCycle = PaymentCycle.MONTHLY.name,
                    brokerageFee = 500.0,
                    earlyCancellationFee = 1500.0,
                    hasAc = true,
                    includesElectricity = false,
                    electricityMeterNumber = "ELEC-40192899",
                    includesWater = false,
                    waterMeterNumber = "WAT-883201"
                )
            )
            val t3 = tenantDao.insertTenant(
                TenantEntity(
                    fullName = "سارة عبدالعزيز الدوسري",
                    primaryPhone = "0534455667",
                    secondaryPhone = "0556677889",
                    nationalIdNumber = "1077223344",
                    ejarContractNumber = "EJ-209184552",
                    unitId = u4,
                    propertyId = p2Id,
                    leaseStartMillis = monthAgo,
                    leaseEndMillis = in10Months,
                    rentAmount = 85000.0,
                    paymentCycle = PaymentCycle.CUSTOM.name,
                    brokerageFee = 2125.0,
                    earlyCancellationFee = 5000.0,
                    hasAc = false,
                    includesElectricity = false,
                    electricityMeterNumber = "ELEC-99100231",
                    includesWater = false,
                    waterMeterNumber = "WAT-774120"
                )
            )
            // Archived / Ended historical contract for Archive showcase
            tenantDao.insertTenant(
                TenantEntity(
                    fullName = "ناصر سالم الشهري",
                    primaryPhone = "0501122334",
                    nationalIdNumber = "1066554433",
                    unitId = null,
                    propertyId = p1Id,
                    leaseStartMillis = yearAgo,
                    leaseEndMillis = monthAgo,
                    rentAmount = 34000.0,
                    paymentCycle = PaymentCycle.ANNUALLY.name,
                    isActive = false,
                    notes = "عقد منتهي ومؤرشف"
                )
            )

            customScheduleDao.insertAll(
                listOf(
                    CustomScheduleItemEntity(tenantId = t3, dueDateMillis = monthAgo, amount = 45000.0, label = "الدفعة الأولى"),
                    CustomScheduleItemEntity(tenantId = t3, dueDateMillis = in4Months, amount = 40000.0, label = "الدفعة الثانية")
                )
            )

            paymentDao.insertPayments(
                listOf(
                    PaymentEntity(
                        receiptNumber = "REC-2601",
                        tenantId = t1,
                        tenantNameSnapshot = "عبدالله محمد العتيبي",
                        propertyId = p1Id,
                        propertyNameSnapshot = "برج النخيل السكني",
                        unitId = u1,
                        unitNumberSnapshot = "101",
                        category = PaymentCategory.RENT.name,
                        amount = 18000.0,
                        dueDateMillis = monthAgo,
                        paidDateMillis = monthAgo,
                        status = PaymentStatus.PAID.name,
                        paymentMethod = PaymentMethod.BANK_TRANSFER.name,
                        notes = "دفعة إيجار نصف سنوية أولى"
                    ),
                    PaymentEntity(
                        receiptNumber = "FEE-2602",
                        tenantId = t1,
                        tenantNameSnapshot = "عبدالله محمد العتيبي",
                        propertyId = p1Id,
                        propertyNameSnapshot = "برج النخيل السكني",
                        unitId = u1,
                        unitNumberSnapshot = "101",
                        category = PaymentCategory.BROKERAGE_FEE.name,
                        amount = 900.0,
                        dueDateMillis = monthAgo,
                        paidDateMillis = monthAgo,
                        status = PaymentStatus.PAID.name,
                        paymentMethod = PaymentMethod.MADA.name,
                        notes = "عمولة السعي والوساطة"
                    ),
                    PaymentEntity(
                        receiptNumber = "REC-2603",
                        tenantId = t2,
                        tenantNameSnapshot = "فهد خالد القحطاني",
                        propertyId = p1Id,
                        propertyNameSnapshot = "برج النخيل السكني",
                        unitId = u2,
                        unitNumberSnapshot = "102",
                        category = PaymentCategory.RENT.name,
                        amount = 3200.0,
                        dueDateMillis = tenDaysAgo,
                        status = PaymentStatus.OVERDUE.name,
                        paymentMethod = PaymentMethod.BANK_TRANSFER.name,
                        notes = "إيجار الشهر الحالي"
                    ),
                    PaymentEntity(
                        receiptNumber = "REC-2604",
                        tenantId = t3,
                        tenantNameSnapshot = "سارة عبدالعزيز الدوسري",
                        propertyId = p2Id,
                        propertyNameSnapshot = "مجمع الياسمين فلل",
                        unitId = u4,
                        unitNumberSnapshot = "فيلا 4",
                        category = PaymentCategory.RENT.name,
                        amount = 45000.0,
                        dueDateMillis = monthAgo,
                        paidDateMillis = monthAgo,
                        status = PaymentStatus.PAID.name,
                        paymentMethod = PaymentMethod.BANK_TRANSFER.name,
                        notes = "الدفعة الأولى - جدول مخصص"
                    ),
                    PaymentEntity(
                        receiptNumber = "REC-2605",
                        tenantId = t3,
                        tenantNameSnapshot = "سارة عبدالعزيز الدوسري",
                        propertyId = p2Id,
                        propertyNameSnapshot = "مجمع الياسمين فلل",
                        unitId = u4,
                        unitNumberSnapshot = "فيلا 4",
                        category = PaymentCategory.ADVANCE.name,
                        amount = 5000.0,
                        dueDateMillis = nextMonth,
                        status = PaymentStatus.PENDING.name,
                        paymentMethod = PaymentMethod.BANK_TRANSFER.name,
                        notes = "تأمين مسترد"
                    ),
                    PaymentEntity(
                        receiptNumber = "FEE-2606",
                        tenantId = t3,
                        tenantNameSnapshot = "سارة عبدالعزيز الدوسري",
                        propertyId = p2Id,
                        propertyNameSnapshot = "مجمع الياسمين فلل",
                        unitId = u4,
                        unitNumberSnapshot = "فيلا 4",
                        category = PaymentCategory.BROKERAGE_FEE.name,
                        amount = 2125.0,
                        dueDateMillis = now,
                        paidDateMillis = now,
                        status = PaymentStatus.PAID.name,
                        paymentMethod = PaymentMethod.BANK_TRANSFER.name,
                        notes = "عمولة سعي 2.5%"
                    )
                )
            )

            expenseDao.insertExpenses(
                listOf(
                    ExpenseEntity(
                        title = "صيانة مصعد برج النخيل الدورية",
                        category = ExpenseCategory.MAINTENANCE.name,
                        propertyId = p1Id,
                        propertyNameSnapshot = "برج النخيل السكني",
                        amount = 1450.0,
                        dateMillis = tenDaysAgo,
                        vendorName = "مؤسسة المصاعد الحديثة",
                        status = ExpenseStatus.PAID.name,
                        notes = "فحص دوري وتغيير حساسات الباب"
                    ),
                    ExpenseEntity(
                        title = "فاتورة مياه المجمع المشتركة",
                        category = ExpenseCategory.UTILITIES.name,
                        propertyId = p2Id,
                        propertyNameSnapshot = "مجمع الياسمين فلل",
                        amount = 680.0,
                        dateMillis = now,
                        vendorName = "شركة المياه الوطنية",
                        status = ExpenseStatus.PENDING.name,
                        notes = "استهلاك الربع الحالي"
                    )
                )
            )
        }
    }

    private fun generateReceiptNumber(prefix: String): String {
        val tail = (System.currentTimeMillis() % 100000).toString().padStart(5, '0')
        return "$prefix-$tail"
    }

    companion object {
        private const val DAY_MILLIS = 86_400_000L
    }
}
