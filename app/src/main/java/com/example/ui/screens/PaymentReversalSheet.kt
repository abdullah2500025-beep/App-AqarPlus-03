package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.data.local.PaymentEntity
import com.example.localization.tr
import com.example.ui.components.EmeraldFormBottomSheet
import com.example.ui.components.EmeraldTextField
import com.example.ui.theme.AppColors
import com.example.utils.Formatters

@Composable
fun PaymentReversalSheet(
    payment: PaymentEntity,
    currency: String,
    onDismiss: () -> Unit,
    onConfirmReversal: (PaymentEntity, String, () -> Unit) -> Unit
) {
    val colors = AppColors.current
    var reason by remember(payment.id) { mutableStateOf("") }
    var isSubmitting by remember { mutableStateOf(false) }

    EmeraldFormBottomSheet(
        onDismiss = onDismiss,
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Undo,
                contentDescription = null,
                tint = colors.error,
                modifier = Modifier.size(22.dp)
            )
            Text(
                text = tr("التراجع عن تحصيل السند", "Reverse Payment Collection"),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )
        }

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = colors.canvasBg,
            border = BorderStroke(1.dp, colors.border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "#${payment.receiptNumber} • ${payment.tenantNameSnapshot}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
                Text(
                    text = Formatters.formatAmount(payment.amount, currency),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.error
                )
            }
        }

        EmeraldTextField(
            value = reason,
            onValueChange = { reason = it },
            label = tr("سبب التراجع (اختياري)", "Reversal Reason (Optional)"),
            placeholder = tr("مثال: إدخال خاطئ أو شيك مرتجع", "e.g. Incorrect entry or bounced check"),
            imeAction = ImeAction.Done,
            testTag = "payment_reversal_reason_input"
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onDismiss,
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
                    if (!isSubmitting) {
                        isSubmitting = true
                        onConfirmReversal(payment, reason.trim()) {
                            isSubmitting = false
                            onDismiss()
                        }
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
                Icon(Icons.Rounded.Undo, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(tr("تأكيد التراجع", "Confirm Reversal"), color = colors.onPrimary, fontWeight = FontWeight.Bold)
            }
        }
    }
}
