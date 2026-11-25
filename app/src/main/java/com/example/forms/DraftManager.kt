package com.example.forms

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import com.example.data.local.ExpenseCategory
import com.example.data.local.FormDraftEntity
import com.example.data.local.PropertyEntity
import com.example.data.local.PropertyType
import com.example.data.local.UnitEntity
import com.example.localization.localizedLabel
import com.example.utils.Formatters
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

sealed class DraftApprovalResult<out T> {
    data class Approved<T>(
        val data: T,
        val convertedEntityId: Long,
        val draftId: Long?
    ) : DraftApprovalResult<T>()

    data class AlreadyApproved(
        val convertedEntityId: Long?
    ) : DraftApprovalResult<Nothing>()
}

data class DraftUpsertRequest(
    val draftId: Long? = null,
    val draftUuid: String = UUID.randomUUID().toString(),
    val formType: FormType,
    val targetRecordId: Long? = null,
    val status: FormSessionStatus = FormSessionStatus.IN_PROGRESS,
    val snapshot: FormDataSnapshot,
    val displayTitle: String = "",
    val summarySubtitle: String = "",
    val customFields: Map<String, Any?> = emptyMap(),
    val relations: Map<String, String> = emptyMap(),
    val currentSectionIndex: Int = 0,
    val lastFocusedFieldKey: String = ""
)

data class RestoredFormDraft(
    val draftId: Long,
    val draftUuid: String,
    val formType: FormType,
    val targetRecordId: Long?,
    val status: FormSessionStatus,
    val snapshot: FormDataSnapshot,
    val customFields: Map<String, Any?>,
    val relations: Map<String, String>,
    val missingAttachmentPaths: List<String> = emptyList()
)

class FormDraftSessionController(
    val draftUuid: String,
    val initialDraftId: Long?,
    private val onMarkSubmitted: () -> Unit
) {
    fun markSubmitted() = onMarkSubmitted()
}

object DraftManager {

    private val RELATION_KEYS = setOf("propertyId", "unitId", "tenantId", "leaseGroupId", "leadId")

    fun buildRequestFromFormState(
        formType: FormType,
        draftId: Long?,
        draftUuid: String,
        targetRecordId: Long?,
        state: FormEngineState,
        properties: List<PropertyEntity> = emptyList(),
        units: List<UnitEntity> = emptyList(),
        languageCode: String = "ar",
        explicitCustomFields: Map<String, Any?> = emptyMap(),
        currentSectionIndex: Int = 0,
        lastFocusedFieldKey: String = ""
    ): DraftUpsertRequest {
        val snapshot = state.snapshot
        val (title, subtitle) = buildDisplayMetadata(
            formType = formType,
            snapshot = snapshot,
            properties = properties,
            units = units,
            languageCode = languageCode
        )
        val extractedRelations = extractRelations(snapshot)
        val extractedCustom = LinkedHashMap<String, Any?>()
        snapshot.values.forEach { (k, v) ->
            if (k.startsWith("custom_") || k in explicitCustomFields) {
                extractedCustom[k] = v
            }
        }
        explicitCustomFields.forEach { (k, v) ->
            if (v != null) extractedCustom[k] = v
        }
        val persistedStatus = when (state.status) {
            FormSessionStatus.APPROVED -> FormSessionStatus.COMPLETED
            else -> state.status
        }
        return DraftUpsertRequest(
            draftId = draftId,
            draftUuid = draftUuid,
            formType = formType,
            targetRecordId = targetRecordId,
            status = persistedStatus,
            snapshot = snapshot,
            displayTitle = title,
            summarySubtitle = subtitle,
            customFields = extractedCustom,
            relations = extractedRelations,
            currentSectionIndex = currentSectionIndex,
            lastFocusedFieldKey = lastFocusedFieldKey
        )
    }

    fun toEntity(
        request: DraftUpsertRequest,
        existing: FormDraftEntity? = null,
        nowMillis: Long = System.currentTimeMillis()
    ): FormDraftEntity {
        val mergedRelations = LinkedHashMap<String, String>()
        mergedRelations.putAll(extractRelations(request.snapshot))
        mergedRelations.putAll(request.relations)

        val mergedCustom = LinkedHashMap<String, Any?>()
        request.snapshot.values.forEach { (k, v) ->
            if (k.startsWith("custom_") && v != null) mergedCustom[k] = v
        }
        request.customFields.forEach { (k, v) ->
            if (v != null) mergedCustom[k] = v
        }

        val resolvedStatus = when {
            existing?.status == FormSessionStatus.APPROVED.name -> FormSessionStatus.APPROVED.name
            request.status == FormSessionStatus.APPROVED -> FormSessionStatus.COMPLETED.name
            else -> request.status.name
        }

        return FormDraftEntity(
            id = existing?.id ?: (request.draftId ?: 0L),
            draftUuid = existing?.draftUuid ?: request.draftUuid.ifBlank { UUID.randomUUID().toString() },
            formType = request.formType.name,
            targetRecordId = request.targetRecordId ?: existing?.targetRecordId,
            status = resolvedStatus,
            displayTitle = request.displayTitle.ifBlank { existing?.displayTitle.orEmpty() },
            summarySubtitle = request.summarySubtitle.ifBlank { existing?.summarySubtitle.orEmpty() },
            payloadJson = encodeTypedMapJson(request.snapshot.values),
            customFieldsJson = encodeTypedMapJson(mergedCustom),
            relationsJson = encodeRelationsJson(mergedRelations),
            attachmentsJson = encodeAttachmentsJson(request.snapshot.attachments),
            currentSectionIndex = request.currentSectionIndex,
            lastFocusedFieldKey = request.lastFocusedFieldKey,
            schemaVersion = 1,
            convertedEntityId = existing?.convertedEntityId,
            approvedAtMillis = existing?.approvedAtMillis,
            createdAtMillis = existing?.createdAtMillis ?: nowMillis,
            updatedAtMillis = nowMillis
        )
    }

    fun restoreDraft(
        entity: FormDraftEntity,
        context: Context? = null
    ): RestoredFormDraft {
        val payloadValues = decodeTypedMapJson(entity.payloadJson)
        val customValues = decodeTypedMapJson(entity.customFieldsJson)
        val relations = decodeRelationsJson(entity.relationsJson)
        val rawAttachments = decodeAttachmentsJson(entity.attachmentsJson)

        val missingPaths = mutableListOf<String>()
        if (context != null) {
            rawAttachments.values.flatten().forEach { att ->
                if (!AttachmentHelper.isAttachmentReadable(context, att.uriOrPath)) {
                    missingPaths.add(att.uriOrPath)
                }
            }
        }

        val mergedValues = LinkedHashMap<String, Any?>()
        mergedValues.putAll(payloadValues)
        customValues.forEach { (k, v) ->
            if (!mergedValues.containsKey(k)) {
                mergedValues[k] = v
            }
        }
        relations.forEach { (k, v) ->
            if (!mergedValues.containsKey(k) && v.isNotBlank()) {
                mergedValues[k] = v
            }
        }

        val parsedFormType = FormType.entries.find { it.name == entity.formType } ?: FormType.GENERIC
        val parsedStatus = FormSessionStatus.entries.find { it.name == entity.status } ?: FormSessionStatus.IN_PROGRESS

        return RestoredFormDraft(
            draftId = entity.id,
            draftUuid = entity.draftUuid,
            formType = parsedFormType,
            targetRecordId = entity.targetRecordId,
            status = parsedStatus,
            snapshot = FormDataSnapshot(
                values = mergedValues,
                attachments = rawAttachments,
                updatedAtMillis = entity.updatedAtMillis
            ),
            customFields = customValues,
            relations = relations,
            missingAttachmentPaths = missingPaths
        )
    }

    fun countAttachments(draft: FormDraftEntity): Int {
        val decoded = decodeAttachmentsJson(draft.attachmentsJson)
        return decoded.values.sumOf { it.size }
    }

    fun buildDisplayMetadata(
        formType: FormType,
        snapshot: FormDataSnapshot,
        properties: List<PropertyEntity> = emptyList(),
        units: List<UnitEntity> = emptyList(),
        languageCode: String = "ar"
    ): Pair<String, String> {
        val isEn = languageCode == "en"
        return when (formType) {
            FormType.EXPENSE -> {
                val rawTitle = snapshot.trimmedString(ExpenseFormSchemaFactory.KEY_TITLE)
                val catKey = snapshot.string(ExpenseFormSchemaFactory.KEY_CATEGORY, ExpenseCategory.MAINTENANCE.name)
                val catLabel = ExpenseCategory.entries.find { it.name == catKey }?.localizedLabel(languageCode) ?: catKey
                val amount = snapshot.doubleOrNull(ExpenseFormSchemaFactory.KEY_AMOUNT)
                val propName = snapshot.longOrNull(ExpenseFormSchemaFactory.KEY_PROPERTY_ID)
                    ?.let { pid -> properties.find { it.id == pid }?.name }
                val unitNum = snapshot.longOrNull(ExpenseFormSchemaFactory.KEY_UNIT_ID)
                    ?.let { uid -> units.find { it.id == uid }?.unitNumber }

                val title = rawTitle.ifBlank {
                    if (isEn) "Untitled Expense Draft ($catLabel)" else "مسودة مصروف بدون عنوان ($catLabel)"
                }
                val parts = mutableListOf(catLabel)
                if (amount != null && amount > 0.0) {
                    parts.add(Formatters.formatAmount(amount, if (isEn) "SAR" else "ر.س"))
                }
                if (!propName.isNullOrBlank()) {
                    parts.add(if (!unitNum.isNullOrBlank()) "$propName • $unitNum" else propName)
                }
                title to parts.joinToString(" • ")
            }

            FormType.PROPERTY -> {
                val rawName = snapshot.trimmedString(PropertyFormSchemaFactory.KEY_NAME)
                val composedLoc = PropertyEntity.composeLocation(
                    city = snapshot.trimmedString(PropertyFormSchemaFactory.KEY_CITY),
                    district = snapshot.trimmedString(PropertyFormSchemaFactory.KEY_DISTRICT),
                    fallbackLocation = snapshot.trimmedString(PropertyFormSchemaFactory.KEY_LOCATION)
                )
                val typeKey = snapshot.string(PropertyFormSchemaFactory.KEY_TYPE, PropertyType.APARTMENT_BUILDING.name)
                val typeLabel = PropertyType.entries.find { it.name == typeKey }?.localizedLabel(languageCode) ?: typeKey
                val floors = snapshot.intOrNull(PropertyFormSchemaFactory.KEY_FLOORS_COUNT) ?: 1
                val unitsCount = snapshot.intOrNull(PropertyFormSchemaFactory.KEY_UNITS_COUNT) ?: 1

                val title = rawName.ifBlank {
                    if (isEn) "Untitled Property Draft ($typeLabel)" else "مسودة عقار بدون اسم ($typeLabel)"
                }
                val parts = mutableListOf<String>()
                if (composedLoc.isNotBlank()) parts.add(composedLoc)
                parts.add(typeLabel)
                parts.add(
                    if (isEn) "$floors floor(s) • $unitsCount unit(s)"
                    else "$floors أدوار • $unitsCount وحدة"
                )
                title to parts.joinToString(" • ")
            }

            else -> {
                val fallbackTitle = snapshot.trimmedString("title")
                    .ifBlank { snapshot.trimmedString("name") }
                    .ifBlank { snapshot.trimmedString("fullName") }
                    .ifBlank { if (isEn) "${formType.titleEn} Draft" else "مسودة ${formType.titleAr}" }
                val sub = if (isEn) formType.titleEn else formType.titleAr
                fallbackTitle to sub
            }
        }
    }

    fun hasMeaningfulUserInput(
        formType: FormType,
        snapshot: FormDataSnapshot
    ): Boolean {
        if (snapshot.attachments.values.any { it.isNotEmpty() }) return true
        return when (formType) {
            FormType.EXPENSE -> {
                snapshot.trimmedString(ExpenseFormSchemaFactory.KEY_TITLE).isNotBlank() ||
                    (snapshot.doubleOrNull(ExpenseFormSchemaFactory.KEY_AMOUNT) ?: 0.0) > 0.0 ||
                    snapshot.trimmedString(ExpenseFormSchemaFactory.KEY_VENDOR).isNotBlank() ||
                    snapshot.trimmedString(ExpenseFormSchemaFactory.KEY_NOTES).isNotBlank()
            }

            FormType.PROPERTY -> {
                snapshot.trimmedString(PropertyFormSchemaFactory.KEY_NAME).isNotBlank() ||
                    snapshot.trimmedString(PropertyFormSchemaFactory.KEY_CITY).isNotBlank() ||
                    snapshot.trimmedString(PropertyFormSchemaFactory.KEY_DISTRICT).isNotBlank() ||
                    snapshot.trimmedString(PropertyFormSchemaFactory.KEY_LOCATION).isNotBlank() ||
                    snapshot.trimmedString(PropertyFormSchemaFactory.KEY_IMAGE_PATH).isNotBlank() ||
                    (snapshot.doubleOrNull(PropertyFormSchemaFactory.KEY_DEFAULT_RENT) ?: 0.0) > 0.0
            }

            else -> snapshot.values.values.any { it != null && it.toString().isNotBlank() }
        }
    }

    private fun extractRelations(snapshot: FormDataSnapshot): Map<String, String> {
        val map = LinkedHashMap<String, String>()
        RELATION_KEYS.forEach { key ->
            val v = snapshot.string(key).trim()
            if (v.isNotBlank()) map[key] = v
        }
        return map
    }

    fun encodeTypedMapJson(values: Map<String, Any?>): String {
        val arr = JSONArray()
        values.forEach { (key, value) ->
            if (value == null) return@forEach
            val item = JSONObject().put("k", key)
            when (value) {
                is Boolean -> item.put("t", "BOOL").put("v", value)
                is Int -> item.put("t", "INT").put("v", value)
                is Long -> item.put("t", "LONG").put("v", value)
                is Double -> item.put("t", "DOUBLE").put("v", value)
                is Float -> item.put("t", "DOUBLE").put("v", value.toDouble())
                is Set<*> -> {
                    val setArr = JSONArray()
                    value.forEach { entry -> entry?.let { setArr.put(it.toString()) } }
                    item.put("t", "STRING_SET").put("v", setArr)
                }
                is Iterable<*> -> {
                    val listArr = JSONArray()
                    value.forEach { entry -> entry?.let { listArr.put(it.toString()) } }
                    item.put("t", "STRING_SET").put("v", listArr)
                }
                is Enum<*> -> item.put("t", "STRING").put("v", value.name)
                else -> item.put("t", "STRING").put("v", value.toString())
            }
            arr.put(item)
        }
        return arr.toString()
    }

    fun decodeTypedMapJson(json: String): Map<String, Any?> {
        val result = LinkedHashMap<String, Any?>()
        if (json.isBlank()) return result
        val trimmed = json.trim()
        if (trimmed == "{}") return result
        runCatching {
            if (trimmed.startsWith("[")) {
                val arr = JSONArray(trimmed)
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val key = obj.optString("k")
                    if (key.isBlank()) continue
                    val type = obj.optString("t", "STRING")
                    val decoded: Any? = when (type) {
                        "BOOL" -> obj.optBoolean("v", false)
                        "INT" -> obj.optInt("v", 0)
                        "LONG" -> obj.optLong("v", 0L)
                        "DOUBLE" -> obj.optDouble("v", 0.0)
                        "STRING_SET" -> {
                            val sub = obj.optJSONArray("v") ?: JSONArray()
                            val set = LinkedHashSet<String>()
                            for (j in 0 until sub.length()) {
                                val s = sub.optString(j)
                                if (s.isNotBlank()) set.add(s)
                            }
                            set
                        }
                        else -> obj.optString("v", "")
                    }
                    result[key] = decoded
                }
            } else if (trimmed.startsWith("{")) {
                val obj = JSONObject(trimmed)
                val iter = obj.keys()
                while (iter.hasNext()) {
                    val key = iter.next()
                    if (!obj.isNull(key)) {
                        result[key] = obj.get(key)
                    }
                }
            }
        }
        return result
    }

    fun encodeRelationsJson(relations: Map<String, String>): String {
        val obj = JSONObject()
        relations.forEach { (k, v) ->
            if (v.isNotBlank()) obj.put(k, v)
        }
        return obj.toString()
    }

    fun decodeRelationsJson(json: String): Map<String, String> {
        val result = LinkedHashMap<String, String>()
        if (json.isBlank()) return result
        runCatching {
            val obj = JSONObject(json)
            val iter = obj.keys()
            while (iter.hasNext()) {
                val key = iter.next()
                val valStr = obj.optString(key, "")
                if (valStr.isNotBlank()) result[key] = valStr
            }
        }
        return result
    }

    fun encodeAttachmentsJson(attachments: Map<String, List<FormAttachment>>): String {
        val root = JSONObject()
        attachments.forEach { (fieldKey, items) ->
            val arr = JSONArray()
            items.forEach { att ->
                arr.put(
                    JSONObject().apply {
                        put("id", att.id)
                        put("uriOrPath", att.uriOrPath)
                        put("displayName", att.displayName)
                        put("kind", att.kind.name)
                        put("sizeBytes", att.sizeBytes)
                        put("addedAtMillis", att.addedAtMillis)
                    }
                )
            }
            root.put(fieldKey, arr)
        }
        return root.toString()
    }

    fun decodeAttachmentsJson(json: String): Map<String, List<FormAttachment>> {
        val result = LinkedHashMap<String, List<FormAttachment>>()
        if (json.isBlank()) return result
        val trimmed = json.trim()
        if (trimmed == "{}" || trimmed == "[]") return result
        runCatching {
            if (trimmed.startsWith("{")) {
                val root = JSONObject(trimmed)
                val iter = root.keys()
                while (iter.hasNext()) {
                    val fieldKey = iter.next()
                    val arr = root.optJSONArray(fieldKey) ?: continue
                    val list = mutableListOf<FormAttachment>()
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val uriOrPath = obj.optString("uriOrPath", "")
                        if (uriOrPath.isBlank()) continue
                        val kindName = obj.optString("kind", AttachmentKind.DOCUMENT.name)
                        val kind = AttachmentKind.entries.find { it.name == kindName } ?: AttachmentKind.DOCUMENT
                        list.add(
                            FormAttachment(
                                id = obj.optString("id", UUID.randomUUID().toString()),
                                uriOrPath = uriOrPath,
                                displayName = obj.optString("displayName", "attachment"),
                                kind = kind,
                                sizeBytes = obj.optLong("sizeBytes", 0L),
                                addedAtMillis = obj.optLong("addedAtMillis", System.currentTimeMillis())
                            )
                        )
                    }
                    if (list.isNotEmpty()) {
                        result[fieldKey] = list
                    }
                }
            }
        }
        return result
    }
}

@Composable
fun rememberFormDraftAutoSave(
    formType: FormType,
    engine: FormEngine,
    initialDraft: FormDraftEntity?,
    targetRecordId: Long?,
    formState: FormEngineState,
    properties: List<PropertyEntity> = emptyList(),
    units: List<UnitEntity> = emptyList(),
    languageCode: String = "ar",
    debounceMillis: Long = 350L,
    onAutoSaveDraft: ((DraftUpsertRequest) -> Unit)?
): FormDraftSessionController {
    val draftUuid = remember(initialDraft?.draftUuid, targetRecordId, formType) {
        initialDraft?.draftUuid ?: UUID.randomUUID().toString()
    }
    var hasSubmitted by remember(draftUuid) { mutableStateOf(false) }

    val latestCallback by rememberUpdatedState(onAutoSaveDraft)
    val latestState by rememberUpdatedState(formState)
    val latestProps by rememberUpdatedState(properties)
    val latestUnits by rememberUpdatedState(units)
    val latestLang by rememberUpdatedState(languageCode)

    fun buildRequest(): DraftUpsertRequest = DraftManager.buildRequestFromFormState(
        formType = formType,
        draftId = initialDraft?.id,
        draftUuid = draftUuid,
        targetRecordId = targetRecordId ?: initialDraft?.targetRecordId,
        state = latestState,
        properties = latestProps,
        units = latestUnits,
        languageCode = latestLang
    )

    val canPersistDraft = initialDraft != null ||
        (formState.isDirty && DraftManager.hasMeaningfulUserInput(formType, formState.snapshot))

    LaunchedEffect(formState.snapshot, canPersistDraft, hasSubmitted) {
        val cb = latestCallback ?: return@LaunchedEffect
        if (hasSubmitted || !canPersistDraft) return@LaunchedEffect
        delay(debounceMillis)
        if (!hasSubmitted) {
            cb(buildRequest())
        }
    }

    DisposableEffect(draftUuid) {
        onDispose {
            val cb = latestCallback ?: return@onDispose
            if (hasSubmitted) return@onDispose
            val current = latestState
            val shouldFlush = initialDraft != null ||
                (current.isDirty && DraftManager.hasMeaningfulUserInput(formType, current.snapshot))
            if (shouldFlush) {
                cb(buildRequest())
            }
        }
    }

    return remember(draftUuid, initialDraft?.id) {
        FormDraftSessionController(
            draftUuid = draftUuid,
            initialDraftId = initialDraft?.id,
            onMarkSubmitted = { hasSubmitted = true }
        )
    }
}
