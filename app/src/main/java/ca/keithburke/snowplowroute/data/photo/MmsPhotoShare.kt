package ca.keithburke.snowplowroute.data.photo

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import java.io.File

object MmsPhotoShare {
    fun launch(
        context: Context,
        photoStorage: PhotoStorage,
        photoPath: String,
        phoneNumber: String,
        messageText: String,
    ) {
        val file = File(photoPath)
        require(file.exists() && file.length() > 0L) { "Photo file is missing." }
        photoStorage.recompressForMms(file)
        require(file.exists() && file.length() > 0L) { "Photo file is missing." }

        val publisher = MediaStorePhotoPublisher(context)
        val photoUri = publisher.publishOrReuse(file) ?: fallbackFileProviderUri(context, photoStorage, file)
        requireReadableJpeg(context, photoUri)

        val spec = MmsShareIntent.spec(photoUri.toString(), phoneNumber, messageText)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = spec.mimeType
            putExtra(Intent.EXTRA_STREAM, photoUri)
            putExtra(MmsShareIntent.EXTRA_ADDRESS, spec.address)
            putExtra(MmsShareIntent.EXTRA_SMS_BODY, spec.smsBody)
            putExtra(Intent.EXTRA_TEXT, spec.extraText)
            clipData = ClipData.newUri(context.contentResolver, spec.clipLabel, photoUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startChooser(context, intent, photoUri)
    }

    private fun fallbackFileProviderUri(context: Context, photoStorage: PhotoStorage, file: File): Uri {
        val uri = photoStorage.uriForFile(file)
        val mime = context.contentResolver.getType(uri)
        require(mime == null || MmsShareIntent.isJpegMime(mime)) {
            "Photo MIME type is ${mime ?: "unknown"}, not image/jpeg."
        }
        return uri
    }

    private fun requireReadableJpeg(context: Context, uri: Uri) {
        val mime = context.contentResolver.getType(uri)
        require(mime == null || MmsShareIntent.isJpegMime(mime)) {
            "Photo MIME type is ${mime ?: "unknown"}, not image/jpeg."
        }
        context.contentResolver.openInputStream(uri)?.use { input ->
            require(input.read() != -1) { "Photo could not be read." }
        } ?: throw IllegalStateException("Photo could not be read.")
    }

    private fun startChooser(context: Context, intent: Intent, photoUri: Uri) {
        val targets = context.packageManager.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
        targets.forEach { resolve ->
            context.grantUriPermission(
                resolve.activityInfo.packageName,
                photoUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
        val chooser = Intent.createChooser(intent, "Text photo").apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            clipData = intent.clipData
        }
        context.startActivity(chooser)
    }
}
