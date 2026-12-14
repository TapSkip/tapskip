package io.github.tapskip.core.screen

import io.github.tapskip.core.markers.Criterion
import io.github.tapskip.core.markers.Markers
import io.github.tapskip.core.markers.TextCriterion
import io.github.tapskip.core.markers.TextField
import io.github.tapskip.core.markers.TextMatch
import io.github.tapskip.core.markers.ViewIdCriterion
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ScreenScannerTest {
    private val scanner = ScreenScanner(markers())

    @Test
    fun `finds the skip button, the ad and its remaining time`() {
        val root =
            TestNode(
                id = "player",
                children =
                    listOf(
                        TestNode(id = "ad_badge", text = "Ad"),
                        TestNode(id = "ad_countdown", text = "0:12"),
                        TestNode(id = "skip_ad_button", bounds = SKIP_BOUNDS),
                    ),
            )

        assertEquals(
            ScreenSnapshot(
                youTubeForeground = true,
                adActive = true,
                skipButton = SKIP_BOUNDS,
                remainingMs = 12_000,
            ),
            scanner.scan(root),
        )
    }

    @Test
    fun `reports no ad on a plain video screen`() {
        val root =
            TestNode(id = "player", children = listOf(TestNode(id = "title", text = "Video")))

        assertEquals(
            ScreenSnapshot(
                youTubeForeground = true,
                adActive = false,
                skipButton = null,
                remainingMs = null,
            ),
            scanner.scan(root),
        )
    }

    @Test
    fun `reports no ad when the window content is not available`() {
        val snapshot = scanner.scan(null)

        assertTrue(snapshot.youTubeForeground)
        assertFalse(snapshot.adActive)
    }

    @Test
    fun `ignores a skip button that is hidden or disabled`() {
        val hidden = TestNode(id = "skip_ad_button", visible = false)
        val disabled = TestNode(id = "skip_ad_button", enabled = false)

        assertEquals(null, scanner.scan(root(hidden)).skipButton)
        assertEquals(null, scanner.scan(root(disabled)).skipButton)
    }

    @Test
    fun `ignores hidden ad signs and countdowns`() {
        val snapshot =
            scanner.scan(
                root(
                    TestNode(id = "ad_badge", visible = false),
                    TestNode(id = "ad_countdown", text = "0:12", visible = false),
                ),
            )

        assertFalse(snapshot.adActive)
        assertEquals(null, snapshot.remainingMs)
    }

    @Test
    fun `accepts a disabled ad sign`() {
        assertTrue(scanner.scan(root(TestNode(id = "ad_badge", enabled = false))).adActive)
    }

    @Test
    fun `takes the first visible and enabled skip button in breadth-first order`() {
        val deep = Rect(0, 0, 1, 1)
        val shallow = Rect(2, 2, 3, 3)
        val root =
            root(
                TestNode(
                    id = "container",
                    children = listOf(TestNode(id = "skip_ad_button", bounds = deep)),
                ),
                TestNode(id = "skip_ad_button", enabled = false),
                TestNode(id = "skip_ad_button", bounds = shallow),
            )

        assertEquals(shallow, scanner.scan(root).skipButton)
    }

    @Test
    fun `recognizes elements by their labels`() {
        val root =
            root(
                TestNode(text = "Annonce"),
                TestNode(contentDescription = "Ignorer l'annonce", bounds = SKIP_BOUNDS),
            )

        val snapshot = scanner.scan(root)

        assertTrue(snapshot.adActive)
        assertEquals(SKIP_BOUNDS, snapshot.skipButton)
    }

    @Test
    fun `reads the countdown from the description when the text has none`() {
        val root = root(TestNode(id = "ad_countdown", contentDescription = "Ad, 0:42 remaining"))

        assertEquals(42_000L, scanner.scan(root).remainingMs)
    }

    @Test
    fun `goes on after an unreadable countdown`() {
        val root =
            root(
                TestNode(id = "ad_countdown", text = "Ad"),
                TestNode(id = "ad_countdown", text = "0:09"),
            )

        assertEquals(9_000L, scanner.scan(root).remainingMs)
    }

    @Test
    fun `stops once every element is found`() {
        val unvisited = TestNode(id = "never_read")
        val root =
            root(
                TestNode(id = "ad_badge", children = listOf(unvisited)),
                TestNode(id = "ad_countdown", text = "0:12"),
                TestNode(id = "skip_ad_button"),
            )

        scanner.scan(root)

        assertEquals(0, unvisited.viewReads)
    }

    @Test
    fun `stops without countdown when the marker set has no countdown criteria`() {
        val unvisited = TestNode(id = "never_read")
        val root =
            root(
                TestNode(id = "ad_badge", children = listOf(unvisited)),
                TestNode(id = "skip_ad_button"),
            )

        ScreenScanner(markers(adCountdown = emptyList())).scan(root)

        assertEquals(0, unvisited.viewReads)
    }

    @Test
    fun `reads every node when an element is missing`() {
        val last = TestNode(id = "last")
        val root = root(TestNode(id = "ad_badge", children = listOf(last)))

        scanner.scan(root)

        assertEquals(1, last.viewReads)
    }

    @Test
    fun `visits at most 40 levels`() {
        val atLimit = chain(depth = ScreenScanner.MAX_DEPTH, leaf = TestNode(id = "ad_badge"))
        val beyond = chain(depth = ScreenScanner.MAX_DEPTH + 1, leaf = TestNode(id = "ad_badge"))

        assertTrue(scanner.scan(atLimit).adActive)
        assertFalse(scanner.scan(beyond).adActive)
    }

    @Test
    fun `visits and reads at most 2000 nodes`() {
        val children = List(3_000) { TestNode(id = "item") }
        val root = TestNode(id = "list", children = children + TestNode(id = "ad_badge"))

        val snapshot = scanner.scan(root)

        assertFalse(snapshot.adActive)
        assertEquals(ScreenScanner.MAX_NODES - 1, children.count { it.viewReads == 1 })
        assertTrue(root.childReads <= ScreenScanner.MAX_NODES)
    }

    @Test
    fun `skips children that are no longer available`() {
        val root =
            TestNode(
                id = "player",
                children = listOf(null, TestNode(id = "ad_badge")),
            )

        assertTrue(scanner.scan(root).adActive)
    }

    private fun root(vararg children: TestNode) =
        TestNode(id = "player", children = children.toList())

    /** A chain of nodes whose [leaf] is at level [depth], the root being level 1. */
    private fun chain(
        depth: Int,
        leaf: TestNode,
    ): TestNode {
        var node = leaf
        repeat(depth - 1) { node = TestNode(id = "level", children = listOf(node)) }
        return node
    }

    private fun markers(adCountdown: List<Criterion> = listOf(ViewIdCriterion("ad_countdown"))) =
        Markers(
            markersVersion = 1,
            minAppVersionCode = 0,
            minYouTubeVersionCode = 0,
            skipButton =
                listOf(
                    ViewIdCriterion("skip_ad_button"),
                    TextCriterion(
                        TextField.CONTENT_DESCRIPTION,
                        TextMatch.STARTS_WITH,
                        listOf("ignorer"),
                    ),
                ),
            adActive =
                listOf(
                    ViewIdCriterion("ad_badge"),
                    TextCriterion(TextField.TEXT, TextMatch.EQUALS, listOf("annonce")),
                ),
            adCountdown = adCountdown,
        )

    private class TestNode(
        id: String? = null,
        text: String? = null,
        contentDescription: String? = null,
        bounds: Rect = Rect(0, 0, 100, 50),
        visible: Boolean = true,
        enabled: Boolean = true,
        private val children: List<TestNode?> = emptyList(),
    ) : ScreenNode {
        private val view =
            NodeView(
                viewId = id?.let { "com.google.android.youtube:id/$it" },
                text = text,
                contentDescription = contentDescription,
                bounds = bounds,
                visible = visible,
                enabled = enabled,
            )

        var viewReads = 0
            private set

        var childReads = 0
            private set

        override val childCount: Int get() = children.size

        override fun child(index: Int): ScreenNode? {
            childReads++
            return children[index]
        }

        override fun view(): NodeView {
            viewReads++
            return view
        }
    }

    private companion object {
        val SKIP_BOUNDS = Rect(800, 1_500, 1_040, 1_620)
    }
}
