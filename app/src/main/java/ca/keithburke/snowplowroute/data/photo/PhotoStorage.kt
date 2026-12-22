package ca.keithburke.snowplowroute.data.photo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

class PhotoStorage(private val context: Context) {
    private val photosDir: File
        get() = File(context.filesDir, "photos").apply { mkdirs() }

    private val cameraDir: File
        get() = File(context.cacheDir, "camera").apply { mkdirs() }

    fun createCameraCaptureFile(): File =
        File(cameraDir, "capture-${UUID.randomUUID()}.jpg")

    fun uriForFile(file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

    fun uriForPath(path: String): Uri? {
        val file = File(path)
        if (!file.exists()) return null
        return uriForFile(file)
    }

    fun saveCompressedJpeg(source: Uri, date: String, customerId: String): String {
        context.contentResolver.openInputStream(source).use { input ->
            requireNotNull(input) { "Unable to read photo." }
            val bytes = input.readBytes()
            return saveCompressedJpeg(bytes, date, customerId, source)
        }
    }

    fun saveCompressedJpeg(sourceFile: File, date: String, customerId: String): String {
        val bytes = sourceFile.readBytes()
        return saveCompressedJpeg(bytes, date, customerId, Uri.fromFile(sourceFile))
    }

    fun saveJpegBytes(bytes: ByteArray, date: String, customerId: String): String {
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

    private fun saveCompressedJpeg(
        bytes: ByteArray,
        date: String,
        customerId: String,
        sourceUri: Uri,
    ): String {
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            ?: throw IllegalArgumentException("Photo could not be decoded.")
        val rotated = rotateIfNeeded(decoded, bytes, sourceUri)
        val scaled = scaleDown(rotated, MAX_DIMENSION)
        val dest = File(photosDir, "${date}_${customerId}_${System.currentTimeMillis()}.jpg")
        FileOutputStream(dest).use { out ->
            scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
        }
        if (scaled !== rotated) scaled.recycle()
        if (rotated !== decoded) rotated.recycle()
        decoded.recycle()
        return dest.absolutePath
    }

    private fun rotateIfNeeded(bitmap: Bitmap, bytes: ByteArray, sourceUri: Uri): Bitmap {
        val orientation = runCatching {
            if (sourceUri.scheme == "file") {
                ExifInterface(sourceUri.path ?: return bitmap).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL,
                )
            } else {
                bytes.inputStream().use { stream ->
                    ExifInterface(stream).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL,
                    )
                }
            }
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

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

    private fun scaleDown(bitmap: Bitmap, maxDimension: Int): Bitmap {
        val largest = maxOf(bitmap.width, bitmap.height)
        if (largest <= maxDimension) return bitmap
        val scale = maxDimension.toFloat() / largest.toFloat()
        val width = (bitmap.width * scale).toInt().coerceAtLeast(1)
        val height = (bitmap.height * scale).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, width, height, true)
    }

    companion object {
        private const val MAX_DIMENSION = 1600
        private const val JPEG_QUALITY = 82
    }
}
