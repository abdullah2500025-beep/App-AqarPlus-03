package com.example.utils

import com.example.data.local.CommunicationTemplateEntity
import com.example.data.local.ContactExportTemplateEntity
import com.example.data.local.CompanySettings
import com.example.data.local.CustomScheduleItemEntity
import com.example.data.local.DEFAULT_APP_FONT_SCALE
import com.example.data.local.DashboardQuickShortcut
import com.example.data.local.DelimitedPathCodec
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
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.FilterInputStream
import java.io.FilterOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.crypto.Cipher
import javax.crypto.CipherInputStream
import javax.crypto.CipherOutputStream
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

enum class BackupEnvelopeType {
    PLAIN_JSON,
    ZIP_ARCHIVE,
    ENCRYPTED_AQARENC1,
    SPLIT_MANIFEST,
    UNKNOWN
}

class BackupPassphraseRequiredException(
    message: String = "Passphrase required to decrypt backup archive"
) : IllegalStateException(message)

class BackupInvalidPassphraseOrCorruptException(
    message: String = "Incorrect passphrase or corrupted encrypted backup"
) : SecurityException(message)

data class BackupArchiveExportResult(
    val includedFilesCount: Int,
    val missingFilesCount: Int,
    val deduplicatedFilesCount: Int = 0,
    val deduplicatedSavedBytes: Long = 0L,
    val originalPayloadBytes: Long = 0L,
    val compressedArchiveBytes: Long = 0L,
    val isEncrypted: Boolean = false,
    val missingFileNames: List<String> = emptyList(),
    val unreadableFileNames: List<String> = emptyList()
)

data class BackupSizeEstimate(
    val totalRecordsCount: Int,
    val referencedFilesCount: Int,
    val uniqueFilesCount: Int,
    val duplicateFilesCount: Int,
    val missingFilesCount: Int,
    val rawJsonBytes: Long,
    val rawMediaBytes: Long,
    val duplicateSavedBytes: Long,
    val estimatedJsonCompressedBytes: Long,
    val estimatedMediaArchiveBytes: Long,
    val estimatedTotalArchiveBytes: Long,
    val estimatedSavingsBytes: Long,
    val estimatedSavingsPercent: Double,
    val recommendedSplitArchive: Boolean
) {
    val totalOriginalBytes: Long
        get() = rawJsonBytes + rawMediaBytes
}

data class BackupSplitPartInfo(
    val partNumber: Int,
    val fileName: String,
    val sizeBytes: Long,
    val sha256: String
)

data class BackupSplitResult(
    val manifestFile: File,
    val partFiles: List<File>,
    val partsInfo: List<BackupSplitPartInfo>,
    val totalArchiveBytes: Long,
    val totalArchiveSha256: String,
    val exportResult: BackupArchiveExportResult
)

data class BackupArchiveInspection(
    val isZipArchive: Boolean,
    val inspection: BackupRestoreInspection,
    val envelopeType: BackupEnvelopeType = if (isZipArchive) BackupEnvelopeType.ZIP_ARCHIVE else BackupEnvelopeType.PLAIN_JSON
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

data class BackupProgressUpdate(
    val fraction: Float,
    val processedCount: Int,
    val totalCount: Int,
    val processedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val stageAr: String,
    val stageEn: String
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
    val contactExportTemplates: List<ContactExportTemplateEntity> = emptyList(),
    val sourceSchemaVersion: Int = BackupManager.CURRENT_SCHEMA_VERSION,
    val hasV8SchedulePayload: Boolean = paymentSchedules.isNotEmpty() ||
        scheduledInstallments.isNotEmpty() ||
        paymentCollectionTransactions.isNotEmpty()
)

object BackupManager {

    const val CURRENT_SCHEMA_VERSION = 9
    private const val SCHEMA_VERSION = CURRENT_SCHEMA_VERSION

    fun inspectJson(jsonText: String): BackupRestoreInspection {
        if (jsonText.length > MAX_BACKUP_JSON_BYTES) {
            throw SecurityException("Backup JSON exceeds maximum allowed size")
        }
        val root = JSONObject(jsonText)
        if (!root.has("schemaVersion") && !root.has("properties") && !root.has("tenants") && !root.has("settings")) {
            throw IllegalStateException("Invalid backup JSON: missing required core schema fields")
        }
        val version = root.optInt("schemaVersion", 1)
        if (version < 1) {
            throw IllegalStateException("Invalid backup schemaVersion: $version")
        }
        if (version > CURRENT_SCHEMA_VERSION) {
            throw IllegalStateException(
                "Unsupported newer backup schemaVersion: $version (max supported: $CURRENT_SCHEMA_VERSION)"
            )
        }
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
            put("receiptDocumentLanguage", snapshot.settings.receiptDocumentLanguage)
            put("receiptDateFormat", snapshot.settings.receiptDateFormat)
            put("receiptNumberFormat", snapshot.settings.receiptNumberFormat)
            put("receiptCurrencyFormat", snapshot.settings.receiptCurrencyFormat)
            put("receiptShowQrCode", snapshot.settings.receiptShowQrCode)
            put("receiptShowAmountInWords", snapshot.settings.receiptShowAmountInWords)
            put("receiptShowInstallmentNumber", snapshot.settings.receiptShowInstallmentNumber)
            put("receiptShowSignature", snapshot.settings.receiptShowSignature)
            put("receiptShowPaymentMethod", snapshot.settings.receiptShowPaymentMethod)
            put("receiptShowIssuedBy", snapshot.settings.receiptShowIssuedBy)
            put("receiptShowRemainingBalance", snapshot.settings.receiptShowRemainingBalance)
            put("receiptShowVatBreakdown", snapshot.settings.receiptShowVatBreakdown)
            put("receiptElementOrderJoined", snapshot.settings.receiptElementOrderJoined)
            put("receiptNumberPrefix", snapshot.settings.receiptNumberPrefix)
            put("receiptNumberPadding", snapshot.settings.receiptNumberPadding)
            put("receiptNumberIncludeYear", snapshot.settings.receiptNumberIncludeYear)
            put("receiptExportQuality", snapshot.settings.receiptExportQuality)
            put("receiptDefaultShareFormat", snapshot.settings.receiptDefaultShareFormat)
            put("receiptDefaultShareTemplate", snapshot.settings.receiptDefaultShareTemplate)
            put("reportDefaultLanguage", snapshot.settings.reportDefaultLanguage)
            put("autoOptimizeMediaOnImport", snapshot.settings.autoOptimizeMediaOnImport)
            put("compressBeforeEncryptLocal", snapshot.settings.compressBeforeEncryptLocal)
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
                    put("scheduleId", pay.scheduleId ?: JSONObject.NULL)
                    put("installmentId", pay.installmentId ?: JSONObject.NULL)
                    put("installmentCode", pay.installmentCode)
                    put("issuedByName", pay.issuedByName)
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
                    put("planSequence", s.planSequence)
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

        root.put("contactExportTemplates", JSONArray().apply {
            snapshot.contactExportTemplates.forEach { tpl ->
                put(JSONObject().apply {
                    put("id", tpl.id)
                    put("name", tpl.name)
                    put("namePattern", tpl.namePattern)
                    put("companyPattern", tpl.companyPattern)
                    put("notesPattern", tpl.notesPattern)
                    put("phonePattern", tpl.phonePattern)
                    put("isDefault", tpl.isDefault)
                    put("createdAtMillis", tpl.createdAtMillis)
                    put("updatedAtMillis", tpl.updatedAtMillis)
                })
            }
        })

        return root.toString(2)
    }

    fun decodeFromJson(jsonText: String): BackupSnapshot {
        if (jsonText.length > MAX_BACKUP_JSON_BYTES) {
            throw SecurityException("Backup JSON exceeds maximum allowed size")
        }
        val root = JSONObject(jsonText)
        if (!root.has("schemaVersion") && !root.has("properties") && !root.has("tenants") && !root.has("settings")) {
            throw IllegalStateException("Invalid backup JSON: missing required core schema fields")
        }
        val parsedSchemaVersion = root.optInt("schemaVersion", 1)
        if (parsedSchemaVersion < 1) {
            throw IllegalStateException("Invalid backup schemaVersion: $parsedSchemaVersion")
        }
        if (parsedSchemaVersion > CURRENT_SCHEMA_VERSION) {
            throw IllegalStateException(
                "Unsupported newer backup schemaVersion: $parsedSchemaVersion (max supported: $CURRENT_SCHEMA_VERSION)"
            )
        }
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
            taxRatePercent = settingsObj.optDouble("taxRatePercent", 0.0),
            receiptFooterNote = settingsObj.optString("receiptFooterNote", "شكراً لتعاملكم معنا"),
            themeKey = settingsObj.optString("themeKey", "EMERALD_ESTATE"),
            themeMode = settingsObj.optString("themeMode", "LIGHT"),
            useDynamicColor = settingsObj.optBoolean("useDynamicColor", false),
            languageCode = settingsObj.optString("languageCode", "ar"),
            dateFormatPattern = settingsObj.optString("dateFormatPattern", "YYYY_MM_DD"),
            numberFormatMode = settingsObj.optString("numberFormatMode", "LATIN"),
            leadRecipientPhone = settingsObj.optString("leadRecipientPhone", ""),
            leadGroupLink = settingsObj.optString("leadGroupLink", ""),
            receiptTemplateStyle = settingsObj.optString("receiptTemplateStyle", "MODERN_FINANCIAL"),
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
            hasCompletedOnboarding = true,
            receiptDocumentLanguage = settingsObj.optString("receiptDocumentLanguage", "FOLLOW_APP"),
            receiptDateFormat = settingsObj.optString("receiptDateFormat", "FOLLOW_APP"),
            receiptNumberFormat = settingsObj.optString("receiptNumberFormat", "FOLLOW_APP"),
            receiptCurrencyFormat = settingsObj.optString("receiptCurrencyFormat", "SYMBOL"),
            receiptShowQrCode = settingsObj.optBoolean("receiptShowQrCode", true),
            receiptShowAmountInWords = settingsObj.optBoolean("receiptShowAmountInWords", true),
            receiptShowInstallmentNumber = settingsObj.optBoolean("receiptShowInstallmentNumber", true),
            receiptShowSignature = settingsObj.optBoolean("receiptShowSignature", true),
            receiptShowPaymentMethod = settingsObj.optBoolean("receiptShowPaymentMethod", true),
            receiptShowIssuedBy = settingsObj.optBoolean("receiptShowIssuedBy", true),
            receiptShowRemainingBalance = settingsObj.optBoolean("receiptShowRemainingBalance", true),
            receiptShowVatBreakdown = settingsObj.optBoolean("receiptShowVatBreakdown", false),
            receiptElementOrderJoined = settingsObj.optString(
                "receiptElementOrderJoined",
                CompanySettings.DEFAULT_RECEIPT_ELEMENT_ORDER
            ),
            receiptNumberPrefix = settingsObj.optString("receiptNumberPrefix", "REC"),
            receiptNumberPadding = settingsObj.optInt("receiptNumberPadding", 4).coerceIn(2, 8),
            receiptNumberIncludeYear = settingsObj.optBoolean("receiptNumberIncludeYear", true),
            receiptExportQuality = settingsObj.optString("receiptExportQuality", "HIGH"),
            receiptDefaultShareFormat = settingsObj.optString("receiptDefaultShareFormat", "PDF"),
            receiptDefaultShareTemplate = settingsObj.optString("receiptDefaultShareTemplate", "FOLLOW_DEFAULT"),
            reportDefaultLanguage = settingsObj.optString("reportDefaultLanguage", "FOLLOW_APP"),
            autoOptimizeMediaOnImport = settingsObj.optBoolean("autoOptimizeMediaOnImport", true),
            compressBeforeEncryptLocal = settingsObj.optBoolean("compressBeforeEncryptLocal", false)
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
                    isManuallyEdited = o.optBoolean("isManuallyEdited", false),
                    scheduleId = optNullableLong(o, "scheduleId"),
                    installmentId = optNullableLong(o, "installmentId"),
                    installmentCode = o.optString("installmentCode", ""),
                    issuedByName = o.optString("issuedByName", "")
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
                    planSequence = o.optInt("planSequence", 0),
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

        val contactExportTemplates = mutableListOf<ContactExportTemplateEntity>()
        val cetArr = root.optJSONArray("contactExportTemplates") ?: JSONArray()
        for (i in 0 until cetArr.length()) {
            val o = cetArr.getJSONObject(i)
            val name = o.optString("name", "").trim()
            if (name.isBlank()) continue
            contactExportTemplates.add(
                ContactExportTemplateEntity(
                    id = o.optLong("id", 0L),
                    name = name,
                    namePattern = o.optString("namePattern", ""),
                    companyPattern = o.optString("companyPattern", ""),
                    notesPattern = o.optString("notesPattern", ""),
                    phonePattern = o.optString("phonePattern", ""),
                    isDefault = o.optBoolean("isDefault", false),
                    createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis()),
                    updatedAtMillis = o.optLong("updatedAtMillis", System.currentTimeMillis())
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
            contactExportTemplates = contactExportTemplates,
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

    internal const val MAX_BACKUP_JSON_BYTES = 64L * 1024L * 1024L
    internal const val MAX_MANIFEST_JSON_BYTES = 16L * 1024L * 1024L
    internal const val MAX_ZIP_ENTRIES = 10_000
    internal const val MAX_ZIP_SINGLE_ENTRY_BYTES = 256L * 1024L * 1024L
    internal const val MAX_ZIP_TOTAL_DECOMPRESSED_BYTES = 1024L * 1024L * 1024L
    internal const val MAX_ZIP_COMPRESSION_RATIO = 500L
    private const val MAX_SPLIT_PARTS = 5_000
    private const val MIN_REQUIRED_FREE_SPACE_BUFFER = 2L * 1024L * 1024L

    @androidx.annotation.VisibleForTesting
    internal var freeSpaceOverrideBytesForTest: Long? = null

    @androidx.annotation.VisibleForTesting
    internal var maxSingleEntryBytesOverrideForTest: Long? = null

    @androidx.annotation.VisibleForTesting
    internal var maxTotalDecompressedBytesOverrideForTest: Long? = null

    @androidx.annotation.VisibleForTesting
    internal var maxZipCompressionRatioOverrideForTest: Long? = null

    private val ENCRYPTED_MAGIC = byteArrayOf(
        'A'.code.toByte(), 'Q'.code.toByte(), 'A'.code.toByte(), 'R'.code.toByte(),
        'E'.code.toByte(), 'N'.code.toByte(), 'C'.code.toByte(), '1'.code.toByte()
    )
    private const val ENC_SALT_BYTES = 16
    private const val ENC_IV_BYTES = 12
    private const val ENC_PBKDF2_ITERATIONS = 120_000
    private const val ENC_GCM_TAG_BITS = 128
    private const val IO_BUFFER_SIZE = 16 * 1024
    private const val DEFAULT_RECOMMENDED_SPLIT_THRESHOLD = 32L * 1024L * 1024L
    private const val PRE_COMPRESSED_STORE_EXTS = "jpg,jpeg,png,webp,gif,heic,heif,pdf,zip,gz,7z,rar,docx,xlsx,pptx,mp4,mov,mkv,webm,m4v,mp3,m4a,aac,ogg"

    private val preCompressedExtensions: Set<String> =
        PRE_COMPRESSED_STORE_EXTS.split(',').toSet()

    private class CountingOutputStream(private val delegate: OutputStream) : FilterOutputStream(delegate) {
        var bytesWritten: Long = 0L
            private set

        override fun write(b: Int) {
            delegate.write(b)
            bytesWritten++
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            delegate.write(b, off, len)
            bytesWritten += len
        }
    }

    private class CountingInputStream(private val delegate: InputStream) : FilterInputStream(delegate) {
        var bytesRead: Long = 0L
            private set

        override fun read(): Int {
            val b = delegate.read()
            if (b >= 0) bytesRead++
            return b
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            val count = delegate.read(b, off, len)
            if (count > 0) bytesRead += count
            return count
        }
    }

    private data class PackedFileEntry(
        val token: String,
        val zipEntry: String,
        val sourceFile: File,
        val sha256: String,
        val sizeBytes: Long,
        val crc32: Long,
        val useStored: Boolean,
        val isLocallyEncrypted: Boolean
    )

    private data class PreparedPackPlan(
        val rewrittenSnapshot: BackupSnapshot,
        val packedEntries: List<PackedFileEntry>,
        val missingFilesCount: Int,
        val missingFileNames: List<String>,
        val unreadableFileNames: List<String>,
        val referencedFilesCount: Int,
        val deduplicatedFilesCount: Int,
        val deduplicatedSavedBytes: Long,
        val rawMediaBytes: Long
    )

    private fun isPreCompressedFile(file: File): Boolean =
        file.extension.lowercase() in preCompressedExtensions

    private fun isExcludedCacheOrThumbPath(file: File): Boolean {
        val norm = file.absolutePath.replace('\\', '/').lowercase()
        return norm.contains("/cache/") ||
            norm.contains("/thumbnails/") ||
            norm.contains("/image_cache/") ||
            norm.contains("/restore_staging/")
    }

    private fun computeSha256CrcAndSize(file: File): Triple<String, Long, Long> {
        val digest = MessageDigest.getInstance("SHA-256")
        val crc = CRC32()
        var total = 0L
        val buffer = ByteArray(IO_BUFFER_SIZE)
        BufferedInputStream(FileInputStream(file), IO_BUFFER_SIZE).use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
                crc.update(buffer, 0, read)
                total += read
            }
        }
        val sha = digest.digest().joinToString("") { "%02x".format(it) }
        return Triple(sha, crc.value, total)
    }

    private fun computeFileSha256(file: File): String = computeSha256CrcAndSize(file).first

    private fun preparePackPlan(
        snapshot: BackupSnapshot,
        strictDecryptEncryptedFiles: Boolean = false,
        onProgress: ((BackupProgressUpdate) -> Unit)? = null
    ): PreparedPackPlan {
        val tokenByCanonicalPath = linkedMapOf<String, String>()
        val tokenBySha256 = linkedMapOf<String, String>()
        val packedEntries = mutableListOf<PackedFileEntry>()
        var missingFilesCount = 0
        val missingFileNames = mutableListOf<String>()
        val unreadableFileNames = mutableListOf<String>()
        var referencedFilesCount = 0
        var deduplicatedFilesCount = 0
        var deduplicatedSavedBytes = 0L
        var rawMediaBytes = 0L

        var totalCandidateFiles = 0
        var estimatedCandidateBytes = 0L
        if (onProgress != null) {
            rewriteSnapshotPaths(snapshot) { raw, _ ->
                val trimmed = raw.trim()
                if (trimmed.isNotBlank() &&
                    !trimmed.startsWith("http://", ignoreCase = true) &&
                    !trimmed.startsWith("https://", ignoreCase = true) &&
                    !trimmed.startsWith("content://", ignoreCase = true) &&
                    !trimmed.startsWith(ARCHIVE_PATH_PREFIX)
                ) {
                    val f = if (trimmed.startsWith("file://", ignoreCase = true)) {
                        Uri.parse(trimmed).path?.let { File(it) } ?: File(trimmed)
                    } else {
                        File(trimmed)
                    }
                    if (!isExcludedCacheOrThumbPath(f) && f.exists() && f.isFile && f.canRead() && f.length() > 0L) {
                        totalCandidateFiles++
                        estimatedCandidateBytes += f.length()
                    }
                }
                raw
            }
            onProgress(
                BackupProgressUpdate(
                    fraction = 0.03f,
                    processedCount = 0,
                    totalCount = totalCandidateFiles.coerceAtLeast(1),
                    processedBytes = 0L,
                    totalBytes = estimatedCandidateBytes,
                    stageAr = "جاري فحص السجلات والمرفقات...",
                    stageEn = "Scanning records & attachments..."
                )
            )
        }

        fun resolveLocalFile(rawPath: String): Pair<File?, Boolean> {
            val trimmed = rawPath.trim()
            if (trimmed.isBlank()) return null to false
            if (trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true) ||
                trimmed.startsWith("content://", ignoreCase = true) ||
                trimmed.startsWith(ARCHIVE_PATH_PREFIX)
            ) {
                return null to false
            }
            val candidate = if (trimmed.startsWith("file://", ignoreCase = true)) {
                Uri.parse(trimmed).path?.let { File(it) } ?: File(trimmed)
            } else {
                File(trimmed)
            }
            if (isExcludedCacheOrThumbPath(candidate)) return null to false
            if (candidate.exists() && candidate.isFile && !candidate.canRead()) {
                return candidate to true
            }
            return if (candidate.exists() && candidate.isFile && candidate.canRead() && candidate.length() > 0L) {
                candidate to false
            } else {
                null to false
            }
        }

        fun packPath(rawPath: String, category: String): String {
            val trimmed = rawPath.trim()
            if (trimmed.isBlank()) return rawPath
            val (file, existsButUnreadable) = resolveLocalFile(trimmed)
            if (existsButUnreadable && file != null) {
                unreadableFileNames.add(file.name)
                if (strictDecryptEncryptedFiles) {
                    throw IllegalStateException("Unreadable attachment file cannot be backed up: ${file.name}")
                }
                missingFilesCount++
                return rawPath
            }
            if (file == null) {
                if (!trimmed.startsWith("http://", ignoreCase = true) &&
                    !trimmed.startsWith("https://", ignoreCase = true) &&
                    !trimmed.startsWith(ARCHIVE_PATH_PREFIX)
                ) {
                    val fName = if (trimmed.startsWith("content://", ignoreCase = true)) {
                        trimmed.substringAfterLast('/').ifBlank { trimmed }
                    } else {
                        File(trimmed).name.ifBlank { trimmed }
                    }
                    missingFilesCount++
                    if (missingFileNames.size < 20) missingFileNames.add(fName)
                }
                return rawPath
            }
            referencedFilesCount++
            val canonicalKey = runCatching { file.canonicalPath }.getOrDefault(file.absolutePath)
            tokenByCanonicalPath[canonicalKey]?.let { existingToken ->
                deduplicatedFilesCount++
                deduplicatedSavedBytes += file.length()
                rawMediaBytes += file.length()
                if (onProgress != null && totalCandidateFiles > 0) {
                    val ratio = (referencedFilesCount.toFloat() / totalCandidateFiles.toFloat()).coerceIn(0f, 1f)
                    onProgress(
                        BackupProgressUpdate(
                            fraction = 0.03f + ratio * 0.25f,
                            processedCount = referencedFilesCount,
                            totalCount = totalCandidateFiles,
                            processedBytes = rawMediaBytes,
                            totalBytes = maxOf(estimatedCandidateBytes, rawMediaBytes),
                            stageAr = "جاري فحص وتجهيز المرفقات...",
                            stageEn = "Scanning & preparing attachments..."
                        )
                    )
                }
                return existingToken
            }

            val isLocalEncrypted = com.example.storage.LocalFileCryptoEngine.isEncryptedFile(file)
            val digestResult = com.example.storage.LocalFileCryptoEngine.computePlaintextDigestForBackup(file)
            if (digestResult == null) {
                if (strictDecryptEncryptedFiles) {
                    val msg = if (isLocalEncrypted) {
                        "Unable to decrypt local file for portable backup: ${file.name}"
                    } else {
                        "Corrupted or unreadable attachment file: ${file.name}"
                    }
                    throw IllegalStateException(msg)
                }
                missingFilesCount++
                if (missingFileNames.size < 20) missingFileNames.add(file.name)
                return rawPath
            }
            val (sha256, crc32, sizeBytes) = digestResult
            rawMediaBytes += sizeBytes
            tokenBySha256[sha256]?.let { dedupToken ->
                tokenByCanonicalPath[canonicalKey] = dedupToken
                deduplicatedFilesCount++
                deduplicatedSavedBytes += sizeBytes
                if (onProgress != null && totalCandidateFiles > 0) {
                    val ratio = (referencedFilesCount.toFloat() / totalCandidateFiles.toFloat()).coerceIn(0f, 1f)
                    onProgress(
                        BackupProgressUpdate(
                            fraction = 0.03f + ratio * 0.25f,
                            processedCount = referencedFilesCount,
                            totalCount = totalCandidateFiles,
                            processedBytes = rawMediaBytes,
                            totalBytes = maxOf(estimatedCandidateBytes, rawMediaBytes),
                            stageAr = "جاري فحص وتجهيز المرفقات...",
                            stageEn = "Scanning & preparing attachments..."
                        )
                    )
                }
                return dedupToken
            }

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
            tokenByCanonicalPath[canonicalKey] = token
            tokenBySha256[sha256] = token
            packedEntries.add(
                PackedFileEntry(
                    token = token,
                    zipEntry = zipEntry,
                    sourceFile = file,
                    sha256 = sha256,
                    sizeBytes = sizeBytes,
                    crc32 = crc32,
                    useStored = isPreCompressedFile(file),
                    isLocallyEncrypted = isLocalEncrypted
                )
            )
            if (onProgress != null && totalCandidateFiles > 0) {
                val ratio = (referencedFilesCount.toFloat() / totalCandidateFiles.toFloat()).coerceIn(0f, 1f)
                onProgress(
                    BackupProgressUpdate(
                        fraction = 0.03f + ratio * 0.25f,
                        processedCount = referencedFilesCount,
                        totalCount = totalCandidateFiles,
                        processedBytes = rawMediaBytes,
                        totalBytes = maxOf(estimatedCandidateBytes, rawMediaBytes),
                        stageAr = "جاري فحص وتجهيز المرفقات...",
                        stageEn = "Scanning & preparing attachments..."
                    )
                )
            }
            return token
        }

        val rewrittenSnapshot = rewriteSnapshotPaths(snapshot) { raw, category -> packPath(raw, category) }
        return PreparedPackPlan(
            rewrittenSnapshot = rewrittenSnapshot,
            packedEntries = packedEntries,
            missingFilesCount = missingFilesCount,
            missingFileNames = missingFileNames,
            unreadableFileNames = unreadableFileNames,
            referencedFilesCount = referencedFilesCount,
            deduplicatedFilesCount = deduplicatedFilesCount,
            deduplicatedSavedBytes = deduplicatedSavedBytes,
            rawMediaBytes = rawMediaBytes
        )
    }

    fun inspectBackupEnvelope(file: File): BackupEnvelopeType {
        if (!file.exists() || !file.isFile || file.length() < 4L) return BackupEnvelopeType.UNKNOWN
        val head = ByteArray(12)
        val read = runCatching {
            FileInputStream(file).use { it.read(head) }
        }.getOrDefault(0)
        if (read >= ENCRYPTED_MAGIC.size && head.copyOfRange(0, ENCRYPTED_MAGIC.size).contentEquals(ENCRYPTED_MAGIC)) {
            return BackupEnvelopeType.ENCRYPTED_AQARENC1
        }
        if (read >= 2 && head[0] == 0x50.toByte() && head[1] == 0x4B.toByte()) {
            return BackupEnvelopeType.ZIP_ARCHIVE
        }
        val snippet = runCatching {
            file.inputStream().bufferedReader().use { r ->
                val chars = CharArray(512)
                val n = r.read(chars)
                if (n > 0) String(chars, 0, n) else ""
            }
        }.getOrDefault("")
        val trimmed = snippet.trimStart()
        if (trimmed.startsWith("{")) {
            return if (trimmed.contains("\"aqarSplitManifest\"")) {
                BackupEnvelopeType.SPLIT_MANIFEST
            } else {
                BackupEnvelopeType.PLAIN_JSON
            }
        }
        return BackupEnvelopeType.UNKNOWN
    }

    fun isZipArchiveFile(file: File): Boolean =
        inspectBackupEnvelope(file) == BackupEnvelopeType.ZIP_ARCHIVE

    fun isEncryptedBackupFile(file: File): Boolean =
        inspectBackupEnvelope(file) == BackupEnvelopeType.ENCRYPTED_AQARENC1

    fun inspectBackupFile(file: File, passphrase: String? = null): BackupArchiveInspection {
        return when (inspectBackupEnvelope(file)) {
            BackupEnvelopeType.ENCRYPTED_AQARENC1 -> {
                if (passphrase.isNullOrBlank()) {
                    throw BackupPassphraseRequiredException()
                }
                val tempZip = File.createTempFile("aqar_inspect_", ".zip")
                try {
                    decryptEnvelopeToZipFile(file, tempZip, passphrase)
                    val jsonText = extractBackupJsonFromZip(tempZip)
                        ?: throw IllegalStateException("Archive missing $BACKUP_JSON_ENTRY")
                    BackupArchiveInspection(
                        isZipArchive = true,
                        inspection = inspectJson(jsonText),
                        envelopeType = BackupEnvelopeType.ENCRYPTED_AQARENC1
                    )
                } finally {
                    tempZip.delete()
                }
            }
            BackupEnvelopeType.ZIP_ARCHIVE -> {
                val jsonText = extractBackupJsonFromZip(file)
                    ?: throw IllegalStateException("Archive missing $BACKUP_JSON_ENTRY")
                BackupArchiveInspection(
                    isZipArchive = true,
                    inspection = inspectJson(jsonText),
                    envelopeType = BackupEnvelopeType.ZIP_ARCHIVE
                )
            }
            BackupEnvelopeType.PLAIN_JSON -> {
                if (file.length() > MAX_BACKUP_JSON_BYTES) {
                    throw SecurityException("Backup JSON file exceeds maximum allowed size")
                }
                val jsonText = file.readText(Charsets.UTF_8)
                BackupArchiveInspection(
                    isZipArchive = false,
                    inspection = inspectJson(jsonText),
                    envelopeType = BackupEnvelopeType.PLAIN_JSON
                )
            }
            else -> throw IllegalStateException("Unsupported or corrupted backup file format")
        }
    }

    fun estimateBackupArchive(snapshot: BackupSnapshot): BackupSizeEstimate {
        val plan = preparePackPlan(snapshot)
        val rawJsonBytes = encodeToJson(plan.rewrittenSnapshot).toByteArray(Charsets.UTF_8).size.toLong()
        val estJsonCompressed = (rawJsonBytes * 0.28).toLong().coerceAtLeast(minOf(rawJsonBytes, 512L))
        var estMediaBytes = 0L
        plan.packedEntries.forEach { entry ->
            estMediaBytes += if (entry.useStored) {
                entry.sizeBytes
            } else {
                (entry.sizeBytes * 0.65).toLong().coerceAtLeast(1L)
            }
        }
        val estTotal = estJsonCompressed + estMediaBytes + (plan.packedEntries.size * 180L) + 1024L
        val rawTotal = rawJsonBytes + plan.rawMediaBytes
        val savings = (rawTotal - estTotal).coerceAtLeast(0L)
        val savingsPct = if (rawTotal > 0L) ((savings.toDouble() / rawTotal.toDouble()) * 100.0).coerceIn(0.0, 99.9) else 0.0
        val recordsCount = snapshot.properties.size + snapshot.units.size + snapshot.tenants.size +
            snapshot.payments.size + snapshot.expenses.size + snapshot.marketingOffers.size +
            snapshot.marketingLeads.size + snapshot.tasks.size + snapshot.legalActions.size +
            snapshot.paymentSchedules.size + snapshot.scheduledInstallments.size +
            snapshot.paymentCollectionTransactions.size
        return BackupSizeEstimate(
            totalRecordsCount = recordsCount,
            referencedFilesCount = plan.referencedFilesCount,
            uniqueFilesCount = plan.packedEntries.size,
            duplicateFilesCount = plan.deduplicatedFilesCount,
            missingFilesCount = plan.missingFilesCount,
            rawJsonBytes = rawJsonBytes,
            rawMediaBytes = plan.rawMediaBytes,
            duplicateSavedBytes = plan.deduplicatedSavedBytes,
            estimatedJsonCompressedBytes = estJsonCompressed,
            estimatedMediaArchiveBytes = estMediaBytes,
            estimatedTotalArchiveBytes = estTotal,
            estimatedSavingsBytes = savings,
            estimatedSavingsPercent = savingsPct,
            recommendedSplitArchive = estTotal > DEFAULT_RECOMMENDED_SPLIT_THRESHOLD
        )
    }

    fun verifyBackupStreamHeader(inputStream: InputStream, expectEncrypted: Boolean): Boolean {
        val head = ByteArray(12)
        val read = runCatching { inputStream.read(head) }.getOrDefault(0)
        return if (expectEncrypted) {
            read >= ENCRYPTED_MAGIC.size && head.copyOfRange(0, ENCRYPTED_MAGIC.size).contentEquals(ENCRYPTED_MAGIC)
        } else {
            read >= 2 && head[0] == 0x50.toByte() && head[1] == 0x4B.toByte()
        }
    }

    fun writeBackupArchive(
        outputStream: OutputStream,
        snapshot: BackupSnapshot,
        onProgress: ((BackupProgressUpdate) -> Unit)? = null
    ): BackupArchiveExportResult = writeBackupArchiveInternal(
        outputStream = outputStream,
        snapshot = snapshot,
        isEncrypted = false,
        onProgress = onProgress
    )

    fun writeEncryptedBackupArchive(
        outputStream: OutputStream,
        snapshot: BackupSnapshot,
        passphrase: String,
        onProgress: ((BackupProgressUpdate) -> Unit)? = null
    ): BackupArchiveExportResult {
        require(passphrase.isNotBlank()) { "Passphrase must not be blank for encrypted backups" }
        val salt = ByteArray(ENC_SALT_BYTES).also { SecureRandom().nextBytes(it) }
        val iv = ByteArray(ENC_IV_BYTES).also { SecureRandom().nextBytes(it) }
        val key = deriveAesKey(passphrase.toCharArray(), salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(ENC_GCM_TAG_BITS, iv))
        }
        val bufferedOut = BufferedOutputStream(outputStream, IO_BUFFER_SIZE)
        bufferedOut.write(ENCRYPTED_MAGIC)
        bufferedOut.write(salt)
        bufferedOut.write(iv)
        bufferedOut.flush()

        val countingCipher = CountingOutputStream(bufferedOut)
        val cipherOut = CipherOutputStream(countingCipher, cipher)
        val result = writeBackupArchiveInternal(
            outputStream = cipherOut,
            snapshot = snapshot,
            isEncrypted = true,
            onProgress = onProgress
        )
        cipherOut.flush()
        cipherOut.close()
        return result.copy(
            compressedArchiveBytes = ENCRYPTED_MAGIC.size + ENC_SALT_BYTES + ENC_IV_BYTES + countingCipher.bytesWritten,
            isEncrypted = true
        )
    }

    fun writeSplitBackupArchive(
        outputDir: File,
        baseFileName: String,
        snapshot: BackupSnapshot,
        maxPartBytes: Long,
        passphrase: String? = null
    ): BackupSplitResult {
        require(maxPartBytes >= 4L * 1024L) { "Part size threshold must be at least 4KB" }
        outputDir.mkdirs()
        val stagingArchive = File.createTempFile("aqar_split_src_", ".tmp", outputDir)
        val partFiles = mutableListOf<File>()
        val manifestFile = File(outputDir, "${baseFileName}.parts_manifest.json")
        try {
            val exportRes = FileOutputStream(stagingArchive).buffered(IO_BUFFER_SIZE).use { out ->
                if (!passphrase.isNullOrBlank()) {
                    writeEncryptedBackupArchive(out, snapshot, passphrase)
                } else {
                    writeBackupArchive(out, snapshot)
                }
            }
            val totalSha = computeFileSha256(stagingArchive)
            val totalSize = stagingArchive.length()
            val expectedParts = ((totalSize + maxPartBytes - 1L) / maxPartBytes).coerceAtLeast(1L)
            if (expectedParts > MAX_SPLIT_PARTS) {
                throw IllegalStateException("Split backup exceeds maximum part count limit ($MAX_SPLIT_PARTS)")
            }
            ensureEnoughUsableSpace(outputDir, totalSize + MIN_REQUIRED_FREE_SPACE_BUFFER)
            val partsInfo = mutableListOf<BackupSplitPartInfo>()
            val buffer = ByteArray(IO_BUFFER_SIZE)

            BufferedInputStream(FileInputStream(stagingArchive), IO_BUFFER_SIZE).use { input ->
                var partNum = 1
                var remainingTotal = totalSize
                while (remainingTotal > 0L) {
                    val partName = "${baseFileName}.part%03d".format(partNum)
                    val partFile = File(outputDir, partName)
                    val partDigest = MessageDigest.getInstance("SHA-256")
                    var writtenInPart = 0L
                    BufferedOutputStream(FileOutputStream(partFile), IO_BUFFER_SIZE).use { partOut ->
                        while (writtenInPart < maxPartBytes) {
                            val maxToRead = minOf(buffer.size.toLong(), maxPartBytes - writtenInPart).toInt()
                            val read = input.read(buffer, 0, maxToRead)
                            if (read <= 0) break
                            partDigest.update(buffer, 0, read)
                            partOut.write(buffer, 0, read)
                            writtenInPart += read
                        }
                    }
                    remainingTotal -= writtenInPart
                    val partSha = partDigest.digest().joinToString("") { "%02x".format(it) }
                    partFiles.add(partFile)
                    partsInfo.add(
                        BackupSplitPartInfo(
                            partNumber = partNum,
                            fileName = partName,
                            sizeBytes = writtenInPart,
                            sha256 = partSha
                        )
                    )
                    partNum++
                }
            }

            val manifestJson = JSONObject().apply {
                put("aqarSplitManifest", true)
                put("schemaVersion", SCHEMA_VERSION)
                put("encrypted", !passphrase.isNullOrBlank())
                put("totalBytes", totalSize)
                put("totalSha256", totalSha)
                put("partCount", partsInfo.size)
                put("parts", JSONArray().apply {
                    partsInfo.forEach { p ->
                        put(JSONObject().apply {
                            put("partNumber", p.partNumber)
                            put("fileName", p.fileName)
                            put("sizeBytes", p.sizeBytes)
                            put("sha256", p.sha256)
                        })
                    }
                })
            }
            manifestFile.writeText(manifestJson.toString(2), Charsets.UTF_8)

            return BackupSplitResult(
                manifestFile = manifestFile,
                partFiles = partFiles,
                partsInfo = partsInfo,
                totalArchiveBytes = totalSize,
                totalArchiveSha256 = totalSha,
                exportResult = exportRes.copy(compressedArchiveBytes = totalSize)
            )
        } catch (t: Throwable) {
            partFiles.forEach { runCatching { it.delete() } }
            runCatching { manifestFile.delete() }
            throw t
        } finally {
            stagingArchive.delete()
        }
    }

    fun reassembleSplitBackupParts(
        manifestFile: File,
        destArchiveFile: File
    ): File {
        if (!manifestFile.exists() || !manifestFile.isFile || manifestFile.length() > MAX_MANIFEST_JSON_BYTES) {
            throw IllegalStateException("Invalid or oversized split backup manifest")
        }
        val root = JSONObject(manifestFile.readText(Charsets.UTF_8))
        if (!root.optBoolean("aqarSplitManifest", false)) {
            throw IllegalStateException("Not a valid AqarPlus split backup manifest")
        }
        val expectedTotalBytes = root.getLong("totalBytes")
        val maxTotal = maxTotalDecompressedBytesOverrideForTest ?: MAX_ZIP_TOTAL_DECOMPRESSED_BYTES
        if (expectedTotalBytes <= 0L || expectedTotalBytes > maxTotal) {
            throw SecurityException("Split backup declared size is out of safe bounds: $expectedTotalBytes")
        }
        val expectedTotalSha = root.getString("totalSha256")
        val partsArr = root.getJSONArray("parts")
        if (partsArr.length() <= 0 || partsArr.length() > MAX_SPLIT_PARTS) {
            throw SecurityException("Invalid split backup part count: ${partsArr.length()}")
        }
        val declaredPartCount = if (root.has("partCount")) root.getInt("partCount") else partsArr.length()
        if (declaredPartCount != partsArr.length()) {
            throw IllegalStateException("Split manifest partCount mismatch")
        }

        val destParent = destArchiveFile.parentFile ?: throw IllegalStateException("Missing reassembly destination directory")
        destParent.mkdirs()
        ensureEnoughUsableSpace(destParent, expectedTotalBytes + MIN_REQUIRED_FREE_SPACE_BUFFER)

        val baseDir = manifestFile.parentFile ?: throw IllegalStateException("Missing split manifest parent dir")
        val baseDirCanonical = runCatching { baseDir.canonicalPath }.getOrDefault(baseDir.absolutePath)
        val seenPartNames = hashSetOf<String>()
        val seenPartNumbers = hashSetOf<Int>()
        val totalDigest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(IO_BUFFER_SIZE)
        var totalWritten = 0L

        try {
            BufferedOutputStream(FileOutputStream(destArchiveFile), IO_BUFFER_SIZE).use { destOut ->
                for (i in 0 until partsArr.length()) {
                    val item = partsArr.getJSONObject(i)
                    val partNum = item.optInt("partNumber", i + 1)
                    if (!seenPartNumbers.add(partNum)) {
                        throw SecurityException("Duplicate split backup partNumber: $partNum")
                    }
                    val partName = item.getString("fileName")
                    if (partName.isBlank() ||
                        partName.contains('\u0000') ||
                        partName.contains('/') ||
                        partName.contains('\\') ||
                        partName.contains("..") ||
                        !seenPartNames.add(partName)
                    ) {
                        throw SecurityException("Unsafe or duplicate split backup part name: $partName")
                    }
                    val expectedSize = item.getLong("sizeBytes")
                    if (expectedSize <= 0L || totalWritten + expectedSize > expectedTotalBytes) {
                        throw SecurityException("Invalid split backup part size for: $partName")
                    }
                    val expectedSha = item.getString("sha256")
                    val partFile = File(baseDir, partName)
                    val partCanonical = runCatching { partFile.canonicalPath }.getOrDefault("")
                    if (!partCanonical.startsWith("$baseDirCanonical${File.separator}") || !partFile.exists()) {
                        throw IllegalStateException("Missing split backup part: $partName")
                    }
                    if (partFile.length() != expectedSize) {
                        throw IllegalStateException("Split backup part size mismatch: $partName")
                    }
                    val partDigest = MessageDigest.getInstance("SHA-256")
                    BufferedInputStream(FileInputStream(partFile), IO_BUFFER_SIZE).use { partIn ->
                        var partRead = 0L
                        while (true) {
                            val read = partIn.read(buffer)
                            if (read <= 0) break
                            partRead += read
                            if (partRead > expectedSize) {
                                throw IllegalStateException("Split backup part size overflow: $partName")
                            }
                            partDigest.update(buffer, 0, read)
                            totalDigest.update(buffer, 0, read)
                            destOut.write(buffer, 0, read)
                            totalWritten += read
                        }
                    }
                    val actualPartSha = partDigest.digest().joinToString("") { "%02x".format(it) }
                    if (!actualPartSha.equals(expectedSha, ignoreCase = true)) {
                        throw IllegalStateException("Corrupted split backup part checksum: $partName")
                    }
                }
            }
            if (totalWritten != expectedTotalBytes) {
                throw IllegalStateException("Reassembled archive size mismatch")
            }
            val actualTotalSha = totalDigest.digest().joinToString("") { "%02x".format(it) }
            if (!actualTotalSha.equals(expectedTotalSha, ignoreCase = true)) {
                throw IllegalStateException("Reassembled archive checksum mismatch")
            }
            return destArchiveFile
        } catch (t: Throwable) {
            runCatching { destArchiveFile.delete() }
            throw t
        }
    }

    private fun writeBackupArchiveInternal(
        outputStream: OutputStream,
        snapshot: BackupSnapshot,
        isEncrypted: Boolean,
        onProgress: ((BackupProgressUpdate) -> Unit)? = null
    ): BackupArchiveExportResult {
        var maxEmittedFraction = 0f
        fun emitProgress(
            fraction: Float,
            processedCount: Int,
            totalCount: Int,
            processedBytes: Long,
            totalBytes: Long,
            stageAr: String,
            stageEn: String
        ) {
            if (onProgress == null) return
            val clamped = fraction.coerceIn(maxEmittedFraction, 1.0f)
            maxEmittedFraction = clamped
            onProgress(
                BackupProgressUpdate(
                    fraction = clamped,
                    processedCount = processedCount,
                    totalCount = totalCount,
                    processedBytes = processedBytes,
                    totalBytes = totalBytes,
                    stageAr = stageAr,
                    stageEn = stageEn
                )
            )
        }

        val plan = preparePackPlan(
            snapshot = snapshot,
            strictDecryptEncryptedFiles = true,
            onProgress = if (onProgress != null) {
                { update ->
                    emitProgress(
                        fraction = update.fraction,
                        processedCount = update.processedCount,
                        totalCount = update.totalCount,
                        processedBytes = update.processedBytes,
                        totalBytes = update.totalBytes,
                        stageAr = update.stageAr,
                        stageEn = update.stageEn
                    )
                }
            } else null
        )

        val recordsCount = snapshot.properties.size + snapshot.units.size + snapshot.tenants.size +
            snapshot.payments.size + snapshot.expenses.size + snapshot.marketingOffers.size +
            snapshot.marketingLeads.size + snapshot.tasks.size + snapshot.legalActions.size +
            snapshot.paymentSchedules.size + snapshot.scheduledInstallments.size +
            snapshot.paymentCollectionTransactions.size

        val reportTotalCount = if (plan.packedEntries.isNotEmpty()) {
            plan.packedEntries.size
        } else {
            recordsCount.coerceAtLeast(1)
        }

        emitProgress(
            fraction = 0.29f,
            processedCount = 0,
            totalCount = reportTotalCount,
            processedBytes = 0L,
            totalBytes = plan.rawMediaBytes,
            stageAr = "جاري تجهيز وتنسيق قاعدة البيانات...",
            stageEn = "Serializing database records..."
        )

        val jsonBytes = encodeToJson(plan.rewrittenSnapshot).toByteArray(Charsets.UTF_8)
        val totalPayloadBytes = (jsonBytes.size.toLong() + plan.packedEntries.sumOf { it.sizeBytes }).coerceAtLeast(1L)
        var processedPayloadBytes = 0L
        val countingOut = CountingOutputStream(BufferedOutputStream(outputStream, IO_BUFFER_SIZE))
        val manifestFiles = JSONArray()
        val copyStageAr = if (isEncrypted) {
            "جاري ضغط وتشفير البيانات والمرفقات..."
        } else {
            "جاري ضغط وحفظ البيانات والمرفقات..."
        }
        val copyStageEn = if (isEncrypted) {
            "Compressing & encrypting data and attachments..."
        } else {
            "Compressing & saving data and attachments..."
        }

        ZipOutputStream(countingOut).use { zip ->
            zip.setLevel(Deflater.BEST_COMPRESSION)

            val jsonEntry = ZipEntry(BACKUP_JSON_ENTRY).apply { method = ZipEntry.DEFLATED }
            zip.putNextEntry(jsonEntry)
            var jsonOffset = 0
            while (jsonOffset < jsonBytes.size) {
                val len = minOf(IO_BUFFER_SIZE, jsonBytes.size - jsonOffset)
                zip.write(jsonBytes, jsonOffset, len)
                jsonOffset += len
                processedPayloadBytes += len
                if (jsonOffset >= jsonBytes.size || jsonOffset % (IO_BUFFER_SIZE * 4) == 0) {
                    val byteRatio = (processedPayloadBytes.toFloat() / totalPayloadBytes.toFloat()).coerceIn(0f, 1f)
                    emitProgress(
                        fraction = 0.30f + byteRatio * 0.60f,
                        processedCount = 0,
                        totalCount = reportTotalCount,
                        processedBytes = processedPayloadBytes,
                        totalBytes = totalPayloadBytes,
                        stageAr = copyStageAr,
                        stageEn = copyStageEn
                    )
                }
            }
            zip.closeEntry()

            val buffer = ByteArray(IO_BUFFER_SIZE)
            plan.packedEntries.forEachIndexed { idx, entry ->
                if (entry.useStored) {
                    val storedEntry = ZipEntry(entry.zipEntry).apply {
                        method = ZipEntry.STORED
                        size = entry.sizeBytes
                        compressedSize = entry.sizeBytes
                        crc = entry.crc32
                    }
                    zip.putNextEntry(storedEntry)
                } else {
                    val deflatedEntry = ZipEntry(entry.zipEntry).apply {
                        method = ZipEntry.DEFLATED
                    }
                    zip.putNextEntry(deflatedEntry)
                }
                var bytesSinceReport = 0L
                val streamedOk = if (entry.isLocallyEncrypted) {
                    com.example.storage.LocalFileCryptoEngine.copyDecryptedFileToStream(
                        sourceFile = entry.sourceFile,
                        outputStream = zip
                    ) { chunkLen ->
                        processedPayloadBytes += chunkLen
                        bytesSinceReport += chunkLen
                        if (bytesSinceReport >= 64L * 1024L) {
                            bytesSinceReport = 0L
                            val byteRatio = (processedPayloadBytes.toFloat() / totalPayloadBytes.toFloat()).coerceIn(0f, 1f)
                            emitProgress(
                                fraction = 0.30f + byteRatio * 0.60f,
                                processedCount = idx,
                                totalCount = reportTotalCount,
                                processedBytes = processedPayloadBytes,
                                totalBytes = totalPayloadBytes,
                                stageAr = copyStageAr,
                                stageEn = copyStageEn
                            )
                        }
                    }
                } else {
                    BufferedInputStream(FileInputStream(entry.sourceFile), IO_BUFFER_SIZE).use { input ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            zip.write(buffer, 0, read)
                            processedPayloadBytes += read
                            bytesSinceReport += read
                            if (bytesSinceReport >= 64L * 1024L) {
                                bytesSinceReport = 0L
                                val byteRatio = (processedPayloadBytes.toFloat() / totalPayloadBytes.toFloat()).coerceIn(0f, 1f)
                                emitProgress(
                                    fraction = 0.30f + byteRatio * 0.60f,
                                    processedCount = idx,
                                    totalCount = reportTotalCount,
                                    processedBytes = processedPayloadBytes,
                                    totalBytes = totalPayloadBytes,
                                    stageAr = copyStageAr,
                                    stageEn = copyStageEn
                                )
                            }
                        }
                    }
                    true
                }
                if (!streamedOk) {
                    throw IllegalStateException("Failed to stream attachment into backup archive: ${entry.sourceFile.name}")
                }
                zip.closeEntry()
                manifestFiles.put(
                    JSONObject().apply {
                        put("token", entry.token)
                        put("zipEntry", entry.zipEntry)
                        put("sha256", entry.sha256)
                        put("sizeBytes", entry.sizeBytes)
                        put("compression", if (entry.useStored) "STORED" else "DEFLATED")
                    }
                )
                val byteRatio = (processedPayloadBytes.toFloat() / totalPayloadBytes.toFloat()).coerceIn(0f, 1f)
                emitProgress(
                    fraction = 0.30f + byteRatio * 0.60f,
                    processedCount = idx + 1,
                    totalCount = reportTotalCount,
                    processedBytes = processedPayloadBytes,
                    totalBytes = totalPayloadBytes,
                    stageAr = copyStageAr,
                    stageEn = copyStageEn
                )
            }

            emitProgress(
                fraction = 0.92f,
                processedCount = reportTotalCount,
                totalCount = reportTotalCount,
                processedBytes = totalPayloadBytes,
                totalBytes = totalPayloadBytes,
                stageAr = "جاري كتابة فهرس الملفات وبصمات التحقق...",
                stageEn = "Writing manifest & integrity checksums..."
            )

            val manifestObj = JSONObject().apply {
                put("schemaVersion", SCHEMA_VERSION)
                put("exportedAtMillis", snapshot.exportedAtMillis)
                put("fileCount", plan.packedEntries.size)
                put("referencedFilesCount", plan.referencedFilesCount)
                put("deduplicatedFilesCount", plan.deduplicatedFilesCount)
                put("deduplicatedSavedBytes", plan.deduplicatedSavedBytes)
                put("missingFilesCount", plan.missingFilesCount)
                put("encrypted", isEncrypted)
                put("files", manifestFiles)
            }
            val manifestEntry = ZipEntry(BACKUP_MANIFEST_ENTRY).apply { method = ZipEntry.DEFLATED }
            zip.putNextEntry(manifestEntry)
            zip.write(manifestObj.toString(2).toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            zip.finish()
        }

        val originalPayloadBytes = jsonBytes.size.toLong() + plan.rawMediaBytes
        emitProgress(
            fraction = 1.0f,
            processedCount = reportTotalCount,
            totalCount = reportTotalCount,
            processedBytes = originalPayloadBytes,
            totalBytes = originalPayloadBytes,
            stageAr = "اكتمل تجهيز ملف النسخة الاحتياطية",
            stageEn = "Backup archive saved"
        )
        return BackupArchiveExportResult(
            includedFilesCount = plan.packedEntries.size,
            missingFilesCount = plan.missingFilesCount,
            deduplicatedFilesCount = plan.deduplicatedFilesCount,
            deduplicatedSavedBytes = plan.deduplicatedSavedBytes,
            originalPayloadBytes = originalPayloadBytes,
            compressedArchiveBytes = countingOut.bytesWritten,
            isEncrypted = isEncrypted,
            missingFileNames = plan.missingFileNames,
            unreadableFileNames = plan.unreadableFileNames
        )
    }

    private fun deriveAesKey(passphrase: CharArray, salt: ByteArray): SecretKeySpec {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(passphrase, salt, ENC_PBKDF2_ITERATIONS, 256)
        val secret = factory.generateSecret(spec)
        return SecretKeySpec(secret.encoded, "AES")
    }

    private fun validateZipEntryName(rawName: String, allowDirectory: Boolean): String {
        if (rawName.contains('\u0000')) {
            throw SecurityException("Unsafe zip entry containing NUL byte: $rawName")
        }
        val segments = rawName.split('/', '\\')
        if (segments.any { it == ".." || it == "." || it.contains(':') }) {
            throw SecurityException("Unsafe zip path traversal attempt: $rawName")
        }
        val normalized = rawName.replace('\\', '/').trimStart('/')
        if (normalized.isBlank()) {
            throw SecurityException("Empty zip entry path")
        }
        if (allowDirectory) {
            return normalized
        }
        val isAllowedFile = normalized == BACKUP_JSON_ENTRY ||
            normalized == BACKUP_MANIFEST_ENTRY ||
            (normalized.startsWith(ARCHIVE_FILES_DIR) && normalized.removePrefix(ARCHIVE_FILES_DIR).isNotBlank())
        if (!isAllowedFile) {
            throw SecurityException("Unexpected ZIP entry outside allowed archive layout: $normalized")
        }
        return normalized
    }

    private fun ensureEnoughUsableSpace(dir: File, requiredBytes: Long) {
        if (requiredBytes <= 0L) return
        val override = freeSpaceOverrideBytesForTest
        val available = if (override != null) {
            override
        } else {
            var probe: File? = dir
            while (probe != null && !probe.exists()) {
                probe = probe.parentFile
            }
            probe?.usableSpace ?: 0L
        }
        if (override != null && available < requiredBytes) {
            throw IllegalStateException("No space left (ENOSPC): required $requiredBytes bytes, available $available bytes")
        }
        if (available > 0L && available < requiredBytes) {
            throw IllegalStateException("No space left (ENOSPC): required $requiredBytes bytes, available $available bytes")
        }
    }

    private fun verifyWrittenZipEntries(
        zipFile: File,
        expectManifestFileCount: Int? = null
    ) {
        val seenEntries = hashSetOf<String>()
        val shaByZipEntry = linkedMapOf<String, String>()
        val sizeByZipEntry = linkedMapOf<String, Long>()
        var jsonText: String? = null
        var manifestText: String? = null
        var entryCount = 0
        var totalDecompressedBytes = 0L
        val maxSingle = maxSingleEntryBytesOverrideForTest ?: MAX_ZIP_SINGLE_ENTRY_BYTES
        val maxTotal = maxTotalDecompressedBytesOverrideForTest ?: MAX_ZIP_TOTAL_DECOMPRESSED_BYTES
        val countingIn = CountingInputStream(BufferedInputStream(FileInputStream(zipFile), IO_BUFFER_SIZE))
        val buffer = ByteArray(IO_BUFFER_SIZE)

        ZipInputStream(countingIn).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                entryCount++
                if (entryCount > MAX_ZIP_ENTRIES) {
                    throw SecurityException("ZIP entry limit exceeded ($MAX_ZIP_ENTRIES)")
                }
                if (entry.isDirectory) {
                    validateZipEntryName(entry.name, allowDirectory = true)
                    zip.closeEntry()
                    continue
                }
                val entryName = validateZipEntryName(entry.name, allowDirectory = false)
                if (!seenEntries.add(entryName)) {
                    throw SecurityException("Duplicate ZIP entry rejected: $entryName")
                }
                if (entry.size > maxSingle) {
                    throw SecurityException("ZIP entry exceeds maximum size: $entryName")
                }
                when (entryName) {
                    BACKUP_JSON_ENTRY -> {
                        val txt = readUtf8EntryWithLimit(zip, MAX_BACKUP_JSON_BYTES, BACKUP_JSON_ENTRY)
                        totalDecompressedBytes += txt.toByteArray(Charsets.UTF_8).size
                        jsonText = txt
                    }
                    BACKUP_MANIFEST_ENTRY -> {
                        val txt = readUtf8EntryWithLimit(zip, MAX_MANIFEST_JSON_BYTES, BACKUP_MANIFEST_ENTRY)
                        totalDecompressedBytes += txt.toByteArray(Charsets.UTF_8).size
                        manifestText = txt
                    }
                    else -> {
                        val digest = MessageDigest.getInstance("SHA-256")
                        var entryBytes = 0L
                        while (true) {
                            val read = zip.read(buffer)
                            if (read <= 0) break
                            entryBytes += read
                            totalDecompressedBytes += read
                            if (entryBytes > maxSingle || totalDecompressedBytes > maxTotal) {
                                throw SecurityException("ZIP decompressed size limit exceeded during verification")
                            }
                            digest.update(buffer, 0, read)
                        }
                        shaByZipEntry[entryName] = digest.digest().joinToString("") { "%02x".format(it) }
                        sizeByZipEntry[entryName] = entryBytes
                    }
                }
                zip.closeEntry()
            }
        }
        val rawJson = jsonText ?: throw IllegalStateException("Archive missing $BACKUP_JSON_ENTRY")
        decodeFromJson(rawJson)
        val rawManifest = manifestText ?: throw IllegalStateException("Archive missing $BACKUP_MANIFEST_ENTRY")
        val manifestObj = JSONObject(rawManifest)
        val filesArr = manifestObj.optJSONArray("files") ?: JSONArray()
        if (expectManifestFileCount != null && filesArr.length() != expectManifestFileCount) {
            throw IllegalStateException("Backup archive attachment count mismatch")
        }
        if (manifestObj.has("fileCount") && manifestObj.getInt("fileCount") != filesArr.length()) {
            throw IllegalStateException("Manifest fileCount mismatch")
        }
        val expectedEntries = hashSetOf<String>()
        for (i in 0 until filesArr.length()) {
            val item = filesArr.getJSONObject(i)
            val zipEntry = validateZipEntryName(item.optString("zipEntry", ""), allowDirectory = false)
            if (!expectedEntries.add(zipEntry)) {
                throw IllegalStateException("Duplicate entry in manifest: $zipEntry")
            }
            val expectedSha = item.optString("sha256", "")
            val actualSha = shaByZipEntry[zipEntry]
                ?: throw IllegalStateException("Missing file entry in written backup: $zipEntry")
            if (expectedSha.isBlank() || !expectedSha.equals(actualSha, ignoreCase = true)) {
                throw IllegalStateException("Checksum mismatch in written backup: $zipEntry")
            }
            if (item.has("sizeBytes")) {
                val expectedSize = item.optLong("sizeBytes", -1L)
                val actualSize = sizeByZipEntry[zipEntry] ?: -1L
                if (expectedSize >= 0L && actualSize != expectedSize) {
                    throw IllegalStateException("File size mismatch in written backup: $zipEntry")
                }
            }
        }
        if (expectedEntries.size != shaByZipEntry.size) {
            throw IllegalStateException("Backup archive contains unmanifested entries")
        }
    }

    /**
     * Full post-creation archive integrity verification (used before confirming backup success).
     */
    fun verifyWrittenBackupArchive(
        archiveFile: File,
        passphrase: String? = null,
        expectManifestFileCount: Int? = null
    ) {
        if (!archiveFile.exists() || !archiveFile.isFile || archiveFile.length() <= 0L) {
            throw IllegalStateException("Written backup archive is missing or empty")
        }
        when (inspectBackupEnvelope(archiveFile)) {
            BackupEnvelopeType.ENCRYPTED_AQARENC1 -> {
                if (passphrase.isNullOrBlank()) throw BackupPassphraseRequiredException()
                val parentDir = archiveFile.parentFile ?: throw IllegalStateException("Missing parent directory")
                val tempZip = File.createTempFile("aqar_verify_", ".zip", parentDir)
                try {
                    decryptEnvelopeToZipFile(archiveFile, tempZip, passphrase)
                    verifyWrittenZipEntries(tempZip, expectManifestFileCount)
                } finally {
                    tempZip.delete()
                }
            }
            BackupEnvelopeType.ZIP_ARCHIVE -> {
                verifyWrittenZipEntries(archiveFile, expectManifestFileCount)
            }
            else -> throw IllegalStateException("Written backup file header verification failed")
        }
    }

    private fun decryptEnvelopeToZipFile(
        encryptedFile: File,
        destZipFile: File,
        passphrase: String,
        onBytesProgress: ((readBytes: Long, totalBytes: Long) -> Unit)? = null
    ) {
        if (passphrase.isBlank()) throw BackupPassphraseRequiredException()
        val encryptedTotalBytes = encryptedFile.length()
        if (encryptedTotalBytes <= ENCRYPTED_MAGIC.size + ENC_SALT_BYTES + ENC_IV_BYTES + 16L) {
            throw BackupInvalidPassphraseOrCorruptException("Encrypted backup file is truncated")
        }
        val destParent = destZipFile.parentFile
        if (destParent != null) {
            destParent.mkdirs()
            ensureEnoughUsableSpace(destParent, encryptedTotalBytes + MIN_REQUIRED_FREE_SPACE_BUFFER)
        }
        val tmpZipStage = File(
            destParent ?: encryptedFile.parentFile,
            ".${destZipFile.name}.${System.nanoTime()}.dec_tmp"
        )
        try {
            BufferedInputStream(FileInputStream(encryptedFile), IO_BUFFER_SIZE).use { rawIn ->
                val magic = ByteArray(ENCRYPTED_MAGIC.size)
                if (rawIn.read(magic) != ENCRYPTED_MAGIC.size || !magic.contentEquals(ENCRYPTED_MAGIC)) {
                    throw BackupInvalidPassphraseOrCorruptException("Invalid encrypted backup header")
                }
                val salt = ByteArray(ENC_SALT_BYTES)
                val iv = ByteArray(ENC_IV_BYTES)
                if (rawIn.read(salt) != ENC_SALT_BYTES || rawIn.read(iv) != ENC_IV_BYTES) {
                    throw BackupInvalidPassphraseOrCorruptException("Truncated encryption header")
                }
                val headerSize = (ENCRYPTED_MAGIC.size + ENC_SALT_BYTES + ENC_IV_BYTES).toLong()
                val cipherBodyTotal = (encryptedTotalBytes - headerSize).coerceAtLeast(1L)
                val countingRawIn = CountingInputStream(rawIn)
                val key = deriveAesKey(passphrase.toCharArray(), salt)
                val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
                    init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(ENC_GCM_TAG_BITS, iv))
                }
                val buffer = ByteArray(IO_BUFFER_SIZE)
                var bytesSinceReport = 0L
                BufferedOutputStream(FileOutputStream(tmpZipStage), IO_BUFFER_SIZE).use { out ->
                    while (true) {
                        val read = countingRawIn.read(buffer)
                        if (read <= 0) break
                        val dec = cipher.update(buffer, 0, read)
                        if (dec != null && dec.isNotEmpty()) {
                            out.write(dec)
                        }
                        bytesSinceReport += read
                        if (onBytesProgress != null && bytesSinceReport >= 64L * 1024L) {
                            bytesSinceReport = 0L
                            onBytesProgress(countingRawIn.bytesRead.coerceAtMost(cipherBodyTotal), cipherBodyTotal)
                        }
                    }
                    // Verify AES-GCM 128-bit authentication tag before publishing decrypted archive
                    val tail = cipher.doFinal()
                    if (tail != null && tail.isNotEmpty()) {
                        out.write(tail)
                    }
                    out.flush()
                }
                onBytesProgress?.invoke(cipherBodyTotal, cipherBodyTotal)
            }
            if (destZipFile.exists()) destZipFile.delete()
            if (!tmpZipStage.renameTo(destZipFile)) {
                throw IllegalStateException("Failed to finalize decrypted archive staging file")
            }
            if (!isZipArchiveFile(destZipFile)) {
                throw BackupInvalidPassphraseOrCorruptException("Decrypted payload is not a valid archive")
            }
        } catch (e: BackupPassphraseRequiredException) {
            tmpZipStage.delete()
            destZipFile.delete()
            throw e
        } catch (e: BackupInvalidPassphraseOrCorruptException) {
            tmpZipStage.delete()
            destZipFile.delete()
            throw e
        } catch (t: Throwable) {
            tmpZipStage.delete()
            destZipFile.delete()
            throw BackupInvalidPassphraseOrCorruptException(t.localizedMessage ?: "Incorrect passphrase or corrupted archive")
        }
    }

    fun readBackupArchiveFromFile(
        file: File,
        targetFilesDir: File,
        passphrase: String? = null,
        onProgress: ((BackupProgressUpdate) -> Unit)? = null
    ): BackupSnapshot {
        var maxEmittedFraction = 0f
        fun emitProgress(
            fraction: Float,
            processedCount: Int,
            totalCount: Int,
            processedBytes: Long,
            totalBytes: Long,
            stageAr: String,
            stageEn: String
        ) {
            if (onProgress == null) return
            val clamped = fraction.coerceIn(maxEmittedFraction, 1.0f)
            maxEmittedFraction = clamped
            onProgress(
                BackupProgressUpdate(
                    fraction = clamped,
                    processedCount = processedCount,
                    totalCount = totalCount,
                    processedBytes = processedBytes,
                    totalBytes = totalBytes,
                    stageAr = stageAr,
                    stageEn = stageEn
                )
            )
        }

        val totalArchiveFileBytes = file.length().coerceAtLeast(1L)
        emitProgress(
            fraction = 0.03f,
            processedCount = 0,
            totalCount = 1,
            processedBytes = 0L,
            totalBytes = totalArchiveFileBytes,
            stageAr = "جاري فحص ملف النسخة الاحتياطية...",
            stageEn = "Inspecting backup archive..."
        )

        val envelope = inspectBackupEnvelope(file)
        if (envelope == BackupEnvelopeType.PLAIN_JSON) {
            if (file.length() > MAX_BACKUP_JSON_BYTES) {
                throw SecurityException("Backup JSON file exceeds maximum allowed size")
            }
            emitProgress(
                fraction = 0.50f,
                processedCount = 0,
                totalCount = 1,
                processedBytes = totalArchiveFileBytes / 2L,
                totalBytes = totalArchiveFileBytes,
                stageAr = "جاري قراءة سجل البيانات...",
                stageEn = "Reading backup records..."
            )
            val decoded = decodeFromJson(file.readText(Charsets.UTF_8))
            emitProgress(
                fraction = 1.0f,
                processedCount = 1,
                totalCount = 1,
                processedBytes = totalArchiveFileBytes,
                totalBytes = totalArchiveFileBytes,
                stageAr = "اكتملت قراءة النسخة الاحتياطية",
                stageEn = "Backup file loaded"
            )
            return decoded
        }
        if (envelope == BackupEnvelopeType.UNKNOWN) {
            throw IllegalStateException("Unrecognized or corrupted backup file")
        }

        val restoreBatchDir = File(
            targetFilesDir,
            "restored_backup_files/r_${System.currentTimeMillis()}_${System.nanoTime()}"
        ).apply { mkdirs() }
        val restoreDirCanonical = runCatching { restoreBatchDir.canonicalPath }.getOrDefault(restoreBatchDir.absolutePath)
        var tempDecryptedZip: File? = null

        try {
            ensureEnoughUsableSpace(restoreBatchDir, minOf(totalArchiveFileBytes, MIN_REQUIRED_FREE_SPACE_BUFFER))

            val zipSourceFile: File = when (envelope) {
                BackupEnvelopeType.ENCRYPTED_AQARENC1 -> {
                    val decZip = File(restoreBatchDir, "_decrypted_stage.zip")
                    tempDecryptedZip = decZip
                    decryptEnvelopeToZipFile(
                        encryptedFile = file,
                        destZipFile = decZip,
                        passphrase = passphrase.orEmpty(),
                        onBytesProgress = { readBytes, totalBytes ->
                            val ratio = (readBytes.toFloat() / totalBytes.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                            emitProgress(
                                fraction = 0.05f + ratio * 0.25f,
                                processedCount = 0,
                                totalCount = 1,
                                processedBytes = readBytes,
                                totalBytes = totalBytes,
                                stageAr = "جاري فك تشفير النسخة الاحتياطية...",
                                stageEn = "Decrypting backup archive..."
                            )
                        }
                    )
                    decZip
                }
                BackupEnvelopeType.SPLIT_MANIFEST -> {
                    emitProgress(
                        fraction = 0.08f,
                        processedCount = 0,
                        totalCount = 1,
                        processedBytes = 0L,
                        totalBytes = totalArchiveFileBytes,
                        stageAr = "جاري تجميع أجزاء النسخة الاحتياطية...",
                        stageEn = "Reassembling split backup parts..."
                    )
                    val merged = File(restoreBatchDir, "_reassembled_stage.bak")
                    tempDecryptedZip = merged
                    reassembleSplitBackupParts(file, merged)
                    if (isEncryptedBackupFile(merged)) {
                        val decZip = File(restoreBatchDir, "_decrypted_stage.zip")
                        tempDecryptedZip = decZip
                        decryptEnvelopeToZipFile(
                            encryptedFile = merged,
                            destZipFile = decZip,
                            passphrase = passphrase.orEmpty(),
                            onBytesProgress = { readBytes, totalBytes ->
                                val ratio = (readBytes.toFloat() / totalBytes.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                                emitProgress(
                                    fraction = 0.14f + ratio * 0.16f,
                                    processedCount = 0,
                                    totalCount = 1,
                                    processedBytes = readBytes,
                                    totalBytes = totalBytes,
                                    stageAr = "جاري فك تشفير الأجزاء المجمعة...",
                                    stageEn = "Decrypting reassembled archive..."
                                )
                            }
                        )
                        merged.delete()
                        decZip
                    } else {
                        merged
                    }
                }
                else -> file
            }

            val zipSourceBytes = zipSourceFile.length().coerceAtLeast(1L)
            val extractionStartFrac = if (envelope == BackupEnvelopeType.ZIP_ARCHIVE) 0.06f else 0.30f
            val extractionEndFrac = 0.78f
            val countingZipIn = CountingInputStream(BufferedInputStream(FileInputStream(zipSourceFile), IO_BUFFER_SIZE))

            var jsonText: String? = null
            var manifestText: String? = null
            val restoredByZipEntry = linkedMapOf<String, File>()
            val shaByZipEntry = linkedMapOf<String, String>()
            val seenEntryNames = hashSetOf<String>()
            val buffer = ByteArray(IO_BUFFER_SIZE)
            var extractedEntriesCount = 0
            var totalZipEntriesSeen = 0
            var totalDecompressedBytes = 0L
            val maxSingleEntry = maxSingleEntryBytesOverrideForTest ?: MAX_ZIP_SINGLE_ENTRY_BYTES
            val maxTotalDecompressed = maxTotalDecompressedBytesOverrideForTest ?: MAX_ZIP_TOTAL_DECOMPRESSED_BYTES

            ZipInputStream(countingZipIn).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    totalZipEntriesSeen++
                    if (totalZipEntriesSeen > MAX_ZIP_ENTRIES) {
                        throw SecurityException("ZIP archive exceeds maximum entry limit ($MAX_ZIP_ENTRIES)")
                    }
                    if (entry.isDirectory) {
                        validateZipEntryName(entry.name, allowDirectory = true)
                        zip.closeEntry()
                        continue
                    }
                    val entryName = validateZipEntryName(entry.name, allowDirectory = false)
                    if (!seenEntryNames.add(entryName)) {
                        throw SecurityException("Duplicate ZIP entry rejected: $entryName")
                    }
                    if (entry.size > maxSingleEntry) {
                        throw SecurityException("ZIP entry exceeds maximum allowed size: $entryName")
                    }
                    if (entry.size > 0L) {
                        ensureEnoughUsableSpace(restoreBatchDir, entry.size + MIN_REQUIRED_FREE_SPACE_BUFFER)
                    }

                    when (entryName) {
                        BACKUP_JSON_ENTRY -> {
                            val txt = readUtf8EntryWithLimit(zip, MAX_BACKUP_JSON_BYTES, BACKUP_JSON_ENTRY)
                            totalDecompressedBytes += txt.toByteArray(Charsets.UTF_8).size
                            if (totalDecompressedBytes > maxTotalDecompressed) {
                                throw SecurityException("ZIP total decompressed size limit exceeded")
                            }
                            jsonText = txt
                        }
                        BACKUP_MANIFEST_ENTRY -> {
                            val txt = readUtf8EntryWithLimit(zip, MAX_MANIFEST_JSON_BYTES, BACKUP_MANIFEST_ENTRY)
                            totalDecompressedBytes += txt.toByteArray(Charsets.UTF_8).size
                            if (totalDecompressedBytes > maxTotalDecompressed) {
                                throw SecurityException("ZIP total decompressed size limit exceeded")
                            }
                            manifestText = txt
                        }
                        else -> {
                            val relPath = entryName.removePrefix(ARCHIVE_FILES_DIR)
                            val destFile = File(restoreBatchDir, relPath)
                            val destCanonical = runCatching { destFile.canonicalPath }.getOrDefault("")
                            if (!destCanonical.startsWith("$restoreDirCanonical${File.separator}")) {
                                throw SecurityException("Unsafe zip path traversal attempt: $entryName")
                            }
                            destFile.parentFile?.mkdirs()
                            val digest = MessageDigest.getInstance("SHA-256")
                            var bytesSinceReport = 0L
                            var entryDecompressedBytes = 0L
                            BufferedOutputStream(destFile.outputStream(), IO_BUFFER_SIZE).use { out ->
                                while (true) {
                                    val read = zip.read(buffer)
                                    if (read <= 0) break
                                    entryDecompressedBytes += read
                                    totalDecompressedBytes += read
                                    if (entryDecompressedBytes > maxSingleEntry) {
                                        throw SecurityException("ZIP entry exceeds maximum allowed uncompressed size: $entryName")
                                    }
                                    if (totalDecompressedBytes > maxTotalDecompressed) {
                                        throw SecurityException("ZIP archive exceeds maximum total uncompressed size")
                                    }
                                    val maxRatio = maxZipCompressionRatioOverrideForTest ?: MAX_ZIP_COMPRESSION_RATIO
                                    val ratioCheckThreshold = if (maxZipCompressionRatioOverrideForTest != null) {
                                        256L * 1024L
                                    } else {
                                        8L * 1024L * 1024L
                                    }
                                    if (entryDecompressedBytes > ratioCheckThreshold ||
                                        totalDecompressedBytes > ratioCheckThreshold * 2L
                                    ) {
                                        val compressedConsumed = maxOf(countingZipIn.bytesRead, 4096L)
                                        if (totalDecompressedBytes > compressedConsumed * maxRatio) {
                                            throw SecurityException("Suspicious compression ratio detected (possible ZIP bomb)")
                                        }
                                    }
                                    digest.update(buffer, 0, read)
                                    out.write(buffer, 0, read)
                                    bytesSinceReport += read
                                    if (bytesSinceReport >= 64L * 1024L) {
                                        bytesSinceReport = 0L
                                        val zipRatio = (countingZipIn.bytesRead.toFloat() / zipSourceBytes.toFloat()).coerceIn(0f, 1f)
                                        emitProgress(
                                            fraction = extractionStartFrac + zipRatio * (extractionEndFrac - extractionStartFrac),
                                            processedCount = extractedEntriesCount,
                                            totalCount = maxOf(extractedEntriesCount, 1),
                                            processedBytes = countingZipIn.bytesRead.coerceAtMost(zipSourceBytes),
                                            totalBytes = zipSourceBytes,
                                            stageAr = "جاري فك الضغط واستخراج المرفقات...",
                                            stageEn = "Extracting records & attachments..."
                                        )
                                    }
                                }
                            }
                            restoredByZipEntry[entryName] = destFile
                            shaByZipEntry[entryName] = digest.digest().joinToString("") { "%02x".format(it) }
                            extractedEntriesCount++
                            val zipRatio = (countingZipIn.bytesRead.toFloat() / zipSourceBytes.toFloat()).coerceIn(0f, 1f)
                            emitProgress(
                                fraction = extractionStartFrac + zipRatio * (extractionEndFrac - extractionStartFrac),
                                processedCount = extractedEntriesCount,
                                totalCount = extractedEntriesCount,
                                processedBytes = countingZipIn.bytesRead.coerceAtMost(zipSourceBytes),
                                totalBytes = zipSourceBytes,
                                stageAr = "جاري فك الضغط واستخراج المرفقات...",
                                stageEn = "Extracting records & attachments..."
                            )
                        }
                    }
                    zip.closeEntry()
                }
            }
            tempDecryptedZip?.delete()

            val rawJson = jsonText ?: throw IllegalStateException("Backup archive missing $BACKUP_JSON_ENTRY")

            val totalEntriesForReport = restoredByZipEntry.size.coerceAtLeast(1)
            val tokenToLocalPath = linkedMapOf<String, String>()
            if (!manifestText.isNullOrBlank()) {
                val manifestObj = JSONObject(manifestText!!)
                val filesArr = manifestObj.optJSONArray("files") ?: JSONArray()
                val manifestCount = filesArr.length()
                if (manifestObj.has("fileCount") && manifestObj.getInt("fileCount") != manifestCount) {
                    throw IllegalStateException("Manifest file count mismatch")
                }
                val manifestZipEntries = hashSetOf<String>()
                val manifestTokens = hashSetOf<String>()
                for (i in 0 until manifestCount) {
                    val item = filesArr.getJSONObject(i)
                    val token = item.optString("token", "")
                    val rawZipEntry = item.optString("zipEntry", "")
                    val zipEntry = validateZipEntryName(rawZipEntry, allowDirectory = false)
                    if (!manifestZipEntries.add(zipEntry)) {
                        throw SecurityException("Duplicate zipEntry in manifest.json: $zipEntry")
                    }
                    if (token.isNotBlank() && !manifestTokens.add(token)) {
                        throw SecurityException("Duplicate token in manifest.json: $token")
                    }
                    val expectedSha = item.optString("sha256", "")
                    if (expectedSha.isBlank()) {
                        throw IllegalStateException("Manifest entry missing SHA-256 checksum: $zipEntry")
                    }
                    val restoredFile = restoredByZipEntry[zipEntry]
                        ?: throw IllegalStateException("Backup archive missing file entry: $zipEntry")
                    val actualSha = shaByZipEntry[zipEntry].orEmpty()
                    if (!expectedSha.equals(actualSha, ignoreCase = true)) {
                        throw IllegalStateException("Checksum mismatch for restored file: $zipEntry")
                    }
                    if (item.has("sizeBytes")) {
                        val expectedSize = item.optLong("sizeBytes", -1L)
                        if (expectedSize >= 0L && restoredFile.length() != expectedSize) {
                            throw IllegalStateException("File size mismatch for restored file: $zipEntry")
                        }
                    }
                    if (token.isNotBlank()) {
                        tokenToLocalPath[token] = restoredFile.absolutePath
                    }
                    val verifyRatio = ((i + 1).toFloat() / manifestCount.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
                    emitProgress(
                        fraction = 0.78f + verifyRatio * 0.10f,
                        processedCount = i + 1,
                        totalCount = manifestCount,
                        processedBytes = zipSourceBytes,
                        totalBytes = zipSourceBytes,
                        stageAr = "جاري التحقق من سلامة الملفات وبصمات SHA-256...",
                        stageEn = "Verifying restored files & SHA-256 checksums..."
                    )
                }
                if (manifestZipEntries.size != restoredByZipEntry.size ||
                    restoredByZipEntry.keys.any { it !in manifestZipEntries }
                ) {
                    throw SecurityException("Archive contains unmanifested files outside manifest.json")
                }
            } else {
                restoredByZipEntry.forEach { (zipEntry, restoredFile) ->
                    val token = "$ARCHIVE_PATH_PREFIX${zipEntry.removePrefix(ARCHIVE_FILES_DIR)}"
                    tokenToLocalPath[token] = restoredFile.absolutePath
                }
                emitProgress(
                    fraction = 0.86f,
                    processedCount = restoredByZipEntry.size,
                    totalCount = totalEntriesForReport,
                    processedBytes = zipSourceBytes,
                    totalBytes = zipSourceBytes,
                    stageAr = "جاري تحليل بيانات النسخة الاحتياطية...",
                    stageEn = "Parsing backup records..."
                )
            }

            val decoded = decodeFromJson(rawJson)
            if (decoded.settings.compressBeforeEncryptLocal && restoredByZipEntry.isNotEmpty()) {
                val totalToSecure = restoredByZipEntry.size
                var securedIdx = 0
                restoredByZipEntry.forEach { (zipEntry, restoredFile) ->
                    if (!restoredFile.exists() || !restoredFile.isFile || !restoredFile.canRead()) {
                        throw IllegalStateException("Restored file is missing or unreadable: $zipEntry")
                    }
                    if (com.example.storage.LocalFileCryptoEngine.isEncryptedFile(restoredFile)) {
                        if (!com.example.storage.LocalFileCryptoEngine.verifyEncryptedFile(restoredFile)) {
                            throw IllegalStateException("Restored encrypted file failed verification: $zipEntry")
                        }
                    } else {
                        val encrypted = com.example.storage.LocalFileCryptoEngine.encryptFileAtomically(
                            sourceFile = restoredFile,
                            targetFile = restoredFile,
                            compressBeforeEncrypt = true
                        )
                        if (!encrypted || !com.example.storage.LocalFileCryptoEngine.isEncryptedFile(restoredFile)) {
                            throw IllegalStateException("Failed to encrypt restored file locally: $zipEntry")
                        }
                    }
                    securedIdx++
                    val secRatio = (securedIdx.toFloat() / totalToSecure.toFloat()).coerceIn(0f, 1f)
                    emitProgress(
                        fraction = 0.88f + secRatio * 0.11f,
                        processedCount = securedIdx,
                        totalCount = totalToSecure,
                        processedBytes = zipSourceBytes,
                        totalBytes = zipSourceBytes,
                        stageAr = "جاري تأمين المرفقات المستعادة محلياً...",
                        stageEn = "Securing restored attachments locally..."
                    )
                }
            }

            val finalReportTotal = if (restoredByZipEntry.isNotEmpty()) {
                restoredByZipEntry.size
            } else {
                (decoded.properties.size + decoded.tenants.size + decoded.payments.size).coerceAtLeast(1)
            }
            emitProgress(
                fraction = 1.0f,
                processedCount = finalReportTotal,
                totalCount = finalReportTotal,
                processedBytes = zipSourceBytes,
                totalBytes = zipSourceBytes,
                stageAr = "اكتمل استخراج والتحقق من ملف النسخة",
                stageEn = "Archive extracted and verified"
            )
            return rewriteSnapshotPaths(decoded) { raw, _ ->
                tokenToLocalPath[raw.trim()] ?: raw
            }
        } catch (t: Throwable) {
            tempDecryptedZip?.delete()
            restoreBatchDir.deleteRecursively()
            throw t
        }
    }

    private fun extractBackupJsonFromZip(file: File): String? {
        var foundJson: String? = null
        var entriesSeen = 0
        val seenEntries = hashSetOf<String>()
        ZipInputStream(BufferedInputStream(FileInputStream(file), IO_BUFFER_SIZE)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                entriesSeen++
                if (entriesSeen > MAX_ZIP_ENTRIES) {
                    throw SecurityException("ZIP entry limit exceeded during inspection")
                }
                if (entry.isDirectory) {
                    validateZipEntryName(entry.name, allowDirectory = true)
                    zip.closeEntry()
                    continue
                }
                val name = validateZipEntryName(entry.name, allowDirectory = false)
                if (!seenEntries.add(name)) {
                    throw SecurityException("Duplicate ZIP entry rejected: $name")
                }
                if (name == BACKUP_JSON_ENTRY) {
                    foundJson = readUtf8EntryWithLimit(zip, MAX_BACKUP_JSON_BYTES, BACKUP_JSON_ENTRY)
                }
                zip.closeEntry()
            }
        }
        return foundJson
    }

    private fun readUtf8EntryWithLimit(
        input: InputStream,
        maxBytes: Long,
        entryLabel: String
    ): String {
        val baos = ByteArrayOutputStream()
        val buf = ByteArray(8 * 1024)
        var total = 0L
        while (true) {
            val read = input.read(buf)
            if (read <= 0) break
            total += read
            if (total > maxBytes) {
                throw SecurityException("ZIP entry '$entryLabel' exceeds maximum allowed size ($maxBytes bytes)")
            }
            baos.write(buf, 0, read)
        }
        return baos.toString(Charsets.UTF_8.name())
    }

    private fun rewriteSnapshotPaths(
        snapshot: BackupSnapshot,
        transform: (rawPath: String, category: String) -> String
    ): BackupSnapshot {
        fun rewritePipeJoined(joined: String, category: String): String {
            return DelimitedPathCodec.rewritePaths(joined, pipeSingleSeparator = true) { path ->
                transform(path, category)
            }
        }

        fun rewriteDoubleSemiPaths(joined: String, category: String): String {
            return DelimitedPathCodec.rewritePaths(joined, pipeSingleSeparator = false) { path ->
                transform(path, category)
            }
        }

        fun rewriteDoubleSemiPathMime(joined: String, category: String): String {
            return DelimitedPathCodec.rewritePathMimePairs(joined) { path ->
                transform(path, category)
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

    fun verifyRestoredSnapshotAttachments(
        snapshot: BackupSnapshot,
        expectedBatchDir: File? = null
    ) {
        val collectedPaths = linkedSetOf<String>()
        rewriteSnapshotPaths(snapshot) { rawPath, _ ->
            val trimmed = rawPath.trim()
            if (trimmed.isNotBlank()) {
                collectedPaths.add(trimmed)
            }
            rawPath
        }

        val expectedAbs = expectedBatchDir?.absolutePath?.trimEnd(File.separatorChar)
        val expectedCanonical = expectedBatchDir
            ?.let { runCatching { it.canonicalPath }.getOrDefault(it.absolutePath) }
            ?.trimEnd(File.separatorChar)

        for (path in collectedPaths) {
            if (path.startsWith(ARCHIVE_PATH_PREFIX)) {
                throw IllegalStateException("Unresolved backup archive attachment token: $path")
            }
            val insideBatch = expectedBatchDir != null && (
                path.startsWith("$expectedAbs${File.separator}") ||
                    (expectedCanonical != null && path.startsWith("$expectedCanonical${File.separator}"))
                )
            if (insideBatch) {
                val f = File(path)
                if (!f.exists() || !f.isFile || !f.canRead() || f.length() <= 0L) {
                    throw IllegalStateException("Restored backup attachment is missing or unreadable: ${f.name}")
                }
                if (com.example.storage.LocalFileCryptoEngine.isEncryptedFile(f)) {
                    com.example.storage.LocalFileCryptoEngine.readDecryptedOrPlaintextBytes(f)
                        ?: throw IllegalStateException("Restored encrypted backup attachment failed verification: ${f.name}")
                }
            }
        }

        if (expectedBatchDir != null && expectedBatchDir.exists()) {
            expectedBatchDir.walkTopDown()
                .filter { it.isFile }
                .forEach { extracted ->
                    if (!extracted.canRead() || extracted.length() <= 0L) {
                        throw IllegalStateException("Extracted backup attachment is empty or unreadable: ${extracted.name}")
                    }
                    if (com.example.storage.LocalFileCryptoEngine.isEncryptedFile(extracted)) {
                        com.example.storage.LocalFileCryptoEngine.readDecryptedOrPlaintextBytes(extracted)
                            ?: throw IllegalStateException("Extracted encrypted backup attachment failed verification: ${extracted.name}")
                    }
                }
        }
    }

    fun rebaseSnapshotBatchDirectory(
        snapshot: BackupSnapshot,
        fromBatchDir: File,
        toBatchDir: File
    ): BackupSnapshot {
        val fromAbs = fromBatchDir.absolutePath.trimEnd(File.separatorChar)
        val fromCanonical = runCatching { fromBatchDir.canonicalPath }
            .getOrDefault(fromAbs)
            .trimEnd(File.separatorChar)
        val toAbs = toBatchDir.absolutePath.trimEnd(File.separatorChar)
        return rewriteSnapshotPaths(snapshot) { rawPath, _ ->
            val trimmed = rawPath.trim()
            when {
                trimmed.startsWith("$fromAbs${File.separator}") ->
                    "$toAbs${trimmed.removePrefix(fromAbs)}"
                trimmed.startsWith("$fromCanonical${File.separator}") ->
                    "$toAbs${trimmed.removePrefix(fromCanonical)}"
                else -> rawPath
            }
        }
    }
}
