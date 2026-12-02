package com.example

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.SettingsDataStore
import com.example.ui.MainViewModel
import com.example.ui.screens.LaunchSplashScreen
import com.example.ui.theme.EmeraldEstateTheme
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], qualifiers = "w412dp-h915dp")
class LaunchSplashScreenRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @After
    fun tearDown() {
        val context: Application = ApplicationProvider.getApplicationContext()
        runBlocking(Dispatchers.IO) {
            AppDatabase.getInstance(context).clearAllTables()
            SettingsDataStore(context).clearAllSettings()
        }
    }

    @Test
    fun `dark launch splash renders emblem wireframe title subtitle and spinner`() {
        composeTestRule.setContent {
            EmeraldEstateTheme(themeMode = ThemeMode.DARK, languageCode = "ar") {
                LaunchSplashScreen(isDark = true)
            }
        }

        composeTestRule.onNodeWithTag("launch_splash_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("launch_splash_emblem").assertIsDisplayed()
        composeTestRule.onNodeWithTag("launch_splash_title").assertIsDisplayed()
        composeTestRule.onNodeWithText("AqarPlus").assertIsDisplayed()
        composeTestRule.onNodeWithTag("launch_splash_subtitle").assertIsDisplayed()
        composeTestRule.onNodeWithText("Abdullah AbdulHamid").assertIsDisplayed()
        composeTestRule.onNodeWithTag("launch_splash_spinner").assertIsDisplayed()

        val emblemBounds = composeTestRule.onNodeWithTag("launch_splash_emblem").getUnclippedBoundsInRoot()
        val titleBounds = composeTestRule.onNodeWithTag("launch_splash_title").getUnclippedBoundsInRoot()
        val subtitleBounds = composeTestRule.onNodeWithTag("launch_splash_subtitle").getUnclippedBoundsInRoot()
        val spinnerBounds = composeTestRule.onNodeWithTag("launch_splash_spinner").getUnclippedBoundsInRoot()

        assertTrue("Emblem should sit above title", emblemBounds.bottom < titleBounds.top)
        assertTrue("Title should sit above subtitle", titleBounds.bottom <= subtitleBounds.top)
        assertTrue("Subtitle should sit above spinner", subtitleBounds.bottom < spinnerBounds.top)
        assertTrue("Spinner should have positive width", spinnerBounds.right > spinnerBounds.left)
    }

    @Test
    fun `light launch splash renders properly in rtl layout`() {
        composeTestRule.setContent {
            EmeraldEstateTheme(themeMode = ThemeMode.LIGHT, languageCode = "ar") {
                LaunchSplashScreen(isDark = false)
            }
        }

        composeTestRule.onNodeWithTag("launch_splash_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("launch_splash_emblem").assertIsDisplayed()
        composeTestRule.onNodeWithText("AqarPlus").assertIsDisplayed()
        composeTestRule.onNodeWithText("Abdullah AbdulHamid").assertIsDisplayed()
        composeTestRule.onNodeWithTag("launch_splash_spinner").assertIsDisplayed()
    }

    @Test
    fun `root displays branded launch splash during startup hold then enters app cleanly`() {
        val context: Application = ApplicationProvider.getApplicationContext()
        val vm = MainViewModel(context)

        composeTestRule.setContent {
            EmeraldEstateRoot(
                viewModel = vm,
                minimumSplashMs = 450L
            )
        }

        composeTestRule.onNodeWithTag("launch_splash_screen").assertIsDisplayed()
        composeTestRule.onNodeWithText("AqarPlus").assertIsDisplayed()
        composeTestRule.onNodeWithText("Abdullah AbdulHamid").assertIsDisplayed()

        composeTestRule.waitUntil(timeoutMillis = 8_000L) {
            composeTestRule.onAllNodesWithTag("launch_splash_screen", useUnmergedTree = true)
                .fetchSemanticsNodes().isEmpty()
        }
        assertTrue(
            composeTestRule.onAllNodesWithTag("launch_splash_screen", useUnmergedTree = true)
                .fetchSemanticsNodes().isEmpty()
        )
    }
}
