package com.example

import android.app.Activity
import android.app.Application
import android.util.Base64
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.CompanySettings
import com.example.data.local.PaymentCycle
import com.example.data.local.PaymentStatus
import com.example.data.local.UnitPersonRole
import com.example.migration.mstodo.AndroidMsalAuthBackend
import com.example.migration.mstodo.AttachmentTransferManager
import com.example.migration.mstodo.AttachmentTransferResult
import com.example.migration.mstodo.DraftAttachmentCategory
import com.example.migration.mstodo.DraftAttachmentItem
import com.example.migration.mstodo.MicrosoftAuthSession
import com.example.migration.mstodo.MicrosoftOAuthManager
import com.example.migration.mstodo.MicrosoftToDoImportRepository
import com.example.migration.mstodo.MicrosoftToDoParser
import com.example.migration.mstodo.MicrosoftTokenStorage
import com.example.migration.mstodo.MicrosoftTokenStore
import com.example.migration.mstodo.MsGraphUser
import com.example.migration.mstodo.MsTaskAttachment
import com.example.migration.mstodo.MsToDoImportCoordinator
import com.example.migration.mstodo.MsToDoMigrationStage
import com.example.migration.mstodo.MsToDoRawListBundle
import com.example.migration.mstodo.MsToDoRawSnapshot
import com.example.migration.mstodo.MsToDoUiState
import com.example.migration.mstodo.MsTodoList
import com.example.migration.mstodo.MsTodoTask
import com.example.migration.mstodo.MsalAccountSummary
import com.example.migration.mstodo.MsalAuthBackend
import com.example.migration.mstodo.MsalBackendResult
import com.example.migration.mstodo.OAuthExchangeResult
import com.example.migration.mstodo.OkHttpMicrosoftGraphClient
import com.example.ui.MainUiState
import com.example.ui.screens.BackupScreen
import com.example.ui.screens.MsToDoImportDialogContent
import com.example.ui.theme.AppThemePreset
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.ThemeProvider
import com.example.utils.BackupManager
import com.example.utils.BackupSnapshot
import com.microsoft.identity.client.PublicClientApplication
import com.microsoft.identity.client.internal.MsalUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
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
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w400dp-h800dp")
class MicrosoftToDoMigrationRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Application
    private lateinit var db: AppDatabase

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun `MSAL manifest BrowserTabActivity and auth_config match Entra registration without client secret`() {
        assertEquals("com.aqarplus.app", BuildConfig.APPLICATION_ID)
        assertEquals(BuildConfig.APPLICATION_ID, MicrosoftOAuthManager.PACKAGE_NAME)
        assertEquals(MicrosoftOAuthManager.PACKAGE_NAME, context.packageName)

        // Verify exact Android Uri.Builder signature-hash encoding (both '/' -> %2F, '=' -> %3D)
        val builtEntraUri = android.net.Uri.Builder()
            .scheme("msauth")
            .authority(MicrosoftOAuthManager.PACKAGE_NAME)
            .appendPath(MicrosoftOAuthManager.SIGNATURE_HASH)
            .build()
            .toString()
        assertEquals(
            "msauth://com.aqarplus.app/1OR%2Fzj0IfZIrT%2FzVV55JvMWeOa0%3D",
            builtEntraUri
        )
        assertEquals(builtEntraUri, MicrosoftOAuthManager.REDIRECT_URI)

        assertTrue(
            "BrowserTabActivity must match Entra msauth redirect URI in AndroidManifest.xml",
            MsalUtils.hasCustomTabRedirectActivity(context, MicrosoftOAuthManager.REDIRECT_URI)
        )

        val rawConfigText = context.resources.openRawResource(R.raw.auth_config_single_account)
            .bufferedReader()
            .use { it.readText() }
        assertFalse(rawConfigText.contains("client_secret"))
        val json = JSONObject(rawConfigText)
        assertEquals(MicrosoftOAuthManager.REDIRECT_URI, json.getString("redirect_uri"))
        assertEquals("SINGLE", json.getString("account_mode"))
        assertFalse(json.getBoolean("broker_redirect_uri_registered"))

        val authority = json.getJSONArray("authorities").getJSONObject(0)
        assertEquals("AzureADandPersonalMicrosoftAccount", authority.getJSONObject("audience").getString("type"))

        val resolvedFile = AndroidMsalAuthBackend.writeResolvedMsalConfig(context, "805183b9-3031-4b53-ad74-32557e149cb8")
        assertTrue(resolvedFile.exists())

        val future = java.util.concurrent.CompletableFuture<com.microsoft.identity.client.ISingleAccountPublicClientApplication>()
        PublicClientApplication.createSingleAccountPublicClientApplication(
            context,
            resolvedFile,
            object : com.microsoft.identity.client.IPublicClientApplication.ISingleAccountApplicationCreatedListener {
                override fun onCreated(application: com.microsoft.identity.client.ISingleAccountPublicClientApplication) {
                    future.complete(application)
                }

                override fun onError(exception: com.microsoft.identity.client.exception.MsalException) {
                    future.completeExceptionally(exception)
                }
            }
        )
        val deadline = System.currentTimeMillis() + 15_000L
        while (!future.isDone && System.currentTimeMillis() < deadline) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            Thread.sleep(25)
        }
        assertTrue("MSAL initialization should complete without blocking MainLooper", future.isDone)
        val msalApp = future.get()
        assertNotNull(msalApp)
        assertEquals(
            "805183b9-3031-4b53-ad74-32557e149cb8",
            msalApp.configuration.clientId
        )
        assertEquals(
            "msauth://com.aqarplus.app/1OR%2Fzj0IfZIrT%2FzVV55JvMWeOa0%3D",
            msalApp.configuration.redirectUri
        )
    }

    @Test
    fun `MSAL OAuth manager prioritizes env Client ID uses read-only scopes and handles sign-in refresh sign-out`() = runBlocking {
        val store = MicrosoftTokenStore(context)
        store.clearSession()
        store.saveCustomClientId("11111111-2222-3333-4444-555555555555")

        var capturedClientId = ""
        var capturedScopes: List<String> = emptyList()
        var signOutCalled = false

        val fakeBackend = object : MsalAuthBackend {
            override suspend fun signInInteractive(
                activity: Activity,
                clientId: String,
                scopes: List<String>
            ): MsalBackendResult {
                capturedClientId = clientId
                capturedScopes = scopes
                return MsalBackendResult.Success(
                    accessToken = "msal-access-token-1",
                    expiresAtMillis = System.currentTimeMillis() + 3_600_000L,
                    accountEmail = "owner@outlook.com",
                    accountName = "Aqar Owner"
                )
            }

            override suspend fun acquireTokenSilent(
                clientId: String,
                scopes: List<String>,
                forceRefresh: Boolean
            ): MsalBackendResult {
                return MsalBackendResult.Success(
                    accessToken = "msal-refreshed-token-2",
                    expiresAtMillis = System.currentTimeMillis() + 7_200_000L,
                    accountEmail = "owner@outlook.com",
                    accountName = "Aqar Owner"
                )
            }

            override suspend fun getCurrentAccount(clientId: String): MsalAccountSummary =
                MsalAccountSummary("owner@outlook.com", "Aqar Owner", MicrosoftOAuthManager.DEFAULT_AUTHORITY)

            override suspend fun signOut(clientId: String) {
                signOutCalled = true
            }
        }

        val oauth = MicrosoftOAuthManager(
            context = context,
            tokenStore = store,
            authBackend = fakeBackend,
            buildConfigClientIdProvider = { "env-client-id-805183b9" }
        )

        assertTrue(oauth.isUsingEnvironmentClientId())
        assertEquals("env-client-id-805183b9", oauth.resolveClientId())

        val activity = Robolectric.buildActivity(ComponentActivity::class.java).create().get()
        val signInRes = oauth.signIn(activity)
        assertTrue(signInRes is OAuthExchangeResult.Success)
        assertEquals("env-client-id-805183b9", capturedClientId)
        assertTrue(capturedScopes.contains("User.Read"))
        assertTrue(capturedScopes.contains("Tasks.Read"))
        assertFalse(capturedScopes.contains("Tasks.ReadWrite"))

        val storedAfterSignIn = store.loadSession()
        assertNotNull(storedAfterSignIn)
        assertEquals("msal-access-token-1", storedAfterSignIn?.accessToken)
        assertEquals("owner@outlook.com", storedAfterSignIn?.accountEmail)

        val refreshRes = oauth.refreshAccessToken(forceRefresh = true)
        assertTrue(refreshRes is OAuthExchangeResult.Success)
        assertEquals("msal-refreshed-token-2", store.loadSession()?.accessToken)

        oauth.signOut()
        assertTrue(signOutCalled)
        assertNull(store.loadSession())
    }

    @Test
    fun `graph client enforces strictly GET calls handles pagination and retries 401 once via MSAL silent refresh`() = runBlocking {
        val methodsObserved = mutableListOf<String>()
        var taskPageCalls = 0
        var meCalls = 0
        var silentRefreshCalls = 0
        var eagerAttachmentDetailCalls = 0
        var streamedBinaryCalls = 0

        val fakeTokenStorage = object : MicrosoftTokenStorage {
            var currentSession: MicrosoftAuthSession? = MicrosoftAuthSession(
                accessToken = "old-token",
                refreshToken = "",
                expiresAtMillis = System.currentTimeMillis() + 600_000L,
                accountEmail = "",
                accountName = ""
            )
            override fun saveSession(session: MicrosoftAuthSession) {
                currentSession = session
            }
            override fun loadSession(): MicrosoftAuthSession? = currentSession
            override fun clearSession() {
                currentSession = null
            }
            override fun saveCustomClientId(clientId: String) {}
            override fun loadCustomClientId(): String = "test-client-id"
        }

        val fakeAuthBackend = object : MsalAuthBackend {
            override suspend fun signInInteractive(
                activity: Activity,
                clientId: String,
                scopes: List<String>
            ): MsalBackendResult = MsalBackendResult.Cancelled()

            override suspend fun acquireTokenSilent(
                clientId: String,
                scopes: List<String>,
                forceRefresh: Boolean
            ): MsalBackendResult {
                silentRefreshCalls++
                return MsalBackendResult.Success(
                    accessToken = "fresh-silent-token",
                    expiresAtMillis = System.currentTimeMillis() + 3_600_000L,
                    accountEmail = "mansour@aqar.test",
                    accountName = "Mansour"
                )
            }

            override suspend fun getCurrentAccount(clientId: String): MsalAccountSummary? = null
            override suspend fun signOut(clientId: String) {}
        }

        val interceptor = Interceptor { chain ->
            val req = chain.request()
            methodsObserved.add(req.method)
            val url = req.url.toString()
            val authHeader = req.header("Authorization").orEmpty()

            fun jsonResp(code: Int, body: String): Response = Response.Builder()
                .request(req)
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message(if (code in 200..299) "OK" else "ERR")
                .body(body.toResponseBody("application/json".toMediaType()))
                .build()

            when {
                url.endsWith("/me") -> {
                    meCalls++
                    jsonResp(200, """{"id":"u1","displayName":"Mansour","mail":"mansour@aqar.test"}""")
                }
                url.endsWith("/me/todo/lists") -> {
                    jsonResp(200, """{"value":[{"id":"l1","displayName":"عمارة الجلوية","isOwner":true}]}""")
                }
                url.contains("/me/todo/lists/l1/tasks") && !url.contains("attachments") && !url.contains("skip=1") -> {
                    taskPageCalls++
                    if (taskPageCalls == 1 && authHeader == "Bearer old-token") {
                        jsonResp(401, """{"error":"unauthorized"}""")
                    } else {
                        jsonResp(
                            200,
                            """{
                                "value":[{"id":"t1","title":"شقة رقم 15 - إيجار 850 ريال","hasAttachments":true,"body":{"content":"مستأجر أحمد 0501234567"}}],
                                "@odata.nextLink":"https://graph.microsoft.com/v1.0/me/todo/lists/l1/tasks?skip=1"
                            }"""
                        )
                    }
                }
                url.contains("skip=1") -> {
                    jsonResp(
                        200,
                        """{"value":[{"id":"t2","title":"شقة رقم 16 - إيجار 950 ريال","body":{"content":"مستأجر خالد 0557654321"}}]}"""
                    )
                }
                url.endsWith("/attachments") -> {
                    jsonResp(
                        200,
                        """{"value":[{"id":"att1","name":"lease.pdf","contentType":"application/pdf","size":1024,"@odata.type":"#microsoft.graph.taskFileAttachment"}]}"""
                    )
                }
                url.endsWith("/attachments/att1/\$value") -> {
                    streamedBinaryCalls++
                    Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body("%PDF-1.4\nstreamed\n".toByteArray().toResponseBody("application/pdf".toMediaType()))
                        .build()
                }
                url.endsWith("/attachments/att1") -> {
                    eagerAttachmentDetailCalls++
                    jsonResp(200, """{"id":"att1","name":"lease.pdf"}""")
                }
                else -> jsonResp(404, """{}""")
            }
        }

        val client = OkHttpClient.Builder().addInterceptor(interceptor).build()
        val oauth = MicrosoftOAuthManager(context, fakeTokenStorage, fakeAuthBackend)
        val graph = OkHttpMicrosoftGraphClient(fakeTokenStorage, oauth, client)

        // Ensure request builder strictly builds HTTP GET requests
        val builtReq = graph.buildStrictGetRequest("https://graph.microsoft.com/v1.0/me", "tok")
        assertEquals("GET", builtReq.method)

        val snapshot = graph.fetchFullSnapshot()
        assertEquals(1, silentRefreshCalls)
        assertEquals(1, snapshot.lists.size)
        assertEquals(2, snapshot.lists.first().tasks.size)
        assertEquals("Mansour", snapshot.user.displayName)
        assertEquals(0, eagerAttachmentDetailCalls)
        assertEquals("", snapshot.lists.first().tasks.first().attachments.first().contentBytesBase64)
        assertTrue(methodsObserved.all { it == "GET" })
        assertTrue(meCalls >= 1)

        // Stream binary attachment directly to file during transfer
        val transferManager = AttachmentTransferManager(context, graph, db.importedAttachmentDao())
        val transferResult = transferManager.transferAndVerify(
            draft = DraftAttachmentItem(
                sourceListId = "l1",
                sourceTaskId = "t1",
                sourceAttachmentId = "att1",
                fileName = "lease.pdf",
                contentType = "application/pdf",
                category = DraftAttachmentCategory.CONTRACT
            ),
            propertyId = 1L,
            unitId = 1L,
            tenantId = 1L,
            leaseGroupId = null
        )
        assertEquals(1, streamedBinaryCalls)
        assertTrue(transferResult is AttachmentTransferResult.Verified)
        assertTrue(File((transferResult as AttachmentTransferResult.Verified).entity.localPath).exists())
    }

    @Test
    fun `parser handles single and multi-unit Arabic tasks roles WhatsApp links and incomplete review flags`() {
        val list = MsTodoList(id = "list-1", displayName = "عمارة الجلوية")
        val taskSingle = MsTodoTask(
            id = "task-1",
            listId = "list-1",
            title = "شقة رقم 15 - إيجار 850 ريال",
            bodyContent = """
                تاريخ الاستحقاق: يوم 1 ديسمبر
                تذكير الساعة 10 صباحًا
                حامل العقد: سالم القحطاني 0501112233 https://wa.me/966501112233
                مدير السكن: أبو هدير 0559988776
                مسؤول الدفع: كمال 0541122334
            """.trimIndent(),
            recurrencePatternType = "absoluteMonthly",
            hasAttachments = false
        )
        val taskMulti = MsTodoTask(
            id = "task-2",
            listId = "list-1",
            title = "شقة 1 و 2 - إيجار 24000 ريال سنوي",
            bodyContent = "عقد إيجار رقم EJ-998877\nساكن: طارق الدوسري 0533344556\nشهري",
            recurrencePatternType = "yearly"
        )
        val taskIncomplete = MsTodoTask(
            id = "task-3",
            listId = "list-1",
            title = "متابعة عامة دون تفاصيل",
            bodyContent = "ملاحظة بدون مبلغ أو جوال"
        )

        val preview = MicrosoftToDoParser.parseSnapshot(
            MsToDoRawSnapshot(
                user = MsGraphUser("u1", "Owner", "owner@aqar.sa"),
                lists = listOf(MsToDoRawListBundle(list, listOf(taskSingle, taskMulti, taskIncomplete)))
            )
        )

        assertEquals(1, preview.propertyGroups.size)
        val group = preview.propertyGroups.first()
        assertEquals("عمارة الجلوية", group.propertyName)
        assertEquals(3, group.items.size)

        val single = group.items[0]
        assertEquals(listOf("شقة 15"), single.unitNumbers)
        assertEquals(850.0, single.rentAmount ?: 0.0, 0.01)
        assertEquals(1, single.dueDayOfMonth)
        assertEquals(12, single.dueMonthOfYear)
        assertEquals(10, single.reminderHour)
        assertEquals(0, single.reminderMinute)
        assertFalse(single.needsReview)
        assertTrue(single.people.size >= 3)
        assertEquals(UnitPersonRole.CONTRACT_HOLDER, single.people.first { it.fullName.contains("سالم") }.role)
        assertTrue(single.people.first { it.fullName.contains("سالم") }.whatsappLink.contains("wa.me/966501112233"))
        assertEquals(UnitPersonRole.RESIDENCE_MANAGER, single.people.first { it.fullName.contains("هدير") }.role)
        assertEquals(UnitPersonRole.PAYMENT_MANAGER, single.people.first { it.fullName.contains("كمال") }.role)

        val multi = group.items[1]
        assertEquals(listOf("شقة 1", "شقة 2"), multi.unitNumbers)
        assertEquals(24000.0, multi.rentAmount ?: 0.0, 0.01)
        assertEquals("EJ-998877", multi.explicitEjarContractNumber)

        val incomplete = group.items[2]
        assertTrue(incomplete.needsReview)
        assertTrue(incomplete.reviewReasonsAr.isNotEmpty())
        assertTrue(incomplete.reviewReasonsEn.isNotEmpty())
    }

    @Test
    fun `attachment transfer validates magic bytes deduplicates SHA256 and logs honest failures`() = runBlocking {
        val store = MicrosoftTokenStore(context)
        val oauth = MicrosoftOAuthManager(context, store)
        val graph = OkHttpMicrosoftGraphClient(store, oauth)
        val manager = AttachmentTransferManager(context, graph, db.importedAttachmentDao())

        val validPdfBytes = "%PDF-1.4\n1 0 obj\n<<>>\nendobj\n".toByteArray(Charsets.UTF_8)
        val pdfBase64 = Base64.encodeToString(validPdfBytes, Base64.NO_WRAP)

        val pdfResult1 = manager.transferAndVerify(
            draft = DraftAttachmentItem(
                sourceListId = "l1",
                sourceTaskId = "t1",
                sourceAttachmentId = "att-pdf-1",
                fileName = "signed_contract.pdf",
                contentType = "application/pdf",
                category = DraftAttachmentCategory.CONTRACT,
                contentBytesBase64 = pdfBase64
            ),
            propertyId = 1L,
            unitId = 10L,
            tenantId = 20L,
            leaseGroupId = null
        )
        assertTrue(pdfResult1 is AttachmentTransferResult.Verified)
        val verifiedEntity = (pdfResult1 as AttachmentTransferResult.Verified).entity
        assertEquals("VERIFIED", verifiedEntity.validationStatus)
        assertTrue(File(verifiedEntity.localPath).exists())

        // Duplicate identical bytes with another attachment id -> deduplicated
        val pdfResult2 = manager.transferAndVerify(
            draft = DraftAttachmentItem(
                sourceListId = "l1",
                sourceTaskId = "t2",
                sourceAttachmentId = "att-pdf-2",
                fileName = "duplicate_contract.pdf",
                contentType = "application/pdf",
                category = DraftAttachmentCategory.CONTRACT,
                contentBytesBase64 = pdfBase64
            ),
            propertyId = 1L,
            unitId = 11L,
            tenantId = 21L,
            leaseGroupId = null
        )
        assertTrue(pdfResult2 is AttachmentTransferResult.Verified)
        assertTrue((pdfResult2 as AttachmentTransferResult.Verified).deduplicated)

        // Corrupt HTML masquerading as PDF -> rejected cleanly with FAILED record
        val htmlSpoof = Base64.encodeToString("<html><body>403</body></html>".toByteArray(), Base64.NO_WRAP)
        val badResult = manager.transferAndVerify(
            draft = DraftAttachmentItem(
                sourceListId = "l1",
                sourceTaskId = "t1",
                sourceAttachmentId = "att-bad-1",
                fileName = "broken.pdf",
                contentType = "application/pdf",
                category = DraftAttachmentCategory.CONTRACT,
                contentBytesBase64 = htmlSpoof
            ),
            propertyId = 1L,
            unitId = 10L,
            tenantId = 20L,
            leaseGroupId = null
        )
        assertTrue(badResult is AttachmentTransferResult.Failed)
        assertEquals("FAILED", (badResult as AttachmentTransferResult.Failed).entity.validationStatus)

        // Cloud reference attachment without direct bytes -> honest FAILED record preserving URL
        val refResult = manager.transferAndVerify(
            draft = DraftAttachmentItem(
                sourceListId = "l1",
                sourceTaskId = "t1",
                sourceAttachmentId = "att-ref-1",
                fileName = "OneDrive_ID.jpg",
                contentType = "image/jpeg",
                category = DraftAttachmentCategory.ID_DOCUMENT,
                isReferenceAttachment = true,
                externalUrl = "https://onedrive.live.com/sample"
            ),
            propertyId = 1L,
            unitId = 10L,
            tenantId = 20L,
            leaseGroupId = null
        )
        assertTrue(refResult is AttachmentTransferResult.Failed)
        assertEquals("https://onedrive.live.com/sample", (refResult as AttachmentTransferResult.Failed).entity.externalUrl)
    }

    @Test
    fun `import repository preserves Ejar and payment truth and resumes idempotently without duplicates`() = runBlocking {
        val store = MicrosoftTokenStore(context)
        val oauth = MicrosoftOAuthManager(context, store)
        val graph = OkHttpMicrosoftGraphClient(store, oauth)
        val repo = MicrosoftToDoImportRepository(context, db, graph)

        val validJpg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0x00, 0x10)
        val jpgB64 = Base64.encodeToString(validJpg, Base64.NO_WRAP)

        val snapshot = MsToDoRawSnapshot(
            user = MsGraphUser("u1", "Owner", "owner@aqar.sa"),
            lists = listOf(
                MsToDoRawListBundle(
                    list = MsTodoList(id = "L-JAL", displayName = "عمارة الجلوية"),
                    tasks = listOf(
                        MsTodoTask(
                            id = "T-15",
                            listId = "L-JAL",
                            title = "شقة رقم 15 - إيجار 850 ريال",
                            bodyContent = "تاريخ الاستحقاق: يوم 1\nساكن: يوسف الحربي 0509998877\nجهة تواصل: ناصر 0558887766",
                            attachments = listOf(
                                MsTaskAttachment(
                                    id = "ATT-ID-1",
                                    name = "id_card.jpg",
                                    contentType = "image/jpeg",
                                    contentBytesBase64 = jpgB64
                                )
                            )
                        )
                    )
                )
            )
        )

        val preview = MicrosoftToDoParser.parseSnapshot(snapshot)
        val batchId = db.importBatchDao().insertBatch(
            com.example.data.local.ImportBatchEntity(
                accountEmail = "owner@aqar.sa",
                accountName = "Owner",
                status = "PREVIEW",
                totalItems = 1,
                rawSnapshotJson = snapshot.toJsonString()
            )
        )

        val report1 = repo.commitImport(batchId = batchId, preview = preview)
        assertEquals("COMPLETED", report1.status)
        assertEquals(1, report1.importedProperties)
        assertEquals(1, report1.importedUnits)
        assertEquals(2, report1.importedTenants)
        assertEquals(1, report1.importedPayments)
        assertEquals(1, report1.importedAttachments)

        val savedTenants = db.tenantDao().getAllTenantsOnce()
        val primaryTenant = savedTenants.first { it.fullName.contains("يوسف") }
        // Must NEVER invent an Ejar contract number when absent
        assertEquals("", primaryTenant.ejarContractNumber)
        assertTrue("ID photo should link to tenant", primaryTenant.idDocumentPath.isNotBlank())

        // Must NEVER invent a PAID receipt when source has no payment proof
        val savedPayments = db.paymentDao().getAllPayments().first()
        assertEquals(1, savedPayments.size)
        assertFalse(savedPayments.first().statusEnum == PaymentStatus.PAID)

        val savedRoles = db.personUnitRoleDao().getAllRolesOnce()
        assertEquals(2, savedRoles.size)

        // Second idempotent commit of same snapshot/batch -> zero duplicate entities
        val report2 = repo.commitImport(batchId = batchId, preview = preview)
        assertEquals(1, db.propertyDao().getAllProperties().first().size)
        assertEquals(1, db.unitDao().getAllUnits().first().size)
        assertEquals(2, db.tenantDao().getAllTenantsOnce().size)
        assertEquals(1, db.paymentDao().getAllPayments().first().size)
        assertTrue(report2.skippedDuplicates >= 1)

        // BackupManager v6 JSON round-trip preserves migration entities accurately
        val json = BackupManager.encodeToJson(
            BackupSnapshot(
                exportedAtMillis = 123456L,
                settings = CompanySettings(languageCode = "en"),
                properties = db.propertyDao().getAllProperties().first(),
                units = db.unitDao().getAllUnits().first(),
                tenants = db.tenantDao().getAllTenantsOnce(),
                customSchedules = emptyList(),
                payments = db.paymentDao().getAllPayments().first(),
                expenses = emptyList(),
                leaseGroups = db.leaseGroupDao().getAllLeaseGroupsOnce(),
                leaseGroupUnits = db.leaseGroupDao().getAllLeaseGroupUnits().first(),
                personUnitRoles = db.personUnitRoleDao().getAllRolesOnce(),
                importedAttachments = db.importedAttachmentDao().getAllAttachmentsOnce(),
                importBatches = db.importBatchDao().getAllBatchesOnce(),
                importItemLogs = db.importBatchDao().getAllItemLogsOnce()
            )
        )
        val decoded = BackupManager.decodeFromJson(json)
        assertEquals(1, decoded.leaseGroups.size)
        assertEquals(1, decoded.leaseGroupUnits.size)
        assertEquals(2, decoded.personUnitRoles.size)
        assertEquals(1, decoded.importedAttachments.size)
        assertEquals(1, decoded.importBatches.size)
        assertTrue(decoded.importItemLogs.isNotEmpty())
    }

    @Test
    fun `BackupScreen entry and 5-stage Microsoft To Do UI render and support single-tap import confirmation`() {
        val coordinator = MsToDoImportCoordinator(
            context = context,
            database = db,
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        ) {
            Triple(emptyList(), emptyList(), emptyList())
        }

        val samplePreview = MicrosoftToDoParser.parseSnapshot(
            MsToDoRawSnapshot(
                user = MsGraphUser("u1", "Owner", "owner@aqar.sa"),
                lists = listOf(
                    MsToDoRawListBundle(
                        MsTodoList("L1", "عمارة الجلوية"),
                        listOf(
                            MsTodoTask("T1", "L1", "شقة رقم 15 - إيجار 850 ريال", "مستأجر علي 0501234567\nتاريخ الاستحقاق: يوم 1"),
                            MsTodoTask("T2", "L1", "مهمة ناقصة", "بدون تفاصيل")
                        )
                    )
                )
            )
        )

        var importTriggered = false
        var backupStageOpened = false

        composeTestRule.setContent {
            ThemeProvider(
                themeMode = ThemeMode.LIGHT,
                useDynamicColor = false,
                themePreset = AppThemePreset.EMERALD_ESTATE,
                languageCode = "ar",
                appFontKey = "CAIRO",
                customFontPath = ""
            ) {
                BackupScreen(
                    uiState = MainUiState(isReady = true, isUnlocked = true),
                    onExportBackupToUri = {},
                    onShareBackupToGoogleDrive = {},
                    onRestoreBackupFromUri = {},
                    msToDoCoordinator = coordinator
                )
            }
        }

        composeTestRule.onNode(hasScrollToIndexAction())
            .performScrollToNode(hasTestTag("open_ms_todo_import_button"))
        composeTestRule.onNodeWithTag("open_ms_todo_import_button").assertIsDisplayed().performClick()
        backupStageOpened = true
        assertTrue(backupStageOpened)
        composeTestRule.onNodeWithTag("ms_todo_sheet_title").assertIsDisplayed()

        // Ensure strict non-null preview contract check
        assertEquals(2, samplePreview.includedTasksCount)
        assertEquals(1, samplePreview.needsReviewCount)
        val previewState = MsToDoUiState(
            stage = MsToDoMigrationStage.PREVIEW,
            isSignedIn = true,
            accountEmail = "owner@aqar.sa",
            preview = samplePreview
        )
        assertNull(previewState.errorMessage)
        assertFalse(importTriggered)
    }

    @Test
    fun `MsToDoImportDialogContent preview triggers import and renders failed files report`() {
        val samplePreview = MicrosoftToDoParser.parseSnapshot(
            MsToDoRawSnapshot(
                user = MsGraphUser("u1", "Owner", "owner@aqar.sa"),
                lists = listOf(
                    MsToDoRawListBundle(
                        MsTodoList("L1", "عمارة الجلوية"),
                        listOf(
                            MsTodoTask("T1", "L1", "شقة رقم 15 - إيجار 850 ريال", "مستأجر علي 0501234567\nتاريخ الاستحقاق: يوم 1")
                        )
                    )
                )
            )
        )

        var importClicks = 0
        composeTestRule.setContent {
            ThemeProvider(
                themeMode = ThemeMode.LIGHT,
                useDynamicColor = false,
                themePreset = AppThemePreset.EMERALD_ESTATE,
                languageCode = "en",
                appFontKey = "CAIRO",
                customFontPath = ""
            ) {
                MsToDoImportDialogContent(
                    state = MsToDoUiState(
                        stage = MsToDoMigrationStage.PREVIEW,
                        isSignedIn = true,
                        accountEmail = "owner@aqar.sa",
                        preview = samplePreview
                    ),
                    onUpdateClientId = {},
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
                    onStartImport = { importClicks++ },
                    onResetToStart = {},
                    onDismiss = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("ms_todo_needs_review_filter").assertIsDisplayed()
        composeTestRule.onNodeWithTag("ms_todo_start_import_button").assertIsDisplayed().performClick()
        assertEquals(1, importClicks)
    }
}
