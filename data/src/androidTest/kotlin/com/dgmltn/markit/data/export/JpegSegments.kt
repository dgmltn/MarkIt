package com.dgmltn.markit.data.export

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.util.zip.CRC32

/** One JPEG marker segment before the image data: [marker] is the byte after 0xFF. */
class JpegSegment(val marker: Int, val payload: ByteArray) {
    fun payloadStartsWith(prefix: String): Boolean {
        val bytes = prefix.toByteArray(Charsets.US_ASCII)
        return payload.size >= bytes.size && bytes.indices.all { payload[it] == bytes[it] }
    }
}

object JpegSegments {
    const val APP1 = 0xE1
    const val APP13 = 0xED
    private const val SOI = 0xD8
    private const val SOS = 0xDA
    private const val EOI = 0xD9

    /** The segments from SOI up to the start of scan. */
    fun scan(bytes: ByteArray): List<JpegSegment> {
        require(bytes.u8(0) == 0xFF && bytes.u8(1) == SOI) { "Not a JPEG" }
        val segments = mutableListOf<JpegSegment>()
        var at = 2
        while (at + 4 <= bytes.size) {
            require(bytes.u8(at) == 0xFF) { "Lost sync at $at" }
            val marker = bytes.u8(at + 1)
            if (marker == SOS || marker == EOI) break
            val length = (bytes.u8(at + 2) shl 8) or bytes.u8(at + 3)
            segments += JpegSegment(marker, bytes.copyOfRange(at + 4, at + 2 + length))
            at += 2 + length
        }
        return segments
    }

    /**
     * Inserts an Exif APP1 segment right after SOI whose IFD1 holds [thumbnail], so that
     * `ExifInterface` reports a thumbnail.
     */
    fun withExifThumbnail(jpeg: ByteArray, thumbnail: ByteArray): ByteArray {
        val ifd0Entries = 1
        val ifd1Entries = 3
        val ifd0Offset = 8
        val ifd1Offset = ifd0Offset + ifdSize(ifd0Entries)
        val thumbnailOffset = ifd1Offset + ifdSize(ifd1Entries)
        val tiff =
            ByteBuffer.allocate(thumbnailOffset + thumbnail.size).apply {
                put("MM".toByteArray()).putShort(0x2A).putInt(ifd0Offset)
                putShort(ifd0Entries.toShort())
                entry(tag = 0x0112, type = SHORT, value = 1 shl 16)
                putInt(ifd1Offset)
                putShort(ifd1Entries.toShort())
                entry(tag = 0x0103, type = SHORT, value = 6 shl 16)
                entry(tag = 0x0201, type = LONG, value = thumbnailOffset)
                entry(tag = 0x0202, type = LONG, value = thumbnail.size)
                putInt(0)
                put(thumbnail)
            }
        val payload = "Exif\u0000\u0000".toByteArray(Charsets.US_ASCII) + tiff.array()
        val segment =
            ByteBuffer.allocate(4 + payload.size)
                .put(0xFF.toByte())
                .put(APP1.toByte())
                .putShort((payload.size + 2).toShort())
                .put(payload)
                .array()
        return jpeg.copyOfRange(0, 2) + segment + jpeg.copyOfRange(2, jpeg.size)
    }

    private const val SHORT: Short = 3
    private const val LONG: Short = 4

    private fun ifdSize(entries: Int): Int = 2 + entries * 12 + 4

    private fun ByteBuffer.entry(tag: Int, type: Short, value: Int) {
        putShort(tag.toShort()).putShort(type).putInt(1).putInt(value)
    }
}

object PngChunks {
    private const val SIGNATURE_LENGTH = 8

    /** Every chunk type in order, such as `IHDR`, `IDAT`, `IEND`. */
    fun types(bytes: ByteArray): List<String> {
        val types = mutableListOf<String>()
        var at = SIGNATURE_LENGTH
        while (at + 8 <= bytes.size) {
            val length = ByteBuffer.wrap(bytes, at, 4).int
            types += String(bytes, at + 4, 4, Charsets.US_ASCII)
            at += 12 + length
        }
        return types
    }

    /** Inserts a `tEXt` chunk right after IHDR. */
    fun withText(png: ByteArray, keyword: String, text: String): ByteArray {
        val ihdrEnd = SIGNATURE_LENGTH + 12 + ByteBuffer.wrap(png, SIGNATURE_LENGTH, 4).int
        val data = keyword.toByteArray(Charsets.ISO_8859_1) + byteArrayOf(0) + text.toByteArray()
        val typeAndData = "tEXt".toByteArray(Charsets.US_ASCII) + data
        val crc = CRC32().apply { update(typeAndData) }.value.toInt()
        val chunk =
            ByteArrayOutputStream()
                .apply {
                    write(ByteBuffer.allocate(4).putInt(data.size).array())
                    write(typeAndData)
                    write(ByteBuffer.allocate(4).putInt(crc).array())
                }
                .toByteArray()
        return png.copyOfRange(0, ihdrEnd) + chunk + png.copyOfRange(ihdrEnd, png.size)
    }
}

private fun ByteArray.u8(index: Int): Int = this[index].toInt() and 0xFF
