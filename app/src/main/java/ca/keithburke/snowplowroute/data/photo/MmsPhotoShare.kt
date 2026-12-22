package ca.keithburke.snowplowroute.data.photo

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Telephony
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
        val photoUri = photoStorage.uriForFile(file)
        context.contentResolver.openInputStream(photoUri)?.use { input ->
            require(input.read() != -1) { "Photo could not be read." }
        } ?: throw IllegalStateException("Photo could not be read.")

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

        val defaultSmsPackage = Telephony.Sms.getDefaultSmsPackage(context)
        if (!defaultSmsPackage.isNullOrBlank() && canHandle(context, intent, defaultSmsPackage)) {
            intent.setPackage(defaultSmsPackage)
            context.grantUriPermission(
                defaultSmsPackage,
                photoUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
            context.startActivity(intent)
            return
        }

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

    private fun canHandle(context: Context, intent: Intent, packageName: String): Boolean {
        val probe = Intent(intent).setPackage(packageName)
        return context.packageManager.queryIntentActivities(probe, PackageManager.MATCH_DEFAULT_ONLY).isNotEmpty()
    }
}
