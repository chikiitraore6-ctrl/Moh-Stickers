package com.example.engine

import android.graphics.Bitmap
import com.example.data.local.db.PackWithStickers
import com.example.data.local.db.StickerItemEntity
import com.example.domain.model.DuplicateGroup
import java.util.UUID

object MohPackIntelligence {

    /**
     * Computes a 64-bit difference hash (dHash) on a 9x8 grayscale downsample
     * for perceptual similarity comparison.
     */
    fun computeDHash(bitmap: Bitmap): Long {
        val scaled = Bitmap.createScaledBitmap(bitmap, 9, 8, true)
        var hash = 0L
        var bit = 0
        for (y in 0 until 8) {
            for (x in 0 until 8) {
                val left = luminance(scaled.getPixel(x, y))
                val right = luminance(scaled.getPixel(x + 1, y))
                if (left > right) {
                    hash = hash or (1L shl bit)
                }
                bit++
            }
        }
        if (scaled !== bitmap) scaled.recycle()
        return hash
    }

    fun hammingDistance(a: Long, b: Long): Int = java.lang.Long.bitCount(a xor b)

    fun scanDuplicates(packs: List<PackWithStickers>, nearThresholdBits: Int = 6): List<DuplicateGroup> {
        val allStickers = packs.flatMap { it.orderedStickers }
        if (allStickers.size < 2) return emptyList()

        val groups = mutableListOf<DuplicateGroup>()
        val assignedExact = mutableSetOf<String>()

        // 1. Exact SHA-256 duplicates
        allStickers
            .filter { it.sha256Hash.isNotBlank() }
            .groupBy { it.sha256Hash }
            .filter { it.value.size > 1 }
            .forEach { (_, matches) ->
                matches.forEach { assignedExact.add(it.id) }
                groups.add(
                    DuplicateGroup(
                        id = UUID.randomUUID().toString(),
                        isExact = true,
                        similarityPercent = 100,
                        packIds = matches.map { it.packId }.distinct(),
                        stickerIds = matches.map { it.id }
                    )
                )
            }

        // 2. Perceptual near-duplicates using dHash
        val remaining = allStickers.filter { it.id !in assignedExact && it.dHash != 0L }
        val usedNear = mutableSetOf<String>()
        for (i in remaining.indices) {
            val anchor = remaining[i]
            if (anchor.id in usedNear) continue
            val cluster = mutableListOf(anchor)
            var minSimilarity = 100
            for (j in i + 1 until remaining.size) {
                val candidate = remaining[j]
                if (candidate.id in usedNear) continue
                val dist = hammingDistance(anchor.dHash, candidate.dHash)
                if (dist <= nearThresholdBits) {
                    val sim = (((64 - dist) * 100) / 64).coerceIn(85, 99)
                    if (sim < minSimilarity) minSimilarity = sim
                    cluster.add(candidate)
                }
            }
            if (cluster.size > 1) {
                cluster.forEach { usedNear.add(it.id) }
                groups.add(
                    DuplicateGroup(
                        id = UUID.randomUUID().toString(),
                        isExact = false,
                        similarityPercent = minSimilarity,
                        packIds = cluster.map { it.packId }.distinct(),
                        stickerIds = cluster.map { it.id }
                    )
                )
            }
        }
        return groups
    }

    fun filterUniqueStickers(stickers: List<StickerItemEntity>, nearThresholdBits: Int = 4): List<StickerItemEntity> {
        val kept = mutableListOf<StickerItemEntity>()
        val seenSha = mutableSetOf<String>()
        for (st in stickers) {
            if (st.sha256Hash.isNotBlank() && st.sha256Hash in seenSha) continue
            val nearMatch = kept.any { existing ->
                st.dHash != 0L && existing.dHash != 0L && hammingDistance(existing.dHash, st.dHash) <= nearThresholdBits
            }
            if (!nearMatch) {
                if (st.sha256Hash.isNotBlank()) seenSha.add(st.sha256Hash)
                kept.add(st)
            }
        }
        return kept
    }

    private fun luminance(argb: Int): Int {
        val a = (argb ushr 24) and 0xFF
        if (a < 20) return 0
        val r = (argb ushr 16) and 0xFF
        val g = (argb ushr 8) and 0xFF
        val b = argb and 0xFF
        return (r * 299 + g * 587 + b * 114) / 1000
    }
}
