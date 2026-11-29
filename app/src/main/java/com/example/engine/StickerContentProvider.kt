package com.example.engine

import android.content.ContentProvider
import android.content.ContentValues
import android.content.UriMatcher
import android.content.res.AssetFileDescriptor
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.example.data.local.db.MohStickerDatabase
import kotlinx.coroutines.runBlocking
import java.io.File

class StickerContentProvider : ContentProvider() {

    companion object {
        private const val METADATA = 1
        private const val METADATA_CODE = 2
        private const val STICKERS = 3
        private const val STICKER_ASSET = 4

        private const val STICKER_PACK_IDENTIFIER_IN_QUERY = "sticker_pack_identifier"
        private const val STICKER_PACK_NAME_IN_QUERY = "sticker_pack_name"
        private const val STICKER_PACK_PUBLISHER_IN_QUERY = "sticker_pack_publisher"
        private const val STICKER_PACK_ICON_IN_QUERY = "sticker_pack_icon"
        private const val ANDROID_APP_DOWNLOAD_LINK_IN_QUERY = "android_play_store_link"
        private const val IOS_APP_DOWNLOAD_LINK_IN_QUERY = "ios_app_store_link"
        private const val PUBLISHER_EMAIL = "publisher_email"
        private const val PUBLISHER_WEBSITE = "publisher_website"
        private const val PRIVACY_POLICY_WEBSITE = "privacy_policy_website"
        private const val LICENSE_AGREEMENT_WEBSITE = "license_agreement_website"
        private const val IMAGE_DATA_VERSION = "image_data_version"
        private const val AVOID_CACHE = "avoid_cache"
        private const val ANIMATED_STICKER_PACK = "animated_sticker_pack"

        private const val STICKER_FILE_NAME_IN_QUERY = "sticker_file_name"
        private const val STICKER_FILE_EMOJI_IN_QUERY = "sticker_emoji"
        private const val STICKER_FILE_ACCESSIBILITY_TEXT_IN_QUERY = "sticker_accessibility_text"
    }

    private lateinit var matcher: UriMatcher

    override fun onCreate(): Boolean {
        val ctx = context ?: return false
        val authority = "${ctx.packageName}.provider.whatsapp"
        matcher = UriMatcher(UriMatcher.NO_MATCH).apply {
            addURI(authority, "metadata", METADATA)
            addURI(authority, "metadata/*", METADATA_CODE)
            addURI(authority, "stickers/*", STICKERS)
            addURI(authority, "stickers_asset/*/*", STICKER_ASSET)
        }
        return true
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor? {
        val ctx = context ?: return null
        val db = MohStickerDatabase.getInstance(ctx)

        return when (matcher.match(uri)) {
            METADATA -> {
                val packs = runBlocking { db.packDao().getAllActivePacksOnce() }
                buildMetadataCursor(packs)
            }
            METADATA_CODE -> {
                val packId = uri.lastPathSegment ?: return null
                val pack = runBlocking { db.packDao().getPackWithStickersOnce(packId) }
                buildMetadataCursor(listOfNotNull(pack))
            }
            STICKERS -> {
                val packId = uri.lastPathSegment ?: return null
                val pack = runBlocking { db.packDao().getPackWithStickersOnce(packId) } ?: return null
                val cursor = MatrixCursor(
                    arrayOf(
                        STICKER_FILE_NAME_IN_QUERY,
                        STICKER_FILE_EMOJI_IN_QUERY,
                        STICKER_FILE_ACCESSIBILITY_TEXT_IN_QUERY
                    )
                )
                pack.orderedStickers.forEach { st ->
                    val fileName = File(st.filePath).name
                    cursor.addRow(arrayOf(fileName, st.emojis.ifBlank { "🌹" }, "Sticker MOH"))
                }
                cursor
            }
            else -> null
        }
    }

    override fun openAssetFile(uri: Uri, mode: String): AssetFileDescriptor? {
        if (matcher.match(uri) != STICKER_ASSET) return null
        val ctx = context ?: return null
        val segments = uri.pathSegments
        if (segments.size < 3) return null
        val packId = segments[segments.size - 2]
        val fileName = segments[segments.size - 1]
        val db = MohStickerDatabase.getInstance(ctx)
        val pack = runBlocking { db.packDao().getPackWithStickersOnce(packId) } ?: return null

        val targetFile = if (fileName == "tray_icon.png" || fileName == File(pack.pack.trayIconPath ?: "").name) {
            pack.pack.trayIconPath?.let { File(it) }
        } else {
            pack.orderedStickers
                .firstOrNull { File(it.filePath).name == fileName }
                ?.let { File(it.filePath) }
        } ?: return null

        if (!targetFile.exists()) return null
        val pfd = ParcelFileDescriptor.open(targetFile, ParcelFileDescriptor.MODE_READ_ONLY)
        return AssetFileDescriptor(pfd, 0, AssetFileDescriptor.UNKNOWN_LENGTH)
    }

    private fun buildMetadataCursor(packs: List<com.example.data.local.db.PackWithStickers>): Cursor {
        val cursor = MatrixCursor(
            arrayOf(
                STICKER_PACK_IDENTIFIER_IN_QUERY,
                STICKER_PACK_NAME_IN_QUERY,
                STICKER_PACK_PUBLISHER_IN_QUERY,
                STICKER_PACK_ICON_IN_QUERY,
                ANDROID_APP_DOWNLOAD_LINK_IN_QUERY,
                IOS_APP_DOWNLOAD_LINK_IN_QUERY,
                PUBLISHER_EMAIL,
                PUBLISHER_WEBSITE,
                PRIVACY_POLICY_WEBSITE,
                LICENSE_AGREEMENT_WEBSITE,
                IMAGE_DATA_VERSION,
                AVOID_CACHE,
                ANIMATED_STICKER_PACK
            )
        )
        packs.forEach { pws ->
            val trayName = pws.pack.trayIconPath?.let { File(it).name } ?: "tray_icon.png"
            val isAnimated = pws.stickers.any { it.type.isAnimatedVisual }
            cursor.addRow(
                arrayOf<Any>(
                    pws.pack.id,
                    pws.pack.name,
                    pws.pack.author,
                    trayName,
                    "",
                    "",
                    "",
                    "",
                    "",
                    "",
                    (pws.pack.updatedAt / 1000L).toString(),
                    1,
                    if (isAnimated) 1 else 0
                )
            )
        }
        return cursor
    }

    override fun getType(uri: Uri): String? = when (matcher.match(uri)) {
        METADATA -> "vnd.android.cursor.dir/vnd.${context?.packageName}.provider.whatsapp.metadata"
        METADATA_CODE -> "vnd.android.cursor.item/vnd.${context?.packageName}.provider.whatsapp.metadata"
        STICKERS -> "vnd.android.cursor.dir/vnd.${context?.packageName}.provider.whatsapp.stickers"
        STICKER_ASSET -> "image/webp"
        else -> null
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
}
