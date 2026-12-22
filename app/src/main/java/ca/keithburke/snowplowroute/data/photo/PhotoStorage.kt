package ca.keithburke.snowplowroute.data.photo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

class PhotoStorage(private val context: Context) {
    private val photosDir: File
        get() = File(context.filesDir, "photos").apply { mkdirs() }

    private val cameraDir: File
        get() = File(context.cacheDir, "camera").apply { mkdirs() }

    fun createCameraCaptureFile(): File {
        photosDir.mkdirs()
        cameraDir.mkdirs()
        return File(cameraDir, "capture-${UUID.randomUUID()}.jpg").apply {
            if (!exists()) createNewFile()
        }
    }

    fun uriForFile(file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

    fun uriForPath(path: String): Uri? {
        val file = File(path)
        if (!file.exists()) return null
        return uriForFile(file)
    }

    fun saveCompressedJpeg(source: Uri, date: String, customerId: String): String {
        val bounds = decodeBounds { context.contentResolver.openInputStream(source) }
        val sampled = decodeSampled(bounds) { context.contentResolver.openInputStream(source) }
        val orientation = readOrientation { context.contentResolver.openInputStream(source) }
        return writeCompressed(sampled, orientation, date, customerId)
    }

    fun saveCompressedJpeg(sourceFile: File, date: String, customerId: String): String {
        val bounds = decodeBounds { sourceFile.inputStream() }
        val sampled = decodeSampled(bounds) { sourceFile.inputStream() }
        val orientation = readOrientation { sourceFile.inputStream() }
        return writeCompressed(sampled, orientation, date, customerId)
    }

    fun saveJpegBytes(bytes: ByteArray, date: String, customerId: String): String {
        photosDir.mkdirs()
        val dest = File(photosDir, "${date}_${customerId}_${System.currentTimeMillis()}.jpg")
        dest.writeBytes(bytes)
        return dest.absolutePath
    }

    fun delete(path: String?) {
        if (path.isNullOrBlank()) return
        runCatching { File(path).delete() }
    }

    fun readBytes(path: String?): ByteArray? {
        if (path.isNullOrBlank()) return null
        val file = File(path)
        if (!file.exists()) return null
        return file.readBytes()
    }

    private fun writeCompressed(
        decoded: Bitmap,
        orientation: Int,
        date: String,
        customerId: String,
    ): String {
        val rotated = rotateIfNeeded(decoded, orientation)
        val (targetWidth, targetHeight) = PhotoSizing.scaledSize(rotated.width, rotated.height)
        val scaled = if (targetWidth == rotated.width && targetHeight == rotated.height) {
            rotated
        } else {
            Bitmap.createScaledBitmap(rotated, targetWidth, targetHeight, true)
        }
        photosDir.mkdirs()
        val dest = File(photosDir, "${date}_${customerId}_${System.currentTimeMillis()}.jpg")
        var quality = PhotoSizing.START_JPEG_QUALITY
        var bytes: ByteArray
        do {
            val buffer = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, quality, buffer)
            bytes = buffer.toByteArray()
            val next = PhotoSizing.nextJpegQuality(quality)
            if (!PhotoSizing.shouldReduceQuality(bytes.size, quality) || next == null) break
            quality = next
        } while (true)
        FileOutputStream(dest).use { it.write(bytes) }
        if (scaled !== rotated) scaled.recycle()
        if (rotated !== decoded) rotated.recycle()
        decoded.recycle()
        return dest.absolutePath
    }

    private fun decodeBounds(open: () -> java.io.InputStream?): BitmapFactory.Options {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open().use { input ->
            requireNotNull(input) { "Unable to read photo." }
            BitmapFactory.decodeStream(input, null, options)
        }
        require(options.outWidth > 0 && options.outHeight > 0) { "Photo could not be decoded." }
        return options
    }

    private fun decodeSampled(bounds: BitmapFactory.Options, open: () -> java.io.InputStream?): Bitmap {
        val options = BitmapFactory.Options().apply {
            inSampleSize = PhotoSizing.inSampleSize(bounds.outWidth, bounds.outHeight)
        }
        return open().use { input ->
            requireNotNull(input) { "Unable to read photo." }
            BitmapFactory.decodeStream(input, null, options)
        } ?: throw IllegalArgumentException("Photo could not be decoded.")
    }

    private fun readOrientation(open: () -> java.io.InputStream?): Int =
        runCatching {
            open().use { input ->
                requireNotNull(input)
                ExifInterface(input).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL,
                )
            }
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

    private fun rotateIfNeeded(bitmap: Bitmap, orientation: Int): Bitmap {
        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (degrees == 0f) return bitmap
        val matrix = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }
}
