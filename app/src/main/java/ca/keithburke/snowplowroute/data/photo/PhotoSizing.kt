package ca.keithburke.snowplowroute.data.photo

object PhotoSizing {
    const val MAX_EDGE_PX = 1024
    const val START_JPEG_QUALITY = 78
    const val MIN_JPEG_QUALITY = 40
    const val QUALITY_STEP = 5
    const val MAX_BYTES = 280 * 1024

    fun inSampleSize(width: Int, height: Int, maxEdge: Int = MAX_EDGE_PX): Int {
        val longest = maxOf(width, height).coerceAtLeast(1)
        var sample = 1
        while (longest / (sample * 2) >= maxEdge) {
            sample *= 2
        }
        return sample
    }

    fun scaledSize(width: Int, height: Int, maxEdge: Int = MAX_EDGE_PX): Pair<Int, Int> {
        val safeWidth = width.coerceAtLeast(1)
        val safeHeight = height.coerceAtLeast(1)
        val longest = maxOf(safeWidth, safeHeight)
        if (longest <= maxEdge) return safeWidth to safeHeight
        val scale = maxEdge.toFloat() / longest.toFloat()
        return (safeWidth * scale).toInt().coerceAtLeast(1) to (safeHeight * scale).toInt().coerceAtLeast(1)
    }

    fun nextJpegQuality(current: Int): Int? {
        if (current <= MIN_JPEG_QUALITY) return null
        return (current - QUALITY_STEP).coerceAtLeast(MIN_JPEG_QUALITY)
    }

    fun shouldReduceQuality(byteCount: Int, quality: Int): Boolean =
        byteCount > MAX_BYTES && nextJpegQuality(quality) != null

    fun formatFileSize(bytes: Long): String {
        val kb = ((bytes + 1023) / 1024).coerceAtLeast(0)
        return "$kb KB"
    }
}
