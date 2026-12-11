package com.example

import android.app.Application
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.ContractScheduleAuditLogEntity
import com.example.data.local.LegalActionEntity
import com.example.data.local.PaymentCategory
import com.example.data.local.PaymentCollectionTransactionEntity
import com.example.data.local.PaymentCycle
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentMethod
import com.example.data.local.PaymentStatus
import com.example.data.local.PropertyEntity
import com.example.data.local.PropertyRepository
import com.example.data.local.SettingsDataStore
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.data.local.UnitStatus
import com.example.domain.payments.CollectionAllocationStatus
import com.example.domain.payments.InstallmentStatus
import com.example.domain.payments.MoneyHalala
import com.example.domain.payments.RiyadhDate
import com.example.ui.MainViewModel
import com.example.ui.screens.FinancialsScreen
import com.example.ui.theme.EmeraldEstateTheme
import com.example.utils.Formatters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], qualifiers = "w412dp-h840dp")
class PostAuditP0FixesVerificationTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Application
    private lateinit var db: AppDatabase
    private lateinit var settingsStore: SettingsDataStore
    private lateinit var repo: PropertyRepository
    private lateinit var workDir: File
    private lateinit var originalTimeZone: TimeZone
    private val dataStoreScopes = mutableListOf<CoroutineScope>()
    private val activeViewModels = mutableListOf<MainViewModel>()

    @Before
    fun setUp() {
        originalTimeZone = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Riyadh"))
        Formatters.configure(dateFormatKey = "DD_MM_YYYY", numberFormatKey = "LATIN", languageCode = "ar")

        context = ApplicationProvider.getApplicationContext()
        workDir = Files.createTempDirectory("post_audit_p0_test").toFile()
        val dsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        dataStoreScopes += dsScope
        val ds = PreferenceDataStoreFactory.create(scope = dsScope) {
            File(workDir, "prefs_${UUID.randomUUID()}.preferences_pb")
        }
        settingsStore = SettingsDataStore(context, ds)
        runBlocking(Dispatchers.IO) {
            settingsStore.completeOnboarding(
                ownerName = "فيصل",
                officeName = "مكتب النخبة",
                pinEnabled = false,
                pinCode = ""
            )
        }
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = PropertyRepository(context, db, settingsStore)
    }

    @After
    fun tearDown() {
        activeViewModels.forEach { vm ->
            runCatching {
                val m = vm.javaClass.getDeclaredMethod("onCleared")
                m.isAccessible = true
                m.invoke(vm)
            }
        }
        activeViewModels.clear()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        dataStoreScopes.forEach { it.cancel() }
        dataStoreScopes.clear()
        runCatching { db.close() }
        workDir.deleteRecursively()
        TimeZone.setDefault(originalTimeZone)
    }

    private fun createIsolatedViewModel(): MainViewModel =
        MainViewModel.createForTest(context, settingsStore, db).also { activeViewModels += it }

    private fun awaitIdleAndCondition(timeoutMs: Long = 10_000L, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            composeTestRule.waitForIdle()
            if (condition()) return
            Thread.sleep(25L)
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        composeTestRule.waitForIdle()
        assertTrue("Condition timed out after ${timeoutMs}ms", condition())
    }

    private fun openCancelDialogAndSubmit(claimId: Long, reason: String) {
        composeTestRule.waitForIdle()
        composeTestRule.onAllNodes(hasScrollToIndexAction()).onFirst()
            .performScrollToNode(hasTestTag("payment_cancel_claim_button_$claimId"))
        composeTestRule.waitUntil(timeoutMillis = 8_000L) {
            composeTestRule.onAllNodesWithTag("payment_cancel_claim_button_$claimId", useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("payment_cancel_claim_button_$claimId").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("cancel_unpaid_claim_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("cancel_unpaid_claim_reason_input")
            .performScrollTo()
            .performTextInput(reason)
        composeTestRule.onNodeWithTag("cancel_unpaid_claim_confirm_button").performClick()
        composeTestRule.waitForIdle()
    }

    private fun assertDialogRecoveredAndDismissable(expectedErrorSnippet: String) {
        composeTestRule.waitUntil(timeoutMillis = 8_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            composeTestRule.onAllNodesWithTag("cancel_unpaid_claim_error", useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty() &&
                composeTestRule.onAllNodesWithTag("cancel_unpaid_claim_loading", useUnmergedTree = true)
                    .fetchSemanticsNodes().isEmpty()
        }
        composeTestRule.onNodeWithTag("cancel_unpaid_claim_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("cancel_unpaid_claim_error").assertIsDisplayed()
        composeTestRule.onNodeWithTag("cancel_unpaid_claim_confirm_button").assertIsEnabled()
        composeTestRule.onNodeWithTag("cancel_unpaid_claim_dismiss_button").assertIsEnabled()

        val errorNodes = composeTestRule.onAllNodesWithTag("cancel_unpaid_claim_error", useUnmergedTree = true)
            .fetchSemanticsNodes()
        val combinedText = errorNodes.flatMap {
            it.config.getOrElse(androidx.compose.ui.semantics.SemanticsProperties.Text) { emptyList() }
        }.joinToString(" ") { it.text }
        assertTrue(
            "Expected error containing '$expectedErrorSnippet', got '$combinedText'",
            combinedText.contains(expectedErrorSnippet)
        )

        // User must be able to dismiss dialog cleanly after rejection/failure
        composeTestRule.onNodeWithTag("cancel_unpaid_claim_dismiss_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals(
            0,
            composeTestRule.onAllNodesWithTag("cancel_unpaid_claim_dialog", useUnmergedTree = true)
                .fetchSemanticsNodes().size
        )
    }

    @Test
    fun `cancelUnpaidClaim dialog recovers cleanly on legal rejection, partial and allocated collection rejection, exception, and succeeds on valid claim`() {
        val claimIds = runBlocking {
            val propId = db.propertyDao().insertProperty(PropertyEntity(name = "برج الأمان", location = "الرياض"))
            val unitId = db.unitDao().insertUnit(
                UnitEntity(propertyId = propId, unitNumber = "A-101", status = UnitStatus.VACANT.name, rentAmount = 3000.0)
            )
            val tenantId = repo.saveTenantWithSchedule(
                tenant = TenantEntity(
                    propertyId = propId,
                    unitId = unitId,
                    fullName = "عبدالعزيز الشمري",
                    primaryPhone = "0554443322",
                    leaseStartMillis = RiyadhDate(2026, 1, 1).toStartOfDayMillis(),
                    leaseEndMillis = RiyadhDate(2026, 12, 31).toEndOfDayMillis(),
                    rentAmount = 3000.0,
                    paymentCycle = PaymentCycle.QUARTERLY.name
                ),
                customItems = emptyList(),
                generateInitialSchedulePayments = true,
                languageCode = "ar"
            )
            val claims = db.paymentDao().getPaymentsForTenantOnce(tenantId)
                .filter { it.categoryEnum == PaymentCategory.RENT }
                .sortedBy { it.dueDateMillis }
            assertEquals(4, claims.size)

            // Claim 0: Legal action attached
            val legalClaim = claims[0]
            db.legalActionDao().insertLegalAction(
                LegalActionEntity(
                    tenantId = tenantId,
                    propertyId = propId,
                    unitId = unitId,
                    title = "مطالبة قضائية",
                    claimedAmount = legalClaim.amount,
                    linkedPaymentIdsJoined = legalClaim.id.toString()
                )
            )

            // Claim 1: Partial collection attached
            val partialClaim = claims[1]
            repo.confirmPaymentsUnified(
                sourcePayments = listOf(partialClaim),
                extraItems = emptyList(),
                isPartial = true,
                paidAmount = 750.0,
                paymentMethod = PaymentMethod.CASH,
                userNotes = "",
                languageCode = "ar"
            )

            // Claim 2: Allocated collection attached directly without marking PAID
            val allocatedClaim = claims[2]
            db.paymentCollectionDao().insertCollection(
                PaymentCollectionTransactionEntity(
                    transactionKey = "ALLOC-TX-${UUID.randomUUID()}",
                    tenantId = tenantId,
                    propertyId = propId,
                    unitId = unitId,
                    installmentId = allocatedClaim.installmentId,
                    legacyPaymentId = allocatedClaim.id,
                    receiptNumber = "COL-ALLOC-1",
                    amountHalalas = 50_000L,
                    paymentMethod = PaymentMethod.BANK_TRANSFER.name,
                    collectedAtMillis = RiyadhDate(2026, 7, 2).toAtHourMillis(10, 0),
                    allocationStatus = CollectionAllocationStatus.ALLOCATED.name,
                    recordedAtMillis = System.currentTimeMillis()
                )
            )

            // Claim 3: Valid uncollected standalone claim
            listOf(legalClaim.id, partialClaim.id, allocatedClaim.id, claims[3].id)
        }

        val vm = createIsolatedViewModel()
        awaitIdleAndCondition {
            val s = vm.uiState.value
            s.isReady && s.payments.any { it.id == claimIds[3] }
        }

        composeTestRule.setContent {
            val state = vm.uiState.collectAsStateWithLifecycle().value
            EmeraldEstateTheme {
                FinancialsScreen(
                    uiState = state,
                    onAddPaymentClick = {},
                    onAddExpenseClick = {},
                    onMarkPaid = {},
                    onMarkExpensePaid = {},
                    onDeleteExpense = {},
                    onExportSingleReceiptPdf = { _, _ -> },
                    onCancelUnpaidClaim = { payment, reason, onComplete ->
                        vm.cancelUnpaidClaim(payment, reason, onComplete)
                    }
                )
            }
        }
        composeTestRule.waitForIdle()

        // 1) Legal action rejection: isSubmittingCancel resets, dialog stays open with error & dismisses cleanly
        openCancelDialogAndSubmit(claimIds[0], "سبب إلغاء مع إجراء قانوني")
        assertDialogRecoveredAndDismissable("قانوني")
        runBlocking {
            assertNotNull(db.paymentDao().getAllPaymentsOnce().find { it.id == claimIds[0] })
        }

        // 2a) Partial collection rejection: isSubmittingCancel resets, dialog stays open with error & dismisses cleanly
        openCancelDialogAndSubmit(claimIds[1], "سبب إلغاء مع تحصيل جزئي")
        assertDialogRecoveredAndDismissable("تحصيل جزئي")
        runBlocking {
            assertNotNull(db.paymentDao().getAllPaymentsOnce().find { it.id == claimIds[1] })
        }

        // 2b) Allocated collection rejection: isSubmittingCancel resets, dialog stays open with error & dismisses cleanly
        openCancelDialogAndSubmit(claimIds[2], "سبب إلغاء مع تحصيل مخصص")
        assertDialogRecoveredAndDismissable("تحصيل")
        runBlocking {
            assertNotNull(db.paymentDao().getAllPaymentsOnce().find { it.id == claimIds[2] })
        }

        // 3) Valid unpaid claim succeeds: dialog closes automatically and claim is cancelled cleanly
        val validClaimId = claimIds[3]
        val validInstId = runBlocking { db.paymentDao().getAllPaymentsOnce().first { it.id == validClaimId }.installmentId!! }
        openCancelDialogAndSubmit(validClaimId, "إلغاء مطالبة صالحة")
        awaitIdleAndCondition {
            composeTestRule.onAllNodesWithTag("cancel_unpaid_claim_dialog", useUnmergedTree = true)
                .fetchSemanticsNodes().isEmpty() &&
                runBlocking { db.paymentDao().getAllPaymentsOnce().none { it.id == validClaimId } }
        }
        runBlocking {
            val inst = db.scheduledInstallmentDao().getByIdOnce(validInstId)!!
            assertEquals(InstallmentStatus.CANCELLED.name, inst.status)
            assertNull(inst.legacyPaymentId)
        }
    }

    @Test
    fun `cancelUnpaidClaim handles invalid claim and thrown repository exception without leaving dialog stuck`() {
        val openClaim = runBlocking {
            val propId = db.propertyDao().insertProperty(PropertyEntity(name = "برج الاستثناء", location = "جدة"))
            val unitId = db.unitDao().insertUnit(
                UnitEntity(propertyId = propId, unitNumber = "B-202", status = UnitStatus.VACANT.name, rentAmount = 2200.0)
            )
            val tenantId = repo.saveTenantWithSchedule(
                tenant = TenantEntity(
                    propertyId = propId,
                    unitId = unitId,
                    fullName = "خالد الدوسري",
                    primaryPhone = "0556667788",
                    leaseStartMillis = RiyadhDate(2026, 2, 1).toStartOfDayMillis(),
                    leaseEndMillis = RiyadhDate(2026, 5, 31).toEndOfDayMillis(),
                    rentAmount = 2200.0,
                    paymentCycle = PaymentCycle.QUARTERLY.name
                ),
                customItems = emptyList(),
                generateInitialSchedulePayments = true,
                languageCode = "ar"
            )
            val claim = db.paymentDao().getPaymentsForTenantOnce(tenantId).first { it.categoryEnum == PaymentCategory.RENT }
            // Also test invalid claim cases directly via MainViewModel onResult: PAID and non-existent ID
            claim
        }

        val vm = createIsolatedViewModel()
        awaitIdleAndCondition {
            val s = vm.uiState.value
            s.isReady && s.payments.any { it.id == openClaim.id }
        }

        // Invalid / ineligible claim checks via ViewModel directly
        val completedInvalid = AtomicBoolean(false)
        var missingClaimResult: PropertyRepository.UnpaidClaimCancellationResult? = null
        vm.cancelUnpaidClaim(
            payment = openClaim.copy(id = 0L),
            reason = "اختبار غير موجود",
            onCompleted = { completedInvalid.set(true) },
            onResult = { missingClaimResult = it }
        )
        awaitIdleAndCondition { missingClaimResult != null }
        assertFalse(completedInvalid.get())
        val resolvedMissing = requireNotNull(missingClaimResult)
        assertTrue(resolvedMissing.rejected)
        assertFalse(resolvedMissing.cancelled)

        var paidClaimResult: PropertyRepository.UnpaidClaimCancellationResult? = null
        val paidCompleted = AtomicBoolean(false)
        val paidClaimInserted = runBlocking {
            val id = db.paymentDao().insertPayment(
                openClaim.copy(
                    id = 0L,
                    receiptNumber = "PAID-INVALID-1",
                    status = PaymentStatus.PAID.name,
                    paidDateMillis = RiyadhDate(2026, 2, 5).toAtHourMillis(12, 0),
                    installmentId = null,
                    scheduleId = null
                )
            )
            db.paymentDao().getAllPaymentsOnce().first { it.id == id }
        }
        vm.cancelUnpaidClaim(
            payment = paidClaimInserted,
            reason = "محاولة إلغاء مدفوع",
            onCompleted = { paidCompleted.set(true) },
            onResult = { paidClaimResult = it }
        )
        awaitIdleAndCondition { paidClaimResult != null }
        assertFalse(paidCompleted.get())
        val resolvedPaid = requireNotNull(paidClaimResult)
        assertTrue(resolvedPaid.rejected)
        assertFalse(resolvedPaid.cancelled)

        // Now render FinancialsScreen wired to MainViewModel and close DB before submit to force a real exception!
        composeTestRule.setContent {
            val state = vm.uiState.collectAsStateWithLifecycle().value
            EmeraldEstateTheme {
                FinancialsScreen(
                    uiState = state,
                    onAddPaymentClick = {},
                    onAddExpenseClick = {},
                    onMarkPaid = {},
                    onMarkExpensePaid = {},
                    onDeleteExpense = {},
                    onExportSingleReceiptPdf = { _, _ -> },
                    onCancelUnpaidClaim = { payment, reason, onComplete ->
                        vm.cancelUnpaidClaim(payment, reason, onComplete)
                    }
                )
            }
        }
        composeTestRule.waitForIdle()

        // Force real repository exception by dropping payments table prior to confirm
        composeTestRule.onAllNodes(hasScrollToIndexAction()).onFirst()
            .performScrollToNode(hasTestTag("payment_cancel_claim_button_${openClaim.id}"))
        composeTestRule.onNodeWithTag("payment_cancel_claim_button_${openClaim.id}").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("cancel_unpaid_claim_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("cancel_unpaid_claim_reason_input")
            .performScrollTo()
            .performTextInput("سبب مع خطأ قاعدة البيانات")
        db.openHelper.writableDatabase.execSQL("DROP TABLE IF EXISTS payments")
        composeTestRule.onNodeWithTag("cancel_unpaid_claim_confirm_button").performClick()
        composeTestRule.waitForIdle()

        assertDialogRecoveredAndDismissable("تعذر إلغاء المطالبة")
    }

    @Test
    fun `renewTenantContract without prior PaymentSchedule excludes REVERSED receipts preserves audit and creates correct new installments`() = runBlocking {
        val propId = db.propertyDao().insertProperty(PropertyEntity(name = "عمارة التراث", location = "الرياض"))
        val unitId = db.unitDao().insertUnit(
            UnitEntity(propertyId = propId, unitNumber = "L-10", status = UnitStatus.OCCUPIED.name, rentAmount = 2500.0)
        )
        val leaseStart = RiyadhDate(2026, 1, 1).toStartOfDayMillis()
        val oldLeaseEnd = RiyadhDate(2026, 6, 30).toEndOfDayMillis()
        val tenantId = db.tenantDao().insertTenant(
            TenantEntity(
                propertyId = propId,
                unitId = unitId,
                fullName = "فهد السبيعي",
                primaryPhone = "0558889900",
                leaseStartMillis = leaseStart,
                leaseEndMillis = oldLeaseEnd,
                rentAmount = 2500.0,
                paymentCycle = PaymentCycle.QUARTERLY.name
            )
        )
        val legacyTenant = db.tenantDao().getTenantById(tenantId)!!

        // Verify no PaymentScheduleEntity exists before renewal
        assertTrue(db.paymentScheduleDao().getSchedulesForTenantOnce(tenantId).isEmpty())

        // Insert:
        // 1) A genuine PAID historical RENT payment
        val paidHistId = db.paymentDao().insertPayment(
            PaymentEntity(
                receiptNumber = "LEG-PAID-1",
                tenantId = tenantId,
                tenantNameSnapshot = legacyTenant.fullName,
                propertyId = propId,
                propertyNameSnapshot = "عمارة التراث",
                unitId = unitId,
                unitNumberSnapshot = "L-10",
                category = PaymentCategory.RENT.name,
                amount = 2500.0,
                dueDateMillis = RiyadhDate(2026, 1, 1).toAtHourMillis(12, 0),
                paidDateMillis = RiyadhDate(2026, 1, 2).toAtHourMillis(12, 0),
                status = PaymentStatus.PAID.name,
                notes = "دفعة إيجار أولى مسددة"
            )
        )

        // 2) Two REVERSED RENT receipts: one on old period, and one whose dueDate collides with renewalStartDate (2026-07-01)!
        val reversedOldId = db.paymentDao().insertPayment(
            PaymentEntity(
                receiptNumber = "LEG-REV-OLD",
                tenantId = tenantId,
                tenantNameSnapshot = legacyTenant.fullName,
                propertyId = propId,
                propertyNameSnapshot = "عمارة التراث",
                unitId = unitId,
                unitNumberSnapshot = "L-10",
                category = PaymentCategory.RENT.name,
                amount = 2500.0,
                dueDateMillis = RiyadhDate(2026, 4, 1).toAtHourMillis(12, 0),
                paidDateMillis = null,
                status = PaymentStatus.REVERSED.name,
                notes = "سند معكوس قديم [مُتراجع عنه]"
            )
        )
        val reversedRenewalSlotId = db.paymentDao().insertPayment(
            PaymentEntity(
                receiptNumber = "LEG-REV-RENEW",
                tenantId = tenantId,
                tenantNameSnapshot = legacyTenant.fullName,
                propertyId = propId,
                propertyNameSnapshot = "عمارة التراث",
                unitId = unitId,
                unitNumberSnapshot = "L-10",
                category = PaymentCategory.RENT.name,
                amount = 2500.0,
                dueDateMillis = RiyadhDate(2026, 7, 1).toAtHourMillis(12, 0),
                paidDateMillis = null,
                status = PaymentStatus.REVERSED.name,
                notes = "سند معكوس بتاريخ بداية التجديد"
            )
        )

        // Prior audit log before renewal
        val priorAuditKey = "AUDIT:LEGACY_REVERSAL:$reversedRenewalSlotId"
        db.contractScheduleAuditDao().insertAuditLog(
            ContractScheduleAuditLogEntity(
                auditKey = priorAuditKey,
                tenantId = tenantId,
                scheduleId = null,
                scheduleKey = "PAY_$reversedRenewalSlotId",
                actionType = "REVERSE_PAYMENT",
                reason = "تراجع سابق عن السند",
                previousValuesSummary = "status=PAID",
                newValuesSummary = "status=REVERSED",
                createdAtMillis = RiyadhDate(2026, 6, 15).toAtHourMillis(9, 0)
            )
        )

        // Renew contract for 6 months (2026-07-01 .. 2026-12-31) with QUARTERLY cycle & newRentAmount = 3200.0
        val newLeaseEnd = RiyadhDate(2026, 12, 31).toEndOfDayMillis()
        repo.renewTenantContract(
            tenant = legacyTenant,
            newEndMillis = newLeaseEnd,
            newRentAmount = 3200.0,
            languageCode = "ar"
        )

        val schedules = db.paymentScheduleDao().getSchedulesForTenantOnce(tenantId)
        assertEquals(1, schedules.size)
        val newSchedule = schedules.single()

        val allInstallments = db.scheduledInstallmentDao().getInstallmentsForScheduleOnce(newSchedule.id)
            .sortedBy { it.dueDateIso }
        val allPayments = db.paymentDao().getPaymentsForTenantOnce(tenantId)

        // Both REVERSED receipts must stay untouched as REVERSED and NEVER be linked to any schedule or installment
        for (revId in listOf(reversedOldId, reversedRenewalSlotId)) {
            val revPay = allPayments.first { it.id == revId }
            assertEquals(PaymentStatus.REVERSED, revPay.statusEnum)
            assertNull("REVERSED receipt must never attach scheduleId", revPay.scheduleId)
            assertNull("REVERSED receipt must never attach installmentId", revPay.installmentId)
            assertEquals("", revPay.installmentCode)
            assertTrue(
                "No installment may reference REVERSED receipt $revId via legacyPaymentId",
                allInstallments.none { it.legacyPaymentId == revId }
            )
        }

        // Prior reversal audit log MUST remain intact alongside new renewal audit log
        val auditLogs = db.contractScheduleAuditDao().getAllAuditLogsOnce()
        assertTrue(auditLogs.any { it.auditKey == priorAuditKey && it.actionType == "REVERSE_PAYMENT" })
        assertTrue(auditLogs.any { it.scheduleId == newSchedule.id && it.actionType == "MODIFY_OR_RENEW" })

        // Installments must contain: 1 historical PAID (2026-01-01, 2500.0) + 2 renewal installments (2026-07-01 & 2026-10-01, 3200.0 each)
        assertEquals(3, allInstallments.size)
        assertEquals(listOf("2026-01-01", "2026-07-01", "2026-10-01"), allInstallments.map { it.dueDateIso })

        val janInst = allInstallments[0]
        assertEquals(InstallmentStatus.PAID.name, janInst.status)
        assertEquals(paidHistId, janInst.legacyPaymentId)
        assertEquals(MoneyHalala.toHalalas(2500.0), janInst.expectedHalalas)

        // Renewal slot 2026-07-01 MUST have been created despite reversedRenewalSlotId having 2026-07-01 dueDate!
        val julInst = allInstallments[1]
        val octInst = allInstallments[2]
        assertEquals(MoneyHalala.toHalalas(3200.0), julInst.expectedHalalas)
        assertEquals(MoneyHalala.toHalalas(3200.0), octInst.expectedHalalas)
        assertNotEquals(InstallmentStatus.PAID.name, julInst.status)
        assertNotEquals(InstallmentStatus.PAID.name, octInst.status)

        val julOpenClaim = allPayments.filter { it.installmentId == julInst.id && it.isUnpaidOpen }
        val octOpenClaim = allPayments.filter { it.installmentId == octInst.id && it.isUnpaidOpen }
        assertEquals(1, julOpenClaim.size)
        assertEquals(1, octOpenClaim.size)
        assertEquals(3200.0, julOpenClaim.single().amount, 0.001)
        assertEquals(3200.0, octOpenClaim.single().amount, 0.001)
        assertEquals(julOpenClaim.single().id, julInst.legacyPaymentId)
        assertEquals(octOpenClaim.single().id, octInst.legacyPaymentId)
    }

    @Test
    fun `renewTenantContract CUSTOM without prior schedule excludes REVERSED on renewalStartDate and avoids duplication`() = runBlocking {
        val propId = db.propertyDao().insertProperty(PropertyEntity(name = "برج مخصص", location = "الدمام"))
        val unitId = db.unitDao().insertUnit(
            UnitEntity(propertyId = propId, unitNumber = "C-5", status = UnitStatus.OCCUPIED.name, rentAmount = 4000.0)
        )
        val tenantId = db.tenantDao().insertTenant(
            TenantEntity(
                propertyId = propId,
                unitId = unitId,
                fullName = "سعود الحربي",
                primaryPhone = "0551122334",
                leaseStartMillis = RiyadhDate(2026, 1, 1).toStartOfDayMillis(),
                leaseEndMillis = RiyadhDate(2026, 6, 30).toEndOfDayMillis(),
                rentAmount = 4000.0,
                paymentCycle = PaymentCycle.CUSTOM.name
            )
        )
        val tenant = db.tenantDao().getTenantById(tenantId)!!
        assertTrue(db.paymentScheduleDao().getSchedulesForTenantOnce(tenantId).isEmpty())

        // Insert a REVERSED receipt on 2026-07-01 (renewalStartDate!)
        val revId = db.paymentDao().insertPayment(
            PaymentEntity(
                receiptNumber = "CUST-REV-1",
                tenantId = tenantId,
                tenantNameSnapshot = tenant.fullName,
                propertyId = propId,
                propertyNameSnapshot = "برج مخصص",
                unitId = unitId,
                unitNumberSnapshot = "C-5",
                category = PaymentCategory.RENT.name,
                amount = 4000.0,
                dueDateMillis = RiyadhDate(2026, 7, 1).toAtHourMillis(12, 0),
                status = PaymentStatus.REVERSED.name,
                notes = "دفعة معكوسة"
            )
        )

        repo.renewTenantContract(
            tenant = tenant,
            newEndMillis = RiyadhDate(2026, 12, 31).toEndOfDayMillis(),
            newRentAmount = 4500.0,
            languageCode = "ar"
        )

        val schedule = db.paymentScheduleDao().getSchedulesForTenantOnce(tenantId).single()
        val installments = db.scheduledInstallmentDao().getInstallmentsForScheduleOnce(schedule.id)
        val payments = db.paymentDao().getPaymentsForTenantOnce(tenantId)

        assertEquals(1, installments.size)
        val renewalInst = installments.single()
        assertEquals("2026-07-01", renewalInst.dueDateIso)
        assertEquals(MoneyHalala.toHalalas(4500.0), renewalInst.expectedHalalas)
        assertNotEquals(revId, renewalInst.legacyPaymentId)

        val revPay = payments.first { it.id == revId }
        assertEquals(PaymentStatus.REVERSED, revPay.statusEnum)
        assertNull(revPay.scheduleId)
        assertNull(revPay.installmentId)

        val newOpenClaims = payments.filter { it.isUnpaidOpen && it.installmentId == renewalInst.id }
        assertEquals(1, newOpenClaims.size)
        assertEquals(4500.0, newOpenClaims.single().amount, 0.001)
    }

    @Test
    fun `cancelUnpaidClaim rejects installment-only legal link preserving claim installment and showing UI rejection message`() {
        val (claim, instBefore, actionId) = runBlocking {
            val propId = db.propertyDao().insertProperty(PropertyEntity(name = "برج التقاضي", location = "الرياض"))
            val unitId = db.unitDao().insertUnit(
                UnitEntity(propertyId = propId, unitNumber = "L-301", status = UnitStatus.VACANT.name, rentAmount = 2800.0)
            )
            val tenantId = repo.saveTenantWithSchedule(
                tenant = TenantEntity(
                    propertyId = propId,
                    unitId = unitId,
                    fullName = "ماجد العتيبي",
                    primaryPhone = "0557778899",
                    leaseStartMillis = RiyadhDate(2026, 3, 1).toStartOfDayMillis(),
                    leaseEndMillis = RiyadhDate(2026, 8, 31).toEndOfDayMillis(),
                    rentAmount = 2800.0,
                    paymentCycle = PaymentCycle.QUARTERLY.name
                ),
                customItems = emptyList(),
                generateInitialSchedulePayments = true,
                languageCode = "ar"
            )
            val targetClaim = db.paymentDao().getPaymentsForTenantOnce(tenantId)
                .filter { it.categoryEnum == PaymentCategory.RENT }
                .minBy { it.dueDateMillis }
            val targetInstId = requireNotNull(targetClaim.installmentId)
            val targetInst = requireNotNull(db.scheduledInstallmentDao().getByIdOnce(targetInstId))

            // Isolated installment-only link: linkedInstallmentIds contains targetInstallmentId, linkedPaymentIds is empty!
            val legalId = db.legalActionDao().insertLegalAction(
                LegalActionEntity(
                    tenantId = tenantId,
                    propertyId = propId,
                    unitId = unitId,
                    title = "إجراء مرتبط بالقسط فقط",
                    claimedAmount = targetClaim.amount,
                    linkedInstallmentIdsJoined = " , $targetInstId , ",
                    linkedPaymentIdsJoined = ""
                )
            )
            val insertedAction = requireNotNull(db.legalActionDao().getByIdOnce(legalId))
            assertTrue(targetInstId in insertedAction.linkedInstallmentIds)
            assertFalse(targetClaim.id in insertedAction.linkedPaymentIds)
            Triple(targetClaim, targetInst, legalId)
        }

        val vm = createIsolatedViewModel()
        awaitIdleAndCondition {
            val s = vm.uiState.value
            s.isReady && s.payments.any { it.id == claim.id }
        }

        composeTestRule.setContent {
            val state = vm.uiState.collectAsStateWithLifecycle().value
            EmeraldEstateTheme {
                FinancialsScreen(
                    uiState = state,
                    onAddPaymentClick = {},
                    onAddExpenseClick = {},
                    onMarkPaid = {},
                    onMarkExpensePaid = {},
                    onDeleteExpense = {},
                    onExportSingleReceiptPdf = { _, _ -> },
                    onCancelUnpaidClaim = { payment, reason, onComplete ->
                        vm.cancelUnpaidClaim(payment, reason, onComplete)
                    }
                )
            }
        }
        composeTestRule.waitForIdle()

        openCancelDialogAndSubmit(claim.id, "محاولة إلغاء مطالبة مرتبطة بالقسط فقط")
        assertDialogRecoveredAndDismissable("لا يمكن إلغاء مطالبة مرتبطة بإجراء قانوني.")

        runBlocking {
            val claimAfter = db.paymentDao().getAllPaymentsOnce().firstOrNull { it.id == claim.id }
            assertNotNull("Payment/claim must remain untouched after rejection", claimAfter)
            assertEquals(claim.status, claimAfter!!.status)
            assertEquals(claim.installmentId, claimAfter.installmentId)

            val instAfter = db.scheduledInstallmentDao().getByIdOnce(instBefore.id)
            assertNotNull("Installment must remain untouched after rejection", instAfter)
            assertEquals(instBefore.status, instAfter!!.status)
            assertEquals(claim.id, instAfter.legacyPaymentId)
            assertNotEquals(InstallmentStatus.CANCELLED.name, instAfter.status)

            val actionAfter = db.legalActionDao().getByIdOnce(actionId)
            assertNotNull(actionAfter)
            assertEquals(listOf(instBefore.id), actionAfter!!.linkedInstallmentIds)
            assertTrue(actionAfter.linkedPaymentIds.isEmpty())
        }
    }

    @Test
    fun `cancelUnpaidClaim succeeds when no legal link matches despite blank or malformed legal action strings`() {
        val (claimId, instId, unrelatedActionId) = runBlocking {
            val propId = db.propertyDao().insertProperty(PropertyEntity(name = "برج السلامة", location = "الخبر"))
            val unitId = db.unitDao().insertUnit(
                UnitEntity(propertyId = propId, unitNumber = "S-12", status = UnitStatus.VACANT.name, rentAmount = 1900.0)
            )
            val tenantId = repo.saveTenantWithSchedule(
                tenant = TenantEntity(
                    propertyId = propId,
                    unitId = unitId,
                    fullName = "ناصر المطيري",
                    primaryPhone = "0553332211",
                    leaseStartMillis = RiyadhDate(2026, 4, 1).toStartOfDayMillis(),
                    leaseEndMillis = RiyadhDate(2026, 9, 30).toEndOfDayMillis(),
                    rentAmount = 1900.0,
                    paymentCycle = PaymentCycle.QUARTERLY.name
                ),
                customItems = emptyList(),
                generateInitialSchedulePayments = true,
                languageCode = "ar"
            )
            val targetClaim = db.paymentDao().getPaymentsForTenantOnce(tenantId)
                .filter { it.categoryEnum == PaymentCategory.RENT }
                .minBy { it.dueDateMillis }
            val targetInstId = requireNotNull(targetClaim.installmentId)

            // Same tenant has a legal action with blank/malformed/unrelated tokens that must not crash or block cancellation
            val unrelatedId = db.legalActionDao().insertLegalAction(
                LegalActionEntity(
                    tenantId = tenantId,
                    propertyId = propId,
                    unitId = unitId,
                    title = "ملاحظة قانونية غير مرتبطة",
                    claimedAmount = 500.0,
                    linkedInstallmentIdsJoined = " , invalid , -1 , 0 , 999999 ",
                    linkedPaymentIdsJoined = " , bad_id , , 0 , 888888 "
                )
            )
            Triple(targetClaim.id, targetInstId, unrelatedId)
        }

        val vm = createIsolatedViewModel()
        awaitIdleAndCondition {
            val s = vm.uiState.value
            s.isReady && s.payments.any { it.id == claimId }
        }

        composeTestRule.setContent {
            val state = vm.uiState.collectAsStateWithLifecycle().value
            EmeraldEstateTheme {
                FinancialsScreen(
                    uiState = state,
                    onAddPaymentClick = {},
                    onAddExpenseClick = {},
                    onMarkPaid = {},
                    onMarkExpensePaid = {},
                    onDeleteExpense = {},
                    onExportSingleReceiptPdf = { _, _ -> },
                    onCancelUnpaidClaim = { payment, reason, onComplete ->
                        vm.cancelUnpaidClaim(payment, reason, onComplete)
                    }
                )
            }
        }
        composeTestRule.waitForIdle()

        openCancelDialogAndSubmit(claimId, "إلغاء صحيح دون ارتباط قانوني")
        awaitIdleAndCondition {
            composeTestRule.onAllNodesWithTag("cancel_unpaid_claim_dialog", useUnmergedTree = true)
                .fetchSemanticsNodes().isEmpty() &&
                runBlocking { db.paymentDao().getAllPaymentsOnce().none { it.id == claimId } }
        }

        runBlocking {
            val instAfter = requireNotNull(db.scheduledInstallmentDao().getByIdOnce(instId))
            assertEquals(InstallmentStatus.CANCELLED.name, instAfter.status)
            assertNull(instAfter.legacyPaymentId)
            assertNotNull(db.legalActionDao().getByIdOnce(unrelatedActionId))
        }
    }
}
