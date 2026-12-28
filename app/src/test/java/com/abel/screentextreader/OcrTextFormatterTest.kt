package com.abel.screentextreader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OcrTextFormatterTest {

    @Test
    fun formatBlocks_preservesLineBreaksAndParagraphs() {
        val blocks = listOf(
            listOf("First line", "Second line"),
            listOf("Second paragraph line 1", "Second paragraph line 2")
        )

        val result = OcrTextFormatter.formatBlocks(blocks, fallbackRawText = "ignored")

        assertEquals(
            "First line\nSecond line\n\nSecond paragraph line 1\nSecond paragraph line 2",
            result
        )
    }

    @Test
    fun formatBlocks_trimsWhitespaceAndSkipsBlankBlocks() {
        val blocks = listOf(
            listOf("   ", ""),
            listOf("  Hello world  ", "  Line two\t"),
            emptyList(),
            listOf("  Footer  ")
        )

        val result = OcrTextFormatter.formatBlocks(blocks, fallbackRawText = "")

        assertEquals("Hello world\nLine two\n\nFooter", result)
    }

    @Test
    fun formatBlocks_fallsBackToNormalizedRawTextWhenBlocksEmpty() {
        val result = OcrTextFormatter.formatBlocks(
            blockLines = emptyList(),
            fallbackRawText = "  Line A\r\nLine B\r\n\r\n\r\nLine C  "
        )

        assertEquals("Line A\nLine B\n\nLine C", result)
    }

    @Test
    fun formatBlocks_returnsEmptyWhenNoTextDetected() {
        assertEquals("", OcrTextFormatter.formatBlocks(emptyList(), ""))
        assertEquals("", OcrTextFormatter.formatBlocks(listOf(listOf("   ")), "\n\t  "))
    }

    @Test
    fun countWords_handlesEmptySingleAndMultilineText() {
        assertEquals(0, OcrTextFormatter.countWords(""))
        assertEquals(0, OcrTextFormatter.countWords("   \n\t  "))
        assertEquals(1, OcrTextFormatter.countWords("Hello"))
        assertEquals(6, OcrTextFormatter.countWords("One two\nthree\t\tfour\n\nfive six"))
    }

    @Test
    fun isSupportedImageMimeType_acceptsRasterImagesAndNull() {
        assertTrue(OcrTextFormatter.isSupportedImageMimeType(null))
        assertTrue(OcrTextFormatter.isSupportedImageMimeType(""))
        assertTrue(OcrTextFormatter.isSupportedImageMimeType("image/jpeg"))
        assertTrue(OcrTextFormatter.isSupportedImageMimeType("image/png"))
        assertTrue(OcrTextFormatter.isSupportedImageMimeType("image/webp"))
        assertTrue(OcrTextFormatter.isSupportedImageMimeType("image/heic"))
        assertTrue(OcrTextFormatter.isSupportedImageMimeType("IMAGE/BMP"))
    }

    @Test
    fun isSupportedImageMimeType_rejectsNonImagesAndSvg() {
        assertFalse(OcrTextFormatter.isSupportedImageMimeType("application/pdf"))
        assertFalse(OcrTextFormatter.isSupportedImageMimeType("video/mp4"))
        assertFalse(OcrTextFormatter.isSupportedImageMimeType("text/plain"))
        assertFalse(OcrTextFormatter.isSupportedImageMimeType("image/svg+xml"))
    }

    @Test
    fun calculateInSampleSize_returnsExpectedPowerOfTwo() {
        assertEquals(1, OcrTextFormatter.calculateInSampleSize(1080, 1920, 2048))
        assertEquals(1, OcrTextFormatter.calculateInSampleSize(2048, 2048, 2048))
        assertEquals(2, OcrTextFormatter.calculateInSampleSize(4000, 3000, 2048))
        assertEquals(4, OcrTextFormatter.calculateInSampleSize(8000, 6000, 2048))
        assertEquals(1, OcrTextFormatter.calculateInSampleSize(0, 100, 2048))
        assertEquals(1, OcrTextFormatter.calculateInSampleSize(1000, 1000, 0))
    }
}
