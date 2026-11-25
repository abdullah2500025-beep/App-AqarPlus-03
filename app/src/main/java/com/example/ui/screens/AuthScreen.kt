package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.CompanySettings
import com.example.data.local.UserAccountEntity
import com.example.ui.components.EmeraldTextField
import com.example.ui.components.StatusPill
import com.example.ui.components.emeraldSwitchColors
import com.example.ui.components.safeRequestFocus
import com.example.localization.lLang
import com.example.localization.localizedLabel
import com.example.localization.tr
import com.example.ui.theme.AppColors
import com.example.ui.theme.LocalAppLanguage

@Composable
fun AuthScreen(
    settings: CompanySettings,
    userAccounts: List<UserAccountEntity> = emptyList(),
    pinError: String?,
    onClearPinError: () -> Unit,
    onVerifyPin: (String) -> Unit,
    onUnlockWithoutPin: () -> Unit = {},
    onSwitchUser: (UserAccountEntity) -> Unit = {},
    onCompleteOnboarding: (ownerName: String, officeName: String, pinEnabled: Boolean, pinCode: String, loadDemo: Boolean) -> Unit
) {
    val colors = AppColors.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvasBg)
            .safeDrawingPadding(),
        contentAlignment = Alignment.Center
    ) {
        when {
            !settings.hasCompletedOnboarding -> {
                OnboardingSetupContent(
                    defaultOfficeName = settings.officeName,
                    onCompleteOnboarding = onCompleteOnboarding
                )
            }
            settings.pinEnabled -> {
                PinUnlockContent(
                    settings = settings,
                    pinError = pinError,
                    onClearPinError = onClearPinError,
                    onVerifyPin = onVerifyPin
                )
            }
            else -> {
                WelcomeBackUnlockContent(
                    settings = settings,
                    userAccounts = userAccounts,
                    onSwitchUser = onSwitchUser,
                    onEnterApp = onUnlockWithoutPin
                )
            }
        }
    }
}

@Composable
private fun WelcomeBackUnlockContent(
    settings: CompanySettings,
    userAccounts: List<UserAccountEntity>,
    onSwitchUser: (UserAccountEntity) -> Unit,
    onEnterApp: () -> Unit
) {
    val colors = AppColors.current
    val lang = LocalAppLanguage.current
    val currentUser = userAccounts.find { it.isCurrent } ?: userAccounts.firstOrNull()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 440.dp)
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color.White,
            border = BorderStroke(1.dp, colors.border),
            shadowElevation = 2.dp
        ) {
            Image(
                painter = painterResource(id = R.drawable.logo_aqar_plus),
                contentDescription = tr("شعار Aqar Plus", "Aqar Plus Logo"),
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .width(136.dp)
                    .height(80.dp)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = settings.officeName.ifBlank { "Aqar Plus | عقار بلس" },
                style = MaterialTheme.typography.headlineMedium,
                color = colors.textPrimary,
                textAlign = TextAlign.Center
            )
            val fallbackOwner = tr("المالك", "Owner")
            Text(
                text = tr("مرحباً بعودتك، ${currentUser?.fullName ?: settings.ownerName.ifBlank { fallbackOwner }}", "Welcome back, ${currentUser?.fullName ?: settings.ownerName.ifBlank { fallbackOwner }}"),
                style = MaterialTheme.typography.titleMedium,
                color = colors.primaryAccent,
                textAlign = TextAlign.Center
            )
            Text(
                text = tr("تم تسجيل الخروج بنجاح. اضغط أدناه للدخول ومتابعة إدارة أملاكك.", "Signed out successfully. Tap below to continue managing your properties."),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textMuted,
                textAlign = TextAlign.Center
            )
        }

        if (userAccounts.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(tr("اختيار حساب الدخول", "Select Sign-In Account"), style = MaterialTheme.typography.labelLarge, color = colors.textMuted)
                    userAccounts.forEach { user ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (user.isCurrent) colors.primaryAccent.copy(alpha = 0.1f) else colors.canvasBg,
                            border = BorderStroke(1.dp, if (user.isCurrent) colors.primaryAccent else colors.border),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSwitchUser(user) }
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(user.fullName, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                                    Text(user.roleEnum.localizedLabel(lang), style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
                                }
                                if (user.isCurrent) {
                                    StatusPill(tr("الحالي", "Current"), colors.successBg, colors.successText)
                                }
                            }
                        }
                    }
                }
            }
        }

        Button(
            onClick = onEnterApp,
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("welcome_back_login_button")
        ) {
            Text(tr("تسجيل الدخول للتطبيق", "Sign In to App"), color = colors.onPrimary, style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun OnboardingSetupContent(
    defaultOfficeName: String,
    onCompleteOnboarding: (String, String, Boolean, String, Boolean) -> Unit
) {
    val colors = AppColors.current
    val lang = LocalAppLanguage.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val ownerFocus = remember { FocusRequester() }
    val officeFocus = remember { FocusRequester() }
    val pinFocus = remember { FocusRequester() }

    var ownerName by remember { mutableStateOf("") }
    var officeName by remember { mutableStateOf(defaultOfficeName) }
    var enablePin by remember { mutableStateOf(false) }
    var pinCode by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 560.dp)
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(
                    Brush.linearGradient(
                        colors = listOf(colors.heroGradientStart, colors.heroGradientEnd)
                    )
                )
                .padding(24.dp)
        ) {
            Column {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.White
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.logo_aqar_plus),
                        contentDescription = tr("شعار Aqar Plus", "Aqar Plus Logo"),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .width(132.dp)
                            .height(78.dp)
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = tr("مرحباً بك في Aqar Plus", "Welcome to Aqar Plus"),
                    style = MaterialTheme.typography.headlineLarge,
                    color = colors.onHero
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = tr("نظامك المحلي المتكامل لإدارة العقارات، الوحدات، عقود المستأجرين، السندات المالية، وتصدير تقارير PDF و Excel بأمان تام على جهازك.", "Your complete local-first real estate manager for properties, units, tenant leases, financial receipts, and PDF/Excel reports."),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onHero.copy(alpha = 0.88f)
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(20.dp),
            color = colors.surface,
            border = BorderStroke(1.dp, colors.border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = tr("إعداد ملف المالك / المكتب", "Owner / Office Profile Setup"),
                    style = MaterialTheme.typography.headlineMedium,
                    color = colors.textPrimary
                )

                EmeraldTextField(
                    value = ownerName,
                    onValueChange = { ownerName = it },
                    label = tr("اسم المالك أو المشرف", "Owner / Supervisor Name"),
                    placeholder = tr("مثال: محمد عبدالله", "e.g., Mohammed Abdullah"),
                    leadingIcon = Icons.Rounded.Person,
                    imeAction = ImeAction.Next,
                    focusRequester = ownerFocus,
                    nextFocusRequester = officeFocus,
                    testTag = "onboarding_owner_input"
                )

                EmeraldTextField(
                    value = officeName,
                    onValueChange = { officeName = it },
                    label = tr("اسم المكتب أو المؤسسة العقارية", "Real Estate Office Name"),
                    placeholder = "Aqar Plus | عقار بلس",
                    leadingIcon = Icons.Rounded.Business,
                    imeAction = if (enablePin) ImeAction.Next else ImeAction.Done,
                    focusRequester = officeFocus,
                    onImeAction = {
                        if (enablePin) {
                            safeRequestFocus(true to pinFocus) {
                                keyboardController?.hide()
                                focusManager.clearFocus()
                            }
                        } else {
                            keyboardController?.hide()
                            focusManager.clearFocus()
                        }
                    },
                    testTag = "onboarding_office_input"
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(colors.border)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.primaryAccent.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = null,
                                tint = colors.primaryAccent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = tr("حماية برمز دخول محلي (PIN)", "Local PIN Lock Protection"),
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.textPrimary
                            )
                            Text(
                                text = tr("لحماية بيانات العقارات والمستأجرين", "Protect property and tenant records"),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textMuted
                            )
                        }
                    }
                    Switch(
                        checked = enablePin,
                        onCheckedChange = {
                            enablePin = it
                            pinError = null
                        },
                        colors = emeraldSwitchColors(),
                        modifier = Modifier.testTag("onboarding_pin_switch")
                    )
                }

                AnimatedVisibility(visible = enablePin) {
                    Column {
                        EmeraldTextField(
                            value = pinCode,
                            onValueChange = { input ->
                                if (input.length <= 4 && input.all { it.isDigit() }) {
                                    pinCode = input
                                    pinError = null
                                }
                            },
                            label = tr("رمز الدخول (4 أرقام)", "Passcode (4 digits)"),
                            placeholder = "••••",
                            required = true,
                            leadingIcon = Icons.Rounded.Lock,
                            keyboardType = KeyboardType.NumberPassword,
                            imeAction = ImeAction.Done,
                            focusRequester = pinFocus,
                            testTag = "onboarding_pin_input"
                        )
                        if (pinError != null) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = pinError!!,
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.error
                            )
                        }
                    }
                }
            }
        }

        Button(
            onClick = {
                if (enablePin && pinCode.length != 4) {
                    pinError = lLang(lang, "يرجى إدخال رمز مكون من 4 أرقام", "Please enter a 4-digit PIN")
                } else {
                    onCompleteOnboarding(
                        ownerName.ifBlank { lLang(lang, "المالك", "Owner") },
                        officeName.ifBlank { "Aqar Plus | عقار بلس" },
                        enablePin,
                        pinCode,
                        false
                    )
                }
            },
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .testTag("onboarding_start_button")
        ) {
            Text(
                text = tr("دخول وبدء الإدارة", "Enter & Start Managing"),
                style = MaterialTheme.typography.titleMedium,
                color = colors.onPrimary
            )
        }

        OutlinedButton(
            onClick = {
                if (enablePin && pinCode.length != 4) {
                    pinError = lLang(lang, "يرجى إدخال رمز مكون من 4 أرقام", "Please enter a 4-digit PIN")
                } else {
                    onCompleteOnboarding(
                        ownerName.ifBlank { lLang(lang, "المالك", "Owner") },
                        officeName.ifBlank { "Aqar Plus | عقار بلس" },
                        enablePin,
                        pinCode,
                        true
                    )
                }
            },
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, colors.primaryAccent),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("onboarding_demo_button")
        ) {
            Text(
                text = tr("دخول مع بيانات نموذجية للمعاينة", "Explore with Sample Demo Data"),
                style = MaterialTheme.typography.labelLarge,
                color = colors.primaryAccent
            )
        }
    }
}

@Composable
private fun PinUnlockContent(
    settings: CompanySettings,
    pinError: String?,
    onClearPinError: () -> Unit,
    onVerifyPin: (String) -> Unit
) {
    val colors = AppColors.current
    var enteredPin by remember { mutableStateOf("") }

    fun appendDigit(digit: String) {
        if (enteredPin.length < 4) {
            onClearPinError()
            val next = enteredPin + digit
            enteredPin = next
            if (next.length == 4) {
                onVerifyPin(next)
                enteredPin = ""
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 420.dp)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color.White,
            border = BorderStroke(1.dp, colors.border)
        ) {
            Image(
                painter = painterResource(id = R.drawable.logo_aqar_plus),
                contentDescription = tr("شعار Aqar Plus", "Aqar Plus Logo"),
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .width(116.dp)
                    .height(68.dp)
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = settings.officeName.ifBlank { "Aqar Plus | عقار بلس" },
                style = MaterialTheme.typography.headlineMedium,
                color = colors.textPrimary,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = tr("أدخل رمز الحماية المكون من 4 أرقام للمتابعة", "Enter the 4-digit security PIN to continue"),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textMuted,
                textAlign = TextAlign.Center
            )
        }

        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.testTag("pin_dots_row")
            ) {
                repeat(4) { index ->
                    val filled = index < enteredPin.length
                    Box(
                        modifier = Modifier
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(if (filled) colors.primaryAccent else Color.Transparent)
                            .border(2.dp, if (filled) colors.primaryAccent else colors.inputBorder, CircleShape)
                            .testTag("pin_dot_$index")
                    )
                }
            }
        }

        if (!pinError.isNullOrBlank()) {
            Text(
                text = pinError,
                style = MaterialTheme.typography.labelLarge,
                color = colors.error,
                textAlign = TextAlign.Center
            )
        }

        val rows = listOf(
            listOf("1", "2", "3"),
            listOf("4", "5", "6"),
            listOf("7", "8", "9"),
            listOf("", "0", "DEL")
        )
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.testTag("pin_keypad_container")
            ) {
                rows.forEach { row ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(20.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        row.forEach { key ->
                            when (key) {
                                "" -> Spacer(modifier = Modifier.size(72.dp))
                                "DEL" -> Surface(
                                    shape = CircleShape,
                                    color = colors.surface,
                                    border = BorderStroke(1.dp, colors.border),
                                    modifier = Modifier
                                        .size(72.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            if (enteredPin.isNotEmpty()) {
                                                enteredPin = enteredPin.dropLast(1)
                                            }
                                        }
                                        .testTag("pin_backspace")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.Backspace,
                                            contentDescription = tr("مسح", "Delete"),
                                            tint = colors.textPrimary
                                        )
                                    }
                                }
                                else -> Surface(
                                    shape = CircleShape,
                                    color = colors.surface,
                                    border = BorderStroke(1.dp, colors.border),
                                    modifier = Modifier
                                        .size(72.dp)
                                        .clip(CircleShape)
                                        .clickable { appendDigit(key) }
                                        .testTag("pin_key_$key")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = key,
                                            style = MaterialTheme.typography.headlineMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.textPrimary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
