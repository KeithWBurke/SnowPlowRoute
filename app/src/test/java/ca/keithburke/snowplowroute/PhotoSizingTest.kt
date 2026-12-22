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
        assertEquals(1, PhotoSizing.inSampleSize(1024, 768))
        assertEquals(2, PhotoSizing.inSampleSize(2048, 1536))
        assertEquals(4, PhotoSizing.inSampleSize(4096, 3072))
        assertEquals(1, PhotoSizing.inSampleSize(800, 600))
    }

    @Test
    fun scaledSizeCapsLongestEdgeAt1024WithoutUpscaling() {
        assertEquals(1024 to 576, PhotoSizing.scaledSize(2560, 1440))
        assertEquals(576 to 1024, PhotoSizing.scaledSize(1440, 2560))
        assertEquals(1024 to 1024, PhotoSizing.scaledSize(4000, 4000))
        assertEquals(800 to 600, PhotoSizing.scaledSize(800, 600))
    }

    @Test
    fun jpegQualityStartsAt78AndStepsDownUntilUnder280Kb() {
        assertEquals(78, PhotoSizing.START_JPEG_QUALITY)
        assertEquals(280 * 1024, PhotoSizing.MAX_BYTES)
        assertEquals(1024, PhotoSizing.MAX_EDGE_PX)
        assertEquals(73, PhotoSizing.nextJpegQuality(78))
        assertEquals(40, PhotoSizing.nextJpegQuality(45))
        assertNull(PhotoSizing.nextJpegQuality(40))
        assertTrue(PhotoSizing.shouldReduceQuality(PhotoSizing.MAX_BYTES + 1, 78))
        assertFalse(PhotoSizing.shouldReduceQuality(PhotoSizing.MAX_BYTES, 78))
        assertFalse(PhotoSizing.shouldReduceQuality(PhotoSizing.MAX_BYTES + 1, 40))
        assertEquals("190 KB", PhotoSizing.formatFileSize(190 * 1024L))
    }
}
