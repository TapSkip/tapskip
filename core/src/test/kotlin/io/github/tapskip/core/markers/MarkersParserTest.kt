package io.github.tapskip.core.markers

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assertions.fail
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import java.io.ByteArrayInputStream
import java.io.InputStream

class MarkersParserTest {
    @Test
    fun `reads the example file of the technical design`() {
        val markers = parseValid(EXAMPLE)

        assertEquals(12, markers.markersVersion)
        assertEquals(10_000, markers.minAppVersionCode)
        assertEquals(0L, markers.minYouTubeVersionCode)
        assertEquals(
            listOf(
                ViewIdCriterion("skip_ad_button"),
                TextCriterion(
                    TextField.CONTENT_DESCRIPTION,
                    TextMatch.STARTS_WITH,
                    listOf("ignorer", "skip"),
                ),
            ),
            markers.skipButton,
        )
        assertEquals(
            listOf(
                ViewIdCriterion("ad_badge"),
                TextCriterion(
                    TextField.TEXT,
                    TextMatch.EQUALS,
                    listOf("annonce", "sponsorisé", "ad", "sponsored"),
                ),
            ),
            markers.adActive,
        )
        assertEquals(listOf(ViewIdCriterion("ad_countdown")), markers.adCountdown)
    }

    @Test
    fun `reads every match mode`() {
        val markers =
            parseValid(
                file(
                    skipButton =
                        """
                        { "text": { "match": "equals", "values": ["a"] } },
                        { "text": { "match": "startsWith", "values": ["b"] } },
                        { "text": { "match": "contains", "values": ["c"] } }
                        """,
                ),
            )

        assertEquals(
            listOf(TextMatch.EQUALS, TextMatch.STARTS_WITH, TextMatch.CONTAINS),
            markers.skipButton.map { (it as TextCriterion).match },
        )
    }

    @Test
    fun `normalizes text values`() {
        val markers =
            parseValid(
                file(
                    skipButton =
                        """{ "text": { "match": "equals", "values": ["  Passer\u00A0L'ANNONCE "] } }""",
                ),
            )

        assertEquals(
            listOf("passer l'annonce"),
            (markers.skipButton.single() as TextCriterion).values,
        )
    }

    @Test
    fun `keeps view ids as written`() {
        val markers = parseValid(file(skipButton = """{ "viewId": "Skip_Ad_Button" }"""))

        assertEquals(ViewIdCriterion("Skip_Ad_Button"), markers.skipButton.single())
    }

    @Test
    fun `accepts a file without the optional adCountdown element`() {
        assertEquals(emptyList<Criterion>(), parseValid(file(adCountdown = null)).adCountdown)
    }

    @Test
    fun `accepts an empty optional element`() {
        assertEquals(emptyList<Criterion>(), parseValid(file(adCountdown = "")).adCountdown)
    }

    @Test
    fun `accepts large version codes for YouTube`() {
        val markers = parseValid(file(minYouTubeVersionCode = "3000000000"))

        assertEquals(3_000_000_000L, markers.minYouTubeVersionCode)
    }

    // Size

    @Test
    fun `accepts a file of exactly the maximum size`() {
        val bytes = padTo(file(), MarkersParser.MAX_SIZE_BYTES)

        assertTrue(MarkersParser.parse(bytes) is MarkersResult.Valid)
        assertTrue(MarkersParser.parse(ByteArrayInputStream(bytes)) is MarkersResult.Valid)
    }

    @Test
    fun `rejects a file one byte over the maximum size`() {
        val bytes = padTo(file(), MarkersParser.MAX_SIZE_BYTES + 1)

        assertInvalid("file: larger than 65536 bytes", MarkersParser.parse(bytes))
        assertInvalid(
            "file: larger than 65536 bytes",
            MarkersParser.parse(ByteArrayInputStream(bytes)),
        )
    }

    @Test
    fun `stops reading an endless stream after the maximum size plus one byte`() {
        val stream = EndlessStream()

        assertInvalid("file: larger than 65536 bytes", MarkersParser.parse(stream))
        assertEquals(MarkersParser.MAX_SIZE_BYTES + 1L, stream.bytesRead)
    }

    @Test
    fun `reads a stream that returns its bytes in small chunks`() {
        val bytes = file().toByteArray()
        val stream =
            object : InputStream() {
                private var position = 0

                override fun read(): Int =
                    if (position <
                        bytes.size
                    ) {
                        bytes[position++].toInt()
                    } else {
                        -1
                    }

                override fun read(
                    b: ByteArray,
                    off: Int,
                    len: Int,
                ): Int {
                    if (position >= bytes.size) return -1
                    b[off] = bytes[position++]
                    return 1
                }
            }

        assertTrue(MarkersParser.parse(stream) is MarkersResult.Valid)
    }

    // Encoding and syntax

    @Test
    fun `rejects bytes that are not UTF-8`() {
        val bytes = file().toByteArray() + byteArrayOf(0xC3.toByte())

        assertInvalid("file: not valid UTF-8", MarkersParser.parse(bytes))
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "",
            "{",
            "{ schemaVersion: 1 }",
            "{ \"schemaVersion\": 1, }",
            "// comment\n{}",
            "{ \"schemaVersion\": 1 } trailing",
        ],
    )
    fun `rejects text that is not strict JSON`(text: String) {
        assertInvalid("file: not valid JSON", MarkersParser.parse(text.toByteArray()))
    }

    @Test
    fun `survives deeply nested arrays without crashing`() {
        val depth = 30_000
        val text = "[".repeat(depth) + "]".repeat(depth)

        val result = MarkersParser.parse(text.toByteArray())

        assertTrue(result is MarkersResult.Invalid, "$result")
    }

    @Test
    fun `rejects a root that is not an object`() {
        assertInvalid("root: must be an object", parse("[]"))
    }

    // Root fields

    @Test
    fun `rejects a missing schema version`() {
        assertInvalid("schemaVersion: is missing", parse("{}"))
    }

    @Test
    fun `reports an unsupported schema version before unknown keys`() {
        assertInvalid(
            "schemaVersion: unsupported version 2",
            parse(file(schemaVersion = "2", extraRootField = """"newField": true""")),
        )
    }

    @ParameterizedTest
    @ValueSource(strings = ["\"1\"", "1.0", "1e0", "true", "null", "[1]", "{}"])
    fun `rejects a schema version that is not an integer`(value: String) {
        assertInvalid("schemaVersion: must be an integer", parse(file(schemaVersion = value)))
    }

    @Test
    fun `rejects an unknown root key`() {
        assertInvalid(
            "root: unknown key \"regex\"",
            parse(file(extraRootField = """"regex": ".*"""")),
        )
    }

    @Test
    fun `rejects a markers version below 1`() {
        assertInvalid("markersVersion: must be at least 1", parse(file(markersVersion = "0")))
    }

    @Test
    fun `rejects a markers version that does not fit in an Int`() {
        assertInvalid("markersVersion: too large", parse(file(markersVersion = "2147483648")))
    }

    @Test
    fun `rejects a number too large for a Long`() {
        assertInvalid(
            "minYouTubeVersionCode: must be an integer",
            parse(file(minYouTubeVersionCode = "9223372036854775808")),
        )
    }

    @Test
    fun `rejects negative minimum versions`() {
        assertInvalid(
            "minAppVersionCode: must be at least 0",
            parse(file(minAppVersionCode = "-1")),
        )
        assertInvalid(
            "minYouTubeVersionCode: must be at least 0",
            parse(file(minYouTubeVersionCode = "-1")),
        )
    }

    @Test
    fun `rejects missing root fields`() {
        assertInvalid("markersVersion: is missing", parse(file(markersVersion = null)))
        assertInvalid("minAppVersionCode: is missing", parse(file(minAppVersionCode = null)))
        assertInvalid(
            "minYouTubeVersionCode: is missing",
            parse(file(minYouTubeVersionCode = null)),
        )
        assertInvalid(
            "elements: is missing",
            parse("{ $VERSION_FIELDS }"),
        )
    }

    // Elements

    @Test
    fun `rejects elements that are not an object`() {
        assertInvalid(
            "elements: must be an object",
            parse("""{ $VERSION_FIELDS, "elements": [] }"""),
        )
    }

    @Test
    fun `rejects an unknown element`() {
        assertInvalid(
            "elements: unknown key \"playButton\"",
            parse(file(extraElement = """"playButton": [{ "viewId": "play" }]""")),
        )
    }

    @Test
    fun `rejects a missing required element`() {
        assertInvalid("elements.skipButton: is missing", parse(file(skipButton = null)))
        assertInvalid("elements.adActive: is missing", parse(file(adActive = null)))
    }

    @Test
    fun `rejects an empty required element`() {
        assertInvalid("elements.skipButton: must not be empty", parse(file(skipButton = "")))
        assertInvalid("elements.adActive: must not be empty", parse(file(adActive = "")))
    }

    @Test
    fun `rejects an element that is not an array`() {
        assertInvalid(
            "elements.adCountdown: must be an array",
            parse(
                """
                { "schemaVersion": 1, "markersVersion": 1, "minAppVersionCode": 0,
                  "minYouTubeVersionCode": 0, "elements": {
                    "skipButton": [{ "viewId": "a" }], "adActive": [{ "viewId": "b" }],
                    "adCountdown": { "viewId": "c" } } }
                """,
            ),
        )
    }

    @Test
    fun `accepts the maximum number of criteria and rejects one more`() {
        val max = MarkersParser.MAX_CRITERIA_PER_ELEMENT

        assertEquals(max, parseValid(file(skipButton = viewIds(max))).skipButton.size)
        assertInvalid(
            "elements.skipButton: more than 32 criteria",
            parse(file(skipButton = viewIds(max + 1))),
        )
    }

    // Criteria

    @ParameterizedTest
    @ValueSource(
        strings = [
            "{}",
            """{ "viewId": "a", "text": { "match": "equals", "values": ["b"] } }""",
        ],
    )
    fun `rejects a criterion without exactly one key`(criterion: String) {
        assertInvalid(
            "elements.skipButton[0]: must have exactly one of viewId, text, contentDescription",
            parse(file(skipButton = criterion)),
        )
    }

    @Test
    fun `rejects an unknown criterion key`() {
        assertInvalid(
            "elements.skipButton[0]: unknown key \"className\"",
            parse(file(skipButton = """{ "className": "Button" }""")),
        )
    }

    @Test
    fun `rejects a criterion that is not an object`() {
        assertInvalid(
            "elements.adActive[1]: must be an object",
            parse(file(adActive = """{ "viewId": "a" }, "b"""")),
        )
    }

    @Test
    fun `rejects a view id that is not a string`() {
        assertInvalid(
            "elements.skipButton[0].viewId: must be a string",
            parse(file(skipButton = """{ "viewId": 12 }""")),
        )
    }

    @Test
    fun `rejects a text criterion that is not an object`() {
        assertInvalid(
            "elements.skipButton[0].text: must be an object",
            parse(file(skipButton = """{ "text": "Skip" }""")),
        )
    }

    @Test
    fun `rejects an unknown key in a text criterion`() {
        assertInvalid(
            "elements.skipButton[0].text: unknown key \"ignoreCase\"",
            parse(
                file(
                    skipButton =
                        """{ "text": { "match": "equals", "values": ["a"], "ignoreCase": 1 } }""",
                ),
            ),
        )
    }

    @Test
    fun `rejects a text criterion without match or values`() {
        assertInvalid(
            "elements.skipButton[0].text.match: is missing",
            parse(file(skipButton = """{ "text": { "values": ["a"] } }""")),
        )
        assertInvalid(
            "elements.skipButton[0].contentDescription.values: is missing",
            parse(file(skipButton = """{ "contentDescription": { "match": "equals" } }""")),
        )
    }

    @ParameterizedTest
    @ValueSource(strings = ["\"regex\"", "\"Equals\"", "\"endsWith\""])
    fun `rejects an unknown match mode`(match: String) {
        assertInvalid(
            "elements.skipButton[0].text.match: must be one of equals, startsWith, contains",
            parse(file(skipButton = """{ "text": { "match": $match, "values": ["a"] } }""")),
        )
    }

    @Test
    fun `rejects values that are not an array`() {
        assertInvalid(
            "elements.skipButton[0].text.values: must be an array",
            parse(file(skipButton = """{ "text": { "match": "equals", "values": "a" } }""")),
        )
    }

    @Test
    fun `rejects an empty list of values`() {
        assertInvalid(
            "elements.skipButton[0].text.values: must not be empty",
            parse(file(skipButton = """{ "text": { "match": "equals", "values": [] } }""")),
        )
    }

    @Test
    fun `accepts the maximum number of values and rejects one more`() {
        val max = MarkersParser.MAX_VALUES_PER_CRITERION

        val markers = parseValid(file(skipButton = textCriterion(values(max))))
        assertEquals(max, (markers.skipButton.single() as TextCriterion).values.size)
        assertInvalid(
            "elements.skipButton[0].text.values: more than 16 values",
            parse(file(skipButton = textCriterion(values(max + 1)))),
        )
    }

    // Strings

    @Test
    fun `accepts a string of the maximum length and rejects one more character`() {
        val max = MarkersParser.MAX_STRING_LENGTH

        assertTrue(parse(file(skipButton = viewId("a".repeat(max)))) is MarkersResult.Valid)
        assertInvalid(
            "elements.skipButton[0].viewId: longer than 128 characters",
            parse(file(skipButton = viewId("a".repeat(max + 1)))),
        )
    }

    @Test
    fun `rejects an empty string`() {
        assertInvalid(
            "elements.skipButton[0].viewId: must not be empty",
            parse(file(skipButton = viewId(""))),
        )
    }

    @ParameterizedTest
    @ValueSource(strings = ["\\u0000", "\\u0007", "\\n", "\\t", "\\u007F", "\\u0085"])
    fun `rejects control characters`(escaped: String) {
        assertInvalid(
            "elements.skipButton[0].text.values[0]: must not contain control characters",
            parse(file(skipButton = textCriterion("\"Skip${escaped}Ad\""))),
        )
    }

    @Test
    fun `rejects a value that is blank once normalized`() {
        assertInvalid(
            "elements.skipButton[0].text.values[1]: must not be blank",
            parse(file(skipButton = textCriterion("\"Skip\", \" \\u00A0 \""))),
        )
    }

    @Test
    fun `rejects a value that is not a string`() {
        assertInvalid(
            "elements.skipButton[0].text.values[0]: must be a string",
            parse(file(skipButton = textCriterion("null"))),
        )
    }

    private fun parse(text: String): MarkersResult =
        MarkersParser.parse(text.trimIndent().toByteArray())

    private fun parseValid(text: String): Markers =
        when (val result = parse(text)) {
            is MarkersResult.Valid -> result.markers
            is MarkersResult.Invalid -> fail("Expected a valid file, got: ${result.reason}")
        }

    private fun assertInvalid(
        reason: String,
        result: MarkersResult,
    ) {
        assertEquals(MarkersResult.Invalid(reason), result)
    }

    private fun padTo(
        text: String,
        size: Int,
    ): ByteArray {
        val bytes = text.toByteArray()
        return bytes + ByteArray(size - bytes.size) { ' '.code.toByte() }
    }

    private fun viewId(id: String) = """{ "viewId": "$id" }"""

    private fun viewIds(count: Int) = (1..count).joinToString { viewId("id_$it") }

    private fun textCriterion(values: String) =
        """{ "text": { "match": "contains", "values": [$values] } }"""

    private fun values(count: Int) = (1..count).joinToString { "\"value $it\"" }

    /**
     * Builds a marker file. A `null` argument leaves the field out; for elements, an empty string
     * gives an empty list.
     */
    private fun file(
        schemaVersion: String? = "1",
        markersVersion: String? = "1",
        minAppVersionCode: String? = "0",
        minYouTubeVersionCode: String? = "0",
        skipButton: String? = viewId("skip_ad_button"),
        adActive: String? = viewId("ad_badge"),
        adCountdown: String? = viewId("ad_countdown"),
        extraRootField: String? = null,
        extraElement: String? = null,
    ): String {
        val elements =
            listOfNotNull(
                skipButton?.let { "\"skipButton\": [$it]" },
                adActive?.let { "\"adActive\": [$it]" },
                adCountdown?.let { "\"adCountdown\": [$it]" },
                extraElement,
            )
        val root =
            listOfNotNull(
                schemaVersion?.let { "\"schemaVersion\": $it" },
                markersVersion?.let { "\"markersVersion\": $it" },
                minAppVersionCode?.let { "\"minAppVersionCode\": $it" },
                minYouTubeVersionCode?.let { "\"minYouTubeVersionCode\": $it" },
                "\"elements\": { ${elements.joinToString()} }",
                extraRootField,
            )
        return "{ ${root.joinToString()} }"
    }

    private class EndlessStream : InputStream() {
        var bytesRead = 0L
            private set

        override fun read(): Int {
            bytesRead++
            return ' '.code
        }

        override fun read(
            b: ByteArray,
            off: Int,
            len: Int,
        ): Int {
            b.fill(' '.code.toByte(), off, off + len)
            bytesRead += len
            return len
        }
    }

    private companion object {
        const val VERSION_FIELDS =
            """"schemaVersion": 1, "markersVersion": 1, """ +
                """"minAppVersionCode": 0, "minYouTubeVersionCode": 0"""

        val EXAMPLE =
            """
            {
              "schemaVersion": 1,
              "markersVersion": 12,
              "minAppVersionCode": 10000,
              "minYouTubeVersionCode": 0,
              "elements": {
                "skipButton": [
                  { "viewId": "skip_ad_button" },
                  {
                    "contentDescription": { "match": "startsWith", "values": ["Ignorer", "Skip"] }
                  }
                ],
                "adActive": [
                  { "viewId": "ad_badge" },
                  {
                    "text": {
                      "match": "equals",
                      "values": ["Annonce", "Sponsorisé", "Ad", "Sponsored"]
                    }
                  }
                ],
                "adCountdown": [
                  { "viewId": "ad_countdown" }
                ]
              }
            }
            """
    }
}
