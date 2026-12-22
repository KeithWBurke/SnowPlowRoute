package ca.keithburke.snowplowroute.data.photo

data class MmsShareSpec(
    val action: String,
    val mimeType: String,
    val dataUri: String?,
    val extraStream: String,
    val address: String,
    val smsBody: String,
    val extraText: String,
    val clipLabel: String,
    val grantReadUriPermission: Boolean,
    val usePackageTarget: Boolean,
)

object MmsShareIntent {
    const val ACTION_SEND = "android.intent.action.SEND"
    const val MIME_JPEG = "image/jpeg"
    const val EXTRA_STREAM = "android.intent.extra.STREAM"
    const val EXTRA_TEXT = "android.intent.extra.TEXT"
    const val EXTRA_ADDRESS = "address"
    const val EXTRA_SMS_BODY = "sms_body"
    const val FLAG_GRANT_READ_URI_PERMISSION = 0x00000001
    const val CLIP_LABEL = "Proof photo"
    const val MEDIASTORE_URI_PREFIX = "content://media/"

    fun cleanPhoneNumber(raw: String): String {
        val trimmed = raw.trim()
        val digits = trimmed.filter { it.isDigit() }
        return if (trimmed.startsWith("+")) "+$digits" else digits
    }

    fun isMediaStoreUri(uri: String): Boolean =
        uri.startsWith(MEDIASTORE_URI_PREFIX) || uri.startsWith("content://media/external")

    fun isJpegMime(mimeType: String?): Boolean =
        mimeType.equals(MIME_JPEG, ignoreCase = true) || mimeType.equals("image/jpg", ignoreCase = true)

    fun spec(photoUri: String, phoneNumber: String, messageText: String): MmsShareSpec =
        MmsShareSpec(
            action = ACTION_SEND,
            mimeType = MIME_JPEG,
            dataUri = null,
            extraStream = photoUri,
            address = cleanPhoneNumber(phoneNumber),
            smsBody = messageText,
            extraText = messageText,
            clipLabel = CLIP_LABEL,
            grantReadUriPermission = true,
            usePackageTarget = false,
        )

    fun hasConflictingSmsDataUri(spec: MmsShareSpec): Boolean {
        val data = spec.dataUri.orEmpty().lowercase()
        return data.startsWith("smsto:") || data.startsWith("sms:")
    }
}
