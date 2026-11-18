package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class PropertyType(val arabicLabel: String) {
    APARTMENT_BUILDING("عمارة سكنية"),
    VILLA_COMPLEX("مجمع فلل"),
    COMMERCIAL("مبنى تجاري"),
    MIXED("سكني تجاري")
}

enum class UnitStatus(val arabicLabel: String) {
    VACANT("فارغة"),
    OCCUPIED("مؤجرة")
}

enum class RentBasis(val arabicLabel: String) {
    MONTHLY("شهري"),
    ANNUAL("سنوي")
}

enum class PaymentCycle(val arabicLabel: String, val monthsInterval: Int) {
    MONTHLY("شهري", 1),
    QUARTERLY("ربع سنوي (كل 3 أشهر)", 3),
    SEMI_ANNUALLY("نصف سنوي (كل 6 أشهر)", 6),
    ANNUALLY("سنوي", 12),
    CUSTOM("جدول مخصص", 0)
}

enum class PaymentCategory(val arabicLabel: String) {
    RENT("إيجار"),
    ADVANCE("دفعة مقدمة"),
    BROKERAGE_FEE("عمولة سعي / وساطة"),
    CANCELLATION_FEE("رسوم إلغاء مبكر / شرط جزائي"),
    OTHER_FEE("رسوم أخرى")
}

enum class PaymentStatus(val arabicLabel: String) {
    PAID("مدفوع"),
    PENDING("معلق"),
    OVERDUE("متأخر")
}

enum class PaymentMethod(val arabicLabel: String) {
    BANK_TRANSFER("تحويل بنكي"),
    MADA("شبكة / مدى"),
    CASH("نقداً"),
    CHEQUE("شيك")
}

@Entity(tableName = "properties")
data class PropertyEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val location: String,
    val propertyType: String = PropertyType.APARTMENT_BUILDING.name,
    val expectedUnitsCount: Int = 1,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
) {
    val typeEnum: PropertyType
        get() = PropertyType.entries.find { it.name == propertyType } ?: PropertyType.APARTMENT_BUILDING
}

@Entity(
    tableName = "units",
    foreignKeys = [
        ForeignKey(
            entity = PropertyEntity::class,
            parentColumns = ["id"],
            childColumns = ["propertyId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("propertyId")]
)
data class UnitEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val propertyId: Long,
    val unitNumber: String,
    val floor: String = "الأرضي",
    val status: String = UnitStatus.VACANT.name,
    val rentAmount: Double,
    val rentBasis: String = RentBasis.ANNUAL.name,
    val notes: String = ""
) {
    val statusEnum: UnitStatus
        get() = UnitStatus.entries.find { it.name == status } ?: UnitStatus.VACANT
    val rentBasisEnum: RentBasis
        get() = RentBasis.entries.find { it.name == rentBasis } ?: RentBasis.ANNUAL
}

@Entity(
    tableName = "tenants",
    foreignKeys = [
        ForeignKey(
            entity = UnitEntity::class,
            parentColumns = ["id"],
            childColumns = ["unitId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index("unitId")]
)
data class TenantEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fullName: String,
    val primaryPhone: String,
    val secondaryPhone: String = "",
    val nationalIdNumber: String = "",
    val unitId: Long? = null,
    val propertyId: Long? = null,
    val leaseStartMillis: Long,
    val leaseEndMillis: Long,
    val rentAmount: Double,
    val paymentCycle: String = PaymentCycle.MONTHLY.name,
    val brokerageFee: Double = 0.0,
    val earlyCancellationFee: Double = 0.0,
    val securityDeposit: Double = 0.0,
    val birthDateMillis: Long? = null,
    val idDocumentPath: String = "",
    val contractDocumentPath: String = "",
    val contractDocumentMime: String = "",
    val isActive: Boolean = true,
    val notes: String = "",
    val evictionReason: String = "",
    val evictedAtMillis: Long? = null,
    val extraDocumentsJoined: String = "",
    val ejarContractNumber: String = "",
    val hasAc: Boolean = false,
    val includesElectricity: Boolean = false,
    val electricityMeterNumber: String = "",
    val includesWater: Boolean = false,
    val waterMeterNumber: String = "",
    val createdAt: Long = System.currentTimeMillis()
) {
    val cycleEnum: PaymentCycle
        get() = PaymentCycle.entries.find { it.name == paymentCycle } ?: PaymentCycle.MONTHLY

    val extraDocuments: List<Pair<String, String>>
        get() = extraDocumentsJoined
            .split(";;")
            .filter { it.isNotBlank() }
            .mapNotNull { entry ->
                val idx = entry.indexOf('|')
                if (idx > 0) entry.substring(0, idx) to entry.substring(idx + 1)
                else if (entry.isNotBlank()) entry to "*/*"
                else null
            }
}

@Entity(
    tableName = "custom_schedules",
    foreignKeys = [
        ForeignKey(
            entity = TenantEntity::class,
            parentColumns = ["id"],
            childColumns = ["tenantId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("tenantId")]
)
data class CustomScheduleItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val tenantId: Long,
    val dueDateMillis: Long,
    val amount: Double,
    val label: String = "دفعة مجدولة"
)

@Entity(
    tableName = "payments",
    indices = [Index("tenantId"), Index("unitId"), Index("propertyId")]
)
data class PaymentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val receiptNumber: String,
    val tenantId: Long? = null,
    val tenantNameSnapshot: String,
    val propertyId: Long? = null,
    val propertyNameSnapshot: String = "",
    val unitId: Long? = null,
    val unitNumberSnapshot: String = "",
    val category: String = PaymentCategory.RENT.name,
    val amount: Double,
    val dueDateMillis: Long,
    val paidDateMillis: Long? = null,
    val status: String = PaymentStatus.PAID.name,
    val paymentMethod: String = PaymentMethod.BANK_TRANSFER.name,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
) {
    val categoryEnum: PaymentCategory
        get() = PaymentCategory.entries.find { it.name == category } ?: PaymentCategory.RENT
    val statusEnum: PaymentStatus
        get() = PaymentStatus.entries.find { it.name == status } ?: PaymentStatus.PAID
    val methodEnum: PaymentMethod
        get() = PaymentMethod.entries.find { it.name == paymentMethod } ?: PaymentMethod.BANK_TRANSFER
}

enum class ExpenseCategory(val arabicLabel: String) {
    MAINTENANCE("صيانة وإصلاح"),
    UTILITIES("مرافق وكهرباء ومياه"),
    CLEANING("نظافة وحراسة"),
    TAX_FEES("ضرائب ورسوم حكومية"),
    OTHER("مصاريف أخرى")
}

enum class ExpenseStatus(val arabicLabel: String) {
    PAID("مدفوع"),
    PENDING("قيد التنفيذ / مستحق")
}

@Entity(
    tableName = "expenses",
    indices = [Index("propertyId"), Index("unitId")]
)
data class ExpenseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val category: String = ExpenseCategory.MAINTENANCE.name,
    val propertyId: Long? = null,
    val propertyNameSnapshot: String = "",
    val unitId: Long? = null,
    val unitNumberSnapshot: String = "",
    val amount: Double,
    val dateMillis: Long,
    val vendorName: String = "",
    val status: String = ExpenseStatus.PAID.name,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
) {
    val categoryEnum: ExpenseCategory
        get() = ExpenseCategory.entries.find { it.name == category } ?: ExpenseCategory.MAINTENANCE
    val statusEnum: ExpenseStatus
        get() = ExpenseStatus.entries.find { it.name == status } ?: ExpenseStatus.PAID
}

@Entity(tableName = "marketing_offers")
data class MarketingOfferEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val propertyId: Long? = null,
    val propertyNameSnapshot: String = "",
    val unitId: Long? = null,
    val unitNumberSnapshot: String = "",
    val rentAmount: Double = 0.0,
    val offerMessage: String,
    val photoPathsJoined: String = "",
    val videoPath: String = "",
    val createdAt: Long = System.currentTimeMillis()
) {
    val photoPaths: List<String>
        get() = photoPathsJoined.split("|").filter { it.isNotBlank() }
}

enum class TaskCategory(val arabicLabel: String) {
    COLLECTION("متابعة تحصيل"),
    MAINTENANCE("موعد صيانة"),
    VIEWING("معاينة وحدة"),
    RENEWAL("تجديد عقد"),
    GENERAL("مهمة عامة")
}

@Entity(tableName = "task_events")
data class TaskEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val category: String = TaskCategory.GENERAL.name,
    val dueDateMillis: Long,
    val isCompleted: Boolean = false,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
) {
    val categoryEnum: TaskCategory
        get() = TaskCategory.entries.find { it.name == category } ?: TaskCategory.GENERAL
}

enum class TemplateCategory(val arabicLabel: String) {
    RENT_REMINDER("تذكير إيجار"),
    OVERDUE_NOTICE("إشعار تأخير"),
    RENEWAL("تجديد عقد"),
    WELCOME("ترحيب بمستأجر"),
    MAINTENANCE("موعد صيانة"),
    CUSTOM("قالب مخصص")
}

@Entity(tableName = "communication_templates")
data class CommunicationTemplateEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val category: String = TemplateCategory.CUSTOM.name,
    val body: String,
    val createdAt: Long = System.currentTimeMillis()
) {
    val categoryEnum: TemplateCategory
        get() = TemplateCategory.entries.find { it.name == category } ?: TemplateCategory.CUSTOM
}

enum class UserRole(val arabicLabel: String) {
    OWNER("مالك العقارات"),
    MANAGER("مدير أملاك"),
    ACCOUNTANT("محاسب مالي"),
    STAFF("موظف / مسوّق")
}

@Entity(tableName = "user_accounts")
data class UserAccountEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fullName: String,
    val phone: String,
    val email: String = "",
    val role: String = UserRole.OWNER.name,
    val pinCode: String = "",
    val isCurrent: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
) {
    val roleEnum: UserRole
        get() = UserRole.entries.find { it.name == role } ?: UserRole.OWNER
}
