package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.data.local.ExpenseCategory
import com.example.data.local.ExpenseEntity
import com.example.data.local.FormDraftEntity
import com.example.data.local.PropertyEntity
import com.example.data.local.UnitEntity
import com.example.forms.DraftManager
import com.example.forms.DraftUpsertRequest
import com.example.forms.ExpenseFormSchemaFactory
import com.example.forms.FormEngine
import com.example.forms.FormRenderer
import com.example.forms.FormType
import com.example.forms.SmartSelectableItem
import com.example.forms.SmartSelectionFieldBinding
import com.example.forms.rememberFormDraftAutoSave
import com.example.localization.formatUnitDisplayNumber
import com.example.localization.localizedLabel
import com.example.localization.tr
import com.example.ui.components.EmeraldFormBottomSheet
import com.example.ui.theme.LocalAppLanguage

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpenseFormSheet(
    existing: ExpenseEntity? = null,
    preselectedUnitId: Long? = null,
    defaultCategory: ExpenseCategory = ExpenseCategory.MAINTENANCE,
    properties: List<PropertyEntity>,
    units: List<UnitEntity>,
    initialDraft: FormDraftEntity? = null,
    onAutoSaveDraft: ((DraftUpsertRequest) -> Unit)? = null,
    onApproveWithDraft: ((draftId: Long?, draftUuid: String, entity: ExpenseEntity) -> Unit)? = null,
    onDismiss: () -> Unit,
    onSave: (ExpenseEntity) -> Unit
) {
    val lang = LocalAppLanguage.current
    val context = LocalContext.current

    val schema = remember(properties, units) {
        ExpenseFormSchemaFactory.createSchema(
            hasProperties = properties.isNotEmpty(),
            units = units
        )
    }

    val restoredDraft = remember(initialDraft?.id, initialDraft?.draftUuid) {
        initialDraft?.let { DraftManager.restoreDraft(it, context) }
    }

    val effectiveIsEdit = existing != null || (initialDraft?.targetRecordId != null)

    val engine = remember(existing?.id, preselectedUnitId, defaultCategory, initialDraft?.id, initialDraft?.draftUuid) {
        val initialSnap = restoredDraft?.snapshot ?: ExpenseFormSchemaFactory.initialSnapshot(
            existing = existing,
            preselectedUnitId = preselectedUnitId,
            defaultCategory = defaultCategory,
            properties = properties,
            units = units
        )
        FormEngine(
            schema = schema,
            initialSnapshot = initialSnap,
            isEditMode = effectiveIsEdit
        )
    }

    val formState by engine.state.collectAsState()
    val selectedPropertyId = formState.snapshot.longOrNull(ExpenseFormSchemaFactory.KEY_PROPERTY_ID)

    val draftSession = rememberFormDraftAutoSave(
        formType = FormType.EXPENSE,
        engine = engine,
        initialDraft = initialDraft,
        targetRecordId = existing?.id ?: initialDraft?.targetRecordId,
        formState = formState,
        properties = properties,
        units = units,
        languageCode = lang,
        onAutoSaveDraft = onAutoSaveDraft
    )

    val propertyItems = remember(properties, lang) {
        listOf(
            SmartSelectableItem(
                id = "",
                title = if (lang == "en") "Portfolio General" else "عام على المحفظة",
                subtitle = if (lang == "en") "Not tied to a specific building" else "مصروف عام غير مرتبط بمبنى محدد"
            )
        ) + properties.map { prop ->
            SmartSelectableItem(
                id = prop.id.toString(),
                title = prop.name,
                subtitle = prop.location,
                badge = prop.typeEnum.localizedLabel(lang)
            )
        }
    }

    val unitItems = remember(selectedPropertyId, units, lang) {
        val filtered = if (selectedPropertyId == null) {
            emptyList()
        } else {
            units.filter { it.propertyId == selectedPropertyId }
        }
        listOf(
            SmartSelectableItem(
                id = "",
                title = if (lang == "en") "Whole Property / Unspecified" else "كامل العقار / غير محدد",
                subtitle = if (lang == "en") "General building maintenance" else "صيانة عامة على مستوى العقار"
            )
        ) + filtered.map { u ->
            val num = formatUnitDisplayNumber(u.unitNumber, lang)
            val title = if (lang == "en") "Unit $num" else "وحدة $num"
            SmartSelectableItem(
                id = u.id.toString(),
                title = title,
                subtitle = u.floor,
                badge = u.statusEnum.localizedLabel(lang)
            )
        }
    }

    EmeraldFormBottomSheet(
        onDismiss = onDismiss,
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        FormRenderer(
            engine = engine,
            showStatusPill = initialDraft != null,
            smartSelectionBindings = mapOf(
                ExpenseFormSchemaFactory.KEY_PROPERTY_ID to SmartSelectionFieldBinding(
                    items = propertyItems,
                    selectedId = formState.snapshot.string(ExpenseFormSchemaFactory.KEY_PROPERTY_ID),
                    onSelect = { chosen ->
                        engine.updateValues(
                            mapOf(
                                ExpenseFormSchemaFactory.KEY_PROPERTY_ID to chosen.id,
                                ExpenseFormSchemaFactory.KEY_UNIT_ID to ""
                            )
                        )
                    }
                ),
                ExpenseFormSchemaFactory.KEY_UNIT_ID to SmartSelectionFieldBinding(
                    items = unitItems,
                    selectedId = formState.snapshot.string(ExpenseFormSchemaFactory.KEY_UNIT_ID),
                    onSelect = { chosen ->
                        engine.updateValue(ExpenseFormSchemaFactory.KEY_UNIT_ID, chosen.id)
                    }
                )
            ),
            onSubmitValid = { snapshot ->
                draftSession.markSubmitted()
                val resolvedExisting = existing ?: initialDraft?.targetRecordId?.let { targetId ->
                    ExpenseEntity(
                        id = targetId,
                        title = "",
                        amount = 0.0,
                        dateMillis = System.currentTimeMillis()
                    )
                }
                val entity = ExpenseFormSchemaFactory.toEntity(
                    snapshot = snapshot,
                    existing = resolvedExisting,
                    properties = properties,
                    units = units
                )
                if (onApproveWithDraft != null) {
                    onApproveWithDraft(draftSession.initialDraftId, draftSession.draftUuid, entity)
                } else {
                    onSave(entity)
                }
            }
        )
    }
}
