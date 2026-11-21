package com.example

import android.app.Application
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.Spanned
import android.text.TextPaint
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.input.ImeAction
import androidx.core.content.res.ResourcesCompat
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppFontOption
import com.example.data.local.ExpenseCategory
import com.example.data.local.ExpenseEntity
import com.example.data.local.ExpenseStatus
import com.example.data.local.NumberFormatOption
import com.example.data.local.PropertyCardColor
import com.example.data.local.PropertyEntity
import com.example.data.local.RentBasis
import com.example.data.local.UnitEntity
import com.example.data.local.UnitStatus
import com.example.forms.AttachmentHelper
import com.example.forms.AttachmentKind
import com.example.forms.DynamicVisibilityRules
import com.example.forms.FieldRule
import com.example.forms.FormAttachment
import com.example.forms.FormDataManager
import com.example.forms.FormDataSnapshot
import com.example.forms.FormEngine
import com.example.forms.FormFieldSchema
import com.example.forms.FormFieldType
import com.example.forms.FormOption
import com.example.forms.FormRenderer
import com.example.forms.FormSchema
import com.example.forms.FormSessionStatus
import com.example.forms.FormType
import com.example.forms.SmartSelectableItem
import com.example.forms.SmartSelectionFieldBinding
import com.example.forms.SmartSelectionHelper
import com.example.forms.ValidationEngine
import com.example.forms.ValidationRule
import com.example.ui.components.CurrencyDisplayHelper
import com.example.ui.components.MoneyFieldComponent
import com.example.ui.components.MoneyText
import com.example.ui.components.PdfCurrencyHelper
import com.example.ui.components.SaudiRiyalTypefaceSpan
import com.example.ui.screens.ExpenseFormSheet
import com.example.ui.screens.PropertyFormSheet
import com.example.ui.theme.CairoFontFamily
import com.example.ui.theme.EmeraldEstateTheme
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SaudiRiyalFontFamily
import com.example.ui.theme.SaudiRiyalFontSupport
import com.example.ui.theme.TajawalFontFamily
import com.example.ui.theme.fontFamilyForOption
import com.example.utils.Formatters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h840dp", shadows = [ShadowTestPdfDocument::class])
class PhaseBFormsEngineAndCurrencyTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var app: Application

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        Formatters.configure("YYYY_MM_DD", NumberFormatOption.LATIN.name, "ar")
        SaudiRiyalFontSupport.clearCacheForTest()
    }

    @Test
    fun `saudi riyal font integrates alongside existing fonts without replacing Cairo or Tajawal and renders U+20C1 or safe fallback`() {
        // 1. Existing font families remain untouched
        assertEquals(CairoFontFamily, fontFamilyForOption(AppFontOption.CAIRO.key))
        assertEquals(TajawalFontFamily, fontFamilyForOption(AppFontOption.TAJAWAL.key))

        // 2. SaudiRiyalFont typefaces load offline and support U+20C1
        val regularTf = SaudiRiyalFontSupport.loadTypeface(app, bold = false)
        val boldTf = SaudiRiyalFontSupport.loadTypeface(app, bold = true)
        assertNotNull(regularTf)
        assertNotNull(boldTf)
        assertTrue(SaudiRiyalFontSupport.verifyBundledCmapSupportsSymbol(app))
        assertTrue(SaudiRiyalFontSupport.isGlyphSupported(app))

        // 3. Fallback activates safely when forced or when glyph probe fails
        assertFalse(SaudiRiyalFontSupport.isGlyphSupported(app, forceFallback = true))
        assertFalse(SaudiRiyalFontSupport.isGlyphSupported(app) { _, _ -> false })

        val sarSpec = CurrencyDisplayHelper.resolveSpec(app, 3500.5, "ر.س")
        assertTrue(sarSpec.usesSaudiRiyalGlyph)
        assertEquals("3,500.5 \u20C1", sarSpec.plainText)
        assertEquals("3,500.5 ريال سعودي", sarSpec.accessibilityLabel)

        val fallbackSpec = CurrencyDisplayHelper.resolveSpec(app, 3500.5, "ر.س", forceFallback = true)
        assertFalse(fallbackSpec.usesSaudiRiyalGlyph)
        assertEquals("3,500.5 ر.س", fallbackSpec.plainText)

        // 4. Non-SAR custom currencies never get overridden with Saudi Riyal glyph
        val usdSpec = CurrencyDisplayHelper.resolveSpec(app, 1200.0, "USD")
        assertFalse(usdSpec.usesSaudiRiyalGlyph)
        assertEquals("1,200 USD", usdSpec.plainText)

        // 5. AnnotatedString applies SaudiRiyalFontFamily ONLY to U+20C1 span, leaving numbers on theme font
        val style = androidx.compose.ui.text.TextStyle(fontFamily = CairoFontFamily)
        val annotated = CurrencyDisplayHelper.buildComposeCurrencyAnnotatedString(sarSpec, style)
        assertEquals("3,500.5 \u20C1", annotated.text)
        assertEquals(1, annotated.spanStyles.size)
        val symbolSpan = annotated.spanStyles.single()
        assertEquals(SaudiRiyalFontFamily, symbolSpan.item.fontFamily)
        assertEquals(annotated.text.length - 1, symbolSpan.start)
        assertEquals(annotated.text.length, symbolSpan.end)

        // 6. Numeric normalization keeps DB numeric values parseable cleanly
        assertEquals("4250.75", CurrencyDisplayHelper.normalizeNumericInput("٤٢٥٠٫٧٥"))
    }

    @Test
    fun `money text and money field component render cleanly across RTL LTR digits and fallback modes`() {
        var enteredAmount by mutableStateOf("1500")
        var fallbackFlag by mutableStateOf(false)

        composeTestRule.setContent {
            EmeraldEstateTheme {
                Column {
                    MoneyText(
                        amount = 12345.5,
                        currencySymbol = "ر.س",
                        forceFallback = fallbackFlag,
                        testTag = "phase_b_money_text"
                    )
                    MoneyFieldComponent(
                        value = enteredAmount,
                        onValueChange = { enteredAmount = it },
                        label = "مبلغ تجريبي",
                        required = true,
                        forceFallback = fallbackFlag,
                        imeAction = ImeAction.Done,
                        testTag = "phase_b_money_field"
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("phase_b_money_text")
            .assertIsDisplayed()
            .assert(hasText("12,345.5 \u20C1"))
            .assert(hasContentDescription("12,345.5 ريال سعودي"))
        composeTestRule.onNodeWithTag("phase_b_money_field_currency_badge", useUnmergedTree = true)
            .assertIsDisplayed()
            .assert(hasText("\u20C1"))

        // Switch to safe fallback "ر.س" cleanly without changing numeric value
        fallbackFlag = true
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("phase_b_money_text")
            .assert(hasText("12,345.5 ر.س"))
        composeTestRule.onNodeWithTag("phase_b_money_field_currency_badge", useUnmergedTree = true)
            .assert(hasText("ر.س"))

        // Typing into MoneyFieldComponent keeps numeric value untouched by currency symbol
        composeTestRule.onNodeWithTag("phase_b_money_field").performClick().performTextClearance()
        composeTestRule.onNodeWithTag("phase_b_money_field").performTextInput("2750.25")
        assertEquals("2750.25", enteredAmount)

        // Eastern Arabic digits + English LTR label checks
        Formatters.configure("YYYY_MM_DD", NumberFormatOption.ARABIC_EASTERN.name, "ar")
        val easternSpec = CurrencyDisplayHelper.resolveSpec(app, 1250.0, "ر.س")
        assertEquals("١٬٢٥٠ \u20C1", easternSpec.plainText)

        Formatters.configure("YYYY_MM_DD", NumberFormatOption.LATIN.name, "en")
        val enSpec = CurrencyDisplayHelper.resolveSpec(app, 1250.0, "SAR")
        assertEquals("1,250 \u20C1", enSpec.plainText)
        assertEquals("1,250 SAR", enSpec.accessibilityLabel)
    }

    @Test
    fun `pdf currency helper spans only symbol in StaticLayout and renders valid PdfDocument`() {
        val cairoTf = ResourcesCompat.getFont(app, R.font.cairo) ?: Typeface.DEFAULT
        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = cairoTf
            textSize = 11f
        }

        val spanned = PdfCurrencyHelper.formatMoneySpannable(
            context = app,
            amount = 9800.0,
            currencySymbol = "ر.س",
            bold = false
        ) as Spanned
        assertEquals("9,800 \u20C1", spanned.toString())
        val spans = spanned.getSpans(0, spanned.length, SaudiRiyalTypefaceSpan::class.java)
        assertEquals(1, spans.size)
        assertEquals(spanned.length - 1, spanned.getSpanStart(spans[0]))
        assertEquals(spanned.length, spanned.getSpanEnd(spans[0]))

        val fallback = PdfCurrencyHelper.formatMoneySpannable(
            context = app,
            amount = 9800.0,
            currencySymbol = "ر.س",
            forceFallback = true
        )
        assertEquals("9,800 ر.س", fallback.toString())

        val doc = PdfDocument()
        val page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, 1).create())
        val layout = PdfCurrencyHelper.buildCurrencyStaticLayout(
            text = spanned,
            paint = textPaint,
            maxWidth = 220f,
            isRtl = true,
            alignment = Layout.Alignment.ALIGN_OPPOSITE
        )
        assertTrue(layout.height > 0)
        layout.draw(page.canvas)
        doc.finishPage(page)
        val out = ByteArrayOutputStream()
        doc.writeTo(out)
        doc.close()
        val bytes = out.toByteArray()
        assertTrue(bytes.toString(Charsets.US_ASCII).startsWith("%PDF-"))
    }

    @Test
    fun `smart forms core engine validates visible fields only tracks dynamic visibility focus links and prevents double submit`() {
        val schema = FormSchema(
            id = "test_core_schema",
            formType = FormType.GENERIC,
            titleAr = "نموذج اختبار",
            titleEn = "Test Form",
            submitLabelAr = "حفظ",
            submitLabelEn = "Save",
            submitTestTag = "test_submit_btn",
            fields = listOf(
                FormFieldSchema(
                    key = "title",
                    type = FormFieldType.TEXT,
                    labelAr = "العنوان",
                    labelEn = "Title",
                    required = true,
                    testTag = "core_title"
                ),
                FormFieldSchema(
                    key = "hasExtra",
                    type = FormFieldType.SWITCH,
                    labelAr = "تفعيل الإضافي",
                    labelEn = "Enable Extra"
                ),
                FormFieldSchema(
                    key = "extraDetail",
                    type = FormFieldType.TEXT,
                    labelAr = "تفصيل مشروط",
                    labelEn = "Conditional Detail",
                    required = true,
                    visibilityRule = FieldRule.IsTrue("hasExtra"),
                    testTag = "core_extra"
                ),
                FormFieldSchema(
                    key = "amount",
                    type = FormFieldType.MONEY,
                    labelAr = "المبلغ",
                    labelEn = "Amount",
                    required = true,
                    validationRules = listOf(ValidationRule.PositiveDouble()),
                    testTag = "core_amount"
                )
            )
        )

        val engine = FormEngine(
            schema = schema,
            initialSnapshot = FormDataManager.createInitialSnapshot(
                "title" to "",
                "hasExtra" to false,
                "extraDetail" to "",
                "amount" to "500"
            )
        )

        // Initially hasExtra=false -> extraDetail hidden; title's next focus MUST jump over extraDetail straight to amount!
        val initialState = engine.state.value
        assertEquals(FormSessionStatus.DRAFT, initialState.status)
        assertFalse(initialState.visibleFields.any { it.key == "extraDetail" })
        assertEquals("amount", initialState.focusLinks["title"]?.nextFocusKey)
        assertEquals(ImeAction.Next, initialState.focusLinks["title"]?.imeAction)
        assertEquals(ImeAction.Done, initialState.focusLinks["amount"]?.imeAction)

        // Invalid because title is blank, NOT because hidden extraDetail is blank
        var submitCount = 0
        val invalidRes = engine.submit { submitCount++ }
        assertFalse(invalidRes.isValid)
        assertEquals("title", invalidRes.firstInvalidKey)
        assertFalse(invalidRes.errorsByKey.containsKey("extraDetail"))
        assertEquals(0, submitCount)

        // Filling title makes form COMPLETED and valid despite empty hidden extraDetail
        engine.updateValue("title", "بند صالح")
        assertTrue(engine.state.value.isDirty)
        assertEquals(FormSessionStatus.COMPLETED, engine.state.value.status)

        // Enabling hasExtra reveals extraDetail and updates focus chain: title -> extraDetail -> amount (Done)
        engine.updateValue("hasExtra", true)
        val afterToggle = engine.state.value
        assertTrue(afterToggle.visibleFields.any { it.key == "extraDetail" })
        assertEquals("extraDetail", afterToggle.focusLinks["title"]?.nextFocusKey)
        assertEquals("amount", afterToggle.focusLinks["extraDetail"]?.nextFocusKey)
        assertEquals(ImeAction.Done, afterToggle.focusLinks["amount"]?.imeAction)

        // Now empty extraDetail blocks submit cleanly
        val missingExtra = engine.submit { submitCount++ }
        assertFalse(missingExtra.isValid)
        assertEquals("extraDetail", missingExtra.firstInvalidKey)
        assertEquals(0, submitCount)

        // Fill extraDetail -> submits once cleanly
        engine.updateValue("extraDetail", "بيانات مضافة")
        val okRes = engine.submit { submitCount++ }
        assertTrue(okRes.isValid)
        assertEquals(1, submitCount)
        assertEquals(FormSessionStatus.APPROVED, engine.state.value.status)
    }

    @Test
    fun `smart selection filters Arabic Latin digits enforces disabled items and retains form state during quick add`() {
        val items = listOf(
            SmartSelectableItem(
                id = "101",
                title = "وحدة 101 - برج السلام",
                subtitle = "الدور الأول • 3,500",
                badge = "شاغرة",
                isSelectable = true
            ),
            SmartSelectableItem(
                id = "102",
                title = "وحدة 102 - برج السلام",
                subtitle = "الدور الثاني",
                badge = "مؤجرة",
                isSelectable = false,
                disabledReason = "مؤجرة حالياً"
            )
        )
        // Searching Eastern Arabic digits finds ASCII "101"
        val found = SmartSelectionHelper.filterItems(items, "١٠١")
        assertEquals(1, found.size)
        assertEquals("101", found.single().id)

        // Attachment classification & size formatting checks
        assertEquals(AttachmentKind.IMAGE, AttachmentHelper.classifyMimeOrName("image/jpeg", "photo.jpg"))
        assertEquals(AttachmentKind.PDF, AttachmentHelper.classifyMimeOrName(null, "contract.PDF"))
        assertEquals("2 KB", AttachmentHelper.formatSize(2048L))

        val schema = FormSchema(
            id = "smart_sel_test",
            formType = FormType.GENERIC,
            titleAr = "اختبار الاختيار الذكي",
            titleEn = "Smart Selection Test",
            submitLabelAr = "حفظ",
            submitLabelEn = "Save",
            submitTestTag = "smart_submit",
            fields = listOf(
                FormFieldSchema(
                    key = "note",
                    type = FormFieldType.TEXT,
                    labelAr = "ملاحظة",
                    labelEn = "Note",
                    testTag = "smart_note_input"
                ),
                FormFieldSchema(
                    key = "unitId",
                    type = FormFieldType.SMART_ENTITY,
                    labelAr = "الوحدة",
                    labelEn = "Unit",
                    allowQuickAdd = true,
                    quickAddLabelAr = "إضافة وحدة سريعة",
                    testTag = "smart_unit_picker"
                )
            )
        )
        val engine = FormEngine(schema, FormDataManager.createInitialSnapshot("note" to "محفوظ", "unitId" to ""))
        var quickAddCount = 0

        composeTestRule.setContent {
            EmeraldEstateTheme {
                val formState by engine.state.collectAsState()
                FormRenderer(
                    engine = engine,
                    smartSelectionBindings = mapOf(
                        "unitId" to SmartSelectionFieldBinding(
                            items = items,
                            selectedId = formState.snapshot.string("unitId"),
                            onSelect = {},
                            onQuickAdd = { quickAddCount++ }
                        )
                    ),
                    onSubmitValid = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        // Open SmartSelection modal
        composeTestRule.onNodeWithTag("smart_unit_picker").performClick()
        composeTestRule.waitForIdle()

        // Locked item 102 cannot overwrite selection
        composeTestRule.onNodeWithTag("smart_unit_picker_item_102").performClick()
        assertEquals("", engine.currentSnapshot.string("unitId"))

        // Quick Add preserves note & invokes callback
        composeTestRule.onNodeWithTag("smart_unit_picker_quick_add").performClick()
        assertEquals(1, quickAddCount)
        assertEquals("محفوظ", engine.currentSnapshot.string("note"))

        // Reopen, search Eastern digits "١٠١", select 101 -> updates engine while retaining note
        composeTestRule.onNodeWithTag("smart_unit_picker").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("smart_unit_picker_search").performTextInput("١٠١")
        composeTestRule.onNodeWithTag("smart_unit_picker_item_101").performClick()
        assertEquals("101", engine.currentSnapshot.string("unitId"))
        assertEquals("محفوظ", engine.currentSnapshot.string("note"))
    }

    @Test
    fun `pilot form 1 ExpenseFormSheet supports validation cascading SmartSelection MoneyField and create edit`() {
        val properties = listOf(
            PropertyEntity(id = 1L, name = "برج النخيل", location = "الرياض"),
            PropertyEntity(id = 2L, name = "مجمع الواحة", location = "جدة")
        )
        val units = listOf(
            UnitEntity(id = 10L, propertyId = 1L, unitNumber = "101", floor = "الأول", status = UnitStatus.VACANT.name, rentAmount = 3000.0)
            // Property 2 intentionally has NO units to test conditional hiding of unit selector!
        )

        var savedExpense: ExpenseEntity? = null
        composeTestRule.setContent {
            EmeraldEstateTheme {
                ExpenseFormSheet(
                    existing = null,
                    preselectedUnitId = 10L,
                    defaultCategory = ExpenseCategory.MAINTENANCE,
                    properties = properties,
                    units = units,
                    onDismiss = {},
                    onSave = { savedExpense = it }
                )
            }
        }
        composeTestRule.waitForIdle()

        // Property 1 selected -> unit selector visible & MoneyField displays Saudi Riyal glyph
        composeTestRule.onNodeWithTag("expense_unit_selector").assertIsDisplayed()
        composeTestRule.onNodeWithTag("expense_amount_input_currency_badge", useUnmergedTree = true).assert(hasText("\u20C1"))

        // Empty submit fails with validation banner
        composeTestRule.onNodeWithTag("save_expense_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("form_validation_banner").assertIsDisplayed()

        // Switching property to Property 2 hides conditional unit selector & clears unitId
        composeTestRule.onNodeWithTag("expense_property_selector").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("expense_property_selector_item_2").performClick()
        composeTestRule.waitForIdle()
        assertFalse(composeTestRule.onAllNodes(hasTestTag("expense_unit_selector")).fetchSemanticsNodes().isNotEmpty())

        // Fill valid title & amount and save
        composeTestRule.onNodeWithTag("expense_title_input").performScrollTo().performClick().performTextInput("إصلاح مضخة")
        composeTestRule.onNodeWithTag("expense_amount_input").performScrollTo().performClick().performTextInput("1250.5")
        composeTestRule.onNodeWithTag("expense_status_chip_pending").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("save_expense_button").performScrollTo().performClick()

        val result = savedExpense
        assertNotNull(result)
        assertEquals("إصلاح مضخة", result?.title)
        assertEquals(2L, result?.propertyId)
        assertEquals(null, result?.unitId)
        assertEquals(1250.5, result?.amount ?: 0.0, 0.001)
        assertEquals(ExpenseStatus.PENDING.name, result?.status)
    }

    @Test
    fun `pilot form 2 PropertyFormSheet validates enforces autoGen visibility MoneyField and preserves edit identity`() {
        val existing = PropertyEntity(
            id = 42L,
            name = "عمارة الملقا",
            location = "الرياض",
            floorsCount = 2,
            expectedUnitsCount = 4,
            cardColorKey = PropertyCardColor.SAGE.name
        )
        var updatedProp: PropertyEntity? = null
        var autoGenOut: Boolean? = null
        var rentOut: Double? = null

        composeTestRule.setContent {
            EmeraldEstateTheme {
                PropertyFormSheet(
                    existing = existing,
                    existingUnitsCount = 4,
                    onDismiss = {},
                    onSaveWithConfig = { entity, autoGen, rent, _ ->
                        updatedProp = entity
                        autoGenOut = autoGen
                        rentOut = rent
                    }
                )
            }
        }
        composeTestRule.waitForIdle()

        // Existing has 4 == existingUnitsCount -> conditional auto-gen section starts HIDDEN
        assertFalse(composeTestRule.onAllNodes(hasTestTag("property_auto_generate_switch")).fetchSemanticsNodes().isNotEmpty())

        // Clearing name triggers validation banner and blocks submit
        composeTestRule.onNodeWithTag("property_name_input").performScrollTo().performClick().performTextClearance()
        composeTestRule.onNodeWithTag("save_property_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("form_validation_banner").assertIsDisplayed()

        // Increase expectedUnitsCount to 6 (> 4) -> conditional auto-gen section & switch appear dynamically!
        composeTestRule.onNodeWithTag("property_name_input").performScrollTo().performClick().performTextInput("عمارة الملقا المطورة")
        composeTestRule.onNodeWithTag("property_units_count_input").performScrollTo().performClick().performTextClearance()
        composeTestRule.onNodeWithTag("property_units_count_input").performTextInput("6")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("property_auto_generate_switch").performScrollTo().assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("property_default_rent_input_currency_badge", useUnmergedTree = true).assert(hasText("\u20C1"))
        composeTestRule.onNodeWithTag("property_default_rent_input").performScrollTo().performClick().performTextInput("4200")
        composeTestRule.onNodeWithTag("save_property_button").performScrollTo().performClick()

        val saved = updatedProp
        assertNotNull(saved)
        assertEquals(42L, saved?.id)
        assertEquals("عمارة الملقا المطورة", saved?.name)
        assertEquals(6, saved?.expectedUnitsCount)
        assertEquals(true, autoGenOut)
        assertEquals(4200.0, rentOut ?: 0.0, 0.01)
    }
}
