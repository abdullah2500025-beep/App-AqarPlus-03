package com.example.data.local

import org.json.JSONArray
import org.json.JSONObject

sealed class UndoActivityResult {
    data class Success(val message: String, val restoredEntityType: String) : UndoActivityResult()
    data class ConflictBlocked(val reason: String) : UndoActivityResult()
    data class NotUndoable(val reason: String) : UndoActivityResult()
    data object AlreadyUndone : UndoActivityResult()
    data object NotFound : UndoActivityResult()
}

object UndoActivitySnapshotCodec {

    fun propertyToJson(p: PropertyEntity): JSONObject = JSONObject().apply {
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
        put("isDeleted", p.isDeleted)
        put("deletedAtMillis", p.deletedAtMillis ?: JSONObject.NULL)
    }

    fun jsonToProperty(o: JSONObject): PropertyEntity = PropertyEntity(
        id = o.getLong("id"),
        name = o.getString("name"),
        location = o.optString("location", ""),
        propertyType = o.optString("propertyType", PropertyType.APARTMENT_BUILDING.name),
        floorsCount = o.optInt("floorsCount", 1),
        expectedUnitsCount = o.optInt("expectedUnitsCount", 1),
        notes = o.optString("notes", ""),
        createdAt = o.optLong("createdAt", System.currentTimeMillis()),
        imagePath = o.optString("imagePath", ""),
        cardColorKey = o.optString("cardColorKey", PropertyCardColor.DEFAULT.name),
        isDeleted = o.optBoolean("isDeleted", false),
        deletedAtMillis = optNullableLong(o, "deletedAtMillis")
    )

    fun unitToJson(u: UnitEntity): JSONObject = JSONObject().apply {
        put("id", u.id)
        put("propertyId", u.propertyId)
        put("unitNumber", u.unitNumber)
        put("floor", u.floor)
        put("status", u.status)
        put("rentAmount", u.rentAmount)
        put("rentBasis", u.rentBasis)
        put("notes", u.notes)
        put("isDeleted", u.isDeleted)
        put("deletedAtMillis", u.deletedAtMillis ?: JSONObject.NULL)
    }

    fun jsonToUnit(o: JSONObject): UnitEntity = UnitEntity(
        id = o.getLong("id"),
        propertyId = o.getLong("propertyId"),
        unitNumber = o.getString("unitNumber"),
        floor = o.optString("floor", "الأرضي"),
        status = o.optString("status", UnitStatus.VACANT.name),
        rentAmount = o.optDouble("rentAmount", 0.0),
        rentBasis = o.optString("rentBasis", RentBasis.ANNUAL.name),
        notes = o.optString("notes", ""),
        isDeleted = o.optBoolean("isDeleted", false),
        deletedAtMillis = optNullableLong(o, "deletedAtMillis")
    )

    fun tenantToJson(t: TenantEntity): JSONObject = JSONObject().apply {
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
        put("totalContractRent", t.totalContractRent)
        put("firstDueDateMillis", t.firstDueDateMillis ?: JSONObject.NULL)
        put("installmentsCount", t.installmentsCount)
        put("contractVersion", t.contractVersion)
        put("iconKey", t.iconKey)
        put("isDeleted", t.isDeleted)
        put("deletedAtMillis", t.deletedAtMillis ?: JSONObject.NULL)
    }

    fun jsonToTenant(o: JSONObject): TenantEntity = TenantEntity(
        id = o.getLong("id"),
        fullName = o.getString("fullName"),
        primaryPhone = o.optString("primaryPhone", ""),
        secondaryPhone = o.optString("secondaryPhone", ""),
        nationalIdNumber = o.optString("nationalIdNumber", ""),
        unitId = optNullableLong(o, "unitId"),
        propertyId = optNullableLong(o, "propertyId"),
        leaseStartMillis = o.getLong("leaseStartMillis"),
        leaseEndMillis = o.getLong("leaseEndMillis"),
        rentAmount = o.optDouble("rentAmount", 0.0),
        paymentCycle = o.optString("paymentCycle", PaymentCycle.MONTHLY.name),
        brokerageFee = o.optDouble("brokerageFee", 0.0),
        earlyCancellationFee = o.optDouble("earlyCancellationFee", 0.0),
        securityDeposit = o.optDouble("securityDeposit", 0.0),
        birthDateMillis = optNullableLong(o, "birthDateMillis"),
        idDocumentPath = o.optString("idDocumentPath", ""),
        contractDocumentPath = o.optString("contractDocumentPath", ""),
        contractDocumentMime = o.optString("contractDocumentMime", ""),
        isActive = o.optBoolean("isActive", true),
        notes = o.optString("notes", ""),
        evictionReason = o.optString("evictionReason", ""),
        evictedAtMillis = optNullableLong(o, "evictedAtMillis"),
        extraDocumentsJoined = o.optString("extraDocumentsJoined", ""),
        ejarContractNumber = o.optString("ejarContractNumber", ""),
        hasAc = o.optBoolean("hasAc", false),
        includesElectricity = o.optBoolean("includesElectricity", false),
        electricityMeterNumber = o.optString("electricityMeterNumber", ""),
        includesWater = o.optBoolean("includesWater", false),
        waterMeterNumber = o.optString("waterMeterNumber", ""),
        createdAt = o.optLong("createdAt", System.currentTimeMillis()),
        totalContractRent = o.optDouble("totalContractRent", 0.0),
        firstDueDateMillis = optNullableLong(o, "firstDueDateMillis"),
        installmentsCount = o.optInt("installmentsCount", 0),
        contractVersion = o.optInt("contractVersion", 1),
        iconKey = TenantAvatarIcon.fromKey(o.optString("iconKey", TenantAvatarIcon.PERSON.name)).name,
        isDeleted = o.optBoolean("isDeleted", false),
        deletedAtMillis = optNullableLong(o, "deletedAtMillis")
    )

    fun customScheduleToJson(s: CustomScheduleItemEntity): JSONObject = JSONObject().apply {
        put("id", s.id)
        put("tenantId", s.tenantId)
        put("dueDateMillis", s.dueDateMillis)
        put("amount", s.amount)
        put("label", s.label)
        put("installmentIndex", s.installmentIndex)
    }

    fun jsonToCustomSchedule(o: JSONObject): CustomScheduleItemEntity = CustomScheduleItemEntity(
        id = o.getLong("id"),
        tenantId = o.getLong("tenantId"),
        dueDateMillis = o.getLong("dueDateMillis"),
        amount = o.optDouble("amount", 0.0),
        label = o.optString("label", "دفعة مجدولة"),
        installmentIndex = o.optInt("installmentIndex", 0)
    )

    fun paymentToJson(pay: PaymentEntity): JSONObject = JSONObject().apply {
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
        put("scheduleUid", pay.scheduleUid ?: JSONObject.NULL)
        put("installmentNumber", pay.installmentNumber)
        put("installmentsTotal", pay.installmentsTotal)
        put("paidAmount", pay.paidAmount)
        put("isManuallyEdited", pay.isManuallyEdited)
        put("contractVersion", pay.contractVersion)
        put("cancelledAtMillis", pay.cancelledAtMillis ?: JSONObject.NULL)
        put("isDeleted", pay.isDeleted)
        put("deletedAtMillis", pay.deletedAtMillis ?: JSONObject.NULL)
    }

    fun jsonToPayment(o: JSONObject): PaymentEntity = PaymentEntity(
        id = o.getLong("id"),
        receiptNumber = o.optString("receiptNumber", ""),
        tenantId = optNullableLong(o, "tenantId"),
        tenantNameSnapshot = o.optString("tenantNameSnapshot", ""),
        propertyId = optNullableLong(o, "propertyId"),
        propertyNameSnapshot = o.optString("propertyNameSnapshot", ""),
        unitId = optNullableLong(o, "unitId"),
        unitNumberSnapshot = o.optString("unitNumberSnapshot", ""),
        category = o.optString("category", PaymentCategory.RENT.name),
        amount = o.optDouble("amount", 0.0),
        dueDateMillis = o.getLong("dueDateMillis"),
        paidDateMillis = optNullableLong(o, "paidDateMillis"),
        status = o.optString("status", PaymentStatus.SCHEDULED.name),
        paymentMethod = o.optString("paymentMethod", PaymentMethod.BANK_TRANSFER.name),
        notes = o.optString("notes", ""),
        createdAt = o.optLong("createdAt", System.currentTimeMillis()),
        scheduleUid = if (o.isNull("scheduleUid") || !o.has("scheduleUid")) null else o.optString("scheduleUid").takeIf { it.isNotBlank() },
        installmentNumber = o.optInt("installmentNumber", 0),
        installmentsTotal = o.optInt("installmentsTotal", 0),
        paidAmount = o.optDouble("paidAmount", 0.0),
        isManuallyEdited = o.optBoolean("isManuallyEdited", false),
        contractVersion = o.optInt("contractVersion", 1),
        cancelledAtMillis = optNullableLong(o, "cancelledAtMillis"),
        isDeleted = o.optBoolean("isDeleted", false),
        deletedAtMillis = optNullableLong(o, "deletedAtMillis")
    )

    fun collectionToJson(c: PaymentCollectionEntity): JSONObject = JSONObject().apply {
        put("id", c.id)
        put("paymentId", c.paymentId)
        put("receiptNumber", c.receiptNumber)
        put("tenantId", c.tenantId ?: JSONObject.NULL)
        put("propertyId", c.propertyId ?: JSONObject.NULL)
        put("unitId", c.unitId ?: JSONObject.NULL)
        put("amount", c.amount)
        put("paymentMethod", c.paymentMethod)
        put("collectedAtMillis", c.collectedAtMillis)
        put("notes", c.notes)
        put("createdAt", c.createdAt)
        put("isDeleted", c.isDeleted)
        put("deletedAtMillis", c.deletedAtMillis ?: JSONObject.NULL)
    }

    fun jsonToCollection(o: JSONObject): PaymentCollectionEntity = PaymentCollectionEntity(
        id = o.getLong("id"),
        paymentId = o.getLong("paymentId"),
        receiptNumber = o.optString("receiptNumber", ""),
        tenantId = optNullableLong(o, "tenantId"),
        propertyId = optNullableLong(o, "propertyId"),
        unitId = optNullableLong(o, "unitId"),
        amount = o.optDouble("amount", 0.0),
        paymentMethod = o.optString("paymentMethod", PaymentMethod.BANK_TRANSFER.name),
        collectedAtMillis = o.optLong("collectedAtMillis", System.currentTimeMillis()),
        notes = o.optString("notes", ""),
        createdAt = o.optLong("createdAt", System.currentTimeMillis()),
        isDeleted = o.optBoolean("isDeleted", false),
        deletedAtMillis = optNullableLong(o, "deletedAtMillis")
    )

    fun expenseToJson(e: ExpenseEntity): JSONObject = JSONObject().apply {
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
        put("isDeleted", e.isDeleted)
        put("deletedAtMillis", e.deletedAtMillis ?: JSONObject.NULL)
    }

    fun jsonToExpense(o: JSONObject): ExpenseEntity = ExpenseEntity(
        id = o.getLong("id"),
        title = o.getString("title"),
        category = o.optString("category", ExpenseCategory.MAINTENANCE.name),
        propertyId = optNullableLong(o, "propertyId"),
        propertyNameSnapshot = o.optString("propertyNameSnapshot", ""),
        unitId = optNullableLong(o, "unitId"),
        unitNumberSnapshot = o.optString("unitNumberSnapshot", ""),
        amount = o.optDouble("amount", 0.0),
        dateMillis = o.getLong("dateMillis"),
        vendorName = o.optString("vendorName", ""),
        status = o.optString("status", ExpenseStatus.PAID.name),
        notes = o.optString("notes", ""),
        createdAt = o.optLong("createdAt", System.currentTimeMillis()),
        isDeleted = o.optBoolean("isDeleted", false),
        deletedAtMillis = optNullableLong(o, "deletedAtMillis")
    )

    fun taskToJson(t: TaskEventEntity): JSONObject = JSONObject().apply {
        put("id", t.id)
        put("title", t.title)
        put("category", t.category)
        put("dueDateMillis", t.dueDateMillis)
        put("isCompleted", t.isCompleted)
        put("notes", t.notes)
        put("createdAt", t.createdAt)
        put("isDeleted", t.isDeleted)
        put("deletedAtMillis", t.deletedAtMillis ?: JSONObject.NULL)
    }

    fun jsonToTask(o: JSONObject): TaskEventEntity = TaskEventEntity(
        id = o.getLong("id"),
        title = o.getString("title"),
        category = o.optString("category", TaskCategory.GENERAL.name),
        dueDateMillis = o.getLong("dueDateMillis"),
        isCompleted = o.optBoolean("isCompleted", false),
        notes = o.optString("notes", ""),
        createdAt = o.optLong("createdAt", System.currentTimeMillis()),
        isDeleted = o.optBoolean("isDeleted", false),
        deletedAtMillis = optNullableLong(o, "deletedAtMillis")
    )

    fun offerToJson(m: MarketingOfferEntity): JSONObject = JSONObject().apply {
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
        put("isDeleted", m.isDeleted)
        put("deletedAtMillis", m.deletedAtMillis ?: JSONObject.NULL)
    }

    fun jsonToOffer(o: JSONObject): MarketingOfferEntity = MarketingOfferEntity(
        id = o.getLong("id"),
        title = o.getString("title"),
        propertyId = optNullableLong(o, "propertyId"),
        propertyNameSnapshot = o.optString("propertyNameSnapshot", ""),
        unitId = optNullableLong(o, "unitId"),
        unitNumberSnapshot = o.optString("unitNumberSnapshot", ""),
        rentAmount = o.optDouble("rentAmount", 0.0),
        offerMessage = o.optString("offerMessage", ""),
        photoPathsJoined = o.optString("photoPathsJoined", ""),
        videoPath = o.optString("videoPath", ""),
        orderedMediaPathsJoined = o.optString("orderedMediaPathsJoined", ""),
        createdAt = o.optLong("createdAt", System.currentTimeMillis()),
        isDeleted = o.optBoolean("isDeleted", false),
        deletedAtMillis = optNullableLong(o, "deletedAtMillis")
    )

    fun leadToJson(l: MarketingLeadEntity): JSONObject = JSONObject().apply {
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
        put("isDeleted", l.isDeleted)
        put("deletedAtMillis", l.deletedAtMillis ?: JSONObject.NULL)
    }

    fun jsonToLead(o: JSONObject): MarketingLeadEntity = MarketingLeadEntity(
        id = o.getLong("id"),
        fullName = o.getString("fullName"),
        primaryPhone = o.optString("primaryPhone", ""),
        secondaryPhone = o.optString("secondaryPhone", ""),
        nationalIdNumber = o.optString("nationalIdNumber", ""),
        birthDateMillis = optNullableLong(o, "birthDateMillis"),
        idDocumentPath = o.optString("idDocumentPath", ""),
        propertyId = optNullableLong(o, "propertyId"),
        propertyNameSnapshot = o.optString("propertyNameSnapshot", ""),
        unitId = optNullableLong(o, "unitId"),
        unitNumberSnapshot = o.optString("unitNumberSnapshot", ""),
        desiredUnitIdsJoined = o.optString("desiredUnitIdsJoined", ""),
        proposedRentAmount = o.optDouble("proposedRentAmount", 0.0),
        paymentCycle = o.optString("paymentCycle", PaymentCycle.MONTHLY.name),
        customScheduleNote = o.optString("customScheduleNote", ""),
        brokerageFee = o.optDouble("brokerageFee", 0.0),
        securityDeposit = o.optDouble("securityDeposit", 0.0),
        earlyCancellationFee = o.optDouble("earlyCancellationFee", 0.0),
        status = o.optString("status", LeadStatus.NEW.name),
        notes = o.optString("notes", ""),
        convertedTenantId = optNullableLong(o, "convertedTenantId"),
        convertedUnitId = optNullableLong(o, "convertedUnitId"),
        convertedUnitNumberSnapshot = o.optString("convertedUnitNumberSnapshot", ""),
        convertedPropertyNameSnapshot = o.optString("convertedPropertyNameSnapshot", ""),
        approvedAtMillis = optNullableLong(o, "approvedAtMillis"),
        approvalNote = o.optString("approvalNote", ""),
        createdAt = o.optLong("createdAt", System.currentTimeMillis()),
        updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
        isDeleted = o.optBoolean("isDeleted", false),
        deletedAtMillis = optNullableLong(o, "deletedAtMillis")
    )

    fun templateToJson(c: CommunicationTemplateEntity): JSONObject = JSONObject().apply {
        put("id", c.id)
        put("title", c.title)
        put("category", c.category)
        put("body", c.body)
        put("createdAt", c.createdAt)
        put("isDeleted", c.isDeleted)
        put("deletedAtMillis", c.deletedAtMillis ?: JSONObject.NULL)
    }

    fun jsonToTemplate(o: JSONObject): CommunicationTemplateEntity = CommunicationTemplateEntity(
        id = o.getLong("id"),
        title = o.getString("title"),
        category = o.optString("category", TemplateCategory.CUSTOM.name),
        body = o.optString("body", ""),
        createdAt = o.optLong("createdAt", System.currentTimeMillis()),
        isDeleted = o.optBoolean("isDeleted", false),
        deletedAtMillis = optNullableLong(o, "deletedAtMillis")
    )

    fun userAccountToJson(u: UserAccountEntity): JSONObject = JSONObject().apply {
        put("id", u.id)
        put("fullName", u.fullName)
        put("phone", u.phone)
        put("email", u.email)
        put("role", u.role)
        put("pinCode", u.pinCode)
        put("isCurrent", u.isCurrent)
        put("createdAt", u.createdAt)
        put("isDeleted", u.isDeleted)
        put("deletedAtMillis", u.deletedAtMillis ?: JSONObject.NULL)
    }

    fun jsonToUserAccount(o: JSONObject): UserAccountEntity = UserAccountEntity(
        id = o.getLong("id"),
        fullName = o.getString("fullName"),
        phone = o.optString("phone", ""),
        email = o.optString("email", ""),
        role = o.optString("role", UserRole.OWNER.name),
        pinCode = o.optString("pinCode", ""),
        isCurrent = o.optBoolean("isCurrent", false),
        createdAt = o.optLong("createdAt", System.currentTimeMillis()),
        isDeleted = o.optBoolean("isDeleted", false),
        deletedAtMillis = optNullableLong(o, "deletedAtMillis")
    )

    fun longListToArray(ids: List<Long>): JSONArray = JSONArray().apply {
        ids.forEach { put(it) }
    }

    fun jsonArrayToLongList(arr: JSONArray?): List<Long> {
        if (arr == null) return emptyList()
        return buildList(arr.length()) {
            for (i in 0 until arr.length()) add(arr.getLong(i))
        }
    }

    inline fun <T> mapJsonArray(arr: JSONArray?, parser: (JSONObject) -> T): List<T> {
        if (arr == null) return emptyList()
        return buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                add(parser(arr.getJSONObject(i)))
            }
        }
    }

    private fun optNullableLong(o: JSONObject, key: String): Long? =
        if (!o.has(key) || o.isNull(key)) null else o.getLong(key)
}
