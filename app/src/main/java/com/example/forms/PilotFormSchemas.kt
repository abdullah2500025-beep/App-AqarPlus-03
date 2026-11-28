package com.example.forms

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apartment
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.DoorFront
import androidx.compose.material.icons.rounded.Engineering
import androidx.compose.material.icons.rounded.HomeWork
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MeetingRoom
import androidx.compose.material.icons.rounded.Notes
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.ui.text.input.ImeAction
import com.example.data.local.ExpenseCategory
import com.example.data.local.ExpenseEntity
import com.example.data.local.ExpenseStatus
import com.example.data.local.PropertyCardColor
import com.example.data.local.PropertyEntity
import com.example.data.local.PropertyType
import com.example.data.local.RentBasis
import com.example.data.local.UnitEntity
import com.example.data.local.UnitNumberingStyle
import com.example.localization.localizedLabel
import com.example.ui.theme.SaudiRiyalFontSupport

object ExpenseFormSchemaFactory {

    const val KEY_TITLE = "title"
    const val KEY_CATEGORY = "category"
    const val KEY_PROPERTY_ID = "propertyId"
    const val KEY_UNIT_ID = "unitId"
    const val KEY_AMOUNT = "amount"
    const val KEY_DATE_MILLIS = "dateMillis"
    const val KEY_VENDOR = "vendorName"
    const val KEY_STATUS = "status"
    const val KEY_NOTES = "notes"

    fun createSchema(
        hasProperties: Boolean,
        units: List<UnitEntity>,
        currencySymbol: String = SaudiRiyalFontSupport.FALLBACK_SYMBOL
    ): FormSchema {
        val categoryOptions = ExpenseCategory.entries.map {
            FormOption(id = it.name, labelAr = it.localizedLabel("ar"), labelEn = it.localizedLabel("en"))
        }
        val statusOptions = ExpenseStatus.entries.map {
            FormOption(id = it.name, labelAr = it.localizedLabel("ar"), labelEn = it.localizedLabel("en"))
        }
        val unitsByProperty = units.groupBy { it.propertyId }

        return FormSchema(
            id = "expense_form",
            formType = FormType.EXPENSE,
            titleAr = "تسجيل صيانة أو مصروف جديد",
            titleEn = "Record Maintenance / Expense",
            editTitleAr = "تعديل سجل المصروف",
            editTitleEn = "Edit Expense Record",
            submitLabelAr = "حفظ الصيانة / المصروف",
            submitLabelEn = "Save Maintenance / Expense",
            editSubmitLabelAr = "تحديث المصروف",
            editSubmitLabelEn = "Update Expense",
            submitTestTag = "save_expense_button",
            sections = listOf(FormSectionSchema(id = "default")),
            fields = listOf(
                FormFieldSchema(
                    key = KEY_TITLE,
                    type = FormFieldType.TEXT,
                    labelAr = "عنوان الصيانة / المصروف",
                    labelEn = "Maintenance / Expense Title",
                    placeholderAr = "مثال: صيانة مكيف أو فاتورة كهرباء",
                    placeholderEn = "e.g. AC Repair or Electricity Bill",
                    required = true,
                    leadingIcon = Icons.Rounded.Build,
                    testTag = "expense_title_input",
                    validationRules = listOf(
                        ValidationRule.Required(
                            messageAr = "يرجى إدخال العنوان والمبلغ الصحيح",
                            messageEn = "Please enter a title and valid amount"
                        )
                    )
                ),
                FormFieldSchema(
                    key = KEY_CATEGORY,
                    type = FormFieldType.DROPDOWN,
                    labelAr = "التصنيف",
                    labelEn = "Category",
                    leadingIcon = Icons.Rounded.Category,
                    options = categoryOptions
                ),
                FormFieldSchema(
                    key = KEY_PROPERTY_ID,
                    type = FormFieldType.SMART_ENTITY,
                    labelAr = "العقار المرتبط",
                    labelEn = "Linked Property",
                    placeholderAr = "عام على المحفظة",
                    placeholderEn = "Portfolio General",
                    leadingIcon = Icons.Rounded.Apartment,
                    visibilityRule = FieldRule.Predicate { hasProperties },
                    testTag = "expense_property_selector"
                ),
                FormFieldSchema(
                    key = KEY_UNIT_ID,
                    type = FormFieldType.SMART_ENTITY,
                    labelAr = "الوحدة (اختياري)",
                    labelEn = "Unit (Optional)",
                    placeholderAr = "كامل العقار / غير محدد",
                    placeholderEn = "Whole Property / Unspecified",
                    leadingIcon = Icons.Rounded.DoorFront,
                    visibilityRule = FieldRule.Predicate { snapshot ->
                        val pid = snapshot.longOrNull(KEY_PROPERTY_ID)
                        pid != null && !unitsByProperty[pid].isNullOrEmpty()
                    },
                    testTag = "expense_unit_selector"
                ),
                FormFieldSchema(
                    key = KEY_AMOUNT,
                    type = FormFieldType.MONEY,
                    labelAr = "المبلغ",
                    labelEn = "Amount",
                    placeholderAr = "500",
                    placeholderEn = "500",
                    required = true,
                    rowGroupId = "amount_date_row",
                    rowWeight = 1f,
                    currencySymbol = currencySymbol,
                    testTag = "expense_amount_input",
                    validationRules = listOf(
                        ValidationRule.Required(
                            messageAr = "يرجى إدخال العنوان والمبلغ الصحيح",
                            messageEn = "Please enter a title and valid amount"
                        ),
                        ValidationRule.PositiveDouble(
                            messageAr = "يرجى إدخال العنوان والمبلغ الصحيح",
                            messageEn = "Please enter a title and valid amount"
                        )
                    )
                ),
                FormFieldSchema(
                    key = KEY_DATE_MILLIS,
                    type = FormFieldType.DATE,
                    labelAr = "التاريخ",
                    labelEn = "Date",
                    rowGroupId = "amount_date_row",
                    rowWeight = 1f
                ),
                FormFieldSchema(
                    key = KEY_VENDOR,
                    type = FormFieldType.TEXT,
                    labelAr = "اسم الفني / المورد",
                    labelEn = "Technician / Vendor",
                    placeholderAr = "مثال: شركة الصيانة الحديثة",
                    placeholderEn = "e.g. Modern Maintenance Co.",
                    leadingIcon = Icons.Rounded.Engineering,
                    testTag = "expense_vendor_input"
                ),
                FormFieldSchema(
                    key = KEY_STATUS,
                    type = FormFieldType.SINGLE_CHOICE_CHIPS,
                    labelAr = "الحالة",
                    labelEn = "Status",
                    options = statusOptions,
                    testTag = "expense_status_chip"
                ),
                FormFieldSchema(
                    key = KEY_NOTES,
                    type = FormFieldType.TEXT,
                    labelAr = "ملاحظات",
                    labelEn = "Notes",
                    placeholderAr = "تفاصيل إضافية أو رقم الفاتورة",
                    placeholderEn = "Additional details or invoice number",
                    leadingIcon = Icons.Rounded.Notes,
                    imeActionOverride = ImeAction.Done,
                    testTag = "expense_notes_input"
                )
            )
        )
    }

    fun initialSnapshot(
        existing: ExpenseEntity?,
        preselectedUnitId: Long?,
        defaultCategory: ExpenseCategory,
        properties: List<PropertyEntity>,
        units: List<UnitEntity>
    ): FormDataSnapshot {
        val initialUnit = existing?.unitId?.let { uid -> units.find { it.id == uid } }
            ?: preselectedUnitId?.let { uid -> units.find { it.id == uid } }
        val explicitPropId = existing?.propertyId ?: initialUnit?.propertyId
        val initialProperty = when {
            explicitPropId != null -> properties.find { it.id == explicitPropId }
            existing != null -> null // Preserve explicit Portfolio General (null propertyId) on existing expenses
            else -> properties.firstOrNull()
        }

        return FormDataManager.createInitialSnapshot(
            KEY_TITLE to (existing?.title ?: ""),
            KEY_CATEGORY to (existing?.categoryEnum ?: defaultCategory).name,
            KEY_PROPERTY_ID to (initialProperty?.id?.toString() ?: ""),
            KEY_UNIT_ID to (initialUnit?.id?.toString() ?: ""),
            KEY_AMOUNT to (existing?.amount?.toString() ?: ""),
            KEY_DATE_MILLIS to (existing?.dateMillis ?: System.currentTimeMillis()),
            KEY_VENDOR to (existing?.vendorName ?: ""),
            KEY_STATUS to (existing?.statusEnum ?: ExpenseStatus.PAID).name,
            KEY_NOTES to (existing?.notes ?: "")
        )
    }

    fun toEntity(
        snapshot: FormDataSnapshot,
        existing: ExpenseEntity?,
        properties: List<PropertyEntity>,
        units: List<UnitEntity>
    ): ExpenseEntity {
        val pid = snapshot.longOrNull(KEY_PROPERTY_ID)
        val uid = snapshot.longOrNull(KEY_UNIT_ID)
        val prop = pid?.let { id -> properties.find { it.id == id } }
        val unit = uid?.let { id -> units.find { it.id == id } }
        val parsedAmount = snapshot.doubleOrNull(KEY_AMOUNT) ?: 0.0

        return ExpenseEntity(
            id = existing?.id ?: 0L,
            title = snapshot.trimmedString(KEY_TITLE),
            category = snapshot.string(KEY_CATEGORY, ExpenseCategory.MAINTENANCE.name),
            propertyId = prop?.id,
            propertyNameSnapshot = prop?.name ?: "",
            unitId = unit?.id,
            unitNumberSnapshot = unit?.unitNumber ?: "",
            amount = parsedAmount,
            dateMillis = snapshot.longOrNull(KEY_DATE_MILLIS) ?: System.currentTimeMillis(),
            vendorName = snapshot.trimmedString(KEY_VENDOR),
            status = snapshot.string(KEY_STATUS, ExpenseStatus.PAID.name),
            notes = snapshot.trimmedString(KEY_NOTES),
            createdAt = existing?.createdAt ?: System.currentTimeMillis(),
            sourceSystem = existing?.sourceSystem ?: "",
            sourceListId = existing?.sourceListId ?: "",
            sourceTaskId = existing?.sourceTaskId ?: "",
            sourceKey = existing?.sourceKey,
            sourceContentHash = existing?.sourceContentHash ?: "",
            lastSyncedAtMillis = existing?.lastSyncedAtMillis,
            isManuallyEdited = (existing?.isManuallyEdited == true) ||
                (existing?.sourceSystem == "MICROSOFT_TODO")
        )
    }
}

object PropertyFormSchemaFactory {

    const val KEY_NAME = "name"
    const val KEY_LOCATION = "location"
    const val KEY_CITY = "city"
    const val KEY_DISTRICT = "district"
    const val KEY_TYPE = "propertyType"
    const val KEY_FLOORS_COUNT = "floorsCount"
    const val KEY_UNITS_COUNT = "expectedUnitsCount"
    const val KEY_AUTO_GENERATE = "autoGenerateUnits"
    const val KEY_DEFAULT_RENT = "defaultRent"
    const val KEY_DEFAULT_RENT_BASIS = "defaultRentBasis"
    const val KEY_NUMBERING_STYLE = "unitNumberingStyle"
    const val KEY_FLOOR_COUNTS = "floorUnitCountsJoined"
    const val KEY_UNITS_PREVIEW = "unitsPreview"
    const val KEY_HIDE_INELIGIBLE = "hideIneligibleUnits"
    const val KEY_APPEARANCE = "appearanceSlot"
    const val KEY_IMAGE_PATH = "imagePath"
    const val KEY_CARD_COLOR = "cardColorKey"

    fun createSchema(
        isEdit: Boolean,
        existingUnitsCount: Int,
        currencySymbol: String = SaudiRiyalFontSupport.FALLBACK_SYMBOL
    ): FormSchema {
        val typeOptions = PropertyType.entries.map {
            FormOption(id = it.name, labelAr = it.localizedLabel("ar"), labelEn = it.localizedLabel("en"))
        }
        val rentBasisOptions = RentBasis.entries.map {
            FormOption(id = it.name, labelAr = it.localizedLabel("ar"), labelEn = it.localizedLabel("en"))
        }

        val canGenerateRule = FieldRule.Predicate { snapshot ->
            val parsedUnits = (snapshot.intOrNull(KEY_UNITS_COUNT) ?: 1).coerceIn(1, 2000)
            !isEdit || parsedUnits > existingUnitsCount
        }
        val autoGenActiveRule = FieldRule.IsTrue(KEY_AUTO_GENERATE)

        return FormSchema(
            id = "property_form",
            formType = FormType.PROPERTY,
            titleAr = "إضافة عقار جديد",
            titleEn = "Add New Property",
            editTitleAr = "تعديل بيانات العقار",
            editTitleEn = "Edit Property Details",
            submitLabelAr = "حفظ العقار",
            submitLabelEn = "Save Property",
            editSubmitLabelAr = "حفظ العقار",
            editSubmitLabelEn = "Save Property",
            submitTestTag = "save_property_button",
            sections = listOf(
                FormSectionSchema(id = "default"),
                FormSectionSchema(
                    id = "auto_gen_section",
                    visibilityRule = canGenerateRule,
                    isGlassCard = true,
                    isHighlightedAccent = true
                ),
                FormSectionSchema(id = "appearance_section")
            ),
            fields = listOf(
                FormFieldSchema(
                    key = KEY_NAME,
                    type = FormFieldType.TEXT,
                    labelAr = "اسم العقار",
                    labelEn = "Property Name",
                    placeholderAr = "مثال: برج النخيل السكني",
                    placeholderEn = "e.g., Palm Residential Tower",
                    required = true,
                    leadingIcon = Icons.Rounded.Apartment,
                    nextFocusKey = KEY_CITY,
                    testTag = "property_name_input",
                    validationRules = listOf(
                        ValidationRule.Required(
                            messageAr = "يرجى إدخال اسم العقار",
                            messageEn = "Please enter the property name"
                        )
                    )
                ),
                FormFieldSchema(
                    key = KEY_CITY,
                    type = FormFieldType.TEXT,
                    labelAr = "المدينة",
                    labelEn = "City",
                    placeholderAr = "مثال: الرياض",
                    placeholderEn = "e.g., Riyadh",
                    rowGroupId = "location_row",
                    rowWeight = 1f,
                    leadingIcon = Icons.Rounded.LocationOn,
                    nextFocusKey = KEY_DISTRICT,
                    testTag = "property_city_input"
                ),
                FormFieldSchema(
                    key = KEY_DISTRICT,
                    type = FormFieldType.TEXT,
                    labelAr = "الحي",
                    labelEn = "District",
                    placeholderAr = "مثال: الملقا",
                    placeholderEn = "e.g., Al Malqa",
                    rowGroupId = "location_row",
                    rowWeight = 1f,
                    leadingIcon = Icons.Rounded.LocationOn,
                    nextFocusKey = KEY_UNITS_COUNT,
                    testTag = "property_district_input"
                ),
                FormFieldSchema(
                    key = KEY_TYPE,
                    type = FormFieldType.SMART_ENTITY,
                    labelAr = "نوع العقار",
                    labelEn = "Property Type",
                    placeholderAr = "اختر نوع العقار",
                    placeholderEn = "Select Property Type",
                    leadingIcon = Icons.Rounded.HomeWork,
                    testTag = "property_type_selector",
                    options = typeOptions
                ),
                FormFieldSchema(
                    key = KEY_FLOORS_COUNT,
                    type = FormFieldType.INTEGER,
                    labelAr = "عدد الأدوار",
                    labelEn = "Floors Count",
                    placeholderAr = "1",
                    placeholderEn = "1",
                    rowGroupId = "dimensions_row",
                    rowWeight = 1f,
                    digitsOnly = true,
                    leadingIcon = Icons.Rounded.Layers,
                    imeActionOverride = ImeAction.Done,
                    skipAutoFocusChain = true,
                    testTag = "property_floors_count_input",
                    validationRules = listOf(
                        ValidationRule.MinInt(
                            min = 1,
                            messageAr = "يرجى إدخال عدد أدوار صحيح (1 على الأقل)",
                            messageEn = "Please enter a valid number of floors (at least 1)"
                        )
                    )
                ),
                FormFieldSchema(
                    key = KEY_UNITS_COUNT,
                    type = FormFieldType.INTEGER,
                    labelAr = "الحد الأقصى للوحدات / الشقق",
                    labelEn = "Max Units / Apts Count",
                    placeholderAr = "4",
                    placeholderEn = "4",
                    rowGroupId = "dimensions_row",
                    rowWeight = 1f,
                    digitsOnly = true,
                    leadingIcon = Icons.Rounded.MeetingRoom,
                    imeActionOverride = ImeAction.Done,
                    testTag = "property_units_count_input",
                    validationRules = listOf(
                        ValidationRule.MinInt(
                            min = 1,
                            messageAr = "يرجى إدخال عدد وحدات صحيح (1 على الأقل)",
                            messageEn = "Please enter a valid number of units (at least 1)"
                        )
                    )
                ),
                FormFieldSchema(
                    key = KEY_AUTO_GENERATE,
                    type = FormFieldType.CUSTOM_CONTENT,
                    labelAr = if (!isEdit) "توليد الوحدات تلقائياً" else "توليد الوحدات الناقصة تلقائياً",
                    labelEn = if (!isEdit) "Auto-generate Units" else "Auto-generate Missing Units",
                    sectionId = "auto_gen_section",
                    leadingIcon = Icons.Rounded.AutoAwesome,
                    testTag = "property_auto_generate_switch"
                ),
                FormFieldSchema(
                    key = KEY_DEFAULT_RENT,
                    type = FormFieldType.MONEY,
                    labelAr = "إيجار افتراضي (اختياري)",
                    labelEn = "Default Rent (Optional)",
                    placeholderAr = "0",
                    placeholderEn = "0",
                    sectionId = "auto_gen_section",
                    rowGroupId = "default_rent_row",
                    rowWeight = 1f,
                    currencySymbol = currencySymbol,
                    leadingIcon = Icons.Rounded.Payments,
                    imeActionOverride = ImeAction.Done,
                    skipAutoFocusChain = true,
                    visibilityRule = autoGenActiveRule,
                    testTag = "property_default_rent_input"
                ),
                FormFieldSchema(
                    key = KEY_DEFAULT_RENT_BASIS,
                    type = FormFieldType.DROPDOWN,
                    labelAr = "الدورة",
                    labelEn = "Cycle",
                    sectionId = "auto_gen_section",
                    rowGroupId = "default_rent_row",
                    rowWeight = 1f,
                    visibilityRule = autoGenActiveRule,
                    options = rentBasisOptions
                ),
                FormFieldSchema(
                    key = KEY_UNITS_PREVIEW,
                    type = FormFieldType.CUSTOM_CONTENT,
                    labelAr = "إعداد الترقيم وتوزيع الأدوار",
                    labelEn = "Numbering Style & Floor Allocation",
                    sectionId = "auto_gen_section",
                    visibilityRule = autoGenActiveRule
                ),
                FormFieldSchema(
                    key = KEY_HIDE_INELIGIBLE,
                    type = FormFieldType.SWITCH,
                    labelAr = "إخفاء الوحدات غير المؤهلة للتأجير",
                    labelEn = "Hide Ineligible Units",
                    helperTextAr = "إخفاء الوحدات المصنفة كغير مؤهلة من القوائم والمخططات الافتراضية للعقار",
                    helperTextEn = "Hide units marked not eligible from default property unit lists and matrices",
                    sectionId = "appearance_section",
                    leadingIcon = Icons.Rounded.VisibilityOff,
                    visibilityRule = FieldRule.Predicate { isEdit },
                    testTag = "property_hide_ineligible_switch"
                ),
                FormFieldSchema(
                    key = KEY_APPEARANCE,
                    type = FormFieldType.CUSTOM_CONTENT,
                    labelAr = "تخصيص مظهر العقار",
                    labelEn = "Customize Property Appearance",
                    sectionId = "appearance_section"
                )
            )
        )
    }

    fun initialSnapshot(existing: PropertyEntity?): FormDataSnapshot {
        val attachments = existing?.imagePath
            ?.takeIf { it.isNotBlank() }
            ?.let { path ->
                AttachmentHelper.fromExistingPath(path, "property_photo")?.let { listOf(it) }
            }
            ?: emptyList()

        val (splitCity, splitDistrict) = PropertyEntity.splitLocation(existing?.location ?: "")
        val resolvedCity = existing?.city?.takeIf { it.isNotBlank() } ?: splitCity
        val resolvedDistrict = existing?.district?.takeIf { it.isNotBlank() } ?: splitDistrict

        return FormDataSnapshot(
            values = linkedMapOf(
                KEY_NAME to (existing?.name ?: ""),
                KEY_LOCATION to (existing?.location ?: ""),
                KEY_CITY to resolvedCity,
                KEY_DISTRICT to resolvedDistrict,
                KEY_TYPE to (existing?.typeEnum ?: PropertyType.APARTMENT_BUILDING).name,
                KEY_FLOORS_COUNT to (existing?.floorsCount ?: 1).coerceAtLeast(1).toString(),
                KEY_UNITS_COUNT to (existing?.expectedUnitsCount ?: 4).coerceAtLeast(1).toString(),
                KEY_AUTO_GENERATE to (existing == null),
                KEY_DEFAULT_RENT to "",
                KEY_DEFAULT_RENT_BASIS to RentBasis.ANNUAL.name,
                KEY_NUMBERING_STYLE to (existing?.numberingStyleEnum ?: UnitNumberingStyle.FLOOR_BASED).name,
                KEY_FLOOR_COUNTS to (existing?.floorUnitCountsJoined ?: ""),
                KEY_HIDE_INELIGIBLE to (existing?.hideIneligibleUnits ?: false),
                KEY_IMAGE_PATH to (existing?.imagePath ?: ""),
                KEY_CARD_COLOR to (existing?.cardColorEnum ?: PropertyCardColor.DEFAULT).name
            ),
            attachments = if (attachments.isEmpty()) emptyMap() else mapOf(KEY_IMAGE_PATH to attachments)
        )
    }

    fun normalizeRestoredSnapshot(snapshot: FormDataSnapshot): FormDataSnapshot {
        val updated = LinkedHashMap(snapshot.values)
        var changed = false

        val currentCity = snapshot.trimmedString(KEY_CITY)
        val currentDistrict = snapshot.trimmedString(KEY_DISTRICT)
        val legacyLocation = snapshot.trimmedString(KEY_LOCATION)
        if (currentCity.isBlank() && currentDistrict.isBlank() && legacyLocation.isNotBlank()) {
            val (splitCity, splitDistrict) = PropertyEntity.splitLocation(legacyLocation)
            updated[KEY_CITY] = splitCity
            updated[KEY_DISTRICT] = splitDistrict
            changed = true
        }

        val currentImagePath = snapshot.string(KEY_IMAGE_PATH).trim()
        val firstAttachmentPath = snapshot.attachments[KEY_IMAGE_PATH]?.firstOrNull()?.uriOrPath?.trim().orEmpty()
        if (currentImagePath.isBlank() && firstAttachmentPath.isNotBlank()) {
            updated[KEY_IMAGE_PATH] = firstAttachmentPath
            changed = true
        }

        return if (changed) snapshot.copy(values = updated) else snapshot
    }

    data class PropertySubmission(
        val entity: PropertyEntity,
        val autoGenerateUnits: Boolean,
        val defaultRentAmount: Double,
        val defaultRentBasis: RentBasis
    )

    fun toSubmission(
        snapshot: FormDataSnapshot,
        existing: PropertyEntity?
    ): PropertySubmission {
        val floorsVal = (snapshot.intOrNull(KEY_FLOORS_COUNT) ?: 1).coerceIn(1, 200)
        val unitsVal = (snapshot.intOrNull(KEY_UNITS_COUNT) ?: 1).coerceIn(1, 2000)
        val typeEnum = PropertyType.entries.find { it.name == snapshot.string(KEY_TYPE) }
            ?: PropertyType.APARTMENT_BUILDING
        val colorEnum = PropertyCardColor.entries.find { it.name == snapshot.string(KEY_CARD_COLOR) }
            ?: PropertyCardColor.DEFAULT
        val basisEnum = RentBasis.entries.find { it.name == snapshot.string(KEY_DEFAULT_RENT_BASIS) }
            ?: RentBasis.ANNUAL
        val numberingStyleEnum = UnitNumberingStyle.entries.find { it.name == snapshot.string(KEY_NUMBERING_STYLE) }
            ?: UnitNumberingStyle.FLOOR_BASED
        val defaultRent = (snapshot.doubleOrNull(KEY_DEFAULT_RENT) ?: 0.0).coerceAtLeast(0.0)

        val fallbackLocation = snapshot.trimmedString(KEY_LOCATION)
        var cityVal = snapshot.trimmedString(KEY_CITY)
        var districtVal = snapshot.trimmedString(KEY_DISTRICT)
        if (cityVal.isBlank() && districtVal.isBlank() && fallbackLocation.isNotBlank()) {
            val split = PropertyEntity.splitLocation(fallbackLocation)
            cityVal = split.first
            districtVal = split.second
        }
        val composedLocation = PropertyEntity.composeLocation(cityVal, districtVal, fallbackLocation)

        val entity = PropertyEntity(
            id = existing?.id ?: 0L,
            name = snapshot.trimmedString(KEY_NAME),
            location = composedLocation,
            propertyType = typeEnum.name,
            floorsCount = floorsVal,
            expectedUnitsCount = unitsVal,
            notes = existing?.notes ?: "",
            createdAt = existing?.createdAt ?: System.currentTimeMillis(),
            imagePath = snapshot.string(KEY_IMAGE_PATH),
            cardColorKey = colorEnum.name,
            city = cityVal,
            district = districtVal,
            hideIneligibleUnits = snapshot.boolean(KEY_HIDE_INELIGIBLE),
            unitNumberingStyle = numberingStyleEnum.name,
            floorUnitCountsJoined = snapshot.trimmedString(KEY_FLOOR_COUNTS)
        )

        return PropertySubmission(
            entity = entity,
            autoGenerateUnits = snapshot.boolean(KEY_AUTO_GENERATE),
            defaultRentAmount = defaultRent,
            defaultRentBasis = basisEnum
        )
    }
}
