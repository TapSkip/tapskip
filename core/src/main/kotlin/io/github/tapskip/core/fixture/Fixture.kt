package io.github.tapskip.core.fixture

import io.github.tapskip.core.screen.NodeView
import io.github.tapskip.core.screen.Rect
import io.github.tapskip.core.screen.ScreenNode
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * One node of a captured YouTube screen, as stored in a regression fixture.
 *
 * @property viewId Full view id resource name, or `null`.
 * @property className Class name of the view, or `null`.
 * @property text Text, anonymized before being written, or `null`.
 * @property contentDescription Content description, anonymized before being written, or `null`.
 * @property bounds Bounds on the screen: `[left, top, right, bottom]`.
 * @property visible Whether the node was visible to the user.
 * @property enabled Whether the node was enabled.
 * @property children Child nodes, in order.
 */
@Serializable
public data class CapturedNode(
    val viewId: String? = null,
    val className: String? = null,
    val text: String? = null,
    val contentDescription: String? = null,
    val bounds: List<Int>,
    val visible: Boolean,
    val enabled: Boolean,
    val children: List<CapturedNode> = emptyList(),
) : ScreenNode {
    init {
        require(bounds.size == BOUNDS_SIZE) { "bounds must have 4 values" }
    }

    override val childCount: Int get() = children.size

    override fun child(index: Int): ScreenNode = children[index]

    override fun view(): NodeView =
        NodeView(
            viewId = viewId,
            text = text,
            contentDescription = contentDescription,
            bounds = Rect(bounds[0], bounds[1], bounds[2], bounds[3]),
            visible = visible,
            enabled = enabled,
        )
}

private const val BOUNDS_SIZE = 4

/**
 * What the scan of a fixture's tree must give.
 *
 * @property adActive Expected `ScreenSnapshot.adActive`.
 * @property skipButton Whether a skip button must be found.
 * @property remainingMs Expected `ScreenSnapshot.remainingMs`.
 */
@Serializable
public data class Expected(
    val adActive: Boolean,
    val skipButton: Boolean,
    val remainingMs: Long? = null,
)

/**
 * A regression fixture: a captured, anonymized YouTube screen and the expected scan result.
 *
 * @property youTubeVersion Version name of the YouTube app at capture time.
 * @property case Short name of the case, such as `skippable-button-visible`.
 * @property tree Root of the captured YouTube window.
 * @property expected Expected scan result; `null` in a fresh capture, until a contributor fills it
 * in.
 */
@Serializable
public data class Fixture(
    val youTubeVersion: String,
    val case: String,
    val tree: CapturedNode,
    val expected: Expected?,
) {
    /** Reading and writing of fixture files. */
    public companion object {
        private val JSON =
            Json {
                prettyPrint = true
                encodeDefaults = false
            }

        /** Returns [fixture] as the JSON text of a fixture file. */
        public fun encode(fixture: Fixture): String = JSON.encodeToString(serializer(), fixture)

        /**
         * Reads a fixture file.
         *
         * @throws kotlinx.serialization.SerializationException if [text] is not a valid fixture.
         * @throws IllegalArgumentException if a node does not have 4 bounds.
         */
        public fun decode(text: String): Fixture = JSON.decodeFromString(serializer(), text)
    }
}
