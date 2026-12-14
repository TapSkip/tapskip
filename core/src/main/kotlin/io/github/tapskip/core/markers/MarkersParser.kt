package io.github.tapskip.core.markers

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets

/** Outcome of [MarkersParser.parse]. */
public sealed interface MarkersResult {
    /**
     * The file is valid.
     *
     * @property markers The marker set read from the file.
     */
    public data class Valid(
        val markers: Markers,
    ) : MarkersResult

    /**
     * The file is rejected as a whole.
     *
     * @property reason The first deviation found, with its location in the file, for contributors
     * and CI. It quotes nothing from the file but key names and numbers.
     */
    public data class Invalid(
        val reason: String,
    ) : MarkersResult
}

/**
 * Reads and validates a marker file (`markers.json`, schema version 1).
 *
 * The same validation serves the app, for the bundled and the downloaded files, and CI. A file is
 * rejected as a whole at the first deviation from the format: the caller then keeps the last
 * valid marker set.
 */
public object MarkersParser {
    /** Largest accepted file, in bytes. */
    public const val MAX_SIZE_BYTES: Int = 64 * 1024

    /** The only `schemaVersion` this version of TapSkip understands. */
    public const val SUPPORTED_SCHEMA_VERSION: Int = 1

    /** Largest number of criteria in one element. */
    public const val MAX_CRITERIA_PER_ELEMENT: Int = 32

    /** Largest number of values in one text criterion. */
    public const val MAX_VALUES_PER_CRITERION: Int = 16

    /** Longest accepted string, in UTF-16 code units. */
    public const val MAX_STRING_LENGTH: Int = 128

    private const val KEY_SCHEMA_VERSION = "schemaVersion"
    private const val KEY_MARKERS_VERSION = "markersVersion"
    private const val KEY_MIN_APP_VERSION_CODE = "minAppVersionCode"
    private const val KEY_MIN_YOUTUBE_VERSION_CODE = "minYouTubeVersionCode"
    private const val KEY_ELEMENTS = "elements"
    private val ROOT_KEYS =
        setOf(
            KEY_SCHEMA_VERSION,
            KEY_MARKERS_VERSION,
            KEY_MIN_APP_VERSION_CODE,
            KEY_MIN_YOUTUBE_VERSION_CODE,
            KEY_ELEMENTS,
        )

    private const val KEY_SKIP_BUTTON = "skipButton"
    private const val KEY_AD_ACTIVE = "adActive"
    private const val KEY_AD_COUNTDOWN = "adCountdown"
    private val ELEMENT_KEYS = setOf(KEY_SKIP_BUTTON, KEY_AD_ACTIVE, KEY_AD_COUNTDOWN)

    private const val KEY_VIEW_ID = "viewId"
    private const val KEY_TEXT = "text"
    private const val KEY_CONTENT_DESCRIPTION = "contentDescription"
    private val CRITERION_KEYS = setOf(KEY_VIEW_ID, KEY_TEXT, KEY_CONTENT_DESCRIPTION)

    private const val KEY_MATCH = "match"
    private const val KEY_VALUES = "values"
    private val TEXT_CRITERION_KEYS = setOf(KEY_MATCH, KEY_VALUES)

    private val MATCHES =
        mapOf(
            "equals" to TextMatch.EQUALS,
            "startsWith" to TextMatch.STARTS_WITH,
            "contains" to TextMatch.CONTAINS,
        )

    /**
     * Reads a marker file from [input], without closing it.
     *
     * Reading stops after [MAX_SIZE_BYTES] + 1 bytes: a larger file is rejected without being
     * loaded.
     */
    public fun parse(input: InputStream): MarkersResult {
        val buffer = ByteArray(MAX_SIZE_BYTES + 1)
        var size = 0
        while (size < buffer.size) {
            val read = input.read(buffer, size, buffer.size - size)
            if (read < 0) break
            size += read
        }
        return parse(buffer.copyOf(size))
    }

    /** Reads a marker file from its raw UTF-8 [bytes]. */
    public fun parse(bytes: ByteArray): MarkersResult {
        if (bytes.size > MAX_SIZE_BYTES) {
            return MarkersResult.Invalid("file: larger than $MAX_SIZE_BYTES bytes")
        }
        val text =
            try {
                StandardCharsets.UTF_8
                    .newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes))
                    .toString()
            } catch (e: CharacterCodingException) {
                return MarkersResult.Invalid("file: not valid UTF-8")
            }
        val root =
            try {
                Json.parseToJsonElement(text)
            } catch (e: SerializationException) {
                return MarkersResult.Invalid("file: not valid JSON")
            }
        return try {
            MarkersResult.Valid(readMarkers(root))
        } catch (e: InvalidMarkersException) {
            MarkersResult.Invalid(e.message)
        }
    }

    private fun readMarkers(root: JsonElement): Markers {
        val path = "root"
        val obj = root.asObject(path)
        // Checked before the keys, so that a file written for a newer schema is reported as such
        // rather than as having unknown keys.
        val schemaVersion = obj.requiredLong(KEY_SCHEMA_VERSION, path)
        if (schemaVersion != SUPPORTED_SCHEMA_VERSION.toLong()) {
            fail(path(path, KEY_SCHEMA_VERSION), "unsupported version $schemaVersion")
        }
        obj.checkKeys(path, ROOT_KEYS)
        val markersVersion = obj.requiredInt(KEY_MARKERS_VERSION, path, min = 1)
        val minAppVersionCode = obj.requiredInt(KEY_MIN_APP_VERSION_CODE, path, min = 0)
        val minYouTubeVersionCode = obj.requiredLong(KEY_MIN_YOUTUBE_VERSION_CODE, path, min = 0)

        val elementsPath = path(path, KEY_ELEMENTS)
        val elements = obj.required(KEY_ELEMENTS, path).asObject(elementsPath)
        elements.checkKeys(elementsPath, ELEMENT_KEYS)
        return Markers(
            markersVersion = markersVersion,
            minAppVersionCode = minAppVersionCode,
            minYouTubeVersionCode = minYouTubeVersionCode,
            skipButton = elements.readElement(KEY_SKIP_BUTTON, elementsPath, required = true),
            adActive = elements.readElement(KEY_AD_ACTIVE, elementsPath, required = true),
            adCountdown = elements.readElement(KEY_AD_COUNTDOWN, elementsPath, required = false),
        )
    }

    private fun JsonObject.readElement(
        key: String,
        parentPath: String,
        required: Boolean,
    ): List<Criterion> {
        val path = path(parentPath, key)
        val element = this[key]
        if (element == null) {
            if (required) fail(path, "is missing")
            return emptyList()
        }
        val criteria = element.asArray(path)
        if (required && criteria.isEmpty()) fail(path, "must not be empty")
        if (criteria.size > MAX_CRITERIA_PER_ELEMENT) {
            fail(path, "more than $MAX_CRITERIA_PER_ELEMENT criteria")
        }
        return criteria.mapIndexed { index, criterion -> readCriterion(criterion, "$path[$index]") }
    }

    private fun readCriterion(
        element: JsonElement,
        path: String,
    ): Criterion {
        val obj = element.asObject(path)
        obj.checkKeys(path, CRITERION_KEYS)
        if (obj.size != 1) fail(path, "must have exactly one of ${CRITERION_KEYS.joinToString()}")
        val (key, value) = obj.entries.single()
        val valuePath = path(path, key)
        return when (key) {
            KEY_VIEW_ID -> ViewIdCriterion(readString(value, valuePath))
            KEY_TEXT -> readTextCriterion(TextField.TEXT, value, valuePath)
            else -> readTextCriterion(TextField.CONTENT_DESCRIPTION, value, valuePath)
        }
    }

    private fun readTextCriterion(
        field: TextField,
        element: JsonElement,
        path: String,
    ): TextCriterion {
        val obj = element.asObject(path)
        obj.checkKeys(path, TEXT_CRITERION_KEYS)
        val matchPath = path(path, KEY_MATCH)
        val match =
            MATCHES[readString(obj.required(KEY_MATCH, path), matchPath)]
                ?: fail(matchPath, "must be one of ${MATCHES.keys.joinToString()}")

        val valuesPath = path(path, KEY_VALUES)
        val values = obj.required(KEY_VALUES, path).asArray(valuesPath)
        // An empty list would make the criterion match nothing: almost certainly a mistake.
        if (values.isEmpty()) fail(valuesPath, "must not be empty")
        if (values.size > MAX_VALUES_PER_CRITERION) {
            fail(valuesPath, "more than $MAX_VALUES_PER_CRITERION values")
        }
        val normalized =
            values.mapIndexed { index, value ->
                val valuePath = "$valuesPath[$index]"
                val text = TextNormalizer.normalize(readString(value, valuePath))
                // A blank value would match every node with "contains" or "startsWith".
                if (text.isEmpty()) fail(valuePath, "must not be blank")
                text
            }
        return TextCriterion(field, match, normalized)
    }

    private fun readString(
        element: JsonElement,
        path: String,
    ): String {
        val primitive = element as? JsonPrimitive
        if (primitive == null || !primitive.isString) fail(path, "must be a string")
        val text = primitive.content
        if (text.isEmpty()) fail(path, "must not be empty")
        if (text.length > MAX_STRING_LENGTH) {
            fail(path, "longer than $MAX_STRING_LENGTH characters")
        }
        if (text.any { it.isISOControl() }) fail(path, "must not contain control characters")
        return text
    }

    private fun JsonObject.requiredInt(
        key: String,
        parentPath: String,
        min: Int,
    ): Int {
        val value = requiredLong(key, parentPath, min.toLong())
        if (value > Int.MAX_VALUE) fail(path(parentPath, key), "too large")
        return value.toInt()
    }

    private fun JsonObject.requiredLong(
        key: String,
        parentPath: String,
        min: Long = Long.MIN_VALUE,
    ): Long {
        val path = path(parentPath, key)
        val primitive = required(key, parentPath) as? JsonPrimitive
        // isString excludes "1"; the content check excludes null, booleans, decimals and
        // exponents, which toLongOrNull rejects.
        val value =
            primitive?.takeUnless { it.isString }?.content?.toLongOrNull()
                ?: fail(path, "must be an integer")
        if (value < min) fail(path, "must be at least $min")
        return value
    }

    private fun JsonObject.required(
        key: String,
        parentPath: String,
    ): JsonElement = this[key] ?: fail(path(parentPath, key), "is missing")

    private fun JsonObject.checkKeys(
        path: String,
        allowed: Set<String>,
    ) {
        val unknown = keys.firstOrNull { it !in allowed }
        if (unknown != null) fail(path, "unknown key \"${unknown.take(MAX_STRING_LENGTH)}\"")
    }

    private fun JsonElement.asObject(path: String): JsonObject =
        this as? JsonObject ?: fail(path, "must be an object")

    private fun JsonElement.asArray(path: String): JsonArray =
        this as? JsonArray ?: fail(path, "must be an array")

    private fun path(
        parent: String,
        key: String,
    ): String = if (parent == "root") key else "$parent.$key"

    private fun fail(
        path: String,
        problem: String,
    ): Nothing = throw InvalidMarkersException("$path: $problem")

    private class InvalidMarkersException(
        override val message: String,
    ) : Exception(message)
}
