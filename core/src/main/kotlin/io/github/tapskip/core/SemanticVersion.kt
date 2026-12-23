package io.github.tapskip.core

/**
 * A `major.minor.patch` version, the format of TapSkip's `versionName` and release tags.
 *
 * Versions are ordered numerically, component by component.
 *
 * @property major Major version, 0 or more.
 * @property minor Minor version, 0 or more.
 * @property patch Patch version, 0 or more.
 */
public data class SemanticVersion(
    val major: Int,
    val minor: Int,
    val patch: Int,
) : Comparable<SemanticVersion> {
    init {
        require(major >= 0 && minor >= 0 && patch >= 0) { "Version components must be >= 0" }
    }

    /**
     * Android `versionCode`: `major × 10000 + minor × 100 + patch`.
     *
     * @throws IllegalStateException if [minor] or [patch] is above 99, or if the code does not
     * fit in an `Int`: the formula would then give two versions the same code.
     */
    public val versionCode: Int
        get() {
            check(minor <= MAX_MINOR_OR_PATCH && patch <= MAX_MINOR_OR_PATCH) {
                "Minor and patch must be at most $MAX_MINOR_OR_PATCH to build a versionCode"
            }
            val code = major.toLong() * MAJOR_FACTOR + minor * MINOR_FACTOR + patch
            check(code <= Int.MAX_VALUE) { "versionCode does not fit in an Int" }
            return code.toInt()
        }

    /** The release tag of this version, in the `vX.Y.Z` format read by [parseTag]. */
    public val tag: String
        get() = "v$this"

    override fun compareTo(other: SemanticVersion): Int = COMPARATOR.compare(this, other)

    override fun toString(): String = "$major.$minor.$patch"

    /** Parsing of versions and release tags. */
    public companion object {
        private const val MAJOR_FACTOR = 10_000L
        private const val MINOR_FACTOR = 100
        private const val MAX_MINOR_OR_PATCH = 99

        private val COMPARATOR =
            compareBy<SemanticVersion>({ it.major }, { it.minor }, { it.patch })

        // No leading zeros, so that each version has a single spelling.
        private val PATTERN = Regex("""(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)""")

        /**
         * Parses [text] in the exact `X.Y.Z` format, or returns `null`.
         *
         * Leading zeros, surrounding spaces, prerelease or build suffixes and components that do
         * not fit in an `Int` are rejected.
         */
        public fun parse(text: String): SemanticVersion? {
            val match = PATTERN.matchEntire(text) ?: return null
            val (major, minor, patch) = match.destructured
            return SemanticVersion(
                major = major.toIntOrNull() ?: return null,
                minor = minor.toIntOrNull() ?: return null,
                patch = patch.toIntOrNull() ?: return null,
            )
        }

        /**
         * Parses a release tag in the exact `vX.Y.Z` format, or returns `null`.
         *
         * Any other tag is ignored, as required for the update check.
         */
        public fun parseTag(tag: String): SemanticVersion? =
            if (tag.startsWith("v")) parse(tag.substring(1)) else null
    }
}
