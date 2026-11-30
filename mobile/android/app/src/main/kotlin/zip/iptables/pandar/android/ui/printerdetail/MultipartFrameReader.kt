package zip.iptables.pandar.android.ui.printerdetail

import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.InputStream

private const val MAX_FRAME_BYTES = 8 * 1024 * 1024
private const val DEFAULT_BOUNDARY = "frame"

/**
 * Reads `multipart/x-mixed-replace` image parts (PNG or JPEG) from an HTTP stream.
 * Prefers exact `Content-Length` framing and falls back to boundary scanning.
 */
internal object MultipartFrameReader {
    fun parseBoundary(contentType: String?): String {
        if (contentType.isNullOrBlank()) return DEFAULT_BOUNDARY
        val match = Regex("""boundary\s*=\s*"?([^";\s]+)"?""", RegexOption.IGNORE_CASE)
            .find(contentType)
            ?.groupValues
            ?.getOrNull(1)
            ?.trim()
            ?.removePrefix("--")
        return match?.takeIf { it.isNotEmpty() } ?: DEFAULT_BOUNDARY
    }

    fun readFrames(
        stream: InputStream,
        boundary: String = DEFAULT_BOUNDARY,
        isActive: () -> Boolean = { true },
        onFrame: (ByteArray) -> Unit,
    ) {
        val input = if (stream is BufferedInputStream) stream else BufferedInputStream(stream, 16 * 1024)
        val delimiter = "--$boundary"
        val delimiterBytes = "\r\n$delimiter".toByteArray(Charsets.US_ASCII)

        // Advance to the first boundary line.
        while (isActive()) {
            val line = readAsciiLine(input) ?: return
            val trimmed = line.trim()
            if (trimmed == delimiter) break
            if (trimmed == "$delimiter--") return
        }

        while (isActive()) {
            var contentLength: Int? = null
            while (isActive()) {
                val line = readAsciiLine(input) ?: return
                if (line.isEmpty()) break
                val colon = line.indexOf(':')
                if (colon > 0) {
                    val name = line.substring(0, colon).trim()
                    if (name.equals("Content-Length", ignoreCase = true)) {
                        contentLength = line.substring(colon + 1).trim().toIntOrNull()
                    }
                }
            }

            if (contentLength != null) {
                if (contentLength <= 0 || contentLength > MAX_FRAME_BYTES) return
                val frame = readExact(input, contentLength) ?: return
                onFrame(frame)
                // Consume until the next boundary line.
                while (isActive()) {
                    val line = readAsciiLine(input) ?: return
                    val trimmed = line.trim()
                    if (trimmed == delimiter) break
                    if (trimmed == "$delimiter--") return
                }
            } else {
                val frame = readUntilDelimiter(input, delimiterBytes) ?: return
                if (frame.isNotEmpty()) {
                    onFrame(frame)
                }
                // After matching `\r\n--boundary`, consume remainder of boundary line (`\r\n` or `--\r\n`).
                val tail = readAsciiLine(input) ?: return
                if (tail.trim() == "--") return
            }
        }
    }

    private fun readAsciiLine(input: InputStream): String? {
        val out = ByteArrayOutputStream(64)
        while (true) {
            val b = input.read()
            if (b == -1) {
                return if (out.size() == 0) null else out.toString(Charsets.US_ASCII.name())
            }
            if (b == '\n'.code) {
                val bytes = out.toByteArray()
                val end = if (bytes.isNotEmpty() && bytes.last() == '\r'.code.toByte()) bytes.size - 1 else bytes.size
                return String(bytes, 0, end, Charsets.US_ASCII)
            }
            out.write(b)
            if (out.size() > 8192) return null
        }
    }

    private fun readExact(input: InputStream, count: Int): ByteArray? {
        val buffer = ByteArray(count)
        var offset = 0
        while (offset < count) {
            val read = input.read(buffer, offset, count - offset)
            if (read == -1) return null
            offset += read
        }
        return buffer
    }

    private fun readUntilDelimiter(input: InputStream, delimiter: ByteArray): ByteArray? {
        val out = ByteArrayOutputStream(16 * 1024)
        val tail = ByteArray(delimiter.size)
        var tailLen = 0
        while (true) {
            val b = input.read()
            if (b == -1) {
                if (out.size() == 0 && tailLen == 0) return null
                throw EOFException("Stream ended before multipart boundary")
            }
            if (tailLen < delimiter.size) {
                tail[tailLen++] = b.toByte()
            } else {
                out.write(tail[0].toInt() and 0xFF)
                System.arraycopy(tail, 1, tail, 0, delimiter.size - 1)
                tail[delimiter.size - 1] = b.toByte()
            }
            if (tailLen == delimiter.size && tail.contentEquals(delimiter)) {
                return out.toByteArray()
            }
            if (out.size() > MAX_FRAME_BYTES) return null
        }
    }
}
