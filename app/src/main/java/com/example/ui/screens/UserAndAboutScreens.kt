package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.ManageAccounts
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.RateReview
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.SupportAgent
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.local.UserAccountEntity
import com.example.data.local.UserRole
import com.example.ui.MainUiState
import com.example.ui.components.EmeraldDropdownSelector
import com.example.ui.components.EmeraldFormBottomSheet
import com.example.ui.components.EmeraldTextField
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StatusPill
import com.example.ui.components.WhatsAppIcon
import com.example.ui.theme.AppColors
import com.example.utils.Formatters
import com.example.utils.ReportExporter
import kotlin.random.Random

private const val DEVELOPER_NAME = "عبدالله عبدالحميد"
private const val DEVELOPER_PHONE = "+966575161350"
private const val DEVELOPER_EMAIL = "aqarplus@gmail.com"

@Composable
fun UserAccountScreen(
    uiState: MainUiState,
    onSaveUserAccount: (UserAccountEntity, Boolean) -> Unit,
    onSwitchActiveUser: (UserAccountEntity) -> Unit,
    onDeleteUserAccount: (UserAccountEntity) -> Unit
) {
    val colors = AppColors.current
    var showFormSheet by remember { mutableStateOf(false) }
    var editingUser by remember { mutableStateOf<UserAccountEntity?>(null) }

    val currentUser = uiState.userAccounts.find { it.isCurrent } ?: uiState.userAccounts.firstOrNull()

    val listState = rememberLazyListState()
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvasBg),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.primary.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.3f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (currentUser != null) "المستخدم النشط: ${currentUser.fullName}" else "حسابات المستخدمين",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                        Text(
                            text = currentUser?.roleEnum?.arabicLabel ?: "سجل حساب مالك أو مدير أملاك لإدارة الصلاحيات والتبديل السريع",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textMuted
                        )
                    }
                    Button(
                        onClick = {
                            editingUser = null
                            showFormSheet = true
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                        modifier = Modifier.testTag("register_new_user_button")
                    ) {
                        Icon(Icons.Rounded.PersonAdd, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("مستخدم جديد", color = colors.onPrimary)
                    }
                }
            }
        }

        if (uiState.userAccounts.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.ManageAccounts,
                    title = "لا يوجد مستخدمون مسجلون بعد",
                    subtitle = "أضف حساب المالك أو فريق الإدارة (محاسب / مسوّق) للتبديل السريع وحفظ بيانات التوقيع.",
                    actionLabel = "تسجيل مستخدم الآن",
                    onActionClick = {
                        editingUser = null
                        showFormSheet = true
                    }
                )
            }
        } else {
            items(uiState.userAccounts, key = { it.id }) { user ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.surface,
                    border = BorderStroke(if (user.isCurrent) 1.5.dp else 1.dp, if (user.isCurrent) colors.primary else colors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(CircleShape)
                                        .background(if (user.isCurrent) colors.primary else colors.primary.copy(alpha = 0.12f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Rounded.Person,
                                        contentDescription = null,
                                        tint = if (user.isCurrent) colors.onPrimary else colors.primary
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(user.fullName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                                    Text(
                                        listOfNotNull(
                                            user.roleEnum.arabicLabel,
                                            user.phone.takeIf { it.isNotBlank() }
                                        ).joinToString(" • "),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.textMuted
                                    )
                                    if (user.email.isNotBlank()) {
                                        Text(user.email, style = MaterialTheme.typography.labelMedium, color = colors.textMuted)
                                    }
                                }
                            }
                            if (user.isCurrent) {
                                StatusPill("نشط حالياً", colors.successBg, colors.successText, colors.successBorder)
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (!user.isCurrent) {
                                Button(
                                    onClick = { onSwitchActiveUser(user) },
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("تفعيل الحساب", color = colors.onPrimary)
                                }
                            }
                            OutlinedButton(
                                onClick = {
                                    editingUser = user
                                    showFormSheet = true
                                },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, colors.primary),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Edit, contentDescription = null, tint = colors.primary, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("تعديل", color = colors.primary)
                            }
                            IconButton(onClick = { onDeleteUserAccount(user) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "حذف", tint = colors.error)
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(24.dp)) }
    }

    if (showFormSheet) {
        UserAccountFormSheet(
            existing = editingUser,
            onDismiss = { showFormSheet = false },
            onSave = { user, makeCurrent ->
                onSaveUserAccount(user, makeCurrent)
                showFormSheet = false
            }
        )
    }
}

@Composable
private fun UserAccountFormSheet(
    existing: UserAccountEntity?,
    onDismiss: () -> Unit,
    onSave: (UserAccountEntity, Boolean) -> Unit
) {
    val colors = AppColors.current
    var fullName by remember { mutableStateOf(existing?.fullName ?: "") }
    var phone by remember { mutableStateOf(existing?.phone ?: "") }
    var email by remember { mutableStateOf(existing?.email ?: "") }
    var role by remember { mutableStateOf(existing?.roleEnum ?: UserRole.OWNER) }
    var pinCode by remember { mutableStateOf(existing?.pinCode ?: "") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val fullNameFocus = remember { FocusRequester() }
    val phoneFocus = remember { FocusRequester() }
    val emailFocus = remember { FocusRequester() }
    val pinFocus = remember { FocusRequester() }

    EmeraldFormBottomSheet(
        onDismiss = onDismiss,
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
            Text(
                text = if (existing == null) "تسجيل مستخدم جديد" else "تعديل بيانات المستخدم",
                style = MaterialTheme.typography.headlineMedium,
                color = colors.textPrimary
            )

            EmeraldTextField(
                value = fullName,
                onValueChange = { fullName = it; errorMsg = null },
                label = "الاسم الكامل",
                placeholder = "مثال: عبدالله عبدالحميد",
                required = true,
                leadingIcon = Icons.Rounded.Person,
                imeAction = ImeAction.Next,
                focusRequester = fullNameFocus,
                nextFocusRequester = phoneFocus,
                testTag = "user_full_name_input"
            )

            EmeraldTextField(
                value = phone,
                onValueChange = { phone = it; errorMsg = null },
                label = "رقم الجوال",
                placeholder = "+9665XXXXXXXX",
                required = true,
                keyboardType = KeyboardType.Phone,
                leadingIcon = Icons.Rounded.Phone,
                imeAction = ImeAction.Next,
                focusRequester = phoneFocus,
                nextFocusRequester = emailFocus,
                testTag = "user_phone_input"
            )

            EmeraldTextField(
                value = email,
                onValueChange = { email = it },
                label = "البريد الإلكتروني (اختياري)",
                placeholder = "name@domain.com",
                keyboardType = KeyboardType.Email,
                leadingIcon = Icons.Rounded.Email,
                imeAction = ImeAction.Next,
                focusRequester = emailFocus,
                nextFocusRequester = pinFocus,
                testTag = "user_email_input"
            )

            EmeraldDropdownSelector(
                label = "الدور الوظيفي",
                selectedText = role.arabicLabel,
                options = UserRole.entries,
                optionLabel = { it.arabicLabel },
                onSelect = { role = it },
                leadingIcon = Icons.Rounded.Badge
            )

            EmeraldTextField(
                value = pinCode,
                onValueChange = { if (it.length <= 4 && it.all { ch -> ch.isDigit() }) pinCode = it },
                label = "رمز مرور خاص (4 أرقام - اختياري)",
                placeholder = "••••",
                keyboardType = KeyboardType.NumberPassword,
                leadingIcon = Icons.Rounded.Lock,
                imeAction = ImeAction.Done,
                focusRequester = pinFocus,
                testTag = "user_pin_input"
            )

            if (errorMsg != null) {
                Text(errorMsg!!, style = MaterialTheme.typography.labelMedium, color = colors.error)
            }

            Button(
                onClick = {
                    if (fullName.isBlank() || phone.isBlank()) {
                        errorMsg = "يرجى إدخال الاسم الكامل ورقم الجوال"
                    } else {
                        onSave(
                            UserAccountEntity(
                                id = existing?.id ?: 0L,
                                fullName = fullName.trim(),
                                phone = phone.trim(),
                                email = email.trim(),
                                role = role.name,
                                pinCode = pinCode,
                                isCurrent = existing?.isCurrent ?: true,
                                createdAt = existing?.createdAt ?: System.currentTimeMillis()
                            ),
                            true
                        )
                    }
                },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("save_user_account_button")
            ) {
                Text("حفظ وتفعيل الحساب", color = colors.onPrimary, style = MaterialTheme.typography.titleMedium)
            }
    }
}

@Composable
fun AboutSupportScreen(
    uiState: MainUiState,
    onOpenUserAccounts: () -> Unit,
    onDeleteAllConfirmed: () -> Unit,
    onLogout: () -> Unit
) {
    val colors = AppColors.current
    val context = LocalContext.current

    var showRatingDialog by remember { mutableStateOf(false) }
    var showSuggestionDialog by remember { mutableStateOf(false) }
    var showSupportFaq by remember { mutableStateOf(false) }
    var infoModalType by remember { mutableStateOf<String?>(null) } // "ABOUT", "PRIVACY", "POLICY", "TERMS"

    // Quick verification code state for Wipe All Data & Accounts
    var showWipeStep1 by remember { mutableStateOf(false) }
    var showWipeCodeDialog by remember { mutableStateOf(false) }
    var quickVerifyCode by remember { mutableStateOf("") }
    var enteredVerifyCode by remember { mutableStateOf("") }
    var wipeCodeError by remember { mutableStateOf<String?>(null) }

    val listState = rememberLazyListState()
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvasBg),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Developer & App Identity Card
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = colors.primary,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color.White,
                            modifier = Modifier.size(72.dp, 54.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.logo_aqar_plus),
                                contentDescription = "شعار Aqar Plus",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(4.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text("Aqar Plus | عقار بلس", style = MaterialTheme.typography.titleLarge, color = Color.White)
                            Text("الإصدار 1.4.0  •  تطوير: $DEVELOPER_NAME", style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.85f))
                        }
                    }

                    HorizontalDivider(color = Color.White.copy(alpha = 0.2f))

                    Text("بيانات التواصل المباشر مع المطور والدعم:", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.85f))
                    Text("• الاسم: $DEVELOPER_NAME", style = MaterialTheme.typography.bodyMedium, color = Color.White)
                    Text("• الجوال / واتساب: $DEVELOPER_PHONE", style = MaterialTheme.typography.bodyMedium, color = Color.White)
                    Text("• البريد الإلكتروني: $DEVELOPER_EMAIL", style = MaterialTheme.typography.bodyMedium, color = Color.White)

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$DEVELOPER_PHONE")))
                            },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Call, contentDescription = null, tint = colors.primary, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("اتصال", color = colors.primary)
                        }
                        Button(
                            onClick = {
                                ReportExporter.shareTextToWhatsApp(
                                    context = context,
                                    message = "السلام عليكم أستاذ عبدالله، أتواصل معكم بخصوص تطبيق Aqar Plus:",
                                    targetPhone = DEVELOPER_PHONE
                                )
                            },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White),
                            modifier = Modifier.weight(1f)
                        ) {
                            WhatsAppIcon(contentDescription = null, tint = colors.primary, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("واتساب", color = colors.primary)
                        }
                        Button(
                            onClick = {
                                ReportExporter.shareViaEmail(
                                    context = context,
                                    subject = "تواصل بخصوص تطبيق Aqar Plus",
                                    body = "مرحباً فريق الدعم،\n",
                                    recipientEmail = DEVELOPER_EMAIL
                                )
                            },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Email, contentDescription = null, tint = colors.primary, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("إيميل", color = colors.primary)
                        }
                    }
                }
            }
        }

        // Interaction & Feedback Items
        item {
            AboutActionCard(
                icon = Icons.Rounded.RateReview,
                title = "تقييم التطبيق",
                subtitle = "شاركنا تقييمك ومستوى رضاك عن تجربة الاستخدام",
                accent = colors.tertiary,
                testTag = "about_rate_app"
            ) { showRatingDialog = true }
        }

        item {
            AboutActionCard(
                icon = Icons.Rounded.RateReview,
                isWhatsApp = true,
                title = "إرسال مقترح عبر الواتساب",
                subtitle = "تواصل مباشرة على واتساب ($DEVELOPER_PHONE) لإرسال أفكار ومقترحات التطوير",
                accent = colors.primary,
                testTag = "about_send_suggestion"
            ) { showSuggestionDialog = true }
        }

        item {
            AboutActionCard(
                icon = Icons.Rounded.SupportAgent,
                title = "الدعم والمساعدة",
                subtitle = "الأسئلة الشائعة، إرشادات الاستخدام، والتواصل المباشر مع الدعم الفني",
                accent = colors.primary,
                testTag = "about_support_help"
            ) { showSupportFaq = !showSupportFaq }
        }

        item {
            AnimatedVisibility(visible = showSupportFaq) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("الأسئلة الشائعة للدعم الفني:", style = MaterialTheme.typography.titleMedium, color = colors.primary)
                        Text("• كيف أنشئ نسخة احتياطية؟ من المزيد ← النسخ الاحتياطي للحفظ على الجهاز أو جوجل درايف.", style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
                        Text("• كيف أخصص تصميم الإيصال؟ من المزيد ← معلومات الشركة كاملة ← تخصيص الإيصال والتقارير.", style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
                        Text("• هل بياناتي محفوظة بأمان؟ جميع البيانات تُحفظ محلياً على جهازك مع تشفير اختياري برمز PIN.", style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    ReportExporter.shareTextToWhatsApp(context, "مرحباً، أحتاج مساعدة في تطبيق Aqar Plus:", DEVELOPER_PHONE)
                                },
                                modifier = Modifier.weight(1f)
                            ) { Text("دعم واتساب", color = colors.primary) }
                            OutlinedButton(
                                onClick = {
                                    ReportExporter.shareViaEmail(context, subject = "طلب دعم فني - Aqar Plus", body = "تفاصيل الاستفسار:\n", recipientEmail = DEVELOPER_EMAIL)
                                },
                                modifier = Modifier.weight(1f)
                            ) { Text("دعم إيميل", color = colors.primary) }
                        }
                    }
                }
            }
        }

        // Legal, Privacy & Diagnostics
        item {
            Text("السياسات والتشخيص", style = MaterialTheme.typography.labelLarge, color = colors.textMuted, modifier = Modifier.padding(horizontal = 4.dp))
        }

        item {
            AboutActionCard(
                icon = Icons.Rounded.Info,
                title = "عن التطبيق",
                subtitle = "نظرة شاملة على مميزات منصة Aqar Plus لإدارة العقارات",
                accent = colors.primary
            ) { infoModalType = "ABOUT" }
        }

        item {
            AboutActionCard(
                icon = Icons.Rounded.PrivacyTip,
                title = "الخصوصية والتشخيص",
                subtitle = "بيان الخصوصية المحلية وحالة قاعدة البيانات والتشخيص الفني",
                accent = colors.secondary
            ) { infoModalType = "PRIVACY" }
        }

        item {
            AboutActionCard(
                icon = Icons.Rounded.Description,
                title = "سياسة الاستخدام",
                subtitle = "ضوابط الاستخدام السليم وحفظ النسخ الاحتياطية",
                accent = colors.primary
            ) { infoModalType = "POLICY" }
        }

        item {
            AboutActionCard(
                icon = Icons.Rounded.Gavel,
                title = "الشروط والأحكام",
                subtitle = "الأحكام القانونية والتزامات الاستخدام والترخيص",
                accent = colors.tertiary
            ) { infoModalType = "TERMS" }
        }

        // Accounts, Logout & Full Wipe w/ Quick Confirmation Code
        item {
            Text("الحسابات والأمان", style = MaterialTheme.typography.labelLarge, color = colors.textMuted, modifier = Modifier.padding(horizontal = 4.dp))
        }

        item {
            AboutActionCard(
                icon = Icons.Rounded.ManageAccounts,
                title = "إدارة وتسجيل المستخدمين",
                subtitle = "${uiState.userAccounts.size} حساب مسجل في التطبيق",
                accent = colors.primary,
                onClick = onOpenUserAccounts
            )
        }

        item {
            AboutActionCard(
                icon = Icons.AutoMirrored.Rounded.Logout,
                title = "تسجيل الخروج",
                subtitle = "قفل الجلسة الحالية والعودة إلى شاشة الدخول",
                accent = colors.tertiary,
                testTag = "about_logout_button",
                onClick = onLogout
            )
        }

        item {
            AboutActionCard(
                icon = Icons.Rounded.DeleteForever,
                title = "حذف جميع البيانات والحسابات",
                subtitle = "مسح شامل لكافة السجلات والحسابات والإعدادات مع تأكيد برمز سريع",
                accent = colors.error,
                testTag = "about_delete_all_button",
                onClick = { showWipeStep1 = true }
            )
        }

        item { Spacer(modifier = Modifier.height(24.dp)) }
    }

    // 1. Rating Dialog
    if (showRatingDialog) {
        var selectedStars by remember { mutableIntStateOf(5) }
        var reviewNote by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showRatingDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .widthIn(min = 280.dp, max = 560.dp)
                .imePadding(),
            containerColor = colors.surface,
            title = { Text("تقييم تطبيق Aqar Plus", style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("ما مدى رضاك عن التطبيق؟", style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        (1..5).forEach { star ->
                            IconButton(
                                onClick = { selectedStars = star },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = if (star <= selectedStars) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                    contentDescription = "$star نجوم",
                                    tint = if (star <= selectedStars) Color(0xFFF59E0B) else colors.textMuted,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        }
                    }
                    EmeraldTextField(
                        value = reviewNote,
                        onValueChange = { reviewNote = it },
                        label = "ملاحظاتك (اختياري)",
                        placeholder = "اكتب رأيك أو تجربتك...",
                        singleLine = false,
                        imeAction = ImeAction.Done,
                        testTag = "rating_review_note_input"
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val msg = "تقييمي لتطبيق Aqar Plus: $selectedStars/5 نجوم\n${reviewNote.trim()}"
                    showRatingDialog = false
                    ReportExporter.shareTextToWhatsApp(context, msg, DEVELOPER_PHONE)
                }) {
                    Text("إرسال التقييم", color = colors.primary, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRatingDialog = false }) { Text("إغلاق", color = colors.textMuted) }
            }
        )
    }

    // 2. Suggestion via WhatsApp Dialog
    if (showSuggestionDialog) {
        var suggestionText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showSuggestionDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .widthIn(min = 280.dp, max = 560.dp)
                .imePadding(),
            containerColor = colors.surface,
            title = { Text("إرسال مقترح تطوير", style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("سيتم إرسال مقترحك مباشرة عبر واتساب إلى $DEVELOPER_NAME ($DEVELOPER_PHONE).", style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
                    EmeraldTextField(
                        value = suggestionText,
                        onValueChange = { suggestionText = it },
                        label = "نص المقترح",
                        placeholder = "اكتب الميزة أو التطوير الذي تقترحه...",
                        singleLine = false,
                        imeAction = ImeAction.Done,
                        testTag = "suggestion_text_input"
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val msg = "مقترح لتطبيق Aqar Plus:\n${suggestionText.ifBlank { "أود مشاركة مقترح لتحسين التطبيق" }}"
                    showSuggestionDialog = false
                    ReportExporter.shareTextToWhatsApp(context, msg, DEVELOPER_PHONE)
                }) {
                    Text("إرسال على الواتساب", color = colors.primary, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSuggestionDialog = false }) { Text("إلغاء", color = colors.textMuted) }
            }
        )
    }

    // 3. About / Privacy & Diagnostics / Policy / Terms Modal
    infoModalType?.let { type ->
        val (title, body) = when (type) {
            "ABOUT" -> "عن تطبيق Aqar Plus" to buildString {
                appendLine("منصة متكاملة لإدارة العقارات والوحدات والمستأجرين والسندات المالية وصيانة المباني والتسويق العقاري.")
                appendLine("\nالمطور: $DEVELOPER_NAME")
                appendLine("الهاتف: $DEVELOPER_PHONE")
                appendLine("البريد: $DEVELOPER_EMAIL")
                append("الإصدار الحالي: 1.4.0")
            }
            "PRIVACY" -> "الخصوصية والتشخيص" to buildString {
                appendLine("• الخصوصية المحلية: يتم تخزين جميع بيانات العقارات والمستأجرين والمرفقات محلياً على جهازك فقط دون رفعها لخوادم خارجية، وتتم مشاركة الملفات أو النسخ الاحتياطي فقط عند طلبك الصريح.")
                appendLine("\n• بيانات التشخيص المحلية:")
                appendLine("- العقارات: ${uiState.properties.size} | الوحدات: ${uiState.units.size}")
                appendLine("- المستأجرون: ${uiState.tenants.size} | السندات: ${uiState.payments.size}")
                appendLine("- المصاريف والصيانات: ${uiState.expenses.size} | الحسابات: ${uiState.userAccounts.size}")
                appendLine("- آخر نسخة احتياطية: ${if (uiState.settings.lastBackupMillis > 0L) Formatters.formatDate(uiState.settings.lastBackupMillis) else "لا توجد بعد"}")
                append("- إصدار قاعدة البيانات: Room v4")
            }
            "POLICY" -> "سياسة الاستخدام" to buildString {
                appendLine("1. يُستخدم التطبيق لإدارة الممتلكات العقارية ومتابعة التحصيل والعقود والصيانة بطريقة منظمة.")
                appendLine("2. يتحمل المستخدم مسؤولية أخذ نسخ احتياطية دورية لبياناته عبر ميزة النسخ الاحتياطي على الجهاز أو جوجل درايف.")
                append("3. يُنصح بتفعيل رمز الحماية (PIN) لحماية السجلات المالية ومستندات الهوية.")
            }
            else -> "الشروط والأحكام" to buildString {
                appendLine("1. باستخدامك لتطبيق Aqar Plus فإنك توافق على أن جميع البيانات المدخلة تقع تحت مسؤولية المستخدم وإدارته.")
                appendLine("2. التقارير والسندات المصدرة بصيغة PDF أو Excel هي أدوات مساعدة وتنظيمية ويجب مراجعتها محاسبياً عند الاعتماد الرسمي.")
                append("3. للتواصل أو الاستفسار القانوني والدعم: $DEVELOPER_EMAIL | $DEVELOPER_PHONE.")
            }
        }

        AlertDialog(
            onDismissRequest = { infoModalType = null },
            containerColor = colors.surface,
            title = { Text(title, style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary) },
            text = {
                Text(body, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
            },
            confirmButton = {
                TextButton(onClick = { infoModalType = null }) {
                    Text("إغلاق", color = colors.primary, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    // 4. Wipe All Data & Accounts Step 1 (Approval) -> Generates Quick Verification Code
    if (showWipeStep1) {
        AlertDialog(
            onDismissRequest = { showWipeStep1 = false },
            containerColor = colors.surface,
            title = { Text("تحذير: حذف جميع البيانات والحسابات", style = MaterialTheme.typography.headlineMedium, color = colors.error) },
            text = {
                Text(
                    "سيؤدي هذا الإجراء إلى مسح كافة العقارات والوحدات والمستأجرين والسندات والمرفقات وحسابات المستخدمين وإعادة ضبط التطبيق بالكامل. هل توافق على المتابعة لإظهار رمز التأكيد السريع؟",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textPrimary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showWipeStep1 = false
                        quickVerifyCode = Random.nextInt(1000, 9999).toString()
                        enteredVerifyCode = ""
                        wipeCodeError = null
                        showWipeCodeDialog = true
                    }
                ) {
                    Text("موافق، إظهار الرمز السريع", color = colors.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showWipeStep1 = false }) { Text("إلغاء", color = colors.textMuted) }
            }
        )
    }

    // 5. Wipe All Data & Accounts Step 2 (Quick Code Confirmation Dialog)
    if (showWipeCodeDialog) {
        AlertDialog(
            onDismissRequest = { showWipeCodeDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .widthIn(min = 280.dp, max = 560.dp)
                .imePadding(),
            containerColor = colors.surface,
            title = { Text("تأكيد الحذف بالرمز السريع", style = MaterialTheme.typography.headlineMedium, color = colors.error) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("أدخل رمز التأكيد السريع الظاهر أدناه لإتمام حذف جميع البيانات والحسابات:", style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = colors.errorContainer,
                        border = BorderStroke(1.dp, colors.error.copy(alpha = 0.4f))
                    ) {
                        Text(
                            text = quickVerifyCode,
                            style = MaterialTheme.typography.displayMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = colors.error,
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 10.dp)
                        )
                    }
                    EmeraldTextField(
                        value = enteredVerifyCode,
                        onValueChange = { input ->
                            if (input.length <= 4 && input.all { it.isDigit() }) {
                                enteredVerifyCode = input
                                wipeCodeError = null
                            }
                        },
                        label = "أدخل الرمز المكون من 4 أرقام",
                        placeholder = quickVerifyCode,
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Done,
                        testTag = "wipe_quick_code_input"
                    )
                    if (wipeCodeError != null) {
                        Text(wipeCodeError!!, style = MaterialTheme.typography.labelMedium, color = colors.error)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (enteredVerifyCode == quickVerifyCode) {
                            showWipeCodeDialog = false
                            onDeleteAllConfirmed()
                        } else {
                            wipeCodeError = "الرمز غير مطابق، أدخل الرمز $quickVerifyCode"
                        }
                    }
                ) {
                    Text("تأكيد الحذف النهائي", color = colors.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showWipeCodeDialog = false }) { Text("إلغاء", color = colors.textMuted) }
            }
        )
    }
}

@Composable
private fun AboutActionCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accent: Color,
    isWhatsApp: Boolean = false,
    testTag: String = "",
    onClick: () -> Unit
) {
    val colors = AppColors.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .then(if (testTag.isNotBlank()) Modifier.testTag(testTag) else Modifier)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accent.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                if (isWhatsApp) {
                    WhatsAppIcon(contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
                } else {
                    Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                contentDescription = null,
                tint = colors.textMuted,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
