package com.rfm.stickermaker

import android.content.ContentProvider
import android.content.ContentValues
import android.content.UriMatcher
import android.content.res.AssetFileDescriptor
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import java.io.File
import java.io.FileNotFoundException

/** Serves sticker packs to WhatsApp using the official sticker contract. */
class StickerContentProvider : ContentProvider() {
    private val matcher = UriMatcher(UriMatcher.NO_MATCH)
    private val auth get() = BuildConfig.CONTENT_PROVIDER_AUTHORITY

    override fun onCreate(): Boolean {
        Store.init(context!!)
        matcher.addURI(auth, "metadata", 1)
        matcher.addURI(auth, "metadata/*", 2)
        matcher.addURI(auth, "stickers/*", 3)
        matcher.addURI(auth, "stickers_asset/*/*", 4)
        return true
    }

    // Only complete packs (3 or more stickers and a tray icon) are shown to WhatsApp.
    private fun ready() = Store.list().filter { it.valid && Store.file(it.id, "tray.png").exists() }

    override fun query(uri: Uri, projection: Array<String>?, selection: String?, selectionArgs: Array<String>?, sortOrder: String?): Cursor? =
        when (matcher.match(uri)) {
            1 -> metadata(ready())
            2 -> metadata(ready().filter { it.id == uri.lastPathSegment })
            3 -> stickers(uri.lastPathSegment ?: "")
            else -> throw IllegalArgumentException("Unknown URI: $uri")
        }

    private fun metadata(packs: List<Pack>): Cursor {
        val c = MatrixCursor(arrayOf(
            "sticker_pack_identifier", "sticker_pack_name", "sticker_pack_publisher", "sticker_pack_icon",
            "android_play_store_link", "ios_app_download_link", "sticker_pack_publisher_email",
            "sticker_pack_publisher_website", "sticker_pack_privacy_policy_website",
            "sticker_pack_license_agreement_website", "image_data_version", "whatsapp_will_not_cache_stickers",
            "animated_sticker_pack"))
        packs.forEach {
            c.newRow().add(it.id).add(it.name).add(it.publisher).add("tray.png").add("").add("").add("").add("")
                .add("").add("").add(it.version.toString()).add(0).add(if (it.animated) 1 else 0)
        }
        c.setNotificationUri(context!!.contentResolver, Uri.parse("content://$auth/metadata"))
        return c
    }

    private fun stickers(id: String): Cursor {
        val c = MatrixCursor(arrayOf("sticker_file_name", "sticker_emoji", "sticker_accessibility_text"))
        ready().firstOrNull { it.id == id }?.stickers?.forEach { c.addRow(arrayOf(it.file, it.emoji, "Sticker")) }
        c.setNotificationUri(context!!.contentResolver, Uri.parse("content://$auth/stickers/$id"))
        return c
    }

    override fun openAssetFile(uri: Uri, mode: String): AssetFileDescriptor? {
        if (matcher.match(uri) != 4) return null
        val seg = uri.pathSegments
        val f = File(Store.dir(seg[seg.size - 2]), seg.last())
        if (!f.exists() || f.parentFile?.parentFile != Store.root) throw FileNotFoundException(uri.toString())
        return AssetFileDescriptor(ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY), 0, f.length())
    }

    override fun getType(uri: Uri): String? = when (matcher.match(uri)) {
        1 -> "vnd.android.cursor.dir/vnd.$auth.metadata"
        2 -> "vnd.android.cursor.item/vnd.$auth.metadata"
        3 -> "vnd.android.cursor.dir/vnd.$auth.stickers"
        4 -> if (uri.lastPathSegment?.endsWith(".png") == true) "image/png" else "image/webp"
        else -> null
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = throw UnsupportedOperationException()
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<String>?): Int = throw UnsupportedOperationException()
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<String>?): Int = throw UnsupportedOperationException()
}
