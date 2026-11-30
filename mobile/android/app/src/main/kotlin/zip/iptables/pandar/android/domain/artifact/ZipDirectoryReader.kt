package zip.iptables.pandar.android.domain.artifact

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets
import java.util.zip.DataFormatException
import java.util.zip.Inflater

internal data class ZipEntryHeader(
    val name: String,
    val compressionMethod: Int,
    val compressedSize: Long,
    val uncompressedSize: Long,
    val localHeaderOffset: Long,
)

internal class ZipDirectoryReader private constructor(
    private val data: ByteArray,
    val entries: List<ZipEntryHeader>,
    val truncated: Boolean,
) {
    fun readEntryText(entry: ZipEntryHeader, maxBytes: Int): String? {
        if (entry.uncompressedSize < 0 || entry.uncompressedSize > maxBytes) {
            return null
        }
        if (entry.localHeaderOffset < 0 || entry.localHeaderOffset > data.size - 30L) {
            return null
        }
        val offset = entry.localHeaderOffset.toInt()
        if (readU32(data, offset) != LFH_SIGNATURE) {
            return null
        }
        val nameLen = readU16(data, offset + 26)
        val extraLen = readU16(data, offset + 28)
        val dataStart = entry.localHeaderOffset + 30L + nameLen + extraLen
        val dataEnd = dataStart + entry.compressedSize
        if (dataStart < 0 || dataEnd > data.size || entry.compressedSize < 0) {
            return null
        }

        val rawBytes = when (entry.compressionMethod) {
            COMPRESSION_STORED -> {
                if (entry.compressedSize > maxBytes) return null
                data.copyOfRange(dataStart.toInt(), dataEnd.toInt())
            }
            COMPRESSION_DEFLATE -> inflateBounded(
                data,
                dataStart.toInt(),
                entry.compressedSize.toInt(),
                maxBytes,
            ) ?: return null
            else -> return null
        }
        return decodeUtf8Strict(rawBytes, 0, rawBytes.size)
    }

    companion object {
        private const val EOCD_SIGNATURE = 0x06054b50L
        private const val ZIP64_LOCATOR_SIGNATURE = 0x07064b50L
        private const val ZIP64_EOCD_SIGNATURE = 0x06064b50L
        private const val CD_SIGNATURE = 0x02014b50L
        private const val LFH_SIGNATURE = 0x04034b50L
        private const val ZIP64_EXTRA_ID = 0x0001
        private const val MAX_EOCD_SEARCH = 22 + 65535
        private const val COMPRESSION_STORED = 0
        private const val COMPRESSION_DEFLATE = 8

        fun open(data: ByteArray, maxEntries: Int): ZipDirectoryReader? {
            if (data.size < 22) return null
            val eocdOffset = findEocdOffset(data)
            if (eocdOffset < 0) return null

            var totalEntries = readU16(data, eocdOffset + 10).toLong()
            var cdSize = readU32(data, eocdOffset + 12)
            var cdOffset = readU32(data, eocdOffset + 16)

            if (totalEntries == 0xffffL || cdSize == 0xffffffffL || cdOffset == 0xffffffffL) {
                val zip64 = readZip64Eocd(data, eocdOffset) ?: return null
                totalEntries = zip64.totalEntries
                cdSize = zip64.cdSize
                cdOffset = zip64.cdOffset
            }

            if (cdOffset < 0 || cdSize < 0 || cdOffset + cdSize > data.size) {
                return null
            }

            val cdEnd = (cdOffset + cdSize).toInt()
            var cursor = cdOffset.toInt()
            val limit = minOf(totalEntries, maxEntries.toLong()).toInt()
            val entries = ArrayList<ZipEntryHeader>(limit)

            for (i in 0 until limit) {
                if (cursor + 46 > cdEnd) return null
                if (readU32(data, cursor) != CD_SIGNATURE) return null

                val method = readU16(data, cursor + 10)
                var compressedSize = readU32(data, cursor + 20)
                var uncompressedSize = readU32(data, cursor + 24)
                val nameLen = readU16(data, cursor + 28)
                val extraLen = readU16(data, cursor + 30)
                val commentLen = readU16(data, cursor + 32)
                var localHeaderOffset = readU32(data, cursor + 42)

                val nameStart = cursor + 46
                val extraStart = nameStart + nameLen
                val nextCursor = extraStart + extraLen + commentLen
                if (nextCursor > cdEnd) return null

                if (
                    uncompressedSize == 0xffffffffL ||
                    compressedSize == 0xffffffffL ||
                    localHeaderOffset == 0xffffffffL
                ) {
                    val z64 = readZip64Extra(
                        data,
                        extraStart,
                        extraLen,
                        needUncompressed = uncompressedSize == 0xffffffffL,
                        needCompressed = compressedSize == 0xffffffffL,
                        needOffset = localHeaderOffset == 0xffffffffL,
                    ) ?: return null
                    z64.uncompressedSize?.let { uncompressedSize = it }
                    z64.compressedSize?.let { compressedSize = it }
                    z64.localHeaderOffset?.let { localHeaderOffset = it }
                }

                val name = decodeUtf8Strict(data, nameStart, nameLen)
                if (name != null) {
                    entries.add(
                        ZipEntryHeader(
                            name = name,
                            compressionMethod = method,
                            compressedSize = compressedSize,
                            uncompressedSize = uncompressedSize,
                            localHeaderOffset = localHeaderOffset,
                        ),
                    )
                }
                cursor = nextCursor
            }

            return ZipDirectoryReader(
                data = data,
                entries = entries,
                truncated = totalEntries > maxEntries,
            )
        }

        private data class Zip64Eocd(val totalEntries: Long, val cdSize: Long, val cdOffset: Long)

        private data class Zip64Extra(
            val uncompressedSize: Long?,
            val compressedSize: Long?,
            val localHeaderOffset: Long?,
        )

        private fun findEocdOffset(data: ByteArray): Int {
            val minOffset = maxOf(0, data.size - MAX_EOCD_SEARCH)
            for (offset in (data.size - 22) downTo minOffset) {
                if (readU32(data, offset) != EOCD_SIGNATURE) continue
                val commentLen = readU16(data, offset + 20)
                if (offset + 22 + commentLen == data.size) {
                    return offset
                }
            }
            return -1
        }

        private fun readZip64Eocd(data: ByteArray, eocdOffset: Int): Zip64Eocd? {
            val locatorOffset = eocdOffset - 20
            if (locatorOffset < 0) return null
            if (readU32(data, locatorOffset) != ZIP64_LOCATOR_SIGNATURE) return null
            val recordOffset = readI64(data, locatorOffset + 8)
            if (recordOffset < 0 || recordOffset + 56 > data.size) return null
            val pos = recordOffset.toInt()
            if (readU32(data, pos) != ZIP64_EOCD_SIGNATURE) return null
            return Zip64Eocd(
                totalEntries = readI64(data, pos + 32),
                cdSize = readI64(data, pos + 40),
                cdOffset = readI64(data, pos + 48),
            )
        }

        private fun readZip64Extra(
            data: ByteArray,
            extraStart: Int,
            extraLen: Int,
            needUncompressed: Boolean,
            needCompressed: Boolean,
            needOffset: Boolean,
        ): Zip64Extra? {
            val end = extraStart + extraLen
            var pos = extraStart
            while (pos + 4 <= end) {
                val id = readU16(data, pos)
                val size = readU16(data, pos + 2)
                val fieldStart = pos + 4
                val fieldEnd = fieldStart + size
                if (fieldEnd > end) return null
                if (id == ZIP64_EXTRA_ID) {
                    var cursor = fieldStart
                    var uncompressed: Long? = null
                    var compressed: Long? = null
                    var offset: Long? = null
                    if (needUncompressed) {
                        if (cursor + 8 > fieldEnd) return null
                        uncompressed = readI64(data, cursor)
                        cursor += 8
                    }
                    if (needCompressed) {
                        if (cursor + 8 > fieldEnd) return null
                        compressed = readI64(data, cursor)
                        cursor += 8
                    }
                    if (needOffset) {
                        if (cursor + 8 > fieldEnd) return null
                        offset = readI64(data, cursor)
                    }
                    return Zip64Extra(uncompressed, compressed, offset)
                }
                pos = fieldEnd
            }
            return null
        }

        private fun inflateBounded(
            data: ByteArray,
            offset: Int,
            length: Int,
            maxBytes: Int,
        ): ByteArray? {
            val inflater = Inflater(true)
            return try {
                inflater.setInput(data, offset, length)
                val out = ByteArrayOutputStream(minOf(maxBytes, 4096))
                val buffer = ByteArray(4096)
                var total = 0
                while (!inflater.finished()) {
                    val count = inflater.inflate(buffer)
                    if (count == 0) {
                        if (inflater.needsInput() || inflater.needsDictionary()) {
                            return null
                        }
                        continue
                    }
                    total += count
                    if (total > maxBytes) {
                        return null
                    }
                    out.write(buffer, 0, count)
                }
                out.toByteArray()
            } catch (_: DataFormatException) {
                null
            } finally {
                inflater.end()
            }
        }

        private fun decodeUtf8Strict(bytes: ByteArray, offset: Int, length: Int): String? {
            return try {
                StandardCharsets.UTF_8
                    .newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes, offset, length))
                    .toString()
            } catch (_: CharacterCodingException) {
                null
            }
        }

        private fun readU16(data: ByteArray, offset: Int): Int {
            return (data[offset].toInt() and 0xff) or
                ((data[offset + 1].toInt() and 0xff) shl 8)
        }

        private fun readU32(data: ByteArray, offset: Int): Long {
            return (data[offset].toLong() and 0xffL) or
                ((data[offset + 1].toLong() and 0xffL) shl 8) or
                ((data[offset + 2].toLong() and 0xffL) shl 16) or
                ((data[offset + 3].toLong() and 0xffL) shl 24)
        }

        private fun readI64(data: ByteArray, offset: Int): Long {
            val low = readU32(data, offset)
            val high = readU32(data, offset + 4)
            return low or (high shl 32)
        }
    }
}
