package io.github.tapskip.core.markers

import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.ByteArrayInputStream
import java.io.InputStream

class RemoteMarkersTest {
    @Test
    fun `keeps a valid file with its etag`() {
        val result = RemoteMarkers.read(200, "\"abc\"") { VALID.inputStream() }

        val updated = assertInstanceOf(RemoteMarkersResult.Updated::class.java, result)
        assertArrayEquals(VALID, updated.bytes)
        assertEquals("\"abc\"", updated.etag)
    }

    @Test
    fun `keeps a valid file without etag`() {
        val result = RemoteMarkers.read(200, null) { VALID.inputStream() }

        assertNull(assertInstanceOf(RemoteMarkersResult.Updated::class.java, result).etag)
    }

    @Test
    fun `rejects an invalid file`() {
        val result = RemoteMarkers.read(200, "\"abc\"") { "{}".byteInputStream() }

        assertInstanceOf(RemoteMarkersResult.Rejected::class.java, result)
    }

    @Test
    fun `stops reading a file that is too large`() {
        val endless =
            object : InputStream() {
                var count = 0

                override fun read(): Int {
                    count++
                    return ' '.code
                }
            }

        val result = RemoteMarkers.read(200, null) { endless }

        assertInstanceOf(RemoteMarkersResult.Rejected::class.java, result)
        assertEquals(MarkersParser.MAX_SIZE_BYTES + 1, endless.count)
    }

    @Test
    fun `closes the body`() {
        var closed = false
        val body =
            object : ByteArrayInputStream(VALID) {
                override fun close() {
                    closed = true
                }
            }

        RemoteMarkers.read(200, null) { body }

        assertTrue(closed)
    }

    @Test
    fun `reports an unchanged file without opening the body`() {
        val result = RemoteMarkers.read(304, "\"abc\"") { error("body opened") }

        assertEquals(RemoteMarkersResult.NotModified, result)
    }

    @Test
    fun `rejects any other status without opening the body`() {
        for (status in listOf(-1, 204, 301, 404, 500)) {
            val result = RemoteMarkers.read(status, null) { error("body opened") }

            assertEquals(RemoteMarkersResult.Rejected("HTTP status $status"), result)
        }
    }

    private companion object {
        val VALID =
            """
            {
              "schemaVersion": 1,
              "markersVersion": 2,
              "minAppVersionCode": 0,
              "minYouTubeVersionCode": 0,
              "elements": {
                "skipButton": [{ "viewId": "skip" }],
                "adActive": [{ "viewId": "ad" }]
              }
            }
            """.trimIndent().toByteArray()
    }
}
