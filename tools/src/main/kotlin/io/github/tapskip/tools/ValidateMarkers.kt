package io.github.tapskip.tools

import io.github.tapskip.core.markers.MarkersParser
import io.github.tapskip.core.markers.MarkersResult
import java.io.File
import kotlin.system.exitProcess

/** The checks of `markers/markers.json` made by CI before the file is published (§8.2). */
object MarkersCheck {
    /**
     * Returns the problems of the [current] marker file, empty if there is none.
     *
     * The file must be valid. If it differs from the [reference] one (the target branch of a pull
     * request, or the previous commit of a push), its `markersVersion` must be higher: phones
     * keep a downloaded file only if it is newer than the one they have.
     *
     * @param current Content of the marker file to check.
     * @param reference Content of the marker file in the reference version, or `null` if it does
     * not exist there.
     */
    fun problems(
        current: ByteArray,
        reference: ByteArray?,
    ): List<String> {
        val markers =
            when (val result = MarkersParser.parse(current)) {
                is MarkersResult.Valid -> result.markers
                is MarkersResult.Invalid -> return listOf("invalid file: ${result.reason}")
            }
        if (reference == null || reference.contentEquals(current)) return emptyList()
        // An invalid reference cannot have been published: there is nothing to compare with.
        val previous = (MarkersParser.parse(reference) as? MarkersResult.Valid)?.markers
        if (previous == null || markers.markersVersion > previous.markersVersion) {
            return emptyList()
        }
        return listOf(
            "the file changed but markersVersion is ${markers.markersVersion}; " +
                "it must be higher than ${previous.markersVersion}",
        )
    }
}

/**
 * Checks a marker file: `validateMarkers <markers.json> [<reference markers.json>]`.
 *
 * A reference path to a file that does not exist means the file is new.
 */
fun main(args: Array<String>) {
    require(args.size in 1..2) { "usage: validateMarkers <markers.json> [<reference>]" }
    val current = File(args[0])
    val reference = args.getOrNull(1)?.let(::File)?.takeIf { it.isFile }
    val problems = MarkersCheck.problems(current.readBytes(), reference?.readBytes())
    if (problems.isNotEmpty()) {
        problems.forEach { System.err.println("${current.name}: $it") }
        exitProcess(1)
    }
    val compared = if (reference == null) "no reference version" else "checked against reference"
    println("${current.name}: valid, $compared")
}
