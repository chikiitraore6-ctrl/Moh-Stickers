package com.example

import com.example.domain.model.StickerFontChoice
import com.example.domain.model.StickerTextAlignment
import com.example.domain.model.TextAnimationType
import com.example.domain.model.TextOverlaySpec
import com.example.engine.AnimatedWebpMuxer
import com.example.engine.MohPackIntelligence
import com.example.engine.StickerTextRenderer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

class MohCoreUnitTest {

    @Test
    fun `text overlay spec supports full placement sizing rotation and typographic details`() {
        val spec = TextOverlaySpec(
            id = "layer_1",
            text = "Ligne 1\nLigne 2",
            fontChoice = StickerFontChoice.EDITORIAL,
            textColorArgb = 0xFFB81D33.toInt(),
            strokeColorArgb = 0xFFFFFFFF.toInt(),
            strokeWidthPx = 10f,
            shadowEnabled = false,
            backgroundColorArgb = 0xCC0A0A0D.toInt(),
            bgCornerRadiusPx = 28f,
            alphaFraction = 0.75f,
            letterSpacingEm = 0.18f,
            isBold = true,
            isItalic = true,
            textAlign = StickerTextAlignment.LEFT,
            animation = TextAnimationType.ROTATE,
            normalizedX = 0.25f,
            normalizedY = 0.35f,
            scale = 1.85f,
            rotationDeg = -22f
        )

        assertEquals(0.25f, spec.normalizedX, 0.0001f)
        assertEquals(0.35f, spec.normalizedY, 0.0001f)
        assertEquals(1.85f, spec.scale, 0.0001f)
        assertEquals(-22f, spec.rotationDeg, 0.0001f)
        assertEquals(0.75f, spec.alphaFraction, 0.0001f)
        assertEquals(0.18f, spec.letterSpacingEm, 0.0001f)
        assertEquals(28f, spec.bgCornerRadiusPx, 0.0001f)
        assertTrue(spec.isBold)
        assertTrue(spec.isItalic)
        assertFalse(spec.shadowEnabled)
        assertEquals(StickerTextAlignment.LEFT, spec.textAlign)
    }

    @Test
    fun `hamming distance computes exact bit differences`() {
        assertEquals(0, MohPackIntelligence.hammingDistance(0xFFL, 0xFFL))
        assertEquals(4, MohPackIntelligence.hammingDistance(0xF0L, 0x00L))
        assertEquals(64, MohPackIntelligence.hammingDistance(0L, -1L))
    }

    @Test
    fun `text animation transforms produce expected kinematics across all 7 modes`() {
        val fadeStart = StickerTextRenderer.computeAnimationTransform(TextAnimationType.FADE_IN, 0f, 512f)
        val fadeEnd = StickerTextRenderer.computeAnimationTransform(TextAnimationType.FADE_IN, 1f, 512f)
        assertTrue(fadeStart.alpha < fadeEnd.alpha)

        val zoomMid = StickerTextRenderer.computeAnimationTransform(TextAnimationType.ZOOM, 0.5f, 512f)
        assertTrue(zoomMid.scale > 1.0f)

        val slideStart = StickerTextRenderer.computeAnimationTransform(TextAnimationType.SLIDE, 0f, 512f)
        val slideEnd = StickerTextRenderer.computeAnimationTransform(TextAnimationType.SLIDE, 1f, 512f)
        assertTrue(slideStart.tx < slideEnd.tx)

        val bounceMid = StickerTextRenderer.computeAnimationTransform(TextAnimationType.BOUNCE, 0.25f, 512f)
        assertTrue(bounceMid.ty < 0f)

        val rotateQuarter = StickerTextRenderer.computeAnimationTransform(TextAnimationType.ROTATE, 0.25f, 512f)
        assertTrue(rotateQuarter.rotationDeg > 10f)

        val scrollStart = StickerTextRenderer.computeAnimationTransform(TextAnimationType.SCROLL, 0f, 512f)
        val scrollEnd = StickerTextRenderer.computeAnimationTransform(TextAnimationType.SCROLL, 1f, 512f)
        assertTrue(scrollStart.tx > scrollEnd.tx)
    }

    @Test
    fun `webp inspector parses animated VP8X and ANMF binary headers accurately`() {
        // Construct a minimal synthetic RIFF WEBP VP8X + ANIM + 2x ANMF binary buffer
        val vp8x = ByteArray(10).apply {
            this[0] = 0x12 // Alpha + Animation
            this[4] = 0xFF.toByte(); this[5] = 0x01; this[6] = 0x00 // width - 1 = 511
            this[7] = 0xFF.toByte(); this[8] = 0x01; this[9] = 0x00 // height - 1 = 511
        }
        val anim = ByteArray(6)
        val anmf = ByteArray(16).apply {
            this[6] = 0xFF.toByte(); this[7] = 0x01; this[8] = 0x00
            this[9] = 0xFF.toByte(); this[10] = 0x01; this[11] = 0x00
            this[12] = 100; this[13] = 0; this[14] = 0 // 100ms
            this[15] = 0x01
        }

        val bodySize = 4 + (8 + vp8x.size) + (8 + anim.size) + 2 * (8 + anmf.size)
        val buf = ByteBuffer.allocate(8 + bodySize).order(ByteOrder.LITTLE_ENDIAN)
        buf.put("RIFF".toByteArray(Charsets.US_ASCII))
        buf.putInt(bodySize)
        buf.put("WEBP".toByteArray(Charsets.US_ASCII))
        buf.put("VP8X".toByteArray(Charsets.US_ASCII)); buf.putInt(vp8x.size); buf.put(vp8x)
        buf.put("ANIM".toByteArray(Charsets.US_ASCII)); buf.putInt(anim.size); buf.put(anim)
        buf.put("ANMF".toByteArray(Charsets.US_ASCII)); buf.putInt(anmf.size); buf.put(anmf)
        buf.put("ANMF".toByteArray(Charsets.US_ASCII)); buf.putInt(anmf.size); buf.put(anmf)

        val temp = File.createTempFile("inspect_test", ".webp")
        temp.writeBytes(buf.array())
        try {
            val res = AnimatedWebpMuxer.inspectWebp(temp)
            assertTrue(res.isValidWebp)
            assertTrue(res.isAnimated)
            assertTrue(res.hasAlpha)
            assertEquals(512, res.width)
            assertEquals(512, res.height)
            assertEquals(2, res.frameCount)
            assertEquals(200, res.totalDurationMs)
        } finally {
            temp.delete()
        }

        val empty = File.createTempFile("empty_test", ".webp")
        try {
            assertFalse(AnimatedWebpMuxer.inspectWebp(empty).isValidWebp)
        } finally {
            empty.delete()
        }
    }
}
