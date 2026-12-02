package com.example

import com.example.data.local.ContractScheduleAuditLogEntity
import com.example.data.local.CustomScheduleItemEntity
import com.example.data.local.PaymentCategory
import com.example.data.local.PaymentCycle
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentScheduleEntity
import com.example.data.local.PaymentStatus
import com.example.data.local.RentBasis
import com.example.data.local.ScheduledInstallmentEntity
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.data.local.UnitStatus
import com.example.domain.payments.InstallmentStatus
import com.example.domain.payments.RiyadhDate
import com.example.domain.payments.ScheduleAmountMode
import com.example.domain.payments.UnitAnnualRentResolver
import com.example.domain.payments.UnitContractHistoryItem
import com.example.domain.payments.UnitRentSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UnitAnnualRentAccuracyTest {

    private fun dateMillis(year: Int, month: Int, day: Int): Long {
        return RiyadhDate(year, month, day).toStartOfDayMillis()
    }

    private fun testInstallment(
        id: Long,
        key: String,
        scheduleId: Long,
        scheduleKey: String,
        tenantId: Long,
        unitId: Long,
        periodIndex: Int,
        category: PaymentCategory,
        title: String,
        dueMillis: Long,
        expectedHalalas: Long,
        collectedHalalas: Long = 0L,
        status: InstallmentStatus = InstallmentStatus.SCHEDULED
    ) = ScheduledInstallmentEntity(
        id = id,
        installmentKey = key,
        scheduleId = scheduleId,
        scheduleKey = scheduleKey,
        tenantId = tenantId,
        unitId = unitId,
        periodIndex = periodIndex,
        category = category.name,
        title = title,
        dueDateMillis = dueMillis,
        periodStartMillis = dueMillis,
        periodEndMillis = dueMillis + 86_399_000L,
        expectedHalalas = expectedHalalas,
        collectedHalalas = collectedHalalas,
        status = status.name
    )

    @Test
    fun `active periodic contract overrides stale unit rentAmount for monthly quarterly semi_annual and annual`() {
        val start = dateMillis(2026, 1, 1)
        val end = dateMillis(2026, 12, 31)

        data class Case(val cycle: PaymentCycle, val perInst: Double, val expectedAnnual: Double)
        val cases = listOf(
            Case(PaymentCycle.MONTHLY, 2500.0, 30000.0),
            Case(PaymentCycle.QUARTERLY, 6500.0, 26000.0),
            Case(PaymentCycle.SEMI_ANNUALLY, 14000.0, 28000.0),
            Case(PaymentCycle.ANNUALLY, 32000.0, 32000.0)
        )

        cases.forEachIndexed { idx, case ->
            val unitId = idx + 1L
            val tenantId = idx + 101L
            val scheduleId = idx + 201L

            // Deliberately stale or zero unit rentAmount & mismatched unit rentBasis
            val unit = UnitEntity(
                id = unitId,
                propertyId = 10L,
                unitNumber = "A$idx",
                floor = "1",
                status = UnitStatus.OCCUPIED.name,
                rentAmount = 999.0,
                rentBasis = RentBasis.ANNUAL.name
            )
            val tenant = TenantEntity(
                id = tenantId,
                fullName = "Tenant $idx",
                primaryPhone = "050000000$idx",
                propertyId = 10L,
                unitId = unitId,
                leaseStartMillis = start,
                leaseEndMillis = end,
                rentAmount = case.perInst,
                paymentCycle = case.cycle.name,
                isActive = true
            )
            val schedule = PaymentScheduleEntity(
                id = scheduleId,
                scheduleKey = "TENANT_$tenantId",
                tenantId = tenantId,
                propertyId = 10L,
                unitId = unitId,
                cycle = case.cycle.name,
                leaseStartMillis = start,
                leaseEndMillis = end,
                baseAmountHalalas = (case.perInst * 100.0).toLong(),
                amountMode = ScheduleAmountMode.PER_INSTALLMENT.name,
                anchorDayOfMonth = 1,
                totalScheduledHalalas = (case.expectedAnnual * 100.0).toLong(),
                isActive = true
            )

            val res = UnitAnnualRentResolver.resolve(
                unit = unit,
                tenants = listOf(tenant),
                schedules = listOf(schedule),
                installments = emptyList()
            )

            assertEquals(UnitRentSource.ACTIVE_CONTRACT_SCHEDULE, res.source)
            assertEquals(case.expectedAnnual, res.annualRentAmount!!, 0.01)
            assertEquals(case.cycle, res.cycle)
            assertTrue(res.isActiveLease)
        }
    }

    @Test
    fun `brokerage fee security deposit cancellation fee and other fees are excluded from annual rent`() {
        val start = dateMillis(2026, 1, 1)
        val end = dateMillis(2026, 12, 31)

        val unit = UnitEntity(
            id = 5L,
            propertyId = 1L,
            unitNumber = "205",
            floor = "2",
            status = UnitStatus.OCCUPIED.name,
            rentAmount = 0.0
        )
        val tenant = TenantEntity(
            id = 50L,
            fullName = "Khaled",
            primaryPhone = "0551112233",
            propertyId = 1L,
            unitId = 5L,
            leaseStartMillis = start,
            leaseEndMillis = end,
            rentAmount = 24000.0,
            paymentCycle = PaymentCycle.CUSTOM.name,
            brokerageFee = 1200.0,
            securityDeposit = 3000.0,
            earlyCancellationFee = 4000.0,
            isActive = true
        )
        val schedule = PaymentScheduleEntity(
            id = 500L,
            scheduleKey = "TENANT_50",
            tenantId = 50L,
            propertyId = 1L,
            unitId = 5L,
            cycle = PaymentCycle.CUSTOM.name,
            leaseStartMillis = start,
            leaseEndMillis = end,
            // Generator total includes brokerage in baseAmountHalalas for CUSTOM; resolver must ignore it
            baseAmountHalalas = 2920000L,
            amountMode = ScheduleAmountMode.TOTAL_CONTRACT.name,
            anchorDayOfMonth = 1,
            totalScheduledHalalas = 2920000L,
            isActive = true
        )
        val installments = listOf(
            testInstallment(1L, "TENANT_50:BROKERAGE:0", 500L, "TENANT_50", 50L, 5L, 0, PaymentCategory.BROKERAGE_FEE, "Brokerage", start, 120000L),
            testInstallment(2L, "TENANT_50:DEPOSIT:0", 500L, "TENANT_50", 50L, 5L, 0, PaymentCategory.SECURITY_DEPOSIT, "Deposit", start, 300000L),
            testInstallment(3L, "TENANT_50:CANCEL:0", 500L, "TENANT_50", 50L, 5L, 0, PaymentCategory.CANCELLATION_FEE, "Penalty", start, 400000L),
            testInstallment(4L, "TENANT_50:OTHER:0", 500L, "TENANT_50", 50L, 5L, 0, PaymentCategory.OTHER_FEE, "Other Fee", start, 100000L),
            testInstallment(5L, "TENANT_50:RENT:1", 500L, "TENANT_50", 50L, 5L, 1, PaymentCategory.RENT, "Rent 1", start, 1000000L),
            testInstallment(6L, "TENANT_50:RENT:2", 500L, "TENANT_50", 50L, 5L, 2, PaymentCategory.RENT, "Rent 2", dateMillis(2026, 7, 1), 1400000L),
            testInstallment(7L, "TENANT_50:RENT:3:CANCELLED", 500L, "TENANT_50", 50L, 5L, 3, PaymentCategory.RENT, "Superseded Rent", dateMillis(2026, 10, 1), 500000L, status = InstallmentStatus.CANCELLED)
        )

        val res = UnitAnnualRentResolver.resolve(
            unit = unit,
            tenants = listOf(tenant),
            schedules = listOf(schedule),
            installments = installments
        )

        assertEquals(24000.0, res.annualRentAmount!!, 0.01)
        assertEquals(24000.0, res.contractTotalRentAmount!!, 0.01)
        assertEquals(2, res.installmentCount)
    }

    @Test
    fun `short_term 6 month and multi_year 24 month contracts annualize accurately`() {
        val unit = UnitEntity(
            id = 7L,
            propertyId = 1L,
            unitNumber = "301",
            floor = "3",
            status = UnitStatus.OCCUPIED.name,
            rentAmount = 10000.0
        )

        // Case A: 6-month CUSTOM contract totaling 18,000 -> annualized = 36,000/yr
        val tenant6m = TenantEntity(
            id = 71L,
            fullName = "Short Lease",
            primaryPhone = "0500000011",
            unitId = 7L,
            leaseStartMillis = dateMillis(2026, 1, 1),
            leaseEndMillis = dateMillis(2026, 6, 30),
            rentAmount = 18000.0,
            paymentCycle = PaymentCycle.CUSTOM.name,
            isActive = true
        )
        val res6m = UnitAnnualRentResolver.resolve(
            unit = unit,
            tenants = listOf(tenant6m),
            schedules = emptyList(),
            installments = emptyList(),
            customSchedules = listOf(
                CustomScheduleItemEntity(1L, 71L, dateMillis(2026, 1, 1), 9000.0, "P1"),
                CustomScheduleItemEntity(2L, 71L, dateMillis(2026, 4, 1), 9000.0, "P2")
            )
        )
        assertEquals(36000.0, res6m.annualRentAmount!!, 0.01)
        assertEquals(18000.0, res6m.contractTotalRentAmount!!, 0.01)

        // Case B: 24-month MONTHLY contract @ 2,500/month -> annual = 30,000/yr, total = 60,000
        val start2y = dateMillis(2026, 1, 1)
        val end2y = dateMillis(2027, 12, 31)
        val tenant2y = TenantEntity(
            id = 72L,
            fullName = "Long Lease",
            primaryPhone = "0500000012",
            unitId = 7L,
            leaseStartMillis = start2y,
            leaseEndMillis = end2y,
            rentAmount = 2500.0,
            paymentCycle = PaymentCycle.MONTHLY.name,
            isActive = true
        )
        val schedule2y = PaymentScheduleEntity(
            id = 702L,
            scheduleKey = "TENANT_72",
            tenantId = 72L,
            unitId = 7L,
            cycle = PaymentCycle.MONTHLY.name,
            leaseStartMillis = start2y,
            leaseEndMillis = end2y,
            baseAmountHalalas = 250000L,
            amountMode = ScheduleAmountMode.PER_INSTALLMENT.name,
            anchorDayOfMonth = 1,
            totalScheduledHalalas = 6000000L,
            isActive = true
        )
        val installments2y = (0 until 24).map { idx ->
            val yr = 2026 + (idx / 12)
            val mo = (idx % 12) + 1
            testInstallment(
                id = idx + 100L,
                key = "TENANT_72:RENT:${idx + 1}",
                scheduleId = 702L,
                scheduleKey = "TENANT_72",
                tenantId = 72L,
                unitId = 7L,
                periodIndex = idx + 1,
                category = PaymentCategory.RENT,
                title = "Rent #${idx + 1}",
                dueMillis = dateMillis(yr, mo, 1),
                expectedHalalas = 250000L
            )
        }
        val res2y = UnitAnnualRentResolver.resolve(
            unit = unit,
            tenants = listOf(tenant2y),
            schedules = listOf(schedule2y),
            installments = installments2y
        )
        assertEquals(30000.0, res2y.annualRentAmount!!, 0.01)
        assertEquals(60000.0, res2y.contractTotalRentAmount!!, 0.01)
    }

    @Test
    fun `unleased units do not show misleading values across vacant zero vacant asking maintenance and not eligible`() {
        val vacantZero = UnitEntity(id = 1L, propertyId = 1L, unitNumber = "1", floor = "1", status = UnitStatus.VACANT.name, rentAmount = 0.0)
        val resVacantZero = UnitAnnualRentResolver.resolve(vacantZero, emptyList(), emptyList(), emptyList())
        assertEquals(UnitRentSource.UNLEASED_NO_PRICE, resVacantZero.source)
        assertNull(resVacantZero.annualRentAmount)

        val vacantMonthlyAsking = UnitEntity(id = 2L, propertyId = 1L, unitNumber = "2", floor = "1", status = UnitStatus.VACANT.name, rentAmount = 2000.0, rentBasis = RentBasis.MONTHLY.name)
        val resAsking = UnitAnnualRentResolver.resolve(vacantMonthlyAsking, emptyList(), emptyList(), emptyList())
        assertEquals(UnitRentSource.UNIT_ASKING_PRICE, resAsking.source)
        assertTrue(resAsking.isAskingPrice)
        assertFalse(resAsking.isActiveLease)
        assertEquals(24000.0, resAsking.annualRentAmount!!, 0.01)

        val maintenance = UnitEntity(id = 3L, propertyId = 1L, unitNumber = "3", floor = "1", status = UnitStatus.MAINTENANCE.name, rentAmount = 25000.0)
        val resMaint = UnitAnnualRentResolver.resolve(maintenance, emptyList(), emptyList(), emptyList())
        assertEquals(UnitRentSource.UNLEASED_NO_PRICE, resMaint.source)
        assertNull(resMaint.annualRentAmount)

        val notEligible = UnitEntity(id = 4L, propertyId = 1L, unitNumber = "4", floor = "1", status = UnitStatus.NOT_ELIGIBLE.name, rentAmount = 15000.0)
        val resNotEligible = UnitAnnualRentResolver.resolve(notEligible, emptyList(), emptyList(), emptyList())
        assertEquals(UnitRentSource.UNAVAILABLE_NOT_ELIGIBLE, resNotEligible.source)
        assertNull(resNotEligible.annualRentAmount)
    }

    @Test
    fun `renewed contract resolves current annual rate while preserving historical contract records`() {
        val y1Start = dateMillis(2025, 1, 1)
        val y1End = dateMillis(2025, 12, 31)
        val y2End = dateMillis(2026, 12, 31)

        val unit = UnitEntity(
            id = 9L,
            propertyId = 1L,
            unitNumber = "401",
            floor = "4",
            status = UnitStatus.OCCUPIED.name,
            rentAmount = 18000.0
        )
        val previousTenant = TenantEntity(
            id = 90L,
            fullName = "Old Tenant",
            primaryPhone = "0501111111",
            unitId = 9L,
            leaseStartMillis = dateMillis(2024, 1, 1),
            leaseEndMillis = dateMillis(2024, 12, 31),
            rentAmount = 1500.0,
            paymentCycle = PaymentCycle.MONTHLY.name,
            isActive = false,
            evictionReason = "End of lease term",
            evictedAtMillis = dateMillis(2024, 12, 31)
        )
        val activeRenewedTenant = TenantEntity(
            id = 91L,
            fullName = "Current Tenant",
            primaryPhone = "0502222222",
            unitId = 9L,
            leaseStartMillis = y1Start,
            leaseEndMillis = y2End,
            rentAmount = 3000.0, // Renewed rate
            paymentCycle = PaymentCycle.MONTHLY.name,
            isActive = true
        )
        val schedule = PaymentScheduleEntity(
            id = 910L,
            scheduleKey = "TENANT_91",
            tenantId = 91L,
            unitId = 9L,
            cycle = PaymentCycle.MONTHLY.name,
            leaseStartMillis = y1Start,
            leaseEndMillis = y2End,
            baseAmountHalalas = 300000L, // Renewed base rate = 3,000/month
            amountMode = ScheduleAmountMode.PER_INSTALLMENT.name,
            anchorDayOfMonth = 1,
            totalScheduledHalalas = 6000000L,
            version = 2,
            isActive = true
        )
        // Year 1 installments @ 2,000/mo + Year 2 installments @ 3,000/mo
        val y1Installments = (1..12).map { m ->
            testInstallment(
                id = m.toLong(),
                key = "TENANT_91:RENT:$m",
                scheduleId = 910L,
                scheduleKey = "TENANT_91",
                tenantId = 91L,
                unitId = 9L,
                periodIndex = m,
                category = PaymentCategory.RENT,
                title = "Y1 #$m",
                dueMillis = dateMillis(2025, m, 1),
                expectedHalalas = 200000L,
                collectedHalalas = 200000L,
                status = InstallmentStatus.PAID
            )
        }
        val y2Installments = (1..12).map { m ->
            testInstallment(
                id = 100L + m,
                key = "TENANT_91:RENT:${12 + m}",
                scheduleId = 910L,
                scheduleKey = "TENANT_91",
                tenantId = 91L,
                unitId = 9L,
                periodIndex = 12 + m,
                category = PaymentCategory.RENT,
                title = "Y2 #$m",
                dueMillis = dateMillis(2026, m, 1),
                expectedHalalas = 300000L
            )
        }
        val auditLog = ContractScheduleAuditLogEntity(
            id = 1L,
            auditKey = "AUDIT:TENANT_91:v2",
            scheduleId = 910L,
            tenantId = 91L,
            scheduleKey = "TENANT_91",
            actionType = "MODIFY_OR_RENEW",
            reason = "Contract renewed via AqarPlus",
            previousValuesSummary = "cycle=MONTHLY,rentHalalas=200000,end=2025-12-31,totalHalalas=2400000",
            newValuesSummary = "cycle=MONTHLY,rentHalalas=300000,end=2026-12-31,totalHalalas=6000000",
            preservedPaidCount = 12,
            createdAtMillis = y1End
        )

        val currentResolution = UnitAnnualRentResolver.resolve(
            unit = unit,
            tenants = listOf(previousTenant, activeRenewedTenant),
            schedules = listOf(schedule),
            installments = y1Installments + y2Installments
        )

        // Current annual rent reflects the renewed contract (3,000 * 12 = 36,000), NOT averaged 30k or stale unit 18k
        assertEquals(36000.0, currentResolution.annualRentAmount!!, 0.01)

        val history = UnitAnnualRentResolver.resolveContractHistory(
            unit = unit,
            tenants = listOf(previousTenant, activeRenewedTenant),
            schedules = listOf(schedule),
            installments = y1Installments + y2Installments,
            auditLogs = listOf(auditLog)
        )
        assertEquals(2, history.size)
        val auditItem = history.filterIsInstance<UnitContractHistoryItem.ContractAuditRecord>().single()
        assertEquals(2000.0, auditItem.previousRentAmount!!, 0.01)
        assertEquals(3000.0, auditItem.newRentAmount!!, 0.01)
        assertEquals("2025-12-31", auditItem.previousEndIso)
        val prevTenantItem = history.filterIsInstance<UnitContractHistoryItem.PreviousTenantContract>().single()
        assertEquals(18000.0, prevTenantItem.annualizedRentAmount!!, 0.01)
        assertNotNull(prevTenantItem.tenant.evictedAtMillis)
    }

    @Test
    fun `legacy rent payments excluding fees resolve annual rent when V14 schedule is absent`() {
        val unit = UnitEntity(id = 12L, propertyId = 1L, unitNumber = "502", floor = "5", status = UnitStatus.OCCUPIED.name, rentAmount = 1000.0)
        val tenant = TenantEntity(
            id = 120L,
            fullName = "Legacy Tenant",
            primaryPhone = "0509998877",
            unitId = 12L,
            leaseStartMillis = dateMillis(2026, 1, 1),
            leaseEndMillis = dateMillis(2026, 12, 31),
            rentAmount = 0.0,
            paymentCycle = PaymentCycle.CUSTOM.name,
            isActive = true
        )
        val payments = listOf(
            PaymentEntity(
                id = 1L,
                receiptNumber = "FEE-1",
                tenantId = 120L,
                tenantNameSnapshot = "Legacy Tenant",
                unitId = 12L,
                category = PaymentCategory.BROKERAGE_FEE.name,
                amount = 1500.0,
                dueDateMillis = dateMillis(2026, 1, 1),
                status = PaymentStatus.PAID.name
            ),
            PaymentEntity(
                id = 2L,
                receiptNumber = "DEP-1",
                tenantId = 120L,
                tenantNameSnapshot = "Legacy Tenant",
                unitId = 12L,
                category = PaymentCategory.SECURITY_DEPOSIT.name,
                amount = 2500.0,
                dueDateMillis = dateMillis(2026, 1, 1),
                status = PaymentStatus.PAID.name
            ),
            PaymentEntity(
                id = 3L,
                receiptNumber = "RNT-1",
                tenantId = 120L,
                tenantNameSnapshot = "Legacy Tenant",
                unitId = 12L,
                category = PaymentCategory.RENT.name,
                amount = 15000.0,
                dueDateMillis = dateMillis(2026, 1, 1),
                status = PaymentStatus.PAID.name
            ),
            PaymentEntity(
                id = 4L,
                receiptNumber = "RNT-2",
                tenantId = 120L,
                tenantNameSnapshot = "Legacy Tenant",
                unitId = 12L,
                category = PaymentCategory.RENT.name,
                amount = 15000.0,
                dueDateMillis = dateMillis(2026, 7, 1),
                status = PaymentStatus.PENDING.name
            )
        )

        val res = UnitAnnualRentResolver.resolve(
            unit = unit,
            tenants = listOf(tenant),
            schedules = emptyList(),
            installments = emptyList(),
            payments = payments
        )
        assertEquals(30000.0, res.annualRentAmount!!, 0.01)
    }
}
