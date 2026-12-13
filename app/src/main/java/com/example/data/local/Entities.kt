package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import org.json.JSONArray

enum class PropertyType(val arabicLabel: String) {
    APARTMENT_BUILDING("عمارة سكنية"),
    RESIDENTIAL_COMPLEX("مجمع سكني"),
    VILLA_COMPLEX("مجمع فلل"),
    VILLA("فيلا"),
    DUPLEX("دوبلكس"),
    RESIDENTIAL_TOWER("برج سكني"),
    COMMERCIAL("مبنى تجاري"),
    MIXED("سكني تجاري"),
    WAREHOUSE("مستودع / معرض")
}

enum class UnitNumberingStyle(
    val arabicLabel: String,
    val englishLabel: String,
    val examplePreview: String
) {
    SEQUENTIAL_SIMPLE("1، 2، 3 (تسلسلي)", "1, 2, 3 (Sequential)", "1, 2, 3"),
    SEQUENTIAL_PADDED("01، 02، 03 (تسلسلي بصفر)", "01, 02, 03 (Zero-padded)", "01, 02, 03"),
    FLOOR_BASED("101، 102، 201 (حسب الدور)", "101, 102, 201 (By Floor)", "101, 102, 201")
}

enum class AcType(val arabicLabel: String, val englishLabel: String) {
    WINDOW("شباك", "Window AC"),
    SPLIT("سبليت", "Split AC")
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
    QUARTERLY("ربع سنوي", 3),
    SEMI_ANNUALLY("نصف سنوي", 6),
    ANNUALLY("سنوي", 12),
    CUSTOM("جدول مخصص", 0)
}

enum class TenantType(val arabicLabel: String, val englishLabel: String) {
    INDIVIDUAL("فرد", "Individual"),
    COMPANY("شركة", "Company")
}

enum class TenantVatMode {
    INHERIT,
    ENABLED,
    DISABLED
}

data class ResponsiblePersonDraft(
    val id: Long = 0L,
    val name: String = "",
    val phone: String = "",
    val extraPhones: List<String> = emptyList(),
    val role: UnitPersonRole = UnitPersonRole.CONTACT_PERSON,
    val notes: String = ""
)

enum class PaymentCategory(val arabicLabel: String) {
    RENT("إيجار"),
    ADVANCE("دفعة مقدمة"),
    SECURITY_DEPOSIT("مبلغ تأمين"),
    BROKERAGE_FEE("عمولة سعي / وساطة"),
    CANCELLATION_FEE("رسوم إلغاء مبكر / شرط جزائي"),
    DEBT("مديونية"),
    OTHER_FEE("رسوم أخرى")
}

enum class PaymentStatus(val arabicLabel: String) {
    PAID("مدفوع"),
    PENDING("معلق"),
    OVERDUE("متأخر"),
    REVERSED("معكوس / مسترد");

    val isUnpaidOpen: Boolean
        get() = this == PENDING || this == OVERDUE
}

enum class PaymentMethod(val arabicLabel: String) {
    BANK_TRANSFER("تحويل بنكي"),
    MADA("شبكة / مدى"),
    CASH("نقداً"),
    CHEQUE("شيك"),
    EJAR_PLATFORM("عبر منصة إيجار")
}

data class ExtraPaymentLineItem(
    val title: String,
    val amount: Double
)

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
    val city: String = "",
    val district: String = "",
    val hideIneligibleUnits: Boolean = false,
    val unitNumberingStyle: String = UnitNumberingStyle.FLOOR_BASED.name,
    val floorUnitCountsJoined: String = "",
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
    val numberingStyleEnum: UnitNumberingStyle
        get() = UnitNumberingStyle.entries.find { it.name == unitNumberingStyle } ?: UnitNumberingStyle.FLOOR_BASED
    val isImportedFromMicrosoft: Boolean
        get() = sourceSystem == "MICROSOFT_TODO"

    val effectiveLocation: String
        get() {
            val parts = listOf(city.trim(), district.trim()).filter { it.isNotBlank() }
            return if (parts.isNotEmpty()) parts.joinToString(" - ") else location.trim()
        }

    fun parsedFloorUnitCounts(): List<Int> = UnitNumberingHelper.parseFloorUnitCounts(floorUnitCountsJoined)

    companion object {
        fun splitLocation(rawLocation: String): Pair<String, String> {
            val clean = rawLocation.trim()
            if (clean.isBlank()) return "" to ""
            val separatorRegex = Regex("\\s*[-•،/|]\\s*")
            val parts = clean.split(separatorRegex, limit = 2).map { it.trim() }.filter { it.isNotBlank() }
            return when (parts.size) {
                0 -> "" to ""
                1 -> parts[0] to ""
                else -> parts[0] to parts[1]
            }
        }

        fun composeLocation(city: String, district: String, fallbackLocation: String = ""): String {
            val parts = listOf(city.trim(), district.trim()).filter { it.isNotBlank() }
            return if (parts.isNotEmpty()) parts.joinToString(" - ") else fallbackLocation.trim()
        }
    }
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
    val roomsCount: Int? = null,
    val bathroomsCount: Int? = null,
    val kitchensCount: Int? = null,
    val hallsCount: Int? = null,
    val hasAc: Boolean? = null,
    val acType: String = "",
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
    val acTypeEnum: AcType?
        get() = AcType.entries.find { it.name == acType }
    val isImportedFromMicrosoft: Boolean
        get() = sourceSystem == "MICROSOFT_TODO"

    val hasAnyPhysicalSpecs: Boolean
        get() = roomsCount != null || bathroomsCount != null || kitchensCount != null || hallsCount != null || hasAc != null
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
        0 -> "الأرضي"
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

    fun generateFloorOptions(
        floorsCount: Int,
        existingFloor: String? = null
    ): List<String> {
        val safeFloors = floorsCount.coerceIn(1, 200)
        val options = linkedSetOf<String>()
        options.add("الأرضي")
        for (idx in 1..safeFloors) {
            options.add(floorArabicName(idx))
        }
        if (!existingFloor.isNullOrBlank()) {
            options.add(existingFloor.trim())
        }
        return options.toList()
    }

    fun parseFloorUnitCounts(joined: String): List<Int> {
        if (joined.isBlank()) return emptyList()
        return joined.split(',')
            .mapNotNull { it.trim().toIntOrNull()?.coerceAtLeast(0) }
    }

    fun encodeFloorUnitCounts(counts: List<Int>): String =
        counts.joinToString(",") { it.coerceAtLeast(0).toString() }

    fun balancedFloorCounts(floorsCount: Int, targetTotalUnits: Int): List<Int> {
        val safeFloors = floorsCount.coerceIn(1, 200)
        val safeTarget = targetTotalUnits.coerceIn(1, 2000)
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
        return countsPerFloor.toList()
    }

    fun normalizeFloorUnitCounts(
        floorsCount: Int,
        targetTotalUnits: Int,
        requestedCounts: List<Int>
    ): List<Int> {
        val safeFloors = floorsCount.coerceIn(1, 200)
        val safeTarget = targetTotalUnits.coerceIn(1, 2000)
        if (requestedCounts.isEmpty()) {
            return balancedFloorCounts(safeFloors, safeTarget)
        }
        val result = IntArray(safeFloors)
        var remainingBudget = safeTarget
        for (i in 0 until safeFloors) {
            val raw = requestedCounts.getOrNull(i)?.coerceAtLeast(0) ?: 0
            val clamped = raw.coerceAtMost(remainingBudget)
            result[i] = clamped
            remainingBudget -= clamped
        }
        // If user left all floors at 0, fall back to balanced distribution
        if (result.sum() == 0) {
            return balancedFloorCounts(safeFloors, safeTarget)
        }
        return result.toList()
    }

    private fun formatSequentialNumber(seqIndex: Int, style: UnitNumberingStyle, totalUnits: Int): String {
        return when (style) {
            UnitNumberingStyle.SEQUENTIAL_SIMPLE -> seqIndex.toString()
            UnitNumberingStyle.SEQUENTIAL_PADDED -> {
                val width = if (totalUnits >= 100 || seqIndex >= 100) 3 else 2
                seqIndex.toString().padStart(width, '0')
            }
            UnitNumberingStyle.FLOOR_BASED -> seqIndex.toString()
        }
    }

    fun generateOrganizedUnits(
        propertyId: Long,
        propertyType: PropertyType,
        floorsCount: Int,
        targetTotalUnits: Int,
        existingUnitNumbers: Collection<String> = emptyList(),
        defaultRentAmount: Double = 0.0,
        defaultRentBasis: RentBasis = RentBasis.ANNUAL,
        numberingStyle: UnitNumberingStyle = UnitNumberingStyle.FLOOR_BASED,
        floorUnitCounts: List<Int> = emptyList(),
        existingUnits: Collection<UnitEntity> = emptyList()
    ): List<UnitEntity> {
        val safeFloors = floorsCount.coerceIn(1, 200)
        val safeTarget = targetTotalUnits.coerceIn(1, 2000)
        val combinedExistingNumbers = if (existingUnitNumbers.isNotEmpty()) {
            existingUnitNumbers
        } else {
            existingUnits.map { it.unitNumber }
        }
        val existingCount = combinedExistingNumbers.size
        val unitsNeeded = (safeTarget - existingCount).coerceAtLeast(0)
        if (unitsNeeded == 0) return emptyList()

        val usedKeys = combinedExistingNumbers
            .map(::normalizeUnitKey)
            .filter { it.isNotBlank() }
            .toMutableSet()

        val countsPerFloor = normalizeFloorUnitCounts(
            floorsCount = safeFloors,
            targetTotalUnits = safeTarget,
            requestedCounts = floorUnitCounts
        ).toIntArray()

        // If custom per-floor counts sum to less than safeTarget, distribute remaining slots
        // sequentially from the last populated floor (or evenly) so unitsNeeded can always be fulfilled if needed,
        // while keeping total capped at safeTarget.
        val plannedSum = countsPerFloor.sum()
        if (floorUnitCounts.isNotEmpty() && plannedSum < safeTarget) {
            // Respect explicit floor distribution if it covers at least unitsNeeded;
            // only if existing + planned < safeTarget would Pass 2 top up.
        }

        val maxPerFloor = (countsPerFloor.maxOrNull() ?: 1).coerceAtLeast(1)
        val floorStride = if (maxPerFloor >= 100) 1000 else 100
        val useVillaPrefix = (propertyType == PropertyType.VILLA_COMPLEX || propertyType == PropertyType.VILLA) &&
            safeFloors == 1 &&
            numberingStyle == UnitNumberingStyle.FLOOR_BASED
        val safeRent = defaultRentAmount.coerceAtLeast(0.0)

        val generated = mutableListOf<UnitEntity>()
        var seqCursor = 1

        fun nextUnitNumberForSlot(floorIdx: Int, slot: Int): String {
            return when (numberingStyle) {
                UnitNumberingStyle.SEQUENTIAL_SIMPLE,
                UnitNumberingStyle.SEQUENTIAL_PADDED -> {
                    while (true) {
                        val candidate = formatSequentialNumber(seqCursor++, numberingStyle, safeTarget)
                        val key = normalizeUnitKey(candidate)
                        if (key !in usedKeys) {
                            return candidate
                        }
                    }
                    "" // unreachable
                }
                UnitNumberingStyle.FLOOR_BASED -> {
                    if (useVillaPrefix) {
                        "فيلا $slot"
                    } else {
                        (floorIdx * floorStride + slot).toString()
                    }
                }
            }
        }

        // Count existing units per floor when existingUnits are supplied so edited buildings fill gaps per floor accurately
        val existingByFloorName = existingUnits.groupBy { it.floor.trim() }

        // Pass 1: Fill missing organized slots per floor
        for (floorIdx in 1..safeFloors) {
            if (generated.size >= unitsNeeded) break
            val targetOnFloor = countsPerFloor[floorIdx - 1]
            if (targetOnFloor <= 0) continue

            val floorName = if (useVillaPrefix) "أرضي" else floorArabicName(floorIdx)
            val alreadyOnFloor = if (existingUnits.isNotEmpty()) {
                existingByFloorName[floorName]?.size ?: 0
            } else {
                0
            }
            val missingOnFloor = if (existingUnits.isNotEmpty()) {
                (targetOnFloor - alreadyOnFloor).coerceAtLeast(0)
            } else {
                targetOnFloor
            }

            if (numberingStyle == UnitNumberingStyle.FLOOR_BASED) {
                for (slot in 1..targetOnFloor) {
                    if (generated.size >= unitsNeeded) break
                    if (existingUnits.isNotEmpty() && generated.count { it.floor == floorName } >= missingOnFloor) break
                    val number = nextUnitNumberForSlot(floorIdx, slot)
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
            } else {
                repeat(missingOnFloor) {
                    if (generated.size >= unitsNeeded) return@repeat
                    val number = nextUnitNumberForSlot(floorIdx, it + 1)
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
        }

        // Pass 2: If any slots were blocked by custom unit names or floor totals were below target,
        // append next free numbers safely while honoring unitsNeeded <= safeTarget - existingCount
        if (generated.size < unitsNeeded && floorUnitCounts.isEmpty()) {
            var floorCursor = 0
            val nextSlots = IntArray(safeFloors) { i -> countsPerFloor[i] + 1 }
            while (generated.size < unitsNeeded) {
                val floorIdx = (floorCursor % safeFloors) + 1
                floorCursor++
                val floorName = if (useVillaPrefix) "أرضي" else floorArabicName(floorIdx)
                val slot = nextSlots[floorIdx - 1]++
                val number = nextUnitNumberForSlot(floorIdx, slot)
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

object DelimitedPathCodec {
    private const val PREFIX_LIST = "aqlist1:"
    private const val PREFIX_PAIRS = "aqdoc1:"

    private fun needsEscaping(value: String): Boolean =
        value.contains('|') ||
            value.contains(';') ||
            value.contains('\n') ||
            value.contains('\r') ||
            value.startsWith(PREFIX_LIST) ||
            value.startsWith(PREFIX_PAIRS)

    fun isEncoded(raw: String): Boolean =
        raw.startsWith(PREFIX_LIST) || raw.startsWith(PREFIX_PAIRS)

    fun encodePaths(paths: List<String>, pipeSingleSeparator: Boolean = false): String {
        val cleaned = paths.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        if (cleaned.isEmpty()) return ""
        val legacySep = if (pipeSingleSeparator) "|" else ";;"
        if (cleaned.none(::needsEscaping)) {
            return cleaned.joinToString(legacySep)
        }
        val arr = JSONArray()
        cleaned.forEach { arr.put(it) }
        return PREFIX_LIST + arr.toString()
    }

    fun decodePaths(raw: String, pipeSingleSeparator: Boolean = false): List<String> {
        if (raw.isBlank()) return emptyList()
        if (raw.startsWith(PREFIX_LIST)) {
            return runCatching {
                val arr = JSONArray(raw.removePrefix(PREFIX_LIST))
                buildList {
                    for (i in 0 until arr.length()) {
                        val item = arr.optString(i, "").trim()
                        if (item.isNotBlank()) add(item)
                    }
                }.distinct()
            }.getOrElse { emptyList() }
        }
        val sep = if (pipeSingleSeparator) "|" else ";;"
        return raw.split(sep).map { it.trim() }.filter { it.isNotBlank() }.distinct()
    }

    fun encodePathMimePairs(pairs: List<Pair<String, String>>): String {
        val cleaned = pairs
            .mapNotNull { (rawPath, rawMime) ->
                val p = rawPath.trim()
                if (p.isBlank()) null else p to rawMime.trim().ifBlank { "*/*" }
            }
            .distinctBy { it.first }
        if (cleaned.isEmpty()) return ""
        if (cleaned.none { needsEscaping(it.first) || needsEscaping(it.second) }) {
            return cleaned.joinToString(";;") { "${it.first}|${it.second}" }
        }
        val arr = JSONArray()
        cleaned.forEach { (p, m) ->
            arr.put(JSONArray().put(p).put(m))
        }
        return PREFIX_PAIRS + arr.toString()
    }

    fun decodePathMimePairs(raw: String): List<Pair<String, String>> {
        if (raw.isBlank()) return emptyList()
        if (raw.startsWith(PREFIX_PAIRS)) {
            return runCatching {
                val arr = JSONArray(raw.removePrefix(PREFIX_PAIRS))
                buildList {
                    for (i in 0 until arr.length()) {
                        val entry = arr.optJSONArray(i) ?: continue
                        val p = entry.optString(0, "").trim()
                        val m = entry.optString(1, "").trim().ifBlank { "*/*" }
                        if (p.isNotBlank()) add(p to m)
                    }
                }.distinctBy { it.first }
            }.getOrElse { emptyList() }
        }
        return raw.split(";;")
            .filter { it.isNotBlank() }
            .mapNotNull { entry ->
                val idx = entry.indexOf('|')
                val p = (if (idx > 0) entry.substring(0, idx) else entry).trim()
                val m = if (idx > 0) entry.substring(idx + 1).trim().ifBlank { "*/*" } else "*/*"
                if (p.isNotBlank()) p to m else null
            }
            .distinctBy { it.first }
    }

    fun rewritePaths(
        raw: String,
        pipeSingleSeparator: Boolean = false,
        transform: (String) -> String
    ): String {
        if (raw.isBlank()) return raw
        val decoded = decodePaths(raw, pipeSingleSeparator)
        if (decoded.isEmpty()) return ""
        return encodePaths(decoded.map(transform), pipeSingleSeparator)
    }

    fun rewritePathMimePairs(
        raw: String,
        transform: (String) -> String
    ): String {
        if (raw.isBlank()) return raw
        val decoded = decodePathMimePairs(raw)
        if (decoded.isEmpty()) return ""
        return encodePathMimePairs(decoded.map { (path, mime) -> transform(path) to mime })
    }

    fun extractAllPaths(raw: String): List<String> {
        if (raw.isBlank()) return emptyList()
        return when {
            raw.startsWith(PREFIX_LIST) -> decodePaths(raw)
            raw.startsWith(PREFIX_PAIRS) -> decodePathMimePairs(raw).map { it.first }
            else -> raw.split(";;", "||", "|", ",")
                .map { it.substringBefore('|').trim() }
                .filter { it.isNotBlank() }
        }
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
    val isManuallyEdited: Boolean = false,
    val tenantType: String = TenantType.INDIVIDUAL.name,
    val additionalPhonesJoined: String = "",
    val linkedUnitIdsJoined: String = "",
    val idDocumentPathsJoined: String = "",
    val contractDocumentPathsJoined: String = "",
    val commercialRegistrationPathsJoined: String = ""
) {
    val cycleEnum: PaymentCycle
        get() = PaymentCycle.entries.find { it.name == paymentCycle } ?: PaymentCycle.MONTHLY

    val tenantTypeEnum: TenantType
        get() = TenantType.entries.find { it.name == tenantType } ?: TenantType.INDIVIDUAL

    val isCompany: Boolean
        get() = tenantTypeEnum == TenantType.COMPANY

    val isImportedFromMicrosoft: Boolean
        get() = sourceSystem == "MICROSOFT_TODO"

    val allUnitIds: List<Long>
        get() = (listOfNotNull(unitId) + linkedUnitIdsJoined.split(",").mapNotNull { it.trim().toLongOrNull() })
            .distinct()

    val extraPhones: List<String>
        get() = LeadAndTenantDedupHelper.decodeExtraPhones(additionalPhonesJoined, secondaryPhone)

    val allPhones: List<String>
        get() = (listOf(primaryPhone.trim()) + extraPhones)
            .filter { it.isNotBlank() }
            .distinctBy { LeadAndTenantDedupHelper.normalizePhoneKey(it).ifBlank { it } }

    fun withAdditionalPhone(rawPhone: String): TenantEntity {
        val cleaned = rawPhone.trim()
        val merged = if (cleaned.isNotBlank()) {
            LeadAndTenantDedupHelper.mergeExtraPhones(listOf(cleaned) + extraPhones)
        } else {
            LeadAndTenantDedupHelper.mergeExtraPhones(extraPhones)
        }
        return copy(
            secondaryPhone = merged.firstOrNull().orEmpty(),
            additionalPhonesJoined = LeadAndTenantDedupHelper.encodeExtraPhones(merged)
        )
    }

    val allIdDocumentPaths: List<String>
        get() = (listOf(idDocumentPath.trim()) + DelimitedPathCodec.decodePaths(idDocumentPathsJoined))
            .filter { it.isNotBlank() }
            .distinct()

    val allContractDocuments: List<Pair<String, String>>
        get() {
            val list = mutableListOf<Pair<String, String>>()
            if (contractDocumentPath.isNotBlank()) {
                list.add(contractDocumentPath.trim() to contractDocumentMime.ifBlank { "*/*" })
            }
            DelimitedPathCodec.decodePathMimePairs(contractDocumentPathsJoined).forEach { (p, m) ->
                if (list.none { it.first == p }) {
                    list.add(p to m)
                }
            }
            return list
        }

    val commercialRegistrationDocuments: List<Pair<String, String>>
        get() = DelimitedPathCodec.decodePathMimePairs(commercialRegistrationPathsJoined)

    val extraDocuments: List<Pair<String, String>>
        get() = DelimitedPathCodec.decodePathMimePairs(extraDocumentsJoined)

    fun allPropertyIds(unitsById: Map<Long, UnitEntity>): Set<Long> {
        val ids = linkedSetOf<Long>()
        propertyId?.let { ids.add(it) }
        allUnitIds.forEach { uid -> unitsById[uid]?.propertyId?.let { ids.add(it) } }
        return ids
    }

    val vatMode: TenantVatMode
        get() {
            val tokens = linkedUnitIdsJoined.split(",").map { it.trim() }.filter { it.isNotEmpty() }
            return when {
                tokens.any { it == VAT_OFF_MARKER } -> TenantVatMode.DISABLED
                tokens.any { it == VAT_ON_MARKER || it.startsWith("$VAT_ON_MARKER:") } -> TenantVatMode.ENABLED
                else -> TenantVatMode.INHERIT
            }
        }

    val isVatEnabled: Boolean
        get() = vatMode == TenantVatMode.ENABLED

    val isVatExplicitlyDisabled: Boolean
        get() = vatMode == TenantVatMode.DISABLED

    val customVatRatePercent: Double?
        get() {
            val token = linkedUnitIdsJoined
                .split(",")
                .map { it.trim() }
                .firstOrNull { it.startsWith("$VAT_ON_MARKER:") }
                ?: return null
            return token.removePrefix("$VAT_ON_MARKER:")
                .toDoubleOrNull()
                ?.takeIf { it > 0.0 && it <= 100.0 }
        }

    fun effectiveVatRatePercent(companyTaxRatePercent: Double): Double = when (vatMode) {
        TenantVatMode.DISABLED -> 0.0
        TenantVatMode.ENABLED -> customVatRatePercent ?: companyTaxRatePercent.takeIf { it > 0.0 } ?: 15.0
        TenantVatMode.INHERIT -> companyTaxRatePercent.coerceIn(0.0, 100.0)
    }

    companion object {
        private const val VAT_ON_MARKER = "VAT:ON"
        private const val VAT_OFF_MARKER = "VAT:OFF"

        fun encodeLinkedUnitIds(
            unitIds: List<Long>,
            vatMode: TenantVatMode = TenantVatMode.INHERIT,
            vatRatePercent: Double? = null
        ): String {
            val tokens = unitIds.distinct().map { it.toString() }.toMutableList()
            when (vatMode) {
                TenantVatMode.ENABLED -> {
                    val cleanRate = vatRatePercent?.takeIf { it > 0.0 && it <= 100.0 }
                    if (cleanRate != null) {
                        val rateText = if (cleanRate % 1.0 == 0.0) cleanRate.toInt().toString() else cleanRate.toString()
                        tokens.add("$VAT_ON_MARKER:$rateText")
                    } else {
                        tokens.add(VAT_ON_MARKER)
                    }
                }
                TenantVatMode.DISABLED -> tokens.add(VAT_OFF_MARKER)
                TenantVatMode.INHERIT -> Unit
            }
            return tokens.joinToString(",")
        }
    }
}

fun buildActiveTenantByUnitMap(tenants: List<TenantEntity>): Map<Long, TenantEntity> {
    val map = LinkedHashMap<Long, TenantEntity>()
    tenants.asSequence().filter { it.isActive }.forEach { tenant ->
        tenant.allUnitIds.forEach { uid ->
            map.putIfAbsent(uid, tenant)
        }
    }
    return map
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
    val isManuallyEdited: Boolean = false,
    val scheduleId: Long? = null,
    val installmentId: Long? = null,
    val installmentCode: String = "",
    val issuedByName: String = ""
) {
    val categoryEnum: PaymentCategory
        get() = PaymentCategory.entries.find { it.name == category } ?: PaymentCategory.RENT
    val statusEnum: PaymentStatus
        get() = PaymentStatus.entries.find { it.name == status } ?: PaymentStatus.PAID
    val isUnpaidOpen: Boolean
        get() = statusEnum.isUnpaidOpen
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
        get() = DelimitedPathCodec.decodePaths(photoPathsJoined, pipeSingleSeparator = true)

    val videoPaths: List<String>
        get() = DelimitedPathCodec.decodePaths(videoPath, pipeSingleSeparator = true)

    val orderedMediaPaths: List<String>
        get() {
            val explicit = DelimitedPathCodec.decodePaths(orderedMediaPathsJoined, pipeSingleSeparator = true)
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

@Entity(
    tableName = "contact_export_templates",
    indices = [Index(value = ["isDefault"])]
)
data class ContactExportTemplateEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val namePattern: String,
    val companyPattern: String,
    val notesPattern: String,
    val phonePattern: String,
    val isDefault: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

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

    val tenantTypeEnum: TenantType
        get() = if (desiredUnitIdsJoined.split(",").any { it.trim() == COMPANY_TYPE_MARKER }) {
            TenantType.COMPANY
        } else {
            TenantType.INDIVIDUAL
        }

    val isCompany: Boolean
        get() = tenantTypeEnum == TenantType.COMPANY

    val extraPhones: List<String>
        get() = LeadAndTenantDedupHelper.decodeExtraPhones(secondaryPhone)

    val allPhones: List<String>
        get() = (listOf(primaryPhone.trim()) + extraPhones)
            .filter { it.isNotBlank() }
            .distinctBy { LeadAndTenantDedupHelper.normalizePhoneKey(it).ifBlank { it } }

    val isApproved: Boolean
        get() = statusEnum == LeadStatus.APPROVED || convertedTenantId != null

    companion object {
        private const val COMPANY_TYPE_MARKER = "TYPE:COMPANY"

        fun encodeDesiredUnitsAndType(
            unitIds: List<Long>,
            tenantType: TenantType = TenantType.INDIVIDUAL
        ): String {
            val tokens = unitIds.distinct().map { it.toString() }.toMutableList()
            if (tenantType == TenantType.COMPANY) {
                tokens.add(COMPANY_TYPE_MARKER)
            }
            return tokens.joinToString(",")
        }
    }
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

    fun mergeExtraPhones(phones: List<String>): List<String> =
        phones
            .flatMap { it.split("||") }
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { normalizePhoneKey(it).ifBlank { it } }

    fun encodeExtraPhones(phones: List<String>): String =
        mergeExtraPhones(phones).joinToString("||")

    fun decodeExtraPhones(rawJoined: String, legacySecondary: String = ""): List<String> =
        mergeExtraPhones(listOf(legacySecondary, rawJoined))

    fun isValidCommercialRegNumber(raw: String): Boolean {
        val trimmed = normalizeDigits(raw).trim()
        if (trimmed.isBlank()) return true
        return trimmed.all { it.isDigit() } && trimmed.length == 10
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
        languageCode: String = "ar",
        additionalPhones: List<String> = emptyList()
    ): Pair<MarketingLeadEntity, String>? {
        val isEn = languageCode == "en"
        val phoneKeys = (listOf(primaryPhone) + mergeExtraPhones(listOf(secondaryPhone) + additionalPhones))
            .map { normalizePhoneKey(it) }
            .filter { it.isNotBlank() }
            .toSet()
        val idKey = normalizeNationalIdKey(nationalIdNumber)

        for (other in existingLeads) {
            if (other.id == excludeLeadId) continue
            val otherPhones = other.allPhones
                .map { normalizePhoneKey(it) }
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
        languageCode: String = "ar",
        additionalPhones: List<String> = emptyList()
    ): Pair<TenantEntity, String>? {
        val isEn = languageCode == "en"
        val phoneKeys = (listOf(primaryPhone) + mergeExtraPhones(listOf(secondaryPhone) + additionalPhones))
            .map { normalizePhoneKey(it) }
            .filter { it.isNotBlank() }
            .toSet()
        val idKey = normalizeNationalIdKey(nationalIdNumber)

        for (other in existingTenants) {
            if (other.id == excludeTenantId) continue
            val otherPhones = other.allPhones
                .map { normalizePhoneKey(it) }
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
    val createdAt: Long = System.currentTimeMillis(),
    val personName: String = ""
) {
    val roleEnum: UnitPersonRole
        get() = UnitPersonRole.fromKey(role)

    val allOverridePhones: List<String>
        get() = LeadAndTenantDedupHelper.decodeExtraPhones(phoneOverride)

    val primaryPhoneOverride: String
        get() = allOverridePhones.firstOrNull().orEmpty()

    val extraPhoneOverrides: List<String>
        get() = allOverridePhones.drop(1)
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
    val planSequence: Int = 0,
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

enum class LegalActionType(val arabicLabel: String, val englishLabel: String) {
    WARNING_NOTICE("إنذار / إشعار رسمي", "Formal Notice / Warning"),
    FINANCIAL_CLAIM("مطالبة مالية", "Financial Claim"),
    ENFORCEMENT_REQUEST("طلب تنفيذ (إيجار متأخر)", "Enforcement Petition"),
    EVICTION_PROCEDURE("إجراء إخلاء", "Eviction Procedure"),
    LAWSUIT("دعوى قضائية", "Lawsuit / Litigation"),
    SETTLEMENT("تسوية / جدولة ودية", "Settlement / Agreement"),
    OTHER("إجراء قانوني آخر", "Other Legal Procedure")
}

enum class LegalActionStatus(
    val arabicLabel: String,
    val englishLabel: String,
    val isClosedState: Boolean
) {
    OPEN("مفتوح / قيد الإعداد", "Open / Drafting", false),
    NOTICE_SENT("تم إرسال الإنذار", "Notice Sent", false),
    SUBMITTED("تم الرفع للجهة المختصة", "Submitted to Authority", false),
    IN_PROGRESS("قيد النظر والمتابعة", "In Progress / Active", false),
    ENFORCEMENT_ACTIVE("قيد التنفيذ الجبري", "Under Enforcement", false),
    SETTLEMENT_AGREED("تم الاتفاق على تسوية", "Settlement Agreed", false),
    RESOLVED_CLOSED("منتهي ومغلق", "Resolved & Closed", true),
    CANCELLED("ملغي", "Cancelled", true)
}

enum class LegalEventType(val arabicLabel: String, val englishLabel: String) {
    CREATED("فتح الإجراء", "Procedure Opened"),
    STAGE_UPDATE("تحديث المرحلة / الحالة", "Stage / Status Update"),
    HEARING_OR_SESSION("جلسة / موعد مراجعة", "Hearing / Review"),
    NOTICE_SERVED("تبليغ / إرسال إشعار", "Notice Served"),
    PAYMENT_LINKED("ربط / سداد مستحق", "Dues Linked / Collected"),
    DOCUMENT_ADDED("إرفاق مستند", "Document Attached"),
    RULING_OR_DECISION("صدور قرار / سند تنفيذي", "Decision / Writ Issued"),
    SETTLEMENT_RECORDED("توثيق تسوية", "Settlement Recorded"),
    CLOSED("إغلاق الملف", "File Closed")
}

@Entity(
    tableName = "legal_actions",
    foreignKeys = [
        ForeignKey(
            entity = TenantEntity::class,
            parentColumns = ["id"],
            childColumns = ["tenantId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("tenantId"),
        Index("propertyId"),
        Index("unitId"),
        Index("status"),
        Index("actionDateMillis")
    ]
)
data class LegalActionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val tenantId: Long,
    val propertyId: Long? = null,
    val unitId: Long? = null,
    val leaseGroupId: Long? = null,
    val ejarContractNumberSnapshot: String = "",
    val unitNumberSnapshot: String = "",
    val propertyNameSnapshot: String = "",
    val actionType: String = LegalActionType.WARNING_NOTICE.name,
    val title: String = "",
    val caseOrRequestNumber: String = "",
    val authorityName: String = "",
    val financialPeriodLabel: String = "",
    val periodStartMillis: Long? = null,
    val periodEndMillis: Long? = null,
    val claimedAmount: Double = 0.0,
    val linkedInstallmentIdsJoined: String = "",
    val linkedPaymentIdsJoined: String = "",
    val status: String = LegalActionStatus.OPEN.name,
    val actionDateMillis: Long = System.currentTimeMillis(),
    val nextFollowUpDateMillis: Long? = null,
    val closedAtMillis: Long? = null,
    val notes: String = "",
    val attachmentsJoined: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    val actionTypeEnum: LegalActionType
        get() = LegalActionType.entries.find { it.name == actionType } ?: LegalActionType.WARNING_NOTICE

    val statusEnum: LegalActionStatus
        get() = LegalActionStatus.entries.find { it.name == status } ?: LegalActionStatus.OPEN

    val isClosed: Boolean
        get() = statusEnum.isClosedState

    val linkedInstallmentIds: List<Long>
        get() = linkedInstallmentIdsJoined
            .split(",")
            .mapNotNull { it.trim().toLongOrNull() }
            .distinct()

    val linkedPaymentIds: List<Long>
        get() = linkedPaymentIdsJoined
            .split(",")
            .mapNotNull { it.trim().toLongOrNull() }
            .distinct()

    val attachmentsList: List<Pair<String, String>>
        get() = DelimitedPathCodec.decodePathMimePairs(attachmentsJoined)
}

@Entity(
    tableName = "legal_action_events",
    foreignKeys = [
        ForeignKey(
            entity = LegalActionEntity::class,
            parentColumns = ["id"],
            childColumns = ["legalActionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("legalActionId"),
        Index("tenantId"),
        Index("eventDateMillis")
    ]
)
data class LegalActionEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val legalActionId: Long,
    val tenantId: Long,
    val eventType: String = LegalEventType.STAGE_UPDATE.name,
    val eventTitle: String,
    val stageStatus: String = LegalActionStatus.OPEN.name,
    val resultSummary: String = "",
    val eventDateMillis: Long = System.currentTimeMillis(),
    val nextFollowUpDateMillis: Long? = null,
    val notes: String = "",
    val attachmentsJoined: String = "",
    val createdAt: Long = System.currentTimeMillis()
) {
    val eventTypeEnum: LegalEventType
        get() = LegalEventType.entries.find { it.name == eventType } ?: LegalEventType.STAGE_UPDATE

    val stageStatusEnum: LegalActionStatus
        get() = LegalActionStatus.entries.find { it.name == stageStatus } ?: LegalActionStatus.OPEN

    val attachmentsList: List<Pair<String, String>>
        get() = DelimitedPathCodec.decodePathMimePairs(attachmentsJoined)
}

data class LegalLinkedDuesSummary(
    val linkedInstallmentsCount: Int,
    val linkedPaymentsCount: Int,
    val totalLinkedOriginalAmount: Double,
    val totalLinkedCollectedAmount: Double,
    val totalLinkedRemainingAmount: Double
)

fun computeLegalLinkedDuesSummary(
    action: LegalActionEntity,
    allInstallments: List<ScheduledInstallmentEntity>,
    allPayments: List<PaymentEntity>
): LegalLinkedDuesSummary {
    val instIdSet = action.linkedInstallmentIds.toSet()
    val payIdSet = action.linkedPaymentIds.toSet()
    val matchedInstallments = if (instIdSet.isEmpty()) emptyList() else {
        allInstallments.filter { it.id in instIdSet && it.status != "CANCELLED" }
    }
    val legacyPayIdsCoveredByInstallments = matchedInstallments.mapNotNull { it.legacyPaymentId }.toSet()
    val matchedPayments = if (payIdSet.isEmpty()) emptyList() else {
        allPayments.filter {
            it.id in payIdSet &&
                it.id !in legacyPayIdsCoveredByInstallments &&
                it.statusEnum != PaymentStatus.REVERSED
        }
    }

    val instOriginal = matchedInstallments.sumOf { it.expectedHalalas / 100.0 }
    val instCollected = matchedInstallments.sumOf { it.collectedHalalas / 100.0 }
    val payOriginal = matchedPayments.sumOf { it.amount }
    val payCollected = matchedPayments.filter { it.statusEnum == PaymentStatus.PAID }.sumOf { it.amount }

    val totalOriginal = instOriginal + payOriginal
    val totalCollected = (instCollected + payCollected).coerceAtMost(totalOriginal)
    val totalRemaining = (totalOriginal - totalCollected).coerceAtLeast(0.0)

    return LegalLinkedDuesSummary(
        linkedInstallmentsCount = matchedInstallments.size,
        linkedPaymentsCount = matchedPayments.size + matchedInstallments.count { it.legacyPaymentId in payIdSet },
        totalLinkedOriginalAmount = totalOriginal,
        totalLinkedCollectedAmount = totalCollected,
        totalLinkedRemainingAmount = totalRemaining
    )
}

@Entity(
    tableName = "managed_files",
    indices = [
        Index(value = ["filePath"], unique = true),
        Index(value = ["originalSha256"]),
        Index(value = ["currentSha256"])
    ]
)
data class ManagedFileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val filePath: String,
    val thumbnailPath: String = "",
    val originalSha256: String,
    val currentSha256: String,
    val mimeType: String = "application/octet-stream",
    val fileCategory: String = "OTHER",
    val originalSizeBytes: Long = 0L,
    val optimizedSizeBytes: Long = 0L,
    val isOptimized: Boolean = false,
    val isCompressedBeforeEncrypt: Boolean = false,
    val isEncryptedAtRest: Boolean = false,
    val duplicateHitCount: Int = 0,
    val deduplicatedSavedBytes: Long = 0L,
    val lastError: String = "",
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    val savedBytes: Long
        get() = (originalSizeBytes - optimizedSizeBytes).coerceAtLeast(0L)
}
