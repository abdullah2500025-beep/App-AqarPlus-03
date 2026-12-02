package com.example

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.CompanySettings
import com.example.data.local.PaymentCategory
import com.example.data.local.PaymentEntity
import com.example.data.local.PaymentStatus
import com.example.data.local.PropertyEntity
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
import com.example.utils.BackupManager
import com.example.utils.BackupProgressUpdate
import com.example.utils.BackupSnapshot
import com.example.utils.Formatters
import org.junit.Assert.assertEquals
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

        val subMetricsBounds = composeTestRule.onNodeWithTag("hero_submetrics_row").getUnclippedBoundsInRoot()
        val channelBounds = composeTestRule.onNodeWithTag("hero_curve_channel").getUnclippedBoundsInRoot()
        val dividerBounds = composeTestRule.onNodeWithTag("hero_footer_divider").getUnclippedBoundsInRoot()

        assertTrue(
            "Curve channel top (${channelBounds.top}) must start at or below submetrics bottom (${subMetricsBounds.bottom})",
            channelBounds.top >= subMetricsBounds.bottom - 1.dp
        )
        assertTrue(
            "Curve channel bottom (${channelBounds.bottom}) must end above footer divider (${dividerBounds.top})",
            channelBounds.bottom <= dividerBounds.top + 1.dp
        )
        assertTrue(
            "Curve channel must reserve dedicated vertical band (>= 34.dp), got ${channelBounds.height}",
            channelBounds.height >= 34.dp
        )

        // Verify HeroChartGeometry places every plotted point & radar blip inside [plotTopOverride, plotBottomOverride]
        val stats = HeroDashboardStatsCalculator.computePeriodStats(HeroPeriodKind.MONTHLY, payments, nowMillis = now)
        val channelTopPx = channelBounds.top.value + 5f
        val channelBottomPx = channelBounds.bottom.value - 5f
        val layout = HeroChartGeometry.computeLayout(
            width = 1000f,
            height = 650f,
            periodStats = stats,
            metrics = DashboardMetrics(),
            currency = "ر.س",
            isRtl = true,
            isEn = false,
            plotTopOverride = channelTopPx,
            plotBottomOverride = channelBottomPx
        )
        assertEquals(channelTopPx, layout.plotTop, 0.01f)
        assertEquals(channelBottomPx, layout.plotBottom, 0.01f)
        layout.points.forEach { pt ->
            assertTrue(pt.collectedOffset.y in channelBounds.top.value..channelBounds.bottom.value)
            assertTrue(pt.pendingOffset.y in channelBounds.top.value..channelBounds.bottom.value)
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
}
