package com.example

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.CompanySettings
import com.example.data.local.CopiedMediaItem
import com.example.data.local.FailedMediaPick
import com.example.data.local.MarketingOfferEntity
import com.example.data.local.MediaBatchCopyResult
import com.example.data.local.OfferMediaHelper
import com.example.data.local.PropertyEntity
import com.example.data.local.PropertyRepository
import com.example.data.local.SettingsDataStore
import com.example.data.local.UnitEntity
import com.example.data.local.UnitStatus
import com.example.ui.MainUiState
import com.example.ui.screens.MarketingOfferFormSheet
import com.example.ui.screens.MarketingScreen
import com.example.ui.theme.EmeraldEstateTheme
import com.example.utils.BackupManager
import com.example.utils.BackupSnapshot
import com.example.utils.ReportExporter
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h840dp")
class MarketingOfferMediaSharingRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var repository: PropertyRepository
    private val tempFiles = mutableListOf<File>()

    private fun resetFileProviderCache() {
        runCatching {
            val field = androidx.core.content.FileProvider::class.java.getDeclaredField("sCache")
            field.isAccessible = true
            val cache = field.get(null) as? MutableMap<*, *>
            cache?.clear()
        }
    }

    @Before
    fun setup() {
        resetFileProviderCache()
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = PropertyRepository(context, db, SettingsDataStore(context))
    }

    @After
    fun tearDown() {
        db.close()
        tempFiles.forEach { runCatching { it.delete() } }
        resetFileProviderCache()
    }

    private fun createTempMediaFile(
        dir: File,
        name: String,
        bytes: ByteArray = ByteArray(64) { (it + 1).toByte() }
    ): File {
        dir.mkdirs()
        val f = File(dir, name)
        f.writeBytes(bytes)
        tempFiles.add(f)
        return f
    }

    @Suppress("DEPRECATION")
    private fun extractStreamUris(intent: Intent): List<Uri> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java) ?: emptyList()
        } else {
            intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM) ?: emptyList()
        }
    }

    @Suppress("DEPRECATION")
    private fun extractSingleStreamUri(intent: Intent): Uri? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            intent.getParcelableExtra(Intent.EXTRA_STREAM)
        }
    }

    @Test
    fun `copyOrderedMediaUris preserves mixed photo and multi video order without filename collisions and reports invalid files`() = runBlocking {
        val srcDir = File(context.cacheDir, "pick_src_${System.nanoTime()}").apply { mkdirs() }
        val img1 = createTempMediaFile(srcDir, "unit_front.jpg")
        val vid1 = createTempMediaFile(srcDir, "walkthrough_1.mp4")
        val img2 = createTempMediaFile(srcDir, "living_room.png")
        val vid2 = createTempMediaFile(srcDir, "balcony_tour.mov")
        val emptyImg = createTempMediaFile(srcDir, "broken_zero.jpg", ByteArray(0))
        val badDoc = createTempMediaFile(srcDir, "notes.txt", "plain text".toByteArray())
        val missingFile = File(srcDir, "does_not_exist.jpg")

        val uris = listOf(
            Uri.fromFile(img1),
            Uri.fromFile(vid1),
            Uri.fromFile(emptyImg),
            Uri.fromFile(img2),
            Uri.fromFile(missingFile),
            Uri.fromFile(badDoc),
            Uri.fromFile(vid2)
        )

        val result = repository.copyOrderedMediaUris(uris, "offer_media")

        // Valid files preserved strictly in picker order: img1 -> vid1 -> img2 -> vid2
        assertEquals(4, result.copiedItems.size)
        assertEquals(false, result.copiedItems[0].isVideo)
        assertEquals(true, result.copiedItems[1].isVideo)
        assertEquals(false, result.copiedItems[2].isVideo)
        assertEquals(true, result.copiedItems[3].isVideo)

        // All filenames must be unique (no timestamp collision overwrite)
        val copiedPaths = result.copiedItems.map { it.filePath }
        assertEquals(4, copiedPaths.toSet().size)
        copiedPaths.forEach { path ->
            val file = File(path)
            assertTrue("Expected copied file to exist: $path", file.exists())
            assertTrue("Expected non-empty file: $path", file.length() > 0L)
            tempFiles.add(file)
        }

        // Invalid files reported clearly without crashing or dropping valid ones
        assertEquals(3, result.failedItems.size)
        assertTrue(result.failedItems.any { it.displayName.contains("broken_zero") })
        assertTrue(result.failedItems.any { it.displayName.contains("does_not_exist") })
        assertTrue(result.failedItems.any { it.displayName.contains("notes.txt") })
    }

    @Test
    fun `prepareOfferShareIntent builds ordered SEND_MULTIPLE with content URIs clipData and promotional text`() {
        val docsDir = File(context.filesDir, "documents").apply { mkdirs() }
        val img1 = createTempMediaFile(docsDir, "offer_img_1.jpg")
        val vid1 = createTempMediaFile(docsDir, "offer_vid_1.mp4")
        val img2 = createTempMediaFile(docsDir, "offer_img_2.png")
        val vid2 = createTempMediaFile(docsDir, "offer_vid_2.mp4")
        val offerMessage = "شقة فاخرة 4 غرف بإطلالة مميزة\nالإيجار السنوي: 45,000 ر.س"

        val mediaOrder = listOf(
            img1.absolutePath,
            vid1.absolutePath,
            img2.absolutePath,
            vid2.absolutePath
        )

        val prep = ReportExporter.prepareOfferShareIntent(
            context = context,
            message = offerMessage,
            mediaPaths = mediaOrder
        )

        val errMsg = (prep as? ReportExporter.OfferSharePreparation.AttachmentError)?.message
        assertTrue("Expected WithMedia but got $prep ($errMsg)", prep is ReportExporter.OfferSharePreparation.WithMedia)
        val withMedia = prep as ReportExporter.OfferSharePreparation.WithMedia
        assertEquals(4, withMedia.items.size)

        val intent = withMedia.baseIntent
        assertEquals(Intent.ACTION_SEND_MULTIPLE, intent.action)
        assertEquals("*/*", intent.type)
        assertEquals(offerMessage, intent.getStringExtra(Intent.EXTRA_TEXT))
        assertFalse(intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty().contains("/data/"))
        assertTrue((intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0)

        val extraMimes = intent.getStringArrayExtra(Intent.EXTRA_MIME_TYPES)?.toList().orEmpty()
        assertTrue(extraMimes.contains("image/jpeg"))
        assertTrue(extraMimes.contains("video/mp4"))
        assertTrue(extraMimes.contains("image/png"))

        val uris = extractStreamUris(intent)
        assertEquals(4, uris.size)
        uris.forEachIndexed { idx, uri ->
            assertEquals("content", uri.scheme)
            assertTrue("URI should map to FileProvider authority", uri.authority == "${context.packageName}.fileprovider")
            assertTrue("URI[$idx] should preserve exact file name", uri.toString().contains(File(mediaOrder[idx]).name))
        }

        // ClipData must also include all URIs in exact same order for messaging app URI permission grant propagation
        val clip = intent.clipData
        assertNotNull(clip)
        assertEquals(4, clip!!.itemCount)
        for (i in 0 until 4) {
            assertEquals(uris[i], clip.getItemAt(i).uri)
        }
    }

    @Test
    fun `prepareOfferShareIntent for single video uses ACTION_SEND with video mime and content URI`() {
        val docsDir = File(context.filesDir, "documents").apply { mkdirs() }
        val vid = createTempMediaFile(docsDir, "offer_vid_single.mp4")
        val text = "جولة فيديو للوحدة 301"

        val prep = ReportExporter.prepareOfferShareIntent(
            context = context,
            message = text,
            mediaPaths = listOf(vid.absolutePath)
        )

        val errMsg = (prep as? ReportExporter.OfferSharePreparation.AttachmentError)?.message
        assertTrue("Expected WithMedia for single video but got $prep ($errMsg)", prep is ReportExporter.OfferSharePreparation.WithMedia)
        val intent = (prep as ReportExporter.OfferSharePreparation.WithMedia).baseIntent
        assertEquals(Intent.ACTION_SEND, intent.action)
        assertEquals("video/mp4", intent.type)
        assertEquals(text, intent.getStringExtra(Intent.EXTRA_TEXT))
        val uri = extractSingleStreamUri(intent)
        assertNotNull(uri)
        assertEquals("content", uri!!.scheme)
        assertNotNull(intent.clipData)
        assertEquals(uri, intent.clipData!!.getItemAt(0).uri)
    }

    @Test
    fun `shareOfferToWhatsApp refuses silent text-only fallback when any attachment is missing, empty, or plain URL`() {
        val docsDir = File(context.filesDir, "documents").apply { mkdirs() }
        val validImg = createTempMediaFile(docsDir, "offer_img_ok.jpg")
        val zeroByteVid = createTempMediaFile(docsDir, "offer_vid_empty.mp4", ByteArray(0))
        val missingPath = File(docsDir, "missing_photo.jpg").absolutePath
        val urlPath = "https://example.com/photo.jpg"

        val app = ApplicationProvider.getApplicationContext<Application>()

        // Case 1: Mix of valid image + missing photo
        val missingResult = ReportExporter.shareOfferToWhatsApp(
            context = context,
            message = "عرض مميز",
            mediaPaths = listOf(validImg.absolutePath, missingPath)
        )
        assertTrue(missingResult is ReportExporter.OfferShareResult.AttachmentFailure)
        assertNull("Should NOT start text-only intent when attachment fails", Shadows.shadowOf(app).nextStartedActivity)

        // Case 2: 0-byte video
        val emptyResult = ReportExporter.shareOfferToWhatsApp(
            context = context,
            message = "عرض مميز",
            mediaPaths = listOf(zeroByteVid.absolutePath)
        )
        assertTrue(emptyResult is ReportExporter.OfferShareResult.AttachmentFailure)
        assertNull(Shadows.shadowOf(app).nextStartedActivity)

        // Case 3: Plain HTTP/HTTPS link treated as invalid media attachment
        val urlResult = ReportExporter.shareOfferToWhatsApp(
            context = context,
            message = "عرض مميز",
            mediaPaths = listOf(urlPath)
        )
        assertTrue(urlResult is ReportExporter.OfferShareResult.AttachmentFailure)
        assertNull(Shadows.shadowOf(app).nextStartedActivity)
    }

    @Test
    fun `shareOfferToWhatsApp and shareOfferToChooser launch messaging intents with ordered media URIs`() {
        val docsDir = File(context.filesDir, "documents").apply { mkdirs() }
        val img = createTempMediaFile(docsDir, "wa_img.jpg")
        val vid = createTempMediaFile(docsDir, "wa_vid.mp4")

        val app = ApplicationProvider.getApplicationContext<Application>()
        val shadowPm = Shadows.shadowOf(context.packageManager)
        val waComponent = ComponentName("com.whatsapp", "com.whatsapp.ShareActivity")
        shadowPm.addActivityIfNotPresent(waComponent)
        val mediaFilter = IntentFilter(Intent.ACTION_SEND_MULTIPLE).apply {
            addCategory(Intent.CATEGORY_DEFAULT)
            addDataType("*/*")
            addDataType("image/*")
            addDataType("video/*")
        }
        shadowPm.addIntentFilterForActivity(waComponent, mediaFilter)

        val message = "عرض خاص عبر واتساب"
        val waResult = ReportExporter.shareOfferToWhatsApp(
            context = context,
            message = message,
            mediaPaths = listOf(img.absolutePath, vid.absolutePath),
            targetPhone = "0551234567"
        )

        assertTrue("Expected WhatsApp share Success but got $waResult", waResult is ReportExporter.OfferShareResult.Success)
        val waSuccess = waResult as ReportExporter.OfferShareResult.Success
        assertEquals(2, waSuccess.attachedCount)
        assertEquals("com.whatsapp", waSuccess.targetPackage)

        val startedWa = Shadows.shadowOf(app).nextStartedActivity
        assertNotNull(startedWa)
        assertEquals("com.whatsapp", startedWa.`package`)
        assertEquals(Intent.ACTION_SEND_MULTIPLE, startedWa.action)
        assertEquals(message, startedWa.getStringExtra(Intent.EXTRA_TEXT))
        assertEquals("966551234567@s.whatsapp.net", startedWa.getStringExtra("jid"))
        assertEquals(2, extractStreamUris(startedWa).size)

        // Now verify Chooser flow for Telegram / Messenger / generic messaging apps
        val chooserResult = ReportExporter.shareOfferToChooser(
            context = context,
            message = message,
            mediaPaths = listOf(vid.absolutePath, img.absolutePath)
        )
        assertTrue(chooserResult is ReportExporter.OfferShareResult.Success)
        val startedChooser = Shadows.shadowOf(app).nextStartedActivity
        assertNotNull(startedChooser)
        assertEquals(Intent.ACTION_CHOOSER, startedChooser.action)

        @Suppress("DEPRECATION")
        val wrapped = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            startedChooser.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
        } else {
            startedChooser.getParcelableExtra(Intent.EXTRA_INTENT)
        }
        assertNotNull(wrapped)
        assertEquals(Intent.ACTION_SEND_MULTIPLE, wrapped!!.action)
        val chooserUris = extractStreamUris(wrapped)
        assertEquals(2, chooserUris.size)
        // Order reversed intentionally (vid then img) and preserved
        assertTrue(chooserUris[0].toString().contains("wa_vid.mp4"))
        assertTrue(chooserUris[1].toString().contains("wa_img.jpg"))
    }

    @Test
    fun `MarketingOfferEntity and BackupManager preserve orderedMediaPaths and multi video fields`() {
        val entity = MarketingOfferEntity(
            id = 5L,
            title = "فيلا سكنية",
            offerMessage = "تفاصيل الفيلا",
            photoPathsJoined = "/tmp/p1.jpg|/tmp/p2.png",
            videoPath = "/tmp/v1.mp4|/tmp/v2.mov",
            orderedMediaPathsJoined = "/tmp/v1.mp4|/tmp/p1.jpg|/tmp/v2.mov|/tmp/p2.png"
        )
        assertEquals(2, entity.photoPaths.size)
        assertEquals(2, entity.videoPaths.size)
        assertEquals(
            listOf("/tmp/v1.mp4", "/tmp/p1.jpg", "/tmp/v2.mov", "/tmp/p2.png"),
            entity.orderedMediaPaths
        )

        val snapshot = BackupSnapshot(
            exportedAtMillis = 12345L,
            settings = CompanySettings(),
            properties = emptyList(),
            units = emptyList(),
            tenants = emptyList(),
            customSchedules = emptyList(),
            payments = emptyList(),
            expenses = emptyList(),
            marketingOffers = listOf(entity)
        )
        val decoded = BackupManager.decodeFromJson(BackupManager.encodeToJson(snapshot))
        assertEquals(1, decoded.marketingOffers.size)
        assertEquals(entity.orderedMediaPathsJoined, decoded.marketingOffers.first().orderedMediaPathsJoined)
        assertEquals(entity.videoPath, decoded.marketingOffers.first().videoPath)
        assertEquals(entity.orderedMediaPaths, decoded.marketingOffers.first().orderedMediaPaths)

        // Legacy fallback without orderedMediaPathsJoined
        val legacy = MarketingOfferEntity(
            title = "عرض قديم",
            offerMessage = "نص قديم",
            photoPathsJoined = "/tmp/a.jpg|/tmp/b.jpg",
            videoPath = "/tmp/v.mp4",
            orderedMediaPathsJoined = ""
        )
        assertEquals(listOf("/tmp/a.jpg", "/tmp/b.jpg", "/tmp/v.mp4"), legacy.orderedMediaPaths)
        assertTrue(OfferMediaHelper.isVideoPath("/tmp/offer_vid_12345"))
    }

    @Test
    fun `MarketingOfferFormSheet reorders and saves photos and multiple videos accurately`() {
        val docsDir = File(context.filesDir, "documents").apply { mkdirs() }
        val img1 = createTempMediaFile(docsDir, "form_img_1.jpg")
        val vid1 = createTempMediaFile(docsDir, "form_vid_1.mp4")
        val img2 = createTempMediaFile(docsDir, "form_img_2.jpg")
        val vid2 = createTempMediaFile(docsDir, "form_vid_2.mp4")

        val initialOffer = MarketingOfferEntity(
            id = 12L,
            title = "عرض برج النخيل",
            offerMessage = "عرض مميز للتأجير",
            photoPathsJoined = "${img1.absolutePath}|${img2.absolutePath}",
            videoPath = "${vid1.absolutePath}|${vid2.absolutePath}",
            orderedMediaPathsJoined = "${img1.absolutePath}|${vid1.absolutePath}|${img2.absolutePath}|${vid2.absolutePath}"
        )

        var savedOffer: MarketingOfferEntity? = null

        composeTestRule.setContent {
            EmeraldEstateTheme {
                MarketingOfferFormSheet(
                    existing = initialOffer,
                    properties = listOf(PropertyEntity(id = 1L, name = "برج النخيل", location = "الرياض")),
                    units = listOf(UnitEntity(id = 10L, propertyId = 1L, unitNumber = "101", status = UnitStatus.VACANT.name, rentAmount = 3500.0)),
                    currency = "ر.س",
                    officeName = "مكتب النخبة",
                    onCopyDocumentUri = { _, _, _ -> },
                    onDismiss = {},
                    onSave = { savedOffer = it }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("offer_ordered_media_list").assertIsDisplayed()

        // Move index 0 (img1) down -> order becomes [vid1, img1, img2, vid2]
        composeTestRule.onNodeWithTag("offer_media_move_down_0").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        // Move index 3 (vid2) up -> order becomes [vid1, img1, vid2, img2]
        composeTestRule.onNodeWithTag("offer_media_move_up_3").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("save_offer_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        val saved = savedOffer ?: error("Expected saved offer")
        assertEquals(
            listOf(vid1.absolutePath, img1.absolutePath, vid2.absolutePath, img2.absolutePath),
            saved.orderedMediaPaths
        )
        assertEquals(listOf(vid1.absolutePath, vid2.absolutePath), saved.videoPaths)
        assertEquals(listOf(img1.absolutePath, img2.absolutePath), saved.photoPaths)
    }

    @Test
    fun `MarketingScreen displays clear error dialog when sharing offer with broken or missing media file`() {
        val docsDir = File(context.filesDir, "documents").apply { mkdirs() }
        val validImg = createTempMediaFile(docsDir, "ok_pic.jpg")
        val missingVid = File(docsDir, "deleted_video.mp4").absolutePath

        val brokenOffer = MarketingOfferEntity(
            id = 99L,
            title = "عرض مع ملف محذوف",
            offerMessage = "شقة للإيجار",
            photoPathsJoined = validImg.absolutePath,
            videoPath = missingVid,
            orderedMediaPathsJoined = "${validImg.absolutePath}|$missingVid"
        )

        composeTestRule.setContent {
            EmeraldEstateTheme {
                MarketingScreen(
                    uiState = MainUiState(
                        marketingOffers = listOf(brokenOffer)
                    ),
                    onCopyDocumentUri = { _, _, _ -> },
                    onSaveOffer = {},
                    onDeleteOffer = {},
                    onConvertLeadToTenant = { _, _ -> },
                    onOpenCompanyInfo = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("marketing_tab_offers").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("share_offer_whatsapp_99").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        // Clear Arabic error dialog must appear, allowing user to edit/fix attachments instead of silent text-only send
        composeTestRule.onNodeWithTag("offer_share_error_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("fix_offer_media_button").assertIsDisplayed()
        composeTestRule.onNodeWithText("تعديل المرفقات").assertIsDisplayed()
    }
}
