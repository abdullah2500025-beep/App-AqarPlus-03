package com.example.forms

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.local.AppDatabase
import com.example.storage.FileOptimizationEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.localization.tr
import com.example.ui.components.PropertyAvatar
import com.example.ui.theme.AppColors
import com.example.utils.Formatters
import java.io.File
import java.util.UUID

object AttachmentHelper {

    fun classifyMimeOrName(mimeType: String?, fileName: String): AttachmentKind {
        val mime = mimeType?.lowercase().orEmpty()
        val lowerName = fileName.lowercase()
        return when {
            mime.startsWith("image/") ||
                lowerName.endsWith(".png") ||
                lowerName.endsWith(".jpg") ||
                lowerName.endsWith(".jpeg") ||
                lowerName.endsWith(".webp") -> AttachmentKind.IMAGE
            mime == "application/pdf" || lowerName.endsWith(".pdf") -> AttachmentKind.PDF
            else -> AttachmentKind.DOCUMENT
        }
    }

    fun formatSize(bytes: Long): String {
        if (bytes <= 0L) return ""
        return when {
            bytes < 1024L -> "${bytes} B"
            bytes < 1024L * 1024L -> "${(bytes / 1024.0).toInt().coerceAtLeast(1)} KB"
            else -> String.format("%.1f MB", bytes / (1024.0 * 1024.0))
        }
    }

    fun takePersistableReadPermissionIfPossible(context: Context, uri: Uri) {
        runCatching {
            if ("content".equals(uri.scheme, ignoreCase = true)) {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
        }
    }

    fun isAttachmentReadable(context: Context, uriOrPath: String): Boolean {
        if (uriOrPath.isBlank()) return false
        return if (uriOrPath.startsWith("content://", ignoreCase = true) || uriOrPath.startsWith("file://", ignoreCase = true)) {
            runCatching {
                context.contentResolver.openInputStream(Uri.parse(uriOrPath))?.use { true } ?: false
            }.getOrDefault(false)
        } else {
            val f = File(uriOrPath)
            f.exists() && f.isFile && f.canRead() && f.length() > 0L
        }
    }

    fun copyUriToInternalAttachments(
        context: Context,
        uri: Uri,
        prefix: String = "attachment"
    ): FormAttachment? = runBlocking(Dispatchers.IO) {
        copyUriToInternalAttachmentsAsync(context, uri, prefix)
    }

    suspend fun copyUriToInternalAttachmentsAsync(
        context: Context,
        uri: Uri,
        prefix: String = "attachment"
    ): FormAttachment? {
        takePersistableReadPermissionIfPossible(context, uri)
        return runCatching {
            val resolver = context.contentResolver
            val mime = resolver.getType(uri)
            var displayName = "${prefix}_${System.currentTimeMillis()}"
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                        displayName = cursor.getString(nameIdx)
                    }
                }
            }
            val ingested = FileOptimizationEngine.ingestUri(
                context = context,
                db = AppDatabase.getInstance(context),
                uri = uri,
                prefix = prefix,
                subDirName = "smart_form_attachments",
                autoOptimize = true,
                compressBeforeEncrypt = false
            ) ?: return null
            FormAttachment(
                id = UUID.randomUUID().toString(),
                uriOrPath = ingested.filePath,
                displayName = displayName,
                kind = classifyMimeOrName(ingested.mimeType.ifBlank { mime }, displayName),
                sizeBytes = ingested.optimizedSizeBytes
            )
        }.getOrNull()
    }

    fun fromExistingPath(path: String, displayName: String = ""): FormAttachment? {
        if (path.isBlank()) return null
        val file = File(path)
        val resolvedName = displayName.ifBlank { file.name.ifBlank { "attachment" } }
        return FormAttachment(
            id = path,
            uriOrPath = path,
            displayName = resolvedName,
            kind = classifyMimeOrName(null, resolvedName),
            sizeBytes = if (file.exists()) file.length() else 0L
        )
    }
}

@Composable
fun FormAttachmentField(
    label: String,
    attachments: List<FormAttachment>,
    onPickImageUri: (Uri) -> Unit,
    onPickDocumentUri: ((Uri) -> Unit)? = null,
    onRemoveAttachment: (FormAttachment) -> Unit,
    modifier: Modifier = Modifier,
    imageOnly: Boolean = false,
    maxAttachments: Int = 5,
    testTagPrefix: String = "form_attachment"
) {
    val colors = AppColors.current
    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onPickImageUri(uri)
    }
    val docPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onPickDocumentUri?.invoke(uri)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = colors.textPrimary
        )

        attachments.forEachIndexed { idx, item ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = colors.fieldContainer,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        if (item.kind == AttachmentKind.IMAGE) {
                            PropertyAvatar(
                                imagePath = item.uriOrPath,
                                accentColor = colors.primaryAccent,
                                contentDescription = item.displayName,
                                size = 40.dp,
                                cornerRadius = 10.dp,
                                testTagPrefix = "${testTagPrefix}_thumb_$idx"
                            )
                        } else {
                            Icon(
                                imageVector = if (item.kind == AttachmentKind.PDF) {
                                    Icons.Rounded.PictureAsPdf
                                } else {
                                    Icons.Rounded.Description
                                },
                                contentDescription = null,
                                tint = colors.primaryAccent,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.displayName,
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val sizeLabel = AttachmentHelper.formatSize(item.sizeBytes)
                            if (sizeLabel.isNotBlank()) {
                                Text(
                                    text = sizeLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textMuted
                                )
                            }
                        }
                    }
                    IconButton(
                        onClick = { onRemoveAttachment(item) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("${testTagPrefix}_remove_$idx")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = tr("حذف المرفق", "Remove attachment"),
                            tint = colors.error,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        if (attachments.size < maxAttachments) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedButton(
                    onClick = {
                        imagePicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, colors.primaryAccent.copy(alpha = 0.55f)),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("${testTagPrefix}_pick_image")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AddPhotoAlternate,
                        contentDescription = null,
                        tint = colors.primaryAccent,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (attachments.isEmpty()) tr("إرفاق صورة", "Attach Image") else tr("إضافة صورة", "Add Image"),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.primaryAccent
                    )
                }

                if (!imageOnly && onPickDocumentUri != null) {
                    OutlinedButton(
                        onClick = {
                            docPicker.launch(arrayOf("application/pdf", "image/*", "*/*"))
                        },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, colors.border),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("${testTagPrefix}_pick_document")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AttachFile,
                            contentDescription = null,
                            tint = colors.textPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = tr("ملف / PDF", "File / PDF"),
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textPrimary
                        )
                    }
                }
            }
        }
    }
}
