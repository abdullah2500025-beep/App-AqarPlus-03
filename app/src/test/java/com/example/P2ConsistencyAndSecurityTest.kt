package com.example

import android.app.Application
import android.content.pm.ApplicationInfo
import android.net.Uri
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.LayoutDirection
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.DelimitedPathCodec
import com.example.data.local.LeadAndTenantDedupHelper
import com.example.data.local.LeadApprovalResult
import com.example.data.local.LeadSaveResult
import com.example.data.local.LeadStatus
import com.example.data.local.MarketingLeadEntity
import com.example.data.local.PaymentCategory
import com.example.data.local.PaymentCycle
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentMethod
import com.example.data.local.PaymentStatus
import com.example.data.local.PropertyEntity
import com.example.data.local.PropertyRepository
import com.example.data.local.SettingsDataStore
import com.example.data.local.TenantEntity
import com.example.data.local.TenantType
import com.example.data.local.UnitEntity
import com.example.data.local.UnitStatus
import com.example.domain.payments.PaymentSequenceResolver
import com.example.domain.reports.ReportsAnalyticsEngine
import com.example.migration.mstodo.MsToDoMigrationStage
import com.example.migration.mstodo.MsToDoUiState
import com.example.storage.LocalFileCryptoEngine
import com.example.ui.screens.MsToDoImportDialogContent
import com.example.ui.theme.AppThemePreset
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.ThemeProvider
import com.example.utils.BackupManager
import com.example.utils.BackupSnapshot
import kotlinx.coroutines.flow.first
import java.io.FileOutputStream
import kotlinx.coroutines.runBlocking
import org.junit.After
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
import java.io.File
import javax.crypto.KeyGenerator

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], qualifiers = "w412dp-h840dp")
class P2ConsistencyAndSecurityTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Application
    private lateinit var db: AppDatabase
    private lateinit var settingsDataStore: SettingsDataStore
    private lateinit var repository: PropertyRepository
    private lateinit var tempDir: File

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        settingsDataStore = SettingsDataStore(context)
        repository = PropertyRepository(
            context = context,
            database = db,
            settingsDataStore = settingsDataStore
        )
        tempDir = File(context.filesDir, "p2_consistency_test_${System.nanoTime()}").apply { mkdirs() }
        val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        LocalFileCryptoEngine.testKeyProvider = { key }
    }

    @After
    fun tearDown() {
        LocalFileCryptoEngine.testKeyProvider = null
        LocalFileCryptoEngine.midWriteSwapFailureHook = null
        repository.midRestoreFailureHook = null
        tempDir.deleteRecursively()
        db.close()
    }

    @Test
    fun `manifest disables automatic cloud allowBackup`() {
        val allowBackup = (context.applicationInfo.flags and ApplicationInfo.FLAG_ALLOW_BACKUP) != 0
        assertFalse("android:allowBackup must be false", allowBackup)
    }

    @Test
    fun `DelimitedPathCodec escapes delimiter characters and survives BackupManager roundtrip`() = runBlocking {
        val trickyPaths = listOf(
            File(tempDir, "id;front|v1.jpg").apply { writeText("IMG1") }.absolutePath,
            File(tempDir, "id;;back|v2.jpg").apply { writeText("IMG2") }.absolutePath
        )
        val trickyPairs = listOf(
            File(tempDir, "contract;2026|signed.pdf").apply { writeText("PDF1") }.absolutePath to "application/pdf|custom;v1",
            File(tempDir, "addendum;;special.png").apply { writeText("PNG1") }.absolutePath to "image/png"
        )

        val encodedPaths = DelimitedPathCodec.encodePaths(trickyPaths)
        val decodedPaths = DelimitedPathCodec.decodePaths(encodedPaths)
        assertEquals(trickyPaths, decodedPaths)

        val encodedPairs = DelimitedPathCodec.encodePathMimePairs(trickyPairs)
        val decodedPairs = DelimitedPathCodec.decodePathMimePairs(encodedPairs)
        assertEquals(trickyPairs, decodedPairs)

        val encodedPipe = DelimitedPathCodec.encodePaths(trickyPaths, pipeSingleSeparator = true)
        assertEquals(trickyPaths, DelimitedPathCodec.decodePaths(encodedPipe, pipeSingleSeparator = true))

        val now = System.currentTimeMillis()
        val propId = db.propertyDao().insertProperty(PropertyEntity(name = "برج النخبة", location = "الرياض"))
        val unitId = db.unitDao().insertUnit(
            UnitEntity(propertyId = propId, unitNumber = "101", status = UnitStatus.OCCUPIED.name, rentAmount = 3000.0)
        )
        db.tenantDao().insertTenant(
            TenantEntity(
                fullName = "شركة المسار",
                primaryPhone = "0501112233",
                unitId = unitId,
                propertyId = propId,
                leaseStartMillis = now,
                leaseEndMillis = now + 86_400_000L * 365,
                rentAmount = 3000.0,
                tenantType = TenantType.COMPANY.name,
                idDocumentPath = trickyPaths.first(),
                idDocumentPathsJoined = encodedPaths,
                contractDocumentPath = trickyPairs.first().first,
                contractDocumentMime = trickyPairs.first().second,
                contractDocumentPathsJoined = encodedPairs
            )
        )

        val backupZip = File(tempDir, "tricky_paths_backup.zip")
        val snapshot = BackupSnapshot(
            exportedAtMillis = System.currentTimeMillis(),
            settings = settingsDataStore.settingsFlow.first(),
            properties = db.propertyDao().getAllPropertiesOnce(),
            units = db.unitDao().getAllUnitsOnce(),
            tenants = db.tenantDao().getAllTenantsOnce(),
            customSchedules = db.customScheduleDao().getAllSchedulesOnce(),
            payments = db.paymentDao().getAllPaymentsOnce(),
            expenses = db.expenseDao().getAllExpensesOnce()
        )
        val exportResult = FileOutputStream(backupZip).use { out ->
            BackupManager.writeBackupArchive(out, snapshot)
        }
        assertTrue(exportResult.includedFilesCount > 0)

        val restoreFilesDir = File(tempDir, "restored_files").apply { mkdirs() }
        val restoredSnapshot = BackupManager.readBackupArchiveFromFile(backupZip, restoreFilesDir)
        repository.restoreBackupSnapshot(restoredSnapshot)

        val restoredTenant = db.tenantDao().getAllTenantsOnce().first()
        assertEquals(2, restoredTenant.allIdDocumentPaths.size)
        assertEquals(2, restoredTenant.allContractDocuments.size)
        assertTrue(restoredTenant.allIdDocumentPaths.all { File(it).exists() })
        assertTrue(restoredTenant.allContractDocuments.all { File(it.first).exists() })
        assertEquals("application/pdf|custom;v1", restoredTenant.allContractDocuments.first().second)
    }

    @Test
    fun `TenantEntity withAdditionalPhone and CR 10-digit validator behave consistently`() {
        assertTrue(LeadAndTenantDedupHelper.isValidCommercialRegNumber("7012345678"))
        assertTrue(LeadAndTenantDedupHelper.isValidCommercialRegNumber("٧٠١٢٣٤٥٦٧٨"))
        assertTrue(LeadAndTenantDedupHelper.isValidCommercialRegNumber("101-0123-456"))
        assertFalse(LeadAndTenantDedupHelper.isValidCommercialRegNumber("12345"))
        assertFalse(LeadAndTenantDedupHelper.isValidCommercialRegNumber("123456789012"))

        val base = TenantEntity(
            fullName = "خالد",
            primaryPhone = "0500001111",
            secondaryPhone = "0552223333",
            additionalPhonesJoined = "0552223333",
            leaseStartMillis = 1000L,
            leaseEndMillis = 2000L,
            rentAmount = 1000.0
        )
        val afterBlank = base.withAdditionalPhone("   ")
        assertEquals("0552223333", afterBlank.secondaryPhone)
        assertEquals(listOf("0552223333"), afterBlank.extraPhones)

        val afterSecond = afterBlank.withAdditionalPhone("0549998888")
        assertEquals("0549998888", afterSecond.secondaryPhone)
        assertEquals(listOf("0549998888", "0552223333"), afterSecond.extraPhones)
    }

    @Test
    fun `company lead multi-phone dedup and conversion preserves TenantType and all phones`() = runBlocking {
        val now = System.currentTimeMillis()
        val propId = db.propertyDao().insertProperty(PropertyEntity(name = "مجمع التجارة", location = "جدة"))
        val unitId = db.unitDao().insertUnit(
            UnitEntity(propertyId = propId, unitNumber = "C-1", status = UnitStatus.VACANT.name, rentAmount = 8000.0)
        )

        val invalidCrLead = MarketingLeadEntity(
            fullName = "مؤسسة الأمل",
            primaryPhone = "0503334444",
            nationalIdNumber = "12345",
            desiredUnitIdsJoined = MarketingLeadEntity.encodeDesiredUnitsAndType(listOf(unitId), TenantType.COMPANY)
        )
        val invalidResult = repository.saveMarketingLeadChecked(invalidCrLead, languageCode = "ar")
        assertTrue(invalidResult is LeadSaveResult.ValidationError)

        val extraPhones = listOf("0557778888", "0561112222")
        val validCompanyLead = MarketingLeadEntity(
            fullName = "شركة البنيان المتحدة",
            primaryPhone = "0503334444",
            secondaryPhone = LeadAndTenantDedupHelper.encodeExtraPhones(extraPhones),
            nationalIdNumber = "7012345678",
            propertyId = propId,
            propertyNameSnapshot = "مجمع التجارة",
            unitId = unitId,
            unitNumberSnapshot = "C-1",
            desiredUnitIdsJoined = MarketingLeadEntity.encodeDesiredUnitsAndType(listOf(unitId), TenantType.COMPANY),
            proposedRentAmount = 8000.0
        )
        val saveRes = repository.saveMarketingLeadChecked(validCompanyLead, languageCode = "ar")
        assertTrue(saveRes is LeadSaveResult.Success)
        val savedLeadId = (saveRes as LeadSaveResult.Success).leadId
        val savedLead = db.marketingLeadDao().getLeadById(savedLeadId)!!
        assertEquals(TenantType.COMPANY, savedLead.tenantTypeEnum)
        assertEquals(extraPhones, savedLead.extraPhones)

        val dupByThirdPhone = MarketingLeadEntity(
            fullName = "مهتم مكرر",
            primaryPhone = "+966561112222"
        )
        val dupRes = repository.saveMarketingLeadChecked(dupByThirdPhone, languageCode = "ar")
        assertTrue(dupRes is LeadSaveResult.DuplicateLead)

        val approval = repository.approveLeadAndConvertToTenant(
            lead = savedLead,
            targetUnitId = unitId,
            leaseStartMillis = now,
            leaseEndMillis = now + 86_400_000L * 365,
            rentAmountOverride = 8000.0,
            paymentCycle = PaymentCycle.MONTHLY,
            approvalNote = "تم التوقيع",
            generateInitialSchedulePayments = false
        )
        assertTrue(approval is LeadApprovalResult.Success)
        val convertedTenantId = (approval as LeadApprovalResult.Success).tenantId
        val convertedTenant = db.tenantDao().getTenantById(convertedTenantId)!!
        assertEquals(TenantType.COMPANY, convertedTenant.tenantTypeEnum)
        assertEquals(extraPhones, convertedTenant.extraPhones)
        assertEquals("7012345678", convertedTenant.nationalIdNumber)

        val updatedLead = db.marketingLeadDao().getLeadById(savedLead.id)!!
        assertEquals(TenantType.COMPANY, updatedLead.tenantTypeEnum)
        assertEquals("تم التوقيع", updatedLead.approvalNote)
    }

    @Test
    fun `ReportsAnalyticsEngine assigns activeTenantName across all linked units and excludes unpaid fees`() {
        val now = System.currentTimeMillis()
        val prop = PropertyEntity(id = 1L, name = "برج الأعمال", location = "الرياض")
        val unit1 = UnitEntity(id = 10L, propertyId = 1L, unitNumber = "201", status = UnitStatus.OCCUPIED.name, rentAmount = 4000.0)
        val unit2 = UnitEntity(id = 11L, propertyId = 1L, unitNumber = "202", status = UnitStatus.OCCUPIED.name, rentAmount = 4500.0)
        val multiUnitTenant = TenantEntity(
            id = 5L,
            fullName = "شركة الأفق",
            primaryPhone = "0508889999",
            unitId = 10L,
            linkedUnitIdsJoined = "10,11",
            propertyId = 1L,
            leaseStartMillis = now - 86_400_000L,
            leaseEndMillis = now + 86_400_000L * 300,
            rentAmount = 8500.0,
            isActive = true,
            tenantType = TenantType.COMPANY.name
        )
        val paidBrokerage = PaymentEntity(
            id = 1L,
            receiptNumber = "BRK-001",
            tenantId = 5L,
            tenantNameSnapshot = "شركة الأفق",
            unitId = 10L,
            propertyId = 1L,
            amount = 1000.0,
            dueDateMillis = now,
            paidDateMillis = now,
            status = PaymentStatus.PAID.name,
            category = PaymentCategory.BROKERAGE_FEE.name,
            paymentMethod = PaymentMethod.BANK_TRANSFER.name
        )
        val pendingBrokerage = PaymentEntity(
            id = 2L,
            receiptNumber = "BRK-002",
            tenantId = 5L,
            tenantNameSnapshot = "شركة الأفق",
            unitId = 11L,
            propertyId = 1L,
            amount = 500.0,
            dueDateMillis = now,
            status = PaymentStatus.PENDING.name,
            category = PaymentCategory.BROKERAGE_FEE.name
        )
        val seqRes = PaymentSequenceResolver.resolve(
            payments = listOf(paidBrokerage, pendingBrokerage),
            schedules = emptyList(),
            installments = emptyList(),
            collections = emptyList(),
            customSchedules = emptyList()
        )
        val snapshot = ReportsAnalyticsEngine.build(
            properties = listOf(prop),
            units = listOf(unit1, unit2),
            tenants = listOf(multiUnitTenant),
            payments = listOf(paidBrokerage, pendingBrokerage),
            expenses = emptyList(),
            paymentSchedules = emptyList(),
            scheduledInstallments = emptyList(),
            paymentCollections = emptyList(),
            legalActions = emptyList(),
            sequenceResolution = seqRes
        )

        val row201 = snapshot.unitPerformances.first { it.unit.id == 10L }
        val row202 = snapshot.unitPerformances.first { it.unit.id == 11L }
        assertEquals("شركة الأفق", row201.activeTenantName)
        assertEquals("شركة الأفق", row202.activeTenantName)
        assertEquals(1000.0, snapshot.kpis.brokerageFeesTotal, 0.01)
    }

    @Test
    fun `MsToDoImportDialogContent keeps Connect screen clean and configures Client ID inside DeveloperDiagnosticsDialog`() {
        var savedClientId = ""
        var signedInClientId: String? = null
        val uiState = MsToDoUiState(
            stage = MsToDoMigrationStage.CONNECT,
            isClientConfigured = false,
            customClientIdInput = "11111111-2222-3333-4444-555555555555"
        )

        composeTestRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                ThemeProvider(
                    themeMode = ThemeMode.LIGHT,
                    useDynamicColor = false,
                    themePreset = AppThemePreset.EMERALD_ESTATE
                ) {
                    MsToDoImportDialogContent(
                        state = uiState,
                        onUpdateClientId = { savedClientId = it },
                        onSignInWithMicrosoft = { _, overrideClientId -> signedInClientId = overrideClientId },
                        onFetchAndAnalyze = {},
                        onResumeBatch = {},
                        onDisconnect = {},
                        onTogglePropertyIncluded = { _, _ -> },
                        onRenameProperty = { _, _ -> },
                        onSetPropertyConflictChoice = { _, _ -> },
                        onToggleTaskIncluded = { _, _, _ -> },
                        onUpdateTaskRentAndCycle = { _, _, _, _, _ -> },
                        onUpdatePersonRole = { _, _, _, _ -> },
                        onStartImport = {},
                        onResetToStart = {},
                        onDismiss = {}
                    )
                }
            }
        }

        // Connect screen must remain free of developer jargon
        composeTestRule.onNodeWithText("Client ID", substring = true).assertDoesNotExist()
        composeTestRule.onNodeWithText("MSAL", substring = true).assertDoesNotExist()

        // Sign-in uses state.customClientIdInput
        composeTestRule.onNodeWithTag("ms_todo_signin_button").performClick()
        assertEquals("11111111-2222-3333-4444-555555555555", signedInClientId)

        // Diagnostics dialog exposes Client ID input & save action
        composeTestRule.onNodeWithTag("ms_todo_diagnostics_button").performClick()
        composeTestRule.onNodeWithTag("ms_todo_dev_client_id_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("ms_todo_dev_client_id_clear_button").performClick()
        composeTestRule.onNodeWithTag("ms_todo_dev_client_id_input").performTextInput("aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee")
        composeTestRule.onNodeWithTag("ms_todo_dev_client_id_save_button").performClick()
        assertEquals("aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee", savedClientId)
    }
}
