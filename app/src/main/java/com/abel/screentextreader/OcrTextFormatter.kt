package com.abel.screentextreader

import com.google.mlkit.vision.text.Text

/**
 * Pure utility functions for formatting ML Kit OCR output, counting text stats,
 * validating image MIME types, and calculating safe bitmap downsampling factors.
 */
object OcrTextFormatter {

    /**
     * Converts an ML Kit [Text] result into readable plain text while preserving
     * line breaks within each block and blank lines between separate paragraphs/blocks.
     */
    fun formatRecognitionResult(visionText: Text): String {
        val blockLines = visionText.textBlocks.map { block ->
            block.lines.map { line -> line.text }
        }
        return formatBlocks(blockLines = blockLines, fallbackRawText = visionText.text)
    }

    /**
     * Formats structured block/line OCR output.
     * - Lines within a block are joined with `\n`.
     * - Separate non-empty blocks are joined with `\n\n`.
     * - Falls back to [fallbackRawText] when [blockLines] contains no usable text.
     */
    fun formatBlocks(blockLines: List<List<String>>, fallbackRawText: String): String {
        val formattedBlocks = blockLines.mapNotNull { lines ->
            val cleanedLines = lines
                .map { normalizeLine(it) }
                .filter { it.isNotEmpty() }
            if (cleanedLines.isEmpty()) {
                null
            } else {
                cleanedLines.joinToString(separator = "\n")
            }
        }

        if (formattedBlocks.isNotEmpty()) {
            return formattedBlocks.joinToString(separator = "\n\n")
        }

        return normalizeRawText(fallbackRawText)
    }

    /**
     * Counts whitespace-separated words in [text].
     */
    fun countWords(text: String): Int {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return 0
        return trimmed.split(Regex("\\s+")).count { it.isNotEmpty() }
    }

    /**
     * Returns true when [mimeType] is null (provider omitted MIME; let decoder verify)
     * or represents a raster image format supported by Android's BitmapFactory.
     */
    fun isSupportedImageMimeType(mimeType: String?): Boolean {
        if (mimeType.isNullOrBlank()) return true
        val normalized = mimeType.trim().lowercase()
        if (!normalized.startsWith("image/")) return false
        // Android BitmapFactory cannot decode vector SVG files.
        return normalized != "image/svg+xml"
    }

    /**
     * Computes a power-of-two sample size so neither decoded dimension exceeds
     * [maxDimension] significantly while preserving crisp text resolution for OCR.
     */
    fun calculateInSampleSize(rawWidth: Int, rawHeight: Int, maxDimension: Int): Int {
        if (rawWidth <= 0 || rawHeight <= 0 || maxDimension <= 0) return 1

        var sampleSize = 1
        while ((rawWidth / sampleSize) > maxDimension || (rawHeight / sampleSize) > maxDimension) {
            sampleSize *= 2
        }
        return sampleSize
    }

    private fun normalizeLine(line: String): String {
        return line
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .split('\n')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString(separator = "\n")
    }

    private fun normalizeRawText(rawText: String): String {
        if (rawText.isBlank()) return ""
        return rawText
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .lines()
            .joinToString(separator = "\n") { it.trim() }
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()
    }
}
