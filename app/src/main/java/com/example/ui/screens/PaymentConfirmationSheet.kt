package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apartment
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Notes
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.RequestQuote
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.local.CompanySettings
import com.example.data.local.ExtraPaymentLineItem
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentMethod
import com.example.data.local.PropertyEntity
import com.example.data.local.ScheduledInstallmentEntity
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.domain.payments.PaymentSequenceInfo
import com.example.domain.receipts.DocumentLanguage
import com.example.domain.receipts.ReceiptDocumentBuilder
import com.example.domain.receipts.ReceiptTemplateType
import com.example.localization.formatUnitDisplayNumber
import com.example.localization.lLang
import com.example.localization.localizeDefaultSystemText
import com.example.localization.localizedLabel
import com.example.localization.tr
import com.example.ui.components.EmeraldFormBottomSheet
import com.example.ui.components.EmeraldTextField
import com.example.ui.components.emeraldFilterChipBorder
import com.example.ui.components.emeraldFilterChipColors
import com.example.ui.components.receipts.ReceiptTemplatePreviewCard
import com.example.ui.theme.AppColors
import com.example.ui.theme.LocalAppLanguage
import com.example.utils.Formatters
import com.example.utils.SoundEffects
import java.io.File
import kotlin.math.round

private enum class PaymentConfirmationStage {
    FORM,
    SUCCESS_ANIMATION,
    RECEIPT_PREVIEW
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PaymentConfirmationSheet(
    payments: List<PaymentEntity>,
    currency: String,
    settings: CompanySettings = CompanySettings(),
    tenantPhone: String = "",
    onDismiss: () -> Unit,
    onConfirm: (
        sourcePayments: List<PaymentEntity>,
        extraItems: List<ExtraPaymentLineItem>,
        isPartial: Boolean,
        paidAmount: Double,
        paymentMethod: PaymentMethod,
        notes: String,
        onResult: (PaymentEntity) -> Unit
    ) -> Unit,
    onShareReceipt: (PaymentEntity) -> Unit = {},
    onDownloadReceipt: (PaymentEntity) -> Unit = {},
    sequenceInfo: PaymentSequenceInfo? = null,
    tenantEntity: TenantEntity? = null,
    propertyEntity: PropertyEntity? = null,
    unitEntity: UnitEntity? = null,
    linkedUnits: List<UnitEntity> = emptyList(),
    linkedInstallment: ScheduledInstallmentEntity? = null,
    remainingBalanceAmount: Double = 0.0,
    activeEmployeeName: String = "",
    onShareReceiptWithOptions: ((PaymentEntity, ReceiptTemplateType, DocumentLanguage, Boolean) -> Unit)? = null,
    onDownloadReceiptWithOptions: ((PaymentEntity, ReceiptTemplateType, DocumentLanguage, Boolean) -> Unit)? = null,
    confirmErrorEvent: Pair<Long, String>? = null,
    resolvedRemainingByPaymentId: Map<Long, Double> = emptyMap()
) {
    if (payments.isEmpty()) return
    val colors = AppColors.current
    val lang = LocalAppLanguage.current
    val context = LocalContext.current

    val primary = payments.first()
    val baseTotal = remember(payments, resolvedRemainingByPaymentId) {
        round(
            payments.sumOf { p ->
                (resolvedRemainingByPaymentId[p.id] ?: p.amount).coerceAtLeast(0.0)
            } * 100.0
        ) / 100.0
    }
    val extraItems = remember { mutableStateListOf<ExtraPaymentLineItem>() }
    val extrasTotal = round(extraItems.sumOf { it.amount } * 100.0) / 100.0
    val grandTotal = (round((baseTotal + extrasTotal) * 100.0) / 100.0).coerceAtLeast(0.0)

    var stage by remember { mutableStateOf(PaymentConfirmationStage.FORM) }
    var isSubmitting by remember { mutableStateOf(false) }
    var confirmedReceipt by remember { mutableStateOf<PaymentEntity?>(null) }
    var confirmedSourcePayments by remember { mutableStateOf<List<PaymentEntity>>(emptyList()) }
    var confirmedExtraItems by remember { mutableStateOf<List<ExtraPaymentLineItem>>(emptyList()) }
    var confirmedRemainingBalance by remember { mutableStateOf<Double?>(null) }

    var showExtraComposer by remember { mutableStateOf(false) }
    var extraTitleInput by remember { mutableStateOf("") }
    var extraAmountInput by remember { mutableStateOf("") }
    var extraError by remember { mutableStateOf<String?>(null) }

    var isPartial by remember { mutableStateOf(false) }
    var partialAmountInput by remember { mutableStateOf("") }
    var selectedMethod by remember(primary.id) { mutableStateOf(primary.methodEnum) }
    var notesInput by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(confirmErrorEvent) {
        confirmErrorEvent?.let { (_, msg) ->
            isSubmitting = false
            validationError = msg
        }
    }

    LaunchedEffect(payments) {
        if (stage == PaymentConfirmationStage.FORM) {
            isSubmitting = false
            validationError = null
        }
    }

    val parsedPartial = partialAmountInput.trim().replace(',', '.').toDoubleOrNull()
    val effectivePaid = if (isPartial) {
        parsedPartial?.let { round(it * 100.0) / 100.0 } ?: 0.0
    } else {
        grandTotal
    }
    val remainingDebt = if (isPartial) {
        (round((grandTotal - effectivePaid) * 100.0) / 100.0).coerceAtLeast(0.0)
    } else {
        0.0
    }

    val payerHeadline = remember(payments) {
        val names = payments.map { it.tenantNameSnapshot.trim() }.filter { it.isNotBlank() }.distinct()
        when {
            names.isEmpty() -> primary.tenantNameSnapshot
            names.size == 1 -> names.first()
            else -> names.joinToString(" • ")
        }
    }
    val unitHeadline = remember(primary, lang) {
        val unitText = primary.unitNumberSnapshot.takeIf { it.isNotBlank() }?.let {
            val formatted = formatUnitDisplayNumber(it, lang)
            if (lang == "en") "Unit $formatted" else "وحدة $formatted"
        } ?: ""
        listOf(primary.propertyNameSnapshot, unitText).filter { it.isNotBlank() }.joinToString(" • ")
    }

    EmeraldFormBottomSheet(
        onDismiss = onDismiss,
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        AnimatedContent(
            targetState = stage,
            transitionSpec = {
                (fadeIn(tween(220)) togetherWith fadeOut(tween(180)))
            },
            label = "payment_confirmation_stage"
        ) { currentStage ->
            when (currentStage) {
                PaymentConfirmationStage.FORM -> {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Header without close X button
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = if (payments.size > 1) {
                                    if (lang == "en") "Confirm Unified Batch (${payments.size})" else "تأكيد الدفع الموحد (${payments.size} سندات)"
                                } else {
                                    tr("تأكيد الدفع وإصدار الإيصال", "Confirm Payment & Issue Receipt")
                                },
                                style = MaterialTheme.typography.headlineMedium,
                                color = colors.textPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = listOf(payerHeadline, unitHeadline).filter { it.isNotBlank() }.joinToString(" • "),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textMuted,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        // Breakdown of included receipts if more than 1 or single ref
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = colors.canvasBg,
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = if (payments.size > 1) {
                                        tr("السندات المدمجة في إيصال واحد", "Receipts Combined in One Voucher")
                                    } else {
                                        tr("تفاصيل السند", "Receipt Details")
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.textMuted
                                )
                                payments.forEach { p ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "${p.receiptNumber.ifBlank { "#${p.id}" }} • ${p.categoryEnum.localizedLabel(lang)}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = colors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        val displayAmount = resolvedRemainingByPaymentId[p.id] ?: p.amount
                                        Text(
                                            text = Formatters.formatAmount(displayAmount, currency),
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color = colors.textPrimary
                                        )
                                    }
                                }
                            }
                        }

                        // Main Amount Card + '+' Icon to add extra line items
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = colors.primaryAccent.copy(alpha = 0.08f),
                            border = BorderStroke(1.5.dp, colors.primaryAccent.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = tr("إجمالي مبلغ الإيصال", "Total Receipt Amount"),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = colors.textMuted
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = Formatters.formatAmount(grandTotal, currency),
                                            style = MaterialTheme.typography.headlineLarge,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = colors.primaryAccent,
                                            modifier = Modifier.testTag("payment_confirm_total_amount")
                                        )
                                        if (extrasTotal > 0.0) {
                                            Text(
                                                text = if (lang == "en") {
                                                    "Base ${Formatters.formatAmount(baseTotal, currency)} + Additions ${Formatters.formatAmount(extrasTotal, currency)}"
                                                } else {
                                                    "الأساسي ${Formatters.formatAmount(baseTotal, currency)} + إضافات ${Formatters.formatAmount(extrasTotal, currency)}"
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.textMuted
                                            )
                                        }
                                    }

                                    FilledTonalIconButton(
                                        onClick = {
                                            showExtraComposer = !showExtraComposer
                                            extraError = null
                                        },
                                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                                            containerColor = colors.primary,
                                            contentColor = colors.onPrimary
                                        ),
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("payment_confirm_add_item_button")
                                    ) {
                                        Icon(
                                            imageVector = if (showExtraComposer) Icons.Rounded.Close else Icons.Rounded.Add,
                                            contentDescription = tr("إضافة بند إضافي للإيصال", "Add extra item to receipt")
                                        )
                                    }
                                }

                                // Inline composer for adding extra charges/items to same receipt
                                AnimatedVisibility(
                                    visible = showExtraComposer,
                                    enter = expandVertically() + fadeIn(),
                                    exit = shrinkVertically() + fadeOut()
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = colors.surface,
                                        border = BorderStroke(1.dp, colors.border),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Text(
                                                text = tr("إضافة بند جديد ليظهر في نفس الإيصال", "Add item to include in the same receipt"),
                                                style = MaterialTheme.typography.labelLarge,
                                                color = colors.textPrimary,
                                                fontWeight = FontWeight.Bold
                                            )
                                            val presets = if (lang == "en") {
                                                listOf("Maintenance", "Water / Electricity", "Cleaning", "Admin Fee")
                                            } else {
                                                listOf("صيانة", "كهرباء ومياه", "نظافة", "رسوم إدارية")
                                            }
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .horizontalScroll(rememberScrollState()),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                presets.forEach { preset ->
                                                    FilterChip(
                                                        selected = extraTitleInput == preset,
                                                        onClick = { extraTitleInput = preset },
                                                        label = { Text(preset, style = MaterialTheme.typography.labelSmall) },
                                                        colors = emeraldFilterChipColors(),
                                                        border = emeraldFilterChipBorder(extraTitleInput == preset)
                                                    )
                                                }
                                            }
                                            EmeraldTextField(
                                                value = extraTitleInput,
                                                onValueChange = { extraTitleInput = it; extraError = null },
                                                label = tr("بيان البند الإضافي", "Extra Item Label"),
                                                placeholder = tr("مثال: فاتورة مياه أو صيانة", "e.g. Water bill or repair"),
                                                imeAction = ImeAction.Next,
                                                testTag = "payment_confirm_extra_title_input"
                                            )
                                            EmeraldTextField(
                                                value = extraAmountInput,
                                                onValueChange = { extraAmountInput = it; extraError = null },
                                                label = tr("مبلغ البند", "Item Amount"),
                                                placeholder = "150",
                                                keyboardType = KeyboardType.Decimal,
                                                imeAction = ImeAction.Done,
                                                testTag = "payment_confirm_extra_amount_input"
                                            )
                                            if (extraError != null) {
                                                Text(extraError!!, style = MaterialTheme.typography.labelSmall, color = colors.error)
                                            }
                                            Button(
                                                onClick = {
                                                    val amt = extraAmountInput.trim().replace(',', '.').toDoubleOrNull()
                                                    if (amt == null || amt <= 0.0) {
                                                        extraError = lLang(lang, "أدخل مبلغاً صحيحاً أكبر من صفر", "Enter a valid amount greater than zero")
                                                    } else {
                                                        val cleanTitle = extraTitleInput.trim().ifBlank {
                                                            lLang(lang, "بند إضافي", "Additional Item")
                                                        }
                                                        extraItems.add(ExtraPaymentLineItem(title = cleanTitle, amount = round(amt * 100.0) / 100.0))
                                                        extraTitleInput = ""
                                                        extraAmountInput = ""
                                                        extraError = null
                                                        showExtraComposer = false
                                                        validationError = null
                                                    }
                                                },
                                                shape = RoundedCornerShape(10.dp),
                                                colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(48.dp)
                                                    .testTag("payment_confirm_extra_save_button")
                                            ) {
                                                Icon(Icons.Rounded.Add, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(18.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(tr("إضافة للإيصال", "Add to Receipt"), color = colors.onPrimary)
                                            }
                                        }
                                    }
                                }

                                // Added extra items list
                                if (extraItems.isNotEmpty()) {
                                    HorizontalDivider(color = colors.border)
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        extraItems.forEachIndexed { idx, item ->
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = colors.surface,
                                                border = BorderStroke(1.dp, colors.border),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Text(
                                                        text = "+ ${item.title}",
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        color = colors.textPrimary,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    Text(
                                                        text = Formatters.formatAmount(item.amount, currency),
                                                        style = MaterialTheme.typography.labelLarge,
                                                        fontWeight = FontWeight.Bold,
                                                        color = colors.primaryAccent
                                                    )
                                                    IconButton(
                                                        onClick = { extraItems.removeAt(idx) },
                                                        modifier = Modifier.minimumInteractiveComponentSize()
                                                    ) {
                                                        Icon(
                                                            Icons.Rounded.DeleteOutline,
                                                            contentDescription = tr("إزالة البند", "Remove item"),
                                                            tint = colors.error,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Full vs Partial Payment Selector
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = tr("نطاق السداد", "Payment Scope"),
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.textPrimary
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                ScopeOptionCard(
                                    selected = !isPartial,
                                    icon = Icons.Rounded.CheckCircle,
                                    title = tr("كامل", "Full"),
                                    subtitle = Formatters.formatAmount(grandTotal, currency),
                                    onClick = {
                                        isPartial = false
                                        validationError = null
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("payment_confirm_mode_full")
                                )
                                ScopeOptionCard(
                                    selected = isPartial,
                                    icon = Icons.Rounded.PieChart,
                                    title = tr("جزء", "Partial"),
                                    subtitle = tr("تحديد مبلغ ومدفوع جزئي", "Custom partial amount"),
                                    onClick = {
                                        isPartial = true
                                        validationError = null
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("payment_confirm_mode_partial")
                                )
                            }
                        }

                        // Partial amount input + live difference / debt card
                        AnimatedVisibility(
                            visible = isPartial,
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut()
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                EmeraldTextField(
                                    value = partialAmountInput,
                                    onValueChange = {
                                        partialAmountInput = it
                                        validationError = null
                                    },
                                    label = tr("المبلغ المدفوع الآن", "Amount Paid Now"),
                                    placeholder = tr("أدخل المبلغ المستلم فعلياً", "Enter received amount"),
                                    required = true,
                                    keyboardType = KeyboardType.Decimal,
                                    leadingIcon = Icons.Rounded.Payments,
                                    imeAction = ImeAction.Next,
                                    testTag = "payment_confirm_partial_input"
                                )

                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = colors.amberBackground,
                                    border = BorderStroke(1.dp, colors.amberBorder),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("payment_confirm_remaining_debt_card")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(
                                                    Icons.Rounded.RequestQuote,
                                                    contentDescription = null,
                                                    tint = colors.amberText,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = tr("الفرق المتبقي على القسط", "Remaining Installment Balance"),
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = colors.amberText
                                                )
                                            }
                                            Text(
                                                text = Formatters.formatAmount(remainingDebt, currency),
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = colors.error
                                            )
                                        }
                                        Text(
                                            text = tr(
                                                "سيُصدر إيصال بالمبلغ المدفوع الآن، ويبقى الفرق المتبقي على نفس السند والقسط الأصلي دون تكرار التزام.",
                                                "A receipt will be issued for the amount paid now, and the remaining balance stays on the same original receipt and installment without duplicate debt."
                                            ),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.amberText.copy(alpha = 0.9f)
                                        )
                                    }
                                }
                            }
                        }

                        // Payment Method Icon Cards (Cash, Bank Transfer, Ejar Platform + Secondary Mada/Cheque)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = tr("طريقة الدفع", "Payment Method"),
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.textPrimary
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                PaymentMethodIconCard(
                                    selected = selectedMethod == PaymentMethod.CASH,
                                    icon = Icons.Rounded.Payments,
                                    label = tr("كاش", "Cash"),
                                    onClick = { selectedMethod = PaymentMethod.CASH },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("payment_method_cash")
                                )
                                PaymentMethodIconCard(
                                    selected = selectedMethod == PaymentMethod.BANK_TRANSFER,
                                    icon = Icons.Rounded.AccountBalance,
                                    label = tr("تحويل", "Transfer"),
                                    onClick = { selectedMethod = PaymentMethod.BANK_TRANSFER },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("payment_method_transfer")
                                )
                                PaymentMethodIconCard(
                                    selected = selectedMethod == PaymentMethod.EJAR_PLATFORM,
                                    icon = Icons.Rounded.Apartment,
                                    label = tr("عبر منصة إيجار", "Ejar Platform"),
                                    onClick = { selectedMethod = PaymentMethod.EJAR_PLATFORM },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("payment_method_ejar")
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf(PaymentMethod.MADA, PaymentMethod.CHEQUE).forEach { secondaryMethod ->
                                    val isSel = selectedMethod == secondaryMethod
                                    val icon = if (secondaryMethod == PaymentMethod.MADA) Icons.Rounded.CreditCard else Icons.Rounded.ReceiptLong
                                    FilterChip(
                                        selected = isSel,
                                        onClick = { selectedMethod = secondaryMethod },
                                        label = { Text(secondaryMethod.localizedLabel(lang)) },
                                        leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                        colors = emeraldFilterChipColors(),
                                        border = emeraldFilterChipBorder(isSel),
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }

                        // Notes Input
                        EmeraldTextField(
                            value = notesInput,
                            onValueChange = { notesInput = it },
                            label = tr("الملاحظات", "Notes"),
                            placeholder = tr("أضف أي ملاحظات تظهر في الإيصال (اختياري)", "Add notes for the receipt (optional)"),
                            leadingIcon = Icons.Rounded.Notes,
                            imeAction = ImeAction.Done,
                            testTag = "payment_confirm_notes_input"
                        )

                        if (validationError != null) {
                            Text(
                                text = validationError!!,
                                color = colors.error,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }

                        // Action Buttons
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = onDismiss,
                                enabled = !isSubmitting,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, colors.border),
                                modifier = Modifier
                                    .weight(0.35f)
                                    .height(54.dp)
                            ) {
                                Text(tr("إلغاء", "Cancel"), color = colors.textMuted)
                            }
                            Button(
                                enabled = !isSubmitting,
                                onClick = {
                                    if (isPartial) {
                                        val p = parsedPartial
                                        when {
                                            p == null || p <= 0.0 -> {
                                                validationError = lLang(
                                                    lang,
                                                    "يرجى إدخال المبلغ المدفوع أكبر من صفر.",
                                                    "Please enter a paid amount greater than zero."
                                                )
                                                return@Button
                                            }
                                            p >= grandTotal -> {
                                                validationError = lLang(
                                                    lang,
                                                    "للسداد الجزئي يجب أن يكون المبلغ أقل من الإجمالي (${Formatters.formatAmount(grandTotal, currency)})، أو اختر كامل.",
                                                    "Partial amount must be less than total (${Formatters.formatAmount(grandTotal, currency)}), or select Full."
                                                )
                                                return@Button
                                            }
                                        }
                                    }
                                    if (grandTotal <= 0.0) {
                                        validationError = lLang(lang, "إجمالي المبلغ يجب أن يكون أكبر من صفر.", "Total amount must be greater than zero.")
                                        return@Button
                                    }
                                    validationError = null
                                    isSubmitting = true
                                    SoundEffects.playPaymentSound(context)
                                    val submittedSources = payments.toList()
                                    val submittedExtras = extraItems.toList()
                                    val submittedRemaining = (remainingBalanceAmount + remainingDebt).let {
                                        kotlin.math.round(it * 100.0) / 100.0
                                    }
                                    onConfirm(
                                        submittedSources,
                                        submittedExtras,
                                        isPartial,
                                        effectivePaid,
                                        selectedMethod,
                                        notesInput.trim()
                                    ) { issuedReceipt ->
                                        confirmedSourcePayments = submittedSources
                                        confirmedExtraItems = submittedExtras
                                        confirmedRemainingBalance = submittedRemaining
                                        confirmedReceipt = issuedReceipt
                                        isSubmitting = false
                                        stage = PaymentConfirmationStage.SUCCESS_ANIMATION
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                                modifier = Modifier
                                    .weight(0.65f)
                                    .height(54.dp)
                                    .testTag("payment_confirm_submit_button")
                            ) {
                                if (isSubmitting) {
                                    CircularProgressIndicator(
                                        color = colors.onPrimary,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(20.dp)
                                    )
                                } else {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(20.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (effectivePaid > 0.0) {
                                            "${tr("تأكيد الدفع", "Confirm Payment")} (${Formatters.formatAmount(effectivePaid, currency)})"
                                        } else {
                                            tr("تأكيد الدفع", "Confirm Payment")
                                        },
                                        color = colors.onPrimary,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                PaymentConfirmationStage.SUCCESS_ANIMATION -> {
                    val receipt = confirmedReceipt ?: primary
                    PaymentSuccessAnimationContent(
                        receipt = receipt,
                        currency = currency,
                        onDone = onDismiss,
                        onShare = { stage = PaymentConfirmationStage.RECEIPT_PREVIEW }
                    )
                }

                PaymentConfirmationStage.RECEIPT_PREVIEW -> {
                    val receipt = confirmedReceipt ?: primary
                    ConfirmedReceiptPreviewContent(
                        receipt = receipt,
                        tenantPhone = tenantPhone,
                        settings = settings,
                        sequenceInfo = sequenceInfo,
                        tenantEntity = tenantEntity,
                        propertyEntity = propertyEntity,
                        unitEntity = unitEntity,
                        linkedUnits = linkedUnits,
                        linkedInstallment = linkedInstallment,
                        remainingBalanceAmount = confirmedRemainingBalance ?: remainingBalanceAmount,
                        activeEmployeeName = activeEmployeeName,
                        sourcePayments = confirmedSourcePayments,
                        extraItems = confirmedExtraItems,
                        onSendSms = {
                            val unitDisplay = receipt.unitNumberSnapshot.takeIf { it.isNotBlank() }?.let {
                                val formatted = formatUnitDisplayNumber(it, lang)
                                if (lang == "en") "Unit $formatted" else "وحدة $formatted"
                            } ?: ""
                            val locationLine = listOf(receipt.propertyNameSnapshot, unitDisplay)
                                .filter { it.isNotBlank() }
                                .joinToString(" - ")
                            val smsBody = if (lang == "en") {
                                buildString {
                                    appendLine("Payment Receipt #${receipt.receiptNumber}")
                                    appendLine("Tenant: ${receipt.tenantNameSnapshot}")
                                    if (locationLine.isNotBlank()) appendLine("Unit: $locationLine")
                                    appendLine("Amount Paid: ${Formatters.formatAmount(receipt.amount, settings.currencySymbol)}")
                                    appendLine("Method: ${receipt.methodEnum.localizedLabel(lang)}")
                                    append("Thank you.")
                                }
                            } else {
                                buildString {
                                    appendLine("سند قبض مالي رقم ${receipt.receiptNumber}")
                                    appendLine("المستأجر: ${receipt.tenantNameSnapshot}")
                                    if (locationLine.isNotBlank()) appendLine("الوحدة: $locationLine")
                                    appendLine("المبلغ المدفوع: ${Formatters.formatAmount(receipt.amount, settings.currencySymbol)}")
                                    appendLine("طريقة الدفع: ${receipt.methodEnum.localizedLabel(lang)}")
                                    append("شكراً لتعاونكم.")
                                }
                            }
                            val smsUri = Uri.parse("smsto:${Uri.encode(tenantPhone.trim())}")
                            val smsIntent = Intent(Intent.ACTION_SENDTO, smsUri).apply {
                                putExtra("sms_body", smsBody)
                            }
                            runCatching {
                                context.startActivity(smsIntent)
                            }.onFailure {
                                Toast.makeText(
                                    context,
                                    lLang(lang, "لا يوجد تطبيق رسائل نصية متاح", "No SMS app available"),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        },
                        onShareWithTenant = { tpl, docLang, asImage ->
                            if (onShareReceiptWithOptions != null) {
                                onShareReceiptWithOptions(receipt, tpl, docLang, asImage)
                            } else {
                                onShareReceipt(receipt)
                            }
                        },
                        onDownload = { tpl, docLang, asImage ->
                            if (onDownloadReceiptWithOptions != null) {
                                onDownloadReceiptWithOptions(receipt, tpl, docLang, asImage)
                            } else {
                                onDownloadReceipt(receipt)
                            }
                        },
                        onDone = onDismiss
                    )
                }
            }
        }
    }
}

@Composable
private fun PaymentSuccessAnimationContent(
    receipt: PaymentEntity,
    currency: String,
    onDone: () -> Unit,
    onShare: () -> Unit
) {
    val colors = AppColors.current
    val lang = LocalAppLanguage.current

    val circleScale = remember { Animatable(0.55f) }
    val ringSweep = remember { Animatable(0f) }
    val checkProgress = remember { Animatable(0f) }

    LaunchedEffect(receipt.id) {
        circleScale.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMediumLow
            )
        )
    }
    LaunchedEffect(receipt.id) {
        ringSweep.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing)
        )
        checkProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing)
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .testTag("payment_success_stage"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Spacer(modifier = Modifier.height(8.dp))

        // Payment Circle + Animated Checkmark
        Box(
            modifier = Modifier
                .size(128.dp)
                .graphicsLayer {
                    scaleX = circleScale.value
                    scaleY = circleScale.value
                },
            contentAlignment = Alignment.Center
        ) {
            val haloColor = colors.successBg
            val circleColor = colors.primaryAccent
            val checkColor = colors.onPrimary

            Canvas(modifier = Modifier.size(124.dp)) {
                val strokePx = 6.dp.toPx()
                val arcInset = strokePx / 2f
                val arcSize = Size(size.width - strokePx, size.height - strokePx)

                // Soft outer halo ring
                drawCircle(
                    color = haloColor,
                    radius = size.minDimension / 2f
                )

                // Filled circle scaled cleanly with ringSweep
                drawCircle(
                    color = circleColor.copy(alpha = 0.14f + 0.86f * ringSweep.value),
                    radius = (size.minDimension / 2f - 10.dp.toPx()) * ringSweep.value.coerceAtLeast(0.15f)
                )

                // Animated outer ring sweep
                drawArc(
                    color = circleColor,
                    startAngle = -90f,
                    sweepAngle = 360f * ringSweep.value,
                    useCenter = false,
                    topLeft = Offset(arcInset, arcInset),
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )

                // Progressive two-segment checkmark stroke
                val progress = checkProgress.value
                if (progress > 0f) {
                    val w = size.width
                    val h = size.height
                    val p1 = Offset(w * 0.30f, h * 0.52f)
                    val p2 = Offset(w * 0.44f, h * 0.66f)
                    val p3 = Offset(w * 0.72f, h * 0.36f)
                    val checkStroke = 7.dp.toPx()

                    val firstSegFraction = (progress / 0.42f).coerceIn(0f, 1f)
                    val firstEnd = Offset(
                        x = p1.x + (p2.x - p1.x) * firstSegFraction,
                        y = p1.y + (p2.y - p1.y) * firstSegFraction
                    )
                    drawLine(
                        color = checkColor,
                        start = p1,
                        end = firstEnd,
                        strokeWidth = checkStroke,
                        cap = StrokeCap.Round
                    )

                    if (progress > 0.42f) {
                        val secondSegFraction = ((progress - 0.42f) / 0.58f).coerceIn(0f, 1f)
                        val secondEnd = Offset(
                            x = p2.x + (p3.x - p2.x) * secondSegFraction,
                            y = p2.y + (p3.y - p2.y) * secondSegFraction
                        )
                        drawLine(
                            color = checkColor,
                            start = p2,
                            end = secondEnd,
                            strokeWidth = checkStroke,
                            cap = StrokeCap.Round
                        )
                    }
                }
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = tr("تم تأكيد الدفع بنجاح", "Payment Confirmed Successfully"),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary,
                textAlign = TextAlign.Center
            )
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = colors.successBg,
                border = BorderStroke(1.dp, colors.successBorder)
            ) {
                Text(
                    text = if (lang == "en") {
                        "Receipt #${receipt.receiptNumber} • ${Formatters.formatAmount(receipt.amount, currency)}"
                    } else {
                        "إيصال رقم ${receipt.receiptNumber} • ${Formatters.formatAmount(receipt.amount, currency)}"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = colors.successText,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }
            if (receipt.tenantNameSnapshot.isNotBlank()) {
                Text(
                    text = receipt.tenantNameSnapshot,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textMuted,
                    textAlign = TextAlign.Center
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onDone,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp)
                    .testTag("payment_success_done_button")
            ) {
                Text(
                    text = tr("تم", "Done"),
                    color = colors.textPrimary,
                    fontWeight = FontWeight.Bold
                )
            }
            Button(
                onClick = onShare,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp)
                    .testTag("payment_success_share_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Share,
                    contentDescription = null,
                    tint = colors.onPrimary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = tr("مشاركة", "Share"),
                    color = colors.onPrimary,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun ConfirmedReceiptPreviewContent(
    receipt: PaymentEntity,
    tenantPhone: String,
    settings: CompanySettings,
    sequenceInfo: PaymentSequenceInfo? = null,
    tenantEntity: TenantEntity? = null,
    propertyEntity: PropertyEntity? = null,
    unitEntity: UnitEntity? = null,
    linkedUnits: List<UnitEntity> = emptyList(),
    linkedInstallment: ScheduledInstallmentEntity? = null,
    remainingBalanceAmount: Double = 0.0,
    activeEmployeeName: String = "",
    sourcePayments: List<PaymentEntity> = emptyList(),
    extraItems: List<ExtraPaymentLineItem> = emptyList(),
    onSendSms: () -> Unit,
    onShareWithTenant: (ReceiptTemplateType, DocumentLanguage, Boolean) -> Unit,
    onDownload: (ReceiptTemplateType, DocumentLanguage, Boolean) -> Unit,
    onDone: () -> Unit
) {
    val colors = AppColors.current
    val lang = LocalAppLanguage.current

    val selectedTemplate = remember(settings.receiptTemplateStyle, settings.receiptDefaultShareTemplate) {
        if (settings.receiptDefaultShareTemplate != "FOLLOW_DEFAULT") {
            ReceiptTemplateType.resolve(settings.receiptDefaultShareTemplate)
        } else {
            ReceiptTemplateType.resolve(settings.receiptTemplateStyle)
        }
    }
    val selectedDocLang = remember(settings.receiptDocumentLanguage, settings.languageCode) {
        DocumentLanguage.fromSetting(settings.receiptDocumentLanguage, settings.languageCode)
    }
    var exportAsImage by remember(settings.receiptDefaultShareFormat) {
        mutableStateOf(settings.receiptDefaultShareFormat.equals("IMAGE", ignoreCase = true))
    }

    val effectiveTenant = remember(tenantEntity, tenantPhone, receipt) {
        tenantEntity ?: if (tenantPhone.isNotBlank()) {
            TenantEntity(
                id = receipt.tenantId ?: 0L,
                fullName = receipt.tenantNameSnapshot,
                primaryPhone = tenantPhone,
                leaseStartMillis = 0L,
                leaseEndMillis = 0L,
                rentAmount = 0.0
            )
        } else null
    }

    val previewData = remember(
        receipt,
        settings,
        sequenceInfo,
        effectiveTenant,
        propertyEntity,
        unitEntity,
        linkedUnits,
        linkedInstallment,
        remainingBalanceAmount,
        activeEmployeeName,
        sourcePayments,
        extraItems,
        selectedTemplate,
        selectedDocLang
    ) {
        ReceiptDocumentBuilder.build(
            payment = receipt,
            settings = settings,
            sequenceInfo = sequenceInfo,
            tenant = effectiveTenant,
            property = propertyEntity,
            unit = unitEntity,
            linkedUnits = linkedUnits,
            linkedInstallment = linkedInstallment,
            remainingBalanceAmount = remainingBalanceAmount,
            activeEmployeeName = activeEmployeeName,
            sourcePayments = sourcePayments,
            extraItems = extraItems,
            templateOverride = selectedTemplate,
            languageOverride = selectedDocLang
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("payment_receipt_preview_stage"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = tr("معاينة الإيصال", "Receipt Preview"),
            style = MaterialTheme.typography.headlineMedium,
            color = colors.textPrimary,
            fontWeight = FontWeight.Bold
        )

        // Export Format Switcher (PDF / Image) — template & language come strictly from Settings
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = !exportAsImage,
                onClick = { exportAsImage = false },
                label = { Text("PDF") },
                colors = emeraldFilterChipColors(),
                border = emeraldFilterChipBorder(!exportAsImage)
            )
            FilterChip(
                selected = exportAsImage,
                onClick = { exportAsImage = true },
                label = { Text(tr("صورة", "Image")) },
                colors = emeraldFilterChipColors(),
                border = emeraldFilterChipBorder(exportAsImage)
            )
        }

        ReceiptTemplatePreviewCard(
            data = previewData,
            modifier = Modifier.fillMaxWidth()
        )

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = onSendSms,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("receipt_preview_sms_button")
            ) {
                Icon(Icons.Rounded.Sms, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = tr("إرساله كرسالة نصية للمستأجر", "Send as SMS to Tenant"),
                    color = colors.onPrimary,
                    fontWeight = FontWeight.Bold
                )
            }

            OutlinedButton(
                onClick = { onShareWithTenant(selectedTemplate, selectedDocLang, exportAsImage) },
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.2.dp, colors.primaryAccent),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("receipt_preview_share_button")
            ) {
                Icon(Icons.Rounded.Share, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (exportAsImage) tr("مشاركة الإيصال كصورة", "Share Receipt Image") else tr("مشاركة الإيصال مع المستأجر", "Share Receipt with Tenant"),
                    color = colors.primaryAccent,
                    fontWeight = FontWeight.Bold
                )
            }

            OutlinedButton(
                onClick = { onDownload(selectedTemplate, selectedDocLang, exportAsImage) },
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("receipt_preview_download_button")
            ) {
                Icon(Icons.Rounded.Download, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (exportAsImage) tr("تحميل الإيصال كصورة", "Download Receipt Image") else tr("تحميل الإيصال", "Download Receipt"),
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold
                )
            }

            TextButton(
                onClick = onDone,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("receipt_preview_done_button")
            ) {
                Text(
                    text = tr("تم", "Done"),
                    color = colors.textMuted,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun ConfirmationReceiptRow(label: String, value: String) {
    val colors = AppColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textMuted,
            modifier = Modifier.padding(end = 8.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            color = colors.textPrimary,
            textAlign = TextAlign.End
        )
    }
}

@Composable
private fun ScopeOptionCard(
    selected: Boolean,
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) colors.primaryAccent.copy(alpha = 0.12f) else colors.surface,
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) colors.primaryAccent else colors.border
        ),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = if (selected) colors.primary else colors.canvasBg,
                modifier = Modifier.size(36.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (selected) colors.onPrimary else colors.textMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (selected) colors.primaryAccent else colors.textPrimary
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun PaymentMethodIconCard(
    selected: Boolean,
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) colors.primary else colors.surface,
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) colors.primary else colors.border
        ),
        modifier = modifier.height(84.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) colors.onPrimary else colors.primaryAccent,
                modifier = Modifier.size(26.dp)
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) colors.onPrimary else colors.textPrimary,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
