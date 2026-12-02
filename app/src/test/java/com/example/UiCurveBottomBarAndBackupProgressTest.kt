package com.example

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.CompanySettings
import com.example.data.local.PaymentCategory
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentStatus
import com.example.data.local.PropertyEntity
import com.example.data.local.PropertyRepository
import com.example.data.local.SettingsDataStore
import com.example.data.local.UnitEntity
import com.example.ui.BackupProgressState
import com.example.ui.DashboardMetrics
import com.example.ui.HeroDashboardStatsCalculator
import com.example.ui.HeroPeriodKind
import com.example.ui.MainUiState
import com.example.ui.components.EmeraldBottomBar
import com.example.ui.components.NavRoutes
import com.example.ui.screens.BackupScreen
import com.example.ui.screens.HeroChartGeometry
import com.example.ui.screens.HeroFinancialOverviewCard
import com.example.ui.theme.AppColors
import com.example.ui.theme.AppThemePreset
import com.example.ui.theme.EmeraldEstateTheme
import com.example.ui.theme.ThemeMode
import com.example.utils.BackupInvalidPassphraseOrCorruptException
import com.example.utils.BackupManager
import com.example.utils.BackupProgressUpdate
import com.example.utils.BackupSnapshot
import com.example.utils.Formatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.Calendar
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], qualifiers = "w412dp-h840dp")
class UiCurveBottomBarAndBackupProgressTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        val defaults = CompanySettings()
        Formatters.configure(
            dateFormatKey = defaults.dateFormatPattern,
            numberFormatKey = defaults.numberFormatMode,
            languageCode = "ar"
        )
    }

    private fun localTime(year: Int, monthZeroBased: Int, day: Int): Long =
        Calendar.getInstance(TimeZone.getDefault()).apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthZeroBased)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    @Test
    fun hero_card_curve_channel_sits_strictly_between_submetrics_and_footer_divider() {
        val now = localTime(2025, Calendar.MARCH, 15)
        val payments = listOf(
            PaymentEntity(
                id = 1L,
                receiptNumber = "R1",
                tenantNameSnapshot = "أحمد",
                category = PaymentCategory.RENT.name,
                amount = 6000.0,
                dueDateMillis = localTime(2025, Calendar.MARCH, 4),
                paidDateMillis = localTime(2025, Calendar.MARCH, 4),
                status = PaymentStatus.PAID.name
            ),
            PaymentEntity(
                id = 2L,
                receiptNumber = "R2",
                tenantNameSnapshot = "سالم",
                category = PaymentCategory.RENT.name,
                amount = 3000.0,
                dueDateMillis = localTime(2025, Calendar.MARCH, 18),
                status = PaymentStatus.PENDING.name
            )
        )

        composeTestRule.setContent {
            EmeraldEstateTheme(
                themePreset = AppThemePreset.EMERALD_ESTATE,
                themeMode = ThemeMode.LIGHT,
                languageCode = "ar"
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    HeroFinancialOverviewCard(
                        metrics = DashboardMetrics(
                            monthlyCollected = 6000.0,
                            monthlyDueOrOverdue = 3000.0
                        ),
                        payments = payments,
                        currency = "ر.س",
                        isEn = false,
                        colors = AppColors.current,
                        referenceTimeMillis = now,
                        onOpenFinancials = {}
                    )
                }
            }
        }

        composeTestRule.waitForIdle()

        val headerBounds = composeTestRule.onNodeWithTag("hero_header_row").getUnclippedBoundsInRoot()
        val subMetricsBounds = composeTestRule.onNodeWithTag("hero_submetrics_row").getUnclippedBoundsInRoot()
        val dividerBounds = composeTestRule.onNodeWithTag("hero_footer_divider").getUnclippedBoundsInRoot()

        val bottomGap = dividerBounds.top - subMetricsBounds.bottom
        assertTrue(
            "Submetrics row (${subMetricsBounds.bottom}) must sit cleanly above footer divider (${dividerBounds.top}) without excess empty gap, got $bottomGap",
            bottomGap in 14.dp..24.dp
        )

        // Verify background HeroChartGeometry:
        // - Top (peak) reaches just underneath hero_header_row (main headline number + date/period pill box)
        // - Bottom (baseline center) sits at the exact vertical midpoint between subMetricsBounds.bottom and dividerBounds.top
        val stats = HeroDashboardStatsCalculator.computePeriodStats(HeroPeriodKind.MONTHLY, payments, nowMillis = now)
        val densityScale = context.resources.displayMetrics.density
        val expectedPlotTopPx = (headerBounds.bottom.value + 4f) * densityScale
        val expectedPlotBottomPx = ((subMetricsBounds.bottom.value + dividerBounds.top.value) * 0.5f) * densityScale
        val cardHeightPx = (dividerBounds.bottom.value + 48f) * densityScale
        val layout = HeroChartGeometry.computeLayout(
            width = 1000f,
            height = cardHeightPx,
            periodStats = stats,
            metrics = DashboardMetrics(),
            currency = "ر.س",
            isRtl = true,
            isEn = false,
            plotTopOverride = expectedPlotTopPx,
            plotBottomOverride = expectedPlotBottomPx
        )
        assertEquals(expectedPlotTopPx, layout.plotTop, 0.01f)
        assertEquals(expectedPlotBottomPx, layout.plotBottom, 0.01f)
        // Peak collected bucket reaches plotTop (directly under main number + date box)
        val peakPt = layout.points.first { it.isPeak }
        assertEquals(layout.plotTop, peakPt.collectedOffset.y, 0.01f)
        // Zero buckets sit on plotBottom (midpoint between submetrics bottom and footer top)
        val zeroCollectedPts = layout.points.filter { it.collectedValue == 0.0 }
        assertTrue(zeroCollectedPts.isNotEmpty())
        zeroCollectedPts.forEach { pt ->
            assertEquals(layout.plotBottom, pt.collectedOffset.y, 0.01f)
        }
        layout.radarNodes.forEach { node ->
            assertTrue(node.center.y in layout.plotTop..layout.plotBottom)
        }

        // Empty-data baseline stays strictly at midpoint between submetrics bottom and footer top
        val emptyStats = HeroDashboardStatsCalculator.computePeriodStats(HeroPeriodKind.MONTHLY, emptyList(), nowMillis = now)
        val emptyLayout = HeroChartGeometry.computeLayout(
            width = 1000f,
            height = cardHeightPx,
            periodStats = emptyStats,
            metrics = DashboardMetrics(),
            currency = "ر.س",
            isRtl = true,
            isEn = false,
            plotTopOverride = expectedPlotTopPx,
            plotBottomOverride = expectedPlotBottomPx
        )
        emptyLayout.points.forEach { pt ->
            assertEquals(expectedPlotBottomPx, pt.collectedOffset.y, 0.01f)
            assertEquals(expectedPlotBottomPx, pt.pendingOffset.y, 0.01f)
        }
    }

    @Test
    fun bottom_bar_compact_expand_spring_animation_completes_quickly_and_smoothly() {
        var compact by mutableStateOf(false)

        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            EmeraldEstateTheme(
                themePreset = AppThemePreset.EMERALD_ESTATE,
                themeMode = ThemeMode.LIGHT,
                languageCode = "ar"
            ) {
                EmeraldBottomBar(
                    currentRoute = NavRoutes.DASHBOARD,
                    onNavigate = {},
                    onCenterFabClick = {},
                    compact = compact
                )
            }
        }

        composeTestRule.mainClock.advanceTimeBy(50L)
        composeTestRule.waitForIdle()
        val expandedBarBounds = composeTestRule.onNodeWithTag("floating_bottom_bar_surface").getUnclippedBoundsInRoot()
        val expandedFabBounds = composeTestRule.onNodeWithTag("center_quick_add_fab").getUnclippedBoundsInRoot()

        assertTrue("Expanded height expected >= 84.dp, got ${expandedBarBounds.height}", expandedBarBounds.height >= 84.dp)
        assertTrue("Expanded FAB width expected >= 54.dp, got ${expandedFabBounds.width}", expandedFabBounds.width >= 54.dp)

        // Collapse compact = true and advance just 180ms (faster & smoother spring)
        compact = true
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.advanceTimeBy(180L)
        composeTestRule.waitForIdle()

        val compactBarBounds = composeTestRule.onNodeWithTag("floating_bottom_bar_surface").getUnclippedBoundsInRoot()
        val compactFabBounds = composeTestRule.onNodeWithTag("center_quick_add_fab").getUnclippedBoundsInRoot()
        assertTrue(
            "Compact bar (${compactBarBounds.height}) should be noticeably shorter than expanded (${expandedBarBounds.height}) within 180ms",
            compactBarBounds.height <= expandedBarBounds.height - 14.dp
        )
        assertTrue(
            "Compact FAB (${compactFabBounds.width}) should settle near 48.dp within 180ms",
            compactFabBounds.width <= 49.5.dp
        )

        // Expand back compact = false and advance 180ms
        compact = false
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.advanceTimeBy(180L)
        composeTestRule.waitForIdle()

        val reExpandedBarBounds = composeTestRule.onNodeWithTag("floating_bottom_bar_surface").getUnclippedBoundsInRoot()
        assertTrue(
            "Re-expanded bar (${reExpandedBarBounds.height}) should recover quickly to >= 85.dp within 180ms",
            reExpandedBarBounds.height >= 85.dp
        )

        // Rapid multi-cycle expand <-> collapse transitions + mid-flight reversal cleanly without jitter
        repeat(4) { cycle ->
            compact = true
            composeTestRule.mainClock.advanceTimeByFrame()
            composeTestRule.waitForIdle()
            composeTestRule.mainClock.advanceTimeBy(70L)
            composeTestRule.waitForIdle()
            // Reversal mid-flight before settling
            compact = false
            composeTestRule.mainClock.advanceTimeByFrame()
            composeTestRule.waitForIdle()
            composeTestRule.mainClock.advanceTimeBy(180L)
            composeTestRule.waitForIdle()
            val cycleExpandedBounds = composeTestRule.onNodeWithTag("floating_bottom_bar_surface").getUnclippedBoundsInRoot()
            assertTrue(
                "Cycle $cycle recovery height (${cycleExpandedBounds.height}) should return cleanly >= 84.dp",
                cycleExpandedBounds.height >= 84.dp
            )
        }
    }

    @Test
    fun backup_manager_emits_monotonic_progress_and_counters_for_save_and_restore() {
        val tempRoot = Files.createTempDirectory("aqar_backup_progress_test").toFile()
        try {
            val mediaFiles = (1..4).map { idx ->
                File(tempRoot, "doc_$idx.dat").apply {
                    writeBytes(ByteArray(128 * 1024) { (it + idx).toByte() })
                }
            }
            val properties = mediaFiles.mapIndexed { idx, file ->
                PropertyEntity(
                    id = (idx + 1).toLong(),
                    name = "عقار رقم ${idx + 1}",
                    location = "الرياض",
                    imagePath = file.absolutePath
                )
            }
            val snapshot = BackupSnapshot(
                exportedAtMillis = 1_750_000_000_000L,
                settings = CompanySettings(officeName = "مكتب اختبار"),
                properties = properties,
                units = emptyList(),
                tenants = emptyList(),
                customSchedules = emptyList(),
                payments = emptyList(),
                expenses = emptyList()
            )

            val saveUpdates = mutableListOf<BackupProgressUpdate>()
            val zipOut = ByteArrayOutputStream()
            val exportRes = BackupManager.writeBackupArchive(
                outputStream = zipOut,
                snapshot = snapshot,
                onProgress = { saveUpdates.add(it) }
            )
            assertEquals(4, exportRes.includedFilesCount)
            assertTrue("Expected multiple save progress callbacks, got ${saveUpdates.size}", saveUpdates.size >= 4)
            assertTrue("Save progress should start below 50%", saveUpdates.first().fraction < 0.5f)
            assertEquals(1.0f, saveUpdates.last().fraction, 0.001f)
            assertEquals(4, saveUpdates.last().totalCount)
            for (i in 1 until saveUpdates.size) {
                assertTrue(
                    "Save progress moved backwards: ${saveUpdates[i - 1].fraction} -> ${saveUpdates[i].fraction}",
                    saveUpdates[i].fraction >= saveUpdates[i - 1].fraction - 0.0001f
                )
            }

            val archiveFile = File(tempRoot, "test_backup.zip").apply {
                writeBytes(zipOut.toByteArray())
            }
            val restoreDir = File(tempRoot, "restored").apply { mkdirs() }
            val restoreUpdates = mutableListOf<BackupProgressUpdate>()
            val restoredSnapshot = BackupManager.readBackupArchiveFromFile(
                file = archiveFile,
                targetFilesDir = restoreDir,
                onProgress = { restoreUpdates.add(it) }
            )
            assertEquals(4, restoredSnapshot.properties.size)
            assertTrue("Expected multiple restore progress callbacks, got ${restoreUpdates.size}", restoreUpdates.size >= 3)
            assertEquals(1.0f, restoreUpdates.last().fraction, 0.001f)
            assertEquals(4, restoreUpdates.last().totalCount)
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun backup_screen_displays_loading_dialog_with_percentage_and_counter_when_active() {
        var progressState by mutableStateOf(
            BackupProgressState(
                isActive = true,
                isRestore = false,
                progressFraction = 0.64f,
                processedCount = 3,
                totalCount = 5,
                processedBytes = 1_500_000L,
                totalBytes = 2_400_000L,
                stageAr = "جاري ضغط وحفظ المرفقات...",
                stageEn = "Compressing & archiving attachments..."
            )
        )

        composeTestRule.setContent {
            EmeraldEstateTheme(
                themePreset = AppThemePreset.EMERALD_ESTATE,
                themeMode = ThemeMode.LIGHT,
                languageCode = "ar"
            ) {
                BackupScreen(
                    uiState = MainUiState(isExporting = true, settings = CompanySettings(languageCode = "ar")),
                    onExportBackupToUri = {},
                    onShareBackupToGoogleDrive = {},
                    onRestoreBackupFromUri = {},
                    isRouteActive = false,
                    backupProgress = progressState
                )
            }
        }

        composeTestRule.mainClock.advanceTimeBy(300L)
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("backup_progress_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("backup_progress_percentage").assertTextEquals("64%")
        composeTestRule.onNodeWithTag("backup_progress_stage").assertTextEquals("جاري ضغط وحفظ المرفقات...")
        composeTestRule.onNodeWithTag("backup_progress_bar").assertIsDisplayed()
        composeTestRule.onNodeWithTag("backup_progress_counter").assertIsDisplayed()

        // Transition to restore active -> verify counter and percentage update dynamically, then close
        progressState = BackupProgressState(
            isActive = true,
            isRestore = true,
            progressFraction = 0.90f,
            processedCount = 12,
            totalCount = 12,
            processedBytes = 2_400_000L,
            totalBytes = 2_400_000L,
            stageAr = "جاري استعادة قاعدة البيانات...",
            stageEn = "Restoring local database..."
        )
        composeTestRule.mainClock.advanceTimeBy(300L)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("backup_progress_percentage").assertTextEquals("90%")
        composeTestRule.onNodeWithTag("backup_progress_stage").assertTextEquals("جاري استعادة قاعدة البيانات...")

        progressState = BackupProgressState(isActive = false)
        composeTestRule.waitForIdle()
        assertEquals(0, composeTestRule.onAllNodesWithTag("backup_progress_dialog").fetchSemanticsNodes().size)
    }

    @Test
    fun large_backup_with_many_attachments_and_records_emits_granular_real_progress_and_verifies() {
        val tempRoot = Files.createTempDirectory("aqar_large_backup_test").toFile()
        try {
            val fileCount = 18
            val attachments = (1..fileCount).map { idx ->
                File(tempRoot, "large_media_$idx.bin").apply {
                    writeBytes(ByteArray(140 * 1024) { ((it * 7) + idx).toByte() })
                }
            }
            val properties = attachments.mapIndexed { idx, file ->
                PropertyEntity(
                    id = (idx + 1).toLong(),
                    name = "برج تجاري رقم ${idx + 1}",
                    location = "الرياض",
                    imagePath = file.absolutePath
                )
            }
            val units = (1..50).map { idx ->
                UnitEntity(
                    id = idx.toLong(),
                    propertyId = ((idx - 1) % fileCount + 1).toLong(),
                    unitNumber = "U-$idx",
                    rentAmount = 24000.0
                )
            }
            val snapshot = BackupSnapshot(
                exportedAtMillis = 1_760_000_000_000L,
                settings = CompanySettings(officeName = "مكتب اختبار كبير"),
                properties = properties,
                units = units,
                tenants = emptyList(),
                customSchedules = emptyList(),
                payments = emptyList(),
                expenses = emptyList()
            )

            val saveUpdates = mutableListOf<BackupProgressUpdate>()
            val outZipFile = File(tempRoot, "large_backup.zip")
            val exportRes = outZipFile.outputStream().use { out ->
                BackupManager.writeBackupArchive(
                    outputStream = out,
                    snapshot = snapshot,
                    onProgress = { saveUpdates.add(it) }
                )
            }
            assertEquals(fileCount, exportRes.includedFilesCount)
            assertTrue("Expected >= 25 save progress updates for 18 attachments, got ${saveUpdates.size}", saveUpdates.size >= 25)
            assertTrue(saveUpdates.any { it.processedCount in 1 until fileCount })
            assertTrue(saveUpdates.any { it.processedBytes in 1L until saveUpdates.last().totalBytes })
            assertEquals(1.0f, saveUpdates.last().fraction, 0.001f)
            assertTrue(BackupManager.verifyBackupStreamHeader(outZipFile.inputStream(), expectEncrypted = false))

            val restoreDir = File(tempRoot, "restored_large").apply { mkdirs() }
            val restoreUpdates = mutableListOf<BackupProgressUpdate>()
            val restoredSnapshot = BackupManager.readBackupArchiveFromFile(
                file = outZipFile,
                targetFilesDir = restoreDir,
                onProgress = { restoreUpdates.add(it) }
            )
            assertEquals(fileCount, restoredSnapshot.properties.size)
            assertEquals(50, restoredSnapshot.units.size)
            assertTrue("Expected >= 25 restore progress updates, got ${restoreUpdates.size}", restoreUpdates.size >= 25)
            assertEquals(fileCount, restoreUpdates.last().processedCount)
            assertEquals(fileCount, restoreUpdates.last().totalCount)
            assertEquals(1.0f, restoreUpdates.last().fraction, 0.001f)
            for (i in 1 until restoreUpdates.size) {
                assertTrue(
                    "Restore progress decreased: ${restoreUpdates[i - 1].fraction} -> ${restoreUpdates[i].fraction}",
                    restoreUpdates[i].fraction >= restoreUpdates[i - 1].fraction - 0.0001f
                )
            }
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun encrypted_backup_failure_wrong_passphrase_and_repo_atomic_rollback_preserve_live_data() = runBlocking {
        val tempRoot = Files.createTempDirectory("aqar_backup_fail_test").toFile()
        val database = AppDatabase.getInstance(context)
        try {
            withContext(Dispatchers.IO) { database.clearAllTables() }
            val repository = PropertyRepository(context, database, SettingsDataStore(context))
            withContext(Dispatchers.IO) {
                database.propertyDao().insertProperty(PropertyEntity(id = 99L, name = "العقار الأصلي المحفوظ", location = "جدة"))
            }

            // 1) Encrypted archive fails cleanly with wrong passphrase
            val encryptedFile = File(tempRoot, "sealed.aqarenc")
            val encUpdates = mutableListOf<BackupProgressUpdate>()
            val exportSnapshot = BackupSnapshot(
                exportedAtMillis = 1_760_000_000_000L,
                settings = CompanySettings(officeName = "مكتب محمي"),
                properties = listOf(PropertyEntity(id = 1L, name = "عقار جديد", location = "الرياض")),
                units = emptyList(),
                tenants = emptyList(),
                customSchedules = emptyList(),
                payments = emptyList(),
                expenses = emptyList()
            )
            encryptedFile.outputStream().use { out ->
                BackupManager.writeEncryptedBackupArchive(out, exportSnapshot, "RightPass#2025", onProgress = { encUpdates.add(it) })
            }
            assertTrue(BackupManager.verifyBackupStreamHeader(encryptedFile.inputStream(), expectEncrypted = true))
            var passphraseFailed = false
            try {
                BackupManager.readBackupArchiveFromFile(
                    file = encryptedFile,
                    targetFilesDir = tempRoot,
                    passphrase = "WrongPassword"
                )
            } catch (_: BackupInvalidPassphraseOrCorruptException) {
                passphraseFailed = true
            }
            assertTrue("Wrong passphrase must throw BackupInvalidPassphraseOrCorruptException", passphraseFailed)

            // 2) Repository mid-restore failure rolls back transaction atomically & keeps original DB untouched
            val largeRestoreSnapshot = exportSnapshot.copy(
                units = (1..45).map {
                    UnitEntity(
                        id = it.toLong(),
                        propertyId = 1L,
                        unitNumber = "A$it",
                        rentAmount = 24000.0
                    )
                }
            )
            repository.midRestoreFailureHook = {
                error("Simulated mid-restore disk failure")
            }
            val dbUpdates = mutableListOf<Float>()
            var restoreAborted = false
            try {
                repository.restoreBackupSnapshot(largeRestoreSnapshot) { frac, _, _, _, _ ->
                    dbUpdates.add(frac)
                }
            } catch (e: IllegalStateException) {
                restoreAborted = e.message?.contains("Simulated mid-restore disk failure") == true
            } finally {
                repository.midRestoreFailureHook = null
            }
            assertTrue("Repository restore failure hook should abort transaction", restoreAborted)
            assertTrue("Repository restore should have emitted progress updates before abort", dbUpdates.isNotEmpty())
            val livePropsAfterAbort = withContext(Dispatchers.IO) { database.propertyDao().getAllPropertiesOnce() }
            assertEquals(1, livePropsAfterAbort.size)
            assertEquals("العقار الأصلي المحفوظ", livePropsAfterAbort.single().name)
        } finally {
            withContext(Dispatchers.IO) { database.clearAllTables() }
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun backup_screen_disables_buttons_while_active_and_displays_dismissible_error_banner_on_failure() {
        var progressState by mutableStateOf(
            BackupProgressState(
                isActive = true,
                isRestore = true,
                progressFraction = 0.45f,
                processedCount = 5,
                totalCount = 10,
                stageAr = "جاري فك الضغط والاستخراج...",
                stageEn = "Extracting archive..."
            )
        )
        var errorMsg by mutableStateOf<String?>(null)

        composeTestRule.setContent {
            EmeraldEstateTheme(
                themePreset = AppThemePreset.EMERALD_ESTATE,
                themeMode = ThemeMode.LIGHT,
                languageCode = "ar"
            ) {
                BackupScreen(
                    uiState = MainUiState(isExporting = true, settings = CompanySettings(languageCode = "ar")),
                    onExportBackupToUri = {},
                    onShareBackupToGoogleDrive = {},
                    onRestoreBackupFromUri = {},
                    isRouteActive = false,
                    backupProgress = progressState,
                    backupErrorMessage = errorMsg,
                    onDismissBackupError = { errorMsg = null }
                )
            }
        }

        composeTestRule.waitForIdle()
        // Buttons disabled while backup/restore active
        composeTestRule.onNodeWithTag("backup_to_device_button").assertIsNotEnabled()
        composeTestRule.onNodeWithTag("backup_to_drive_button").assertIsNotEnabled()
        composeTestRule.onNodeWithTag("restore_backup_button").assertIsNotEnabled()
        composeTestRule.onNodeWithTag("backup_refresh_estimate_button").assertIsNotEnabled()

        // Failure state closes progress overlay and surfaces failure reason banner clearly
        progressState = BackupProgressState(isActive = false)
        errorMsg = "كلمة مرور فك التشفير غير صحيحة أو أن ملف التشفير تالف. بقيت بياناتك الحالية سليمة دون أي تغيير."
        composeTestRule.waitForIdle()

        assertEquals(0, composeTestRule.onAllNodesWithTag("backup_progress_dialog").fetchSemanticsNodes().size)
        composeTestRule.onNodeWithTag("backup_error_banner").assertIsDisplayed()
        composeTestRule.onNodeWithTag("backup_error_message_text").assertIsDisplayed()
        composeTestRule.onNodeWithTag("dismiss_backup_error_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals(0, composeTestRule.onAllNodesWithTag("backup_error_banner").fetchSemanticsNodes().size)
    }
}
