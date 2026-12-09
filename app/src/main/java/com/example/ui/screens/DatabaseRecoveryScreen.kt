package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.AppDatabase
import com.example.localization.tr
import com.example.security.AppSessionGuard
import com.example.ui.DatabaseRecoveryUiState
import com.example.ui.DatabaseRecoveryViewModel
import com.example.ui.DatabaseStartupState
import com.example.ui.components.StatusPill
import com.example.ui.theme.AppColors
import com.example.ui.theme.LocalAppLanguage
import kotlinx.coroutines.launch

@Composable
fun DatabaseRecoveryScreen(
    recoveryViewModel: DatabaseRecoveryViewModel,
    failureState: DatabaseStartupState.Failed
) {
    val uiState by recoveryViewModel.recoveryUiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isEn = LocalAppLanguage.current == "en"

    val saveStagingLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { destUri ->
        if (destUri != null) {
            recoveryViewModel.exportPreservedDatabaseToUri(destUri, preferStaging = true)
        }
    }

    val saveOriginalDbLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { destUri ->
        if (destUri != null) {
            recoveryViewModel.exportPreservedDatabaseToUri(destUri, preferStaging = false)
        }
    }

    val openBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            recoveryViewModel.beginRestoreFromUri(uri)
        }
    }

    fun launchDatabaseShare(preferStaging: Boolean) {
        if (uiState.isBusy) return
        recoveryViewModel.clearFeedbackMessages()
        scope.launch {
            val res = recoveryViewModel.prepareStagingShareCopy(preferStaging = preferStaging)
            res.onSuccess { shareFile ->
                runCatching {
                    val authority = "${context.packageName}.fileprovider"
                    val contentUri = FileProvider.getUriForFile(context, authority, shareFile)
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "application/octet-stream"
                        putExtra(Intent.EXTRA_STREAM, contentUri)
                        putExtra(
                            Intent.EXTRA_SUBJECT,
                            if (preferStaging) {
                                if (isEn) "AqarPlus Staging Database Snapshot" else "نسخة قاعدة بيانات staging المحفوظة - عقار بلس"
                            } else {
                                if (isEn) "AqarPlus Preserved Database Copy" else "نسخة قاعدة البيانات المحفوظة - عقار بلس"
                            }
                        )
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    AppSessionGuard.markExternalFlowStarting()
                    context.startActivity(
                        Intent.createChooser(
                            shareIntent,
                            if (preferStaging) {
                                if (isEn) "Share staging snapshot" else "مشاركة نسخة staging المحفوظة"
                            } else {
                                if (isEn) "Share preserved database" else "مشاركة نسخة قاعدة البيانات المحفوظة"
                            }
                        )
                    )
                }.onFailure { err ->
                    val detail = err.message ?: err::class.java.simpleName
                    recoveryViewModel.reportOperationError(
                        if (isEn) {
                            "Unable to share database copy: $detail"
                        } else {
                            "تعذرت مشاركة نسخة قاعدة البيانات: $detail"
                        }
                    )
                }
            }
        }
    }

    DatabaseRecoveryContent(
        diagnostics = failureState.diagnostics,
        uiState = uiState,
        onRetry = {
            recoveryViewModel.retryDatabaseInitialization()
        },
        onExportStaging = {
            if (!uiState.isBusy) {
                recoveryViewModel.clearFeedbackMessages()
                AppSessionGuard.markExternalFlowStarting()
                saveStagingLauncher.launch("aqarplus_staging_${System.currentTimeMillis()}.db")
            }
        },
        onShareStaging = {
            launchDatabaseShare(preferStaging = true)
        },
        onExportOriginalDb = {
            if (!uiState.isBusy) {
                recoveryViewModel.clearFeedbackMessages()
                AppSessionGuard.markExternalFlowStarting()
                saveOriginalDbLauncher.launch("aqarplus_original_${System.currentTimeMillis()}.db")
            }
        },
        onShareOriginalDb = {
            launchDatabaseShare(preferStaging = false)
        },
        onPickBackup = {
            if (!uiState.isBusy) {
                recoveryViewModel.clearFeedbackMessages()
                AppSessionGuard.markExternalFlowStarting()
                openBackupLauncher.launch(arrayOf("*/*"))
            }
        },
        onSubmitPassphrase = recoveryViewModel::submitRestorePassphrase,
        onConfirmRestore = recoveryViewModel::confirmPendingRestore,
        onCancelRestore = recoveryViewModel::cancelPendingRestore
    )
}

@Composable
internal fun DatabaseRecoveryContent(
    diagnostics: AppDatabase.DatabaseRecoveryDiagnostics,
    uiState: DatabaseRecoveryUiState,
    onRetry: () -> Unit,
    onExportStaging: () -> Unit,
    onShareStaging: () -> Unit,
    onExportOriginalDb: () -> Unit,
    onShareOriginalDb: () -> Unit,
    onPickBackup: () -> Unit,
    onSubmitPassphrase: (String) -> Unit,
    onConfirmRestore: () -> Unit,
    onCancelRestore: () -> Unit
) {
    val colors = AppColors.current
    val isEn = LocalAppLanguage.current == "en"
    val (headlineText, guidanceText) = remember(diagnostics.failureMessage, isEn) {
        explainDatabaseFailure(diagnostics, isEn)
    }

    var passphraseInput by remember(uiState.pendingPassphrasePrompt) { mutableStateOf("") }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvasBg)
            .safeDrawingPadding()
            .testTag("database_recovery_screen"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(colors.error.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = tr("تعذر تهيئة قاعدة البيانات", "Database Initialization Error"),
                    tint = colors.error,
                    modifier = Modifier.size(38.dp)
                )
            }

            Text(
                text = headlineText,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("recovery_failure_headline")
            )

            Text(
                text = guidanceText,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textMuted,
                textAlign = TextAlign.Center
            )

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = null,
                                tint = colors.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = tr("حماية البيانات مفعلة", "Data Protection Active"),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary
                            )
                        }
                        StatusPill(
                            text = tr("وضع الاسترداد الآمن", "Safe Recovery"),
                            containerColor = colors.amberBackground,
                            contentColor = colors.amberText,
                            borderColor = colors.amberBorder
                        )
                    }

                    Text(
                        text = tr(
                            "لم يتم فتح قاعدة بيانات فارغة ولم تُحذف أي ملفات تلقائياً. تبقى بياناتك المحفوظة محمية حتى يتم التحقق من السلامة أو استعادة نسخة صالحة.",
                            "No blank database was opened and no recovery files were deleted. Your saved data remains protected until integrity is verified or a valid backup is restored."
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textMuted
                    )

                    HorizontalDivider(color = colors.border)

                    Text(
                        text = tr("السبب الفني المسجل:", "Recorded technical cause:"),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = colors.surfaceSubtle,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = diagnostics.failureMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.error,
                            modifier = Modifier
                                .padding(12.dp)
                                .testTag("recovery_failure_reason")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = tr("حالة الترحيل:", "Reconcile status:"),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textMuted
                        )
                        Text(
                            text = diagnostics.reconcileStatus +
                                if (diagnostics.sourceVersion > 0) " (v${diagnostics.sourceVersion})" else "",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = colors.textPrimary
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = tr("نسخة staging المحفوظة:", "Preserved staging copy:"),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textMuted
                        )
                        Text(
                            text = if (diagnostics.hasStagingSnapshot) {
                                tr(
                                    "محفوظة (${formatKb(diagnostics.stagingSizeBytes)})",
                                    "Preserved (${formatKb(diagnostics.stagingSizeBytes)})"
                                )
                            } else {
                                tr("غير متوفرة", "Not present")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = if (diagnostics.hasStagingSnapshot) colors.primary else colors.textMuted
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = tr("ملف قاعدة البيانات الأساسي:", "Primary database file:"),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textMuted
                        )
                        Text(
                            text = if (diagnostics.hasLiveDatabase) {
                                tr(
                                    "موجود (${formatKb(diagnostics.liveDatabaseSizeBytes)})",
                                    "Present (${formatKb(diagnostics.liveDatabaseSizeBytes)})"
                                )
                            } else {
                                tr("غير موجود", "Absent")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = colors.textPrimary
                        )
                    }
                }
            }

            if (uiState.isBusy) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.5.dp,
                            color = colors.primary
                        )
                        Text(
                            text = if (isEn) uiState.busyMessageEn else uiState.busyMessageAr,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textPrimary
                        )
                    }
                }
            }

            uiState.statusMessage?.let { msg ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colors.primary.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("recovery_status_banner")
                ) {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.primary,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            uiState.operationError?.let { errMsg ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colors.error.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, colors.error.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("recovery_error_banner")
                ) {
                    Text(
                        text = errMsg,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.error,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onRetry,
                    enabled = !uiState.isBusy,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.primary,
                        contentColor = colors.onPrimary
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .testTag("recovery_retry_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = tr("إعادة المحاولة", "Retry Database Check"),
                        fontWeight = FontWeight.SemiBold
                    )
                }

                if (diagnostics.hasStagingSnapshot) {
                    OutlinedButton(
                        onClick = onExportStaging,
                        enabled = !uiState.isBusy,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, colors.primary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .testTag("recovery_export_staging_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = tr("تصدير نسخة staging المحفوظة", "Export Preserved Staging Snapshot"),
                            fontWeight = FontWeight.Medium
                        )
                    }

                    OutlinedButton(
                        onClick = onShareStaging,
                        enabled = !uiState.isBusy,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("recovery_share_staging_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = tr("مشاركة نسخة staging", "Share Staging Snapshot"),
                            fontWeight = FontWeight.Medium
                        )
                    }
                } else if (diagnostics.hasLiveDatabase) {
                    OutlinedButton(
                        onClick = onExportOriginalDb,
                        enabled = !uiState.isBusy,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, colors.primary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .testTag("recovery_export_original_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Storage,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = tr("تصدير نسخة قاعدة البيانات المحفوظة", "Export Preserved Database Copy"),
                            fontWeight = FontWeight.Medium
                        )
                    }

                    OutlinedButton(
                        onClick = onShareOriginalDb,
                        enabled = !uiState.isBusy,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("recovery_share_original_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = tr("مشاركة نسخة قاعدة البيانات المحفوظة", "Share Preserved Database Copy"),
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                OutlinedButton(
                    onClick = onPickBackup,
                    enabled = !uiState.isBusy,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, colors.secondary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .testTag("recovery_restore_backup_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Restore,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = tr("استعادة نسخة احتياطية صالحة", "Restore Valid Backup"),
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }

    if (uiState.pendingPassphrasePrompt) {
        AlertDialog(
            onDismissRequest = onCancelRestore,
            title = {
                Text(tr("فك تشفير النسخة الاحتياطية", "Decrypt Encrypted Backup"))
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = tr(
                            "أدخل كلمة المرور الخاصة بالنسخة الاحتياطية المشفرة للتحقق منها قبل الاستعادة.",
                            "Enter the backup passphrase to decrypt and inspect the archive before restoring."
                        ),
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = passphraseInput,
                        onValueChange = { passphraseInput = it },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        label = { Text(tr("كلمة المرور", "Passphrase")) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("recovery_passphrase_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { onSubmitPassphrase(passphraseInput) },
                    enabled = passphraseInput.isNotEmpty() && !uiState.isBusy,
                    modifier = Modifier.testTag("recovery_submit_passphrase_button")
                ) {
                    Text(tr("فحص النسخة", "Verify Backup"))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onCancelRestore,
                    enabled = !uiState.isBusy
                ) {
                    Text(tr("إلغاء", "Cancel"))
                }
            }
        )
    }

    uiState.pendingRestoreInspection?.let { inspection ->
        AlertDialog(
            onDismissRequest = onCancelRestore,
            title = {
                Text(tr("تأكيد استعادة النسخة الاحتياطية", "Confirm Backup Restore"))
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = tr(
                            "تم فحص النسخة الاحتياطية بنجاح (إصدار المخطط v${inspection.schemaVersion}):",
                            "Backup archive verified (schema v${inspection.schemaVersion}):"
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = tr(
                            "• العقارات: ${inspection.propertiesCount}\n• المستأجرون: ${inspection.tenantsCount}\n• الدفعات: ${inspection.paymentsCount}\n• الجداول: ${inspection.schedulesCount}",
                            "• Properties: ${inspection.propertiesCount}\n• Tenants: ${inspection.tenantsCount}\n• Payments: ${inspection.paymentsCount}\n• Schedules: ${inspection.schedulesCount}"
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textMuted
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = tr(
                            "سيتم بناء قاعدة البيانات والتحقق منها أولاً، مع حفظ نسخة أرشيفية من ملفات الاسترداد الحالية قبل تفعيل النسخة المستعادة.",
                            "The backup will be built and integrity-checked first, and current recovery artifacts will be archived before activating the restored database."
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textMuted
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = onConfirmRestore,
                    enabled = !uiState.isBusy,
                    modifier = Modifier.testTag("recovery_confirm_restore_button")
                ) {
                    Text(tr("تأكيد الاستعادة", "Confirm Restore"))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onCancelRestore,
                    enabled = !uiState.isBusy,
                    modifier = Modifier.testTag("recovery_cancel_restore_button")
                ) {
                    Text(tr("إلغاء", "Cancel"))
                }
            }
        )
    }
}

private fun explainDatabaseFailure(
    diagnostics: AppDatabase.DatabaseRecoveryDiagnostics,
    isEn: Boolean
): Pair<String, String> {
    val msg = diagnostics.failureMessage
    return when {
        msg.contains("Conflict/constraint", ignoreCase = true) ->
            if (isEn) {
                "Conflicting Records Detected" to
                    "Duplicate or conflicting records violated database integrity constraints during migration. Migration halted safely and your staging snapshot was preserved."
            } else {
                "تعارض في السجلات أثناء الترحيل" to
                    "تم اكتشاف سجلات مكررة أو متعارضة تخالف قيود التكامل. أوقف التطبيق الترحيل واحتفظ بنسخة staging دون أي حذف أو تجاوز صامت."
            }

        msg.contains("Refusing to fabricate default", ignoreCase = true) ||
            msg.contains("Missing required column", ignoreCase = true) ->
            if (isEn) {
                "Missing Required Financial or Date Fields" to
                    "The previous database contains NULL or missing mandatory financial, legal, or date columns. AqarPlus refused to invent default values."
            } else {
                "بيانات أو أعمدة مالية إلزامية مفقودة" to
                    "تحتوي قاعدة البيانات السابقة على قيم أو أعمدة مالية أو قانونية أو زمنية مفقودة، ورفض التطبيق اختراع قيم افتراضية لها."
            }

        msg.contains("integrity_check", ignoreCase = true) ||
            msg.contains("invalid SQLite header", ignoreCase = true) ||
            msg.contains("failed verification", ignoreCase = true) ||
            msg.contains("quick_check", ignoreCase = true) ->
            if (isEn) {
                "Database Integrity Check Failed" to
                    "The database or staging file failed SQLite structural integrity verification. Existing recovery files remain untouched."
            } else {
                "فشل فحص سلامة قاعدة البيانات" to
                    "فشل التحقق البنيوي لملف قاعدة البيانات أو النسخة المرحلية. لم تُحذف الملفات المحفوظة ويمكنك تصديرها أو استعادة نسخة احتياطية."
            }

        msg.contains("foreign key", ignoreCase = true) ||
            msg.contains("foreign_key_check", ignoreCase = true) ->
            if (isEn) {
                "Relational Integrity Check Failed" to
                    "A foreign-key relationship check failed after data transfer. All partial writes were rolled back and the staging snapshot was preserved."
            } else {
                "فشل التحقق من الترابط المرجعي" to
                    "فشل فحص الروابط المرجعية بين السجلات بعد النقل. تم التراجع الكامل عن المعاملة والاحتفاظ بنسخة staging سليمة."
            }

        msg.contains("Failed inspecting existing database", ignoreCase = true) ||
            msg.contains("Failed preparing verified legacy snapshot", ignoreCase = true) ->
            if (isEn) {
                "Unable to Read or Stage Current Database" to
                    "The existing database file could not be read or copied safely for staging. The original database file was left untouched."
            } else {
                "تعذر فحص أو نسخ قاعدة البيانات الحالية" to
                    "تعذرت قراءة قاعدة البيانات أو إنشاء النسخة المرحلية، لذلك أُبقيت قاعدة البيانات الأصلية سليمة دون تعديل."
            }

        else ->
            if (isEn) {
                "Database Initialization Stopped Safely" to
                    "AqarPlus stopped startup to protect your financial records. Retry verification, export the preserved snapshot, or restore a valid backup."
            } else {
                "توقف تشغيل قاعدة البيانات لحماية بياناتك" to
                    "أوقف التطبيق الإقلاع حمايةً لسجلاتك المالية. يمكنك إعادة المحاولة أو تصدير النسخة المحفوظة أو استعادة نسخة احتياطية صالحة."
            }
    }
}

private fun formatKb(bytes: Long): String {
    if (bytes <= 0L) return "0 KB"
    val kb = (bytes + 1023L) / 1024L
    return "$kb KB"
}
