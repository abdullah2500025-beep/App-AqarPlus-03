package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentStatus
import com.example.localization.formatUnitDisplayNumber
import com.example.localization.lLang
import com.example.localization.localizedLabel
import com.example.localization.tr
import com.example.ui.components.EmeraldFormBottomSheet
import com.example.ui.components.EmeraldTextField
import com.example.ui.components.PaymentStatusPill
import com.example.ui.components.emeraldFilterChipBorder
import com.example.ui.components.emeraldFilterChipColors
import com.example.ui.theme.AppColors
import com.example.ui.theme.LocalAppLanguage
import com.example.utils.Formatters
import com.example.utils.SoundEffects

private enum class PaymentReversalStage {
    FORM,
    REVERSED_ANIMATION
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PaymentReversalSheet(
    payment: PaymentEntity,
    currency: String,
    onDismiss: () -> Unit,
    onConfirmReversal: (payment: PaymentEntity, reason: String, onComplete: () -> Unit) -> Unit
) {
    val colors = AppColors.current
    val lang = LocalAppLanguage.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    var stage by remember(payment.id) { mutableStateOf(PaymentReversalStage.FORM) }
    var reasonInput by remember(payment.id) { mutableStateOf("") }
    var validationError by remember(payment.id) { mutableStateOf<String?>(null) }
    var isSubmitting by remember(payment.id) { mutableStateOf(false) }

    val isPaid = payment.statusEnum == PaymentStatus.PAID
    val unitHeadline = remember(payment, lang) {
        val unitText = payment.unitNumberSnapshot.takeIf { it.isNotBlank() }?.let {
            val formatted = formatUnitDisplayNumber(it, lang)
            if (lang == "en") "Unit $formatted" else "وحدة $formatted"
        } ?: ""
        listOf(payment.propertyNameSnapshot, unitText).filter { it.isNotBlank() }.joinToString(" • ")
    }

    EmeraldFormBottomSheet(
        onDismiss = onDismiss,
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        AnimatedContent(
            targetState = stage,
            transitionSpec = {
                fadeIn(tween(220)) togetherWith fadeOut(tween(180))
            },
            label = "payment_reversal_stage"
        ) { currentStage ->
            when (currentStage) {
                PaymentReversalStage.FORM -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("payment_reversal_form_stage"),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = if (isPaid) {
                                    tr("تراجع / استرداد سند مدفوع", "Reverse / Refund Paid Receipt")
                                } else {
                                    tr("تراجع / إلغاء سند", "Revert / Cancel Receipt")
                                },
                                style = MaterialTheme.typography.headlineMedium,
                                color = colors.textPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = listOf(payment.tenantNameSnapshot, unitHeadline)
                                    .filter { it.isNotBlank() }
                                    .joinToString(" • "),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textMuted,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        // Summary & Financial Impact Card
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = colors.error.copy(alpha = 0.08f),
                            border = BorderStroke(1.5.dp, colors.error.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${payment.receiptNumber.ifBlank { "#${payment.id}" }} • ${payment.categoryEnum.localizedLabel(lang)}",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = colors.textPrimary
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = Formatters.formatAmount(payment.amount, currency),
                                            style = MaterialTheme.typography.headlineMedium,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = colors.error
                                        )
                                    }
                                    PaymentStatusPill(payment.status, payment.statusEnum.localizedLabel(lang))
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ErrorOutline,
                                        contentDescription = null,
                                        tint = colors.error,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = if (isPaid) {
                                            tr(
                                                "عند التأكيد سيتم خصم المبلغ من المحصل في المالية والحسابات وإعادة حالة السند إلى غير مدفوع.",
                                                "Confirming will reverse this amount from Financials & Accounting and restore the receipt to unpaid."
                                            )
                                        } else {
                                            tr(
                                                "عند التأكيد سيتم إلغاء هذا السند وحذفه من المطالبات المالية والحسابات.",
                                                "Confirming will cancel and remove this unpaid receipt from Financials & Accounting."
                                            )
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.error
                                    )
                                }
                            }
                        }

                        // Quick reason suggestions
                        val quickReasons = if (lang == "en") {
                            listOf("Wrong amount", "Refunded to tenant", "Duplicate receipt", "Change payment method")
                        } else {
                            listOf("خطأ في المبلغ", "استرداد للمستأجر", "سند مكرر", "تعديل طريقة الدفع")
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = tr("سبب التراجع / الاسترداد", "Reversal / Refund Reason"),
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.textPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                quickReasons.forEach { preset ->
                                    val selected = reasonInput == preset
                                    FilterChip(
                                        selected = selected,
                                        onClick = {
                                            reasonInput = preset
                                            validationError = null
                                        },
                                        label = { Text(preset, style = MaterialTheme.typography.labelSmall) },
                                        colors = emeraldFilterChipColors(),
                                        border = emeraldFilterChipBorder(selected)
                                    )
                                }
                            }
                        }

                        EmeraldTextField(
                            value = reasonInput,
                            onValueChange = {
                                reasonInput = it
                                validationError = null
                            },
                            label = tr("اكتب سبب التراجع", "Enter reversal reason"),
                            placeholder = tr("مثال: تم التحصيل بالخطأ أو استرجاع المبلغ", "e.g. Recorded by mistake or refunded"),
                            required = true,
                            leadingIcon = Icons.Rounded.EditNote,
                            imeAction = ImeAction.Done,
                            testTag = "payment_reversal_reason_input"
                        )

                        if (validationError != null) {
                            Text(
                                text = validationError!!,
                                color = colors.error,
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.testTag("payment_reversal_validation_error")
                            )
                        }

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
                                    .weight(0.38f)
                                    .height(52.dp)
                                    .testTag("payment_reversal_cancel_button")
                            ) {
                                Text(tr("إلغاء", "Cancel"), color = colors.textMuted)
                            }
                            Button(
                                enabled = !isSubmitting,
                                onClick = {
                                    val cleanReason = reasonInput.trim()
                                    if (cleanReason.isBlank()) {
                                        validationError = lLang(
                                            lang,
                                            "يرجى إدخال سبب التراجع أو اختيار سبب من القائمة.",
                                            "Please enter a reversal reason or pick a quick reason."
                                        )
                                        return@Button
                                    }
                                    isSubmitting = true
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    SoundEffects.triggerReversalVibration(context)
                                    onConfirmReversal(payment, cleanReason) {
                                        isSubmitting = false
                                        stage = PaymentReversalStage.REVERSED_ANIMATION
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = colors.error),
                                modifier = Modifier
                                    .weight(0.62f)
                                    .height(52.dp)
                                    .testTag("payment_reversal_confirm_button")
                            ) {
                                if (isSubmitting) {
                                    CircularProgressIndicator(
                                        color = colors.onPrimary,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(20.dp)
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Undo,
                                        contentDescription = null,
                                        tint = colors.onPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = tr("تأكيد التراجع", "Confirm Reversal"),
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

                PaymentReversalStage.REVERSED_ANIMATION -> {
                    PaymentReversalAnimationContent(
                        payment = payment,
                        reason = reasonInput.trim(),
                        currency = currency,
                        onDone = onDismiss
                    )
                }
            }
        }
    }
}

@Composable
private fun PaymentReversalAnimationContent(
    payment: PaymentEntity,
    reason: String,
    currency: String,
    onDone: () -> Unit
) {
    val colors = AppColors.current
    val lang = LocalAppLanguage.current

    val circleScale = remember { Animatable(0.55f) }
    val ringSweep = remember { Animatable(0f) }
    val crossProgress = remember { Animatable(0f) }

    LaunchedEffect(payment.id) {
        circleScale.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMediumLow
            )
        )
    }
    LaunchedEffect(payment.id) {
        ringSweep.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing)
        )
        crossProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing)
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .testTag("payment_reversal_animation_stage"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Spacer(modifier = Modifier.height(8.dp))

        // Animated Circle + Cross (X)
        Box(
            modifier = Modifier
                .size(128.dp)
                .graphicsLayer {
                    scaleX = circleScale.value
                    scaleY = circleScale.value
                },
            contentAlignment = Alignment.Center
        ) {
            val haloColor = colors.error.copy(alpha = 0.14f)
            val circleColor = colors.error
            val crossColor = colors.onPrimary

            Canvas(modifier = Modifier.size(124.dp)) {
                val strokePx = 6.dp.toPx()
                val arcInset = strokePx / 2f
                val arcSize = Size(size.width - strokePx, size.height - strokePx)

                drawCircle(
                    color = haloColor,
                    radius = size.minDimension / 2f
                )

                drawCircle(
                    color = circleColor.copy(alpha = 0.14f + 0.86f * ringSweep.value),
                    radius = (size.minDimension / 2f - 10.dp.toPx()) * ringSweep.value.coerceAtLeast(0.15f)
                )

                drawArc(
                    color = circleColor,
                    startAngle = -90f,
                    sweepAngle = 360f * ringSweep.value,
                    useCenter = false,
                    topLeft = Offset(arcInset, arcInset),
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )

                val progress = crossProgress.value
                if (progress > 0f) {
                    val w = size.width
                    val h = size.height
                    val tl = Offset(w * 0.34f, h * 0.34f)
                    val br = Offset(w * 0.66f, h * 0.66f)
                    val trCorner = Offset(w * 0.66f, h * 0.34f)
                    val bl = Offset(w * 0.34f, h * 0.66f)
                    val crossStroke = 7.dp.toPx()

                    val firstSegFraction = (progress / 0.5f).coerceIn(0f, 1f)
                    drawLine(
                        color = crossColor,
                        start = tl,
                        end = Offset(
                            x = tl.x + (br.x - tl.x) * firstSegFraction,
                            y = tl.y + (br.y - tl.y) * firstSegFraction
                        ),
                        strokeWidth = crossStroke,
                        cap = StrokeCap.Round
                    )

                    if (progress > 0.5f) {
                        val secondSegFraction = ((progress - 0.5f) / 0.5f).coerceIn(0f, 1f)
                        drawLine(
                            color = crossColor,
                            start = trCorner,
                            end = Offset(
                                x = trCorner.x + (bl.x - trCorner.x) * secondSegFraction,
                                y = trCorner.y + (bl.y - trCorner.y) * secondSegFraction
                            ),
                            strokeWidth = crossStroke,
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
                text = tr("تم التراجع عن السند وإرجاعه", "Payment Reversed Successfully"),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary,
                textAlign = TextAlign.Center
            )
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = colors.error.copy(alpha = 0.1f),
                border = BorderStroke(1.dp, colors.error.copy(alpha = 0.35f))
            ) {
                Text(
                    text = if (lang == "en") {
                        "Receipt #${payment.receiptNumber} • ${Formatters.formatAmount(payment.amount, currency)}"
                    } else {
                        "سند رقم ${payment.receiptNumber} • ${Formatters.formatAmount(payment.amount, currency)}"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = colors.error,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }
            if (reason.isNotBlank()) {
                Text(
                    text = if (lang == "en") "Reason: $reason" else "السبب: $reason",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textMuted,
                    textAlign = TextAlign.Center
                )
            }
        }

        Button(
            onClick = onDone,
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = colors.error),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("payment_reversal_done_button")
        ) {
            Text(
                text = tr("تم", "Done"),
                color = colors.onPrimary,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
