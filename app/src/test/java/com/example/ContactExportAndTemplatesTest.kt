package com.example

import android.app.Application
import android.content.Intent
import android.provider.ContactsContract
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.CompanySettings
import com.example.data.local.ContactExportTemplateDeleteResult
import com.example.data.local.ContactExportTemplateEntity
import com.example.data.local.PaymentCycle
import com.example.data.local.PaymentScheduleEntity
import com.example.data.local.PersonUnitRoleEntity
import com.example.data.local.PropertyEntity
import com.example.data.local.PropertyRepository
import com.example.data.local.SettingsDataStore
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.data.local.UnitPersonRole
import com.example.data.local.UnitStatus
import com.example.domain.contacts.ContactExportEngine
import com.example.domain.contacts.ContactExportIntentBuilder
import com.example.domain.payments.RiyadhDate
import com.example.ui.MainUiState
import com.example.ui.screens.CommunicationTemplatesScreen
import com.example.ui.screens.ContactExportPreviewSheet
import com.example.ui.screens.ContactExportTemplateEditorSheet
import com.example.ui.screens.ContactTemplateDeleteDialog
import com.example.ui.screens.TenantDetailScreen
import com.example.ui.theme.EmeraldEstateTheme
import com.example.utils.BackupManager
import com.example.utils.BackupSnapshot
import com.example.utils.Formatters
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h840dp")
class ContactExportAndTemplatesTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Application
    private lateinit var db: AppDatabase
    private lateinit var repository: PropertyRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        Formatters.configure("dd/MM/yyyy", "LATIN", "ar")
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = PropertyRepository(
            context = context,
            database = db,
            settingsDataStore = SettingsDataStore(context)
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun sampleProperty(
        id: Long = 1L,
        name: String = "برج النخيل",
        district: String = "الملقا",
        location: String = "الرياض - الملقا"
    ) = PropertyEntity(
        id = id,
        name = name,
        location = location,
        district = district,
        city = "الرياض"
    )

    private fun sampleUnit(
        id: Long = 10L,
        propertyId: Long = 1L,
        unitNumber: String = "101",
        rentAmount: Double = 3500.0
    ) = UnitEntity(
        id = id,
        propertyId = propertyId,
        unitNumber = unitNumber,
        floor = "الأول",
        status = UnitStatus.OCCUPIED.name,
        rentAmount = rentAmount
    )

    private fun defaultTemplate() = ContactExportTemplateEntity(
        id = 1L,
        name = "النموذج الافتراضي",
        namePattern = "{tenant_name} - {unit_no}",
        companyPattern = "{building_name} - {neighborhood}",
        notesPattern = "الإيجار: {rent_amount}\nبداية العقد: {start_date_short}",
        phonePattern = "{phone}",
        isDefault = true
    )

    @Test
    fun `scenario 1 - full tenant and contract data renders name company phone notes and yy-MM-dd start date`() {
        val leaseStart = RiyadhDate(2026, 3, 9).toStartOfDayMillis()
        val leaseEnd = RiyadhDate(2027, 3, 9).toStartOfDayMillis()
        val prop = sampleProperty()
        val unit = sampleUnit()
        val tenant = TenantEntity(
            id = 100L,
            fullName = "أحمد الحربي",
            primaryPhone = "0501234567",
            unitId = unit.id,
            propertyId = prop.id,
            leaseStartMillis = leaseStart,
            leaseEndMillis = leaseEnd,
            rentAmount = 3500.0,
            paymentCycle = PaymentCycle.MONTHLY.name
        )

        val resolution = ContactExportEngine.resolveTenantContexts(
            tenant = tenant,
            properties = listOf(prop),
            units = listOf(unit),
            paymentSchedules = emptyList(),
            currencySymbol = "ر.س"
        )
        val option = resolution.defaultSelectedOption
        assertTrue(option.hasFormalContract)
        assertFalse(option.hasMissingStartDate)
        assertFalse(option.hasMissingPhone)
        assertEquals("26-03-09", option.startDateShort)

        val rendered = ContactExportEngine.renderTemplate(defaultTemplate(), option)
        assertEquals("أحمد الحربي - 101", rendered.name)
        assertEquals("برج النخيل - الملقا", rendered.company)
        assertEquals("0501234567", rendered.phone)
        val expectedRent = Formatters.formatAmount(3500.0, "ر.س")
        assertEquals("الإيجار: $expectedRent\nبداية العقد: 26-03-09", rendered.notes)
        assertTrue(rendered.unknownPlaceholders.isEmpty())
    }

    @Test
    fun `scenario 2 - empty building name cleans adjacent dash or pipe without dangling separators`() {
        val leaseStart = RiyadhDate(2026, 1, 15).toStartOfDayMillis()
        val prop = sampleProperty(name = "", district = "العليا", location = "")
        val unit = sampleUnit(unitNumber = "205")
        val tenant = TenantEntity(
            id = 101L,
            fullName = "خالد الدوسري",
            primaryPhone = "0559988776",
            unitId = unit.id,
            propertyId = prop.id,
            leaseStartMillis = leaseStart,
            leaseEndMillis = leaseStart + 86_400_000L * 365,
            rentAmount = 4000.0
        )

        val option = ContactExportEngine.resolveTenantContexts(
            tenant = tenant,
            properties = listOf(prop),
            units = listOf(unit),
            paymentSchedules = emptyList(),
            currencySymbol = "ر.س"
        ).defaultSelectedOption

        val dashTpl = defaultTemplate().copy(companyPattern = "{building_name} - {neighborhood}")
        val pipeTpl = defaultTemplate().copy(companyPattern = "{building_name} | {neighborhood}")
        assertEquals("العليا", ContactExportEngine.renderTemplate(dashTpl, option).company)
        assertEquals("العليا", ContactExportEngine.renderTemplate(pipeTpl, option).company)
    }

    @Test
    fun `scenario 3 - empty neighborhood cleans cleanly without dangling dash or pipe`() {
        val leaseStart = RiyadhDate(2026, 1, 15).toStartOfDayMillis()
        val prop = sampleProperty(name = "مجمع الواحة", district = "", location = "الرياض")
        val unit = sampleUnit(unitNumber = "12")
        val tenant = TenantEntity(
            id = 102L,
            fullName = "سعد الشمري",
            primaryPhone = "0504443322",
            unitId = unit.id,
            propertyId = prop.id,
            leaseStartMillis = leaseStart,
            leaseEndMillis = leaseStart + 86_400_000L * 30,
            rentAmount = 2500.0
        )

        val option = ContactExportEngine.resolveTenantContexts(
            tenant = tenant,
            properties = listOf(prop),
            units = listOf(unit),
            paymentSchedules = emptyList(),
            currencySymbol = "ر.س"
        ).defaultSelectedOption

        val tpl = defaultTemplate().copy(companyPattern = "{building_name} - {neighborhood}")
        assertEquals("مجمع الواحة", ContactExportEngine.renderTemplate(tpl, option).company)
    }

    @Test
    fun `scenario 4 - tenant without formal contract and with personUnitRole only omits contract fields and flags hasFormalContract false`() {
        val prop = sampleProperty()
        val unit = sampleUnit()
        val tenant = TenantEntity(
            id = 103L,
            fullName = "ناصر العتيبي",
            primaryPhone = "0507778899",
            unitId = unit.id,
            propertyId = prop.id,
            leaseStartMillis = 0L,
            leaseEndMillis = 0L,
            rentAmount = 0.0,
            ejarContractNumber = "",
            createdAt = RiyadhDate(2026, 5, 1).toStartOfDayMillis()
        )
        val role = PersonUnitRoleEntity(
            id = 1L,
            tenantId = tenant.id,
            unitId = unit.id,
            role = UnitPersonRole.PAYMENT_MANAGER.name,
            personName = "ناصر العتيبي"
        )

        val resolution = ContactExportEngine.resolveTenantContexts(
            tenant = tenant,
            properties = listOf(prop),
            units = listOf(unit),
            paymentSchedules = emptyList(),
            personUnitRoles = listOf(role),
            currencySymbol = "ر.س"
        )
        val option = resolution.defaultSelectedOption
        assertFalse(option.hasFormalContract)
        assertFalse(option.hasMissingStartDate)
        assertEquals("", option.rentAmount)
        assertEquals("", option.startDateShort)
        assertEquals(1, resolution.personRolesCount)

        val rendered = ContactExportEngine.renderTemplate(defaultTemplate(), option)
        assertEquals("ناصر العتيبي - 101", rendered.name)
        assertEquals("", rendered.notes)
    }

    @Test
    fun `scenario 5 - formal contract without start date keeps start_date_short empty and never falls back to createdAt or today`() {
        val prop = sampleProperty()
        val unit = sampleUnit()
        val tenant = TenantEntity(
            id = 104L,
            fullName = "فهد السبيعي",
            primaryPhone = "0502221111",
            unitId = unit.id,
            propertyId = prop.id,
            leaseStartMillis = 0L,
            leaseEndMillis = RiyadhDate(2027, 1, 1).toStartOfDayMillis(),
            rentAmount = 3000.0,
            ejarContractNumber = "EJ-4455",
            createdAt = RiyadhDate(2025, 12, 1).toStartOfDayMillis()
        )
        val scheduleWithMissingStart = PaymentScheduleEntity(
            id = 5L,
            scheduleKey = "SCH-5",
            tenantId = tenant.id,
            propertyId = prop.id,
            unitId = unit.id,
            leaseStartMillis = 0L,
            leaseEndMillis = RiyadhDate(2027, 1, 1).toStartOfDayMillis(),
            baseAmountHalalas = 300_000L,
            anchorDayOfMonth = 1,
            totalScheduledHalalas = 3_600_000L
        )

        val option = ContactExportEngine.resolveTenantContexts(
            tenant = tenant,
            properties = listOf(prop),
            units = listOf(unit),
            paymentSchedules = listOf(scheduleWithMissingStart),
            currencySymbol = "ر.س"
        ).defaultSelectedOption

        assertTrue(option.hasFormalContract)
        assertTrue(option.hasMissingStartDate)
        assertEquals("", option.startDateShort)

        val rendered = ContactExportEngine.renderTemplate(defaultTemplate(), option)
        val expectedRent = Formatters.formatAmount(3000.0, "ر.س")
        assertEquals("الإيجار: $expectedRent", rendered.notes)
    }

    @Test
    fun `scenario 6 - missing phone keeps phone empty flags hasMissingPhone and omits PHONE extras from Intent`() {
        val prop = sampleProperty()
        val unit = sampleUnit()
        val tenant = TenantEntity(
            id = 105L,
            fullName = "طارق الغامدي",
            primaryPhone = "",
            secondaryPhone = "",
            unitId = unit.id,
            propertyId = prop.id,
            leaseStartMillis = RiyadhDate(2026, 4, 1).toStartOfDayMillis(),
            leaseEndMillis = RiyadhDate(2027, 4, 1).toStartOfDayMillis(),
            rentAmount = 2800.0
        )

        val option = ContactExportEngine.resolveTenantContexts(
            tenant = tenant,
            properties = listOf(prop),
            units = listOf(unit),
            paymentSchedules = emptyList(),
            currencySymbol = "ر.س"
        ).defaultSelectedOption

        assertTrue(option.hasMissingPhone)
        val rendered = ContactExportEngine.renderTemplate(defaultTemplate(), option)
        assertEquals("", rendered.phone)

        val intent = ContactExportIntentBuilder.buildInsertContactIntent(rendered)
        assertFalse(intent.hasExtra(ContactsContract.Intents.Insert.PHONE))
        assertFalse(intent.hasExtra(ContactsContract.Intents.Insert.PHONE_TYPE))
    }

    @Test
    fun `scenario 7 - phone formats with plus spaces and hyphens are preserved verbatim`() {
        val formats = listOf("+966 50 123 4567", "055-123-4567", "0501234567")
        val prop = sampleProperty()
        val unit = sampleUnit()

        formats.forEachIndexed { idx, rawPhone ->
            val tenant = TenantEntity(
                id = 200L + idx,
                fullName = "مستأجر $idx",
                primaryPhone = rawPhone,
                unitId = unit.id,
                propertyId = prop.id,
                leaseStartMillis = RiyadhDate(2026, 2, 1).toStartOfDayMillis(),
                leaseEndMillis = RiyadhDate(2027, 2, 1).toStartOfDayMillis(),
                rentAmount = 2000.0
            )
            val option = ContactExportEngine.resolveTenantContexts(
                tenant = tenant,
                properties = listOf(prop),
                units = listOf(unit),
                paymentSchedules = emptyList(),
                currencySymbol = "ر.س"
            ).defaultSelectedOption
            val rendered = ContactExportEngine.renderTemplate(defaultTemplate(), option)
            assertEquals(rawPhone, rendered.phone)
        }
    }

    @Test
    fun `scenario 8 - multi-line notes preserves static lines and removes empty variable lines`() {
        val option = ContactExportEngine.resolveTenantContexts(
            tenant = TenantEntity(
                id = 106L,
                fullName = "عمر الزهراني",
                primaryPhone = "0509990000",
                unitId = null,
                propertyId = null,
                leaseStartMillis = 0L,
                leaseEndMillis = 0L,
                rentAmount = 0.0
            ),
            properties = emptyList(),
            units = emptyList(),
            paymentSchedules = emptyList(),
            currencySymbol = "ر.س"
        ).defaultSelectedOption

        val tpl = defaultTemplate().copy(
            notesPattern = "عميل عقار بلس\nالمبنى: {building_name}\nالإيجار: {rent_amount}\nملاحظة ثابتة"
        )
        val rendered = ContactExportEngine.renderTemplate(tpl, option)
        assertEquals("عميل عقار بلس\nملاحظة ثابتة", rendered.notes)
    }

    @Test
    fun `scenario 9 - multiple adjacent empty variables between separators collapse cleanly`() {
        val option = ContactExportEngine.resolveTenantContexts(
            tenant = TenantEntity(
                id = 107L,
                fullName = "ماجد الشهري",
                primaryPhone = "0501112222",
                unitId = null,
                propertyId = null,
                leaseStartMillis = 0L,
                leaseEndMillis = 0L,
                rentAmount = 0.0
            ),
            properties = emptyList(),
            units = emptyList(),
            paymentSchedules = emptyList(),
            currencySymbol = "ر.س"
        ).defaultSelectedOption

        val tpl = defaultTemplate().copy(
            namePattern = "{tenant_name} - {building_name} | {neighborhood} - {unit_no}",
            companyPattern = "{building_name} - {neighborhood} | {rent_amount}"
        )
        val rendered = ContactExportEngine.renderTemplate(tpl, option)
        assertEquals("ماجد الشهري", rendered.name)
        assertEquals("", rendered.company)
    }

    @Test
    fun `scenario 10 - template CRUD create edit duplicate delete and block default delete`() = runBlocking {
        repository.seedDefaultContactExportTemplateIfEmpty("ar")
        val initial = repository.getContactExportTemplatesOnce()
        assertEquals(1, initial.size)
        val seededDefault = initial.first()
        assertTrue(seededDefault.isDefault)

        // Attempt to delete default must be blocked
        val blockedResult = repository.deleteContactExportTemplate(seededDefault.id)
        assertEquals(ContactExportTemplateDeleteResult.CannotDeleteDefault, blockedResult)
        assertEquals(1, repository.getContactExportTemplatesOnce().size)

        // Create custom template
        val customId = repository.saveContactExportTemplate(
            ContactExportTemplateEntity(
                name = "قالب المكتب",
                namePattern = "{tenant_name} | {unit_no}",
                companyPattern = "{building_name}",
                notesPattern = "{rent_amount}",
                phonePattern = "{phone}",
                isDefault = false
            )
        )
        assertTrue(customId > 0L)

        // Edit custom template
        val created = repository.getContactExportTemplatesOnce().first { it.id == customId }
        repository.saveContactExportTemplate(created.copy(name = "قالب المكتب المحدث"))
        val edited = repository.getContactExportTemplatesOnce().first { it.id == customId }
        assertEquals("قالب المكتب المحدث", edited.name)
        assertFalse(edited.isDefault)

        // Duplicate custom template
        val dupId = repository.duplicateContactExportTemplate(edited, "ar")
        assertTrue(dupId > 0L && dupId != customId)
        val allAfterDup = repository.getContactExportTemplatesOnce()
        assertEquals(3, allAfterDup.size)
        val duplicated = allAfterDup.first { it.id == dupId }
        assertFalse(duplicated.isDefault)
        assertTrue(duplicated.name.contains("قالب المكتب المحدث"))

        // Delete non-default templates succeeds cleanly
        assertEquals(ContactExportTemplateDeleteResult.Deleted, repository.deleteContactExportTemplate(dupId))
        assertEquals(ContactExportTemplateDeleteResult.Deleted, repository.deleteContactExportTemplate(customId))
        assertEquals(1, repository.getContactExportTemplatesOnce().size)
    }

    @Test
    fun `scenario 11 - changing default template enforces strictly single default across all templates`() = runBlocking {
        val id1 = repository.saveContactExportTemplate(
            ContactExportTemplateEntity(
                name = "نموذج 1",
                namePattern = "{tenant_name}",
                companyPattern = "{building_name}",
                notesPattern = "{rent_amount}",
                phonePattern = "{phone}",
                isDefault = true
            )
        )
        val id2 = repository.saveContactExportTemplate(
            ContactExportTemplateEntity(
                name = "نموذج 2",
                namePattern = "{tenant_name} - {unit_no}",
                companyPattern = "{neighborhood}",
                notesPattern = "{start_date_short}",
                phonePattern = "{phone}",
                isDefault = false
            )
        )
        val id3 = repository.saveContactExportTemplate(
            ContactExportTemplateEntity(
                name = "نموذج 3",
                namePattern = "{unit_no} - {tenant_name}",
                companyPattern = "{building_name}",
                notesPattern = "",
                phonePattern = "{phone}",
                isDefault = true
            )
        )

        val afterInserts = repository.getContactExportTemplatesOnce()
        assertEquals(1, afterInserts.count { it.isDefault })
        assertTrue(afterInserts.first { it.id == id3 }.isDefault)

        assertTrue(repository.setDefaultContactExportTemplate(id2))
        val afterSwitch = repository.getContactExportTemplatesOnce()
        assertEquals(1, afterSwitch.count { it.isDefault })
        assertTrue(afterSwitch.first { it.id == id2 }.isDefault)
        assertFalse(afterSwitch.first { it.id == id1 }.isDefault)
        assertFalse(afterSwitch.first { it.id == id3 }.isDefault)
    }

    @Test
    fun `scenario 12 - room close reopen persistence and BackupManager json roundtrip preserve contact export templates`() = runBlocking {
        val dbName = "contact_export_persist_${System.nanoTime()}.db"
        try {
            val diskDb1 = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
                .allowMainThreadQueries()
                .build()
            val repo1 = PropertyRepository(context, diskDb1, SettingsDataStore(context))
            repo1.saveContactExportTemplate(
                ContactExportTemplateEntity(
                    name = "قالب محفوظ",
                    namePattern = "{tenant_name} - {unit_no}",
                    companyPattern = "{building_name} | {neighborhood}",
                    notesPattern = "الإيجار: {rent_amount}\nالبداية: {start_date_short}",
                    phonePattern = "{phone}",
                    isDefault = true
                )
            )
            val savedTemplates = repo1.getContactExportTemplatesOnce()
            assertEquals(1, savedTemplates.size)
            diskDb1.close()

            // Reopen DB from disk and verify persistence
            val diskDb2 = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
                .allowMainThreadQueries()
                .build()
            val reopened = diskDb2.contactExportTemplateDao().getAllTemplatesOnce()
            assertEquals(1, reopened.size)
            assertEquals("قالب محفوظ", reopened.first().name)
            assertTrue(reopened.first().isDefault)
            diskDb2.close()

            // Verify BackupManager JSON roundtrip and restore
            val snapshot = BackupSnapshot(
                exportedAtMillis = 1_750_000_000_000L,
                settings = CompanySettings(),
                properties = emptyList(),
                units = emptyList(),
                tenants = emptyList(),
                customSchedules = emptyList(),
                payments = emptyList(),
                expenses = emptyList(),
                marketingOffers = emptyList(),
                marketingLeads = emptyList(),
                tasks = emptyList(),
                communicationTemplates = emptyList(),
                userAccounts = emptyList(),
                contactExportTemplates = reopened
            )
            val json = BackupManager.encodeToJson(snapshot)
            val decoded = BackupManager.decodeFromJson(json)
            assertEquals(1, decoded.contactExportTemplates.size)
            assertEquals("قالب محفوظ", decoded.contactExportTemplates.first().name)
            assertEquals("{building_name} | {neighborhood}", decoded.contactExportTemplates.first().companyPattern)
            assertTrue(decoded.contactExportTemplates.first().isDefault)

            repository.restoreBackupSnapshot(decoded)
            val restored = repository.getContactExportTemplatesOnce()
            assertEquals(1, restored.size)
            assertEquals("قالب محفوظ", restored.first().name)
        } finally {
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun `scenario 13 - ContactExportIntentBuilder builds valid ACTION_INSERT contact intent with all extras`() {
        val option = ContactExportEngine.resolveTenantContexts(
            tenant = TenantEntity(
                id = 108L,
                fullName = "يوسف المري",
                primaryPhone = "0508887766",
                unitId = 10L,
                propertyId = 1L,
                leaseStartMillis = RiyadhDate(2026, 6, 1).toStartOfDayMillis(),
                leaseEndMillis = RiyadhDate(2027, 6, 1).toStartOfDayMillis(),
                rentAmount = 3200.0
            ),
            properties = listOf(sampleProperty()),
            units = listOf(sampleUnit(unitNumber = "302")),
            paymentSchedules = emptyList(),
            currencySymbol = "ر.س"
        ).defaultSelectedOption

        val rendered = ContactExportEngine.renderTemplate(defaultTemplate(), option)
        val intent = ContactExportIntentBuilder.buildInsertContactIntent(rendered)

        assertEquals(ContactsContract.Intents.Insert.ACTION, intent.action)
        assertEquals(ContactsContract.Contacts.CONTENT_URI, intent.data)
        assertEquals(ContactsContract.Contacts.CONTENT_TYPE, intent.type)
        assertEquals("يوسف المري - 302", intent.getStringExtra(ContactsContract.Intents.Insert.NAME))
        assertEquals("برج النخيل - الملقا", intent.getStringExtra(ContactsContract.Intents.Insert.COMPANY))
        assertEquals("0508887766", intent.getStringExtra(ContactsContract.Intents.Insert.PHONE))
        assertEquals(
            ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE,
            intent.getIntExtra(ContactsContract.Intents.Insert.PHONE_TYPE, -1)
        )
        assertEquals(rendered.notes, intent.getStringExtra(ContactsContract.Intents.Insert.NOTES))
    }

    @Test
    fun `scenario 14a - preview and export are strictly read-only and UI multi-unit selector and template switch update preview live`() {
        val prop = sampleProperty(id = 1L, name = "برج الأفق", district = "الياسمين")
        val unit1 = sampleUnit(id = 10L, propertyId = 1L, unitNumber = "101", rentAmount = 3500.0)
        val unit2 = sampleUnit(id = 11L, propertyId = 1L, unitNumber = "202", rentAmount = 4500.0)
        val leaseStart = RiyadhDate(2026, 3, 9).toStartOfDayMillis()
        val leaseEnd = RiyadhDate(2027, 3, 9).toStartOfDayMillis()
        val tenant = TenantEntity(
            id = 500L,
            fullName = "وليد القحطاني",
            primaryPhone = "0505556677",
            unitId = unit1.id,
            propertyId = prop.id,
            linkedUnitIdsJoined = "10,11",
            leaseStartMillis = leaseStart,
            leaseEndMillis = leaseEnd,
            rentAmount = 3500.0
        )
        val tplDefault = defaultTemplate()
        val tplAlt = ContactExportTemplateEntity(
            id = 2L,
            name = "قالب مختصر",
            namePattern = "{unit_no} | {tenant_name}",
            companyPattern = "{neighborhood}",
            notesPattern = "بداية: {start_date_short}",
            phonePattern = "{phone}",
            isDefault = false
        )

        var capturedIntent: Intent? = null
        val uiState = MainUiState(
            isReady = true,
            isUnlocked = true,
            settings = CompanySettings(languageCode = "ar", currencySymbol = "ر.س"),
            properties = listOf(prop),
            units = listOf(unit1, unit2),
            tenants = listOf(tenant),
            contactExportTemplates = listOf(tplDefault, tplAlt)
        )

        composeTestRule.setContent {
            EmeraldEstateTheme {
                TenantDetailScreen(
                    tenantId = tenant.id,
                    uiState = uiState,
                    onCopyDocumentUri = { _, _, _ -> },
                    onUpdateTenant = {},
                    onEditTenant = {},
                    onRenewContract = { _, _, _ -> },
                    onVacateUnitWithReason = { _, _, _ -> },
                    onDeleteTenant = {},
                    onMarkPaymentPaid = {},
                    onExportSingleReceiptPdf = { _, _ -> },
                    onAddPaymentForTenant = {},
                    onBack = {},
                    onLaunchContactInsertIntent = { intent ->
                        capturedIntent = intent
                        true
                    }
                )
            }
        }
        composeTestRule.waitForIdle()

        // Navigate to Actions section -> open Export to Contacts sheet
        composeTestRule.onNodeWithTag("tenant_section_ACTIONS").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("tenant_export_to_contacts_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        // Verify multi-unit selector shown + initial default template rendered
        composeTestRule.onNodeWithTag("contact_export_context_selector").assertIsDisplayed()
        composeTestRule.onNodeWithTag("contact_export_preview_name").assertTextContains("وليد القحطاني - 101")
        composeTestRule.onNodeWithTag("contact_export_preview_company").assertTextContains("برج الأفق - الياسمين")

        // Switch template live and check updated preview
        composeTestRule.onNodeWithTag("contact_export_template_chip_2").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("contact_export_preview_name").assertTextContains("101 | وليد القحطاني")
        composeTestRule.onNodeWithTag("contact_export_preview_company").assertTextContains("الياسمين")
        composeTestRule.onNodeWithTag("contact_export_preview_notes").assertTextContains("بداية: 26-03-09")

        // Launch Android Contacts Intent
        composeTestRule.onNodeWithTag("open_android_contacts_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        assertEquals(ContactsContract.Intents.Insert.ACTION, capturedIntent?.action)
        assertEquals("101 | وليد القحطاني", capturedIntent?.getStringExtra(ContactsContract.Intents.Insert.NAME))
        assertEquals("الياسمين", capturedIntent?.getStringExtra(ContactsContract.Intents.Insert.COMPANY))
        assertEquals("0505556677", capturedIntent?.getStringExtra(ContactsContract.Intents.Insert.PHONE))

        // Verify read-only safety: no DB rows mutated by preview or export launch
        runBlocking {
            assertTrue(db.tenantDao().getAllTenantsOnce().isEmpty())
            assertTrue(db.paymentScheduleDao().getAllSchedulesOnce().isEmpty())
        }
    }

    @Test
    fun `scenario 14b - templates screen renders dedicated Contact Export Templates section`() {
        val tplDefault = defaultTemplate()
        val tplCustom = ContactExportTemplateEntity(
            id = 2L,
            name = "قالب مخصص",
            namePattern = "{tenant_name}",
            companyPattern = "{building_name}",
            notesPattern = "{rent_amount}",
            phonePattern = "{phone}",
            isDefault = false
        )
        val uiState = MainUiState(
            isReady = true,
            isUnlocked = true,
            settings = CompanySettings(languageCode = "ar", currencySymbol = "ر.س"),
            contactExportTemplates = listOf(tplDefault, tplCustom)
        )

        composeTestRule.setContent {
            EmeraldEstateTheme {
                CommunicationTemplatesScreen(
                    uiState = uiState,
                    onSaveTemplate = {},
                    onDeleteTemplate = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("contact_export_templates_section").assertIsDisplayed()
        composeTestRule.onNodeWithTag("contact_export_template_card_1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("contact_export_template_card_2").assertIsDisplayed()
    }

    @Test
    fun `scenario 14c - template editor inserts variable and separator chips and warns on unknown placeholder`() {
        var savedTemplate: ContactExportTemplateEntity? = null
        val sampleCtx = ContactExportEngine.sampleContext("ar", "ر.س")

        composeTestRule.setContent {
            EmeraldEstateTheme {
                ContactExportTemplateEditorSheet(
                    existing = null,
                    previewContext = sampleCtx,
                    onDismiss = {},
                    onSave = { savedTemplate = it }
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("contact_tpl_name_input").performScrollTo().performTextInput("قالب التحقق")
        composeTestRule.onNodeWithTag("contact_tpl_pattern_name").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("contact_tpl_pattern_name").performTextClearance()
        composeTestRule.onNodeWithTag("var_chip_tenant_name").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("format_chip_pipe").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("var_chip_unit_no").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("contact_export_preview_name").performScrollTo().assertTextContains("أحمد الحربي | 101")

        composeTestRule.onNodeWithTag("contact_tpl_pattern_company").performScrollTo().performTextInput(" {unknown_var}")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("contact_tpl_unknown_var_warning").performScrollTo().assertIsDisplayed()

        composeTestRule.onNodeWithTag("contact_tpl_save_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals("قالب التحقق", savedTemplate?.name)
        assertEquals("{tenant_name} | {unit_no}", savedTemplate?.namePattern)
    }

    @Test
    fun `scenario 14d - delete confirmation dialog deletes custom template and blocks default template`() {
        val tplDefault = defaultTemplate()
        val tplCustom = ContactExportTemplateEntity(
            id = 2L,
            name = "قالب مخصص",
            namePattern = "{tenant_name}",
            companyPattern = "{building_name}",
            notesPattern = "{rent_amount}",
            phonePattern = "{phone}",
            isDefault = false
        )
        val targetToDelete = androidx.compose.runtime.mutableStateOf(tplCustom)
        var deletedConfirmed = false

        composeTestRule.setContent {
            EmeraldEstateTheme {
                ContactTemplateDeleteDialog(
                    template = targetToDelete.value,
                    onDismiss = {},
                    onConfirmDelete = { deletedConfirmed = true }
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("contact_tpl_confirm_delete_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("contact_tpl_confirm_delete_button").performClick()
        composeTestRule.waitForIdle()
        assertTrue(deletedConfirmed)

        composeTestRule.runOnIdle {
            targetToDelete.value = tplDefault
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("contact_tpl_default_delete_blocked_dialog").assertIsDisplayed()
    }
}
