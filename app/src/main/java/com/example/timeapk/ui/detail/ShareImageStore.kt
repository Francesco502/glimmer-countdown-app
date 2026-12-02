package com.example.timeapk.ui.detail

import android.content.ContentValues
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import kotlinx.coroutines.CancellationException

object ShareImageStore {
    private const val MIME_TYPE_PNG = "image/png"
    private const val SHARE_DIR = "share/"
    private const val CACHE_TTL_MS = 24L * 60 * 60 * 1000

    fun cacheShareImage(
        context: Context,
        bitmap: Bitmap,
        displayName: String
    ): Uri {
        val shareDir = File(context.cacheDir, SHARE_DIR).apply { mkdirs() }
        trimCache(shareDir)
        val imageFile = File.createTempFile(displayName.removeSuffix(".png") + "-", ".png", shareDir)
        try {
            FileOutputStream(imageFile).use { output ->
                check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) { "PNG encoding failed" }
            }
            return FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                imageFile
            )
        } catch (error: Exception) {
            imageFile.delete()
            throw error
        }
    }

    /** Drops share images older than a day; these are cache files handed to other apps. */
    private fun trimCache(shareDir: File) {
        val cutoff = System.currentTimeMillis() - CACHE_TTL_MS
        shareDir.listFiles()?.forEach { file ->
            if (file.isFile && file.lastModified() < cutoff) {
                file.delete()
            }
        }
    }

    fun saveShareImage(
        context: Context,
        bitmap: Bitmap,
        displayName: String
    ): Uri? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            saveWithMediaStore(context, bitmap, displayName)
        } else {
            saveWithExternalPicturesDir(context, bitmap, displayName)
        }
    }

    fun shareImage(
        context: Context,
        imageUri: Uri,
        chooserTitle: String
    ) {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = MIME_TYPE_PNG
            putExtra(Intent.EXTRA_STREAM, imageUri)
            clipData = android.content.ClipData.newUri(context.contentResolver, chooserTitle, imageUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(sendIntent, chooserTitle))
    }

    fun shareImageName(title: String): String {        val safeTitle = title
            .replace(Regex("[^A-Za-z0-9\\u4e00-\\u9fa5_-]+"), "-")
            .trim('-')
            .take(28)
            .ifBlank { "event" }
        return "timeapk-$safeTitle.png"
    }

    private fun saveWithMediaStore(
        context: Context,
        bitmap: Bitmap,
        displayName: String
    ): Uri? {
        return saveWithMediaStore(context.contentResolver, displayName) { output ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
        }
    }

    internal fun saveWithMediaStore(
        resolver: ContentResolver,
        displayName: String,
        writeImage: (OutputStream) -> Boolean
    ): Uri? {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Images.Media.MIME_TYPE, MIME_TYPE_PNG)
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/TimeAPK")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        var published = false
        return try {
            resolver.openOutputStream(uri)?.use { output ->
                check(writeImage(output)) { "PNG encoding failed" }
            } ?: error("MediaStore output stream unavailable")
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            check(resolver.update(uri, values, null, null) == 1) { "MediaStore image was not published" }
            published = true
            uri
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        } finally {
            if (!published) runCatching { resolver.delete(uri, null, null) }
        }
    }

    private fun saveWithExternalPicturesDir(
        context: Context,
        bitmap: Bitmap,
        displayName: String
    ): Uri? {
        val externalPictures = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: return null
        val picturesDir = File(externalPictures, "TimeAPK").apply { mkdirs() }
        val imageFile = File(picturesDir, displayName)
        val pendingFile = File.createTempFile(displayName.removeSuffix(".png") + "-", ".png", picturesDir)
        return try {
            FileOutputStream(pendingFile).use { output ->
                check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) { "PNG encoding failed" }
            }
            check(pendingFile.renameTo(imageFile)) { "Saved image could not be finalized" }
            MediaScannerConnection.scanFile(
                context,
                arrayOf(imageFile.absolutePath),
                arrayOf(MIME_TYPE_PNG),
                null
            )
            Uri.fromFile(imageFile)
        } catch (cancelled: CancellationException) {
            pendingFile.delete()
            throw cancelled
        } catch (_: Exception) {
            pendingFile.delete()
            null
        }
    }
}
