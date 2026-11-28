package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.ManageAccounts
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.PaymentCycle
import com.example.data.local.UnitPersonRole
import com.example.localization.tr
import com.example.migration.mstodo.ConflictResolutionChoice
import com.example.migration.mstodo.DuplicateCandidateGroup
import com.example.migration.mstodo.MsListClassification
import com.example.migration.mstodo.MsTaskRecordKind
import com.example.migration.mstodo.MsToDoImportCoordinator
import com.example.migration.mstodo.MsToDoMigrationStage
import com.example.migration.mstodo.MsToDoUiState
import com.example.migration.mstodo.SyncItemAction
import com.example.ui.components.StatusPill
import com.example.ui.theme.AppColors
import com.example.ui.theme.LocalAppLanguage

/**
 * Clean Microsoft To Do checkmark emblem (layered blue ribbon style).
 */
@Composable
fun MicrosoftToDoIcon(
    modifier: Modifier = Modifier,
    size: Dp = 28.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        drawRoundRect(
            color = Color(0xFF1B5EBE),
            cornerRadius = CornerRadius(w * 0.24f, w * 0.24f),
            size = Size(w, h)
        )
        drawRoundRect(
            color = Color(0xFF3E95F3),
            topLeft = Offset(w * 0.10f, h * 0.42f),
            size = Size(w * 0.42f, h * 0.40f),
            cornerRadius = CornerRadius(w * 0.12f, w * 0.12f)
        )
        val path = Path().apply {
            moveTo(w * 0.23f, h * 0.54f)
            lineTo(w * 0.42f, h * 0.72f)
            lineTo(w * 0.79f, h * 0.30f)
        }
        drawPath(
            path = path,
            color = Color.White,
            style = Stroke(width = w * 0.14f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

/**
 * Official 4-square Microsoft logo mark.
 */
@Composable
fun MicrosoftLogoIcon(
    modifier: Modifier = Modifier,
    size: Dp = 18.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val gap = w * 0.10f
        val sq = (w - gap) / 2f
        drawRect(color = Color(0xFFF25022), topLeft = Offset(0f, 0f), size = Size(sq, sq))
        drawRect(color = Color(0xFF7FBA00), topLeft = Offset(sq + gap, 0f), size = Size(sq, sq))
        drawRect(color = Color(0xFF00A4EF), topLeft = Offset(0f, sq + gap), size = Size(sq, sq))
        drawRect(color = Color(0xFFFFB900), topLeft = Offset(sq + gap, sq + gap), size = Size(sq, sq))
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun MsToDoImportSheet(
    coordinator: MsToDoImportCoordinator,
    onDismiss: () -> Unit
) {
    val state by coordinator.state.collectAsStateWithLifecycle()
    MsToDoImportDialogContent(
        state = state,
        onUpdateClientId = coordinator::updateCustomClientId,
        onSignInWithMicrosoft = coordinator::signInWithMicrosoft,
        onFetchAndAnalyze = coordinator::fetchAndAnalyze,
        onResumeBatch = coordinator::resumeInterruptedBatch,
        onDisconnect = coordinator::disconnectAccount,
        onTogglePropertyIncluded = coordinator::togglePropertyIncluded,
        onRenameProperty = coordinator::renameProperty,
        onSetListClassification = coordinator::setListClassification,
        onSetPropertyConflictChoice = coordinator::setPropertyConflictChoice,
        onToggleTaskIncluded = coordinator::toggleTaskIncluded,
        onUpdateTaskRecordKind = coordinator::updateTaskRecordKind,
        onUpdateTaskSyncAction = coordinator::updateTaskSyncAction,
        onUpdateTaskRentAndCycle = coordinator::updateTaskRentAndCycle,
        onUpdatePersonRole = coordinator::updatePersonRole,
        onScanExistingDuplicates = coordinator::scanExistingDuplicates,
        onApproveMergeGroup = coordinator::approveAndMergeDuplicateGroup,
        onStartImport = coordinator::startImport,
        onResetToStart = coordinator::resetToStart,
        onDismiss = onDismiss
    )
}

@Composable
fun MsToDoImportDialogContent(
    state: MsToDoUiState,
    onUpdateClientId: (String) -> Unit = {},
    onSignInWithMicrosoft: (Activity?, String) -> Unit,
    onFetchAndAnalyze: () -> Unit,
    onResumeBatch: () -> Unit,
    onDisconnect: () -> Unit,
    onTogglePropertyIncluded: (String, Boolean) -> Unit,
    onRenameProperty: (String, String) -> Unit,
    onSetListClassification: (String, MsListClassification) -> Unit = { _, _ -> },
    onSetPropertyConflictChoice: (String, ConflictResolutionChoice) -> Unit,
    onToggleTaskIncluded: (String, String, Boolean) -> Unit,
    onUpdateTaskRecordKind: (String, String, MsTaskRecordKind) -> Unit = { _, _, _ -> },
    onUpdateTaskSyncAction: (String, String, SyncItemAction) -> Unit = { _, _, _ -> },
    onUpdateTaskRentAndCycle: (String, String, Double?, PaymentCycle, String) -> Unit,
    onUpdatePersonRole: (String, String, String, UnitPersonRole) -> Unit,
    onScanExistingDuplicates: () -> Unit = {},
    onApproveMergeGroup: (DuplicateCandidateGroup, Long) -> Unit = { _, _ -> },
    onStartImport: () -> Unit,
    onResetToStart: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = AppColors.current
    val lang = LocalAppLanguage.current
    val context = LocalContext.current
    var showAuditDialog by remember { mutableStateOf(false) }
    var showDiagnosticsDialog by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = { if (!state.isBusy) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 20.dp),
            shape = RoundedCornerShape(22.dp),
            color = colors.canvasBg,
            border = BorderStroke(1.dp, colors.border)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Surface(color = colors.surface) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                MicrosoftToDoIcon(size = 36.dp)
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = tr("استيراد البيانات من ${ltr("Microsoft To Do")}", "Import Data from Microsoft To Do"),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.testTag("ms_todo_sheet_title")
                                    )
                                    Text(
                                        text = tr("قراءة فقط وحفظ محلي آمن داخل عقار بلس", "Read-only access and secure local storage in Aqar Plus"),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textMuted
                                    )
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { showDiagnosticsDialog = true },
                                    modifier = Modifier.testTag("ms_todo_diagnostics_button")
                                ) {
                                    Icon(
                                        Icons.Rounded.BugReport,
                                        contentDescription = tr("تشخيص المطور", "Developer Diagnostics"),
                                        tint = colors.textMuted,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { if (!state.isBusy) onDismiss() },
                                    enabled = !state.isBusy
                                ) {
                                    Icon(Icons.Rounded.Close, contentDescription = tr("إغلاق", "Close"), tint = colors.textMuted)
                                }
                            }
                        }
                        MsToDoStageStepBar(currentStage = state.stage)
                        HorizontalDivider(color = colors.border)
                    }
                }

                // Error banner
                if (!state.errorMessage.isNullOrBlank()) {
                    Surface(
                        color = colors.errorContainer,
                        border = BorderStroke(1.dp, colors.error.copy(alpha = 0.4f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = colors.error)
                            Text(
                                text = state.errorMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.error,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    when (state.stage) {
                        MsToDoMigrationStage.CONNECT -> {
                            ConnectStageContent(
                                state = state,
                                onSignInClick = {
                                    onSignInWithMicrosoft(context.findActivity(), state.customClientIdInput)
                                },
                                onFetchAndAnalyze = onFetchAndAnalyze,
                                onResumeBatch = onResumeBatch,
                                onDisconnect = onDisconnect,
                                onOpenAudit = {
                                    onScanExistingDuplicates()
                                    showAuditDialog = true
                                }
                            )
                        }
                        MsToDoMigrationStage.FETCHING_ANALYZING -> {
                            FetchingStageContent(statusMessage = state.statusMessage)
                        }
                        MsToDoMigrationStage.PREVIEW -> {
                            PreviewStageContent(
                                state = state,
                                onTogglePropertyIncluded = onTogglePropertyIncluded,
                                onRenameProperty = onRenameProperty,
                                onSetListClassification = onSetListClassification,
                                onSetPropertyConflictChoice = onSetPropertyConflictChoice,
                                onToggleTaskIncluded = onToggleTaskIncluded,
                                onUpdateTaskRecordKind = onUpdateTaskRecordKind,
                                onUpdateTaskSyncAction = onUpdateTaskSyncAction,
                                onUpdateTaskRentAndCycle = onUpdateTaskRentAndCycle,
                                onUpdatePersonRole = onUpdatePersonRole,
                                onStartImport = onStartImport
                            )
                        }
                        MsToDoMigrationStage.IMPORTING -> {
                            ImportingStageContent(state = state)
                        }
                        MsToDoMigrationStage.REPORT -> {
                            ReportStageContent(
                                state = state,
                                onNewImport = onResetToStart,
                                onClose = onDismiss
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAuditDialog) {
        ExistingAuditDialog(
            audit = state.auditReport ?: com.example.migration.mstodo.ExistingDuplicateAuditReport(),
            isScanning = state.isAuditScanning,
            auditMessage = state.auditMessage,
            onRefreshScan = onScanExistingDuplicates,
            onApproveMerge = onApproveMergeGroup,
            onDismiss = { showAuditDialog = false }
        )
    }

    if (showDiagnosticsDialog) {
        DeveloperDiagnosticsDialog(
            diagnostics = state.diagnostics,
            customClientIdInput = state.customClientIdInput,
            isClientConfigured = state.isClientConfigured,
            isUsingEnvironmentClientId = state.isUsingEnvironmentClientId,
            onUpdateClientId = onUpdateClientId,
            onDismiss = { showDiagnosticsDialog = false }
        )
    }
}

@Composable
private fun MsToDoStageStepBar(currentStage: MsToDoMigrationStage) {
    val colors = AppColors.current
    val steps = listOf(
        MsToDoMigrationStage.CONNECT to tr("١. الربط", "1. Connect"),
        MsToDoMigrationStage.FETCHING_ANALYZING to tr("٢. التحليل", "2. Analyze"),
        MsToDoMigrationStage.PREVIEW to tr("٣. المعاينة", "3. Preview"),
        MsToDoMigrationStage.IMPORTING to tr("٤. النقل", "4. Import"),
        MsToDoMigrationStage.REPORT to tr("٥. التقرير", "5. Report")
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        steps.forEach { (stage, label) ->
            val active = stage == currentStage
            val passed = stage.ordinal < currentStage.ordinal
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = when {
                    active -> colors.primary
                    passed -> colors.successBg
                    else -> colors.surfaceSubtle
                },
                border = BorderStroke(
                    1.dp,
                    when {
                        active -> colors.primary
                        passed -> colors.successBorder
                        else -> colors.border
                    }
                ),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = when {
                        active -> colors.onPrimary
                        passed -> colors.successText
                        else -> colors.textMuted
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp)
                )
            }
        }
    }
}

@Composable
private fun SecurityGuaranteeRow(
    icon: ImageVector,
    text: String
) {
    val colors = AppColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.primaryAccent,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(18.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textMuted,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun ConnectStageContent(
    state: MsToDoUiState,
    onSignInClick: () -> Unit,
    onFetchAndAnalyze: () -> Unit,
    onResumeBatch: () -> Unit,
    onDisconnect: () -> Unit,
    onOpenAudit: () -> Unit
) {
    val colors = AppColors.current
    val lang = LocalAppLanguage.current
    val isEn = lang == "en"

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Clean Read-Only Security Card
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.VerifiedUser, contentDescription = null, tint = colors.primaryAccent)
                        Text(
                            text = tr("استيراد آمن للقراءة فقط", "Safe Read-Only Import"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                    }
                    SecurityGuaranteeRow(
                        icon = Icons.Rounded.FolderOpen,
                        text = tr(
                            "يقرأ التطبيق القوائم والمهام والمرفقات من حسابك دون أي تعديل أو حذف.",
                            "Reads lists, tasks, and attachments from your account without modifying or deleting anything."
                        )
                    )
                    SecurityGuaranteeRow(
                        icon = Icons.Rounded.ManageAccounts,
                        text = tr(
                            "يدعم الحسابات الشخصية وحسابات العمل.",
                            "Supports both personal and work accounts."
                        )
                    )
                    SecurityGuaranteeRow(
                        icon = Icons.Rounded.SaveAlt,
                        text = tr(
                            "يتم حفظ جميع البيانات والمرفقات محلياً داخل جهازك.",
                            "All data and attachments are saved locally on your device."
                        )
                    )
                }
            }
        }

        // 2. Resumable batch card
        if (state.resumableBatch != null) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.amberBackground,
                    border = BorderStroke(1.dp, colors.amberBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = colors.amberText)
                            Text(
                                text = tr("توجد عملية استيراد متوقفة يمكن استئنافها", "Resumable Import Found"),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = colors.amberText
                            )
                        }
                        Text(
                            text = if (isEn) {
                                "Progress: ${state.resumableBatch.processedItems}/${state.resumableBatch.totalItems} items • Completed items will be skipped without duplicates."
                            } else {
                                "تم إنجاز ${ltr("${state.resumableBatch.processedItems} / ${state.resumableBatch.totalItems}")} • سيتم استكمال المتبقي دون تكرار."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textPrimary
                        )
                        Button(
                            onClick = onResumeBatch,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("ms_todo_resume_batch_button")
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = colors.onPrimary)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(tr("استئناف الاستيراد الآن", "Resume Import Now"), color = colors.onPrimary)
                        }
                    }
                }
            }
        }

        // 3. Sign-in / Account status card
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (state.isSignedIn) {
                        StatusPill(
                            text = tr("تم تسجيل الدخول بنجاح", "Signed in successfully"),
                            containerColor = colors.successBg,
                            contentColor = colors.successText,
                            borderColor = colors.successBorder
                        )
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = colors.successText)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = state.accountName.ifBlank { tr("حساب ${ltr("Microsoft")} متصل", "Microsoft Account Connected") },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                                if (state.accountEmail.isNotBlank()) {
                                    Text(
                                        text = ltr(state.accountEmail),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.textMuted
                                    )
                                }
                            }
                            TextButton(onClick = onDisconnect) {
                                Icon(Icons.Rounded.Logout, contentDescription = null, tint = colors.error, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(tr("فصل", "Disconnect"), color = colors.error)
                            }
                        }

                        Button(
                            onClick = onFetchAndAnalyze,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("ms_todo_fetch_analyze_button")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, tint = colors.onPrimary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                tr("جلب القوائم وتحليل البيانات", "Fetch Lists & Analyze Data"),
                                color = colors.onPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    } else {
                        Text(
                            text = tr("الخطوة 1: تسجيل الدخول إلى حساب ${ltr("Microsoft")}", "Step 1: Sign in to your Microsoft account"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                        Text(
                            text = tr(
                                "سيتم نقلك إلى شاشة تسجيل الدخول الرسمية لمنح صلاحية القراءة فقط، ثم العودة إلى التطبيق.",
                                "You will be redirected to the official Microsoft sign-in screen to grant read-only permission and return to the app."
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textMuted
                        )

                        Button(
                            onClick = onSignInClick,
                            enabled = !state.isBusy,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("ms_todo_sign_in_button")
                        ) {
                            if (state.isBusy) {
                                CircularProgressIndicator(
                                    color = colors.onPrimary,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                            } else {
                                MicrosoftLogoIcon(size = 18.dp)
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                tr("تسجيل الدخول باستخدام ${ltr("Microsoft")}", "Sign in with Microsoft"),
                                color = colors.onPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        // 4. Existing Database Duplicate Audit Card (non-destructive; user confirms merges)
        item {
            val audit = state.auditReport
            val dupCount = audit?.duplicateGroups?.size ?: 0
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, if (dupCount > 0) colors.amberBorder else colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Shield, contentDescription = null, tint = if (dupCount > 0) colors.amberText else colors.primaryAccent)
                        Text(
                            text = tr("فحص السجلات الحالية والتكرارات", "Existing Data & Duplicate Audit"),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                    }
                    Text(
                        text = if (dupCount > 0) {
                            if (isEn) {
                                "$dupCount candidate duplicate group(s) detected. Review and approve any merge manually — no automatic deletion will run."
                            } else {
                                "تم اكتشاف ${ltr(dupCount.toString())} مجموعة تكرارات محتملة. يمكنك مراجعتها واعتماد الدمج يدوياً دون أي حذف تلقائي."
                            }
                        } else {
                            tr(
                                "مراجعة البيانات الأصلية والمستوردة للتأكد من عدم وجود تكرارات سابقة.",
                                "Inspect original vs. imported records and verify there are no previous duplicates."
                            )
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textMuted
                    )
                    OutlinedButton(
                        onClick = onOpenAudit,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("ms_todo_audit_button")
                    ) {
                        Text(
                            tr("مراجعة وفحص التكرارات", "Review & Scan Duplicates"),
                            color = colors.textPrimary,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FetchingStageContent(statusMessage: String) {
    val colors = AppColors.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        CircularProgressIndicator(color = colors.primaryAccent, strokeWidth = 3.dp)
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = tr("جاري قراءة وتحليل القوائم", "Fetching & Analyzing Lists"),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = colors.textPrimary
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = statusMessage.ifBlank { tr("جاري المعالجة...", "Processing...") },
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textMuted
        )
    }
}
