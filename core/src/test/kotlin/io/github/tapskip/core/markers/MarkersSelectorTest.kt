package io.github.tapskip.core.markers

import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test

class MarkersSelectorTest {
    @Test
    fun `uses the bundled set when nothing was downloaded`() {
        val bundled = markers(version = 3)

        assertSame(bundled, select(bundled, downloaded = null))
    }

    @Test
    fun `returns null when there is no set at all`() {
        assertNull(select(bundled = null, downloaded = null))
    }

    @Test
    fun `uses a newer downloaded set`() {
        val downloaded = markers(version = 4)

        assertSame(downloaded, select(markers(version = 3), downloaded))
    }

    @Test
    fun `keeps the bundled set when the downloaded one is not newer`() {
        val bundled = markers(version = 3)

        assertSame(bundled, select(bundled, markers(version = 3)))
        assertSame(bundled, select(bundled, markers(version = 2)))
    }

    @Test
    fun `uses the downloaded set when the APK has none`() {
        val downloaded = markers(version = 1)

        assertSame(downloaded, select(bundled = null, downloaded))
    }

    @Test
    fun `ignores a downloaded set that needs a newer app`() {
        val bundled = markers(version = 3)

        assertSame(bundled, select(bundled, markers(version = 4, minApp = APP + 1)))
        assertNull(select(bundled = null, markers(version = 4, minApp = APP + 1)))
    }

    @Test
    fun `accepts a downloaded set whose app minimum is met exactly`() {
        val downloaded = markers(version = 4, minApp = APP)

        assertSame(downloaded, select(markers(version = 3), downloaded))
    }

    @Test
    fun `ignores a downloaded set that needs a newer YouTube`() {
        val bundled = markers(version = 3)

        assertSame(bundled, select(bundled, markers(version = 4, minYouTube = YOUTUBE + 1)))
    }

    @Test
    fun `accepts a downloaded set whose YouTube minimum is met exactly`() {
        val downloaded = markers(version = 4, minYouTube = YOUTUBE)

        assertSame(downloaded, select(markers(version = 3), downloaded))
    }

    @Test
    fun `with an unknown YouTube version accepts only a set for every version`() {
        val bundled = markers(version = 3)
        val forAll = markers(version = 4, minYouTube = 0)

        assertSame(forAll, select(bundled, forAll, youTube = null))
        assertSame(bundled, select(bundled, markers(version = 4, minYouTube = 1), youTube = null))
    }

    private fun select(
        bundled: Markers?,
        downloaded: Markers?,
        youTube: Long? = YOUTUBE,
    ): Markers? = MarkersSelector.select(bundled, downloaded, APP, youTube)

    private fun markers(
        version: Int,
        minApp: Int = 0,
        minYouTube: Long = 0,
    ) = Markers(
        markersVersion = version,
        minAppVersionCode = minApp,
        minYouTubeVersionCode = minYouTube,
        skipButton = listOf(ViewIdCriterion("skip")),
        adActive = listOf(ViewIdCriterion("ad")),
        adCountdown = emptyList(),
    )

    private companion object {
        const val APP = 10_000
        const val YOUTUBE = 1_234_567_890L
    }
}
