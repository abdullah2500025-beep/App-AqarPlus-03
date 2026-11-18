package com.example.utils

import com.example.data.local.CommunicationTemplateEntity
import com.example.data.local.CompanySettings
import com.example.data.local.CustomScheduleItemEntity
import com.example.data.local.ExpenseEntity
import com.example.data.local.MarketingOfferEntity
import com.example.data.local.PaymentEntity
import com.example.data.local.PropertyEntity
import com.example.data.local.TaskEventEntity
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.data.local.UserAccountEntity
import org.json.JSONArray
import org.json.JSONObject

data class BackupSnapshot(
    val exportedAtMillis: Long,
    val settings: CompanySettings,
    val properties: List<PropertyEntity>,
    val units: List<UnitEntity>,
    val tenants: List<TenantEntity>,
    val customSchedules: List<CustomScheduleItemEntity>,
    val payments: List<PaymentEntity>,
    val expenses: List<ExpenseEntity>,
    val marketingOffers: List<MarketingOfferEntity> = emptyList(),
    val tasks: List<TaskEventEntity> = emptyList(),
    val communicationTemplates: List<CommunicationTemplateEntity> = emptyList(),
    val userAccounts: List<UserAccountEntity> = emptyList()
)

object BackupManager {

    private const val SCHEMA_VERSION = 5

    fun encodeToJson(snapshot: BackupSnapshot): String {
        val root = JSONObject()
        root.put("schemaVersion", SCHEMA_VERSION)
        root.put("app", "EmeraldEstate")
        root.put("exportedAtMillis", snapshot.exportedAtMillis)

        root.put("settings", JSONObject().apply {
            put("officeName", snapshot.settings.officeName)
            put("ownerName", snapshot.settings.ownerName)
            put("companyPhone", snapshot.settings.companyPhone)
            put("companyEmail", snapshot.settings.companyEmail)
            put("companyAddress", snapshot.settings.companyAddress)
            put("countryCode", snapshot.settings.countryCode)
            put("currencyCode", snapshot.settings.currencyCode)
            put("currencySymbol", snapshot.settings.currencySymbol)
            put("crNumber", snapshot.settings.crNumber)
            put("vatNumber", snapshot.settings.vatNumber)
            put("taxRatePercent", snapshot.settings.taxRatePercent)
            put("receiptFooterNote", snapshot.settings.receiptFooterNote)
            put("themeKey", snapshot.settings.themeKey)
            put("themeMode", snapshot.settings.themeMode)
            put("useDynamicColor", snapshot.settings.useDynamicColor)
            put("languageCode", snapshot.settings.languageCode)
            put("dateFormatPattern", snapshot.settings.dateFormatPattern)
            put("numberFormatMode", snapshot.settings.numberFormatMode)
            put("leadRecipientPhone", snapshot.settings.leadRecipientPhone)
            put("leadGroupLink", snapshot.settings.leadGroupLink)
            put("receiptTemplateStyle", snapshot.settings.receiptTemplateStyle)
            put("receiptShowLogo", snapshot.settings.receiptShowLogo)
            put("receiptShowTaxInfo", snapshot.settings.receiptShowTaxInfo)
            put("receiptShowTenantPhone", snapshot.settings.receiptShowTenantPhone)
            put("receiptShowUnitDetails", snapshot.settings.receiptShowUnitDetails)
            put("receiptShowNotes", snapshot.settings.receiptShowNotes)
            put("reportShowSummaryCards", snapshot.settings.reportShowSummaryCards)
            put("reportShowExpensesSection", snapshot.settings.reportShowExpensesSection)
            put("reportShowContractsSection", snapshot.settings.reportShowContractsSection)
            put("appFontKey", snapshot.settings.appFontKey)
            put("customFontName", snapshot.settings.customFontName)
        })

        root.put("properties", JSONArray().apply {
            snapshot.properties.forEach { p ->
                put(JSONObject().apply {
                    put("id", p.id)
                    put("name", p.name)
                    put("location", p.location)
                    put("propertyType", p.propertyType)
                    put("expectedUnitsCount", p.expectedUnitsCount)
                    put("notes", p.notes)
                    put("createdAt", p.createdAt)
                })
            }
        })

        root.put("units", JSONArray().apply {
            snapshot.units.forEach { u ->
                put(JSONObject().apply {
                    put("id", u.id)
                    put("propertyId", u.propertyId)
                    put("unitNumber", u.unitNumber)
                    put("floor", u.floor)
                    put("status", u.status)
                    put("rentAmount", u.rentAmount)
                    put("rentBasis", u.rentBasis)
                    put("notes", u.notes)
                })
            }
        })

        root.put("tenants", JSONArray().apply {
            snapshot.tenants.forEach { t ->
                put(JSONObject().apply {
                    put("id", t.id)
                    put("fullName", t.fullName)
                    put("primaryPhone", t.primaryPhone)
                    put("secondaryPhone", t.secondaryPhone)
                    put("nationalIdNumber", t.nationalIdNumber)
                    put("unitId", t.unitId ?: JSONObject.NULL)
                    put("propertyId", t.propertyId ?: JSONObject.NULL)
                    put("leaseStartMillis", t.leaseStartMillis)
                    put("leaseEndMillis", t.leaseEndMillis)
                    put("rentAmount", t.rentAmount)
                    put("paymentCycle", t.paymentCycle)
                    put("brokerageFee", t.brokerageFee)
                    put("earlyCancellationFee", t.earlyCancellationFee)
                    put("securityDeposit", t.securityDeposit)
                    put("birthDateMillis", t.birthDateMillis ?: JSONObject.NULL)
                    put("idDocumentPath", t.idDocumentPath)
                    put("contractDocumentPath", t.contractDocumentPath)
                    put("contractDocumentMime", t.contractDocumentMime)
                    put("isActive", t.isActive)
                    put("notes", t.notes)
                    put("evictionReason", t.evictionReason)
                    put("evictedAtMillis", t.evictedAtMillis ?: JSONObject.NULL)
                    put("extraDocumentsJoined", t.extraDocumentsJoined)
                    put("ejarContractNumber", t.ejarContractNumber)
                    put("hasAc", t.hasAc)
                    put("includesElectricity", t.includesElectricity)
                    put("electricityMeterNumber", t.electricityMeterNumber)
                    put("includesWater", t.includesWater)
                    put("waterMeterNumber", t.waterMeterNumber)
                    put("createdAt", t.createdAt)
                })
            }
        })

        root.put("customSchedules", JSONArray().apply {
            snapshot.customSchedules.forEach { s ->
                put(JSONObject().apply {
                    put("id", s.id)
                    put("tenantId", s.tenantId)
                    put("dueDateMillis", s.dueDateMillis)
                    put("amount", s.amount)
                    put("label", s.label)
                })
            }
        })

        root.put("payments", JSONArray().apply {
            snapshot.payments.forEach { pay ->
                put(JSONObject().apply {
                    put("id", pay.id)
                    put("receiptNumber", pay.receiptNumber)
                    put("tenantId", pay.tenantId ?: JSONObject.NULL)
                    put("tenantNameSnapshot", pay.tenantNameSnapshot)
                    put("propertyId", pay.propertyId ?: JSONObject.NULL)
                    put("propertyNameSnapshot", pay.propertyNameSnapshot)
                    put("unitId", pay.unitId ?: JSONObject.NULL)
                    put("unitNumberSnapshot", pay.unitNumberSnapshot)
                    put("category", pay.category)
                    put("amount", pay.amount)
                    put("dueDateMillis", pay.dueDateMillis)
                    put("paidDateMillis", pay.paidDateMillis ?: JSONObject.NULL)
                    put("status", pay.status)
                    put("paymentMethod", pay.paymentMethod)
                    put("notes", pay.notes)
                    put("createdAt", pay.createdAt)
                })
            }
        })

        root.put("expenses", JSONArray().apply {
            snapshot.expenses.forEach { e ->
                put(JSONObject().apply {
                    put("id", e.id)
                    put("title", e.title)
                    put("category", e.category)
                    put("propertyId", e.propertyId ?: JSONObject.NULL)
                    put("propertyNameSnapshot", e.propertyNameSnapshot)
                    put("unitId", e.unitId ?: JSONObject.NULL)
                    put("unitNumberSnapshot", e.unitNumberSnapshot)
                    put("amount", e.amount)
                    put("dateMillis", e.dateMillis)
                    put("vendorName", e.vendorName)
                    put("status", e.status)
                    put("notes", e.notes)
                    put("createdAt", e.createdAt)
                })
            }
        })

        root.put("marketingOffers", JSONArray().apply {
            snapshot.marketingOffers.forEach { m ->
                put(JSONObject().apply {
                    put("id", m.id)
                    put("title", m.title)
                    put("propertyId", m.propertyId ?: JSONObject.NULL)
                    put("propertyNameSnapshot", m.propertyNameSnapshot)
                    put("unitId", m.unitId ?: JSONObject.NULL)
                    put("unitNumberSnapshot", m.unitNumberSnapshot)
                    put("rentAmount", m.rentAmount)
                    put("offerMessage", m.offerMessage)
                    put("photoPathsJoined", m.photoPathsJoined)
                    put("videoPath", m.videoPath)
                    put("createdAt", m.createdAt)
                })
            }
        })

        root.put("tasks", JSONArray().apply {
            snapshot.tasks.forEach { t ->
                put(JSONObject().apply {
                    put("id", t.id)
                    put("title", t.title)
                    put("category", t.category)
                    put("dueDateMillis", t.dueDateMillis)
                    put("isCompleted", t.isCompleted)
                    put("notes", t.notes)
                    put("createdAt", t.createdAt)
                })
            }
        })

        root.put("communicationTemplates", JSONArray().apply {
            snapshot.communicationTemplates.forEach { c ->
                put(JSONObject().apply {
                    put("id", c.id)
                    put("title", c.title)
                    put("category", c.category)
                    put("body", c.body)
                    put("createdAt", c.createdAt)
                })
            }
        })

        root.put("userAccounts", JSONArray().apply {
            snapshot.userAccounts.forEach { u ->
                put(JSONObject().apply {
                    put("id", u.id)
                    put("fullName", u.fullName)
                    put("phone", u.phone)
                    put("email", u.email)
                    put("role", u.role)
                    put("pinCode", u.pinCode)
                    put("isCurrent", u.isCurrent)
                    put("createdAt", u.createdAt)
                })
            }
        })

        return root.toString(2)
    }

    fun decodeFromJson(jsonText: String): BackupSnapshot {
        val root = JSONObject(jsonText)
        val settingsObj = root.optJSONObject("settings") ?: JSONObject()
        val settings = CompanySettings(
            officeName = settingsObj.optString("officeName", "Aqar Plus | عقار بلس"),
            ownerName = settingsObj.optString("ownerName", ""),
            companyPhone = settingsObj.optString("companyPhone", ""),
            companyEmail = settingsObj.optString("companyEmail", ""),
            companyAddress = settingsObj.optString("companyAddress", ""),
            countryCode = settingsObj.optString("countryCode", "SA"),
            currencyCode = settingsObj.optString("currencyCode", "SAR"),
            currencySymbol = settingsObj.optString("currencySymbol", "ر.س"),
            crNumber = settingsObj.optString("crNumber", ""),
            vatNumber = settingsObj.optString("vatNumber", ""),
            taxRatePercent = settingsObj.optDouble("taxRatePercent", 15.0),
            receiptFooterNote = settingsObj.optString("receiptFooterNote", "شكراً لتعاملكم معنا"),
            themeKey = settingsObj.optString("themeKey", "EMERALD_ESTATE"),
            themeMode = settingsObj.optString("themeMode", "LIGHT"),
            useDynamicColor = settingsObj.optBoolean("useDynamicColor", false),
            languageCode = settingsObj.optString("languageCode", "ar"),
            dateFormatPattern = settingsObj.optString("dateFormatPattern", "YYYY_MM_DD"),
            numberFormatMode = settingsObj.optString("numberFormatMode", "LATIN"),
            leadRecipientPhone = settingsObj.optString("leadRecipientPhone", ""),
            leadGroupLink = settingsObj.optString("leadGroupLink", ""),
            receiptTemplateStyle = settingsObj.optString("receiptTemplateStyle", "CLASSIC_EMERALD"),
            receiptShowLogo = settingsObj.optBoolean("receiptShowLogo", true),
            receiptShowTaxInfo = settingsObj.optBoolean("receiptShowTaxInfo", true),
            receiptShowTenantPhone = settingsObj.optBoolean("receiptShowTenantPhone", true),
            receiptShowUnitDetails = settingsObj.optBoolean("receiptShowUnitDetails", true),
            receiptShowNotes = settingsObj.optBoolean("receiptShowNotes", true),
            reportShowSummaryCards = settingsObj.optBoolean("reportShowSummaryCards", true),
            reportShowExpensesSection = settingsObj.optBoolean("reportShowExpensesSection", true),
            reportShowContractsSection = settingsObj.optBoolean("reportShowContractsSection", true),
            appFontKey = settingsObj.optString("appFontKey", "CAIRO"),
            customFontName = settingsObj.optString("customFontName", ""),
            hasCompletedOnboarding = true
        )

        val properties = mutableListOf<PropertyEntity>()
        val propArr = root.optJSONArray("properties") ?: JSONArray()
        for (i in 0 until propArr.length()) {
            val o = propArr.getJSONObject(i)
            properties.add(
                PropertyEntity(
                    id = o.getLong("id"),
                    name = o.getString("name"),
                    location = o.optString("location", ""),
                    propertyType = o.optString("propertyType", "APARTMENT_BUILDING"),
                    expectedUnitsCount = o.optInt("expectedUnitsCount", 1),
                    notes = o.optString("notes", ""),
                    createdAt = o.optLong("createdAt", System.currentTimeMillis())
                )
            )
        }

        val units = mutableListOf<UnitEntity>()
        val unitArr = root.optJSONArray("units") ?: JSONArray()
        for (i in 0 until unitArr.length()) {
            val o = unitArr.getJSONObject(i)
            units.add(
                UnitEntity(
                    id = o.getLong("id"),
                    propertyId = o.getLong("propertyId"),
                    unitNumber = o.getString("unitNumber"),
                    floor = o.optString("floor", "الأرضي"),
                    status = o.optString("status", "VACANT"),
                    rentAmount = o.optDouble("rentAmount", 0.0),
                    rentBasis = o.optString("rentBasis", "ANNUAL"),
                    notes = o.optString("notes", "")
                )
            )
        }

        val tenants = mutableListOf<TenantEntity>()
        val tenantArr = root.optJSONArray("tenants") ?: JSONArray()
        for (i in 0 until tenantArr.length()) {
            val o = tenantArr.getJSONObject(i)
            tenants.add(
                TenantEntity(
                    id = o.getLong("id"),
                    fullName = o.getString("fullName"),
                    primaryPhone = o.optString("primaryPhone", ""),
                    secondaryPhone = o.optString("secondaryPhone", ""),
                    nationalIdNumber = o.optString("nationalIdNumber", ""),
                    unitId = if (o.isNull("unitId")) null else o.getLong("unitId"),
                    propertyId = if (o.isNull("propertyId")) null else o.getLong("propertyId"),
                    leaseStartMillis = o.getLong("leaseStartMillis"),
                    leaseEndMillis = o.getLong("leaseEndMillis"),
                    rentAmount = o.optDouble("rentAmount", 0.0),
                    paymentCycle = o.optString("paymentCycle", "MONTHLY"),
                    brokerageFee = o.optDouble("brokerageFee", 0.0),
                    earlyCancellationFee = o.optDouble("earlyCancellationFee", 0.0),
                    securityDeposit = o.optDouble("securityDeposit", 0.0),
                    birthDateMillis = if (o.isNull("birthDateMillis") || !o.has("birthDateMillis")) null else o.getLong("birthDateMillis"),
                    idDocumentPath = o.optString("idDocumentPath", ""),
                    contractDocumentPath = o.optString("contractDocumentPath", ""),
                    contractDocumentMime = o.optString("contractDocumentMime", ""),
                    isActive = o.optBoolean("isActive", true),
                    notes = o.optString("notes", ""),
                    evictionReason = o.optString("evictionReason", ""),
                    evictedAtMillis = if (o.isNull("evictedAtMillis") || !o.has("evictedAtMillis")) null else o.getLong("evictedAtMillis"),
                    extraDocumentsJoined = o.optString("extraDocumentsJoined", ""),
                    ejarContractNumber = o.optString("ejarContractNumber", ""),
                    hasAc = o.optBoolean("hasAc", false),
                    includesElectricity = o.optBoolean("includesElectricity", false),
                    electricityMeterNumber = o.optString("electricityMeterNumber", ""),
                    includesWater = o.optBoolean("includesWater", false),
                    waterMeterNumber = o.optString("waterMeterNumber", ""),
                    createdAt = o.optLong("createdAt", System.currentTimeMillis())
                )
            )
        }

        val schedules = mutableListOf<CustomScheduleItemEntity>()
        val schedArr = root.optJSONArray("customSchedules") ?: JSONArray()
        for (i in 0 until schedArr.length()) {
            val o = schedArr.getJSONObject(i)
            schedules.add(
                CustomScheduleItemEntity(
                    id = o.getLong("id"),
                    tenantId = o.getLong("tenantId"),
                    dueDateMillis = o.getLong("dueDateMillis"),
                    amount = o.optDouble("amount", 0.0),
                    label = o.optString("label", "دفعة مجدولة")
                )
            )
        }

        val payments = mutableListOf<PaymentEntity>()
        val payArr = root.optJSONArray("payments") ?: JSONArray()
        for (i in 0 until payArr.length()) {
            val o = payArr.getJSONObject(i)
            payments.add(
                PaymentEntity(
                    id = o.getLong("id"),
                    receiptNumber = o.optString("receiptNumber", ""),
                    tenantId = if (o.isNull("tenantId")) null else o.getLong("tenantId"),
                    tenantNameSnapshot = o.optString("tenantNameSnapshot", ""),
                    propertyId = if (o.isNull("propertyId")) null else o.getLong("propertyId"),
                    propertyNameSnapshot = o.optString("propertyNameSnapshot", ""),
                    unitId = if (o.isNull("unitId")) null else o.getLong("unitId"),
                    unitNumberSnapshot = o.optString("unitNumberSnapshot", ""),
                    category = o.optString("category", "RENT"),
                    amount = o.optDouble("amount", 0.0),
                    dueDateMillis = o.getLong("dueDateMillis"),
                    paidDateMillis = if (o.isNull("paidDateMillis")) null else o.getLong("paidDateMillis"),
                    status = o.optString("status", "PAID"),
                    paymentMethod = o.optString("paymentMethod", "BANK_TRANSFER"),
                    notes = o.optString("notes", ""),
                    createdAt = o.optLong("createdAt", System.currentTimeMillis())
                )
            )
        }

        val expenses = mutableListOf<ExpenseEntity>()
        val expArr = root.optJSONArray("expenses") ?: JSONArray()
        for (i in 0 until expArr.length()) {
            val o = expArr.getJSONObject(i)
            expenses.add(
                ExpenseEntity(
                    id = o.getLong("id"),
                    title = o.getString("title"),
                    category = o.optString("category", "MAINTENANCE"),
                    propertyId = if (o.isNull("propertyId")) null else o.getLong("propertyId"),
                    propertyNameSnapshot = o.optString("propertyNameSnapshot", ""),
                    unitId = if (o.isNull("unitId")) null else o.getLong("unitId"),
                    unitNumberSnapshot = o.optString("unitNumberSnapshot", ""),
                    amount = o.optDouble("amount", 0.0),
                    dateMillis = o.getLong("dateMillis"),
                    vendorName = o.optString("vendorName", ""),
                    status = o.optString("status", "PAID"),
                    notes = o.optString("notes", ""),
                    createdAt = o.optLong("createdAt", System.currentTimeMillis())
                )
            )
        }

        val marketingOffers = mutableListOf<MarketingOfferEntity>()
        val mktArr = root.optJSONArray("marketingOffers") ?: JSONArray()
        for (i in 0 until mktArr.length()) {
            val o = mktArr.getJSONObject(i)
            marketingOffers.add(
                MarketingOfferEntity(
                    id = o.getLong("id"),
                    title = o.getString("title"),
                    propertyId = if (o.isNull("propertyId")) null else o.getLong("propertyId"),
                    propertyNameSnapshot = o.optString("propertyNameSnapshot", ""),
                    unitId = if (o.isNull("unitId")) null else o.getLong("unitId"),
                    unitNumberSnapshot = o.optString("unitNumberSnapshot", ""),
                    rentAmount = o.optDouble("rentAmount", 0.0),
                    offerMessage = o.optString("offerMessage", ""),
                    photoPathsJoined = o.optString("photoPathsJoined", ""),
                    videoPath = o.optString("videoPath", ""),
                    createdAt = o.optLong("createdAt", System.currentTimeMillis())
                )
            )
        }

        val tasks = mutableListOf<TaskEventEntity>()
        val taskArr = root.optJSONArray("tasks") ?: JSONArray()
        for (i in 0 until taskArr.length()) {
            val o = taskArr.getJSONObject(i)
            tasks.add(
                TaskEventEntity(
                    id = o.getLong("id"),
                    title = o.getString("title"),
                    category = o.optString("category", "GENERAL"),
                    dueDateMillis = o.getLong("dueDateMillis"),
                    isCompleted = o.optBoolean("isCompleted", false),
                    notes = o.optString("notes", ""),
                    createdAt = o.optLong("createdAt", System.currentTimeMillis())
                )
            )
        }

        val templates = mutableListOf<CommunicationTemplateEntity>()
        val tplArr = root.optJSONArray("communicationTemplates") ?: JSONArray()
        for (i in 0 until tplArr.length()) {
            val o = tplArr.getJSONObject(i)
            templates.add(
                CommunicationTemplateEntity(
                    id = o.getLong("id"),
                    title = o.getString("title"),
                    category = o.optString("category", "CUSTOM"),
                    body = o.optString("body", ""),
                    createdAt = o.optLong("createdAt", System.currentTimeMillis())
                )
            )
        }

        val userAccounts = mutableListOf<UserAccountEntity>()
        val userArr = root.optJSONArray("userAccounts") ?: JSONArray()
        for (i in 0 until userArr.length()) {
            val o = userArr.getJSONObject(i)
            userAccounts.add(
                UserAccountEntity(
                    id = o.getLong("id"),
                    fullName = o.getString("fullName"),
                    phone = o.optString("phone", ""),
                    email = o.optString("email", ""),
                    role = o.optString("role", "OWNER"),
                    pinCode = o.optString("pinCode", ""),
                    isCurrent = o.optBoolean("isCurrent", false),
                    createdAt = o.optLong("createdAt", System.currentTimeMillis())
                )
            )
        }

        return BackupSnapshot(
            exportedAtMillis = root.optLong("exportedAtMillis", System.currentTimeMillis()),
            settings = settings,
            properties = properties,
            units = units,
            tenants = tenants,
            customSchedules = schedules,
            payments = payments,
            expenses = expenses,
            marketingOffers = marketingOffers,
            tasks = tasks,
            communicationTemplates = templates,
            userAccounts = userAccounts
        )
    }
}
