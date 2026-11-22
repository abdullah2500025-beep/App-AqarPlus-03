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

@Entity(
    tableName = "properties",
    indices = [
        Index(value = ["sourceSystem", "sourceKey"], unique = true)
    ]
)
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
    val sourceSystem: String = "",
    val sourceListId: String = "",
    val sourceKey: String? = null,
    val sourceContentHash: String = "",
    val lastSyncedAtMillis: Long? = null,
    val isManuallyEdited: Boolean = false
) {
    val typeEnum: PropertyType
        get() = PropertyType.entries.find { it.name == propertyType } ?: PropertyType.APARTMENT_BUILDING
    val cardColorEnum: PropertyCardColor
        get() = PropertyCardColor.fromKey(cardColorKey)
    val isImportedFromMicrosoft: Boolean
        get() = sourceSystem == "MICROSOFT_TODO"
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
    indices = [
        Index("propertyId"),
        Index(value = ["sourceSystem", "sourceKey"], unique = true)
    ]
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
    val sourceSystem: String = "",
    val sourceListId: String = "",
    val sourceTaskId: String = "",
    val sourceKey: String? = null,
    val sourceContentHash: String = "",
    val lastSyncedAtMillis: Long? = null,
    val isManuallyEdited: Boolean = false
) {
    val statusEnum: UnitStatus
        get() = UnitStatus.entries.find { it.name == status } ?: UnitStatus.VACANT
    val rentBasisEnum: RentBasis
        get() = RentBasis.entries.find { it.name == rentBasis } ?: RentBasis.ANNUAL
    val isImportedFromMicrosoft: Boolean
        get() = sourceSystem == "MICROSOFT_TODO"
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
    indices = [
        Index("unitId"),
        Index(value = ["sourceSystem", "sourceKey"], unique = true)
    ]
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
    val sourceSystem: String = "",
    val sourceListId: String = "",
    val sourceTaskId: String = "",
    val sourceKey: String? = null,
    val sourceContentHash: String = "",
    val lastSyncedAtMillis: Long? = null,
    val isManuallyEdited: Boolean = false
) {
    val cycleEnum: PaymentCycle
        get() = PaymentCycle.entries.find { it.name == paymentCycle } ?: PaymentCycle.MONTHLY

    val isImportedFromMicrosoft: Boolean
        get() = sourceSystem == "MICROSOFT_TODO"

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
    indices = [
        Index("tenantId"),
        Index("unitId"),
        Index("propertyId"),
        Index(value = ["sourceSystem", "sourceKey"], unique = true)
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
    val sourceSystem: String = "",
    val sourceListId: String = "",
    val sourceTaskId: String = "",
    val sourceKey: String? = null,
    val sourceContentHash: String = "",
    val lastSyncedAtMillis: Long? = null,
    val isManuallyEdited: Boolean = false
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
    indices = [
        Index("propertyId"),
        Index("unitId"),
        Index(value = ["sourceSystem", "sourceKey"], unique = true)
    ]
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
    val sourceSystem: String = "",
    val sourceListId: String = "",
    val sourceTaskId: String = "",
    val sourceKey: String? = null,
    val sourceContentHash: String = "",
    val lastSyncedAtMillis: Long? = null,
    val isManuallyEdited: Boolean = false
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
    val createdAt: Long = System.currentTimeMillis()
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

@Entity(
    tableName = "task_events",
    indices = [
        Index(value = ["sourceSystem", "sourceKey"], unique = true)
    ]
)
data class TaskEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val category: String = TaskCategory.GENERAL.name,
    val dueDateMillis: Long,
    val isCompleted: Boolean = false,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val sourceSystem: String = "",
    val sourceListId: String = "",
    val sourceTaskId: String = "",
    val sourceKey: String? = null,
    val sourceContentHash: String = "",
    val lastSyncedAtMillis: Long? = null,
    val isManuallyEdited: Boolean = false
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
    val updatedAt: Long = System.currentTimeMillis()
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

    fun normalizeArabicComparable(input: String): String {
        val digits = normalizeDigits(input)
        val sb = StringBuilder(digits.length)
        for (ch in digits) {
            when (ch) {
                '\u0640' -> Unit // tatweel
                in '\u064B'..'\u065F', '\u0670' -> Unit // tashkeel / harakat
                'أ', 'إ', 'آ', 'ٱ' -> sb.append('ا')
                'ى' -> sb.append('ي')
                'ة' -> sb.append('ه')
                'ؤ' -> sb.append('و')
                'ئ' -> sb.append('ي')
                else -> if (ch.isLetterOrDigit() || ch.isWhitespace()) {
                    sb.append(ch.lowercaseChar())
                } else {
                    sb.append(' ')
                }
            }
        }
        return sb.toString().trim().replace(multiSpaceRegex, " ")
    }

    fun normalizeNameKey(name: String): String = normalizeArabicComparable(name)

    fun findDuplicateLead(
        primaryPhone: String,
        secondaryPhone: String = "",
        nationalIdNumber: String = "",
        existingLeads: List<MarketingLeadEntity>,
        excludeLeadId: Long = 0L,
        languageCode: String = "ar"
    ): Pair<MarketingLeadEntity, String>? {
        val isEn = languageCode == "en"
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
                val msg = if (isEn) {
                    "Phone number is already registered for another lead (${other.fullName})"
                } else {
                    "رقم الجوال مسجل مسبقاً لمهتم آخر (${other.fullName})"
                }
                return other to msg
            }
            val otherIdKey = normalizeNationalIdKey(other.nationalIdNumber)
            if (idKey.isNotBlank() && idKey == otherIdKey) {
                val msg = if (isEn) {
                    "National ID is already registered for another lead (${other.fullName})"
                } else {
                    "رقم الهوية مسجل مسبقاً لمهتم آخر (${other.fullName})"
                }
                return other to msg
            }
        }
        return null
    }

    fun findDuplicateTenant(
        primaryPhone: String,
        secondaryPhone: String = "",
        nationalIdNumber: String = "",
        existingTenants: List<TenantEntity>,
        excludeTenantId: Long = 0L,
        languageCode: String = "ar"
    ): Pair<TenantEntity, String>? {
        val isEn = languageCode == "en"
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
                val statusTag = if (isEn) {
                    if (other.isActive) "Active" else "Archived"
                } else {
                    if (other.isActive) "نشط" else "مؤرشف"
                }
                val msg = if (isEn) {
                    "Phone number is already registered for tenant (${other.fullName} - $statusTag)"
                } else {
                    "رقم الجوال مسجل مسبقاً للمستأجر (${other.fullName} - $statusTag)"
                }
                return other to msg
            }
            val otherIdKey = normalizeNationalIdKey(other.nationalIdNumber)
            if (idKey.isNotBlank() && idKey == otherIdKey) {
                val statusTag = if (isEn) {
                    if (other.isActive) "Active" else "Archived"
                } else {
                    if (other.isActive) "نشط" else "مؤرشف"
                }
                val msg = if (isEn) {
                    "National ID is already registered for tenant (${other.fullName} - $statusTag)"
                } else {
                    "رقم الهوية مسجل مسبقاً للمستأجر (${other.fullName} - $statusTag)"
                }
                return other to msg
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

enum class UnitPersonRole(val arabicLabel: String, val englishLabel: String) {
    CONTRACT_HOLDER("حامل العقد", "Contract Holder"),
    TENANT("مستأجر", "Tenant"),
    OWNER("مالك", "Owner"),
    RESIDENCE_MANAGER("مدير السكن", "Residence Manager"),
    RESIDENT("ساكن", "Resident"),
    CONTACT_PERSON("جهة تواصل", "Contact Person"),
    PAYMENT_MANAGER("مسؤول الدفع", "Payment Manager"),
    ADDITIONAL_PERSON("شخص إضافي", "Additional Person");

    companion object {
        fun fromKey(key: String?): UnitPersonRole =
            entries.find { it.name == key } ?: TENANT
    }
}

@Entity(
    tableName = "lease_groups",
    indices = [
        Index("propertyId"),
        Index("sourceBatchId"),
        Index(value = ["sourceSystem", "sourceKey"], unique = true)
    ]
)
data class LeaseGroupEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val propertyId: Long? = null,
    val title: String,
    val rentAmount: Double = 0.0,
    val currencyCode: String = "SAR",
    val paymentCycle: String = PaymentCycle.MONTHLY.name,
    val dueDayOfMonth: Int? = null,
    val dueMonthOfYear: Int? = null,
    val reminderHour: Int? = null,
    val reminderMinute: Int? = null,
    val notes: String = "",
    val sourceSystem: String = "MICROSOFT_TODO",
    val sourceListId: String = "",
    val sourceTaskId: String = "",
    val sourceKey: String? = null,
    val sourceContentHash: String = "",
    val sourceBatchId: Long? = null,
    val lastSyncedAtMillis: Long? = null,
    val isManuallyEdited: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
) {
    val cycleEnum: PaymentCycle
        get() = PaymentCycle.entries.find { it.name == paymentCycle } ?: PaymentCycle.MONTHLY
}

@Entity(
    tableName = "lease_group_units",
    foreignKeys = [
        ForeignKey(
            entity = LeaseGroupEntity::class,
            parentColumns = ["id"],
            childColumns = ["leaseGroupId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = UnitEntity::class,
            parentColumns = ["id"],
            childColumns = ["unitId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["leaseGroupId", "unitId"], unique = true),
        Index("unitId")
    ]
)
data class LeaseGroupUnitCrossRef(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val leaseGroupId: Long,
    val unitId: Long
)

@Entity(
    tableName = "person_unit_roles",
    foreignKeys = [
        ForeignKey(
            entity = TenantEntity::class,
            parentColumns = ["id"],
            childColumns = ["tenantId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = UnitEntity::class,
            parentColumns = ["id"],
            childColumns = ["unitId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("tenantId"),
        Index("unitId"),
        Index("leaseGroupId"),
        Index(value = ["sourceSystem", "sourceKey"], unique = true)
    ]
)
data class PersonUnitRoleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val tenantId: Long,
    val unitId: Long? = null,
    val leaseGroupId: Long? = null,
    val role: String = UnitPersonRole.TENANT.name,
    val isPrimaryContact: Boolean = false,
    val whatsappLink: String = "",
    val phoneOverride: String = "",
    val notes: String = "",
    val sourceSystem: String = "MICROSOFT_TODO",
    val sourceTaskId: String = "",
    val sourceKey: String? = null,
    val createdAt: Long = System.currentTimeMillis()
) {
    val roleEnum: UnitPersonRole
        get() = UnitPersonRole.fromKey(role)
}

@Entity(
    tableName = "imported_attachments",
    indices = [
        Index("tenantId"),
        Index("unitId"),
        Index("propertyId"),
        Index("leaseGroupId"),
        Index("sha256"),
        Index("sourceAttachmentId"),
        Index(value = ["sourceSystem", "sourceKey"], unique = true)
    ]
)
data class ImportedAttachmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val propertyId: Long? = null,
    val unitId: Long? = null,
    val tenantId: Long? = null,
    val leaseGroupId: Long? = null,
    val fileName: String,
    val localPath: String = "",
    val mimeType: String = "application/octet-stream",
    val category: String = "GENERAL",
    val sizeBytes: Long = 0L,
    val sha256: String = "",
    val validationStatus: String = "VERIFIED",
    val failureReason: String = "",
    val externalUrl: String = "",
    val sourceSystem: String = "MICROSOFT_TODO",
    val sourceListId: String = "",
    val sourceTaskId: String = "",
    val sourceAttachmentId: String = "",
    val sourceKey: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "import_batches")
data class ImportBatchEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sourceSystem: String = "MICROSOFT_TODO",
    val accountEmail: String = "",
    val accountName: String = "",
    val status: String = "IN_PROGRESS",
    val totalItems: Int = 0,
    val processedItems: Int = 0,
    val importedProperties: Int = 0,
    val importedUnits: Int = 0,
    val importedTenants: Int = 0,
    val importedLeaseGroups: Int = 0,
    val importedPayments: Int = 0,
    val importedAttachments: Int = 0,
    val skippedDuplicates: Int = 0,
    val needsReviewCount: Int = 0,
    val failedFilesCount: Int = 0,
    val rawSnapshotJson: String = "",
    val checkpointJson: String = "",
    val startedAt: Long = System.currentTimeMillis(),
    val completedAt: Long? = null
)

@Entity(
    tableName = "import_item_logs",
    foreignKeys = [
        ForeignKey(
            entity = ImportBatchEntity::class,
            parentColumns = ["id"],
            childColumns = ["batchId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("batchId"),
        Index(value = ["sourceSystem", "sourceKey"], unique = true)
    ]
)
data class ImportItemLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val batchId: Long,
    val sourceSystem: String = "MICROSOFT_TODO",
    val sourceKey: String,
    val contentHash: String = "",
    val entityType: String,
    val targetEntityId: Long? = null,
    val status: String,
    val message: String = "",
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "form_drafts",
    indices = [
        Index(value = ["draftUuid"], unique = true),
        Index(value = ["formType", "status"])
    ]
)
data class FormDraftEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val draftUuid: String,
    val formType: String,
    val targetRecordId: Long? = null,
    val status: String = "DRAFT",
    val displayTitle: String = "",
    val summarySubtitle: String = "",
    val payloadJson: String = "{}",
    val customFieldsJson: String = "{}",
    val relationsJson: String = "{}",
    val attachmentsJson: String = "{}",
    val currentSectionIndex: Int = 0,
    val lastFocusedFieldKey: String = "",
    val schemaVersion: Int = 1,
    val convertedEntityId: Long? = null,
    val approvedAtMillis: Long? = null,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "payment_schedules",
    foreignKeys = [
        ForeignKey(
            entity = TenantEntity::class,
            parentColumns = ["id"],
            childColumns = ["tenantId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["scheduleKey"], unique = true),
        Index("tenantId"),
        Index("propertyId"),
        Index("unitId")
    ]
)
data class PaymentScheduleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val scheduleKey: String,
    val tenantId: Long,
    val leaseGroupId: Long? = null,
    val propertyId: Long? = null,
    val unitId: Long? = null,
    val cycle: String = PaymentCycle.MONTHLY.name,
    val leaseStartMillis: Long,
    val leaseEndMillis: Long,
    val baseAmountHalalas: Long,
    val amountMode: String = "PER_INSTALLMENT",
    val anchorDayOfMonth: Int,
    val totalScheduledHalalas: Long,
    val isActive: Boolean = true,
    val version: Int = 1,
    val sourceOrigin: String = "NEW_SCHEDULE",
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "scheduled_installments",
    foreignKeys = [
        ForeignKey(
            entity = PaymentScheduleEntity::class,
            parentColumns = ["id"],
            childColumns = ["scheduleId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["installmentKey"], unique = true),
        Index("scheduleId"),
        Index("tenantId"),
        Index("propertyId"),
        Index("unitId"),
        Index("legacyPaymentId"),
        Index(value = ["approvalState", "status"])
    ]
)
data class ScheduledInstallmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val installmentKey: String,
    val scheduleId: Long? = null,
    val scheduleKey: String = "",
    val tenantId: Long? = null,
    val leaseGroupId: Long? = null,
    val propertyId: Long? = null,
    val unitId: Long? = null,
    val tenantNameSnapshot: String = "",
    val propertyNameSnapshot: String = "",
    val unitNumberSnapshot: String = "",
    val periodIndex: Int = 1,
    val category: String = PaymentCategory.RENT.name,
    val title: String = "",
    val dueDateIso: String = "",
    val dueDateMillis: Long,
    val periodStartMillis: Long,
    val periodEndMillis: Long,
    val expectedHalalas: Long,
    val contractReferenceExpectedHalalas: Long? = null,
    val collectedHalalas: Long = 0L,
    val status: String = "SCHEDULED",
    val approvalState: String = "CONFIRMED",
    val originType: String = "NEW_SCHEDULE",
    val isHistorical: Boolean = false,
    val isProratedFinal: Boolean = false,
    val reviewReason: String = "",
    val cancelledAtMillis: Long? = null,
    val cancellationReason: String = "",
    val approvedAtMillis: Long? = null,
    val approvedBy: String = "",
    val legacyPaymentId: Long? = null,
    val notes: String = "",
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "payment_collection_transactions",
    foreignKeys = [
        ForeignKey(
            entity = ScheduledInstallmentEntity::class,
            parentColumns = ["id"],
            childColumns = ["installmentId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["transactionKey"], unique = true),
        Index("installmentId"),
        Index("tenantId"),
        Index("propertyId"),
        Index("unitId"),
        Index(value = ["receiptNumber"], unique = false),
        Index("legacyPaymentId"),
        Index("allocationStatus")
    ]
)
data class PaymentCollectionTransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val transactionKey: String,
    val installmentId: Long? = null,
    val installmentKey: String? = null,
    val tenantId: Long? = null,
    val propertyId: Long? = null,
    val unitId: Long? = null,
    val tenantNameSnapshot: String = "",
    val propertyNameSnapshot: String = "",
    val unitNumberSnapshot: String = "",
    val receiptNumber: String = "",
    val internalReferenceCode: String = "",
    val amountHalalas: Long,
    val paymentMethod: String = PaymentMethod.BANK_TRANSFER.name,
    val collectedAtMillis: Long,
    val recordedAtMillis: Long = System.currentTimeMillis(),
    val referenceNumber: String = "",
    val allocationStatus: String = "ALLOCATED",
    val allocatedAtMillis: Long? = null,
    val notes: String = "",
    val isApprovedOverpaymentAdjustment: Boolean = false,
    val legacyPaymentId: Long? = null
)

@Entity(
    tableName = "contract_schedule_audit_logs",
    foreignKeys = [
        ForeignKey(
            entity = PaymentScheduleEntity::class,
            parentColumns = ["id"],
            childColumns = ["scheduleId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["auditKey"], unique = true),
        Index("tenantId"),
        Index("scheduleId")
    ]
)
data class ContractScheduleAuditLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val auditKey: String,
    val tenantId: Long? = null,
    val scheduleId: Long? = null,
    val scheduleKey: String,
    val actionType: String,
    val reason: String,
    val previousValuesSummary: String,
    val newValuesSummary: String,
    val recalculatedInstallmentsCount: Int = 0,
    val preservedPaidCount: Int = 0,
    val preservedPartialCount: Int = 0,
    val cancelledInstallmentsCount: Int = 0,
    val createdAtMillis: Long = System.currentTimeMillis()
)


