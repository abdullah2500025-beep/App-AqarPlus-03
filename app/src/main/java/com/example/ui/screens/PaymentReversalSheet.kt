package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentStatus
import com.example.localization.localizedLabel
import com.example.localization.tr
import com.example.ui.components.EmeraldFormBottomSheet
import com.example.ui.components.EmeraldTextField
import com.example.ui.components.StatusPill
import com.example.ui.components.emeraldFilterChipBorder
import com.example.ui.components.emeraldFilterChipColors
import com.example.ui.theme.AppColors
import com.example.ui.theme.LocalAppLanguage
import com.example.utils.Formatters
import com.example.utils.SoundEffects
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

internal data class PaymentReversalFailureSignal(
    val eventId: Long,
    val paymentId: Long,
    val message: String
)

internal object PaymentReversalFeedbackBus {
    private val _failures = MutableSharedFlow<PaymentReversalFailureSignal>(extraBufferCapacity = 16)
    val failures = _failures.asSharedFlow()

    fun emitFailure(paymentId: Long, message: String) {
        _failures.tryEmit(
            PaymentReversalFailureSignal(
                eventId = System.nanoTime(),
                paymentId = paymentId,
                message = message
            )
        )
    }
}

private enum class PaymentReversalStage {
    FORM,
    SUCCESS_ANIMATION
}

@Composable
fun PaymentReversalSheet(
    payment: PaymentEntity,
    currency: String,
    onDismiss: () -> Unit,
    onConfirmReversal: (PaymentEntity, String, () -> Unit) -> Unit,
    reversalErrorEvent: Pair<Long, String>? = null
) {
    val colors = AppColors.current
    val lang = LocalAppLanguage.current
    val context = LocalContext.current

    var reason by remember(payment.id) { mutableStateOf("") }
    var confirmedReason by remember(payment.id) { mutableStateOf("") }
    var validationError by remember(payment.id) { mutableStateOf<String?>(null) }
    var isSubmitting by remember(payment.id) { mutableStateOf(false) }
    var stage by remember(payment.id) { mutableStateOf(PaymentReversalStage.FORM) }
    var hasVibrated by remember(payment.id) { mutableStateOf(false) }

    val blankReasonError = tr(
        "يرجى إدخال سبب التراجع قبل التأكيد.",
        "Please enter a reversal reason before confirming."
    )
    val paidOnlyError = tr(
        "التراجع المحاسبي متاح فقط للإيصالات المدفوعة. لإلغاء مطالبة غير مسددة استخدم إجراء إلغاء المطالبة.",
        "Accounting reversal is only allowed for paid receipts. Use Cancel Claim for unpaid obligations."
    )
    val isPaidReceipt = payment.statusEnum == PaymentStatus.PAID

    LaunchedEffect(payment.id) {
        PaymentReversalFeedbackBus.failures.collect { signal ->
            if (signal.paymentId == payment.id && stage == PaymentReversalStage.FORM) {
                isSubmitting = false
                validationError = signal.message
            }
        }
    }

    LaunchedEffect(reversalErrorEvent?.first) {
        val msg = reversalErrorEvent?.second?.takeIf { it.isNotBlank() }
        if (msg != null && stage == PaymentReversalStage.FORM) {
            isSubmitting = false
            validationError = msg
        }
    }

    LaunchedEffect(payment.id, stage) {
        if (stage == PaymentReversalStage.SUCCESS_ANIMATION && !hasVibrated) {
            hasVibrated = true
            SoundEffects.triggerReversalVibration(context)
        }
    }

    EmeraldFormBottomSheet(
        onDismiss = {
            if (!isSubmitting) {
                onDismiss()
            }
        },
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        AnimatedContent(
            targetState = stage,
            transitionSpec = {
                (fadeIn(animationSpec = tween(220)) + scaleIn(initialScale = 0.96f, animationSpec = tween(220)))
                    .togetherWith(fadeOut(animationSpec = tween(160)))
            },
            label = "payment_reversal_stage_transition"
        ) { currentStage ->
            when (currentStage) {
                PaymentReversalStage.FORM -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("payment_reversal_form_stage"),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = colors.errorContainer,
                                border = BorderStroke(1.dp, colors.error.copy(alpha = 0.3f)),
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Undo,
                                        contentDescription = null,
                                        tint = colors.error,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = tr("تأكيد التراجع عن السند", "Confirm Payment Reversal"),
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = if (isPaidReceipt) {
                                        tr(
                                            "سيتم التراجع عن التحصيل وعكس أثره المالي والمحاسبي مع حفظ سجل المراجعة.",
                                            "This will reverse the collection and its ledger impact while preserving the audit trail."
                                        )
                                    } else {
                                        paidOnlyError
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isPaidReceipt) colors.textMuted else colors.error
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = colors.canvasBg,
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "#${payment.receiptNumber.ifBlank { payment.id.toString() }} • ${payment.tenantNameSnapshot}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = payment.categoryEnum.localizedLabel(lang),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.textMuted
                                    )
                                }
                                Text(
                                    text = Formatters.formatAmount(payment.amount, currency),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = colors.error
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = colors.errorContainer.copy(alpha = 0.65f),
                            border = BorderStroke(1.dp, colors.error.copy(alpha = 0.25f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WarningAmber,
                                    contentDescription = null,
                                    tint = colors.error,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = if (isPaidReceipt) {
                                        tr(
                                            "إدخال سبب التراجع إلزامي لتوثيق العملية.",
                                            "Entering a reversal reason is required for audit documentation."
                                        )
                                    } else {
                                        paidOnlyError
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.error
                                )
                            }
                        }

                        val quickReasons = if (payment.statusEnum == PaymentStatus.PAID) {
                            listOf(
                                tr("إدخال خاطئ", "Incorrect entry"),
                                tr("تحصيل مكرر", "Duplicate collection"),
                                tr("مبلغ غير صحيح", "Wrong amount"),
                                tr("شيك مرتجع", "Bounced check"),
                                tr("تغيير طريقة الدفع", "Payment method changed"),
                                tr("مستأجر غير صحيح", "Wrong tenant")
                            )
                        } else {
                            listOf(
                                tr("إدخال خاطئ", "Incorrect entry"),
                                tr("سند مكرر", "Duplicate receipt"),
                                tr("مبلغ غير صحيح", "Wrong amount"),
                                tr("تم السداد بطريقة أخرى", "Settled via another method"),
                                tr("تعديل بنود العقد", "Contract terms updated"),
                                tr("مستأجر غير صحيح", "Wrong tenant")
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = tr("اختيار سريع للسبب", "Quick Reason"),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textMuted
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .testTag("payment_reversal_reason_presets")
                            ) {
                                quickReasons.forEachIndexed { index, preset ->
                                    val isPresetSelected = reason.trim() == preset
                                    FilterChip(
                                        selected = isPresetSelected,
                                        enabled = !isSubmitting,
                                        onClick = {
                                            if (!isSubmitting) {
                                                reason = if (isPresetSelected) "" else preset
                                                if (validationError != null) {
                                                    validationError = null
                                                }
                                            }
                                        },
                                        label = {
                                            Text(
                                                text = preset,
                                                style = MaterialTheme.typography.labelMedium,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        },
                                        colors = emeraldFilterChipColors(),
                                        border = emeraldFilterChipBorder(isPresetSelected),
                                        modifier = Modifier.testTag("payment_reversal_preset_$index")
                                    )
                                }
                            }
                        }

                        EmeraldTextField(
                            value = reason,
                            onValueChange = { updated ->
                                reason = updated
                                if (validationError != null) {
                                    validationError = null
                                }
                            },
                            label = tr("سبب التراجع *", "Reversal Reason *"),
                            placeholder = tr("مثال: إدخال خاطئ أو شيك مرتجع", "e.g. Incorrect entry or bounced check"),
                            required = true,
                            readOnly = isSubmitting,
                            imeAction = ImeAction.Done,
                            testTag = "payment_reversal_reason_input"
                        )

                        if (validationError != null) {
                            Text(
                                text = validationError!!,
                                color = colors.error,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.testTag("payment_reversal_validation_error")
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    if (!isSubmitting) {
                                        onDismiss()
                                    }
                                },
                                enabled = !isSubmitting,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, colors.border),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("payment_reversal_cancel_button")
                            ) {
                                Text(tr("إلغاء", "Cancel"), color = colors.textPrimary)
                            }
                            Button(
                                onClick = {
                                    if (isSubmitting) return@Button
                                    if (!isPaidReceipt) {
                                        validationError = paidOnlyError
                                        return@Button
                                    }
                                    val trimmedReason = reason.trim()
                                    if (trimmedReason.isBlank()) {
                                        validationError = blankReasonError
                                        return@Button
                                    }
                                    validationError = null
                                    isSubmitting = true
                                    onConfirmReversal(payment, trimmedReason) {
                                        confirmedReason = trimmedReason
                                        isSubmitting = false
                                        stage = PaymentReversalStage.SUCCESS_ANIMATION
                                    }
                                },
                                enabled = !isSubmitting,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = colors.error),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("payment_reversal_confirm_button")
                            ) {
                                if (isSubmitting) {
                                    CircularProgressIndicator(
                                        color = colors.onError,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(18.dp)
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = null,
                                        tint = colors.onError,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = tr("تأكيد التراجع", "Confirm Reversal"),
                                        color = colors.onError,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }

                PaymentReversalStage.SUCCESS_ANIMATION -> {
                    PaymentReversalAnimationContent(
                        payment = payment,
                        currency = currency,
                        reason = confirmedReason.ifBlank { reason.trim() },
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
    currency: String,
    reason: String,
    onDone: () -> Unit
) {
    val colors = AppColors.current
    val lang = LocalAppLanguage.current

    val circleScale = remember(payment.id) { Animatable(0.55f) }
    val ringSweep = remember(payment.id) { Animatable(0f) }
    val xProgress = remember(payment.id) { Animatable(0f) }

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
        xProgress.animateTo(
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
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Spacer(modifier = Modifier.height(6.dp))

        // Reversal Circle + Animated X Mark
        Box(
            modifier = Modifier
                .size(128.dp)
                .graphicsLayer {
                    scaleX = circleScale.value
                    scaleY = circleScale.value
                },
            contentAlignment = Alignment.Center
        ) {
            val haloColor = colors.errorContainer
            val circleColor = colors.error
            val xColor = colors.onError

            Canvas(modifier = Modifier.size(124.dp)) {
                val strokePx = 6.dp.toPx()
                val arcInset = strokePx / 2f
                val arcSize = Size(size.width - strokePx, size.height - strokePx)

                // Soft outer crimson halo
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

                // Progressive two-stroke X mark inside the circle
                val progress = xProgress.value
                if (progress > 0f) {
                    val w = size.width
                    val h = size.height
                    val xStroke = 7.dp.toPx()

                    val firstStart = Offset(w * 0.34f, h * 0.34f)
                    val firstTarget = Offset(w * 0.66f, h * 0.66f)
                    val firstFraction = (progress / 0.5f).coerceIn(0f, 1f)
                    val firstEnd = Offset(
                        x = firstStart.x + (firstTarget.x - firstStart.x) * firstFraction,
                        y = firstStart.y + (firstTarget.y - firstStart.y) * firstFraction
                    )
                    drawLine(
                        color = xColor,
                        start = firstStart,
                        end = firstEnd,
                        strokeWidth = xStroke,
                        cap = StrokeCap.Round
                    )

                    if (progress > 0.5f) {
                        val secondStart = Offset(w * 0.66f, h * 0.34f)
                        val secondTarget = Offset(w * 0.34f, h * 0.66f)
                        val secondFraction = ((progress - 0.5f) / 0.5f).coerceIn(0f, 1f)
                        val secondEnd = Offset(
                            x = secondStart.x + (secondTarget.x - secondStart.x) * secondFraction,
                            y = secondStart.y + (secondTarget.y - secondStart.y) * secondFraction
                        )
                        drawLine(
                            color = xColor,
                            start = secondStart,
                            end = secondEnd,
                            strokeWidth = xStroke,
                            cap = StrokeCap.Round
                        )
                    }
                }
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = tr("تم التراجع عن التحصيل بنجاح", "Reversal Completed Successfully"),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary,
                textAlign = TextAlign.Center
            )
            StatusPill(
                text = if (lang == "en") {
                    "Receipt #${payment.receiptNumber.ifBlank { payment.id }} • ${Formatters.formatAmount(payment.amount, currency)}"
                } else {
                    "سند #${payment.receiptNumber.ifBlank { payment.id }} • ${Formatters.formatAmount(payment.amount, currency)}"
                },
                containerColor = colors.errorContainer,
                contentColor = colors.error
            )
            if (reason.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = colors.canvasBg,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (lang == "en") "Reason: $reason" else "السبب المسجّل: $reason",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textMuted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }
        }

        Button(
            onClick = onDone,
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = colors.error),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 50.dp)
                .testTag("payment_reversal_done_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = colors.onError,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = tr("تم", "Done"),
                color = colors.onError,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
