package com.rafi.cyroplayer.playback

import android.graphics.Bitmap
import java.io.ByteArrayOutputStream
import java.io.OutputStream

/**
 * Minimal, dependency-free animated GIF (GIF89a) encoder. Written from the public GIF
 * specification (not adapted from any third-party encoder) so the clip-to-GIF feature
 * doesn't need to pull in an external imaging library just for this one feature.
 *
 * Color handling: rather than running a full quantization pass (median-cut/NeuQuant) to
 * find each clip's best 256 colors — noticeably more code and CPU for a "quick GIF from
 * a few seconds of video" feature — this uses a fixed, deterministic 8×8×4 (256-entry)
 * RGB palette. Quality is adequate for short social-style clips; it will show visible
 * banding on smooth gradients compared to a real quantizer, which is the acknowledged
 * trade-off for keeping this self-contained.
 */
class GifEncoder(
    private val width: Int,
    private val height: Int,
    private val loop: Boolean = true
) {
    private companion object {
        // 3 bits red, 3 bits green, 2 bits blue = 256 combinations exactly.
        const val R_BITS = 3
        const val G_BITS = 3
        const val B_BITS = 2
        const val PALETTE_SIZE = 256
    }

    private val palette: IntArray = IntArray(PALETTE_SIZE * 3).also { pal ->
        for (r in 0 until (1 shl R_BITS)) {
            for (g in 0 until (1 shl G_BITS)) {
                for (b in 0 until (1 shl B_BITS)) {
                    val index = (r shl (G_BITS + B_BITS)) or (g shl B_BITS) or b
                    pal[index * 3] = (r * 255) / ((1 shl R_BITS) - 1)
                    pal[index * 3 + 1] = (g * 255) / ((1 shl G_BITS) - 1)
                    pal[index * 3 + 2] = (b * 255) / ((1 shl B_BITS) - 1)
                }
            }
        }
    }

    private fun quantize(pixel: Int): Int {
        val r = (pixel shr 16) and 0xFF
        val g = (pixel shr 8) and 0xFF
        val b = pixel and 0xFF
        val rq = r shr (8 - R_BITS)
        val gq = g shr (8 - G_BITS)
        val bq = b shr (8 - B_BITS)
        return (rq shl (G_BITS + B_BITS)) or (gq shl B_BITS) or bq
    }

    fun encode(frames: List<Bitmap>, delayCentiseconds: Int, out: OutputStream) {
        require(frames.isNotEmpty()) { "GIF needs at least one frame" }
        out.write("GIF89a".toByteArray(Charsets.US_ASCII))

        // Logical Screen Descriptor
        writeShort(out, width)
        writeShort(out, height)
        // Global Color Table flag=1, color resolution=7 (8 bits), sort=0, GCT size=7 (256 entries)
        out.write(0xF7)
        out.write(0) // background color index
        out.write(0) // pixel aspect ratio

        // Global Color Table
        val gct = ByteArray(PALETTE_SIZE * 3)
        for (i in palette.indices) gct[i] = palette[i].toByte()
        out.write(gct)

        // Application Extension — NETSCAPE2.0 loop count (0 = infinite)
        if (loop) {
            out.write(0x21); out.write(0xFF); out.write(11)
            out.write("NETSCAPE2.0".toByteArray(Charsets.US_ASCII))
            out.write(3); out.write(1)
            writeShort(out, 0)
            out.write(0)
        }

        frames.forEach { frame -> writeFrame(frame, delayCentiseconds, out) }

        out.write(0x3B) // trailer
    }

    private fun writeFrame(bitmap: Bitmap, delayCentiseconds: Int, out: OutputStream) {
        val scaled = if (bitmap.width != width || bitmap.height != height) {
            Bitmap.createScaledBitmap(bitmap, width, height, true)
        } else bitmap

        // Graphic Control Extension
        out.write(0x21); out.write(0xF9); out.write(4)
        out.write(0x04) // no transparency, disposal method = do not dispose
        writeShort(out, delayCentiseconds)
        out.write(0) // transparent color index (unused)
        out.write(0)

        // Image Descriptor
        out.write(0x2C)
        writeShort(out, 0); writeShort(out, 0)
        writeShort(out, width); writeShort(out, height)
        out.write(0) // no local color table, not interlaced

        val indices = ByteArray(width * height)
        val pixels = IntArray(width * height)
        scaled.getPixels(pixels, 0, width, 0, 0, width, height)
        for (i in pixels.indices) indices[i] = quantize(pixels[i]).toByte()

        val minCodeSize = 8 // matches our fixed 256-color palette
        out.write(minCodeSize)
        val compressed = LzwGifCompressor.compress(indices, minCodeSize)
        writeSubBlocks(out, compressed)
        out.write(0) // block terminator

        if (scaled !== bitmap) scaled.recycle()
    }

    private fun writeSubBlocks(out: OutputStream, data: ByteArray) {
        var offset = 0
        while (offset < data.size) {
            val chunk = minOf(255, data.size - offset)
            out.write(chunk)
            out.write(data, offset, chunk)
            offset += chunk
        }
    }

    private fun writeShort(out: OutputStream, value: Int) {
        out.write(value and 0xFF)
        out.write((value shr 8) and 0xFF)
    }
}

/** Standard GIF LZW variable-code-size compressor (per-frame, index-stream input). */
private object LzwGifCompressor {
    fun compress(indices: ByteArray, minCodeSize: Int): ByteArray {
        val clearCode = 1 shl minCodeSize
        val endCode = clearCode + 1
        var codeSize = minCodeSize + 1
        var nextCode = endCode + 1
        var table = HashMap<String, Int>()

        fun resetTable() {
            table = HashMap()
            for (i in 0 until clearCode) table[i.toChar().toString()] = i
            nextCode = endCode + 1
            codeSize = minCodeSize + 1
        }
        resetTable()

        val bitBuffer = BitWriter()
        bitBuffer.writeBits(clearCode, codeSize)

        var current = ""
        for (byte in indices) {
            val symbol = (byte.toInt() and 0xFF).toChar().toString()
            val combined = current + symbol
            if (table.containsKey(combined)) {
                current = combined
            } else {
                bitBuffer.writeBits(table[current] ?: clearCode, codeSize)
                if (nextCode < 4096) {
                    table[combined] = nextCode
                    nextCode++
                    if (nextCode > (1 shl codeSize) && codeSize < 12) codeSize++
                } else {
                    bitBuffer.writeBits(clearCode, codeSize)
                    resetTable()
                }
                current = symbol
            }
        }
        if (current.isNotEmpty()) bitBuffer.writeBits(table[current] ?: clearCode, codeSize)
        bitBuffer.writeBits(endCode, codeSize)
        return bitBuffer.toByteArray()
    }

    private class BitWriter {
        private val out = ByteArrayOutputStream()
        private var bitBuffer = 0
        private var bitCount = 0

        fun writeBits(value: Int, numBits: Int) {
            bitBuffer = bitBuffer or (value shl bitCount)
            bitCount += numBits
            while (bitCount >= 8) {
                out.write(bitBuffer and 0xFF)
                bitBuffer = bitBuffer ushr 8
                bitCount -= 8
            }
        }

        fun toByteArray(): ByteArray {
            if (bitCount > 0) out.write(bitBuffer and 0xFF)
            return out.toByteArray()
        }
    }
}
