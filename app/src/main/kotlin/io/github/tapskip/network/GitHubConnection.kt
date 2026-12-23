package io.github.tapskip.network

import java.net.URL
import javax.net.ssl.HttpsURLConnection

/** The only way TapSkip connects to the Internet: one HTTPS request to GitHub. */
internal object GitHubConnection {
    private const val TIMEOUT_MS = 10_000

    /**
     * Sends a `GET` request and returns what [read] makes of the answer. Blocks: call it off the
     * main thread. Throws an `IOException` if the request fails.
     *
     * @param url An `https://` address, fixed in the code.
     * @param headers The request headers.
     * @param read Reads the status, the headers and the body.
     */
    fun <T> get(
        url: String,
        headers: Map<String, String>,
        read: (HttpsURLConnection) -> T,
    ): T {
        val connection = URL(url).openConnection() as HttpsURLConnection
        try {
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.instanceFollowRedirects = false
            headers.forEach(connection::setRequestProperty)
            return read(connection)
        } finally {
            connection.disconnect()
        }
    }
}
