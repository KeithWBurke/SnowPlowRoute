package ca.keithburke.snowplowroute

import ca.keithburke.snowplowroute.data.photo.MmsShareIntent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MmsShareIntentTest {
    @Test
    fun textPhotoIntentUsesActionSendJpegStreamWithoutSmstoDataUri() {
        val spec = MmsShareIntent.spec(
            photoUri = "content://ca.keithburke.snowplowroute.fileprovider/photos/proof.jpg",
            phoneNumber = "6135550100",
            messageText = "Proof of service for Keith on 2026-12-22",
        )
        assertEquals(MmsShareIntent.ACTION_SEND, spec.action)
        assertEquals("image/jpeg", spec.mimeType)
        assertNull(spec.dataUri)
        assertFalse(MmsShareIntent.hasConflictingSmsDataUri(spec))
        assertEquals(
            "content://ca.keithburke.snowplowroute.fileprovider/photos/proof.jpg",
            spec.extraStream,
        )
        assertEquals("6135550100", spec.address)
        assertEquals("Proof of service for Keith on 2026-12-22", spec.smsBody)
        assertEquals("Proof of service for Keith on 2026-12-22", spec.extraText)
        assertEquals("Proof photo", spec.clipLabel)
        assertTrue(spec.grantReadUriPermission)
        assertEquals(0x00000001, MmsShareIntent.FLAG_GRANT_READ_URI_PERMISSION)
    }
}
