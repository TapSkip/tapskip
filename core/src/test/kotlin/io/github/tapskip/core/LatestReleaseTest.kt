package io.github.tapskip.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

class LatestReleaseTest {
    @Test
    fun `reads the tag among the other fields`() {
        val body = """{"url": "https://example.org", "tag_name": "v1.2.3", "assets": [{"id": 1}]}"""

        assertEquals(SemanticVersion(1, 2, 3), read(body))
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "", "not json", "[]", "null", "{}", """{"tag_name": null}""", """{"tag_name": 1}""",
            """{"tag_name": ["v1.2.3"]}""", """{"tag_name": "1.2.3"}""",
            """{"tag_name": "v1.2.3-rc1"}""", """{"tag_name": "v1.2.3/../../evil"}""",
        ],
    )
    fun `ignores an answer without a valid tag`(body: String) {
        assertNull(read(body))
    }

    @Test
    fun `ignores an answer that is too large`() {
        val padding = " ".repeat(LatestRelease.MAX_SIZE_BYTES)

        assertNull(read("""{"tag_name": "v1.2.3"}$padding"""))
    }

    @ParameterizedTest
    @ValueSource(ints = [-1, 204, 301, 403, 404, 500])
    fun `ignores any other status without opening the body`(status: Int) {
        assertNull(LatestRelease.read(status) { error("body opened") })
    }

    @Test
    fun `offers only a newer version`() {
        assertEquals(SemanticVersion(0, 10, 0), LatestRelease.newerThan("0.9.1", "v0.10.0"))
        assertNull(LatestRelease.newerThan("0.9.1", "v0.9.1"))
        assertNull(LatestRelease.newerThan("0.9.1", "v0.9.0"))
    }

    @Test
    fun `offers nothing when a version is unknown`() {
        assertNull(LatestRelease.newerThan("0.9.1", null))
        assertNull(LatestRelease.newerThan("0.9.1", "latest"))
        assertNull(LatestRelease.newerThan("", "v1.0.0"))
    }

    private fun read(body: String): SemanticVersion? =
        LatestRelease.read(200) { body.byteInputStream() }
}
