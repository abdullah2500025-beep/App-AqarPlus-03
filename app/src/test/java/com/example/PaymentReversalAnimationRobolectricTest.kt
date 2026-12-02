package com.example

import android.app.Application
import android.content.Context
import android.os.Vibrator
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.CompanySettings
import com.example.data.local.PaymentCategory
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentMethod
import com.example.data.local.PaymentStatus
import com.example.data.local.PropertyRepository
import com.example.ui.MainUiState
import com.example.ui.MainViewModel
import com.example.ui.screens.ExpectedCollectionsScreen
import com.example.ui.screens.FinancialsScreen
import com.example.ui.screens.PaymentConfirmationSheet
import com.example.ui.screens.PaymentReversalSheet
import com.example.ui.theme.EmeraldEstateTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowVibrator

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], qualifiers = "w412dp-h840dp")
class PaymentReversalAnimationRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Application
    private lateinit var db: AppDatabase
    private lateinit var viewModel: MainViewModel
    private lateinit var shadowVibrator: ShadowVibrator

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = AppDatabase.getInstance(context)
        runBlocking {
            withContext(Dispatchers.IO) {
                db.clearAllTables()
            }
        }
        viewModel = MainViewModel(context)
        val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        shadowVibrator = Shadows.shadowOf(vibrator)
        shadowVibrator.setHasVibrator(true)
        vibrator.cancel()
    }

    @After
    fun tearDown() {
        if (::viewModel.isInitialized) {
            val repoField = MainViewModel::class.java.getDeclaredField("repository")
            repoField.isAccessible = true
            val repo = repoField.get(viewModel) as PropertyRepository
            repo.midReversalFailureHook = null
        }
        if (::db.isInitialized) {
            runBlocking {
                withContext(Dispatchers.IO) {
                    db.clearAllTables()
                }
            }
        }
    }

    @Test
    fun `payment confirmation sheet shows checkmark success stage without reversal animation`() {
        val pendingPayment = PaymentEntity(
            id = 501L,
            receiptNumber = "RNT-501",
            tenantNameSnapshot = "سالم الحربي",
            propertyNameSnapshot = "برج النخيل",
            unitNumberSnapshot = "105",
            category = PaymentCategory.RENT.name,
            amount = 2200.0,
            dueDateMillis = System.currentTimeMillis(),
            status = PaymentStatus.PENDING.name
        )

        composeTestRule.setContent {
            EmeraldEstateTheme {
                PaymentConfirmationSheet(
                    payments = listOf(pendingPayment),
                    currency = "ر.س",
                    onDismiss = {},
                    onConfirm = { source, _, _, paidAmount, method, _, onIssued ->
                        onIssued(
                            source.first().copy(
                                status = PaymentStatus.PAID.name,
                                amount = paidAmount,
                                paymentMethod = method.name,
                                paidDateMillis = System.currentTimeMillis()
                            )
                        )
                    }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("payment_confirm_submit_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("payment_success_stage").assertIsDisplayed()
        assertEquals(0, composeTestRule.onAllNodes(hasTestTag("payment_reversal_animation_stage")).fetchSemanticsNodes().size)
        assertFalse(shadowVibrator.isVibrating)
    }

    @Test
    fun `financials revert icon opens reversal sheet, enforces reason, and animates circle X with single vibration on DB success`() {
        val seeded = runBlocking {
            withContext(Dispatchers.IO) {
                val paymentId = db.paymentDao().insertPayment(
                    PaymentEntity(
                        receiptNumber = "RNT-700",
                        tenantNameSnapshot = "خالد القحطاني",
                        propertyNameSnapshot = "برج العليا",
                        unitNumberSnapshot = "204",
                        category = PaymentCategory.RENT.name,
                        amount = 3500.0,
                        dueDateMillis = System.currentTimeMillis(),
                        paidDateMillis = System.currentTimeMillis(),
                        status = PaymentStatus.PAID.name,
                        paymentMethod = PaymentMethod.BANK_TRANSFER.name
                    )
                )
                db.paymentDao().getAllPaymentsOnce().first { it.id == paymentId }
            }
        }
        val paymentId = seeded.id
        var vibrationCount = 0
        val state = MainUiState(
            isReady = true,
            isUnlocked = true,
            payments = listOf(seeded),
            settings = CompanySettings(languageCode = "ar", currencySymbol = "ر.س")
        )

        composeTestRule.setContent {
            EmeraldEstateTheme {
                FinancialsScreen(
                    uiState = state,
                    onAddPaymentClick = {},
                    onAddExpenseClick = {},
                    onMarkPaid = {},
                    onDeletePayment = {},
                    onMarkExpensePaid = {},
                    onDeleteExpense = {},
                    onExportSingleReceiptPdf = { _, _ -> },
                    onRevertPayment = { pay, reason, onComplete ->
                        viewModel.revertPayment(pay, reason) {
                            vibrationCount++
                            onComplete()
                        }
                    }
                )
            }
        }
        composeTestRule.waitForIdle()

        // Tap Undo/Revert icon on FinancialsScreen -> must open Reversal Sheet, NOT PaymentConfirmationSheet
        composeTestRule.onAllNodes(hasScrollToIndexAction()).onFirst()
            .performScrollToNode(hasTestTag("payment_revert_button_$paymentId"))
        composeTestRule.onNodeWithTag("payment_revert_button_$paymentId").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("payment_reversal_form_stage").assertIsDisplayed()
        assertEquals(0, composeTestRule.onAllNodes(hasTestTag("payment_confirm_submit_button")).fetchSemanticsNodes().size)

        // Blank reason is blocked cleanly with validation error and NO vibration
        composeTestRule.onNodeWithTag("payment_reversal_confirm_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("payment_reversal_validation_error").assertIsDisplayed()
        assertFalse(shadowVibrator.isVibrating)
        assertEquals(0, vibrationCount)

        // Enter mandatory reason and confirm -> DB transaction succeeds -> Circle-X stage + light vibration once
        composeTestRule.onNodeWithTag("payment_reversal_reason_input").performScrollTo().performTextInput("شيك مرتجع")
        composeTestRule.onNodeWithTag("payment_reversal_confirm_button").performScrollTo().performClick()
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            composeTestRule.onAllNodes(hasTestTag("payment_reversal_animation_stage")).fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("payment_reversal_animation_stage").assertIsDisplayed()
        composeTestRule.onNodeWithTag("payment_reversal_done_button").assertIsDisplayed()
        assertEquals(1, vibrationCount)
        assertTrue("Expected light vibration after reversal success", shadowVibrator.isVibrating)
        assertEquals(listOf(0L, 45L, 45L, 80L), shadowVibrator.pattern.toList())

        // Tapping Done closes sheet cleanly
        composeTestRule.onNodeWithTag("payment_reversal_done_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals(0, composeTestRule.onAllNodes(hasTestTag("payment_reversal_animation_stage")).fetchSemanticsNodes().size)
    }

    @Test
    fun `expected collections revert button opens reversal sheet and triggers circle X with vibration on success`() {
        val now = System.currentTimeMillis()
        val p1 = PaymentEntity(
            id = 810L,
            receiptNumber = "RNT-810",
            tenantNameSnapshot = "ماجد السبيعي",
            category = PaymentCategory.RENT.name,
            amount = 4000.0,
            dueDateMillis = now,
            paidDateMillis = now,
            status = PaymentStatus.PAID.name,
            paymentMethod = PaymentMethod.CASH.name
        )
        val state = MainUiState(
            isReady = true,
            isUnlocked = true,
            payments = listOf(p1),
            settings = CompanySettings(languageCode = "ar", currencySymbol = "ر.س")
        )

        composeTestRule.setContent {
            EmeraldEstateTheme {
                ExpectedCollectionsScreen(
                    uiState = state,
                    onMarkPaid = {},
                    onAddPaymentClick = {},
                    onRevertPayment = { _, _, done -> done() }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("expected_collections_paid_receipts_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onAllNodes(hasScrollToIndexAction()).onFirst()
            .performScrollToNode(hasTestTag("paid_revert_btn_810"))
        composeTestRule.onNodeWithTag("paid_revert_btn_810").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("payment_reversal_reason_input").performScrollTo().performTextInput("تراجع عن إيصال")
        composeTestRule.onNodeWithTag("payment_reversal_confirm_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("payment_reversal_animation_stage").assertIsDisplayed()
        assertTrue(shadowVibrator.isVibrating)
    }

    @Test
    fun `failed reversal keeps sheet open without circle X animation or vibration`() {
        val seeded = runBlocking {
            withContext(Dispatchers.IO) {
                val paymentId = db.paymentDao().insertPayment(
                    PaymentEntity(
                        receiptNumber = "RNT-901",
                        tenantNameSnapshot = "فيصل الشهري",
                        category = PaymentCategory.RENT.name,
                        amount = 2900.0,
                        dueDateMillis = System.currentTimeMillis(),
                        paidDateMillis = System.currentTimeMillis(),
                        status = PaymentStatus.PAID.name,
                        paymentMethod = PaymentMethod.CASH.name
                    )
                )
                db.paymentDao().getAllPaymentsOnce().first { it.id == paymentId }
            }
        }

        val repoField = MainViewModel::class.java.getDeclaredField("repository")
        repoField.isAccessible = true
        val repo = repoField.get(viewModel) as PropertyRepository
        repo.midReversalFailureHook = {
            throw IllegalStateException("Injected reversal failure")
        }

        var dismissed = false
        var completed = false

        composeTestRule.setContent {
            EmeraldEstateTheme {
                PaymentReversalSheet(
                    payment = seeded,
                    currency = "ر.س",
                    onDismiss = { dismissed = true },
                    onConfirmReversal = { pay, reason, onComplete ->
                        viewModel.revertPayment(pay, reason) {
                            completed = true
                            onComplete()
                        }
                    }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("payment_reversal_reason_input").performScrollTo().performTextInput("سبب اختبار الفشل")
        composeTestRule.onNodeWithTag("payment_reversal_confirm_button").performScrollTo().performClick()
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            composeTestRule.onAllNodes(hasTestTag("payment_reversal_validation_error")).fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.waitForIdle()

        assertFalse("Sheet must stay open when reversal fails", dismissed)
        assertFalse("Completion callback must not run on reversal failure", completed)
        composeTestRule.onNodeWithTag("payment_reversal_form_stage").assertIsDisplayed()
        composeTestRule.onNodeWithTag("payment_reversal_validation_error").assertIsDisplayed()
        assertEquals(0, composeTestRule.onAllNodes(hasTestTag("payment_reversal_animation_stage")).fetchSemanticsNodes().size)
        assertFalse("Vibration must NOT run on failed reversal", shadowVibrator.isVibrating)
    }

    @Test
    fun `already processed reversal snapshot fails gracefully without animation or vibration`() {
        val paymentId = runBlocking {
            withContext(Dispatchers.IO) {
                db.paymentDao().insertPayment(
                    PaymentEntity(
                        receiptNumber = "RNT-902",
                        tenantNameSnapshot = "نواف الزهراني",
                        category = PaymentCategory.RENT.name,
                        amount = 1950.0,
                        dueDateMillis = System.currentTimeMillis(),
                        paidDateMillis = null,
                        status = PaymentStatus.PENDING.name
                    )
                )
            }
        }
        // Pass a stale PAID snapshot representing a duplicate/stale tap after receipt was already reverted
        val stalePaidSnapshot = PaymentEntity(
            id = paymentId,
            receiptNumber = "RNT-902",
            tenantNameSnapshot = "نواف الزهراني",
            category = PaymentCategory.RENT.name,
            amount = 1950.0,
            dueDateMillis = System.currentTimeMillis(),
            paidDateMillis = System.currentTimeMillis(),
            status = PaymentStatus.PAID.name
        )

        var dismissed = false
        composeTestRule.setContent {
            EmeraldEstateTheme {
                PaymentReversalSheet(
                    payment = stalePaidSnapshot,
                    currency = "ر.س",
                    onDismiss = { dismissed = true },
                    onConfirmReversal = { pay, reason, onComplete ->
                        viewModel.revertPayment(pay, reason, onComplete)
                    }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("payment_reversal_reason_input").performScrollTo().performTextInput("محاولة مكررة")
        composeTestRule.onNodeWithTag("payment_reversal_confirm_button").performScrollTo().performClick()
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            composeTestRule.onAllNodes(hasTestTag("payment_reversal_validation_error")).fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.waitForIdle()

        assertFalse(dismissed)
        assertEquals(0, composeTestRule.onAllNodes(hasTestTag("payment_reversal_animation_stage")).fetchSemanticsNodes().size)
        assertFalse(shadowVibrator.isVibrating)
    }

    @Test
    fun `rapid repeated taps do not execute reversal twice`() {
        val p1 = PaymentEntity(
            id = 903L,
            receiptNumber = "RNT-903",
            tenantNameSnapshot = "طارق الدوسري",
            category = PaymentCategory.RENT.name,
            amount = 3100.0,
            dueDateMillis = System.currentTimeMillis(),
            paidDateMillis = System.currentTimeMillis(),
            status = PaymentStatus.PAID.name
        )
        var invocationCount = 0
        var pendingCallback: (() -> Unit)? = null

        composeTestRule.setContent {
            EmeraldEstateTheme {
                PaymentReversalSheet(
                    payment = p1,
                    currency = "ر.س",
                    onDismiss = {},
                    onConfirmReversal = { _, _, onComplete ->
                        invocationCount++
                        pendingCallback = onComplete
                    }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("payment_reversal_reason_input").performScrollTo().performTextInput("تأكيد وحيد")
        composeTestRule.onNodeWithTag("payment_reversal_confirm_button").performScrollTo().performClick()
        // Rapid second tap while in-flight
        composeTestRule.onNodeWithTag("payment_reversal_confirm_button").performClick()
        composeTestRule.waitForIdle()

        assertEquals(1, invocationCount)
        assertEquals(0, composeTestRule.onAllNodes(hasTestTag("payment_reversal_animation_stage")).fetchSemanticsNodes().size)
        assertFalse(shadowVibrator.isVibrating)

        // Now complete once
        composeTestRule.runOnUiThread {
            pendingCallback?.invoke()
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("payment_reversal_animation_stage").assertIsDisplayed()
        assertTrue(shadowVibrator.isVibrating)
    }
}
