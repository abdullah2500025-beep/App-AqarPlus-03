package com.example.utils

import com.example.data.local.CommunicationTemplateEntity
import com.example.data.local.CompanySettings
import com.example.data.local.CustomScheduleItemEntity
import com.example.data.local.DEFAULT_APP_FONT_SCALE
import com.example.data.local.DashboardQuickShortcut
import com.example.data.local.normalizeAppFontScale
import com.example.data.local.ExpenseEntity
import com.example.data.local.FormDraftEntity
import com.example.data.local.ImportBatchEntity
import com.example.data.local.ImportItemLogEntity
import com.example.data.local.ImportedAttachmentEntity
import com.example.data.local.ContractScheduleAuditLogEntity
import com.example.data.local.LeaseGroupEntity
import com.example.data.local.LeaseGroupUnitCrossRef
import com.example.data.local.LegalActionEntity
import com.example.data.local.LegalActionEventEntity
import com.example.data.local.MarketingLeadEntity
import com.example.data.local.MarketingOfferEntity
import com.example.data.local.PaymentCollectionTransactionEntity
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentScheduleEntity
import com.example.data.local.PersonUnitRoleEntity
import com.example.data.local.PropertyCardColor
import com.example.data.local.PropertyEntity
import com.example.data.local.ScheduledInstallmentEntity
import com.example.data.local.TaskEventEntity
import com.example.data.local.TenantEntity
import com.example.data.local.TenantType
import com.example.data.local.UnitEntity
import com.example.data.local.UserAccountEntity
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class BackupArchiveExportResult(
    val includedFilesCount: Int,
    val missingFilesCount: Int
)

data class BackupArchiveInspection(
    val isZipArchive: Boolean,
    val inspection: BackupRestoreInspection
)

data class BackupRestoreInspection(
    val schemaVersion: Int,
    val isLegacySchema: Boolean,
    val propertiesCount: Int,
    val tenantsCount: Int,
    val paymentsCount: Int,
    val schedulesCount: Int,
    val installmentsCount: Int,
    val collectionsCount: Int
)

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
    val marketingLeads: List<MarketingLeadEntity> = emptyList(),
    val tasks: List<TaskEventEntity> = emptyList(),
    val communicationTemplates: List<CommunicationTemplateEntity> = emptyList(),
    val userAccounts: List<UserAccountEntity> = emptyList(),
    val leaseGroups: List<LeaseGroupEntity> = emptyList(),
    val leaseGroupUnits: List<LeaseGroupUnitCrossRef> = emptyList(),
    val personUnitRoles: List<PersonUnitRoleEntity> = emptyList(),
    val importedAttachments: List<ImportedAttachmentEntity> = emptyList(),
    val importBatches: List<ImportBatchEntity> = emptyList(),
    val importItemLogs: List<ImportItemLogEntity> = emptyList(),
    val formDrafts: List<FormDraftEntity> = emptyList(),
    val paymentSchedules: List<PaymentScheduleEntity> = emptyList(),
    val scheduledInstallments: List<ScheduledInstallmentEntity> = emptyList(),
    val paymentCollectionTransactions: List<PaymentCollectionTransactionEntity> = emptyList(),
    val contractScheduleAuditLogs: List<ContractScheduleAuditLogEntity> = emptyList(),
    val legalActions: List<LegalActionEntity> = emptyList(),
    val legalActionEvents: List<LegalActionEventEntity> = emptyList(),
    val sourceSchemaVersion: Int = BackupManager.CURRENT_SCHEMA_VERSION,
    val hasV8SchedulePayload: Boolean = paymentSchedules.isNotEmpty() ||
        scheduledInstallments.isNotEmpty() ||
        paymentCollectionTransactions.isNotEmpty()
)

object BackupManager {

    const val CURRENT_SCHEMA_VERSION = 8
    private const val SCHEMA_VERSION = CURRENT_SCHEMA_VERSION

    fun inspectJson(jsonText: String): BackupRestoreInspection {
        val root = JSONObject(jsonText)
        val version = root.optInt("schemaVersion", 1)
        val propArr = root.optJSONArray("properties")
        val tenantArr = root.optJSONArray("tenants")
        val payArr = root.optJSONArray("payments")
        val schArr = root.optJSONArray("paymentSchedules")
        val instArr = root.optJSONArray("scheduledInstallments")
        val txArr = root.optJSONArray("paymentCollectionTransactions")
        val hasV8Keys = root.has("paymentSchedules") &&
            root.has("scheduledInstallments") &&
            root.has("paymentCollectionTransactions")
        val isLegacy = version < CURRENT_SCHEMA_VERSION || !hasV8Keys
        return BackupRestoreInspection(
            schemaVersion = version,
            isLegacySchema = isLegacy,
            propertiesCount = propArr?.length() ?: 0,
            tenantsCount = tenantArr?.length() ?: 0,
            paymentsCount = payArr?.length() ?: 0,
            schedulesCount = schArr?.length() ?: 0,
            installmentsCount = instArr?.length() ?: 0,
            collectionsCount = txArr?.length() ?: 0
        )
    }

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
            put("fontScale", snapshot.settings.fontScale.toDouble())
            put("notificationsEnabled", snapshot.settings.notificationsEnabled)
            put("notifyRentDue", snapshot.settings.notifyRentDue)
            put("notifyContractExpiry", snapshot.settings.notifyContractExpiry)
            put("notifyTasks", snapshot.settings.notifyTasks)
            put("notifyMaintenance", snapshot.settings.notifyMaintenance)
            put("rentReminderDaysBefore", snapshot.settings.rentReminderDaysBefore)
            put("contractReminderDaysBefore", snapshot.settings.contractReminderDaysBefore)
            put("reminderHourOfDay", snapshot.settings.reminderHourOfDay)
            put("dashboardQuickShortcuts", snapshot.settings.dashboardQuickShortcuts.joinToString(","))
            put("logoPath", snapshot.settings.logoPath)
            put("customFontPath", snapshot.settings.customFontPath)
        })

        root.put("properties", JSONArray().apply {
            snapshot.properties.forEach { p ->
                put(JSONObject().apply {
                    put("id", p.id)
                    put("name", p.name)
                    put("location", p.location)
                    put("propertyType", p.propertyType)
                    put("floorsCount", p.floorsCount)
                    put("expectedUnitsCount", p.expectedUnitsCount)
                    put("notes", p.notes)
                    put("createdAt", p.createdAt)
                    put("imagePath", p.imagePath)
                    put("cardColorKey", p.cardColorKey)
                    put("city", p.city)
                    put("district", p.district)
                    put("hideIneligibleUnits", p.hideIneligibleUnits)
                    put("unitNumberingStyle", p.unitNumberingStyle)
                    put("floorUnitCountsJoined", p.floorUnitCountsJoined)
                    put("sourceSystem", p.sourceSystem)
                    put("sourceListId", p.sourceListId)
                    put("sourceKey", p.sourceKey ?: JSONObject.NULL)
                    put("sourceContentHash", p.sourceContentHash)
                    put("lastSyncedAtMillis", p.lastSyncedAtMillis ?: JSONObject.NULL)
                    put("isManuallyEdited", p.isManuallyEdited)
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
                    put("roomsCount", u.roomsCount ?: JSONObject.NULL)
                    put("bathroomsCount", u.bathroomsCount ?: JSONObject.NULL)
                    put("kitchensCount", u.kitchensCount ?: JSONObject.NULL)
                    put("hallsCount", u.hallsCount ?: JSONObject.NULL)
                    put("hasAc", u.hasAc ?: JSONObject.NULL)
                    put("acType", u.acType)
                    put("sourceSystem", u.sourceSystem)
                    put("sourceListId", u.sourceListId)
                    put("sourceTaskId", u.sourceTaskId)
                    put("sourceKey", u.sourceKey ?: JSONObject.NULL)
                    put("sourceContentHash", u.sourceContentHash)
                    put("lastSyncedAtMillis", u.lastSyncedAtMillis ?: JSONObject.NULL)
                    put("isManuallyEdited", u.isManuallyEdited)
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
                    put("sourceSystem", t.sourceSystem)
                    put("sourceListId", t.sourceListId)
                    put("sourceTaskId", t.sourceTaskId)
                    put("sourceKey", t.sourceKey ?: JSONObject.NULL)
                    put("sourceContentHash", t.sourceContentHash)
                    put("lastSyncedAtMillis", t.lastSyncedAtMillis ?: JSONObject.NULL)
                    put("isManuallyEdited", t.isManuallyEdited)
                    put("tenantType", t.tenantType)
                    put("additionalPhonesJoined", t.additionalPhonesJoined)
                    put("linkedUnitIdsJoined", t.linkedUnitIdsJoined)
                    put("idDocumentPathsJoined", t.idDocumentPathsJoined)
                    put("contractDocumentPathsJoined", t.contractDocumentPathsJoined)
                    put("commercialRegistrationPathsJoined", t.commercialRegistrationPathsJoined)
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
                    put("sourceSystem", pay.sourceSystem)
                    put("sourceListId", pay.sourceListId)
                    put("sourceTaskId", pay.sourceTaskId)
                    put("sourceKey", pay.sourceKey ?: JSONObject.NULL)
                    put("sourceContentHash", pay.sourceContentHash)
                    put("lastSyncedAtMillis", pay.lastSyncedAtMillis ?: JSONObject.NULL)
                    put("isManuallyEdited", pay.isManuallyEdited)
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
                    put("sourceSystem", e.sourceSystem)
                    put("sourceListId", e.sourceListId)
                    put("sourceTaskId", e.sourceTaskId)
                    put("sourceKey", e.sourceKey ?: JSONObject.NULL)
                    put("sourceContentHash", e.sourceContentHash)
                    put("lastSyncedAtMillis", e.lastSyncedAtMillis ?: JSONObject.NULL)
                    put("isManuallyEdited", e.isManuallyEdited)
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
                    put("orderedMediaPathsJoined", m.orderedMediaPathsJoined)
                    put("createdAt", m.createdAt)
                })
            }
        })

        root.put("marketingLeads", JSONArray().apply {
            snapshot.marketingLeads.forEach { l ->
                put(JSONObject().apply {
                    put("id", l.id)
                    put("fullName", l.fullName)
                    put("primaryPhone", l.primaryPhone)
                    put("secondaryPhone", l.secondaryPhone)
                    put("nationalIdNumber", l.nationalIdNumber)
                    put("birthDateMillis", l.birthDateMillis ?: JSONObject.NULL)
                    put("idDocumentPath", l.idDocumentPath)
                    put("propertyId", l.propertyId ?: JSONObject.NULL)
                    put("propertyNameSnapshot", l.propertyNameSnapshot)
                    put("unitId", l.unitId ?: JSONObject.NULL)
                    put("unitNumberSnapshot", l.unitNumberSnapshot)
                    put("desiredUnitIdsJoined", l.desiredUnitIdsJoined)
                    put("proposedRentAmount", l.proposedRentAmount)
                    put("paymentCycle", l.paymentCycle)
                    put("customScheduleNote", l.customScheduleNote)
                    put("brokerageFee", l.brokerageFee)
                    put("securityDeposit", l.securityDeposit)
                    put("earlyCancellationFee", l.earlyCancellationFee)
                    put("status", l.status)
                    put("notes", l.notes)
                    put("convertedTenantId", l.convertedTenantId ?: JSONObject.NULL)
                    put("convertedUnitId", l.convertedUnitId ?: JSONObject.NULL)
                    put("convertedUnitNumberSnapshot", l.convertedUnitNumberSnapshot)
                    put("convertedPropertyNameSnapshot", l.convertedPropertyNameSnapshot)
                    put("approvedAtMillis", l.approvedAtMillis ?: JSONObject.NULL)
                    put("approvalNote", l.approvalNote)
                    put("createdAt", l.createdAt)
                    put("updatedAt", l.updatedAt)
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
                    put("sourceSystem", t.sourceSystem)
                    put("sourceListId", t.sourceListId)
                    put("sourceTaskId", t.sourceTaskId)
                    put("sourceKey", t.sourceKey ?: JSONObject.NULL)
                    put("sourceContentHash", t.sourceContentHash)
                    put("lastSyncedAtMillis", t.lastSyncedAtMillis ?: JSONObject.NULL)
                    put("isManuallyEdited", t.isManuallyEdited)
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

        root.put("leaseGroups", JSONArray().apply {
            snapshot.leaseGroups.forEach { lg ->
                put(JSONObject().apply {
                    put("id", lg.id)
                    put("propertyId", lg.propertyId ?: JSONObject.NULL)
                    put("title", lg.title)
                    put("rentAmount", lg.rentAmount)
                    put("currencyCode", lg.currencyCode)
                    put("paymentCycle", lg.paymentCycle)
                    put("dueDayOfMonth", lg.dueDayOfMonth ?: JSONObject.NULL)
                    put("dueMonthOfYear", lg.dueMonthOfYear ?: JSONObject.NULL)
                    put("reminderHour", lg.reminderHour ?: JSONObject.NULL)
                    put("reminderMinute", lg.reminderMinute ?: JSONObject.NULL)
                    put("notes", lg.notes)
                    put("sourceSystem", lg.sourceSystem)
                    put("sourceListId", lg.sourceListId)
                    put("sourceTaskId", lg.sourceTaskId)
                    put("sourceKey", lg.sourceKey ?: JSONObject.NULL)
                    put("sourceContentHash", lg.sourceContentHash)
                    put("sourceBatchId", lg.sourceBatchId ?: JSONObject.NULL)
                    put("lastSyncedAtMillis", lg.lastSyncedAtMillis ?: JSONObject.NULL)
                    put("isManuallyEdited", lg.isManuallyEdited)
                    put("createdAt", lg.createdAt)
                })
            }
        })

        root.put("leaseGroupUnits", JSONArray().apply {
            snapshot.leaseGroupUnits.forEach { ref ->
                put(JSONObject().apply {
                    put("id", ref.id)
                    put("leaseGroupId", ref.leaseGroupId)
                    put("unitId", ref.unitId)
                })
            }
        })

        root.put("personUnitRoles", JSONArray().apply {
            snapshot.personUnitRoles.forEach { r ->
                put(JSONObject().apply {
                    put("id", r.id)
                    put("tenantId", r.tenantId)
                    put("unitId", r.unitId ?: JSONObject.NULL)
                    put("leaseGroupId", r.leaseGroupId ?: JSONObject.NULL)
                    put("role", r.role)
                    put("isPrimaryContact", r.isPrimaryContact)
                    put("whatsappLink", r.whatsappLink)
                    put("phoneOverride", r.phoneOverride)
                    put("notes", r.notes)
                    put("sourceSystem", r.sourceSystem)
                    put("sourceTaskId", r.sourceTaskId)
                    put("sourceKey", r.sourceKey ?: JSONObject.NULL)
                    put("createdAt", r.createdAt)
                    put("personName", r.personName)
                })
            }
        })

        root.put("importedAttachments", JSONArray().apply {
            snapshot.importedAttachments.forEach { a ->
                put(JSONObject().apply {
                    put("id", a.id)
                    put("propertyId", a.propertyId ?: JSONObject.NULL)
                    put("unitId", a.unitId ?: JSONObject.NULL)
                    put("tenantId", a.tenantId ?: JSONObject.NULL)
                    put("leaseGroupId", a.leaseGroupId ?: JSONObject.NULL)
                    put("fileName", a.fileName)
                    put("localPath", a.localPath)
                    put("mimeType", a.mimeType)
                    put("category", a.category)
                    put("sizeBytes", a.sizeBytes)
                    put("sha256", a.sha256)
                    put("validationStatus", a.validationStatus)
                    put("failureReason", a.failureReason)
                    put("externalUrl", a.externalUrl)
                    put("sourceSystem", a.sourceSystem)
                    put("sourceListId", a.sourceListId)
                    put("sourceTaskId", a.sourceTaskId)
                    put("sourceAttachmentId", a.sourceAttachmentId)
                    put("sourceKey", a.sourceKey ?: JSONObject.NULL)
                    put("createdAt", a.createdAt)
                })
            }
        })

        root.put("importBatches", JSONArray().apply {
            snapshot.importBatches.forEach { b ->
                put(JSONObject().apply {
                    put("id", b.id)
                    put("sourceSystem", b.sourceSystem)
                    put("accountEmail", b.accountEmail)
                    put("accountName", b.accountName)
                    put("status", b.status)
                    put("totalItems", b.totalItems)
                    put("processedItems", b.processedItems)
                    put("importedProperties", b.importedProperties)
                    put("importedUnits", b.importedUnits)
                    put("importedTenants", b.importedTenants)
                    put("importedLeaseGroups", b.importedLeaseGroups)
                    put("importedPayments", b.importedPayments)
                    put("importedAttachments", b.importedAttachments)
                    put("skippedDuplicates", b.skippedDuplicates)
                    put("needsReviewCount", b.needsReviewCount)
                    put("failedFilesCount", b.failedFilesCount)
                    put("rawSnapshotJson", b.rawSnapshotJson)
                    put("checkpointJson", b.checkpointJson)
                    put("startedAt", b.startedAt)
                    put("completedAt", b.completedAt ?: JSONObject.NULL)
                })
            }
        })

        root.put("importItemLogs", JSONArray().apply {
            snapshot.importItemLogs.forEach { l ->
                put(JSONObject().apply {
                    put("id", l.id)
                    put("batchId", l.batchId)
                    put("sourceSystem", l.sourceSystem)
                    put("sourceKey", l.sourceKey)
                    put("contentHash", l.contentHash)
                    put("entityType", l.entityType)
                    put("targetEntityId", l.targetEntityId ?: JSONObject.NULL)
                    put("status", l.status)
                    put("message", l.message)
                    put("updatedAt", l.updatedAt)
                })
            }
        })

        root.put("formDrafts", JSONArray().apply {
            snapshot.formDrafts.forEach { d ->
                put(JSONObject().apply {
                    put("id", d.id)
                    put("draftUuid", d.draftUuid)
                    put("formType", d.formType)
                    put("targetRecordId", d.targetRecordId ?: JSONObject.NULL)
                    put("status", d.status)
                    put("displayTitle", d.displayTitle)
                    put("summarySubtitle", d.summarySubtitle)
                    put("payloadJson", d.payloadJson)
                    put("customFieldsJson", d.customFieldsJson)
                    put("relationsJson", d.relationsJson)
                    put("attachmentsJson", d.attachmentsJson)
                    put("currentSectionIndex", d.currentSectionIndex)
                    put("lastFocusedFieldKey", d.lastFocusedFieldKey)
                    put("schemaVersion", d.schemaVersion)
                    put("convertedEntityId", d.convertedEntityId ?: JSONObject.NULL)
                    put("approvedAtMillis", d.approvedAtMillis ?: JSONObject.NULL)
                    put("createdAtMillis", d.createdAtMillis)
                    put("updatedAtMillis", d.updatedAtMillis)
                })
            }
        })

        root.put("paymentSchedules", JSONArray().apply {
            snapshot.paymentSchedules.forEach { s ->
                put(JSONObject().apply {
                    put("id", s.id)
                    put("scheduleKey", s.scheduleKey)
                    put("tenantId", s.tenantId)
                    put("leaseGroupId", s.leaseGroupId ?: JSONObject.NULL)
                    put("propertyId", s.propertyId ?: JSONObject.NULL)
                    put("unitId", s.unitId ?: JSONObject.NULL)
                    put("cycle", s.cycle)
                    put("leaseStartMillis", s.leaseStartMillis)
                    put("leaseEndMillis", s.leaseEndMillis)
                    put("baseAmountHalalas", s.baseAmountHalalas)
                    put("amountMode", s.amountMode)
                    put("anchorDayOfMonth", s.anchorDayOfMonth)
                    put("totalScheduledHalalas", s.totalScheduledHalalas)
                    put("isActive", s.isActive)
                    put("version", s.version)
                    put("sourceOrigin", s.sourceOrigin)
                    put("createdAtMillis", s.createdAtMillis)
                    put("updatedAtMillis", s.updatedAtMillis)
                })
            }
        })

        root.put("scheduledInstallments", JSONArray().apply {
            snapshot.scheduledInstallments.forEach { inst ->
                put(JSONObject().apply {
                    put("id", inst.id)
                    put("installmentKey", inst.installmentKey)
                    put("scheduleId", inst.scheduleId ?: JSONObject.NULL)
                    put("scheduleKey", inst.scheduleKey)
                    put("tenantId", inst.tenantId ?: JSONObject.NULL)
                    put("leaseGroupId", inst.leaseGroupId ?: JSONObject.NULL)
                    put("propertyId", inst.propertyId ?: JSONObject.NULL)
                    put("unitId", inst.unitId ?: JSONObject.NULL)
                    put("tenantNameSnapshot", inst.tenantNameSnapshot)
                    put("propertyNameSnapshot", inst.propertyNameSnapshot)
                    put("unitNumberSnapshot", inst.unitNumberSnapshot)
                    put("periodIndex", inst.periodIndex)
                    put("category", inst.category)
                    put("title", inst.title)
                    put("dueDateIso", inst.dueDateIso)
                    put("dueDateMillis", inst.dueDateMillis)
                    put("periodStartMillis", inst.periodStartMillis)
                    put("periodEndMillis", inst.periodEndMillis)
                    put("expectedHalalas", inst.expectedHalalas)
                    put("contractReferenceExpectedHalalas", inst.contractReferenceExpectedHalalas ?: JSONObject.NULL)
                    put("collectedHalalas", inst.collectedHalalas)
                    put("status", inst.status)
                    put("approvalState", inst.approvalState)
                    put("originType", inst.originType)
                    put("isHistorical", inst.isHistorical)
                    put("isProratedFinal", inst.isProratedFinal)
                    put("reviewReason", inst.reviewReason)
                    put("cancelledAtMillis", inst.cancelledAtMillis ?: JSONObject.NULL)
                    put("cancellationReason", inst.cancellationReason)
                    put("approvedAtMillis", inst.approvedAtMillis ?: JSONObject.NULL)
                    put("approvedBy", inst.approvedBy)
                    put("legacyPaymentId", inst.legacyPaymentId ?: JSONObject.NULL)
                    put("notes", inst.notes)
                    put("createdAtMillis", inst.createdAtMillis)
                    put("updatedAtMillis", inst.updatedAtMillis)
                })
            }
        })

        root.put("paymentCollectionTransactions", JSONArray().apply {
            snapshot.paymentCollectionTransactions.forEach { tx ->
                put(JSONObject().apply {
                    put("id", tx.id)
                    put("transactionKey", tx.transactionKey)
                    put("installmentId", tx.installmentId ?: JSONObject.NULL)
                    put("installmentKey", tx.installmentKey ?: JSONObject.NULL)
                    put("tenantId", tx.tenantId ?: JSONObject.NULL)
                    put("propertyId", tx.propertyId ?: JSONObject.NULL)
                    put("unitId", tx.unitId ?: JSONObject.NULL)
                    put("tenantNameSnapshot", tx.tenantNameSnapshot)
                    put("propertyNameSnapshot", tx.propertyNameSnapshot)
                    put("unitNumberSnapshot", tx.unitNumberSnapshot)
                    put("receiptNumber", tx.receiptNumber)
                    put("internalReferenceCode", tx.internalReferenceCode)
                    put("amountHalalas", tx.amountHalalas)
                    put("paymentMethod", tx.paymentMethod)
                    put("collectedAtMillis", tx.collectedAtMillis)
                    put("recordedAtMillis", tx.recordedAtMillis)
                    put("referenceNumber", tx.referenceNumber)
                    put("allocationStatus", tx.allocationStatus)
                    put("allocatedAtMillis", tx.allocatedAtMillis ?: JSONObject.NULL)
                    put("notes", tx.notes)
                    put("isApprovedOverpaymentAdjustment", tx.isApprovedOverpaymentAdjustment)
                    put("legacyPaymentId", tx.legacyPaymentId ?: JSONObject.NULL)
                })
            }
        })

        root.put("contractScheduleAuditLogs", JSONArray().apply {
            snapshot.contractScheduleAuditLogs.forEach { log ->
                put(JSONObject().apply {
                    put("id", log.id)
                    put("auditKey", log.auditKey)
                    put("tenantId", log.tenantId ?: JSONObject.NULL)
                    put("scheduleId", log.scheduleId ?: JSONObject.NULL)
                    put("scheduleKey", log.scheduleKey)
                    put("actionType", log.actionType)
                    put("reason", log.reason)
                    put("previousValuesSummary", log.previousValuesSummary)
                    put("newValuesSummary", log.newValuesSummary)
                    put("recalculatedInstallmentsCount", log.recalculatedInstallmentsCount)
                    put("preservedPaidCount", log.preservedPaidCount)
                    put("preservedPartialCount", log.preservedPartialCount)
                    put("cancelledInstallmentsCount", log.cancelledInstallmentsCount)
                    put("createdAtMillis", log.createdAtMillis)
                })
            }
        })

        root.put("legalActions", JSONArray().apply {
            snapshot.legalActions.forEach { la ->
                put(JSONObject().apply {
                    put("id", la.id)
                    put("tenantId", la.tenantId)
                    put("propertyId", la.propertyId ?: JSONObject.NULL)
                    put("unitId", la.unitId ?: JSONObject.NULL)
                    put("leaseGroupId", la.leaseGroupId ?: JSONObject.NULL)
                    put("ejarContractNumberSnapshot", la.ejarContractNumberSnapshot)
                    put("unitNumberSnapshot", la.unitNumberSnapshot)
                    put("propertyNameSnapshot", la.propertyNameSnapshot)
                    put("actionType", la.actionType)
                    put("title", la.title)
                    put("caseOrRequestNumber", la.caseOrRequestNumber)
                    put("authorityName", la.authorityName)
                    put("financialPeriodLabel", la.financialPeriodLabel)
                    put("periodStartMillis", la.periodStartMillis ?: JSONObject.NULL)
                    put("periodEndMillis", la.periodEndMillis ?: JSONObject.NULL)
                    put("claimedAmount", la.claimedAmount)
                    put("linkedInstallmentIdsJoined", la.linkedInstallmentIdsJoined)
                    put("linkedPaymentIdsJoined", la.linkedPaymentIdsJoined)
                    put("status", la.status)
                    put("actionDateMillis", la.actionDateMillis)
                    put("nextFollowUpDateMillis", la.nextFollowUpDateMillis ?: JSONObject.NULL)
                    put("closedAtMillis", la.closedAtMillis ?: JSONObject.NULL)
                    put("notes", la.notes)
                    put("attachmentsJoined", la.attachmentsJoined)
                    put("createdAt", la.createdAt)
                    put("updatedAt", la.updatedAt)
                })
            }
        })

        root.put("legalActionEvents", JSONArray().apply {
            snapshot.legalActionEvents.forEach { ev ->
                put(JSONObject().apply {
                    put("id", ev.id)
                    put("legalActionId", ev.legalActionId)
                    put("tenantId", ev.tenantId)
                    put("eventType", ev.eventType)
                    put("eventTitle", ev.eventTitle)
                    put("stageStatus", ev.stageStatus)
                    put("resultSummary", ev.resultSummary)
                    put("eventDateMillis", ev.eventDateMillis)
                    put("nextFollowUpDateMillis", ev.nextFollowUpDateMillis ?: JSONObject.NULL)
                    put("notes", ev.notes)
                    put("attachmentsJoined", ev.attachmentsJoined)
                    put("createdAt", ev.createdAt)
                })
            }
        })

        return root.toString(2)
    }

    fun decodeFromJson(jsonText: String): BackupSnapshot {
        val root = JSONObject(jsonText)
        val parsedSchemaVersion = root.optInt("schemaVersion", 1)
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
            fontScale = normalizeAppFontScale(
                settingsObj.optDouble("fontScale", DEFAULT_APP_FONT_SCALE.toDouble()).toFloat()
            ),
            notificationsEnabled = settingsObj.optBoolean("notificationsEnabled", true),
            notifyRentDue = settingsObj.optBoolean("notifyRentDue", true),
            notifyContractExpiry = settingsObj.optBoolean("notifyContractExpiry", true),
            notifyTasks = settingsObj.optBoolean("notifyTasks", true),
            notifyMaintenance = settingsObj.optBoolean("notifyMaintenance", true),
            rentReminderDaysBefore = settingsObj.optInt("rentReminderDaysBefore", 3).coerceIn(0, 14),
            contractReminderDaysBefore = settingsObj.optInt("contractReminderDaysBefore", 30).coerceIn(1, 90),
            reminderHourOfDay = settingsObj.optInt("reminderHourOfDay", 9).coerceIn(0, 23),
            dashboardQuickShortcuts = DashboardQuickShortcut.parseStored(
                settingsObj.optString("dashboardQuickShortcuts", "")
            ),
            logoPath = settingsObj.optString("logoPath", ""),
            customFontPath = settingsObj.optString("customFontPath", ""),
            hasCompletedOnboarding = true
        )

        val properties = mutableListOf<PropertyEntity>()
        val propArr = root.optJSONArray("properties") ?: JSONArray()
        for (i in 0 until propArr.length()) {
            val o = propArr.getJSONObject(i)
            val rawLoc = o.optString("location", "")
            val parsedCity = o.optString("city", "")
            val parsedDistrict = o.optString("district", "")
            properties.add(
                PropertyEntity(
                    id = o.getLong("id"),
                    name = o.getString("name"),
                    location = PropertyEntity.composeLocation(parsedCity, parsedDistrict, rawLoc),
                    propertyType = o.optString("propertyType", "APARTMENT_BUILDING"),
                    floorsCount = o.optInt("floorsCount", 1).coerceAtLeast(1),
                    expectedUnitsCount = o.optInt("expectedUnitsCount", 1).coerceAtLeast(1),
                    notes = o.optString("notes", ""),
                    createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                    imagePath = o.optString("imagePath", ""),
                    cardColorKey = o.optString("cardColorKey", PropertyCardColor.DEFAULT.name),
                    city = parsedCity,
                    district = parsedDistrict,
                    hideIneligibleUnits = o.optBoolean("hideIneligibleUnits", false),
                    unitNumberingStyle = o.optString("unitNumberingStyle", "FLOOR_BASED"),
                    floorUnitCountsJoined = o.optString("floorUnitCountsJoined", ""),
                    sourceSystem = o.optString("sourceSystem", ""),
                    sourceListId = o.optString("sourceListId", ""),
                    sourceKey = optNullableNonBlank(o, "sourceKey"),
                    sourceContentHash = o.optString("sourceContentHash", ""),
                    lastSyncedAtMillis = optNullableLong(o, "lastSyncedAtMillis"),
                    isManuallyEdited = o.optBoolean("isManuallyEdited", false)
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
                    notes = o.optString("notes", ""),
                    roomsCount = if (!o.has("roomsCount") || o.isNull("roomsCount")) null else o.getInt("roomsCount"),
                    bathroomsCount = if (!o.has("bathroomsCount") || o.isNull("bathroomsCount")) null else o.getInt("bathroomsCount"),
                    kitchensCount = if (!o.has("kitchensCount") || o.isNull("kitchensCount")) null else o.getInt("kitchensCount"),
                    hallsCount = if (!o.has("hallsCount") || o.isNull("hallsCount")) null else o.getInt("hallsCount"),
                    hasAc = if (!o.has("hasAc") || o.isNull("hasAc")) null else o.getBoolean("hasAc"),
                    acType = o.optString("acType", ""),
                    sourceSystem = o.optString("sourceSystem", ""),
                    sourceListId = o.optString("sourceListId", ""),
                    sourceTaskId = o.optString("sourceTaskId", ""),
                    sourceKey = optNullableNonBlank(o, "sourceKey"),
                    sourceContentHash = o.optString("sourceContentHash", ""),
                    lastSyncedAtMillis = optNullableLong(o, "lastSyncedAtMillis"),
                    isManuallyEdited = o.optBoolean("isManuallyEdited", false)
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
                    createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                    sourceSystem = o.optString("sourceSystem", ""),
                    sourceListId = o.optString("sourceListId", ""),
                    sourceTaskId = o.optString("sourceTaskId", ""),
                    sourceKey = optNullableNonBlank(o, "sourceKey"),
                    sourceContentHash = o.optString("sourceContentHash", ""),
                    lastSyncedAtMillis = optNullableLong(o, "lastSyncedAtMillis"),
                    isManuallyEdited = o.optBoolean("isManuallyEdited", false),
                    tenantType = o.optString("tenantType", TenantType.INDIVIDUAL.name),
                    additionalPhonesJoined = o.optString("additionalPhonesJoined", ""),
                    linkedUnitIdsJoined = o.optString("linkedUnitIdsJoined", ""),
                    idDocumentPathsJoined = o.optString("idDocumentPathsJoined", ""),
                    contractDocumentPathsJoined = o.optString("contractDocumentPathsJoined", ""),
                    commercialRegistrationPathsJoined = o.optString("commercialRegistrationPathsJoined", "")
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
                    createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                    sourceSystem = o.optString("sourceSystem", ""),
                    sourceListId = o.optString("sourceListId", ""),
                    sourceTaskId = o.optString("sourceTaskId", ""),
                    sourceKey = optNullableNonBlank(o, "sourceKey"),
                    sourceContentHash = o.optString("sourceContentHash", ""),
                    lastSyncedAtMillis = optNullableLong(o, "lastSyncedAtMillis"),
                    isManuallyEdited = o.optBoolean("isManuallyEdited", false)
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
                    createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                    sourceSystem = o.optString("sourceSystem", ""),
                    sourceListId = o.optString("sourceListId", ""),
                    sourceTaskId = o.optString("sourceTaskId", ""),
                    sourceKey = optNullableNonBlank(o, "sourceKey"),
                    sourceContentHash = o.optString("sourceContentHash", ""),
                    lastSyncedAtMillis = optNullableLong(o, "lastSyncedAtMillis"),
                    isManuallyEdited = o.optBoolean("isManuallyEdited", false)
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
                    orderedMediaPathsJoined = o.optString("orderedMediaPathsJoined", ""),
                    createdAt = o.optLong("createdAt", System.currentTimeMillis())
                )
            )
        }

        val marketingLeads = mutableListOf<MarketingLeadEntity>()
        val leadArr = root.optJSONArray("marketingLeads") ?: JSONArray()
        for (i in 0 until leadArr.length()) {
            val o = leadArr.getJSONObject(i)
            marketingLeads.add(
                MarketingLeadEntity(
                    id = o.getLong("id"),
                    fullName = o.getString("fullName"),
                    primaryPhone = o.optString("primaryPhone", ""),
                    secondaryPhone = o.optString("secondaryPhone", ""),
                    nationalIdNumber = o.optString("nationalIdNumber", ""),
                    birthDateMillis = if (o.isNull("birthDateMillis") || !o.has("birthDateMillis")) null else o.getLong("birthDateMillis"),
                    idDocumentPath = o.optString("idDocumentPath", ""),
                    propertyId = if (o.isNull("propertyId")) null else o.getLong("propertyId"),
                    propertyNameSnapshot = o.optString("propertyNameSnapshot", ""),
                    unitId = if (o.isNull("unitId")) null else o.getLong("unitId"),
                    unitNumberSnapshot = o.optString("unitNumberSnapshot", ""),
                    desiredUnitIdsJoined = o.optString("desiredUnitIdsJoined", ""),
                    proposedRentAmount = o.optDouble("proposedRentAmount", 0.0),
                    paymentCycle = o.optString("paymentCycle", "MONTHLY"),
                    customScheduleNote = o.optString("customScheduleNote", ""),
                    brokerageFee = o.optDouble("brokerageFee", 0.0),
                    securityDeposit = o.optDouble("securityDeposit", 0.0),
                    earlyCancellationFee = o.optDouble("earlyCancellationFee", 0.0),
                    status = o.optString("status", "NEW"),
                    notes = o.optString("notes", ""),
                    convertedTenantId = if (o.isNull("convertedTenantId") || !o.has("convertedTenantId")) null else o.getLong("convertedTenantId"),
                    convertedUnitId = if (o.isNull("convertedUnitId") || !o.has("convertedUnitId")) null else o.getLong("convertedUnitId"),
                    convertedUnitNumberSnapshot = o.optString("convertedUnitNumberSnapshot", ""),
                    convertedPropertyNameSnapshot = o.optString("convertedPropertyNameSnapshot", ""),
                    approvedAtMillis = if (o.isNull("approvedAtMillis") || !o.has("approvedAtMillis")) null else o.getLong("approvedAtMillis"),
                    approvalNote = o.optString("approvalNote", ""),
                    createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                    updatedAt = o.optLong("updatedAt", System.currentTimeMillis())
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
                    createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                    sourceSystem = o.optString("sourceSystem", ""),
                    sourceListId = o.optString("sourceListId", ""),
                    sourceTaskId = o.optString("sourceTaskId", ""),
                    sourceKey = optNullableNonBlank(o, "sourceKey"),
                    sourceContentHash = o.optString("sourceContentHash", ""),
                    lastSyncedAtMillis = optNullableLong(o, "lastSyncedAtMillis"),
                    isManuallyEdited = o.optBoolean("isManuallyEdited", false)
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

        val leaseGroups = mutableListOf<LeaseGroupEntity>()
        val lgArr = root.optJSONArray("leaseGroups") ?: JSONArray()
        for (i in 0 until lgArr.length()) {
            val o = lgArr.getJSONObject(i)
            leaseGroups.add(
                LeaseGroupEntity(
                    id = o.getLong("id"),
                    propertyId = if (o.isNull("propertyId") || !o.has("propertyId")) null else o.optLong("propertyId"),
                    title = o.optString("title", ""),
                    rentAmount = o.optDouble("rentAmount", 0.0),
                    currencyCode = o.optString("currencyCode", "SAR"),
                    paymentCycle = o.optString("paymentCycle", "MONTHLY"),
                    dueDayOfMonth = if (o.isNull("dueDayOfMonth") || !o.has("dueDayOfMonth")) null else o.optInt("dueDayOfMonth"),
                    dueMonthOfYear = if (o.isNull("dueMonthOfYear") || !o.has("dueMonthOfYear")) null else o.optInt("dueMonthOfYear"),
                    reminderHour = if (o.isNull("reminderHour") || !o.has("reminderHour")) null else o.optInt("reminderHour"),
                    reminderMinute = if (o.isNull("reminderMinute") || !o.has("reminderMinute")) null else o.optInt("reminderMinute"),
                    notes = o.optString("notes", ""),
                    sourceSystem = o.optString("sourceSystem", "MICROSOFT_TODO"),
                    sourceListId = o.optString("sourceListId", ""),
                    sourceTaskId = o.optString("sourceTaskId", ""),
                    sourceKey = optNullableNonBlank(o, "sourceKey"),
                    sourceContentHash = o.optString("sourceContentHash", ""),
                    sourceBatchId = if (o.isNull("sourceBatchId") || !o.has("sourceBatchId")) null else o.optLong("sourceBatchId"),
                    lastSyncedAtMillis = optNullableLong(o, "lastSyncedAtMillis"),
                    isManuallyEdited = o.optBoolean("isManuallyEdited", false),
                    createdAt = o.optLong("createdAt", System.currentTimeMillis())
                )
            )
        }

        val leaseGroupUnits = mutableListOf<LeaseGroupUnitCrossRef>()
        val lguArr = root.optJSONArray("leaseGroupUnits") ?: JSONArray()
        for (i in 0 until lguArr.length()) {
            val o = lguArr.getJSONObject(i)
            leaseGroupUnits.add(
                LeaseGroupUnitCrossRef(
                    id = o.optLong("id", 0L),
                    leaseGroupId = o.getLong("leaseGroupId"),
                    unitId = o.getLong("unitId")
                )
            )
        }

        val personUnitRoles = mutableListOf<PersonUnitRoleEntity>()
        val purArr = root.optJSONArray("personUnitRoles") ?: JSONArray()
        for (i in 0 until purArr.length()) {
            val o = purArr.getJSONObject(i)
            personUnitRoles.add(
                PersonUnitRoleEntity(
                    id = o.getLong("id"),
                    tenantId = o.getLong("tenantId"),
                    unitId = if (o.isNull("unitId") || !o.has("unitId")) null else o.optLong("unitId"),
                    leaseGroupId = if (o.isNull("leaseGroupId") || !o.has("leaseGroupId")) null else o.optLong("leaseGroupId"),
                    role = o.optString("role", "TENANT"),
                    isPrimaryContact = o.optBoolean("isPrimaryContact", false),
                    whatsappLink = o.optString("whatsappLink", ""),
                    phoneOverride = o.optString("phoneOverride", ""),
                    notes = o.optString("notes", ""),
                    sourceSystem = o.optString("sourceSystem", "MICROSOFT_TODO"),
                    sourceTaskId = o.optString("sourceTaskId", ""),
                    sourceKey = optNullableNonBlank(o, "sourceKey"),
                    createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                    personName = o.optString("personName", "")
                )
            )
        }

        val importedAttachments = mutableListOf<ImportedAttachmentEntity>()
        val iaArr = root.optJSONArray("importedAttachments") ?: JSONArray()
        for (i in 0 until iaArr.length()) {
            val o = iaArr.getJSONObject(i)
            importedAttachments.add(
                ImportedAttachmentEntity(
                    id = o.getLong("id"),
                    propertyId = if (o.isNull("propertyId") || !o.has("propertyId")) null else o.optLong("propertyId"),
                    unitId = if (o.isNull("unitId") || !o.has("unitId")) null else o.optLong("unitId"),
                    tenantId = if (o.isNull("tenantId") || !o.has("tenantId")) null else o.optLong("tenantId"),
                    leaseGroupId = if (o.isNull("leaseGroupId") || !o.has("leaseGroupId")) null else o.optLong("leaseGroupId"),
                    fileName = o.optString("fileName", ""),
                    localPath = o.optString("localPath", ""),
                    mimeType = o.optString("mimeType", "application/octet-stream"),
                    category = o.optString("category", "GENERAL"),
                    sizeBytes = o.optLong("sizeBytes", 0L),
                    sha256 = o.optString("sha256", ""),
                    validationStatus = o.optString("validationStatus", "VERIFIED"),
                    failureReason = o.optString("failureReason", ""),
                    externalUrl = o.optString("externalUrl", ""),
                    sourceSystem = o.optString("sourceSystem", "MICROSOFT_TODO"),
                    sourceListId = o.optString("sourceListId", ""),
                    sourceTaskId = o.optString("sourceTaskId", ""),
                    sourceAttachmentId = o.optString("sourceAttachmentId", ""),
                    sourceKey = optNullableNonBlank(o, "sourceKey"),
                    createdAt = o.optLong("createdAt", System.currentTimeMillis())
                )
            )
        }

        val importBatches = mutableListOf<ImportBatchEntity>()
        val ibArr = root.optJSONArray("importBatches") ?: JSONArray()
        for (i in 0 until ibArr.length()) {
            val o = ibArr.getJSONObject(i)
            importBatches.add(
                ImportBatchEntity(
                    id = o.getLong("id"),
                    sourceSystem = o.optString("sourceSystem", "MICROSOFT_TODO"),
                    accountEmail = o.optString("accountEmail", ""),
                    accountName = o.optString("accountName", ""),
                    status = o.optString("status", "IN_PROGRESS"),
                    totalItems = o.optInt("totalItems", 0),
                    processedItems = o.optInt("processedItems", 0),
                    importedProperties = o.optInt("importedProperties", 0),
                    importedUnits = o.optInt("importedUnits", 0),
                    importedTenants = o.optInt("importedTenants", 0),
                    importedLeaseGroups = o.optInt("importedLeaseGroups", 0),
                    importedPayments = o.optInt("importedPayments", 0),
                    importedAttachments = o.optInt("importedAttachments", 0),
                    skippedDuplicates = o.optInt("skippedDuplicates", 0),
                    needsReviewCount = o.optInt("needsReviewCount", 0),
                    failedFilesCount = o.optInt("failedFilesCount", 0),
                    rawSnapshotJson = o.optString("rawSnapshotJson", ""),
                    checkpointJson = o.optString("checkpointJson", ""),
                    startedAt = o.optLong("startedAt", System.currentTimeMillis()),
                    completedAt = if (o.isNull("completedAt") || !o.has("completedAt")) null else o.optLong("completedAt")
                )
            )
        }

        val importItemLogs = mutableListOf<ImportItemLogEntity>()
        val iilArr = root.optJSONArray("importItemLogs") ?: JSONArray()
        for (i in 0 until iilArr.length()) {
            val o = iilArr.getJSONObject(i)
            importItemLogs.add(
                ImportItemLogEntity(
                    id = o.getLong("id"),
                    batchId = o.getLong("batchId"),
                    sourceSystem = o.optString("sourceSystem", "MICROSOFT_TODO"),
                    sourceKey = o.optString("sourceKey", ""),
                    contentHash = o.optString("contentHash", ""),
                    entityType = o.optString("entityType", ""),
                    targetEntityId = if (o.isNull("targetEntityId") || !o.has("targetEntityId")) null else o.optLong("targetEntityId"),
                    status = o.optString("status", ""),
                    message = o.optString("message", ""),
                    updatedAt = o.optLong("updatedAt", System.currentTimeMillis())
                )
            )
        }

        val formDrafts = mutableListOf<FormDraftEntity>()
        val draftArr = root.optJSONArray("formDrafts") ?: JSONArray()
        for (i in 0 until draftArr.length()) {
            val o = draftArr.getJSONObject(i)
            val uuid = o.optString("draftUuid", "")
            if (uuid.isBlank()) continue
            formDrafts.add(
                FormDraftEntity(
                    id = o.optLong("id", 0L),
                    draftUuid = uuid,
                    formType = o.optString("formType", "GENERIC"),
                    targetRecordId = optNullableLong(o, "targetRecordId"),
                    status = o.optString("status", "DRAFT"),
                    displayTitle = o.optString("displayTitle", ""),
                    summarySubtitle = o.optString("summarySubtitle", ""),
                    payloadJson = o.optString("payloadJson", "{}"),
                    customFieldsJson = o.optString("customFieldsJson", "{}"),
                    relationsJson = o.optString("relationsJson", "{}"),
                    attachmentsJson = o.optString("attachmentsJson", "{}"),
                    currentSectionIndex = o.optInt("currentSectionIndex", 0),
                    lastFocusedFieldKey = o.optString("lastFocusedFieldKey", ""),
                    schemaVersion = o.optInt("schemaVersion", 1),
                    convertedEntityId = optNullableLong(o, "convertedEntityId"),
                    approvedAtMillis = optNullableLong(o, "approvedAtMillis"),
                    createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis()),
                    updatedAtMillis = o.optLong("updatedAtMillis", System.currentTimeMillis())
                )
            )
        }

        val paymentSchedules = mutableListOf<PaymentScheduleEntity>()
        val psArr = root.optJSONArray("paymentSchedules") ?: JSONArray()
        for (i in 0 until psArr.length()) {
            val o = psArr.getJSONObject(i)
            val key = o.optString("scheduleKey", "")
            if (key.isBlank()) continue
            paymentSchedules.add(
                PaymentScheduleEntity(
                    id = o.optLong("id", 0L),
                    scheduleKey = key,
                    tenantId = o.getLong("tenantId"),
                    leaseGroupId = optNullableLong(o, "leaseGroupId"),
                    propertyId = optNullableLong(o, "propertyId"),
                    unitId = optNullableLong(o, "unitId"),
                    cycle = o.optString("cycle", "MONTHLY"),
                    leaseStartMillis = o.getLong("leaseStartMillis"),
                    leaseEndMillis = o.getLong("leaseEndMillis"),
                    baseAmountHalalas = o.optLong("baseAmountHalalas", 0L),
                    amountMode = o.optString("amountMode", "PER_INSTALLMENT"),
                    anchorDayOfMonth = o.optInt("anchorDayOfMonth", 1),
                    totalScheduledHalalas = o.optLong("totalScheduledHalalas", 0L),
                    isActive = o.optBoolean("isActive", true),
                    version = o.optInt("version", 1),
                    sourceOrigin = o.optString("sourceOrigin", "NEW_SCHEDULE"),
                    createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis()),
                    updatedAtMillis = o.optLong("updatedAtMillis", System.currentTimeMillis())
                )
            )
        }

        val scheduledInstallments = mutableListOf<ScheduledInstallmentEntity>()
        val siArr = root.optJSONArray("scheduledInstallments") ?: JSONArray()
        for (i in 0 until siArr.length()) {
            val o = siArr.getJSONObject(i)
            val key = o.optString("installmentKey", "")
            if (key.isBlank()) continue
            scheduledInstallments.add(
                ScheduledInstallmentEntity(
                    id = o.optLong("id", 0L),
                    installmentKey = key,
                    scheduleId = optNullableLong(o, "scheduleId"),
                    scheduleKey = o.optString("scheduleKey", ""),
                    tenantId = optNullableLong(o, "tenantId"),
                    leaseGroupId = optNullableLong(o, "leaseGroupId"),
                    propertyId = optNullableLong(o, "propertyId"),
                    unitId = optNullableLong(o, "unitId"),
                    tenantNameSnapshot = o.optString("tenantNameSnapshot", ""),
                    propertyNameSnapshot = o.optString("propertyNameSnapshot", ""),
                    unitNumberSnapshot = o.optString("unitNumberSnapshot", ""),
                    periodIndex = o.optInt("periodIndex", 1),
                    category = o.optString("category", "RENT"),
                    title = o.optString("title", ""),
                    dueDateIso = o.optString("dueDateIso", ""),
                    dueDateMillis = o.getLong("dueDateMillis"),
                    periodStartMillis = o.optLong("periodStartMillis", o.getLong("dueDateMillis")),
                    periodEndMillis = o.optLong("periodEndMillis", o.getLong("dueDateMillis")),
                    expectedHalalas = o.optLong("expectedHalalas", 0L),
                    contractReferenceExpectedHalalas = optNullableLong(o, "contractReferenceExpectedHalalas"),
                    collectedHalalas = o.optLong("collectedHalalas", 0L),
                    status = o.optString("status", "SCHEDULED"),
                    approvalState = o.optString("approvalState", "CONFIRMED"),
                    originType = o.optString("originType", "NEW_SCHEDULE"),
                    isHistorical = o.optBoolean("isHistorical", false),
                    isProratedFinal = o.optBoolean("isProratedFinal", false),
                    reviewReason = o.optString("reviewReason", ""),
                    cancelledAtMillis = optNullableLong(o, "cancelledAtMillis"),
                    cancellationReason = o.optString("cancellationReason", ""),
                    approvedAtMillis = optNullableLong(o, "approvedAtMillis"),
                    approvedBy = o.optString("approvedBy", ""),
                    legacyPaymentId = optNullableLong(o, "legacyPaymentId"),
                    notes = o.optString("notes", ""),
                    createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis()),
                    updatedAtMillis = o.optLong("updatedAtMillis", System.currentTimeMillis())
                )
            )
        }

        val paymentCollectionTransactions = mutableListOf<PaymentCollectionTransactionEntity>()
        val pctArr = root.optJSONArray("paymentCollectionTransactions") ?: JSONArray()
        for (i in 0 until pctArr.length()) {
            val o = pctArr.getJSONObject(i)
            val key = o.optString("transactionKey", "")
            if (key.isBlank()) continue
            paymentCollectionTransactions.add(
                PaymentCollectionTransactionEntity(
                    id = o.optLong("id", 0L),
                    transactionKey = key,
                    installmentId = optNullableLong(o, "installmentId"),
                    installmentKey = optNullableNonBlank(o, "installmentKey"),
                    tenantId = optNullableLong(o, "tenantId"),
                    propertyId = optNullableLong(o, "propertyId"),
                    unitId = optNullableLong(o, "unitId"),
                    tenantNameSnapshot = o.optString("tenantNameSnapshot", ""),
                    propertyNameSnapshot = o.optString("propertyNameSnapshot", ""),
                    unitNumberSnapshot = o.optString("unitNumberSnapshot", ""),
                    receiptNumber = o.optString("receiptNumber", ""),
                    internalReferenceCode = o.optString("internalReferenceCode", ""),
                    amountHalalas = o.optLong("amountHalalas", 0L),
                    paymentMethod = o.optString("paymentMethod", "BANK_TRANSFER"),
                    collectedAtMillis = o.getLong("collectedAtMillis"),
                    recordedAtMillis = o.optLong("recordedAtMillis", o.getLong("collectedAtMillis")),
                    referenceNumber = o.optString("referenceNumber", ""),
                    allocationStatus = o.optString("allocationStatus", "ALLOCATED"),
                    allocatedAtMillis = optNullableLong(o, "allocatedAtMillis"),
                    notes = o.optString("notes", ""),
                    isApprovedOverpaymentAdjustment = o.optBoolean("isApprovedOverpaymentAdjustment", false),
                    legacyPaymentId = optNullableLong(o, "legacyPaymentId")
                )
            )
        }

        val contractScheduleAuditLogs = mutableListOf<ContractScheduleAuditLogEntity>()
        val csaArr = root.optJSONArray("contractScheduleAuditLogs") ?: JSONArray()
        for (i in 0 until csaArr.length()) {
            val o = csaArr.getJSONObject(i)
            val key = o.optString("auditKey", "")
            if (key.isBlank()) continue
            contractScheduleAuditLogs.add(
                ContractScheduleAuditLogEntity(
                    id = o.optLong("id", 0L),
                    auditKey = key,
                    tenantId = optNullableLong(o, "tenantId"),
                    scheduleId = optNullableLong(o, "scheduleId"),
                    scheduleKey = o.optString("scheduleKey", ""),
                    actionType = o.optString("actionType", ""),
                    reason = o.optString("reason", ""),
                    previousValuesSummary = o.optString("previousValuesSummary", ""),
                    newValuesSummary = o.optString("newValuesSummary", ""),
                    recalculatedInstallmentsCount = o.optInt("recalculatedInstallmentsCount", 0),
                    preservedPaidCount = o.optInt("preservedPaidCount", 0),
                    preservedPartialCount = o.optInt("preservedPartialCount", 0),
                    cancelledInstallmentsCount = o.optInt("cancelledInstallmentsCount", 0),
                    createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis())
                )
            )
        }

        val legalActions = mutableListOf<LegalActionEntity>()
        val laArr = root.optJSONArray("legalActions") ?: JSONArray()
        for (i in 0 until laArr.length()) {
            val o = laArr.getJSONObject(i)
            legalActions.add(
                LegalActionEntity(
                    id = o.optLong("id", 0L),
                    tenantId = o.getLong("tenantId"),
                    propertyId = optNullableLong(o, "propertyId"),
                    unitId = optNullableLong(o, "unitId"),
                    leaseGroupId = optNullableLong(o, "leaseGroupId"),
                    ejarContractNumberSnapshot = o.optString("ejarContractNumberSnapshot", ""),
                    unitNumberSnapshot = o.optString("unitNumberSnapshot", ""),
                    propertyNameSnapshot = o.optString("propertyNameSnapshot", ""),
                    actionType = o.optString("actionType", "WARNING_NOTICE"),
                    title = o.optString("title", ""),
                    caseOrRequestNumber = o.optString("caseOrRequestNumber", ""),
                    authorityName = o.optString("authorityName", ""),
                    financialPeriodLabel = o.optString("financialPeriodLabel", ""),
                    periodStartMillis = optNullableLong(o, "periodStartMillis"),
                    periodEndMillis = optNullableLong(o, "periodEndMillis"),
                    claimedAmount = o.optDouble("claimedAmount", 0.0),
                    linkedInstallmentIdsJoined = o.optString("linkedInstallmentIdsJoined", ""),
                    linkedPaymentIdsJoined = o.optString("linkedPaymentIdsJoined", ""),
                    status = o.optString("status", "OPEN"),
                    actionDateMillis = o.optLong("actionDateMillis", System.currentTimeMillis()),
                    nextFollowUpDateMillis = optNullableLong(o, "nextFollowUpDateMillis"),
                    closedAtMillis = optNullableLong(o, "closedAtMillis"),
                    notes = o.optString("notes", ""),
                    attachmentsJoined = o.optString("attachmentsJoined", ""),
                    createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                    updatedAt = o.optLong("updatedAt", System.currentTimeMillis())
                )
            )
        }

        val legalActionEvents = mutableListOf<LegalActionEventEntity>()
        val laeArr = root.optJSONArray("legalActionEvents") ?: JSONArray()
        for (i in 0 until laeArr.length()) {
            val o = laeArr.getJSONObject(i)
            legalActionEvents.add(
                LegalActionEventEntity(
                    id = o.optLong("id", 0L),
                    legalActionId = o.getLong("legalActionId"),
                    tenantId = o.getLong("tenantId"),
                    eventType = o.optString("eventType", "STAGE_UPDATE"),
                    eventTitle = o.optString("eventTitle", ""),
                    stageStatus = o.optString("stageStatus", "OPEN"),
                    resultSummary = o.optString("resultSummary", ""),
                    eventDateMillis = o.optLong("eventDateMillis", System.currentTimeMillis()),
                    nextFollowUpDateMillis = optNullableLong(o, "nextFollowUpDateMillis"),
                    notes = o.optString("notes", ""),
                    attachmentsJoined = o.optString("attachmentsJoined", ""),
                    createdAt = o.optLong("createdAt", System.currentTimeMillis())
                )
            )
        }

        val hasV8Payload = parsedSchemaVersion >= CURRENT_SCHEMA_VERSION &&
            root.has("paymentSchedules") &&
            root.has("scheduledInstallments") &&
            root.has("paymentCollectionTransactions")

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
            marketingLeads = marketingLeads,
            tasks = tasks,
            communicationTemplates = templates,
            userAccounts = userAccounts,
            leaseGroups = leaseGroups,
            leaseGroupUnits = leaseGroupUnits,
            personUnitRoles = personUnitRoles,
            importedAttachments = importedAttachments,
            importBatches = importBatches,
            importItemLogs = importItemLogs,
            formDrafts = formDrafts,
            paymentSchedules = paymentSchedules,
            scheduledInstallments = scheduledInstallments,
            paymentCollectionTransactions = paymentCollectionTransactions,
            contractScheduleAuditLogs = contractScheduleAuditLogs,
            legalActions = legalActions,
            legalActionEvents = legalActionEvents,
            sourceSchemaVersion = parsedSchemaVersion,
            hasV8SchedulePayload = hasV8Payload
        )
    }

    private fun optNullableNonBlank(obj: JSONObject, key: String): String? {
        if (!obj.has(key) || obj.isNull(key)) return null
        return obj.optString(key, "").trim().takeIf { it.isNotBlank() }
    }

    private fun optNullableLong(obj: JSONObject, key: String): Long? {
        if (!obj.has(key) || obj.isNull(key)) return null
        return obj.optLong(key)
    }

    const val BACKUP_JSON_ENTRY = "backup.json"
    const val BACKUP_MANIFEST_ENTRY = "manifest.json"
    private const val ARCHIVE_FILES_DIR = "files/"
    private const val ARCHIVE_PATH_PREFIX = "aqar_backup_files/"

    private data class PackedFileEntry(
        val token: String,
        val zipEntry: String,
        val sourceFile: File
    )

    fun isZipArchiveFile(file: File): Boolean {
        if (!file.exists() || !file.isFile || file.length() < 4L) return false
        return runCatching {
            FileInputStream(file).use { input ->
                val header = ByteArray(2)
                val read = input.read(header)
                read == 2 && header[0] == 0x50.toByte() && header[1] == 0x4B.toByte()
            }
        }.getOrDefault(false)
    }

    fun inspectBackupFile(file: File): BackupArchiveInspection {
        if (isZipArchiveFile(file)) {
            val jsonText = extractBackupJsonFromZip(file)
                ?: throw IllegalStateException("Archive missing $BACKUP_JSON_ENTRY")
            return BackupArchiveInspection(
                isZipArchive = true,
                inspection = inspectJson(jsonText)
            )
        }
        val jsonText = file.readText(Charsets.UTF_8)
        return BackupArchiveInspection(
            isZipArchive = false,
            inspection = inspectJson(jsonText)
        )
    }

    fun writeBackupArchive(
        outputStream: OutputStream,
        snapshot: BackupSnapshot
    ): BackupArchiveExportResult {
        val tokenByCanonicalPath = linkedMapOf<String, String>()
        val packedEntries = mutableListOf<PackedFileEntry>()
        var missingFilesCount = 0

        fun resolveLocalFile(rawPath: String): File? {
            val trimmed = rawPath.trim()
            if (trimmed.isBlank()) return null
            if (trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true) ||
                trimmed.startsWith("content://", ignoreCase = true) ||
                trimmed.startsWith(ARCHIVE_PATH_PREFIX)
            ) {
                return null
            }
            val candidate = if (trimmed.startsWith("file://", ignoreCase = true)) {
                Uri.parse(trimmed).path?.let { File(it) } ?: File(trimmed)
            } else {
                File(trimmed)
            }
            return if (candidate.exists() && candidate.isFile && candidate.canRead() && candidate.length() > 0L) {
                candidate
            } else {
                null
            }
        }

        fun packPath(rawPath: String, category: String): String {
            val trimmed = rawPath.trim()
            if (trimmed.isBlank()) return rawPath
            val file = resolveLocalFile(trimmed)
            if (file == null) {
                if (!trimmed.startsWith("http://", ignoreCase = true) &&
                    !trimmed.startsWith("https://", ignoreCase = true) &&
                    !trimmed.startsWith(ARCHIVE_PATH_PREFIX)
                ) {
                    missingFilesCount++
                }
                return rawPath
            }
            val key = runCatching { file.canonicalPath }.getOrDefault(file.absolutePath)
            tokenByCanonicalPath[key]?.let { return it }

            val ext = file.extension.lowercase().filter { it.isLetterOrDigit() }.take(10)
            val safeBase = file.nameWithoutExtension
                .replace(Regex("[^A-Za-z0-9_.-]"), "_")
                .trim('_')
                .take(40)
                .ifBlank { "file" }
            val index = packedEntries.size + 1
            val relName = "$category/${index}_${safeBase}${if (ext.isNotBlank()) ".$ext" else ""}"
            val token = "$ARCHIVE_PATH_PREFIX$relName"
            val zipEntry = "$ARCHIVE_FILES_DIR$relName"
            tokenByCanonicalPath[key] = token
            packedEntries.add(PackedFileEntry(token = token, zipEntry = zipEntry, sourceFile = file))
            return token
        }

        val rewrittenSnapshot = rewriteSnapshotPaths(snapshot) { raw, category -> packPath(raw, category) }
        val jsonBytes = encodeToJson(rewrittenSnapshot).toByteArray(Charsets.UTF_8)

        val manifestFiles = JSONArray()
        ZipOutputStream(outputStream).use { zip ->
            zip.putNextEntry(ZipEntry(BACKUP_JSON_ENTRY))
            zip.write(jsonBytes)
            zip.closeEntry()

            val buffer = ByteArray(16 * 1024)
            packedEntries.forEach { entry ->
                val digest = MessageDigest.getInstance("SHA-256")
                var totalBytes = 0L
                zip.putNextEntry(ZipEntry(entry.zipEntry))
                FileInputStream(entry.sourceFile).use { input ->
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        digest.update(buffer, 0, read)
                        zip.write(buffer, 0, read)
                        totalBytes += read
                    }
                }
                zip.closeEntry()
                val shaHex = digest.digest().joinToString("") { "%02x".format(it) }
                manifestFiles.put(
                    JSONObject().apply {
                        put("token", entry.token)
                        put("zipEntry", entry.zipEntry)
                        put("sha256", shaHex)
                        put("sizeBytes", totalBytes)
                    }
                )
            }

            val manifestObj = JSONObject().apply {
                put("schemaVersion", SCHEMA_VERSION)
                put("exportedAtMillis", snapshot.exportedAtMillis)
                put("fileCount", packedEntries.size)
                put("missingFilesCount", missingFilesCount)
                put("files", manifestFiles)
            }
            zip.putNextEntry(ZipEntry(BACKUP_MANIFEST_ENTRY))
            zip.write(manifestObj.toString(2).toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            zip.finish()
        }

        return BackupArchiveExportResult(
            includedFilesCount = packedEntries.size,
            missingFilesCount = missingFilesCount
        )
    }

    fun readBackupArchiveFromFile(
        file: File,
        targetFilesDir: File
    ): BackupSnapshot {
        if (!isZipArchiveFile(file)) {
            return decodeFromJson(file.readText(Charsets.UTF_8))
        }

        val restoreBatchDir = File(
            targetFilesDir,
            "restored_backup_files/r_${System.currentTimeMillis()}_${System.nanoTime()}"
        ).apply { mkdirs() }
        val restoreDirCanonical = runCatching { restoreBatchDir.canonicalPath }.getOrDefault(restoreBatchDir.absolutePath)

        try {
            var jsonText: String? = null
            var manifestText: String? = null
            val restoredByZipEntry = linkedMapOf<String, File>()
            val shaByZipEntry = linkedMapOf<String, String>()
            val buffer = ByteArray(16 * 1024)

            ZipInputStream(FileInputStream(file).buffered()).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (entry.isDirectory) {
                        zip.closeEntry()
                        continue
                    }
                    val entryName = entry.name.replace('\\', '/').trimStart('/')
                    when (entryName) {
                        BACKUP_JSON_ENTRY -> {
                            jsonText = readSmallUtf8Entry(zip)
                        }
                        BACKUP_MANIFEST_ENTRY -> {
                            manifestText = readSmallUtf8Entry(zip)
                        }
                        else -> {
                            if (entryName.startsWith(ARCHIVE_FILES_DIR)) {
                                val relPath = entryName.removePrefix(ARCHIVE_FILES_DIR)
                                if (relPath.isNotBlank() && !relPath.contains("..")) {
                                    val destFile = File(restoreBatchDir, relPath)
                                    val destCanonical = runCatching { destFile.canonicalPath }.getOrDefault("")
                                    if (!destCanonical.startsWith("$restoreDirCanonical${File.separator}")) {
                                        throw SecurityException("Unsafe zip path traversal attempt: $entryName")
                                    }
                                    destFile.parentFile?.mkdirs()
                                    val digest = MessageDigest.getInstance("SHA-256")
                                    destFile.outputStream().use { out ->
                                        while (true) {
                                            val read = zip.read(buffer)
                                            if (read <= 0) break
                                            digest.update(buffer, 0, read)
                                            out.write(buffer, 0, read)
                                        }
                                    }
                                    restoredByZipEntry[entryName] = destFile
                                    shaByZipEntry[entryName] = digest.digest().joinToString("") { "%02x".format(it) }
                                }
                            }
                        }
                    }
                    zip.closeEntry()
                }
            }

            val rawJson = jsonText ?: throw IllegalStateException("Backup archive missing $BACKUP_JSON_ENTRY")

            val tokenToLocalPath = linkedMapOf<String, String>()
            if (!manifestText.isNullOrBlank()) {
                val manifestObj = JSONObject(manifestText!!)
                val filesArr = manifestObj.optJSONArray("files") ?: JSONArray()
                for (i in 0 until filesArr.length()) {
                    val item = filesArr.getJSONObject(i)
                    val token = item.optString("token", "")
                    val zipEntry = item.optString("zipEntry", "").replace('\\', '/').trimStart('/')
                    val expectedSha = item.optString("sha256", "")
                    val restoredFile = restoredByZipEntry[zipEntry]
                        ?: throw IllegalStateException("Backup archive missing file entry: $zipEntry")
                    if (expectedSha.isNotBlank()) {
                        val actualSha = shaByZipEntry[zipEntry].orEmpty()
                        if (!expectedSha.equals(actualSha, ignoreCase = true)) {
                            throw IllegalStateException("Checksum mismatch for restored file: $zipEntry")
                        }
                    }
                    if (token.isNotBlank()) {
                        tokenToLocalPath[token] = restoredFile.absolutePath
                    }
                }
            } else {
                restoredByZipEntry.forEach { (zipEntry, restoredFile) ->
                    val token = "$ARCHIVE_PATH_PREFIX${zipEntry.removePrefix(ARCHIVE_FILES_DIR)}"
                    tokenToLocalPath[token] = restoredFile.absolutePath
                }
            }

            val decoded = decodeFromJson(rawJson)
            return rewriteSnapshotPaths(decoded) { raw, _ ->
                tokenToLocalPath[raw.trim()] ?: raw
            }
        } catch (t: Throwable) {
            restoreBatchDir.deleteRecursively()
            throw t
        }
    }

    private fun extractBackupJsonFromZip(file: File): String? {
        ZipInputStream(FileInputStream(file).buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val name = entry.name.replace('\\', '/').trimStart('/')
                if (!entry.isDirectory && name == BACKUP_JSON_ENTRY) {
                    val text = readSmallUtf8Entry(zip)
                    zip.closeEntry()
                    return text
                }
                zip.closeEntry()
            }
        }
        return null
    }

    private fun readSmallUtf8Entry(input: InputStream): String {
        val baos = ByteArrayOutputStream()
        val buf = ByteArray(8 * 1024)
        while (true) {
            val read = input.read(buf)
            if (read <= 0) break
            baos.write(buf, 0, read)
        }
        return baos.toString(Charsets.UTF_8.name())
    }

    private fun rewriteSnapshotPaths(
        snapshot: BackupSnapshot,
        transform: (rawPath: String, category: String) -> String
    ): BackupSnapshot {
        fun rewritePipeJoined(joined: String, category: String): String {
            if (joined.isBlank()) return joined
            return joined.split("|")
                .filter { it.isNotBlank() }
                .joinToString("|") { transform(it, category) }
        }

        fun rewriteDoubleSemiPaths(joined: String, category: String): String {
            if (joined.isBlank()) return joined
            return joined.split(";;")
                .filter { it.isNotBlank() }
                .joinToString(";;") { transform(it, category) }
        }

        fun rewriteDoubleSemiPathMime(joined: String, category: String): String {
            if (joined.isBlank()) return joined
            return joined.split(";;")
                .filter { it.isNotBlank() }
                .joinToString(";;") { entry ->
                    val idx = entry.indexOf('|')
                    if (idx > 0) {
                        val p = entry.substring(0, idx)
                        val m = entry.substring(idx + 1)
                        "${transform(p, category)}|$m"
                    } else {
                        transform(entry, category)
                    }
                }
        }

        fun rewriteDraftAttachmentsJson(json: String): String {
            if (json.isBlank() || json.trim() == "{}" || json.trim() == "[]") return json
            return runCatching {
                val root = JSONObject(json)
                val keys = root.keys()
                while (keys.hasNext()) {
                    val fieldKey = keys.next()
                    val arr = root.optJSONArray(fieldKey) ?: continue
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val uriOrPath = obj.optString("uriOrPath", "")
                        if (uriOrPath.isNotBlank()) {
                            obj.put("uriOrPath", transform(uriOrPath, "drafts"))
                        }
                    }
                }
                root.toString()
            }.getOrDefault(json)
        }

        return snapshot.copy(
            settings = snapshot.settings.copy(
                logoPath = if (snapshot.settings.logoPath.isNotBlank()) transform(snapshot.settings.logoPath, "logo") else "",
                customFontPath = if (snapshot.settings.customFontPath.isNotBlank()) transform(snapshot.settings.customFontPath, "fonts") else ""
            ),
            properties = snapshot.properties.map { p ->
                p.copy(imagePath = if (p.imagePath.isNotBlank()) transform(p.imagePath, "properties") else "")
            },
            tenants = snapshot.tenants.map { t ->
                t.copy(
                    idDocumentPath = if (t.idDocumentPath.isNotBlank()) transform(t.idDocumentPath, "tenant_ids") else "",
                    idDocumentPathsJoined = rewriteDoubleSemiPaths(t.idDocumentPathsJoined, "tenant_ids"),
                    contractDocumentPath = if (t.contractDocumentPath.isNotBlank()) transform(t.contractDocumentPath, "tenant_contracts") else "",
                    contractDocumentPathsJoined = rewriteDoubleSemiPathMime(t.contractDocumentPathsJoined, "tenant_contracts"),
                    commercialRegistrationPathsJoined = rewriteDoubleSemiPathMime(t.commercialRegistrationPathsJoined, "tenant_commercial_regs"),
                    extraDocumentsJoined = rewriteDoubleSemiPathMime(t.extraDocumentsJoined, "tenant_docs")
                )
            },
            marketingOffers = snapshot.marketingOffers.map { offer ->
                offer.copy(
                    photoPathsJoined = rewritePipeJoined(offer.photoPathsJoined, "offers"),
                    videoPath = rewritePipeJoined(offer.videoPath, "offers"),
                    orderedMediaPathsJoined = rewritePipeJoined(offer.orderedMediaPathsJoined, "offers")
                )
            },
            marketingLeads = snapshot.marketingLeads.map { lead ->
                lead.copy(
                    idDocumentPath = if (lead.idDocumentPath.isNotBlank()) transform(lead.idDocumentPath, "lead_ids") else ""
                )
            },
            importedAttachments = snapshot.importedAttachments.map { att ->
                att.copy(
                    localPath = if (att.localPath.isNotBlank()) transform(att.localPath, "attachments") else ""
                )
            },
            formDrafts = snapshot.formDrafts.map { draft ->
                draft.copy(
                    attachmentsJson = rewriteDraftAttachmentsJson(draft.attachmentsJson)
                )
            },
            legalActions = snapshot.legalActions.map { la ->
                la.copy(
                    attachmentsJoined = rewriteDoubleSemiPathMime(la.attachmentsJoined, "legal_docs")
                )
            },
            legalActionEvents = snapshot.legalActionEvents.map { ev ->
                ev.copy(
                    attachmentsJoined = rewriteDoubleSemiPathMime(ev.attachmentsJoined, "legal_event_docs")
                )
            }
        )
    }
}
