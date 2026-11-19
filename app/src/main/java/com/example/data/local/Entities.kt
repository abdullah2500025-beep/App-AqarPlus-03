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
    VACANT("شاغرة"),
    OCCUPIED("مؤجرة"),
    MAINTENANCE("صيانة"),
    NOT_ELIGIBLE("غير مؤهلة للتأجير");

    val isAvailableForRent: Boolean
        get() = this == VACANT

    val isLeasable: Boolean
        get() = this != NOT_ELIGIBLE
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
    SCHEDULED("مجدولة"),
    DUE("مستحقة"),
    OVERDUE("متأخرة"),
    PARTIALLY_PAID("مدفوعة جزئياً"),
    PAID("مدفوعة"),
    CANCELLED("ملغاة");

    val isSettled: Boolean
        get() = this == PAID || this == CANCELLED

    val isActiveDebt: Boolean
        get() = this == SCHEDULED || this == DUE || this == OVERDUE || this == PARTIALLY_PAID

    companion object {
        @Deprecated("Use SCHEDULED instead", ReplaceWith("SCHEDULED"))
        val PENDING: PaymentStatus
            get() = SCHEDULED

        fun fromKey(key: String?): PaymentStatus = when (key?.trim()?.uppercase()) {
            "PENDING", "SCHEDULED" -> SCHEDULED
            "DUE" -> DUE
            "OVERDUE" -> OVERDUE
            "PARTIALLY_PAID" -> PARTIALLY_PAID
            "PAID" -> PAID
            "CANCELLED" -> CANCELLED
            else -> SCHEDULED
        }
    }
}

enum class PaymentMethod(val arabicLabel: String) {
    BANK_TRANSFER("تحويل بنكي"),
    MADA("شبكة / مدى"),
    CASH("نقداً"),
    CHEQUE("شيك");

    companion object {
        fun fromKey(key: String?): PaymentMethod =
            entries.find { it.name == key } ?: BANK_TRANSFER
    }
}

enum class PropertyCardColor(val arabicLabel: String, val hexColor: Long) {
    DEFAULT("افتراضي", 0xFF000000L),
    SAGE("أخضر مريمي", 0xFF4D8B73L),
    SKY("أزرق سماوي", 0xFF4A7FA7L),
    SAND("رملي دافئ", 0xFFB08D57L),
    LAVENDER("لافندر هادئ", 0xFF7B6B9EL),
    ROSE("وردي ترابي", 0xFFA86A78L),
    SLATE("رمادي مزرق", 0xFF5D7285L),
    TEAL("فيروزي ناعم", 0xFF3E8989L);

    companion object {
        fun fromKey(key: String?): PropertyCardColor =
            entries.find { it.name == key } ?: DEFAULT
    }
}

@Entity(tableName = "properties")
data class PropertyEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val location: String,
    val propertyType: String = PropertyType.APARTMENT_BUILDING.name,
    val floorsCount: Int = 1,
    val expectedUnitsCount: Int = 1,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val imagePath: String = "",
    val cardColorKey: String = PropertyCardColor.DEFAULT.name,
    val isDeleted: Boolean = false,
    val deletedAtMillis: Long? = null
) {
    val typeEnum: PropertyType
        get() = PropertyType.entries.find { it.name == propertyType } ?: PropertyType.APARTMENT_BUILDING
    val cardColorEnum: PropertyCardColor
        get() = PropertyCardColor.fromKey(cardColorKey)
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
    val notes: String = "",
    val isDeleted: Boolean = false,
    val deletedAtMillis: Long? = null
) {
    val statusEnum: UnitStatus
        get() = UnitStatus.entries.find { it.name == status } ?: UnitStatus.VACANT
    val rentBasisEnum: RentBasis
        get() = RentBasis.entries.find { it.name == rentBasis } ?: RentBasis.ANNUAL
}

object UnitNumberingHelper {
    private val multiSpaceRegex = Regex("\\s+")

    fun normalizeUnitKey(unitNumber: String): String {
        val sb = StringBuilder(unitNumber.length)
        for (ch in unitNumber.trim()) {
            val mapped = when (ch) {
                in '\u0660'..'\u0669' -> ('0'.code + (ch.code - '\u0660'.code)).toChar()
                in '\u06F0'..'\u06F9' -> ('0'.code + (ch.code - '\u06F0'.code)).toChar()
                else -> ch
            }
            sb.append(mapped)
        }
        return sb.toString().replace(multiSpaceRegex, " ").lowercase()
    }

    fun floorArabicName(floorNumber: Int): String = when (floorNumber) {
        1 -> "الأول"
        2 -> "الثاني"
        3 -> "الثالث"
        4 -> "الرابع"
        5 -> "الخامس"
        6 -> "السادس"
        7 -> "السابع"
        8 -> "الثامن"
        9 -> "التاسع"
        10 -> "العاشر"
        else -> "الدور $floorNumber"
    }

    fun generateOrganizedUnits(
        propertyId: Long,
        propertyType: PropertyType,
        floorsCount: Int,
        targetTotalUnits: Int,
        existingUnitNumbers: Collection<String> = emptyList(),
        defaultRentAmount: Double = 0.0,
        defaultRentBasis: RentBasis = RentBasis.ANNUAL
    ): List<UnitEntity> {
        val safeFloors = floorsCount.coerceIn(1, 200)
        val safeTarget = targetTotalUnits.coerceIn(1, 2000)
        val existingCount = existingUnitNumbers.size
        val unitsNeeded = (safeTarget - existingCount).coerceAtLeast(0)
        if (unitsNeeded == 0) return emptyList()

        val usedKeys = existingUnitNumbers
            .map(::normalizeUnitKey)
            .filter { it.isNotBlank() }
            .toMutableSet()

        val countsPerFloor = IntArray(safeFloors)
        if (safeTarget <= safeFloors) {
            for (i in 0 until safeTarget) {
                countsPerFloor[i] = 1
            }
        } else {
            val base = safeTarget / safeFloors
            val remainder = safeTarget % safeFloors
            for (i in 0 until safeFloors) {
                countsPerFloor[i] = base + if (i < remainder) 1 else 0
            }
        }

        val maxPerFloor = countsPerFloor.maxOrNull() ?: 1
        val floorStride = if (maxPerFloor >= 100) 1000 else 100
        val useVillaPrefix = propertyType == PropertyType.VILLA_COMPLEX && safeFloors == 1
        val safeRent = defaultRentAmount.coerceAtLeast(0.0)

        val generated = mutableListOf<UnitEntity>()

        // Pass 1: Fill missing organized slots per floor (e.g. 101..10N, 201..20N)
        for (floorIdx in 1..safeFloors) {
            if (generated.size >= unitsNeeded) break
            val targetOnFloor = countsPerFloor[floorIdx - 1]
            if (targetOnFloor <= 0) continue

            val floorName = if (useVillaPrefix) "أرضي" else floorArabicName(floorIdx)
            for (slot in 1..targetOnFloor) {
                if (generated.size >= unitsNeeded) break
                val number = if (useVillaPrefix) {
                    "فيلا $slot"
                } else {
                    (floorIdx * floorStride + slot).toString()
                }
                val key = normalizeUnitKey(number)
                if (usedKeys.add(key)) {
                    generated.add(
                        UnitEntity(
                            propertyId = propertyId,
                            unitNumber = number,
                            floor = floorName,
                            status = UnitStatus.VACANT.name,
                            rentAmount = safeRent,
                            rentBasis = defaultRentBasis.name
                        )
                    )
                }
            }
        }

        // Pass 2: If any slots were blocked by custom unit names, append next free numbers safely
        if (generated.size < unitsNeeded) {
            var floorCursor = 0
            val nextSlots = IntArray(safeFloors) { i -> countsPerFloor[i] + 1 }
            while (generated.size < unitsNeeded) {
                val floorIdx = (floorCursor % safeFloors) + 1
                floorCursor++
                val floorName = if (useVillaPrefix) "أرضي" else floorArabicName(floorIdx)
                val slot = nextSlots[floorIdx - 1]++
                val number = if (useVillaPrefix) {
                    "فيلا $slot"
                } else {
                    (floorIdx * floorStride + slot).toString()
                }
                val key = normalizeUnitKey(number)
                if (usedKeys.add(key)) {
                    generated.add(
                        UnitEntity(
                            propertyId = propertyId,
                            unitNumber = number,
                            floor = floorName,
                            status = UnitStatus.VACANT.name,
                            rentAmount = safeRent,
                            rentBasis = defaultRentBasis.name
                        )
                    )
                }
            }
        }
        return generated
    }
}

enum class TenantAvatarIcon(val arabicLabel: String) {
    PERSON("فرد / شخص"),
    FAMILY("عائلة"),
    COMPANY("شركة / مؤسسة"),
    EMPLOYEE("موظف"),
    WORKER("فني / عامل"),
    VIP("مستثمر / VIP"),
    STUDENT("طالب");

    companion object {
        fun fromKey(key: String?): TenantAvatarIcon =
            entries.find { it.name == key } ?: PERSON
    }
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
    val createdAt: Long = System.currentTimeMillis(),
    val totalContractRent: Double = 0.0,
    val firstDueDateMillis: Long? = null,
    val installmentsCount: Int = 0,
    val contractVersion: Int = 1,
    val iconKey: String = TenantAvatarIcon.PERSON.name,
    val isDeleted: Boolean = false,
    val deletedAtMillis: Long? = null
) {
    val cycleEnum: PaymentCycle
        get() = PaymentCycle.entries.find { it.name == paymentCycle } ?: PaymentCycle.MONTHLY

    val iconEnum: TenantAvatarIcon
        get() = TenantAvatarIcon.fromKey(iconKey)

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
    val label: String = "دفعة مجدولة",
    val installmentIndex: Int = 0
)

@Entity(
    tableName = "payments",
    indices = [
        Index("tenantId"),
        Index("unitId"),
        Index("propertyId"),
        Index(value = ["scheduleUid"], unique = true)
    ]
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
    val createdAt: Long = System.currentTimeMillis(),
    val scheduleUid: String? = null,
    val installmentNumber: Int = 0,
    val installmentsTotal: Int = 0,
    val paidAmount: Double = 0.0,
    val isManuallyEdited: Boolean = false,
    val contractVersion: Int = 1,
    val cancelledAtMillis: Long? = null,
    val isDeleted: Boolean = false,
    val deletedAtMillis: Long? = null
) {
    val categoryEnum: PaymentCategory
        get() = PaymentCategory.entries.find { it.name == category } ?: PaymentCategory.RENT
    val statusEnum: PaymentStatus
        get() = PaymentStatus.fromKey(status)
    val methodEnum: PaymentMethod
        get() = PaymentMethod.entries.find { it.name == paymentMethod } ?: PaymentMethod.BANK_TRANSFER

    val isCancelled: Boolean
        get() = statusEnum == PaymentStatus.CANCELLED

    val effectivePaidAmount: Double
        get() = when {
            isCancelled -> 0.0
            statusEnum == PaymentStatus.PAID && paidAmount <= 0.0 -> amount.coerceAtLeast(0.0)
            else -> paidAmount.coerceIn(0.0, amount.coerceAtLeast(0.0))
        }

    val effectiveRemainingAmount: Double
        get() = when {
            isCancelled || statusEnum == PaymentStatus.PAID -> 0.0
            else -> com.example.domain.payments.MoneyMath.subtract(amount, effectivePaidAmount)
        }

    val isPaidInFull: Boolean
        get() = !isCancelled && (
            statusEnum == PaymentStatus.PAID ||
                (com.example.domain.payments.MoneyMath.toHalalas(amount) > 0L &&
                    com.example.domain.payments.MoneyMath.toHalalas(effectivePaidAmount) >=
                    com.example.domain.payments.MoneyMath.toHalalas(amount))
            )

    val hasCollections: Boolean
        get() = !isCancelled && com.example.domain.payments.MoneyMath.toHalalas(effectivePaidAmount) > 0L
}

@Entity(
    tableName = "payment_collections",
    foreignKeys = [
        ForeignKey(
            entity = PaymentEntity::class,
            parentColumns = ["id"],
            childColumns = ["paymentId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("paymentId"),
        Index("tenantId"),
        Index("propertyId"),
        Index("unitId"),
        Index(value = ["receiptNumber"], unique = true)
    ]
)
data class PaymentCollectionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val paymentId: Long,
    val receiptNumber: String,
    val tenantId: Long? = null,
    val propertyId: Long? = null,
    val unitId: Long? = null,
    val amount: Double,
    val paymentMethod: String = PaymentMethod.BANK_TRANSFER.name,
    val collectedAtMillis: Long = System.currentTimeMillis(),
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val isDeleted: Boolean = false,
    val deletedAtMillis: Long? = null
) {
    val methodEnum: PaymentMethod
        get() = PaymentMethod.entries.find { it.name == paymentMethod } ?: PaymentMethod.BANK_TRANSFER
}

@Entity(
    tableName = "contract_audit_logs",
    foreignKeys = [
        ForeignKey(
            entity = TenantEntity::class,
            parentColumns = ["id"],
            childColumns = ["tenantId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("tenantId"), Index("createdAt")]
)
data class ContractAuditLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val tenantId: Long,
    val contractVersion: Int = 1,
    val actionType: String,
    val summary: String,
    val createdAt: Long = System.currentTimeMillis()
)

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
    val createdAt: Long = System.currentTimeMillis(),
    val isDeleted: Boolean = false,
    val deletedAtMillis: Long? = null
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
    val orderedMediaPathsJoined: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val isDeleted: Boolean = false,
    val deletedAtMillis: Long? = null
) {
    val photoPaths: List<String>
        get() = photoPathsJoined.split("|").filter { it.isNotBlank() }

    val videoPaths: List<String>
        get() = videoPath.split("|").filter { it.isNotBlank() }

    val orderedMediaPaths: List<String>
        get() {
            val explicit = orderedMediaPathsJoined.split("|").filter { it.isNotBlank() }
            if (explicit.isNotEmpty()) return explicit
            val combined = ArrayList<String>(photoPaths.size + videoPaths.size)
            photoPaths.forEach { if (it !in combined) combined.add(it) }
            videoPaths.forEach { if (it !in combined) combined.add(it) }
            return combined
        }
}

object OfferMediaHelper {
    private val VIDEO_EXTENSIONS = setOf("mp4", "mov", "mkv", "webm", "3gp", "m4v", "avi", "ts", "mpeg", "mpg")
    private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "gif", "heic", "heif", "bmp")

    fun isVideoPath(path: String): Boolean {
        val clean = path.substringBefore('?').substringBefore('#')
        val ext = clean.substringAfterLast('.', "").lowercase()
        if (ext in VIDEO_EXTENSIONS) return true
        val fileName = clean.substringAfterLast('/').lowercase()
        return fileName.startsWith("offer_vid_") && ext !in IMAGE_EXTENSIONS
    }

    fun inferMediaMimeType(path: String, fallbackMime: String? = null): String {
        val ext = path.substringBefore('?').substringAfterLast('.', "").lowercase()
        return when (ext) {
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "webp" -> "image/webp"
            "gif" -> "image/gif"
            "heic" -> "image/heic"
            "heif" -> "image/heif"
            "bmp" -> "image/bmp"
            "mp4" -> "video/mp4"
            "mov" -> "video/quicktime"
            "mkv" -> "video/x-matroska"
            "webm" -> "video/webm"
            "3gp" -> "video/3gpp"
            "m4v" -> "video/x-m4v"
            "avi" -> "video/x-msvideo"
            else -> when {
                !fallbackMime.isNullOrBlank() && (fallbackMime.startsWith("image/") || fallbackMime.startsWith("video/")) -> fallbackMime
                isVideoPath(path) -> "video/*"
                else -> "image/*"
            }
        }
    }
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
    val createdAt: Long = System.currentTimeMillis(),
    val isDeleted: Boolean = false,
    val deletedAtMillis: Long? = null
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
    val createdAt: Long = System.currentTimeMillis(),
    val isDeleted: Boolean = false,
    val deletedAtMillis: Long? = null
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
    val createdAt: Long = System.currentTimeMillis(),
    val isDeleted: Boolean = false,
    val deletedAtMillis: Long? = null
) {
    val roleEnum: UserRole
        get() = UserRole.entries.find { it.name == role } ?: UserRole.OWNER
}

enum class LeadStatus(val arabicLabel: String) {
    NEW("مهتم جديد"),
    CONTACTED("تم التواصل"),
    VIEWING_SCHEDULED("موعد معاينة"),
    APPROVED("معتمد / تم التحويل"),
    CANCELLED("مستبعد / ملغي");

    val isActionable: Boolean
        get() = this != APPROVED && this != CANCELLED
}

@Entity(
    tableName = "marketing_leads",
    indices = [Index("propertyId"), Index("unitId"), Index("convertedTenantId")]
)
data class MarketingLeadEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fullName: String,
    val primaryPhone: String,
    val secondaryPhone: String = "",
    val nationalIdNumber: String = "",
    val birthDateMillis: Long? = null,
    val idDocumentPath: String = "",
    val propertyId: Long? = null,
    val propertyNameSnapshot: String = "",
    val unitId: Long? = null,
    val unitNumberSnapshot: String = "",
    val desiredUnitIdsJoined: String = "",
    val proposedRentAmount: Double = 0.0,
    val paymentCycle: String = PaymentCycle.MONTHLY.name,
    val customScheduleNote: String = "",
    val brokerageFee: Double = 0.0,
    val securityDeposit: Double = 0.0,
    val earlyCancellationFee: Double = 0.0,
    val status: String = LeadStatus.NEW.name,
    val notes: String = "",
    val convertedTenantId: Long? = null,
    val convertedUnitId: Long? = null,
    val convertedUnitNumberSnapshot: String = "",
    val convertedPropertyNameSnapshot: String = "",
    val approvedAtMillis: Long? = null,
    val approvalNote: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val isDeleted: Boolean = false,
    val deletedAtMillis: Long? = null
) {
    val statusEnum: LeadStatus
        get() = LeadStatus.entries.find { it.name == status } ?: LeadStatus.NEW

    val cycleEnum: PaymentCycle
        get() = PaymentCycle.entries.find { it.name == paymentCycle } ?: PaymentCycle.MONTHLY

    val desiredUnitIds: List<Long>
        get() = desiredUnitIdsJoined.split(",").mapNotNull { it.trim().toLongOrNull() }

    val isApproved: Boolean
        get() = statusEnum == LeadStatus.APPROVED || convertedTenantId != null
}

object LeadAndTenantDedupHelper {
    private val multiSpaceRegex = Regex("\\s+")

    fun normalizeDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            val mapped = when (ch) {
                in '\u0660'..'\u0669' -> ('0'.code + (ch.code - '\u0660'.code)).toChar()
                in '\u06F0'..'\u06F9' -> ('0'.code + (ch.code - '\u06F0'.code)).toChar()
                else -> ch
            }
            sb.append(mapped)
        }
        return sb.toString()
    }

    fun normalizePhoneKey(phone: String): String {
        val digits = normalizeDigits(phone).filter { it.isDigit() }
        if (digits.isBlank()) return ""
        return when {
            digits.startsWith("00966") && digits.length >= 14 -> "0" + digits.substring(5)
            digits.startsWith("966") && digits.length >= 12 -> "0" + digits.substring(3)
            digits.length == 9 && digits.startsWith("5") -> "0$digits"
            else -> digits
        }
    }

    fun normalizeNationalIdKey(nationalId: String): String {
        return normalizeDigits(nationalId)
            .trim()
            .filter { it.isLetterOrDigit() }
            .lowercase()
    }

    fun normalizeNameKey(name: String): String {
        return normalizeDigits(name)
            .trim()
            .replace(multiSpaceRegex, " ")
            .lowercase()
    }

    fun findDuplicateLead(
        primaryPhone: String,
        secondaryPhone: String = "",
        nationalIdNumber: String = "",
        existingLeads: List<MarketingLeadEntity>,
        excludeLeadId: Long = 0L
    ): Pair<MarketingLeadEntity, String>? {
        val phoneKeys = listOf(normalizePhoneKey(primaryPhone), normalizePhoneKey(secondaryPhone))
            .filter { it.isNotBlank() }
            .toSet()
        val idKey = normalizeNationalIdKey(nationalIdNumber)

        for (other in existingLeads) {
            if (other.id == excludeLeadId) continue
            val otherPhones = listOf(normalizePhoneKey(other.primaryPhone), normalizePhoneKey(other.secondaryPhone))
                .filter { it.isNotBlank() }
                .toSet()
            if (phoneKeys.isNotEmpty() && phoneKeys.any { it in otherPhones }) {
                return other to "رقم الجوال مسجل مسبقاً لمهتم آخر (${other.fullName})"
            }
            val otherIdKey = normalizeNationalIdKey(other.nationalIdNumber)
            if (idKey.isNotBlank() && idKey == otherIdKey) {
                return other to "رقم الهوية مسجل مسبقاً لمهتم آخر (${other.fullName})"
            }
        }
        return null
    }

    fun findDuplicateTenant(
        primaryPhone: String,
        secondaryPhone: String = "",
        nationalIdNumber: String = "",
        existingTenants: List<TenantEntity>,
        excludeTenantId: Long = 0L
    ): Pair<TenantEntity, String>? {
        val phoneKeys = listOf(normalizePhoneKey(primaryPhone), normalizePhoneKey(secondaryPhone))
            .filter { it.isNotBlank() }
            .toSet()
        val idKey = normalizeNationalIdKey(nationalIdNumber)

        for (other in existingTenants) {
            if (other.id == excludeTenantId) continue
            val otherPhones = listOf(normalizePhoneKey(other.primaryPhone), normalizePhoneKey(other.secondaryPhone))
                .filter { it.isNotBlank() }
                .toSet()
            if (phoneKeys.isNotEmpty() && phoneKeys.any { it in otherPhones }) {
                val statusTag = if (other.isActive) "نشط" else "مؤرشف"
                return other to "رقم الجوال مسجل مسبقاً للمستأجر (${other.fullName} - $statusTag)"
            }
            val otherIdKey = normalizeNationalIdKey(other.nationalIdNumber)
            if (idKey.isNotBlank() && idKey == otherIdKey) {
                val statusTag = if (other.isActive) "نشط" else "مؤرشف"
                return other to "رقم الهوية مسجل مسبقاً للمستأجر (${other.fullName} - $statusTag)"
            }
        }
        return null
    }
}

enum class NotificationCategory(
    val channelId: String,
    val arabicTitle: String,
    val description: String
) {
    RENT_PAYMENT(
        channelId = "aqar_rent_payments",
        arabicTitle = "مواعيد الإيجارات والدفعات",
        description = "تنبيهات استحقاق الإيجارات والدفعات المتأخرة"
    ),
    CONTRACT_EXPIRY(
        channelId = "aqar_contracts",
        arabicTitle = "انتهاء العقود",
        description = "تنبيهات العقود القريبة من الانتهاء أو المنتهية"
    ),
    TASK_REMINDER(
        channelId = "aqar_tasks",
        arabicTitle = "المهام والمواعيد",
        description = "تذكيرات المهام والمعاينات والمتابعات المجدولة"
    ),
    MAINTENANCE(
        channelId = "aqar_maintenance",
        arabicTitle = "الصيانة والمصروفات",
        description = "تنبيهات أعمال الصيانة والمصروفات المستحقة"
    )
}

@Entity(
    tableName = "notification_logs",
    indices = [
        Index(value = ["dedupKey"], unique = true),
        Index(value = ["category"])
    ]
)
data class NotificationLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dedupKey: String,
    val notificationId: Int,
    val category: String,
    val title: String,
    val body: String,
    val targetRoute: String,
    val targetEntityId: Long? = null,
    val triggerAtMillis: Long,
    val deliveredAtMillis: Long,
    val isRead: Boolean = false,
    val isDismissed: Boolean = false,
    val systemDelivered: Boolean = false
) {
    val categoryEnum: NotificationCategory
        get() = NotificationCategory.entries.find { it.name == category } ?: NotificationCategory.RENT_PAYMENT
}

enum class ActivityOperationType(val arabicLabel: String, val isUndoVerb: Boolean = false) {
    PROPERTY_CREATE("إضافة عقار"),
    PROPERTY_UPDATE("تعديل عقار"),
    PROPERTY_DELETE("حذف عقار"),
    UNIT_CREATE("إضافة وحدة"),
    UNIT_UPDATE("تعديل وحدة"),
    UNIT_DELETE("حذف وحدة"),
    UNIT_STATUS_CHANGE("تغيير حالة وحدة"),
    TENANT_CREATE("إضافة مستأجر وعقد"),
    TENANT_UPDATE("تعديل بيانات مستأجر"),
    TENANT_DELETE("حذف مستأجر"),
    TENANT_VACATE("إخلاء وحدة"),
    TENANT_RENEW("تجديد عقد"),
    PAYMENT_CREATE("إنشاء دفعة / سند"),
    PAYMENT_UPDATE("تعديل دفعة"),
    PAYMENT_DELETE("حذف دفعة"),
    PAYMENT_COLLECT("تحصيل دفعة مالية"),
    INSTALLMENT_CANCEL("إلغاء دفعة مجدولة"),
    EXPENSE_CREATE("تسجيل مصروف / صيانة"),
    EXPENSE_UPDATE("تعديل مصروف / صيانة"),
    EXPENSE_MARK_PAID("سداد مصروف"),
    EXPENSE_DELETE("حذف مصروف / صيانة"),
    TASK_CREATE("إضافة مهمة"),
    TASK_UPDATE("تعديل مهمة"),
    TASK_TOGGLE("تغيير حالة مهمة"),
    TASK_DELETE("حذف مهمة"),
    OFFER_DELETE("حذف عرض تسويقي"),
    LEAD_DELETE("حذف مهتم"),
    TEMPLATE_DELETE("حذف قالب تواصل"),
    USER_DELETE("حذف مستخدم"),
    UNDO_ACTION("تراجع عن نشاط", isUndoVerb = true);

    companion object {
        fun fromKey(key: String?): ActivityOperationType =
            entries.find { it.name == key } ?: UNDO_ACTION
    }
}

object ActivityEntityType {
    const val PROPERTY = "PROPERTY"
    const val UNIT = "UNIT"
    const val TENANT = "TENANT"
    const val PAYMENT = "PAYMENT"
    const val EXPENSE = "EXPENSE"
    const val TASK = "TASK"
    const val MARKETING_OFFER = "MARKETING_OFFER"
    const val MARKETING_LEAD = "MARKETING_LEAD"
    const val TEMPLATE = "TEMPLATE"
    const val USER_ACCOUNT = "USER_ACCOUNT"
}

@Entity(
    tableName = "activity_logs",
    indices = [Index("entityType"), Index("entityId"), Index("createdAt")]
)
data class ActivityLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val actionUid: String,
    val operationType: String,
    val entityType: String,
    val entityId: Long,
    val title: String,
    val summary: String,
    val beforeSnapshotJson: String = "",
    val afterSnapshotJson: String = "",
    val isUndoable: Boolean = true,
    val nonUndoableReason: String = "",
    val isUndone: Boolean = false,
    val undoneAtMillis: Long? = null,
    val undoneByLogId: Long? = null,
    val createdAt: Long = System.currentTimeMillis()
) {
    val operationEnum: ActivityOperationType
        get() = ActivityOperationType.fromKey(operationType)
}



