package ca.keithburke.snowplowroute.data.photo

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File

class MediaStorePhotoPublisher(private val context: Context) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun publishOrReuse(photoFile: File): Uri? {
        val cached = prefs.getString(cacheKey(photoFile), null)?.let(Uri::parse)
        if (cached != null && isReadableJpeg(cached) && prefs.getLong(stampKey(photoFile), -1L) == photoFile.lastModified()) {
            return cached
        }
        val published = insertJpeg(photoFile) ?: return null
        prefs.edit()
            .putString(cacheKey(photoFile), published.toString())
            .putLong(stampKey(photoFile), photoFile.lastModified())
            .apply()
        return published
    }

    fun isReadableJpeg(uri: Uri): Boolean {
        val mime = context.contentResolver.getType(uri)
        if (!MmsShareIntent.isJpegMime(mime) && mime != null) return false
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { it.read() != -1 } == true
        }.getOrDefault(false)
    }

    private fun insertJpeg(photoFile: File): Uri? {
        val resolver = context.contentResolver
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        }
        val displayName = "snowplow-${photoFile.nameWithoutExtension}-${photoFile.lastModified()}.jpg"
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Images.Media.MIME_TYPE, MmsShareIntent.MIME_JPEG)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/SnowPlowRoute")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            } else {
                val pictures = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
                val dir = File(pictures, "SnowPlowRoute").apply { mkdirs() }
                put(MediaStore.Images.Media.DATA, File(dir, displayName).absolutePath)
            }
        }
        val uri = resolver.insert(collection, values) ?: return null
        return try {
            resolver.openOutputStream(uri)?.use { output ->
                photoFile.inputStream().use { input -> input.copyTo(output) }
            } ?: throw IllegalStateException("Could not write MediaStore photo.")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                resolver.update(
                    uri,
                    ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) },
                    null,
                    null,
                )
            }
            uri
        } catch (_: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            null
        }
    }

    private fun cacheKey(file: File): String = "uri:${file.absolutePath}"

    private fun stampKey(file: File): String = "stamp:${file.absolutePath}"

    companion object {
        private const val PREFS = "snowplow_mms_media"
    }
}
