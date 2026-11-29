package com.example

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.test.core.app.ApplicationProvider
import com.example.domain.model.QualityMode
import com.example.domain.model.StickerType
import com.example.engine.AnimatedWebpMuxer
import com.example.engine.BackgroundCutoutProcessor
import com.example.engine.MohPackIntelligence
import com.example.engine.WhatsAppStickerBridge
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MohEnginesRobolectricTest {

    private fun createSubjectBitmap(centerColor: Int = Color.RED, bgColor: Int = Color.WHITE): Bitmap {
        val bmp = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(bgColor)
        val paint = Paint().apply { color = centerColor }
        canvas.drawCircle(64f, 64f, 34f, paint)
        return bmp
    }

    @Test
    fun `animated webp muxer builds valid multi-frame RIFF WEBP`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val frames = listOf(
            createSubjectBitmap(Color.RED),
            createSubjectBitmap(Color.BLUE),
            createSubjectBitmap(Color.GREEN)
        ).map { src ->
            val scaled = Bitmap.createScaledBitmap(src, 512, 512, true)
            src.recycle()
            scaled
        }
        val outFile = File(app.cacheDir, "test_anim.webp")
        val ok = AnimatedWebpMuxer.muxFramesToFile(frames, 120, 75, outFile)
        frames.forEach { it.recycle() }

        assertTrue(ok)
        val info = AnimatedWebpMuxer.inspectWebp(outFile)
        assertTrue(info.isValidWebp)
        assertTrue(info.isAnimated)
        assertEquals(512, info.width)
        assertEquals(512, info.height)
        assertEquals(3, info.frameCount)
        assertEquals(360, info.totalDurationMs)
    }

    @Test
    fun `auto background removal clears border and keeps subject`() {
        val src = createSubjectBitmap(centerColor = Color.rgb(184, 29, 51), bgColor = Color.WHITE)
        val cutout = BackgroundCutoutProcessor.autoRemoveBackground(src, sensitivity = 35)
        assertEquals(0, (cutout.getPixel(2, 2) ushr 24) and 0xFF)
        assertTrue(((cutout.getPixel(64, 64) ushr 24) and 0xFF) > 200)
        src.recycle()
        cutout.recycle()
    }

    @Test
    fun `repository, whatsapp validation, duplicate detection, repair, zip roundtrip, and 24h trash purge work`() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val container = AppContainer(app)

        val pack1 = container.repository.createPack("Pack Rose", "MOH HOUTAROU")
        val qe = container.qualityEngine

        // Add 3 static stickers (with #1 and #2 identical for duplicate check)
        val bmp1 = createSubjectBitmap(Color.RED)
        val bmp3 = createSubjectBitmap(Color.CYAN)
        val f1 = container.fileStorage.createTempFile("s1", "webp")
        val f3 = container.fileStorage.createTempFile("s3", "webp")
        val orig1 = container.fileStorage.createTempFile("o1", "png").apply {
            outputStream().use { bmp1.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        val orig3 = container.fileStorage.createTempFile("o3", "png").apply {
            outputStream().use { bmp3.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        qe.encodeStaticStickerWebp(bmp1, f1, QualityMode.MAX_QUALITY)
        qe.encodeStaticStickerWebp(bmp3, f3, QualityMode.MAX_QUALITY)

        val st1 = container.repository.addStickerToPack(pack1.id, f1, orig1, type = StickerType.STATIC)
        val st2 = container.repository.addStickerToPack(pack1.id, f1, orig1, type = StickerType.STATIC)
        container.repository.addStickerToPack(pack1.id, f3, orig3, type = StickerType.STATIC)

        val loadedPack = container.repository.getPackOnce(pack1.id)!!
        val compliance = WhatsAppStickerBridge.validateForWhatsApp(loadedPack)
        assertTrue("Expected WhatsApp valid pack, issues=${compliance.issues}", compliance.isCompatible)

        // Duplicate scan should catch st1 == st2
        val duplicates = MohPackIntelligence.scanDuplicates(listOf(loadedPack))
        assertTrue(duplicates.any { it.isExact && it.stickerIds.containsAll(listOf(st1.id, st2.id)) })

        // Simulate missing rendered sticker file and test MOH Pack Repair from preserved original
        File(st1.filePath).delete()
        assertFalse(File(st1.filePath).exists())
        val repairReport = container.packRepair.auditAndRepairAll(autoFix = true)
        assertTrue(repairReport.repairedCount >= 1)
        assertTrue(File(st1.filePath).exists())

        // Export ZIP with history & import as independent copy
        val zipFile = container.zipManager.exportPackToZip(container.repository.getPackOnce(pack1.id)!!, includeHistory = true)
        assertTrue(zipFile.exists() && zipFile.length() > 100)
        val preview = container.zipManager.previewZipFile(zipFile)
        assertNotNull(preview)
        assertTrue(preview!!.hasHistory)
        val imported = container.zipManager.importFromZipFile(zipFile, "ZIP")
        assertNotNull(imported)
        assertTrue(imported!!.id != pack1.id)

        // Trash & 24h auto-purge
        container.repository.movePackToTrash(imported.id)
        val futureNow = System.currentTimeMillis() + 25L * 60L * 60L * 1000L
        val purged = container.repository.purgeExpiredTrash(now = futureNow)
        assertEquals(1, purged)
        assertEquals(null, container.repository.getPackOnce(imported.id))

        bmp1.recycle()
        bmp3.recycle()
    }
}
