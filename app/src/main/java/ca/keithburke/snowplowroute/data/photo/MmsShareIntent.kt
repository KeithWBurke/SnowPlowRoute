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

    fun spec(photoUri: String, phoneNumber: String, messageText: String): MmsShareSpec =
        MmsShareSpec(
            action = ACTION_SEND,
            mimeType = MIME_JPEG,
            dataUri = null,
            extraStream = photoUri,
            address = phoneNumber,
            smsBody = messageText,
            extraText = messageText,
            clipLabel = CLIP_LABEL,
            grantReadUriPermission = true,
        )

    fun hasConflictingSmsDataUri(spec: MmsShareSpec): Boolean {
        val data = spec.dataUri.orEmpty().lowercase()
        return data.startsWith("smsto:") || data.startsWith("sms:")
    }
}
