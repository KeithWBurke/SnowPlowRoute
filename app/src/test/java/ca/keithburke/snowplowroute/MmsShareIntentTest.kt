package ca.keithburke.snowplowroute

import ca.keithburke.snowplowroute.data.photo.MmsShareIntent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MmsShareIntentTest {
    @Test
    fun textPhotoIntentUsesMediaStoreJpegStreamWithoutSmstoOrPackageTarget() {
        val spec = MmsShareIntent.spec(
            photoUri = "content://media/external/images/media/42",
            phoneNumber = "(613) 555-0100",
            messageText = "Proof of service for Keith on 2026-12-22",
        )
        assertEquals(MmsShareIntent.ACTION_SEND, spec.action)
        assertEquals("image/jpeg", spec.mimeType)
        assertTrue(MmsShareIntent.isJpegMime(spec.mimeType))
        assertTrue(MmsShareIntent.isMediaStoreUri(spec.extraStream))
        assertNull(spec.dataUri)
        assertFalse(MmsShareIntent.hasConflictingSmsDataUri(spec))
        assertFalse(spec.usePackageTarget)
        assertEquals("content://media/external/images/media/42", spec.extraStream)
        assertEquals("6135550100", spec.address)
        assertEquals("Proof of service for Keith on 2026-12-22", spec.smsBody)
        assertEquals("Proof of service for Keith on 2026-12-22", spec.extraText)
        assertEquals("Proof photo", spec.clipLabel)
        assertTrue(spec.grantReadUriPermission)
        assertEquals(0x00000001, MmsShareIntent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    @Test
    fun phoneNumbersKeepDigitsAndLeadingPlusOnly() {
        assertEquals("6135551234", MmsShareIntent.cleanPhoneNumber("(613) 555-1234"))
        assertEquals("+16135551234", MmsShareIntent.cleanPhoneNumber("+1 (613) 555-1234"))
        assertEquals("6135551234", MmsShareIntent.cleanPhoneNumber("613.555.1234"))
    }
}
