package com.moonswell.app.computer

import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.google.zxing.qrcode.QRCodeWriter
import org.junit.Assert.*
import org.junit.Test

class PairingScannerTest {
    @Test fun exportedCodesWorkInBothColorSchemesAtHighDensity() {
        for (length in listOf(762, 836, 1200)) {
            // Seed 769 at level M reproduces the detector failure from a dense 1035px export.
            val sample = java.util.Random(if (length == 762) 769L else length.toLong())
            val alphabet = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz-_"
            val text = PAIR_PREFIX + (PAIR_PREFIX.length until length).map { alphabet[sample.nextInt(64)] }.joinToString("")
            val grid = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 1035, 1035, mapOf(
                EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
                EncodeHintType.MARGIN to 5,
            ))
            val rgb = IntArray(grid.width * grid.height) { k -> if (grid[k%grid.width,k/grid.width]) 0xff000000.toInt() else -1 }
            assertEquals(text, PairingQr.fromPixels(rgb,grid.width,grid.height))
            val frame = ByteArray(rgb.size) { if (rgb[it] == -1) -1 else 0 }
            assertEquals(text, PairingQr.frame(frame,grid.width,grid.height))
            for (i in rgb.indices) rgb[i] = rgb[i] xor 0xffffff
            assertEquals(text, PairingQr.fromPixels(rgb,grid.width,grid.height))
        }
    }

    @Test fun imageAndCameraDecodeTheSamePayloadLocally() {
        val text = PAIR_PREFIX + "oversized?-" + "QR-x-12".repeat(95)
        val size = 680
        val pixels = QRCodeWriter().encode(text,BarcodeFormat.QR_CODE,size,size)
        val rgb = IntArray(size * size) { k -> if (pixels[k%size,k/size]) 0xff000000.toInt() else -1 }
        val luma = ByteArray(size * size) { if (rgb[it] == -1) -1 else 0 }
        assertEquals(text, PairingQr.fromPixels(rgb,size,size))
        assertEquals(text, PairingQr.frame(luma,size,size))
        assertNull(PairingQr.frame(ByteArray(size*size),size,size))
    }
}
