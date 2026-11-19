package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.example.data.local.AppFontOption
import com.example.data.local.AvailableCurrencies
import com.example.data.local.CommunicationTemplateEntity
import com.example.data.local.CompanySettings
import com.example.data.local.ExpenseEntity
import com.example.data.local.MarketingOfferEntity
import com.example.data.local.PropertyCardColor
import com.example.data.local.PropertyEntity
import com.example.data.local.TaskEventEntity
import com.example.data.local.TenantEntity
import com.example.data.local.UserAccountEntity
import com.example.data.local.UserRole
import com.example.ui.theme.AppThemePreset
import com.example.ui.theme.EmeraldLightPalette
import com.example.ui.theme.EmeraldNightPalette
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.paletteForPreset
import com.example.ui.theme.resolvePropertyCardColors
import com.example.utils.BackupManager
import com.example.utils.BackupSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Aqar Plus", appName)
  }

  @Test
  fun `all theme presets support both light and dark modes`() {
    assertEquals(4, AppThemePreset.entries.size)
    assertEquals(AppThemePreset.EMERALD_ESTATE, AppThemePreset.fromKey("UNKNOWN_KEY"))
    assertEquals(AppThemePreset.EMERALD_ESTATE, AppThemePreset.fromKey("EMERALD_NIGHT"))
    assertEquals(AppThemePreset.EXECUTIVE_GOLD, AppThemePreset.fromKey("OBSIDIAN_GOLD"))
    assertEquals(ThemeMode.DARK, ThemeMode.fromKey("DARK"))

    AppThemePreset.entries.forEach { preset ->
      assertEquals(preset, AppThemePreset.fromKey(preset.name))
      assertFalse(paletteForPreset(preset, isDark = false).isDark)
      assertTrue(paletteForPreset(preset, isDark = true).isDark)
    }

    assertTrue(AppFontOption.entries.size >= 6)
    assertEquals(AppFontOption.CAIRO, AppFontOption.fromKey("INVALID_FONT"))
    assertTrue(AvailableCurrencies.any { it.symbol == "$" })
    assertTrue(AvailableCurrencies.any { it.symbol == "€" })
    assertTrue(AvailableCurrencies.first().altSymbols.contains("﷼"))
  }

  @Test
  fun `backup json v5 roundtrip preserves ejar utilities font prefs and user accounts`() {
    val snapshot = BackupSnapshot(
      exportedAtMillis = 123456789L,
      settings = CompanySettings(
        officeName = "مكتب الاختبار",
        currencyCode = "SAR",
        currencySymbol = "﷼",
        appFontKey = "TAJAWAL",
        customFontName = "MyCustomFont",
        leadRecipientPhone = "0550001122",
        leadGroupLink = "https://chat.whatsapp.com/test",
        receiptTemplateStyle = "EXECUTIVE_BORDERED",
        receiptShowLogo = false,
        receiptShowTaxInfo = true,
        receiptShowTenantPhone = false,
        receiptShowUnitDetails = true,
        receiptShowNotes = false,
        reportShowSummaryCards = true,
        reportShowExpensesSection = false,
        reportShowContractsSection = true
      ),
      properties = listOf(
        PropertyEntity(
          id = 1L,
          name = "برج الاختبار",
          location = "دبي",
          imagePath = "/tmp/building_1.jpg",
          cardColorKey = PropertyCardColor.SAGE.name
        )
      ),
      units = emptyList(),
      tenants = listOf(
        TenantEntity(
          id = 1L,
          fullName = "أحمد الاختبار",
          primaryPhone = "0551112233",
          ejarContractNumber = "EJ-55443322",
          leaseStartMillis = 1000L,
          leaseEndMillis = 2000L,
          rentAmount = 3500.0,
          securityDeposit = 2000.0,
          birthDateMillis = 900000000L,
          hasAc = true,
          includesElectricity = false,
          electricityMeterNumber = "ELEC-9001",
          includesWater = true,
          waterMeterNumber = "",
          isActive = false,
          evictionReason = "عدم سداد الإيجار",
          evictedAtMillis = 950000000L,
          extraDocumentsJoined = "/tmp/doc1.jpg|image/jpeg;;/tmp/doc2.pdf|application/pdf"
        )
      ),
      customSchedules = emptyList(),
      payments = emptyList(),
      expenses = listOf(ExpenseEntity(id = 1L, title = "صيانة مصعد", amount = 750.0, dateMillis = 123456789L)),
      marketingOffers = listOf(MarketingOfferEntity(id = 1L, title = "عرض وحدة 101", offerMessage = "شقة مميزة")),
      tasks = listOf(TaskEventEntity(id = 1L, title = "معاينة وحدة", dueDateMillis = 123456789L)),
      communicationTemplates = listOf(CommunicationTemplateEntity(id = 1L, title = "تذكير", body = "مرحباً {الاسم}")),
      userAccounts = listOf(
        UserAccountEntity(
          id = 1L,
          fullName = "عبدالله عبدالحميد",
          phone = "+966575161350",
          email = "aqarplus@gmail.com",
          role = UserRole.OWNER.name,
          isCurrent = true
        )
      )
    )
    val encoded = BackupManager.encodeToJson(snapshot)
    val decoded = BackupManager.decodeFromJson(encoded)
    assertEquals("مكتب الاختبار", decoded.settings.officeName)
    assertEquals("﷼", decoded.settings.currencySymbol)
    assertEquals("TAJAWAL", decoded.settings.appFontKey)
    assertEquals("MyCustomFont", decoded.settings.customFontName)
    assertEquals("0550001122", decoded.settings.leadRecipientPhone)
    assertEquals("https://chat.whatsapp.com/test", decoded.settings.leadGroupLink)
    assertEquals("EXECUTIVE_BORDERED", decoded.settings.receiptTemplateStyle)
    assertFalse(decoded.settings.receiptShowLogo)
    assertFalse(decoded.settings.receiptShowTenantPhone)
    assertFalse(decoded.settings.receiptShowNotes)
    assertFalse(decoded.settings.reportShowExpensesSection)
    assertEquals(1, decoded.properties.size)
    assertEquals("/tmp/building_1.jpg", decoded.properties.first().imagePath)
    assertEquals(PropertyCardColor.SAGE.name, decoded.properties.first().cardColorKey)
    val t = decoded.tenants.first()
    assertEquals("EJ-55443322", t.ejarContractNumber)
    assertTrue(t.hasAc)
    assertFalse(t.includesElectricity)
    assertEquals("ELEC-9001", t.electricityMeterNumber)
    assertTrue(t.includesWater)
    assertEquals(2000.0, t.securityDeposit, 0.01)
    assertEquals(900000000L, t.birthDateMillis)
    assertEquals("عدم سداد الإيجار", t.evictionReason)
    assertEquals(950000000L, t.evictedAtMillis)
    assertEquals(2, t.extraDocuments.size)
    assertEquals("/tmp/doc1.jpg" to "image/jpeg", t.extraDocuments[0])
    assertEquals("/tmp/doc2.pdf" to "application/pdf", t.extraDocuments[1])
    assertEquals(1, decoded.expenses.size)
    assertEquals(1, decoded.marketingOffers.size)
    assertEquals(1, decoded.tasks.size)
    assertEquals(1, decoded.communicationTemplates.size)
    assertEquals(1, decoded.userAccounts.size)
    assertEquals("عبدالله عبدالحميد", decoded.userAccounts.first().fullName)
    assertTrue(decoded.userAccounts.first().isCurrent)
  }

  private fun contrastRatio(fg: Color, bg: Color): Float {
    val l1 = fg.luminance()
    val l2 = bg.luminance()
    return (max(l1, l2) + 0.05f) / (min(l1, l2) + 0.05f)
  }

  @Test
  fun `property card colors stay calm and preserve high text contrast in light and dark modes`() {
    val defaultLight = resolvePropertyCardColors(PropertyCardColor.DEFAULT, EmeraldLightPalette)
    assertFalse(defaultLight.isCustom)
    assertEquals(EmeraldLightPalette.surface, defaultLight.container)

    listOf(EmeraldLightPalette, EmeraldNightPalette).forEach { palette ->
      PropertyCardColor.entries.filter { it != PropertyCardColor.DEFAULT }.forEach { option ->
        val resolved = resolvePropertyCardColors(option, palette)
        assertTrue(resolved.isCustom)
        val primaryContrast = contrastRatio(palette.textPrimary, resolved.container)
        val mutedContrast = contrastRatio(palette.textMuted, resolved.container)
        assertTrue("Primary contrast too low for ${option.name}: $primaryContrast", primaryContrast >= 7.0f)
        assertTrue("Muted contrast too low for ${option.name}: $mutedContrast", mutedContrast >= 3.8f)
      }
    }
  }
}
