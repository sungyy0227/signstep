package com.koreansignswipe.data.mission

import org.junit.Assert.*
import org.junit.Test

/** FM-04: encoders on newer Android add an ICC profile (APP2); the Worker rejects every APP1..APP15 and COM. */
class JpegMetadataTest {
    private fun segment(marker: Int, payload: Int) =
        byteArrayOf(0xFF.toByte(), marker.toByte(), ((payload + 2) shr 8).toByte(), (payload + 2).toByte()) + ByteArray(payload) { 7 }

    private val soi = byteArrayOf(0xFF.toByte(), 0xD8.toByte())
    private val app0 = segment(0xE0, 14)
    private val dqt = segment(0xDB, 65)
    private val sof0 = segment(0xC0, 11)
    private val sos = segment(0xDA, 8)
    // Entropy data with a stuffed 0xFF00 and a restart marker, then EOI.
    private val scan = byteArrayOf(1, 2, 0xFF.toByte(), 0, 3, 0xFF.toByte(), 0xD0.toByte(), 4, 0xFF.toByte(), 0xD9.toByte())

    @Test
    fun removesColourProfileExifAndCommentsButKeepsTheImage() {
        val input = soi + app0 + segment(0xE2, 552) + segment(0xE1, 30) + dqt + segment(0xFE, 5) + sof0 + sos + scan
        assertArrayEquals(soi + app0 + dqt + sof0 + sos + scan, JpegMetadata.strip(input))
    }

    @Test
    fun aCleanJpegIsUnchanged() {
        val clean = soi + app0 + dqt + sof0 + sos + scan
        assertArrayEquals(clean, JpegMetadata.strip(clean))
    }

    @Test(expected = IllegalArgumentException::class)
    fun aDamagedStreamIsRejected() {
        JpegMetadata.strip(soi + byteArrayOf(0x12, 0x34) + dqt)
    }
}
