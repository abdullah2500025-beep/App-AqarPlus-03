package com.example.ui.components

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.text.style.MetricAffectingSpan
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActionScope
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import com.example.localization.tr
import com.example.ui.theme.AppColors
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SaudiRiyalFontFamily
import com.example.ui.theme.SaudiRiyalFontSupport
import com.example.utils.Formatters
import kotlinx.coroutines.delay

data class CurrencyDisplaySpec(
    val formattedNumber: String,
    val currencyToken: String,
    val usesSaudiRiyalGlyph: Boolean,
    val plainText: String,
    val accessibilityLabel: String
)

object CurrencyDisplayHelper {

    fun resolveSpec(
        context: Context,
        amount: Double,
        currencySymbol: String = SaudiRiyalFontSupport.FALLBACK_SYMBOL,
        forceFallback: Boolean = false,
        customGlyphProbe: ((Typeface, String) -> Boolean)? = null
    ): CurrencyDisplaySpec {
        val numberStr = Formatters.formatNumber(amount)
        val isRiyal = SaudiRiyalFontSupport.isSaudiRiyalCurrency(currencySymbol)
        val glyphOk = isRiyal && SaudiRiyalFontSupport.isGlyphSupported(
            context = context,
            forceFallback = forceFallback,
            customGlyphProbe = customGlyphProbe
        )
        val token = when {
            glyphOk -> SaudiRiyalFontSupport.SYMBOL_STRING
            isRiyal -> SaudiRiyalFontSupport.FALLBACK_SYMBOL
            else -> currencySymbol.trim().ifEmpty { SaudiRiyalFontSupport.FALLBACK_SYMBOL }
        }
        val lang = Formatters.languageCode()
        val spokenCurrency = when {
            isRiyal && lang == "en" -> "SAR"
            isRiyal -> "ريال سعودي"
            else -> token
        }
        return CurrencyDisplaySpec(
            formattedNumber = numberStr,
            currencyToken = token,
            usesSaudiRiyalGlyph = glyphOk,
            plainText = "$numberStr $token",
            accessibilityLabel = "$numberStr $spokenCurrency"
        )
    }

    fun resolveCurrencyBadgeSpec(
        context: Context,
        currencySymbol: String = SaudiRiyalFontSupport.FALLBACK_SYMBOL,
        forceFallback: Boolean = false
    ): Pair<String, Boolean> {
        val clean = currencySymbol.trim()
        if (clean.isEmpty()) return "" to false
        val isRiyal = SaudiRiyalFontSupport.isSaudiRiyalCurrency(clean)
        val glyphOk = isRiyal && SaudiRiyalFontSupport.isGlyphSupported(
            context = context,
            forceFallback = forceFallback
        )
        return when {
            glyphOk -> SaudiRiyalFontSupport.SYMBOL_STRING to true
            isRiyal -> SaudiRiyalFontSupport.FALLBACK_SYMBOL to false
            else -> clean to false
        }
    }

    fun buildAnnotatedTextWithSaudiRiyal(
        text: String,
        baseFontSize: TextUnit = TextUnit.Unspecified,
        symbolScale: Float = 1.15f,
        symbolWeight: FontWeight = FontWeight.Bold,
        symbolColor: Color = Color.Unspecified
    ): AnnotatedString = buildAnnotatedString {
        val targetChar = SaudiRiyalFontSupport.SYMBOL_CHAR
        if (!text.contains(targetChar)) {
            append(text)
            return@buildAnnotatedString
        }
        val scaledSize = if (baseFontSize.isSpecified) baseFontSize * symbolScale else TextUnit.Unspecified
        text.forEach { ch ->
            if (ch == targetChar) {
                withStyle(
                    SpanStyle(
                        fontFamily = SaudiRiyalFontFamily,
                        fontWeight = symbolWeight,
                        fontSize = scaledSize,
                        color = symbolColor
                    )
                ) {
                    append(ch)
                }
            } else {
                append(ch)
            }
        }
    }

    fun buildComposeCurrencyAnnotatedString(
        spec: CurrencyDisplaySpec,
        baseTextStyle: TextStyle,
        symbolWeight: FontWeight = FontWeight.Normal,
        symbolColor: Color = Color.Unspecified,
        symbolScale: Float = 1.08f
    ): AnnotatedString = buildAnnotatedString {
        append(spec.formattedNumber)
        append(' ')
        if (spec.usesSaudiRiyalGlyph) {
            val baseSize = baseTextStyle.fontSize
            val scaledSize = if (baseSize.isSpecified) baseSize * symbolScale else TextUnit.Unspecified
            withStyle(
                SpanStyle(
                    fontFamily = SaudiRiyalFontFamily,
                    fontWeight = symbolWeight,
                    fontSize = scaledSize,
                    color = symbolColor
                )
            ) {
                append(spec.currencyToken)
            }
        } else {
            if (symbolColor != Color.Unspecified) {
                withStyle(SpanStyle(color = symbolColor, fontWeight = symbolWeight)) {
                    append(spec.currencyToken)
                }
            } else {
                append(spec.currencyToken)
            }
        }
    }

    fun normalizeNumericInput(input: String): String {
        val latin = Formatters.toLatinDigits(input)
            .replace('\u066B', '.')
            .replace(',', '.')
        val sb = StringBuilder(latin.length)
        var seenDot = false
        for (ch in latin) {
            when {
                ch.isDigit() -> sb.append(ch)
                ch == '.' && !seenDot -> {
                    seenDot = true
                    sb.append('.')
                }
            }
        }
        return sb.toString()
    }
}

@Composable
fun MoneyText(
    amount: Double,
    currencySymbol: String = SaudiRiyalFontSupport.FALLBACK_SYMBOL,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.titleMedium,
    color: Color = AppColors.current.textPrimary,
    symbolColor: Color = Color.Unspecified,
    maxLines: Int = 1,
    overflow: TextOverflow = TextOverflow.Ellipsis,
    forceFallback: Boolean = false,
    testTag: String = ""
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val numberMode = Formatters.numberFormatMode()
    val spec = remember(amount, currencySymbol, forceFallback, lang, numberMode) {
        CurrencyDisplayHelper.resolveSpec(
            context = context,
            amount = amount,
            currencySymbol = currencySymbol,
            forceFallback = forceFallback
        )
    }
    val annotated = remember(spec, style, symbolColor) {
        CurrencyDisplayHelper.buildComposeCurrencyAnnotatedString(
            spec = spec,
            baseTextStyle = style,
            symbolWeight = style.fontWeight ?: FontWeight.SemiBold,
            symbolColor = symbolColor
        )
    }
    Text(
        text = annotated,
        style = style,
        color = color,
        maxLines = maxLines,
        overflow = overflow,
        modifier = modifier
            .semantics { contentDescription = spec.accessibilityLabel }
            .then(if (testTag.isNotBlank()) Modifier.testTag(testTag) else Modifier)
    )
}

@Composable
fun SaudiRiyalBadgePill(
    currencySymbol: String = SaudiRiyalFontSupport.FALLBACK_SYMBOL,
    forceFallback: Boolean = false,
    accentColor: Color = AppColors.current.primaryAccent,
    modifier: Modifier = Modifier,
    testTag: String = ""
) {
    val context = LocalContext.current
    val colors = AppColors.current
    val isRiyal = SaudiRiyalFontSupport.isSaudiRiyalCurrency(currencySymbol)
    val glyphSupported = remember(currencySymbol, forceFallback) {
        isRiyal && SaudiRiyalFontSupport.isGlyphSupported(context, forceFallback = forceFallback)
    }
    val symbolText = when {
        glyphSupported -> SaudiRiyalFontSupport.SYMBOL_STRING
        isRiyal -> SaudiRiyalFontSupport.FALLBACK_SYMBOL
        else -> currencySymbol.trim().ifEmpty { SaudiRiyalFontSupport.FALLBACK_SYMBOL }
    }
    val spokenLabel = if (isRiyal) tr("ريال سعودي", "SAR") else symbolText

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = accentColor.copy(alpha = if (colors.isDark) 0.16f else 0.10f),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.25f)),
        modifier = modifier
    ) {
        val badgeTextStyle = if (glyphSupported) {
            val baseLabel = MaterialTheme.typography.labelLarge
            baseLabel.copy(
                fontFamily = SaudiRiyalFontFamily,
                fontSize = baseLabel.fontSize * 1.15f,
                lineHeight = baseLabel.lineHeight * 1.15f,
                fontWeight = FontWeight.Bold
            )
        } else {
            MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
        }
        Text(
            text = symbolText,
            style = badgeTextStyle,
            color = accentColor,
            maxLines = 1,
            modifier = Modifier
                .padding(horizontal = 8.dp, vertical = 4.dp)
                .semantics { contentDescription = spokenLabel }
                .then(if (testTag.isNotBlank()) Modifier.testTag(testTag) else Modifier)
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MoneyFieldComponent(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String = "0",
    required: Boolean = false,
    currencySymbol: String = SaudiRiyalFontSupport.FALLBACK_SYMBOL,
    forceFallback: Boolean = false,
    leadingIcon: ImageVector? = Icons.Rounded.Payments,
    imeAction: ImeAction = ImeAction.Next,
    onImeAction: (() -> Unit)? = null,
    focusRequester: FocusRequester? = null,
    nextFocusRequester: FocusRequester? = null,
    readOnly: Boolean = false,
    isError: Boolean = false,
    errorText: String? = null,
    helperText: String? = null,
    modifier: Modifier = Modifier,
    testTag: String = ""
) {
    val colors = AppColors.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    val density = LocalDensity.current
    val imeBottom = WindowInsets.ime.getBottom(density)
    var isFocused by remember { mutableStateOf(false) }
    var lastBroughtImeBottom by remember { mutableIntStateOf(-1) }
    var fieldSize by remember { mutableStateOf(IntSize.Zero) }

    LaunchedEffect(isFocused, imeBottom) {
        if (isFocused) {
            if (imeBottom < lastBroughtImeBottom) {
                lastBroughtImeBottom = imeBottom
            }
            if (lastBroughtImeBottom == -1 || imeBottom > lastBroughtImeBottom) {
                lastBroughtImeBottom = imeBottom
                delay(60)
                val extraBottomPx = with(density) { 24.dp.toPx() }
                val targetRect = if (fieldSize.width > 0 && fieldSize.height > 0) {
                    Rect(0f, 0f, fieldSize.width.toFloat(), fieldSize.height.toFloat() + extraBottomPx)
                } else {
                    null
                }
                bringIntoViewRequester.bringIntoView(targetRect)
            }
        } else {
            lastBroughtImeBottom = -1
        }
    }

    val effectiveImeAction = if (readOnly) ImeAction.None else imeAction
    val handleNext: KeyboardActionScope.() -> Unit = {
        when {
            onImeAction != null -> onImeAction()
            nextFocusRequester != null -> safeRequestFocus(true to nextFocusRequester) {
                focusManager.moveFocus(FocusDirection.Next)
            }
            else -> focusManager.moveFocus(FocusDirection.Next)
        }
    }
    val handleDone: KeyboardActionScope.() -> Unit = {
        if (onImeAction != null) {
            onImeAction()
        } else {
            keyboardController?.hide()
            focusManager.clearFocus()
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .onSizeChanged { fieldSize = it }
            .bringIntoViewRequester(bringIntoViewRequester)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isError) colors.error else colors.textPrimary
                )
                if (required) {
                    Text(
                        text = " *",
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.primaryAccent
                    )
                }
            }
        }
        OutlinedTextField(
            value = value,
            onValueChange = { raw ->
                val cleaned = raw.filter { ch ->
                    ch.isDigit() || ch == '.' || ch in '\u0660'..'\u0669' || ch == '\u066B'
                }
                onValueChange(cleaned)
            },
            placeholder = {
                if (placeholder.isNotBlank()) {
                    Text(placeholder, style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
                }
            },
            leadingIcon = leadingIcon?.let {
                {
                    Icon(
                        imageVector = it,
                        contentDescription = null,
                        tint = when {
                            isError -> colors.error
                            isFocused -> colors.primaryAccent
                            else -> colors.textMuted
                        },
                        modifier = Modifier.size(20.dp)
                    )
                }
            },
            trailingIcon = {
                SaudiRiyalBadgePill(
                    currencySymbol = currencySymbol,
                    forceFallback = forceFallback,
                    accentColor = if (isError) colors.error else colors.primaryAccent,
                    modifier = Modifier.padding(end = 6.dp),
                    testTag = if (testTag.isNotBlank()) "${testTag}_currency_badge" else ""
                )
            },
            singleLine = true,
            readOnly = readOnly,
            isError = isError,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Decimal,
                imeAction = effectiveImeAction
            ),
            keyboardActions = KeyboardActions(
                onNext = handleNext,
                onDone = handleDone,
                onSearch = handleDone,
                onGo = handleDone,
                onSend = handleDone
            ),
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = colors.fieldContainer,
                unfocusedContainerColor = colors.fieldContainer,
                errorContainerColor = colors.errorContainer.copy(alpha = 0.25f),
                focusedBorderColor = colors.primaryAccent,
                unfocusedBorderColor = colors.inputBorder,
                errorBorderColor = colors.error,
                cursorColor = colors.primaryAccent,
                focusedTextColor = colors.textPrimary,
                unfocusedTextColor = colors.textPrimary,
                focusedPlaceholderColor = colors.textMuted,
                unfocusedPlaceholderColor = colors.textMuted
            ),
            modifier = Modifier
                .fillMaxWidth()
                .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                .onFocusChanged { isFocused = it.isFocused }
                .then(if (testTag.isNotBlank()) Modifier.testTag(testTag) else Modifier)
        )
        if (!errorText.isNullOrBlank()) {
            Text(
                text = errorText,
                style = MaterialTheme.typography.labelMedium,
                color = colors.error,
                modifier = Modifier.padding(top = 4.dp)
            )
        } else if (!helperText.isNullOrBlank()) {
            Text(
                text = helperText,
                style = MaterialTheme.typography.labelSmall,
                color = colors.textMuted,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
    }
}

/**
 * MinSDK 24+ MetricAffectingSpan applying the embedded SaudiRiyalFont Typeface
 * strictly to currency symbol spans in Android Canvas / PDF StaticLayout rendering.
 */
class SaudiRiyalTypefaceSpan(
    private val riyalTypeface: Typeface,
    private val scaleFactor: Float = 1.08f
) : MetricAffectingSpan() {

    override fun updateDrawState(tp: TextPaint) {
        applySpan(tp)
    }

    override fun updateMeasureState(tp: TextPaint) {
        applySpan(tp)
    }

    private fun applySpan(paint: TextPaint) {
        val prevFlags = paint.flags
        paint.typeface = riyalTypeface
        paint.textSize = paint.textSize * scaleFactor
        paint.flags = prevFlags or Paint.SUBPIXEL_TEXT_FLAG
    }
}

object PdfCurrencyHelper {

    fun formatMoneySpannable(
        context: Context,
        amount: Double,
        currencySymbol: String = SaudiRiyalFontSupport.FALLBACK_SYMBOL,
        bold: Boolean = false,
        forceFallback: Boolean = false,
        customGlyphProbe: ((Typeface, String) -> Boolean)? = null
    ): CharSequence {
        val numberStr = Formatters.formatNumber(amount)
        val isRiyal = SaudiRiyalFontSupport.isSaudiRiyalCurrency(currencySymbol)
        val riyalTypeface = if (isRiyal) SaudiRiyalFontSupport.loadTypeface(context, bold = bold) else null
        val glyphSupported = isRiyal &&
            riyalTypeface != null &&
            SaudiRiyalFontSupport.isGlyphSupported(
                context = context,
                forceFallback = forceFallback,
                customGlyphProbe = customGlyphProbe
            )

        if (riyalTypeface == null || !glyphSupported) {
            val safeSymbol = if (isRiyal) {
                SaudiRiyalFontSupport.FALLBACK_SYMBOL
            } else {
                currencySymbol.trim().ifEmpty { SaudiRiyalFontSupport.FALLBACK_SYMBOL }
            }
            return "$numberStr $safeSymbol"
        }

        val builder = SpannableStringBuilder()
        builder.append(numberStr)
        builder.append(' ')
        val start = builder.length
        builder.append(SaudiRiyalFontSupport.SYMBOL_STRING)
        val end = builder.length
        builder.setSpan(
            SaudiRiyalTypefaceSpan(riyalTypeface),
            start,
            end,
            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        )
        return builder
    }

    fun buildCurrencyStaticLayout(
        text: CharSequence,
        paint: TextPaint,
        maxWidth: Float,
        isRtl: Boolean,
        alignment: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL
    ): StaticLayout {
        val safeWidth = maxWidth.toInt().coerceAtLeast(16)
        val safeText = if (text.isEmpty()) " " else text
        return StaticLayout.Builder.obtain(safeText, 0, safeText.length, paint, safeWidth)
            .setAlignment(alignment)
            .setTextDirection(if (isRtl) TextDirectionHeuristics.RTL else TextDirectionHeuristics.LTR)
            .setIncludePad(false)
            .setLineSpacing(2f, 1.05f)
            .build()
    }
}
