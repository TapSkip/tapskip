package io.github.tapskip.core.screen

/** Reads the remaining time of an ad from the text of its countdown. */
internal object Countdown {
    // Digits or colons on either side would mean a longer form, such as h:mm:ss or a clock time
    // with seconds: rather no value than a wrong one.
    private val PATTERN = Regex("""(?<![0-9:])([0-9]{1,2}):([0-5][0-9])(?![0-9:])""")

    private const val SECONDS_PER_MINUTE = 60
    private const val MS_PER_SECOND = 1_000L

    /** Returns the time given by the last `m:ss` or `mm:ss` in [text], in ms, or `null`. */
    fun parseRemainingMs(text: CharSequence): Long? {
        val match = PATTERN.findAll(text).lastOrNull() ?: return null
        val (minutes, seconds) = match.destructured
        return (minutes.toInt() * SECONDS_PER_MINUTE + seconds.toInt()) * MS_PER_SECOND
    }
}
