package com.example.domain.contacts

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.ContactsContract
import com.example.data.local.ContactExportTemplateEntity
import com.example.data.local.PaymentScheduleEntity
import com.example.data.local.PersonUnitRoleEntity
import com.example.data.local.PropertyEntity
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.domain.payments.RiyadhDate
import com.example.utils.Formatters

enum class ContactTemplateVariable(
    val key: String,
    val labelAr: String,
    val labelEn: String
) {
    UNIT_NO("unit_no", "رقم الوحدة", "Unit No."),
    NEIGHBORHOOD("neighborhood", "الحي", "Neighborhood"),
    BUILDING_NAME("building_name", "اسم المبنى", "Building Name"),
    RENT_AMOUNT("rent_amount", "قيمة الإيجار", "Rent Amount"),
    START_DATE_SHORT("start_date_short", "بداية العقد", "Lease Start"),
    TENANT_NAME("tenant_name", "اسم المستأجر", "Tenant Name"),
    PHONE("phone", "الجوال", "Phone");

    val token: String
        get() = "{$key}"

    fun localizedLabel(lang: String): String = if (lang == "en") labelEn else labelAr

    companion object {
        fun fromKey(rawKey: String): ContactTemplateVariable? =
            entries.find { it.key == rawKey.trim() }
    }
}

enum class ContactPatternField(val labelAr: String, val labelEn: String) {
    NAME("الاسم (Name)", "Name"),
    COMPANY("الشركة / المبنى (Company)", "Company"),
    PHONE("الهاتف (Phone)", "Phone"),
    NOTES("الملاحظات (Notes)", "Notes");

    fun localizedLabel(lang: String): String = if (lang == "en") labelEn else labelAr
}

data class ContactExportContextOption(
    val id: String,
    val tenantId: Long,
    val unitId: Long?,
    val propertyId: Long?,
    val scheduleId: Long?,
    val displayLabelAr: String,
    val displayLabelEn: String,
    val tenantName: String,
    val phone: String,
    val unitNo: String,
    val buildingName: String,
    val neighborhood: String,
    val rentAmount: String,
    val startDateShort: String,
    val hasFormalContract: Boolean,
    val hasMissingStartDate: Boolean,
    val hasMissingPhone: Boolean,
    val hasMissingBuildingName: Boolean,
    val hasMissingNeighborhood: Boolean
) {
    fun localizedDisplayLabel(lang: String): String =
        if (lang == "en") displayLabelEn else displayLabelAr

    fun toVariableMap(): Map<ContactTemplateVariable, String> = mapOf(
        ContactTemplateVariable.UNIT_NO to unitNo,
        ContactTemplateVariable.NEIGHBORHOOD to neighborhood,
        ContactTemplateVariable.BUILDING_NAME to buildingName,
        ContactTemplateVariable.RENT_AMOUNT to rentAmount,
        ContactTemplateVariable.START_DATE_SHORT to startDateShort,
        ContactTemplateVariable.TENANT_NAME to tenantName,
        ContactTemplateVariable.PHONE to phone
    )
}

data class TenantContactExportResolution(
    val options: List<ContactExportContextOption>,
    val hasMultipleUnits: Boolean,
    val hasMultipleContracts: Boolean,
    val requiresExplicitSelection: Boolean,
    val defaultSelectedOption: ContactExportContextOption,
    val personRolesCount: Int
)

data class ContactPatternRenderResult(
    val renderedText: String,
    val unknownPlaceholders: List<String>
)

data class RenderedContactExport(
    val name: String,
    val company: String,
    val notes: String,
    val phone: String,
    val unknownPlaceholders: List<String>
)

object ContactExportEngine {

    private val PLACEHOLDER_REGEX = Regex("\\{([^{}]+)\\}")
    private const val EMPTY_SENTINEL = '\u0000'
    private val LEADING_EMPTY_SEP_REGEX = Regex("^[ \\t]*\\u0000(?:[ \\t]*[-|][ \\t]*)+")
    private val TRAILING_EMPTY_SEP_REGEX = Regex("(?:[ \\t]*[-|][ \\t]*)+\\u0000[ \\t]*$")
    private val SANDWICH_EMPTY_SEP_REGEX = Regex("([ \\t]*[-|][ \\t]*)\\u0000(?:[ \\t]*[-|][ \\t]*)+")
    private val MULTI_HORIZONTAL_SPACE_REGEX = Regex("[ \\t]{2,}")

    fun formatStartDateShort(leaseStartMillis: Long?): String {
        if (leaseStartMillis == null || leaseStartMillis <= 0L) return ""
        val date = RiyadhDate.fromEpochMillis(leaseStartMillis)
        val yy = ((date.year % 100) + 100) % 100
        return buildString(8) {
            append(yy.toString().padStart(2, '0'))
            append('-')
            append(date.month.toString().padStart(2, '0'))
            append('-')
            append(date.dayOfMonth.toString().padStart(2, '0'))
        }
    }

    fun extractNeighborhood(property: PropertyEntity?): String {
        if (property == null) return ""
        val directDistrict = property.district.trim()
        if (directDistrict.isNotBlank()) return directDistrict
        return PropertyEntity.splitLocation(property.location).second.trim()
    }

    fun findUnknownPlaceholders(vararg patterns: String): List<String> {
        val found = linkedSetOf<String>()
        for (pattern in patterns) {
            PLACEHOLDER_REGEX.findAll(pattern).forEach { match ->
                val rawKey = match.groupValues[1]
                if (ContactTemplateVariable.fromKey(rawKey) == null) {
                    found.add(match.value)
                }
            }
        }
        return found.toList()
    }

    fun renderPattern(
        pattern: String,
        values: Map<ContactTemplateVariable, String>
    ): ContactPatternRenderResult {
        if (pattern.isEmpty()) {
            return ContactPatternRenderResult(renderedText = "", unknownPlaceholders = emptyList())
        }
        val unknown = linkedSetOf<String>()
        val rawLines = pattern.replace("\r\n", "\n").split('\n')
        val outputLines = mutableListOf<String>()
        val lineHadPlaceholder = mutableListOf<Boolean>()

        for (rawLine in rawLines) {
            var hadAnyPlaceholder = false
            var hadNonEmptyPlaceholder = false
            val replaced = PLACEHOLDER_REGEX.replace(rawLine) { match ->
                hadAnyPlaceholder = true
                val rawKey = match.groupValues[1]
                val variable = ContactTemplateVariable.fromKey(rawKey)
                if (variable == null) {
                    unknown.add(match.value)
                    hadNonEmptyPlaceholder = true
                    match.value
                } else {
                    val v = values[variable]?.trim().orEmpty()
                    if (v.isEmpty()) {
                        EMPTY_SENTINEL.toString()
                    } else {
                        hadNonEmptyPlaceholder = true
                        v
                    }
                }
            }

            var cleaned = replaced
            if (cleaned.indexOf(EMPTY_SENTINEL) >= 0) {
                var safety = 0
                while (safety++ < 16) {
                    var changed = false
                    val step1 = LEADING_EMPTY_SEP_REGEX.replace(cleaned, "")
                    if (step1 != cleaned) {
                        cleaned = step1
                        changed = true
                    }
                    val step2 = TRAILING_EMPTY_SEP_REGEX.replace(cleaned, "")
                    if (step2 != cleaned) {
                        cleaned = step2
                        changed = true
                    }
                    val step3 = SANDWICH_EMPTY_SEP_REGEX.replace(cleaned, "$1")
                    if (step3 != cleaned) {
                        cleaned = step3
                        changed = true
                    }
                    if (!changed) break
                }
                cleaned = cleaned.replace(EMPTY_SENTINEL.toString(), "")
            }

            cleaned = MULTI_HORIZONTAL_SPACE_REGEX.replace(cleaned, " ").trim()

            // Drop lines that collapsed to empty or label-only (e.g. "الإيجار:") when all placeholders on that line were empty
            if (hadAnyPlaceholder && !hadNonEmptyPlaceholder &&
                (cleaned.isEmpty() || cleaned.endsWith(":") || cleaned.endsWith("："))
            ) {
                continue
            }
            outputLines.add(cleaned)
            lineHadPlaceholder.add(hadAnyPlaceholder)
        }

        // Trim leading/trailing empty lines and collapse consecutive blank lines
        val collapsedLines = mutableListOf<String>()
        for (line in outputLines) {
            if (line.isEmpty()) {
                if (collapsedLines.isNotEmpty() && collapsedLines.last().isNotEmpty()) {
                    collapsedLines.add("")
                }
            } else {
                collapsedLines.add(line)
            }
        }
        while (collapsedLines.isNotEmpty() && collapsedLines.last().isEmpty()) {
            collapsedLines.removeAt(collapsedLines.lastIndex)
        }

        return ContactPatternRenderResult(
            renderedText = collapsedLines.joinToString("\n"),
            unknownPlaceholders = unknown.toList()
        )
    }

    fun renderTemplate(
        template: ContactExportTemplateEntity,
        contextOption: ContactExportContextOption
    ): RenderedContactExport {
        val values = contextOption.toVariableMap()
        val nameRes = renderPattern(template.namePattern, values)
        val companyRes = renderPattern(template.companyPattern, values)
        val notesRes = renderPattern(template.notesPattern, values)
        val phoneRes = renderPattern(template.phonePattern, values)
        val allUnknown = (nameRes.unknownPlaceholders +
            companyRes.unknownPlaceholders +
            notesRes.unknownPlaceholders +
            phoneRes.unknownPlaceholders).distinct()
        return RenderedContactExport(
            name = nameRes.renderedText,
            company = companyRes.renderedText,
            notes = notesRes.renderedText,
            phone = phoneRes.renderedText,
            unknownPlaceholders = allUnknown
        )
    }

    fun resolveTenantContexts(
        tenant: TenantEntity,
        properties: List<PropertyEntity>,
        units: List<UnitEntity>,
        paymentSchedules: List<PaymentScheduleEntity>,
        personUnitRoles: List<PersonUnitRoleEntity> = emptyList(),
        currencySymbol: String
    ): TenantContactExportResolution {
        val propById = properties.associateBy { it.id }
        val unitById = units.associateBy { it.id }
        val linkedUnits = tenant.allUnitIds.mapNotNull { unitById[it] }
        val allTenantSchedules = paymentSchedules.filter { it.tenantId == tenant.id }
        val activeSchedules = allTenantSchedules.filter { it.isActive }
        val formalSchedules = (if (activeSchedules.isNotEmpty()) activeSchedules else allTenantSchedules)
            .sortedBy { it.planSequence }
        val tenantRolesCount = personUnitRoles.count { it.tenantId == tenant.id }

        val phoneValue = tenant.primaryPhone.trim().ifBlank {
            tenant.allPhones.firstOrNull()?.trim().orEmpty()
        }

        fun buildOption(
            optionId: String,
            unit: UnitEntity?,
            schedule: PaymentScheduleEntity?,
            fallbackPropertyId: Long?
        ): ContactExportContextOption {
            val resolvedPropId = schedule?.propertyId ?: unit?.propertyId ?: fallbackPropertyId
            val property = resolvedPropId?.let { propById[it] }
            val unitNo = unit?.unitNumber?.trim().orEmpty()
            val buildingName = property?.name?.trim().orEmpty()
            val neighborhood = extractNeighborhood(property)

            val hasFormalContract = schedule != null ||
                tenant.leaseStartMillis > 0L ||
                tenant.leaseEndMillis > 0L ||
                tenant.ejarContractNumber.isNotBlank() ||
                tenant.rentAmount > 0.0

            val contractStartMillis: Long? = when {
                schedule != null -> schedule.leaseStartMillis.takeIf { it > 0L }
                hasFormalContract -> tenant.leaseStartMillis.takeIf { it > 0L }
                else -> null
            }
            val startDateShort = formatStartDateShort(contractStartMillis)

            val effectiveRent = when {
                schedule != null && schedule.baseAmountHalalas > 0L -> schedule.baseAmountHalalas / 100.0
                hasFormalContract && tenant.rentAmount > 0.0 -> tenant.rentAmount
                else -> null
            }
            val rentFormatted = if (effectiveRent != null && effectiveRent > 0.0) {
                Formatters.formatAmount(effectiveRent, currencySymbol)
            } else {
                ""
            }

            val unitDescAr = if (unitNo.isNotBlank()) "وحدة $unitNo" else "بدون وحدة"
            val unitDescEn = if (unitNo.isNotBlank()) "Unit $unitNo" else "No Unit"
            val propDesc = buildingName.ifBlank { "" }
            val startDescAr = if (startDateShort.isNotBlank()) "بداية $startDateShort" else if (hasFormalContract) "بدون تاريخ بداية" else "بدون عقد"
            val startDescEn = if (startDateShort.isNotBlank()) "Start $startDateShort" else if (hasFormalContract) "No start date" else "No contract"
            val displayAr = listOf(propDesc, unitDescAr, startDescAr).filter { it.isNotBlank() }.joinToString(" • ")
            val displayEn = listOf(propDesc, unitDescEn, startDescEn).filter { it.isNotBlank() }.joinToString(" • ")

            return ContactExportContextOption(
                id = optionId,
                tenantId = tenant.id,
                unitId = unit?.id,
                propertyId = property?.id,
                scheduleId = schedule?.id,
                displayLabelAr = displayAr,
                displayLabelEn = displayEn,
                tenantName = tenant.fullName.trim(),
                phone = phoneValue,
                unitNo = unitNo,
                buildingName = buildingName,
                neighborhood = neighborhood,
                rentAmount = rentFormatted,
                startDateShort = startDateShort,
                hasFormalContract = hasFormalContract,
                hasMissingStartDate = hasFormalContract && startDateShort.isBlank(),
                hasMissingPhone = phoneValue.isBlank(),
                hasMissingBuildingName = buildingName.isBlank(),
                hasMissingNeighborhood = neighborhood.isBlank()
            )
        }

        val options = when {
            formalSchedules.size > 1 -> {
                formalSchedules.mapIndexed { idx, sch ->
                    val matchedUnit = sch.unitId?.let { unitById[it] } ?: linkedUnits.firstOrNull()
                    buildOption(
                        optionId = "sch_${sch.id}_$idx",
                        unit = matchedUnit,
                        schedule = sch,
                        fallbackPropertyId = tenant.propertyId
                    )
                }
            }
            linkedUnits.size > 1 -> {
                val singleSchedule = formalSchedules.firstOrNull()
                linkedUnits.map { u ->
                    buildOption(
                        optionId = "unit_${u.id}",
                        unit = u,
                        schedule = if (singleSchedule?.unitId == null || singleSchedule.unitId == u.id) singleSchedule else null,
                        fallbackPropertyId = u.propertyId
                    )
                }
            }
            else -> {
                val singleSchedule = formalSchedules.firstOrNull()
                val singleUnit = singleSchedule?.unitId?.let { unitById[it] } ?: linkedUnits.firstOrNull()
                listOf(
                    buildOption(
                        optionId = "primary_${tenant.id}",
                        unit = singleUnit,
                        schedule = singleSchedule,
                        fallbackPropertyId = tenant.propertyId
                    )
                )
            }
        }

        return TenantContactExportResolution(
            options = options,
            hasMultipleUnits = linkedUnits.size > 1,
            hasMultipleContracts = formalSchedules.size > 1,
            requiresExplicitSelection = options.size > 1,
            defaultSelectedOption = options.first(),
            personRolesCount = tenantRolesCount
        )
    }

    fun sampleContext(
        languageCode: String = "ar",
        currencySymbol: String = "ر.س"
    ): ContactExportContextOption {
        val isEn = languageCode == "en"
        return ContactExportContextOption(
            id = "sample_preview",
            tenantId = 0L,
            unitId = 0L,
            propertyId = 0L,
            scheduleId = null,
            displayLabelAr = "برج النخيل • وحدة 101",
            displayLabelEn = "Palm Tower • Unit 101",
            tenantName = if (isEn) "Ahmed Al-Harbi" else "أحمد الحربي",
            phone = "0501234567",
            unitNo = "101",
            buildingName = if (isEn) "Palm Tower" else "برج النخيل",
            neighborhood = if (isEn) "Al Malqa" else "الملقا",
            rentAmount = Formatters.formatAmount(3500.0, currencySymbol),
            startDateShort = "26-03-09",
            hasFormalContract = true,
            hasMissingStartDate = false,
            hasMissingPhone = false,
            hasMissingBuildingName = false,
            hasMissingNeighborhood = false
        )
    }
}

object ContactExportIntentBuilder {

    fun buildInsertContactIntent(rendered: RenderedContactExport): Intent {
        return Intent(ContactsContract.Intents.Insert.ACTION).apply {
            setDataAndType(
                ContactsContract.Contacts.CONTENT_URI,
                ContactsContract.Contacts.CONTENT_TYPE
            )
            if (rendered.name.isNotBlank()) {
                putExtra(ContactsContract.Intents.Insert.NAME, rendered.name)
            }
            if (rendered.company.isNotBlank()) {
                putExtra(ContactsContract.Intents.Insert.COMPANY, rendered.company)
            }
            if (rendered.notes.isNotBlank()) {
                putExtra(ContactsContract.Intents.Insert.NOTES, rendered.notes)
            }
            if (rendered.phone.isNotBlank()) {
                putExtra(ContactsContract.Intents.Insert.PHONE, rendered.phone)
                putExtra(
                    ContactsContract.Intents.Insert.PHONE_TYPE,
                    ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE
                )
            }
        }
    }

    fun launchInsertContact(
        context: Context,
        rendered: RenderedContactExport
    ): Boolean {
        val intent = buildInsertContactIntent(rendered)
        return try {
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }
}
