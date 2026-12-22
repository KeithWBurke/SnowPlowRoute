package ca.keithburke.snowplowroute

import ca.keithburke.snowplowroute.data.photo.PhotoSizing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoSizingTest {
    @Test
    fun inSampleSizeDownsamplesLargeCameraPhotosBeforeDecode() {
        assertEquals(1, PhotoSizing.inSampleSize(1280, 720))
        assertEquals(2, PhotoSizing.inSampleSize(2560, 1440))
        assertEquals(4, PhotoSizing.inSampleSize(5120, 2880))
        assertEquals(1, PhotoSizing.inSampleSize(800, 600))
    }

    @Test
    fun scaledSizeCapsLongestEdgeAt1280WithoutUpscaling() {
        assertEquals(1280 to 720, PhotoSizing.scaledSize(2560, 1440))
        assertEquals(720 to 1280, PhotoSizing.scaledSize(1440, 2560))
        assertEquals(1280 to 1280, PhotoSizing.scaledSize(4000, 4000))
        assertEquals(800 to 600, PhotoSizing.scaledSize(800, 600))
    }

    @Test
    fun jpegQualityStartsAt80AndStepsDownUntilUnder500Kb() {
        assertEquals(80, PhotoSizing.START_JPEG_QUALITY)
        assertEquals(500 * 1024, PhotoSizing.MAX_BYTES)
        assertEquals(75, PhotoSizing.nextJpegQuality(80))
        assertEquals(50, PhotoSizing.nextJpegQuality(55))
        assertNull(PhotoSizing.nextJpegQuality(50))
        assertTrue(PhotoSizing.shouldReduceQuality(PhotoSizing.MAX_BYTES + 1, 80))
        assertFalse(PhotoSizing.shouldReduceQuality(PhotoSizing.MAX_BYTES, 80))
        assertFalse(PhotoSizing.shouldReduceQuality(PhotoSizing.MAX_BYTES + 1, 50))
    }
}
