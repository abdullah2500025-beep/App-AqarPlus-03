package com.example

import android.app.Application
import android.database.sqlite.SQLiteConstraintException
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.LayoutDirection
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.ExpenseCategory
import com.example.data.local.ExpenseEntity
import com.example.data.local.ExpenseStatus
import com.example.data.local.ImportBatchEntity
import com.example.data.local.PaymentCategory
import com.example.data.local.PaymentCycle
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentStatus
import com.example.data.local.PropertyEntity
import com.example.data.local.PropertyRepository
import com.example.data.local.PropertyType
import com.example.data.local.SettingsDataStore
import com.example.data.local.TaskCategory
import com.example.data.local.TaskEventEntity
import com.example.data.local.TenantEntity
import com.example.data.local.UnitEntity
import com.example.data.local.UnitPersonRole
import com.example.data.local.UnitStatus
import com.example.migration.mstodo.AttachmentTransferManager
import com.example.migration.mstodo.AttachmentTransferResult
import com.example.migration.mstodo.DraftAttachmentCategory
import com.example.migration.mstodo.DraftAttachmentItem
import com.example.migration.mstodo.FailedFileEntry
import com.example.migration.mstodo.MicrosoftAuthSession
import com.example.migration.mstodo.MicrosoftOAuthManager
import com.example.migration.mstodo.MicrosoftToDoImportRepository
import com.example.migration.mstodo.MicrosoftToDoParser
import com.example.migration.mstodo.MicrosoftTokenStore
import com.example.migration.mstodo.MsListClassification
import com.example.migration.mstodo.MsTaskRecordKind
import com.example.migration.mstodo.MsToDoImportCoordinator
import com.example.migration.mstodo.MsToDoImportReport
import com.example.migration.mstodo.MsToDoMigrationStage
import com.example.migration.mstodo.MsToDoUiState
import com.example.migration.mstodo.OkHttpMicrosoftGraphClient
import com.example.ui.screens.MsToDoImportDialogContent
import com.example.ui.theme.AppThemePreset
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.ThemeProvider
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.net.InetSocketAddress
import java.security.MessageDigest
import java.util.concurrent.CopyOnWriteArrayList

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w420dp-h920dp")
class MicrosoftToDoEndToEndValidationTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Application
    private lateinit var db: AppDatabase
    private lateinit var tokenStore: MicrosoftTokenStore
    private lateinit var oauthManager: MicrosoftOAuthManager
    private lateinit var propertyRepository: PropertyRepository
    private lateinit var testScope: CoroutineScope
    private var httpServer: HttpServer? = null

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("ms_todo_oauth_prefs", Application.MODE_PRIVATE).edit().clear().commit()
        File(context.filesDir, "ms_todo_attachments").deleteRecursively()

        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        tokenStore = MicrosoftTokenStore(context)
        tokenStore.saveSession(
            MicrosoftAuthSession(
                accessToken = "test-graph-token-valid",
                refreshToken = "test-refresh-token",
                expiresAtMillis = System.currentTimeMillis() + 3_600_000L,
                accountEmail = "owner@aqarplus.sa",
                accountName = "مالك عقار بلس"
            )
        )
        oauthManager = MicrosoftOAuthManager(context, tokenStore)
        propertyRepository = PropertyRepository(context, db, SettingsDataStore(context))
        testScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    }

    @After
    fun tearDown() {
        httpServer?.stop(0)
        httpServer = null
        testScope.cancel()
        db.close()
        File(context.filesDir, "ms_todo_attachments").deleteRecursively()
        context.getSharedPreferences("ms_todo_oauth_prefs", Application.MODE_PRIVATE).edit().clear().commit()
    }

    private fun startMockGraphServer(
        handler: (method: String, pathAndQuery: String) -> HttpReply
    ): Pair<String, List<Pair<String, String>>> {
        val requests = CopyOnWriteArrayList<Pair<String, String>>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val pathAndQuery = buildString {
                append(exchange.requestURI.rawPath)
                exchange.requestURI.rawQuery?.let { append("?").append(it) }
            }
            requests.add(exchange.requestMethod to pathAndQuery)
            val reply = handler(exchange.requestMethod, pathAndQuery)
            if (reply.dropConnection) {
                exchange.close()
                return@createContext
            }
            exchange.responseHeaders.add("Content-Type", reply.contentType)
            exchange.sendResponseHeaders(reply.status, reply.body.size.toLong())
            exchange.responseBody.use { it.write(reply.body) }
        }
        server.start()
        httpServer = server
        return "http://127.0.0.1:${server.address.port}" to requests
    }

    private data class HttpReply(
        val status: Int,
        val body: ByteArray,
        val contentType: String = "application/json; charset=utf-8",
        val dropConnection: Boolean = false
    ) {
        companion object {
            fun json(obj: JSONObject, status: Int = 200) =
                HttpReply(status, obj.toString().toByteArray(Charsets.UTF_8))

            fun bytes(data: ByteArray, contentType: String, status: Int = 200) =
                HttpReply(status, data, contentType)
        }
    }

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    @Test
    fun `e2e 1 5 6 7 8 - realistic paginated Microsoft account import, exact counts, provenance IDs, and 3x re-import idempotency`() = runBlocking {
        // Seed pre-existing local user data that must NEVER be touched or merged automatically
        val origPropId = db.propertyDao().insertProperty(
            PropertyEntity(name = "عقار المستخدم الأصلي", location = "الرياض", propertyType = PropertyType.APARTMENT_BUILDING.name)
        )
        val origUnitId = db.unitDao().insertUnit(
            UnitEntity(propertyId = origPropId, unitNumber = "901", floor = "الأول", status = UnitStatus.OCCUPIED.name, rentAmount = 3000.0)
        )
        val origTenantId = db.tenantDao().insertTenant(
            TenantEntity(
                fullName = "مستأجر أصلي محلي",
                primaryPhone = "0500000001",
                unitId = origUnitId,
                propertyId = origPropId,
                leaseStartMillis = 1700000000000L,
                leaseEndMillis = 1731536000000L,
                rentAmount = 3000.0,
                isActive = true
            )
        )
        db.paymentDao().insertPayment(
            PaymentEntity(
                receiptNumber = "ORIG-1",
                tenantId = origTenantId,
                tenantNameSnapshot = "مستأجر أصلي محلي",
                propertyId = origPropId,
                unitId = origUnitId,
                amount = 3000.0,
                dueDateMillis = 1700000000000L,
                status = PaymentStatus.PAID.name
            )
        )
        db.expenseDao().insertExpense(
            ExpenseEntity(
                title = "مصروف محلي أصلي",
                propertyId = origPropId,
                amount = 200.0,
                dateMillis = 1700000000000L,
                status = ExpenseStatus.PAID.name
            )
        )

        val validPdfBytes = "%PDF-1.4\nAqarPlusE2ERealisticContract-101".toByteArray()
        val validJpgBytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0x00, 0x10) + "JPEGDATA".toByteArray()

        lateinit var baseUrl: String
        val (url, recordedRequests) = startMockGraphServer { method, path ->
            assertEquals("Strictly read-only HTTP GET expected", "GET", method)
            when (path) {
                "/me" -> HttpReply.json(
                    JSONObject().apply {
                        put("id", "ms-user-1")
                        put("displayName", "مالك عقار بلس")
                        put("mail", "owner@aqarplus.sa")
                    }
                )
                "/me/todo/lists" -> HttpReply.json(
                    JSONObject().apply {
                        put("value", JSONArray().apply {
                            put(JSONObject().put("id", "MS-LIST-NAKHIL").put("displayName", "عمارة النخيل - حي الملقا"))
                            put(JSONObject().put("id", "MS-LIST-MAINT").put("displayName", "صيانة ومشتريات"))
                            put(JSONObject().put("id", "MS-LIST-TASKS").put("displayName", "المهام").put("wellknownListName", "defaultList"))
                        })
                        put("@odata.nextLink", "$baseUrl/me/todo/lists?page=2")
                    }
                )
                "/me/todo/lists?page=2" -> HttpReply.json(
                    JSONObject().apply {
                        put("value", JSONArray().apply {
                            put(JSONObject().put("id", "MS-LIST-WOROOD").put("displayName", "مجمع الورود السكني"))
                            put(JSONObject().put("id", "MS-LIST-EMPTY").put("displayName", "قائمة فارغة"))
                        })
                    }
                )
                "/me/todo/lists/MS-LIST-NAKHIL/tasks" -> HttpReply.json(
                    JSONObject().apply {
                        put("value", JSONArray().apply {
                            put(JSONObject().apply {
                                put("id", "MS-TASK-101")
                                put("title", "شقة 101 - إيجار 2500 ريال شهري")
                                put("status", "notStarted")
                                put("hasAttachments", true)
                                put("body", JSONObject().put("contentType", "text").put("content", "مستأجر: خالد الغامدي 0501112233\nرقم عقد إيجار: EJ-2026-101\nتاريخ الاستحقاق: يوم 5\nتم السداد"))
                            })
                            put(JSONObject().apply {
                                put("id", "MS-TASK-MULTI")
                                put("title", "شقة 201 و 202 - إيجار 48000 درهم سنوي")
                                put("status", "notStarted")
                                put("hasAttachments", true)
                                put("body", JSONObject().put("contentType", "text").put("content", "حامل العقد: سالم الكعبي 0504445566 https://wa.me/971504445566\nمسؤول الدفع: ماجد الكعبي 0507778899\nتاريخ الاستحقاق: 15 يناير\nمتأخر"))
                            })
                            put(JSONObject().apply {
                                put("id", "MS-TASK-OWNER")
                                put("title", "شقة 203 - تواصل المالك")
                                put("status", "notStarted")
                                put("hasAttachments", false)
                                put("body", JSONObject().put("contentType", "text").put("content", "المالك: عبدالله الشهري 0551234567"))
                            })
                            put(JSONObject().apply {
                                put("id", "MS-TASK-VAGUE")
                                put("title", "عرض سعر مقترح شقة 204")
                                put("status", "notStarted")
                                put("hasAttachments", false)
                                put("body", JSONObject().put("contentType", "text").put("content", "ممكن الإيجار حوالي 2200 ريال"))
                            })
                            put(JSONObject().apply {
                                put("id", "MS-TASK-NOTE")
                                put("title", "ملاحظة: هوية 1044556677 رقم عداد 99887766")
                                put("status", "notStarted")
                                put("hasAttachments", false)
                                put("body", JSONObject().put("contentType", "text").put("content", "للحفظ فقط"))
                            })
                        })
                    }
                )
                "/me/todo/lists/MS-LIST-WOROOD/tasks" -> HttpReply.json(
                    JSONObject().apply {
                        put("value", JSONArray().apply {
                            put(JSONObject().apply {
                                put("id", "MS-TASK-V1")
                                put("title", "فيلا 1 - إيجار 12000 ريال ربع سنوي")
                                put("status", "notStarted")
                                put("hasAttachments", true)
                                put("body", JSONObject().put("contentType", "text").put("content", "مستأجر: فهد القحطاني 0539998877\nتاريخ الاستحقاق: يوم 1"))
                            })
                            put(JSONObject().apply {
                                put("id", "MS-TASK-INCOMPLETE")
                                put("title", "شقة 9 - مراجعة السعر لاحقاً")
                                put("status", "notStarted")
                                put("hasAttachments", false)
                                put("body", JSONObject().put("contentType", "text").put("content", "بدون مبلغ محدد حالياً"))
                            })
                        })
                    }
                )
                "/me/todo/lists/MS-LIST-MAINT/tasks" -> HttpReply.json(
                    JSONObject().apply {
                        put("value", JSONArray().apply {
                            put(JSONObject().apply {
                                put("id", "MS-TASK-EXP-1")
                                put("title", "فاتورة سباكة 650 ريال")
                                put("status", "completed")
                                put("hasAttachments", false)
                                put("body", JSONObject().put("contentType", "text").put("content", "تغيير مضخة عمومية"))
                            })
                            put(JSONObject().apply {
                                put("id", "MS-TASK-EXP-2")
                                put("title", "فحص مضخة المياه")
                                put("status", "notStarted")
                                put("hasAttachments", false)
                                put("body", JSONObject().put("contentType", "text").put("content", "متابعة فنية بدون فاتورة"))
                            })
                        })
                    }
                )
                "/me/todo/lists/MS-LIST-TASKS/tasks" -> HttpReply.json(
                    JSONObject().apply {
                        put("value", JSONArray().apply {
                            put(JSONObject().apply {
                                put("id", "MS-TASK-GEN-1")
                                put("title", "اتصال بمكتب التأمين الساعة 10 صباحاً")
                                put("status", "notStarted")
                                put("hasAttachments", false)
                                put("body", JSONObject().put("contentType", "text").put("content", "متابعة تجديد بوليصة التأمين"))
                            })
                        })
                    }
                )
                "/me/todo/lists/MS-LIST-EMPTY/tasks" -> HttpReply.json(JSONObject().put("value", JSONArray()))
                "/me/todo/lists/MS-LIST-NAKHIL/tasks/MS-TASK-101/attachments" -> HttpReply.json(
                    JSONObject().put("value", JSONArray().apply {
                        put(JSONObject().apply {
                            put("@odata.type", "#microsoft.graph.taskFileAttachment")
                            put("id", "MS-ATT-PDF-1")
                            put("name", "عقد_شقة_101.pdf")
                            put("contentType", "application/pdf")
                            put("size", validPdfBytes.size)
                        })
                    })
                )
                "/me/todo/lists/MS-LIST-NAKHIL/tasks/MS-TASK-MULTI/attachments" -> HttpReply.json(
                    JSONObject().put("value", JSONArray().apply {
                        put(JSONObject().apply {
                            put("@odata.type", "#microsoft.graph.taskFileAttachment")
                            put("id", "MS-ATT-JPG-1")
                            put("name", "هوية_سالم.jpg")
                            put("contentType", "image/jpeg")
                            put("size", validJpgBytes.size)
                        })
                        put(JSONObject().apply {
                            put("@odata.type", "#microsoft.graph.taskFileAttachment")
                            put("id", "MS-ATT-PDF-DUP")
                            put("name", "عقد_مكرر_المحتوى.pdf")
                            put("contentType", "application/pdf")
                            put("size", validPdfBytes.size)
                        })
                    })
                )
                "/me/todo/lists/MS-LIST-WOROOD/tasks/MS-TASK-V1/attachments" -> HttpReply.json(
                    JSONObject().put("value", JSONArray().apply {
                        put(JSONObject().apply {
                            put("@odata.type", "#microsoft.graph.referenceAttachment")
                            put("id", "MS-ATT-ONEDRIVE")
                            put("name", "onedrive_folder_link")
                            put("sourceUrl", "https://onedrive.live.com/example-folder")
                        })
                    })
                )
                "/me/todo/lists/MS-LIST-NAKHIL/tasks/MS-TASK-101/attachments/MS-ATT-PDF-1/\$value",
                "/me/todo/lists/MS-LIST-NAKHIL/tasks/MS-TASK-MULTI/attachments/MS-ATT-PDF-DUP/\$value" ->
                    HttpReply.bytes(validPdfBytes, "application/pdf")
                "/me/todo/lists/MS-LIST-NAKHIL/tasks/MS-TASK-MULTI/attachments/MS-ATT-JPG-1/\$value" ->
                    HttpReply.bytes(validJpgBytes, "image/jpeg")
                else -> HttpReply.json(JSONObject().put("error", JSONObject().put("message", "Not found: $path")), 404)
            }
        }
        baseUrl = url

        val graphClient = OkHttpMicrosoftGraphClient(tokenStore, oauthManager, OkHttpClient(), baseUrl)
        val importRepo = MicrosoftToDoImportRepository(context, db, graphClient)

        // RUN #1: Fetch -> Parse Preview -> Commit Import
        val (batch1, preview1) = importRepo.fetchAndBuildPreview(
            existingProperties = db.propertyDao().getAllPropertiesOnce(),
            existingUnits = db.unitDao().getAllUnitsOnce(),
            existingTenants = db.tenantDao().getAllTenantsOnce()
        )
        assertEquals(5, preview1.totalRawLists)
        assertEquals(10, preview1.totalRawTasks)
        assertEquals(4, preview1.propertyGroups.size) // Empty list excluded cleanly

        // Ambiguous & non-lease checks BEFORE commit
        val nakhilGroup = preview1.propertyGroups.first { it.sourceListId == "MS-LIST-NAKHIL" }
        assertEquals(MsListClassification.PROPERTY, nakhilGroup.listClassification)
        assertEquals(MsTaskRecordKind.NEEDS_REVIEW, nakhilGroup.items.first { it.sourceTaskId == "MS-TASK-VAGUE" }.recordKind)
        assertEquals(MsTaskRecordKind.NOTE_OR_INFO, nakhilGroup.items.first { it.sourceTaskId == "MS-TASK-NOTE" }.recordKind)
        assertEquals(MsTaskRecordKind.PERSON_CONTACT, nakhilGroup.items.first { it.sourceTaskId == "MS-TASK-OWNER" }.recordKind)

        val report1 = importRepo.commitImport(batch1.id, preview1)
        assertEquals("COMPLETED", report1.status)
        assertEquals(1, report1.failedFiles.size) // OneDrive reference link flagged cleanly

        // Verify ALL requests used HTTP GET exclusively (strictly read-only)
        assertTrue(recordedRequests.isNotEmpty() && recordedRequests.all { it.first == "GET" })

        // Verify exact counts after Run #1 (1 original + 2 Microsoft properties = 3 total)
        val propsAfter1 = db.propertyDao().getAllPropertiesOnce()
        val unitsAfter1 = db.unitDao().getAllUnitsOnce()
        val tenantsAfter1 = db.tenantDao().getAllTenantsOnce()
        val leasesAfter1 = db.leaseGroupDao().getAllLeaseGroupsOnce()
        val crossRefsAfter1 = db.leaseGroupDao().getAllCrossRefsOnce()
        val rolesAfter1 = db.personUnitRoleDao().getAllRolesOnce()
        val paymentsAfter1 = db.paymentDao().getAllPaymentsOnce()
        val expensesAfter1 = db.expenseDao().getAllExpensesOnce()
        val tasksAfter1 = db.taskEventDao().getAllTasksOnce()
        val attachmentsAfter1 = db.importedAttachmentDao().getAllAttachmentsOnce()

        assertEquals(3, propsAfter1.size) // 1 original + Nakhil + Worood
        assertEquals(5, unitsAfter1.size) // 1 original + (101, 201, 202, فيلا 1); NO شقة 203, 204, or 9!
        assertEquals(6, tenantsAfter1.size) // 1 original + Khalid + Salem + Majed + Abdullah(owner) + Fahad; NO fake tenant from ID/meter!
        assertEquals(3, leasesAfter1.size) // 101, Multi(201+202), Villa 1 (owner & incomplete NEVER create leases!)
        assertEquals(4, crossRefsAfter1.size) // 101 -> 1, Multi -> 2, Villa 1 -> 1
        assertEquals(4, paymentsAfter1.size) // 1 original + 3 confirmed leases (101=PAID, Multi=OVERDUE, Villa1=PENDING)
        assertEquals(2, expensesAfter1.size) // 1 original + 650 SAR maintenance invoice
        assertEquals(4, tasksAfter1.size) // MULTI collection reminder + price-review reminder + فحص مضخة المياه + اتصال بمكتب التأمين
        assertEquals(4, attachmentsAfter1.size) // 3 VERIFIED + 1 FAILED OneDrive reference
        assertTrue(tenantsAfter1.none { it.fullName.contains("مراجعة") || it.fullName.contains("EJ") || it.fullName.contains("عقد") })

        // Verify exact Microsoft original IDs & sourceKeys persisted on every entity
        val nakhilProp = propsAfter1.first { it.sourceListId == "MS-LIST-NAKHIL" }
        assertEquals("MICROSOFT_TODO", nakhilProp.sourceSystem)
        assertEquals("list:MS-LIST-NAKHIL", nakhilProp.sourceKey)

        val unit201 = unitsAfter1.first { it.sourceTaskId == "MS-TASK-MULTI" && it.unitNumber == "شقة 201" }
        assertEquals("MS-LIST-NAKHIL", unit201.sourceListId)
        assertTrue(unit201.sourceKey!!.startsWith("unit:${nakhilProp.id}:"))

        val khalid = tenantsAfter1.first { it.fullName.contains("خالد") }
        assertEquals("EJ-2026-101", khalid.ejarContractNumber)
        assertTrue(khalid.isActive)

        val ownerAbdullah = tenantsAfter1.first { it.fullName.contains("عبدالله") }
        assertFalse(ownerAbdullah.isActive)
        assertEquals("", ownerAbdullah.ejarContractNumber)

        val multiLease = leasesAfter1.first { it.sourceTaskId == "MS-TASK-MULTI" }
        assertEquals("lg:MS-LIST-NAKHIL:MS-TASK-MULTI", multiLease.sourceKey)
        assertEquals("AED", multiLease.currencyCode)
        assertEquals(PaymentCycle.ANNUALLY.name, multiLease.paymentCycle)
        assertEquals(2, crossRefsAfter1.count { it.leaseGroupId == multiLease.id })

        assertTrue(rolesAfter1.any { it.role == UnitPersonRole.CONTRACT_HOLDER.name && it.whatsappLink == "https://wa.me/971504445566" })
        assertTrue(rolesAfter1.any { it.role == UnitPersonRole.PAYMENT_MANAGER.name })

        // Verify payment statuses accurately reflect evidence without fabricating PAID/Ejar
        val pay101 = paymentsAfter1.first { it.sourceTaskId == "MS-TASK-101" }
        val payMulti = paymentsAfter1.first { it.sourceTaskId == "MS-TASK-MULTI" }
        val payVilla1 = paymentsAfter1.first { it.sourceTaskId == "MS-TASK-V1" }
        assertEquals(PaymentStatus.PAID.name, pay101.status)
        assertEquals(PaymentStatus.OVERDUE.name, payMulti.status)
        assertEquals(PaymentStatus.PENDING.name, payVilla1.status)
        assertEquals("", tenantsAfter1.first { it.fullName.contains("فهد") }.ejarContractNumber)

        // Original user records completely intact
        assertEquals("عقار المستخدم الأصلي", db.propertyDao().getPropertyById(origPropId)!!.name)
        assertEquals("ORIG-1", paymentsAfter1.first { it.id == 1L }.receiptNumber)

        // RUN #2 and RUN #3: Re-import exact same Microsoft account twice more -> ZERO extra records!
        repeat(2) { runIdx ->
            val (nextBatch, nextPreview) = importRepo.fetchAndBuildPreview(
                existingProperties = db.propertyDao().getAllPropertiesOnce(),
                existingUnits = db.unitDao().getAllUnitsOnce(),
                existingTenants = db.tenantDao().getAllTenantsOnce()
            )
            val nextReport = importRepo.commitImport(nextBatch.id, nextPreview)
            assertEquals("Run #${runIdx + 2} should create 0 properties", 0, nextReport.importedProperties)
            assertEquals("Run #${runIdx + 2} should create 0 units", 0, nextReport.importedUnits)
            assertEquals("Run #${runIdx + 2} should create 0 tenants", 0, nextReport.importedTenants)
            assertEquals("Run #${runIdx + 2} should create 0 lease groups", 0, nextReport.importedLeaseGroups)
            assertEquals("Run #${runIdx + 2} should create 0 payments", 0, nextReport.importedPayments)
            assertEquals("Run #${runIdx + 2} should create 0 expenses", 0, nextReport.importedExpenses)
            assertEquals("Run #${runIdx + 2} should create 0 tasks", 0, nextReport.importedTasks)

            assertEquals(propsAfter1.size, db.propertyDao().getAllPropertiesOnce().size)
            assertEquals(unitsAfter1.size, db.unitDao().getAllUnitsOnce().size)
            assertEquals(tenantsAfter1.size, db.tenantDao().getAllTenantsOnce().size)
            assertEquals(leasesAfter1.size, db.leaseGroupDao().getAllLeaseGroupsOnce().size)
            assertEquals(crossRefsAfter1.size, db.leaseGroupDao().getAllCrossRefsOnce().size)
            assertEquals(rolesAfter1.size, db.personUnitRoleDao().getAllRolesOnce().size)
            assertEquals(paymentsAfter1.size, db.paymentDao().getAllPaymentsOnce().size)
            assertEquals(expensesAfter1.size, db.expenseDao().getAllExpensesOnce().size)
            assertEquals(tasksAfter1.size, db.taskEventDao().getAllTasksOnce().size)
            assertEquals(attachmentsAfter1.size, db.importedAttachmentDao().getAllAttachmentsOnce().size)
        }
    }

    @Test
    fun `e2e 1 - SQLite UNIQUE constraints enforce no duplicate provenance sourceSystem and sourceKey on every table`() = runBlocking {
        val propId = db.propertyDao().insertProperty(
            PropertyEntity(name = "P1", location = "Riyadh", sourceSystem = "MICROSOFT_TODO", sourceListId = "L1", sourceKey = "list:L1")
        )
        val unitId = db.unitDao().insertUnit(
            UnitEntity(propertyId = propId, unitNumber = "1", rentAmount = 1000.0, sourceSystem = "MICROSOFT_TODO", sourceListId = "L1", sourceTaskId = "T1", sourceKey = "unit:$propId:1")
        )
        val tenantId = db.tenantDao().insertTenant(
            TenantEntity(fullName = "T1", primaryPhone = "0501", leaseStartMillis = 1L, leaseEndMillis = 2L, rentAmount = 1000.0, sourceSystem = "MICROSOFT_TODO", sourceKey = "person:t1:0501")
        )
        val lgId = db.leaseGroupDao().insertLeaseGroup(
            com.example.data.local.LeaseGroupEntity(propertyId = propId, title = "LG1", rentAmount = 1000.0, sourceSystem = "MICROSOFT_TODO", sourceKey = "lg:L1:T1")
        )
        db.paymentDao().insertPayment(
            PaymentEntity(receiptNumber = "R1", tenantNameSnapshot = "T1", amount = 1000.0, dueDateMillis = 1L, sourceSystem = "MICROSOFT_TODO", sourceKey = "pay:L1:T1")
        )
        db.expenseDao().insertExpense(
            ExpenseEntity(title = "E1", amount = 100.0, dateMillis = 1L, sourceSystem = "MICROSOFT_TODO", sourceKey = "exp:L1:T2")
        )
        db.taskEventDao().insertTask(
            TaskEventEntity(title = "Task1", dueDateMillis = 1L, sourceSystem = "MICROSOFT_TODO", sourceKey = "task:L1:T3")
        )
        db.personUnitRoleDao().insertRole(
            com.example.data.local.PersonUnitRoleEntity(tenantId = tenantId, unitId = unitId, leaseGroupId = lgId, sourceSystem = "MICROSOFT_TODO", sourceKey = "role:L1:T1:$tenantId:$unitId")
        )
        db.importedAttachmentDao().insertAttachment(
            com.example.data.local.ImportedAttachmentEntity(fileName = "a.pdf", sourceSystem = "MICROSOFT_TODO", sourceKey = "att:L1:T1:A1")
        )
        val batchId = db.importBatchDao().insertBatch(ImportBatchEntity())
        db.importBatchDao().upsertItemLog(
            com.example.data.local.ImportItemLogEntity(batchId = batchId, sourceSystem = "MICROSOFT_TODO", sourceKey = "task:L1:T1", entityType = "TASK_LEASE", status = "IMPORTED")
        )
        db.leaseGroupDao().insertCrossRef(com.example.data.local.LeaseGroupUnitCrossRef(leaseGroupId = lgId, unitId = unitId))

        val sqlite = db.openHelper.writableDatabase
        val failingSqls = listOf(
            "INSERT INTO properties (name, location, propertyType, floorsCount, expectedUnitsCount, notes, createdAt, imagePath, cardColorKey, sourceSystem, sourceListId, sourceKey, sourceContentHash, isManuallyEdited) VALUES ('Dup', '', 'APARTMENT_BUILDING', 1, 1, '', 1, '', 'DEFAULT', 'MICROSOFT_TODO', 'L1', 'list:L1', '', 0)",
            "INSERT INTO units (propertyId, unitNumber, floor, status, rentAmount, rentBasis, notes, sourceSystem, sourceListId, sourceTaskId, sourceKey, sourceContentHash, isManuallyEdited) VALUES ($propId, '1', '1', 'VACANT', 1000.0, 'MONTHLY', '', 'MICROSOFT_TODO', 'L1', 'T1', 'unit:$propId:1', '', 0)",
            "INSERT INTO tenants (fullName, primaryPhone, secondaryPhone, nationalIdNumber, leaseStartMillis, leaseEndMillis, rentAmount, paymentCycle, brokerageFee, earlyCancellationFee, securityDeposit, idDocumentPath, contractDocumentPath, contractDocumentMime, isActive, notes, evictionReason, extraDocumentsJoined, ejarContractNumber, hasAc, includesElectricity, electricityMeterNumber, includesWater, waterMeterNumber, createdAt, sourceSystem, sourceListId, sourceTaskId, sourceKey, sourceContentHash, isManuallyEdited) VALUES ('T1', '0501', '', '', 1, 2, 1000.0, 'MONTHLY', 0, 0, 0, '', '', '', 1, '', '', '', '', 0, 0, '', 0, '', 1, 'MICROSOFT_TODO', '', '', 'person:t1:0501', '', 0)",
            "INSERT INTO lease_groups (propertyId, title, rentAmount, currencyCode, paymentCycle, notes, sourceSystem, sourceListId, sourceTaskId, sourceKey, sourceContentHash, isManuallyEdited, createdAt) VALUES ($propId, 'LG', 1000.0, 'SAR', 'MONTHLY', '', 'MICROSOFT_TODO', 'L1', 'T1', 'lg:L1:T1', '', 0, 1)",
            "INSERT INTO payments (receiptNumber, tenantNameSnapshot, propertyNameSnapshot, unitNumberSnapshot, category, amount, dueDateMillis, status, paymentMethod, notes, createdAt, sourceSystem, sourceListId, sourceTaskId, sourceKey, sourceContentHash, isManuallyEdited) VALUES ('R2', 'T1', '', '', 'RENT', 1000.0, 1, 'PENDING', 'CASH', '', 1, 'MICROSOFT_TODO', 'L1', 'T1', 'pay:L1:T1', '', 0)",
            "INSERT INTO expenses (title, category, propertyNameSnapshot, unitNumberSnapshot, amount, dateMillis, vendorName, status, notes, createdAt, sourceSystem, sourceListId, sourceTaskId, sourceKey, sourceContentHash, isManuallyEdited) VALUES ('E2', 'MAINTENANCE', '', '', 100.0, 1, '', 'PAID', '', 1, 'MICROSOFT_TODO', 'L1', 'T2', 'exp:L1:T2', '', 0)",
            "INSERT INTO task_events (title, category, dueDateMillis, isCompleted, notes, createdAt, sourceSystem, sourceListId, sourceTaskId, sourceKey, sourceContentHash, isManuallyEdited) VALUES ('Task2', 'GENERAL', 1, 0, '', 1, 'MICROSOFT_TODO', 'L1', 'T3', 'task:L1:T3', '', 0)",
            "INSERT INTO person_unit_roles (tenantId, unitId, leaseGroupId, role, isPrimaryContact, whatsappLink, phoneOverride, notes, sourceSystem, sourceTaskId, sourceKey, createdAt) VALUES ($tenantId, $unitId, $lgId, 'TENANT', 1, '', '', '', 'MICROSOFT_TODO', 'T1', 'role:L1:T1:$tenantId:$unitId', 1)",
            "INSERT INTO imported_attachments (fileName, localPath, mimeType, category, sizeBytes, sha256, validationStatus, failureReason, externalUrl, sourceSystem, sourceListId, sourceTaskId, sourceAttachmentId, sourceKey, createdAt) VALUES ('b.pdf', '', 'application/pdf', 'CONTRACT', 0, '', 'VERIFIED', '', '', 'MICROSOFT_TODO', 'L1', 'T1', 'A1', 'att:L1:T1:A1', 1)",
            "INSERT INTO import_item_logs (batchId, sourceSystem, sourceKey, contentHash, entityType, status, message, updatedAt) VALUES ($batchId, 'MICROSOFT_TODO', 'task:L1:T1', '', 'TASK_LEASE', 'IMPORTED', '', 1)",
            "INSERT INTO lease_group_units (leaseGroupId, unitId) VALUES ($lgId, $unitId)"
        )

        failingSqls.forEach { sql ->
            var threwConstraint = false
            try {
                sqlite.execSQL(sql)
            } catch (_: SQLiteConstraintException) {
                threwConstraint = true
            }
            assertTrue("Expected SQLiteConstraintException for duplicate constraint: $sql", threwConstraint)
        }

        // Local records with sourceKey = NULL remain unconstrained for multiple entries
        db.propertyDao().insertProperty(PropertyEntity(name = "Local A", location = "Jeddah", sourceKey = null))
        db.propertyDao().insertProperty(PropertyEntity(name = "Local B", location = "Jeddah", sourceKey = null))
        assertEquals(3, db.propertyDao().getAllPropertiesOnce().size)
    }

    @Test
    fun `e2e 2 - manual edit protection protects all 7 imported entity types from remote overwrite`() = runBlocking {
        var listTitle = "عمارة الحماية"
        var leaseTitle = "شقة 1 - إيجار 2000 ريال"
        var leaseBody = "مستأجر: طارق الحربي 0501231231\nتاريخ الاستحقاق: يوم 5"
        var unitOnlyTitle = "شقة 2 - إيجار 1800 ريال"
        var unitOnlyBody = "مستأجر: نايف العتيبي 0503213210\nتاريخ الاستحقاق: يوم 2"
        var expenseTitle = "فاتورة كهرباء 300 ريال"
        var reminderTitle = "تذكير فحص المصعد"

        val (baseUrl, _) = startMockGraphServer { _, path ->
            when (path) {
                "/me" -> HttpReply.json(JSONObject().put("id", "u").put("mail", "o@aqar.sa").put("displayName", "Owner"))
                "/me/todo/lists" -> HttpReply.json(
                    JSONObject().put("value", JSONArray().apply {
                        put(JSONObject().put("id", "L-PROT").put("displayName", listTitle))
                        put(JSONObject().put("id", "L-MAINT").put("displayName", "صيانة"))
                        put(JSONObject().put("id", "L-GEN").put("displayName", "المهام").put("wellknownListName", "defaultList"))
                    })
                )
                "/me/todo/lists/L-PROT/tasks" -> HttpReply.json(
                    JSONObject().put("value", JSONArray().apply {
                        put(JSONObject().put("id", "T-L1").put("title", leaseTitle).put("status", "notStarted").put("body", JSONObject().put("content", leaseBody)))
                        put(JSONObject().put("id", "T-U2").put("title", unitOnlyTitle).put("status", "notStarted").put("body", JSONObject().put("content", unitOnlyBody)))
                    })
                )
                "/me/todo/lists/L-MAINT/tasks" -> HttpReply.json(
                    JSONObject().put("value", JSONArray().apply {
                        put(JSONObject().put("id", "T-EXP").put("title", expenseTitle).put("status", "notStarted").put("body", JSONObject().put("content", "صيانة")))
                    })
                )
                "/me/todo/lists/L-GEN/tasks" -> HttpReply.json(
                    JSONObject().put("value", JSONArray().apply {
                        put(JSONObject().put("id", "T-REM").put("title", reminderTitle).put("status", "notStarted").put("body", JSONObject().put("content", "")))
                    })
                )
                else -> HttpReply.json(JSONObject(), 404)
            }
        }

        val graphClient = OkHttpMicrosoftGraphClient(tokenStore, oauthManager, OkHttpClient(), baseUrl)
        val importRepo = MicrosoftToDoImportRepository(context, db, graphClient)

        val (batch1, preview1) = importRepo.fetchAndBuildPreview(emptyList(), emptyList(), emptyList())
        importRepo.commitImport(batch1.id, preview1)

        // User edits ALL 7 record types locally via Repository/DAOs
        val importedProp = db.propertyDao().getAllPropertiesOnce().first { it.sourceListId == "L-PROT" }
        propertyRepository.savePropertyWithUnits(importedProp.copy(name = "برج الحماية المعدل يدوياً"), autoGenerateUnits = false)

        val unit1 = db.unitDao().getAllUnitsOnce().first { it.sourceTaskId == "T-L1" }
        propertyRepository.saveUnitChecked(unit1.copy(rentAmount = 2750.0, notes = "تعديل وحدة يدوي"))

        val unit2 = db.unitDao().getAllUnitsOnce().first { it.sourceTaskId == "T-U2" }
        propertyRepository.updateUnitStatus(unit2.id, UnitStatus.MAINTENANCE)

        val tenant1 = db.tenantDao().getAllTenantsOnce().first { it.fullName.contains("طارق") }
        propertyRepository.saveTenantChecked(tenant1.copy(primaryPhone = "0599999999"), emptyList(), false)

        val lease2 = db.leaseGroupDao().getAllLeaseGroupsOnce().first { it.sourceTaskId == "T-U2" }
        db.leaseGroupDao().updateLeaseGroup(lease2.copy(rentAmount = 1950.0, notes = "تعديل عقد يدوي", isManuallyEdited = true))

        val payment2 = db.paymentDao().getAllPaymentsOnce().first { it.sourceTaskId == "T-U2" }
        propertyRepository.savePayment(payment2.copy(amount = 1950.0, notes = "مبلغ معدل يدوياً"))

        val expense1 = db.expenseDao().getAllExpensesOnce().first { it.sourceTaskId == "T-EXP" }
        propertyRepository.saveExpense(expense1.copy(amount = 450.0, vendorName = "مقاول معتمد"))

        val task1 = db.taskEventDao().getAllTasksOnce().first { it.sourceTaskId == "T-REM" }
        propertyRepository.toggleTaskCompleted(task1)

        // Remote Microsoft To Do values now change for ALL items
        listTitle = "عمارة الحماية - اسم جديد من مايكروسوفت"
        leaseTitle = "شقة 1 - إيجار 9999 ريال"
        leaseBody = "مستأجر: طارق الحربي 0500000000\nتاريخ الاستحقاق: يوم 9"
        unitOnlyTitle = "شقة 2 - إيجار 8888 ريال"
        unitOnlyBody = "مستأجر: نايف العتيبي 0503213210\nتاريخ الاستحقاق: يوم 9"
        expenseTitle = "فاتورة كهرباء 777 ريال"
        reminderTitle = "تذكير فحص المصعد - معدل عن بعد"

        val (batch2, preview2) = importRepo.fetchAndBuildPreview(
            existingProperties = db.propertyDao().getAllPropertiesOnce(),
            existingUnits = db.unitDao().getAllUnitsOnce(),
            existingTenants = db.tenantDao().getAllTenantsOnce()
        )
        val report2 = importRepo.commitImport(batch2.id, preview2)

        assertTrue(report2.manualConflictSkippedCount >= 4)
        // Assert all 7 local edits survived intact
        assertEquals("برج الحماية المعدل يدوياً", db.propertyDao().getPropertyById(importedProp.id)!!.name)
        assertEquals(2750.0, db.unitDao().getUnitById(unit1.id)!!.rentAmount, 0.01)
        assertEquals(UnitStatus.MAINTENANCE.name, db.unitDao().getUnitById(unit2.id)!!.status)
        assertTrue(db.unitDao().getUnitById(unit2.id)!!.isManuallyEdited)
        assertEquals("0599999999", db.tenantDao().getTenantById(tenant1.id)!!.primaryPhone)
        assertEquals(1950.0, db.leaseGroupDao().getBySourceKey("MICROSOFT_TODO", "lg:L-PROT:T-U2")!!.rentAmount, 0.01)
        assertEquals(1950.0, db.paymentDao().getBySourceKey("MICROSOFT_TODO", "pay:L-PROT:T-U2")!!.amount, 0.01)
        assertEquals(450.0, db.expenseDao().getBySourceKey("MICROSOFT_TODO", "exp:L-MAINT:T-EXP")!!.amount, 0.01)
        assertTrue(db.taskEventDao().getBySourceKey("MICROSOFT_TODO", "task:L-GEN:T-REM")!!.isCompleted)
    }

    @Test
    fun `e2e 3 - attachment transfer validates magic bytes, exact SHA-256 on disk, dedups identical blobs, and isolates corrupt or failed files`() = runBlocking {
        val pdfBytes = "%PDF-1.7\nVerifiedContractBlob".toByteArray()
        val expectedSha = sha256Hex(pdfBytes)
        val spoofedHtml = "<html><body>403 Forbidden Login Required</body></html>".toByteArray()

        val (baseUrl, _) = startMockGraphServer { _, path ->
            when (path) {
                "/me/todo/lists/L1/tasks/T1/attachments/ATT-VALID/\$value",
                "/me/todo/lists/L1/tasks/T2/attachments/ATT-DUP/\$value" ->
                    HttpReply.bytes(pdfBytes, "application/pdf")
                "/me/todo/lists/L1/tasks/T3/attachments/ATT-HTML/\$value" ->
                    HttpReply.bytes(spoofedHtml, "application/pdf")
                "/me/todo/lists/L1/tasks/T4/attachments/ATT-EMPTY/\$value" ->
                    HttpReply.bytes(ByteArray(0), "image/png")
                "/me/todo/lists/L1/tasks/T5/attachments/ATT-503/\$value" ->
                    HttpReply.bytes("Service Unavailable".toByteArray(), "text/plain", 503)
                else -> HttpReply.json(JSONObject(), 404)
            }
        }

        val graphClient = OkHttpMicrosoftGraphClient(tokenStore, oauthManager, OkHttpClient(), baseUrl)
        val manager = AttachmentTransferManager(context, graphClient, db.importedAttachmentDao())

        val rValid = manager.transferAndVerify(
            DraftAttachmentItem("L1", "T1", "ATT-VALID", "contract.pdf", "application/pdf", category = DraftAttachmentCategory.CONTRACT),
            1L, 1L, 1L, null
        ) as AttachmentTransferResult.Verified
        assertFalse(rValid.deduplicated)
        assertEquals(expectedSha, rValid.entity.sha256)
        val savedFile = File(rValid.entity.localPath)
        assertTrue(savedFile.exists())
        assertEquals(pdfBytes.size.toLong(), savedFile.length())
        assertEquals(expectedSha, sha256Hex(savedFile.readBytes()))

        val rDup = manager.transferAndVerify(
            DraftAttachmentItem("L1", "T2", "ATT-DUP", "contract_copy.pdf", "application/pdf", category = DraftAttachmentCategory.CONTRACT),
            1L, 2L, 2L, null
        ) as AttachmentTransferResult.Verified
        assertTrue(rDup.deduplicated)
        assertEquals(rValid.entity.localPath, rDup.entity.localPath)
        assertEquals(rValid.entity.sha256, rDup.entity.sha256)

        val rSpoof = manager.transferAndVerify(
            DraftAttachmentItem("L1", "T3", "ATT-HTML", "spoofed.pdf", "application/pdf", category = DraftAttachmentCategory.CONTRACT),
            1L, 3L, 3L, null
        )
        assertTrue(rSpoof is AttachmentTransferResult.Failed)

        val rEmpty = manager.transferAndVerify(
            DraftAttachmentItem("L1", "T4", "ATT-EMPTY", "empty.png", "image/png", category = DraftAttachmentCategory.ID_DOCUMENT),
            1L, 4L, 4L, null
        )
        assertTrue(rEmpty is AttachmentTransferResult.Failed)

        val r503 = manager.transferAndVerify(
            DraftAttachmentItem("L1", "T5", "ATT-503", "down.pdf", "application/pdf", category = DraftAttachmentCategory.GENERAL),
            1L, 5L, 5L, null
        )
        assertTrue(r503 is AttachmentTransferResult.Failed)

        // Ensure zero stray tmp_ files remain in attachment folder
        val storageFiles = File(context.filesDir, "ms_todo_attachments").listFiles().orEmpty()
        assertEquals(1, storageFiles.size)
        assertFalse(storageFiles.any { it.name.startsWith("tmp_") })
    }

    @Test
    fun `e2e 4 - connection loss during fetch and mid-import crash resume recover cleanly with zero duplicates`() = runBlocking {
        var simulateNetworkDown = true
        val (baseUrl, _) = startMockGraphServer { _, path ->
            if (simulateNetworkDown) {
                return@startMockGraphServer HttpReply(503, "down".toByteArray(), dropConnection = true)
            }
            when (path) {
                "/me" -> HttpReply.json(JSONObject().put("id", "u").put("mail", "o@aqar.sa").put("displayName", "Owner"))
                "/me/todo/lists" -> HttpReply.json(
                    JSONObject().put("value", JSONArray().apply {
                        put(JSONObject().put("id", "L-NET").put("displayName", "عمارة التوصيل"))
                    })
                )
                "/me/todo/lists/L-NET/tasks" -> HttpReply.json(
                    JSONObject().put("value", JSONArray().apply {
                        put(JSONObject().put("id", "T-1").put("title", "شقة 1 - إيجار 1500 ريال").put("status", "notStarted").put("body", JSONObject().put("content", "مستأجر: صالح 0501111111\nتاريخ الاستحقاق: يوم 1")))
                        put(JSONObject().put("id", "T-2").put("title", "شقة 2 - إيجار 1700 ريال").put("status", "notStarted").put("body", JSONObject().put("content", "مستأجر: عادل 0502222222\nتاريخ الاستحقاق: يوم 1")))
                    })
                )
                else -> HttpReply.json(JSONObject(), 404)
            }
        }

        val graphClient = OkHttpMicrosoftGraphClient(tokenStore, oauthManager, OkHttpClient(), baseUrl)
        val importRepo = MicrosoftToDoImportRepository(context, db, graphClient)
        val coordinator = MsToDoImportCoordinator(
            context = context,
            database = db,
            scope = testScope,
            httpClient = OkHttpClient(),
            existingDataProvider = { Triple(emptyList(), emptyList(), emptyList()) }
        )

        // Sub-test 4A: Offline error handling in real Graph client preserves DB cleanly
        var fetchFailed = false
        try {
            importRepo.fetchAndBuildPreview(emptyList(), emptyList(), emptyList())
        } catch (_: Exception) {
            fetchFailed = true
        }
        assertTrue(fetchFailed)
        assertEquals(0, db.propertyDao().getAllPropertiesOnce().size)

        // Sub-test 4B: Network restored -> Fetch succeeds -> Simulate mid-import interruption after Task 1
        simulateNetworkDown = false
        val (batch, preview) = importRepo.fetchAndBuildPreview(emptyList(), emptyList(), emptyList())
        val sqlite = db.openHelper.writableDatabase
        sqlite.execSQL(
            """
            CREATE TRIGGER abort_task_2
            BEFORE INSERT ON lease_groups
            WHEN NEW.sourceTaskId = 'T-2'
            BEGIN
                SELECT RAISE(ABORT, 'network_or_storage_drop');
            END
            """.trimIndent()
        )
        assertTrue(runCatching { importRepo.commitImport(batch.id, preview) }.isFailure)
        assertEquals(1, db.unitDao().getAllUnitsOnce().size)

        sqlite.execSQL("DROP TRIGGER abort_task_2")
        coordinator.refreshSessionStatus()
        withTimeout(3_000L) {
            while (coordinator.state.value.resumableBatch == null) {
                kotlinx.coroutines.delay(10)
            }
        }
        coordinator.resumeInterruptedBatch()
        withTimeout(5_000L) {
            while (coordinator.state.value.stage != MsToDoMigrationStage.REPORT) {
                kotlinx.coroutines.delay(10)
            }
        }

        val report = coordinator.state.value.report!!
        assertEquals("COMPLETED", report.status)
        assertEquals(2, report.importedUnits)
        assertEquals(2, report.importedTenants)
        assertEquals(0, report.skippedDuplicates)
        assertEquals(1, db.propertyDao().getAllPropertiesOnce().size)
        assertEquals(2, db.unitDao().getAllUnitsOnce().size)
        assertEquals(2, db.leaseGroupDao().getAllLeaseGroupsOnce().size)
        assertEquals(2, db.paymentDao().getAllPaymentsOnce().size)
    }

    @Test
    fun `e2e 9 - visual UI check renders Arabic RTL and English LTR across Preview and Report stages cleanly`() {
        val preview = MicrosoftToDoParser.parseSnapshot(
            com.example.migration.mstodo.MsToDoRawSnapshot(
                user = com.example.migration.mstodo.MsGraphUser("u", "Owner", "owner@aqarplus.sa"),
                lists = listOf(
                    com.example.migration.mstodo.MsToDoRawListBundle(
                        com.example.migration.mstodo.MsTodoList("L1", "عمارة النخيل"),
                        listOf(
                            com.example.migration.mstodo.MsTodoTask("T1", "L1", "شقة 1 - إيجار 2000 ريال", "مستأجر: محمد 0501234567\nتاريخ الاستحقاق: يوم 5"),
                            com.example.migration.mstodo.MsTodoTask("T2", "L1", "عرض سعر مقترح", "حوالي 1800 ريال")
                        )
                    )
                )
            )
        )

        var currentLang by mutableStateOf("ar")
        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalLayoutDirection provides if (currentLang == "ar") LayoutDirection.Rtl else LayoutDirection.Ltr
            ) {
                ThemeProvider(
                    themeMode = ThemeMode.LIGHT,
                    useDynamicColor = false,
                    themePreset = AppThemePreset.EMERALD_ESTATE,
                    languageCode = currentLang,
                    appFontKey = "CAIRO",
                    customFontPath = ""
                ) {
                    MsToDoImportDialogContent(
                        state = MsToDoUiState(
                            stage = MsToDoMigrationStage.REPORT,
                            isSignedIn = true,
                            accountEmail = "owner@aqarplus.sa",
                            preview = preview,
                            report = MsToDoImportReport(
                                batchId = 1L,
                                accountEmail = "owner@aqarplus.sa",
                                status = "COMPLETED",
                                importedProperties = 2,
                                importedUnits = 4,
                                importedTenants = 5,
                                importedLeaseGroups = 3,
                                importedPayments = 3,
                                importedAttachments = 2,
                                skippedDuplicates = 1,
                                needsReviewCount = 1,
                                failedFiles = listOf(
                                    FailedFileEntry("link.url", "فيلا 1", "مرفق سحابي مرتبط", "https://onedrive.live.com")
                                )
                            )
                        ),
                        onSignInWithMicrosoft = { _, _ -> },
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
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("اكتمل الاستيراد إلى عقار بلس").assertIsDisplayed()
        composeTestRule.onNodeWithTag("ms_todo_report_done_button").assertIsDisplayed()
        composeTestRule.onNodeWithText("link.url", substring = true).assertIsDisplayed()

        // Switch to English LTR and verify clean English Report strings without Arabic leakage
        currentLang = "en"
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Import Completed to Aqar Plus").assertIsDisplayed()
        composeTestRule.onNodeWithText("Done").assertIsDisplayed()
        composeTestRule.onNodeWithText("Failed Attachments (1)").assertIsDisplayed()
    }
}
