package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apartment
import androidx.compose.material.icons.rounded.AttachMoney
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.DoorFront
import androidx.compose.material.icons.rounded.Engineering
import androidx.compose.material.icons.rounded.Notes
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.ExpenseCategory
import com.example.data.local.ExpenseEntity
import com.example.data.local.ExpenseStatus
import com.example.data.local.PropertyEntity
import com.example.data.local.UnitEntity
import com.example.ui.components.EmeraldDatePickerDialog
import com.example.ui.components.EmeraldDropdownSelector
import com.example.ui.components.EmeraldFormBottomSheet
import com.example.ui.components.EmeraldTextField
import com.example.ui.theme.AppColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpenseFormSheet(
    existing: ExpenseEntity? = null,
    preselectedUnitId: Long? = null,
    defaultCategory: ExpenseCategory = ExpenseCategory.MAINTENANCE,
    properties: List<PropertyEntity>,
    units: List<UnitEntity>,
    onDismiss: () -> Unit,
    onSave: (ExpenseEntity) -> Unit
) {
    val colors = AppColors.current
    val initialUnit = remember(existing, preselectedUnitId, units) {
        existing?.unitId?.let { uid -> units.find { it.id == uid } }
            ?: preselectedUnitId?.let { uid -> units.find { it.id == uid } }
    }
    val initialProperty = remember(existing, initialUnit, properties) {
        (existing?.propertyId ?: initialUnit?.propertyId)?.let { pid -> properties.find { it.id == pid } }
            ?: properties.firstOrNull()
    }
    var title by remember { mutableStateOf(existing?.title ?: "") }
    var category by remember { mutableStateOf(existing?.categoryEnum ?: defaultCategory) }
    var selectedProperty by remember { mutableStateOf(initialProperty) }
    var selectedUnit by remember { mutableStateOf(initialUnit) }
    var amountText by remember { mutableStateOf(existing?.amount?.toString() ?: "") }
    var vendorName by remember { mutableStateOf(existing?.vendorName ?: "") }
    var status by remember { mutableStateOf(existing?.statusEnum ?: ExpenseStatus.PAID) }
    var dateMillis by remember { mutableLongStateOf(existing?.dateMillis ?: System.currentTimeMillis()) }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }
    var showDatePicker by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val availableUnits = remember(selectedProperty, units) {
        if (selectedProperty == null) emptyList() else units.filter { it.propertyId == selectedProperty!!.id }
    }
    val titleFocus = remember { FocusRequester() }
    val amountFocus = remember { FocusRequester() }
    val vendorFocus = remember { FocusRequester() }
    val notesFocus = remember { FocusRequester() }

    EmeraldFormBottomSheet(
        onDismiss = onDismiss,
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
            Text(
                text = if (existing == null) "تسجيل صيانة أو مصروف جديد" else "تعديل سجل المصروف",
                style = MaterialTheme.typography.headlineMedium,
                color = colors.textPrimary
            )

            EmeraldTextField(
                value = title,
                onValueChange = { title = it; errorMsg = null },
                label = "عنوان الصيانة / المصروف",
                placeholder = "مثال: صيانة مكيف أو فاتورة كهرباء",
                required = true,
                leadingIcon = Icons.Rounded.Build,
                imeAction = ImeAction.Next,
                focusRequester = titleFocus,
                nextFocusRequester = amountFocus,
                testTag = "expense_title_input"
            )

            EmeraldDropdownSelector(
                label = "التصنيف",
                selectedText = category.arabicLabel,
                options = ExpenseCategory.entries,
                optionLabel = { it.arabicLabel },
                onSelect = { category = it },
                leadingIcon = Icons.Rounded.Category
            )

            if (properties.isNotEmpty()) {
                EmeraldDropdownSelector(
                    label = "العقار المرتبط",
                    selectedText = selectedProperty?.name ?: "عام على المحفظة",
                    options = listOf<PropertyEntity?>(null) + properties,
                    optionLabel = { it?.name ?: "عام على المحفظة" },
                    onSelect = {
                        selectedProperty = it
                        selectedUnit = null
                    },
                    leadingIcon = Icons.Rounded.Apartment
                )
            }

            if (availableUnits.isNotEmpty()) {
                EmeraldDropdownSelector(
                    label = "الوحدة (اختياري)",
                    selectedText = selectedUnit?.unitNumber ?: "كامل العقار / غير محدد",
                    options = listOf<UnitEntity?>(null) + availableUnits,
                    optionLabel = { it?.let { u -> "وحدة ${u.unitNumber}" } ?: "كامل العقار / غير محدد" },
                    onSelect = { selectedUnit = it },
                    leadingIcon = Icons.Rounded.DoorFront
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                EmeraldTextField(
                    value = amountText,
                    onValueChange = { amountText = it; errorMsg = null },
                    label = "المبلغ",
                    placeholder = "500",
                    required = true,
                    keyboardType = KeyboardType.Decimal,
                    leadingIcon = Icons.Rounded.AttachMoney,
                    imeAction = ImeAction.Next,
                    focusRequester = amountFocus,
                    nextFocusRequester = vendorFocus,
                    modifier = Modifier.weight(1f),
                    testTag = "expense_amount_input"
                )
                DatePickerField(
                    label = "التاريخ",
                    dateMillis = dateMillis,
                    onClick = { showDatePicker = true },
                    modifier = Modifier.weight(1f)
                )
            }

            EmeraldTextField(
                value = vendorName,
                onValueChange = { vendorName = it },
                label = "اسم الفني / المورد",
                placeholder = "مثال: شركة الصيانة الحديثة",
                leadingIcon = Icons.Rounded.Engineering,
                imeAction = ImeAction.Next,
                focusRequester = vendorFocus,
                nextFocusRequester = notesFocus,
                testTag = "expense_vendor_input"
            )

            Text("الحالة", style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ExpenseStatus.entries.forEach { st ->
                    FilterChip(
                        selected = status == st,
                        onClick = { status = st },
                        label = { Text(st.arabicLabel) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = colors.primary.copy(alpha = 0.14f),
                            selectedLabelColor = colors.primary
                        )
                    )
                }
            }

            EmeraldTextField(
                value = notes,
                onValueChange = { notes = it },
                label = "ملاحظات",
                placeholder = "تفاصيل إضافية أو رقم الفاتورة",
                leadingIcon = Icons.Rounded.Notes,
                imeAction = ImeAction.Done,
                focusRequester = notesFocus,
                testTag = "expense_notes_input"
            )

            if (errorMsg != null) {
                Text(errorMsg!!, color = colors.error, style = MaterialTheme.typography.labelMedium)
            }

            Spacer(modifier = Modifier.height(4.dp))
            Button(
                onClick = {
                    val amount = amountText.toDoubleOrNull()
                    if (title.isBlank() || amount == null || amount <= 0.0) {
                        errorMsg = "يرجى إدخال العنوان والمبلغ الصحيح"
                    } else {
                        onSave(
                            ExpenseEntity(
                                id = existing?.id ?: 0L,
                                title = title.trim(),
                                category = category.name,
                                propertyId = selectedProperty?.id,
                                propertyNameSnapshot = selectedProperty?.name ?: "",
                                unitId = selectedUnit?.id,
                                unitNumberSnapshot = selectedUnit?.unitNumber ?: "",
                                amount = amount,
                                dateMillis = dateMillis,
                                vendorName = vendorName.trim(),
                                status = status.name,
                                notes = notes.trim()
                            )
                        )
                    }
                },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("save_expense_button")
            ) {
                Text(
                    text = if (existing == null) "حفظ الصيانة / المصروف" else "تحديث المصروف",
                    color = colors.onPrimary,
                    style = MaterialTheme.typography.titleMedium
                )
            }
    }

    if (showDatePicker) {
        EmeraldDatePickerDialog(
            title = "تاريخ الصيانة / المصروف",
            initialDateMillis = dateMillis,
            onDismiss = { showDatePicker = false },
            onConfirm = { pickedMillis ->
                dateMillis = pickedMillis
                showDatePicker = false
            }
        )
    }
}
