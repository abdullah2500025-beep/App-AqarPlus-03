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
import com.example.ui.components.LocalRouteActive
import com.example.ui.components.ResetOnRouteLeaveEffect
import com.example.ui.components.StatusPill
import com.example.ui.components.WhatsAppIcon
import com.example.localization.lLang
import com.example.localization.localizedLabel
import com.example.localization.tr
import com.example.ui.theme.AppColors
import com.example.ui.theme.LocalAppLanguage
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
    onDeleteUserAccount: (UserAccountEntity) -> Unit,
    isRouteActive: Boolean = true
) {
    val colors = AppColors.current
    val lang = LocalAppLanguage.current
    var showFormSheet by remember { mutableStateOf(false) }
    var editingUser by remember { mutableStateOf<UserAccountEntity?>(null) }

    val currentUser = uiState.userAccounts.find { it.isCurrent } ?: uiState.userAccounts.firstOrNull()

    val listState = rememberLazyListState()
    ResetOnRouteLeaveEffect(
        isRouteActive = LocalRouteActive.current && isRouteActive,
        listState = listState
    ) {
        showFormSheet = false
        editingUser = null
    }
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
                color = colors.primaryAccent.copy(alpha = 0.09f),
                border = BorderStroke(1.dp, colors.primaryAccent.copy(alpha = 0.3f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (currentUser != null) tr("المستخدم النشط: ${currentUser.fullName}", "Active User: ${currentUser.fullName}") else tr("حسابات المستخدمين", "User Accounts"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                        Text(
                            text = currentUser?.roleEnum?.localizedLabel(lang) ?: tr("سجل حساب مالك أو مدير أملاك لإدارة الصلاحيات والتبديل السريع", "Register an owner or manager account to manage roles & switch quickly"),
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
                        Text(tr("مستخدم جديد", "New User"), color = colors.onPrimary)
                    }
                }
            }
        }

        if (uiState.userAccounts.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.ManageAccounts,
                    title = tr("لا يوجد مستخدمون مسجلون بعد", "No registered users yet"),
                    subtitle = tr("أضف حساب المالك أو فريق الإدارة (محاسب / مسوّق) للتبديل السريع وحفظ بيانات التوقيع.", "Add an owner or team account (Accountant / Marketer) for quick switching."),
                    actionLabel = tr("تسجيل مستخدم الآن", "Register User Now"),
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
                    border = BorderStroke(if (user.isCurrent) 1.5.dp else 1.dp, if (user.isCurrent) colors.primaryAccent else colors.border),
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
                                        .background(if (user.isCurrent) colors.primary else colors.primaryAccent.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Rounded.Person,
                                        contentDescription = null,
                                        tint = if (user.isCurrent) colors.onPrimary else colors.primaryAccent
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(user.fullName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                                    Text(
                                        listOfNotNull(
                                            user.roleEnum.localizedLabel(lang),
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
                                StatusPill(tr("نشط حالياً", "Active"), colors.successBg, colors.successText, colors.successBorder)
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
                                    Text(tr("تفعيل الحساب", "Activate"), color = colors.onPrimary)
                                }
                            }
                            OutlinedButton(
                                onClick = {
                                    editingUser = user
                                    showFormSheet = true
                                },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, colors.primaryAccent),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Edit, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(tr("تعديل", "Edit"), color = colors.primaryAccent)
                            }
                            IconButton(onClick = { onDeleteUserAccount(user) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = tr("حذف", "Delete"), tint = colors.error)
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
    val lang = LocalAppLanguage.current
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
                text = if (existing == null) tr("تسجيل مستخدم جديد", "Register New User") else tr("تعديل بيانات المستخدم", "Edit User Details"),
                style = MaterialTheme.typography.headlineMedium,
                color = colors.textPrimary
            )

            EmeraldTextField(
                value = fullName,
                onValueChange = { fullName = it; errorMsg = null },
                label = tr("الاسم الكامل", "Full Name"),
                placeholder = tr("مثال: عبدالله عبدالحميد", "e.g., Abdullah Abdulhamid"),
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
                label = tr("رقم الجوال", "Mobile Number"),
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
                label = tr("البريد الإلكتروني (اختياري)", "Email (Optional)"),
                placeholder = "name@domain.com",
                keyboardType = KeyboardType.Email,
                leadingIcon = Icons.Rounded.Email,
                imeAction = ImeAction.Next,
                focusRequester = emailFocus,
                nextFocusRequester = pinFocus,
                testTag = "user_email_input"
            )

            EmeraldDropdownSelector(
                label = tr("الدور الوظيفي", "Role"),
                selectedText = role.localizedLabel(lang),
                options = UserRole.entries,
                optionLabel = { it.localizedLabel(lang) },
                onSelect = { role = it },
                leadingIcon = Icons.Rounded.Badge
            )

            EmeraldTextField(
                value = pinCode,
                onValueChange = { if (it.length <= 4 && it.all { ch -> ch.isDigit() }) pinCode = it },
                label = tr("رمز مرور خاص (4 أرقام - اختياري)", "Personal PIN (4 digits - Optional)"),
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
                        errorMsg = lLang(lang, "يرجى إدخال الاسم الكامل ورقم الجوال", "Please enter full name and mobile number")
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
                Text(tr("حفظ وتفعيل الحساب", "Save & Activate Account"), color = colors.onPrimary, style = MaterialTheme.typography.titleMedium)
            }
    }
}

@Composable
fun AboutSupportScreen(
    uiState: MainUiState,
    onOpenUserAccounts: () -> Unit,
    onDeleteAllConfirmed: () -> Unit,
    onLogout: () -> Unit,
    isRouteActive: Boolean = true
) {
    val colors = AppColors.current
    val lang = LocalAppLanguage.current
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
    ResetOnRouteLeaveEffect(
        isRouteActive = LocalRouteActive.current && isRouteActive,
        listState = listState
    ) {
        showRatingDialog = false
        showSuggestionDialog = false
        showSupportFaq = false
        infoModalType = null
        showWipeStep1 = false
        showWipeCodeDialog = false
        enteredVerifyCode = ""
        wipeCodeError = null
    }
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
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(
                        androidx.compose.ui.graphics.Brush.linearGradient(
                            colors = listOf(colors.heroGradientStart, colors.heroGradientEnd)
                        )
                    )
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
                                contentDescription = tr("شعار Aqar Plus", "Aqar Plus Logo"),
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(4.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        val devDisplay = if (lang == "en") "Abdullah Abdulhamid" else DEVELOPER_NAME
                        Column {
                            Text("Aqar Plus | عقار بلس", style = MaterialTheme.typography.titleLarge, color = colors.onHero)
                            Text(tr("الإصدار 1.4.0  •  تطوير: $DEVELOPER_NAME", "Version 1.4.0  •  By: $devDisplay"), style = MaterialTheme.typography.bodyMedium, color = colors.onHero.copy(alpha = 0.85f))
                        }
                    }

                    HorizontalDivider(color = colors.onHero.copy(alpha = 0.2f))

                    val devDisplay = if (lang == "en") "Abdullah Abdulhamid" else DEVELOPER_NAME
                    Text(tr("بيانات التواصل المباشر مع المطور والدعم:", "Direct Developer & Support Contact:"), style = MaterialTheme.typography.labelMedium, color = colors.onHero.copy(alpha = 0.85f))
                    Text(tr("• الاسم: $DEVELOPER_NAME", "• Name: $devDisplay"), style = MaterialTheme.typography.bodyMedium, color = colors.onHero)
                    Text(tr("• الجوال / واتساب: $DEVELOPER_PHONE", "• Phone / WhatsApp: $DEVELOPER_PHONE"), style = MaterialTheme.typography.bodyMedium, color = colors.onHero)
                    Text(tr("• البريد الإلكتروني: $DEVELOPER_EMAIL", "• Email: $DEVELOPER_EMAIL"), style = MaterialTheme.typography.bodyMedium, color = colors.onHero)

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$DEVELOPER_PHONE")))
                            },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.surface, contentColor = colors.primaryAccent),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Call, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(tr("اتصال", "Call"), color = colors.primaryAccent)
                        }
                        Button(
                            onClick = {
                                ReportExporter.shareTextToWhatsApp(
                                    context = context,
                                    message = lLang(lang, "السلام عليكم أستاذ عبدالله، أتواصل معكم بخصوص تطبيق Aqar Plus:", "Hello, I am reaching out regarding Aqar Plus:"),
                                    targetPhone = DEVELOPER_PHONE
                                )
                            },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.surface, contentColor = colors.primaryAccent),
                            modifier = Modifier.weight(1f)
                        ) {
                            WhatsAppIcon(contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(tr("واتساب", "WhatsApp"), color = colors.primaryAccent)
                        }
                        Button(
                            onClick = {
                                ReportExporter.shareViaEmail(
                                    context = context,
                                    subject = lLang(lang, "تواصل بخصوص تطبيق Aqar Plus", "Inquiry regarding Aqar Plus"),
                                    body = lLang(lang, "مرحباً فريق الدعم،\n", "Hello Support Team,\n"),
                                    recipientEmail = DEVELOPER_EMAIL
                                )
                            },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.surface, contentColor = colors.primaryAccent),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Email, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(tr("إيميل", "Email"), color = colors.primaryAccent)
                        }
                    }
                }
            }
        }

        // Interaction & Feedback Items
        item {
            AboutActionCard(
                icon = Icons.Rounded.RateReview,
                title = tr("تقييم التطبيق", "Rate the App"),
                subtitle = tr("شاركنا تقييمك ومستوى رضاك عن تجربة الاستخدام", "Share your rating and experience feedback"),
                accent = colors.tertiary,
                testTag = "about_rate_app"
            ) { showRatingDialog = true }
        }

        item {
            AboutActionCard(
                icon = Icons.Rounded.RateReview,
                isWhatsApp = true,
                title = tr("إرسال مقترح عبر الواتساب", "Send Suggestion via WhatsApp"),
                subtitle = tr("تواصل مباشرة على واتساب ($DEVELOPER_PHONE) لإرسال أفكار ومقترحات التطوير", "Message directly on WhatsApp ($DEVELOPER_PHONE) with ideas and suggestions"),
                accent = colors.primaryAccent,
                testTag = "about_send_suggestion"
            ) { showSuggestionDialog = true }
        }

        item {
            AboutActionCard(
                icon = Icons.Rounded.SupportAgent,
                title = tr("الدعم والمساعدة", "Support & Help"),
                subtitle = tr("الأسئلة الشائعة، إرشادات الاستخدام، والتواصل المباشر مع الدعم الفني", "FAQs, user guides, and direct technical support"),
                accent = colors.primaryAccent,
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
                        Text(tr("الأسئلة الشائعة للدعم الفني:", "Technical Support FAQs:"), style = MaterialTheme.typography.titleMedium, color = colors.primaryAccent)
                        Text(tr("• كيف أنشئ نسخة احتياطية؟ من المزيد ← النسخ الاحتياطي للحفظ على الجهاز أو جوجل درايف.", "• How do I create a backup? Go to More > Backup to save on device or Google Drive."), style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
                        Text(tr("• كيف أخصص تصميم الإيصال؟ من المزيد ← معلومات الشركة كاملة ← تخصيص الإيصال والتقارير.", "• How do I customize receipt style? Go to More > Company Profile > Receipt & Report Customization."), style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
                        Text(tr("• هل بياناتي محفوظة بأمان؟ جميع البيانات تُحفظ محلياً على جهازك مع تشفير اختياري برمز PIN.", "• Is my data safe? All records stay stored locally on your device with optional PIN lock protection."), style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    ReportExporter.shareTextToWhatsApp(context, lLang(lang, "مرحباً، أحتاج مساعدة في تطبيق Aqar Plus:", "Hello, I need help with Aqar Plus:"), DEVELOPER_PHONE)
                                },
                                border = BorderStroke(1.dp, colors.primaryAccent),
                                modifier = Modifier.weight(1f)
                            ) { Text(tr("دعم واتساب", "WhatsApp Support"), color = colors.primaryAccent) }
                            OutlinedButton(
                                onClick = {
                                    ReportExporter.shareViaEmail(context, subject = lLang(lang, "طلب دعم فني - Aqar Plus", "Support Request - Aqar Plus"), body = lLang(lang, "تفاصيل الاستفسار:\n", "Inquiry details:\n"), recipientEmail = DEVELOPER_EMAIL)
                                },
                                border = BorderStroke(1.dp, colors.primaryAccent),
                                modifier = Modifier.weight(1f)
                            ) { Text(tr("دعم إيميل", "Email Support"), color = colors.primaryAccent) }
                        }
                    }
                }
            }
        }

        // Legal, Privacy & Diagnostics
        item {
            Text(tr("السياسات والتشخيص", "Policies & Diagnostics"), style = MaterialTheme.typography.labelLarge, color = colors.textMuted, modifier = Modifier.padding(horizontal = 4.dp))
        }

        item {
            AboutActionCard(
                icon = Icons.Rounded.Info,
                title = tr("عن التطبيق", "About the App"),
                subtitle = tr("نظرة شاملة على مميزات منصة Aqar Plus لإدارة العقارات", "Overview of Aqar Plus property management features"),
                accent = colors.primaryAccent
            ) { infoModalType = "ABOUT" }
        }

        item {
            AboutActionCard(
                icon = Icons.Rounded.PrivacyTip,
                title = tr("الخصوصية والتشخيص", "Privacy & Diagnostics"),
                subtitle = tr("بيان الخصوصية المحلية وحالة قاعدة البيانات والتشخيص الفني", "Local privacy statement, database status & diagnostics"),
                accent = colors.secondaryAccent
            ) { infoModalType = "PRIVACY" }
        }

        item {
            AboutActionCard(
                icon = Icons.Rounded.Description,
                title = tr("سياسة الاستخدام", "Usage Policy"),
                subtitle = tr("ضوابط الاستخدام السليم وحفظ النسخ الاحتياطية", "Usage guidelines and backup responsibilities"),
                accent = colors.primaryAccent
            ) { infoModalType = "POLICY" }
        }

        item {
            AboutActionCard(
                icon = Icons.Rounded.Gavel,
                title = tr("الشروط والأحكام", "Terms & Conditions"),
                subtitle = tr("الأحكام القانونية والتزامات الاستخدام والترخيص", "Legal terms, usage obligations, and licensing"),
                accent = colors.tertiary
            ) { infoModalType = "TERMS" }
        }

        // Accounts, Logout & Full Wipe w/ Quick Confirmation Code
        item {
            Text(tr("الحسابات والأمان", "Accounts & Security"), style = MaterialTheme.typography.labelLarge, color = colors.textMuted, modifier = Modifier.padding(horizontal = 4.dp))
        }

        item {
            AboutActionCard(
                icon = Icons.Rounded.ManageAccounts,
                title = tr("إدارة وتسجيل المستخدمين", "Manage & Register Users"),
                subtitle = lLang(lang, "${uiState.userAccounts.size} حساب مسجل في التطبيق", "${uiState.userAccounts.size} registered account(s)"),
                accent = colors.primaryAccent,
                onClick = onOpenUserAccounts
            )
        }

        item {
            AboutActionCard(
                icon = Icons.AutoMirrored.Rounded.Logout,
                title = tr("تسجيل الخروج", "Sign Out"),
                subtitle = tr("قفل الجلسة الحالية والعودة إلى شاشة الدخول", "Lock current session and return to sign-in screen"),
                accent = colors.tertiary,
                testTag = "about_logout_button",
                onClick = onLogout
            )
        }

        item {
            AboutActionCard(
                icon = Icons.Rounded.DeleteForever,
                title = tr("حذف جميع البيانات والحسابات", "Delete All Data & Accounts"),
                subtitle = tr("مسح شامل لكافة السجلات والحسابات والإعدادات مع تأكيد برمز سريع", "Wipe all records, accounts, and settings with quick verification code"),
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
            title = { Text(tr("تقييم تطبيق Aqar Plus", "Rate Aqar Plus"), style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(tr("ما مدى رضاك عن التطبيق؟", "How satisfied are you with the app?"), style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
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
                                    contentDescription = lLang(lang, "$star نجوم", "$star stars"),
                                    tint = if (star <= selectedStars) Color(0xFFF59E0B) else colors.textMuted,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        }
                    }
                    EmeraldTextField(
                        value = reviewNote,
                        onValueChange = { reviewNote = it },
                        label = tr("ملاحظاتك (اختياري)", "Your Notes (Optional)"),
                        placeholder = tr("اكتب رأيك أو تجربتك...", "Write your feedback or experience..."),
                        singleLine = false,
                        imeAction = ImeAction.Done,
                        testTag = "rating_review_note_input"
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val msg = lLang(
                        lang,
                        "تقييمي لتطبيق Aqar Plus: $selectedStars/5 نجوم\n${reviewNote.trim()}",
                        "My Aqar Plus rating: $selectedStars/5 stars\n${reviewNote.trim()}"
                    )
                    showRatingDialog = false
                    ReportExporter.shareTextToWhatsApp(context, msg, DEVELOPER_PHONE)
                }) {
                    Text(tr("إرسال التقييم", "Send Rating"), color = colors.primaryAccent, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRatingDialog = false }) { Text(tr("إغلاق", "Close"), color = colors.textMuted) }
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
            title = { Text(tr("إرسال مقترح تطوير", "Send Feature Suggestion"), style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val devDisplay = if (lang == "en") "Abdullah Abdulhamid" else DEVELOPER_NAME
                    Text(tr("سيتم إرسال مقترحك مباشرة عبر واتساب إلى $DEVELOPER_NAME ($DEVELOPER_PHONE).", "Your suggestion will be sent directly via WhatsApp to $devDisplay ($DEVELOPER_PHONE)."), style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
                    EmeraldTextField(
                        value = suggestionText,
                        onValueChange = { suggestionText = it },
                        label = tr("نص المقترح", "Suggestion"),
                        placeholder = tr("اكتب الميزة أو التطوير الذي تقترحه...", "Describe the feature or improvement you suggest..."),
                        singleLine = false,
                        imeAction = ImeAction.Done,
                        testTag = "suggestion_text_input"
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val msg = lLang(
                        lang,
                        "مقترح لتطبيق Aqar Plus:\n${suggestionText.ifBlank { "أود مشاركة مقترح لتحسين التطبيق" }}",
                        "Suggestion for Aqar Plus:\n${suggestionText.ifBlank { "I'd like to share a suggestion to improve the app" }}"
                    )
                    showSuggestionDialog = false
                    ReportExporter.shareTextToWhatsApp(context, msg, DEVELOPER_PHONE)
                }) {
                    Text(tr("إرسال على الواتساب", "Send via WhatsApp"), color = colors.primaryAccent, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSuggestionDialog = false }) { Text(tr("إلغاء", "Cancel"), color = colors.textMuted) }
            }
        )
    }

    // 3. About / Privacy & Diagnostics / Policy / Terms Modal
    infoModalType?.let { type ->
        val (title, body) = if (lang == "en") {
            when (type) {
                "ABOUT" -> "About Aqar Plus" to buildString {
                    appendLine("A comprehensive local-first platform to manage properties, units, leases, tenants, financial receipts, maintenance, and marketing.")
                    appendLine("\nDeveloper: Abdullah Abdulhamid")
                    appendLine("Phone: $DEVELOPER_PHONE")
                    appendLine("Email: $DEVELOPER_EMAIL")
                    append("Current Version: 1.4.0")
                }
                "PRIVACY" -> "Privacy & Diagnostics" to buildString {
                    appendLine("• Local Privacy: All properties, tenants, and document records stay on your device without uploading to external servers, except when you explicitly connect Microsoft To Do or share backups.")
                    appendLine("\n• Local Diagnostics:")
                    appendLine("- Properties: ${uiState.properties.size} | Units: ${uiState.units.size}")
                    appendLine("- Tenants: ${uiState.tenants.size} | Receipts: ${uiState.payments.size}")
                    appendLine("- Expenses & Maintenance: ${uiState.expenses.size} | Accounts: ${uiState.userAccounts.size}")
                    appendLine("- Last Backup: ${if (uiState.settings.lastBackupMillis > 0L) Formatters.formatDate(uiState.settings.lastBackupMillis) else "None yet"}")
                    append("- Database Engine: Room v11")
                }
                "POLICY" -> "Usage Policy" to buildString {
                    appendLine("1. This app is designed to organize real estate operations, rent collection, leases, and maintenance.")
                    appendLine("2. Users are responsible for taking periodic backups via device storage or Google Drive.")
                    append("3. Enabling PIN protection is recommended to safeguard financial records and ID documents.")
                }
                else -> "Terms & Conditions" to buildString {
                    appendLine("1. By using Aqar Plus, you acknowledge that all entered records remain under your responsibility and management.")
                    appendLine("2. Exported PDF and Excel reports are organizational aids and should be reviewed for official accounting.")
                    append("3. Support & Legal Contact: $DEVELOPER_EMAIL | $DEVELOPER_PHONE.")
                }
            }
        } else {
            when (type) {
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
                    append("- إصدار قاعدة البيانات: Room v11")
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
                    Text(tr("إغلاق", "Close"), color = colors.primaryAccent, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    // 4. Wipe All Data & Accounts Step 1 (Approval) -> Generates Quick Verification Code
    if (showWipeStep1) {
        AlertDialog(
            onDismissRequest = { showWipeStep1 = false },
            containerColor = colors.surface,
            title = { Text(tr("تحذير: حذف جميع البيانات والحسابات", "Warning: Delete All Data & Accounts"), style = MaterialTheme.typography.headlineMedium, color = colors.error) },
            text = {
                Text(
                    tr("سيؤدي هذا الإجراء إلى مسح كافة العقارات والوحدات والمستأجرين والسندات والمرفقات وحسابات المستخدمين وإعادة ضبط التطبيق بالكامل. هل توافق على المتابعة لإظهار رمز التأكيد السريع؟", "This will wipe all properties, units, tenants, receipts, attachments, and user accounts and reset the app. Proceed to generate a quick verification code?"),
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
                    Text(tr("موافق، إظهار الرمز السريع", "Proceed & Show Code"), color = colors.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showWipeStep1 = false }) { Text(tr("إلغاء", "Cancel"), color = colors.textMuted) }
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
            title = { Text(tr("تأكيد الحذف بالرمز السريع", "Confirm Deletion with Code"), style = MaterialTheme.typography.headlineMedium, color = colors.error) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(tr("أدخل رمز التأكيد السريع الظاهر أدناه لإتمام حذف جميع البيانات والحسابات:", "Enter the 4-digit verification code below to confirm deleting all data and accounts:"), style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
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
                        label = tr("أدخل الرمز المكون من 4 أرقام", "Enter the 4-digit code"),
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
                            wipeCodeError = lLang(lang, "الرمز غير مطابق، أدخل الرمز $quickVerifyCode", "Code mismatch, please enter $quickVerifyCode")
                        }
                    }
                ) {
                    Text(tr("تأكيد الحذف النهائي", "Confirm Permanent Delete"), color = colors.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showWipeCodeDialog = false }) { Text(tr("إلغاء", "Cancel"), color = colors.textMuted) }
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
