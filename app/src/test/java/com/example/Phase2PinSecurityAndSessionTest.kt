package com.example

import android.app.Activity
import android.app.Application
import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.CompanySettings
import com.example.data.local.PropertyEntity
import com.example.data.local.SettingsDataStore
import com.example.security.AppSessionGuard
import com.example.security.PinChangeOutcome
import com.example.security.PinCredentialState
import com.example.security.PinSecurityEngine
import com.example.security.PinVerifyOutcome
import com.example.ui.MainViewModel
import com.example.ui.PinLockStatus
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.EmeraldEstateTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], qualifiers = "w412dp-h840dp")
class Phase2PinSecurityAndSessionTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var app: Application
    private lateinit var tempDir: File
    private val dataStoreScopes = mutableListOf<CoroutineScope>()
    private val activeViewModels = mutableListOf<MainViewModel>()

    @Before
    fun setUp() {
        AppDatabase.resetInstanceForTest()
        AppSessionGuard.reset()
        app = ApplicationProvider.getApplicationContext()
        tempDir = File(app.cacheDir, "pin_sec_test_${UUID.randomUUID()}").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        activeViewModels.forEach { vm ->
            val job = vm.viewModelScope.coroutineContext[Job]
            runCatching {
                val method = vm.javaClass.getDeclaredMethod("onCleared")
                method.isAccessible = true
                method.invoke(vm)
            }
            runCatching {
                runBlocking {
                    job?.children?.toList()?.forEach { it.cancel(); it.join() }
                }
            }
        }
        activeViewModels.clear()
        dataStoreScopes.forEach { it.cancel() }
        dataStoreScopes.clear()
        AppSessionGuard.reset()
        runCatching {
            androidx.work.WorkManager.getInstance(app).cancelAllWork().result.get()
        }
        AppDatabase.resetInstanceForTest()
        tempDir.deleteRecursively()
    }

    private fun newIsolatedDataStore(fileName: String = "prefs_${UUID.randomUUID()}.preferences_pb"): Pair<DataStore<Preferences>, File> {
        val file = File(tempDir, fileName)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        dataStoreScopes += scope
        val store = PreferenceDataStoreFactory.create(
            corruptionHandler = null,
            scope = scope,
            produceFile = { file }
        )
        return store to file
    }

    private fun newIsolatedSettingsStore(fileName: String = "prefs_${UUID.randomUUID()}.preferences_pb"): Pair<SettingsDataStore, File> {
        val (ds, file) = newIsolatedDataStore(fileName)
        return SettingsDataStore(app, ds) to file
    }

    private fun newViewModel(
        settingsStore: SettingsDataStore,
        clock: () -> Long = System::currentTimeMillis
    ): MainViewModel {
        val vm = MainViewModel.createForTest(app, settingsStore).also {
            it.setSecurityClockForTest(clock)
        }
        activeViewModels += vm
        return vm
    }

    private fun scrollToTag(tag: String) {
        composeTestRule.onAllNodes(hasScrollToIndexAction()).onFirst()
            .performScrollToNode(hasTestTag(tag))
        composeTestRule.waitForIdle()
    }

    private fun waitUntilCondition(timeoutMs: Long = 5_000L, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (predicate()) return
            Thread.sleep(25L)
        }
        assertTrue("Condition did not become true within ${timeoutMs}ms", predicate())
    }

    @Test
    fun `01_refuses_entry_when_pinEnabled_true_but_pin_credential_missing_or_blank`() = runBlocking {
        val (store, _) = newIsolatedSettingsStore()
        store.seedPinEnabledMissingCredentialForTest()

        val vm = newViewModel(store)
        waitUntilCondition { vm.uiState.value.isReady }

        assertFalse(vm.uiState.value.isUnlocked)
        assertEquals(PinCredentialState.CORRUPT_OR_MISSING, vm.uiState.value.pinCredentialState)
        assertEquals(PinLockStatus.PIN_CREDENTIAL_MISSING_OR_CORRUPT, vm.uiState.value.pinLockStatus)

        val verifyOutcome = store.verifyAndMigratePin("0000")
        assertTrue(verifyOutcome is PinVerifyOutcome.CredentialMissingOrCorrupt)

        vm.verifyPin("")
        vm.verifyPin("1234")
        composeTestRule.waitForIdle()
        Thread.sleep(150L)
        assertFalse(vm.uiState.value.isUnlocked)

        composeTestRule.setContent {
            EmeraldEstateTheme {
                val state = vm.uiState.collectAsStateWithLifecycle().value
                AuthScreen(
                    settings = state.settings,
                    pinError = state.pinError,
                    onClearPinError = vm::clearPinError,
                    onVerifyPin = vm::verifyPin,
                    onUnlockWithoutPin = vm::unlockWithoutPin,
                    onCompleteOnboarding = vm::completeOnboarding,
                    securityLoadError = state.securityLoadError,
                    securityLoadErrorMessage = state.securityLoadErrorMessage,
                    pinCredentialState = state.pinCredentialState,
                    pinLockoutRemainingMillis = state.pinLockoutRemainingMillis,
                    onRetrySecurityLoad = vm::retrySecurityLoad
                )
            }
        }
        composeTestRule.onNodeWithTag("auth_pin_corrupt_blocked").assertIsDisplayed()
        composeTestRule.onNodeWithTag("auth_pin_corrupt_retry_button").assertIsDisplayed()
        assertFalse(vm.uiState.value.isUnlocked)
    }

    @Test
    fun `02_unlockWithoutPin_is_refused_when_pinEnabled_true_and_allowed_only_when_pin_disabled`() = runBlocking {
        val (store, _) = newIsolatedSettingsStore()
        assertTrue(store.completeOnboarding("مالك", "مكتب", true, "2580"))

        val vmProtected = newViewModel(store)
        waitUntilCondition { vmProtected.uiState.value.isReady && vmProtected.uiState.value.settings.hasCompletedOnboarding }
        assertFalse(vmProtected.uiState.value.isUnlocked)

        vmProtected.unlockWithoutPin()
        Thread.sleep(150L)
        assertFalse("unlockWithoutPin MUST never unlock when PIN lock is enabled", vmProtected.uiState.value.isUnlocked)

        // With pinEnabled=false and onboarded=true, unlockWithoutPin should succeed cleanly after lock
        val (openStore, _) = newIsolatedSettingsStore()
        assertTrue(openStore.completeOnboarding("مالك", "مكتب", false, ""))
        val vmOpen = newViewModel(openStore)
        waitUntilCondition { vmOpen.uiState.value.isUnlocked }
        vmOpen.logout()
        waitUntilCondition { !vmOpen.uiState.value.isUnlocked }
        vmOpen.unlockWithoutPin()
        waitUntilCondition { vmOpen.uiState.value.isUnlocked }
        assertTrue(vmOpen.uiState.value.isUnlocked)
    }

    @Test
    fun `03_completeOnboarding_rejects_empty_or_invalid_pin_when_pinEnabled_true`() = runBlocking {
        val (store, _) = newIsolatedSettingsStore()
        val vm = newViewModel(store)
        waitUntilCondition { vm.uiState.value.isReady }

        assertFalse(store.completeOnboarding("مالك", "مكتب", true, ""))
        assertFalse(store.completeOnboarding("مالك", "مكتب", true, "12"))
        assertFalse(store.completeOnboarding("مالك", "مكتب", true, "abcd"))
        assertFalse(store.completeOnboarding("مالك", "مكتب", true, "١٢٣٤"))

        vm.completeOnboarding("مالك", "مكتب", true, "", false)
        Thread.sleep(150L)
        assertFalse(vm.uiState.value.isUnlocked)
        assertFalse(vm.uiState.value.settings.pinEnabled)
        assertFalse(vm.uiState.value.settings.hasCompletedOnboarding)

        vm.completeOnboarding("مالك", "مكتب", true, "99", false)
        Thread.sleep(150L)
        assertFalse(vm.uiState.value.isUnlocked)
        assertFalse(vm.uiState.value.settings.pinEnabled)

        // Valid 4 ASCII digits succeeds
        vm.completeOnboarding("مالك", "مكتب", true, "1357", false)
        waitUntilCondition { vm.uiState.value.isUnlocked && vm.uiState.value.settings.pinEnabled }
        assertTrue(vm.uiState.value.settings.hasPinConfigured)
    }

    @Test
    fun `04_disabling_pin_requires_current_pin_verification_and_settings_never_prefills_pin`() = runBlocking {
        val (store, _) = newIsolatedSettingsStore()
        assertTrue(store.completeOnboarding("مالك", "مكتب", true, "4829"))

        val vm = newViewModel(store)
        waitUntilCondition { vm.uiState.value.isReady && vm.uiState.value.settings.pinEnabled }
        vm.verifyPin("4829")
        waitUntilCondition { vm.uiState.value.isUnlocked }

        // Stored PIN is never leaked into CompanySettings
        assertEquals("", vm.uiState.value.settings.pinCode)
        assertTrue(vm.uiState.value.settings.hasPinConfigured)

        // Direct DataStore disable with wrong PIN fails
        assertTrue(store.disablePin("0000") is PinChangeOutcome.InvalidCurrentPin)
        assertTrue(store.disablePin("") is PinChangeOutcome.InvalidCurrentPin)
        assertTrue(vm.uiState.value.settings.pinEnabled)

        composeTestRule.setContent {
            EmeraldEstateTheme {
                val state = vm.uiState.collectAsStateWithLifecycle().value
                SettingsScreen(
                    settings = state.settings,
                    onSavePreferences = { _, _, _, _, _, _ -> },
                    onSelectFont = {},
                    onImportCustomFont = {},
                    onRemoveCustomFont = {},
                    onLockNow = vm::lockApp,
                    onLoadDemoData = {},
                    onClearAllData = {},
                    onEnablePin = { pin -> vm.enablePinSecurity(pin) },
                    onChangePin = { cur, next -> vm.changePinSecurity(cur, next) },
                    onDisablePin = { cur -> vm.disablePinSecurity(cur) },
                    pinSecurityError = state.pinOperationError,
                    pinLockoutRemainingMillis = state.pinLockoutRemainingMillis,
                    onClearPinSecurityError = vm::clearPinOperationError
                )
            }
        }
        composeTestRule.waitForIdle()

        // Stored PIN "4829" must never appear anywhere in Settings UI tree
        assertTrue(composeTestRule.onAllNodesWithText("4829", substring = true, useUnmergedTree = true).fetchSemanticsNodes().isEmpty())

        // Toggling switch off opens confirmation dialog requiring current PIN
        scrollToTag("settings_pin_lock_switch")
        composeTestRule.onNodeWithTag("settings_pin_lock_switch").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_disable_pin_dialog").assertIsDisplayed()

        // Enter wrong current PIN -> stays enabled and shows error
        composeTestRule.onNodeWithTag("settings_disable_pin_current_input").performTextInput("1111")
        composeTestRule.onNodeWithTag("settings_confirm_disable_pin_button").performClick()
        composeTestRule.waitForIdle()
        waitUntilCondition { vm.uiState.value.pinOperationError != null }
        assertTrue(vm.uiState.value.settings.pinEnabled)
        composeTestRule.onNodeWithTag("settings_disable_pin_error_text").assertIsDisplayed()

        // Replace with correct PIN via direct disable or dialog input -> disables cleanly
        vm.disablePinSecurity("4829")
        waitUntilCondition { !vm.uiState.value.settings.pinEnabled }
        assertFalse(vm.uiState.value.settings.hasPinConfigured)
    }

    @Test
    fun `05_changing_pin_requires_verifying_current_pin_before_persisting_new_hash`() = runBlocking {
        val (store, _) = newIsolatedSettingsStore()
        assertTrue(store.completeOnboarding("مالك", "مكتب", true, "1122"))

        val wrongChange = store.changePin(currentPin = "9999", newPin = "3344")
        assertTrue(wrongChange is PinChangeOutcome.InvalidCurrentPin)
        assertTrue(store.verifyAndMigratePin("1122") is PinVerifyOutcome.Unlocked)
        assertTrue(store.verifyAndMigratePin("3344") is PinVerifyOutcome.IncorrectPin)

        val validChange = store.changePin(currentPin = "1122", newPin = "3344")
        assertTrue(validChange is PinChangeOutcome.Success)
        assertTrue(store.verifyAndMigratePin("1122") is PinVerifyOutcome.IncorrectPin)
        assertTrue(store.verifyAndMigratePin("3344") is PinVerifyOutcome.Unlocked)
    }

    @Test
    fun `06_new_pin_stored_only_as_salted_pbkdf2_hash_without_plaintext_pinCode`() = runBlocking {
        val (storeA, _) = newIsolatedSettingsStore()
        val (storeB, _) = newIsolatedSettingsStore()

        assertTrue(storeA.completeOnboarding("مالك", "مكتب", false, ""))
        assertTrue(storeB.completeOnboarding("مالك", "مكتب", false, ""))

        assertTrue(storeA.enablePin("2468") is PinChangeOutcome.Success)
        assertTrue(storeB.enablePin("2468") is PinChangeOutcome.Success)

        val (legacyA, hashA) = storeA.readRawPinStorageForTest()
        val (legacyB, hashB) = storeB.readRawPinStorageForTest()

        assertTrue("Legacy plaintext PIN_CODE must NOT be stored", legacyA == null)
        assertTrue("Legacy plaintext PIN_CODE must NOT be stored", legacyB == null)
        assertFalse(hashA.isNullOrBlank())
        assertFalse(hashB.isNullOrBlank())
        assertTrue(hashA!!.startsWith("${PinSecurityEngine.HASH_VERSION_V1}:${PinSecurityEngine.DEFAULT_PBKDF2_ITERATIONS}:"))
        assertNotEquals("Same PIN must produce different hashes due to random 16-byte salts", hashA, hashB)
        assertTrue(PinSecurityEngine.verifyPinHash("2468", hashA))
        assertTrue(PinSecurityEngine.verifyPinHash("2468", hashB!!))
        assertFalse(PinSecurityEngine.verifyPinHash("2469", hashA))
    }

    @Test
    fun `07_legacy_plaintext_pin_authenticates_once_migrates_to_pbkdf2_and_deletes_legacy_pinCode`() = runBlocking {
        val (store, _) = newIsolatedSettingsStore()
        store.seedLegacyPlaintextPinForTest(plaintextPin = "4321")

        val (beforeLegacy, beforeHash) = store.readRawPinStorageForTest()
        assertEquals("4321", beforeLegacy)
        assertTrue(beforeHash.isNullOrBlank())

        val vm = newViewModel(store)
        waitUntilCondition { vm.uiState.value.isReady && vm.uiState.value.settings.hasCompletedOnboarding }
        assertEquals(PinCredentialState.LEGACY_PLAINTEXT, vm.uiState.value.pinCredentialState)
        assertFalse(vm.uiState.value.isUnlocked)

        vm.verifyPin("4321")
        waitUntilCondition { vm.uiState.value.isUnlocked && vm.uiState.value.pinCredentialState == PinCredentialState.HASHED_VALID }

        val (afterLegacy, afterHash) = store.readRawPinStorageForTest()
        assertTrue("Legacy plaintext PIN_CODE should be deleted after hash readback check", afterLegacy == null)
        assertFalse(afterHash.isNullOrBlank())
        assertTrue(PinSecurityEngine.verifyPinHash("4321", afterHash!!))

        // Lock and verify again strictly against PBKDF2 hash
        vm.lockApp()
        waitUntilCondition { !vm.uiState.value.isUnlocked }
        vm.verifyPin("4321")
        waitUntilCondition { vm.uiState.value.isUnlocked }
    }

    @Test
    fun `08_failed_migration_retains_legacy_pinCode_and_does_not_lock_out_user`() = runBlocking {
        val (store, _) = newIsolatedSettingsStore()
        store.seedLegacyPlaintextPinForTest(plaintextPin = "4321")
        store.forceMigrationReadbackFailureForTest = true

        val firstOutcome = store.verifyAndMigratePin("4321")
        assertTrue("First sign-in still succeeds despite migration write/readback failure", firstOutcome is PinVerifyOutcome.Unlocked)

        val (midLegacy, _) = store.readRawPinStorageForTest()
        assertEquals("Legacy PIN_CODE MUST stay intact when readback verification fails", "4321", midLegacy)

        // User clears transient write fault and retries later -> completes migration cleanly
        store.forceMigrationReadbackFailureForTest = false
        val secondOutcome = store.verifyAndMigratePin("4321")
        assertTrue(secondOutcome is PinVerifyOutcome.Unlocked)

        val (finalLegacy, finalHash) = store.readRawPinStorageForTest()
        assertTrue(finalLegacy == null)
        assertFalse(finalHash.isNullOrBlank())
        assertTrue(PinSecurityEngine.verifyPinHash("4321", finalHash!!))
    }

    @Test
    fun `09_bruteforce_rate_limiting_triggers_escalating_cooldown_and_resets_after_success`() = runBlocking {
        var nowMillis = 1_000_000_000L
        val (store, _) = newIsolatedSettingsStore()
        assertTrue(store.completeOnboarding("مالك", "مكتب", true, "7777"))

        // Attempts 1..4 -> IncorrectPin with countdown of remaining free tries
        for (i in 1..4) {
            val res = store.verifyAndMigratePin("0000", nowMillis)
            assertTrue("Attempt $i should be IncorrectPin", res is PinVerifyOutcome.IncorrectPin)
            assertEquals(5 - i, (res as PinVerifyOutcome.IncorrectPin).remainingFreeAttempts)
            assertEquals(0L, res.triggeredCooldownMillis)
        }

        // Attempt 5 -> triggers 30_000ms cooldown
        val res5 = store.verifyAndMigratePin("0000", nowMillis) as PinVerifyOutcome.IncorrectPin
        assertEquals(30_000L, res5.triggeredCooldownMillis)

        // Right PIN during cooldown must be blocked!
        val blockedCorrect = store.verifyAndMigratePin("7777", nowMillis + 5_000L)
        assertTrue(blockedCorrect is PinVerifyOutcome.CooldownActive)
        assertEquals(25_000L, (blockedCorrect as PinVerifyOutcome.CooldownActive).remainingMillis)

        // Advance past 30s -> 6th failure triggers 60s
        nowMillis += 31_000L
        val res6 = store.verifyAndMigratePin("0000", nowMillis) as PinVerifyOutcome.IncorrectPin
        assertEquals(60_000L, res6.triggeredCooldownMillis)

        // Advance past 60s -> 7th failure triggers 120s
        nowMillis += 61_000L
        val res7 = store.verifyAndMigratePin("0000", nowMillis) as PinVerifyOutcome.IncorrectPin
        assertEquals(120_000L, res7.triggeredCooldownMillis)

        // Advance past 120s -> 8th failure triggers 300s (max cap)
        nowMillis += 121_000L
        val res8 = store.verifyAndMigratePin("0000", nowMillis) as PinVerifyOutcome.IncorrectPin
        assertEquals(300_000L, res8.triggeredCooldownMillis)

        // Advance past 300s -> correct PIN unlocks and resets counter
        nowMillis += 301_000L
        assertTrue(store.verifyAndMigratePin("7777", nowMillis) is PinVerifyOutcome.Unlocked)
        val secAfterReset = store.readSecurityStateOnce() as com.example.data.local.SecuritySettingsLoadResult.Loaded
        assertEquals(0, secAfterReset.failedAttempts)

        // Single subsequent failure has 4 remaining tries before cooldown again
        val afterReset = store.verifyAndMigratePin("1111", nowMillis + 1_000L) as PinVerifyOutcome.IncorrectPin
        assertEquals(4, afterReset.remainingFreeAttempts)
        assertEquals(0L, afterReset.triggeredCooldownMillis)
    }

    @Test
    fun `10_cooldown_persists_across_viewmodel_recreation_and_screen_dismissal`() = runBlocking {
        var nowMillis = 2_000_000_000L
        val (store, _) = newIsolatedSettingsStore()
        assertTrue(store.completeOnboarding("مالك", "مكتب", true, "5555"))

        val vm1 = newViewModel(store) { nowMillis }
        waitUntilCondition { vm1.uiState.value.isReady && vm1.uiState.value.settings.hasCompletedOnboarding }

        repeat(5) {
            vm1.verifyPin("9999")
            Thread.sleep(60L)
        }
        waitUntilCondition { vm1.uiState.value.pinLockStatus == PinLockStatus.COOLDOWN_ACTIVE }
        assertTrue(vm1.uiState.value.pinLockoutRemainingMillis > 20_000L)

        // Recreate fresh MainViewModel pointing to same DataStore
        val vm2 = newViewModel(store) { nowMillis + 2_000L }
        waitUntilCondition { vm2.uiState.value.isReady && vm2.uiState.value.pinLockStatus == PinLockStatus.COOLDOWN_ACTIVE }
        assertTrue(vm2.uiState.value.pinLockoutRemainingMillis in 25_000L..29_000L)

        // Correct PIN must STILL be rejected on new ViewModel during active cooldown
        vm2.verifyPin("5555")
        Thread.sleep(100L)
        assertFalse(vm2.uiState.value.isUnlocked)
    }

    @Test
    fun `11_datastore_io_and_real_corruption_exceptions_fail_closed_without_bypass_or_wipe`() = runBlocking {
        // Part A: IOException fail-closed + non-destructive retry recovery
        val (ioStore, _) = newIsolatedSettingsStore()
        assertTrue(ioStore.completeOnboarding("مالك", "مكتب", true, "6420"))

        val db = AppDatabase.getInstance(app)
        db.propertyDao().insertProperty(PropertyEntity(name = "برج السلام", location = "الرياض", expectedUnitsCount = 4))
        assertEquals(1, db.propertyDao().getAllPropertiesOnce().size)

        ioStore.forceDataStoreReadErrorForTest = IOException("Simulated I/O failure")
        val vmIo = newViewModel(ioStore)
        waitUntilCondition { vmIo.uiState.value.isReady && vmIo.uiState.value.securityLoadError }

        assertFalse("Must stay locked on DataStore IOException", vmIo.uiState.value.isUnlocked)
        assertEquals(PinLockStatus.DATASTORE_READ_ERROR, vmIo.uiState.value.pinLockStatus)
        // Ensure zero data wipe occurred
        assertEquals(1, db.propertyDao().getAllPropertiesOnce().size)

        composeTestRule.setContent {
            EmeraldEstateTheme {
                val state = vmIo.uiState.collectAsStateWithLifecycle().value
                AuthScreen(
                    settings = state.settings,
                    pinError = state.pinError,
                    onClearPinError = vmIo::clearPinError,
                    onVerifyPin = vmIo::verifyPin,
                    onUnlockWithoutPin = vmIo::unlockWithoutPin,
                    onCompleteOnboarding = vmIo::completeOnboarding,
                    securityLoadError = state.securityLoadError,
                    securityLoadErrorMessage = state.securityLoadErrorMessage,
                    pinCredentialState = state.pinCredentialState,
                    pinLockoutRemainingMillis = state.pinLockoutRemainingMillis,
                    onRetrySecurityLoad = vmIo::retrySecurityLoad
                )
            }
        }
        composeTestRule.onNodeWithTag("auth_security_load_error").assertIsDisplayed()
        composeTestRule.onNodeWithTag("auth_security_retry_button").assertIsDisplayed()

        // Recover I/O fault and retry -> shows normal PIN lock, NOT onboarding, and DB stays intact
        ioStore.forceDataStoreReadErrorForTest = null
        composeTestRule.onNodeWithTag("auth_security_retry_button").performClick()
        waitUntilCondition { !vmIo.uiState.value.securityLoadError && vmIo.uiState.value.settings.pinEnabled }
        assertFalse(vmIo.uiState.value.isUnlocked)
        vmIo.verifyPin("6420")
        waitUntilCondition { vmIo.uiState.value.isUnlocked }
        assertEquals(1, db.propertyDao().getAllPropertiesOnce().size)

        // Part B: Real DataStore CorruptionException from corrupted .preferences_pb bytes
        val corruptFileName = "corrupt_${UUID.randomUUID()}.preferences_pb"
        File(tempDir, corruptFileName).writeBytes(byteArrayOf(0xFF.toByte(), 0x00, 0x13, 0x37, 0x7F, 0x42))
        val (corruptStore, diskFile) = newIsolatedSettingsStore(corruptFileName)
        val initialBytes = diskFile.readBytes()

        val vmCorrupt = newViewModel(corruptStore)
        waitUntilCondition { vmCorrupt.uiState.value.isReady && vmCorrupt.uiState.value.securityLoadError }
        assertFalse("Real CorruptionException MUST fail closed", vmCorrupt.uiState.value.isUnlocked)
        assertEquals(PinLockStatus.DATASTORE_READ_ERROR, vmCorrupt.uiState.value.pinLockStatus)
        assertTrue(diskFile.readBytes().contentEquals(initialBytes))
        assertEquals(1, db.propertyDao().getAllPropertiesOnce().size)
    }

    @Test
    fun `12_lifecycle_backgrounding_locks_session_and_resets_protected_navigation`() = runBlocking {
        val (store, _) = newIsolatedSettingsStore()
        assertTrue(store.completeOnboarding("مالك", "مكتب", true, "7391"))

        val vm = newViewModel(store)
        waitUntilCondition { vm.uiState.value.isReady && vm.uiState.value.settings.hasCompletedOnboarding }
        vm.verifyPin("7391")
        waitUntilCondition { vm.uiState.value.isUnlocked }

        val controller = Robolectric.buildActivity(MainActivity::class.java)
        val activity = controller.get()

        // Real backgrounding (onActivityStopped when !isChangingConfigurations)
        vm.dispatchLifecycleStoppedForTest(activity)
        waitUntilCondition { !vm.uiState.value.isUnlocked }
        assertFalse(vm.uiState.value.isUnlocked)

        // Returning to foreground must keep PIN lock active
        vm.dispatchLifecycleResumedForTest(activity)
        Thread.sleep(100L)
        assertFalse(vm.uiState.value.isUnlocked)

        // Wrong PIN fails; right PIN unlocks
        vm.verifyPin("0000")
        Thread.sleep(100L)
        assertFalse(vm.uiState.value.isUnlocked)

        vm.verifyPin("7391")
        waitUntilCondition { vm.uiState.value.isUnlocked }
    }

    @Test
    fun `13_configuration_change_rotation_does_not_spuriously_lock_session`() = runBlocking {
        val (store, _) = newIsolatedSettingsStore()
        assertTrue(store.completeOnboarding("مالك", "مكتب", true, "3141"))

        val vm = newViewModel(store)
        waitUntilCondition { vm.uiState.value.isReady && vm.uiState.value.settings.hasCompletedOnboarding }
        vm.verifyPin("3141")
        waitUntilCondition { vm.uiState.value.isUnlocked }

        val rotatingActivity = Robolectric.buildActivity(MainActivity::class.java).get()
        val changingCfgField = Activity::class.java.getDeclaredField("mChangingConfigurations").apply {
            isAccessible = true
        }
        changingCfgField.setBoolean(rotatingActivity, true)
        assertTrue(rotatingActivity.isChangingConfigurations)

        vm.dispatchLifecycleStoppedForTest(rotatingActivity)
        Thread.sleep(100L)
        assertTrue("Screen rotation must NOT lock an active session", vm.uiState.value.isUnlocked)
    }

    @Test
    fun `14_external_picker_and_share_flow_preserves_session_once_then_normal_background_locks_and_locked_session_stays_locked`() = runBlocking {
        val (store, _) = newIsolatedSettingsStore()
        assertTrue(store.completeOnboarding("مالك", "مكتب", true, "8642"))

        val vm = newViewModel(store)
        waitUntilCondition { vm.uiState.value.isReady && vm.uiState.value.settings.hasCompletedOnboarding }
        vm.verifyPin("8642")
        waitUntilCondition { vm.uiState.value.isUnlocked }

        val activity = Robolectric.buildActivity(MainActivity::class.java).get()

        // Case A: Launching an external file picker/chooser allows temporary stop->resume without spurious lock
        AppSessionGuard.markExternalFlowStarting()
        assertTrue(AppSessionGuard.hasActiveExternalTransition())
        vm.dispatchLifecycleStoppedForTest(activity)
        assertTrue("Returning from system file picker/share should not lock", vm.uiState.value.isUnlocked)

        vm.dispatchLifecycleResumedForTest(activity)
        assertFalse("Resuming consumes external transition token", AppSessionGuard.hasActiveExternalTransition())
        assertTrue(vm.uiState.value.isUnlocked)

        // Next background transition WITHOUT an external flow MUST lock normally
        vm.dispatchLifecycleStoppedForTest(activity)
        waitUntilCondition { !vm.uiState.value.isUnlocked }
        assertFalse(vm.uiState.value.isUnlocked)

        // Case B: Returning from an external flow while already LOCKED must NEVER unlock the app
        AppSessionGuard.markExternalFlowStarting()
        vm.dispatchLifecycleStoppedForTest(activity)
        vm.dispatchLifecycleResumedForTest(activity)
        assertFalse("Locked session must remain locked on external flow return", vm.uiState.value.isUnlocked)
    }

    @Test
    fun `15_auth_cooldown_ui_and_settings_change_pin_flow_work_end_to_end`() = runBlocking {
        var nowMillis = 3_000_000_000L
        val (store, _) = newIsolatedSettingsStore()
        assertTrue(store.completeOnboarding("مالك", "مكتب", true, "1212"))

        val vm = newViewModel(store) { nowMillis }
        waitUntilCondition { vm.uiState.value.isReady && vm.uiState.value.settings.pinEnabled }

        // Render AuthScreen and trigger 5 wrong PIN guesses -> shows lockout banner & disables keypad
        composeTestRule.setContent {
            EmeraldEstateTheme {
                val state = vm.uiState.collectAsStateWithLifecycle().value
                if (!state.isUnlocked) {
                    AuthScreen(
                        settings = state.settings,
                        pinError = state.pinError,
                        onClearPinError = vm::clearPinError,
                        onVerifyPin = vm::verifyPin,
                        onUnlockWithoutPin = vm::unlockWithoutPin,
                        onCompleteOnboarding = vm::completeOnboarding,
                        securityLoadError = state.securityLoadError,
                        securityLoadErrorMessage = state.securityLoadErrorMessage,
                        pinCredentialState = state.pinCredentialState,
                        pinLockoutRemainingMillis = state.pinLockoutRemainingMillis,
                        onRetrySecurityLoad = vm::retrySecurityLoad
                    )
                } else {
                    SettingsScreen(
                        settings = state.settings,
                        onSavePreferences = { _, _, _, _, _, _ -> },
                        onSelectFont = {},
                        onImportCustomFont = {},
                        onRemoveCustomFont = {},
                        onLockNow = vm::lockApp,
                        onLoadDemoData = {},
                        onClearAllData = {},
                        onEnablePin = { pin -> vm.enablePinSecurity(pin) },
                        onChangePin = { cur, next -> vm.changePinSecurity(cur, next) },
                        onDisablePin = { cur -> vm.disablePinSecurity(cur) },
                        pinSecurityError = state.pinOperationError,
                        pinLockoutRemainingMillis = state.pinLockoutRemainingMillis,
                        onClearPinSecurityError = vm::clearPinOperationError
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        repeat(5) {
            vm.verifyPin("0000")
            Thread.sleep(60L)
        }
        waitUntilCondition { vm.uiState.value.pinLockStatus == PinLockStatus.COOLDOWN_ACTIVE }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("pin_lockout_banner").assertIsDisplayed()

        // Advance clock past cooldown and unlock with 1212
        nowMillis += 31_000L
        vm.verifyPin("1212")
        waitUntilCondition { vm.uiState.value.isUnlocked }
        composeTestRule.waitForIdle()

        // Now SettingsScreen is displayed; change PIN 1212 -> 5678 through real UI inputs
        scrollToTag("settings_current_pin_input")
        composeTestRule.onNodeWithTag("settings_current_pin_input").performTextInput("1212")
        scrollToTag("settings_pin_input")
        composeTestRule.onNodeWithTag("settings_pin_input").performTextInput("5678")
        scrollToTag("settings_save_pin_button")
        composeTestRule.onNodeWithTag("settings_save_pin_button").performClick()
        waitUntilCondition {
            val (_, hash) = runBlocking { store.readRawPinStorageForTest() }
            !hash.isNullOrBlank() && PinSecurityEngine.verifyPinHash("5678", hash)
        }
        assertTrue(store.verifyAndMigratePin("5678", nowMillis) is PinVerifyOutcome.Unlocked)
        assertTrue(store.verifyAndMigratePin("1212", nowMillis) is PinVerifyOutcome.IncorrectPin)
    }
}
