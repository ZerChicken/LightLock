package io.github.zerchicken.lightlock.update

import io.github.zerchicken.lightlock.update.core.Hosts
import java.io.IOException
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * The only place in LightLock that touches the network, and the only thing it can do is read: a GET, with no
 * body, no cookies, no account, no identifier beyond the app's name and version in the User-Agent, to the
 * releases of this repository on GitHub. Each address, including every redirect GitHub answers with, must be
 * HTTPS on an allowed host ([Hosts]); no more than [MAX_REDIRECTS] redirects are followed; the size is
 * capped. `scripts/check-network-policy.sh` fails the build if network code appears anywhere else.
 *
 * Blocking: call it off the main thread.
 */
internal object GitHubClient {
    private const val MAX_REDIRECTS = 5
    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 20_000

    /** A short code for the status line and the diagnostics: `http 404`, `host`, `too big`, `io`. */
    class Failure(val code: String) : IOException(code) {
        val notFound: Boolean get() = code == "http 404"
    }

    /** Reads [url] into memory, at most [maxBytes]. */
    fun get(url: String, maxBytes: Long, userAgent: String): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        stream(url, maxBytes, userAgent, out)
        return out.toByteArray()
    }

    /** Copies the body of [url] into [sink], at most [maxBytes] bytes; returns how many. */
    fun stream(url: String, maxBytes: Long, userAgent: String, sink: OutputStream): Long {
        var target = url
        repeat(MAX_REDIRECTS + 1) {
            if (!Hosts.isAllowedUrl(target)) throw Failure("host")
            val connection = URL(target).openConnection() as HttpURLConnection
            try {
                connection.requestMethod = "GET"
                connection.instanceFollowRedirects = false
                connection.useCaches = false
                connection.doOutput = false
                connection.connectTimeout = CONNECT_TIMEOUT_MS
                connection.readTimeout = READ_TIMEOUT_MS
                connection.setRequestProperty("User-Agent", userAgent)
                connection.setRequestProperty("Accept-Encoding", "identity")
                when (val code = connection.responseCode) {
                    HttpURLConnection.HTTP_OK -> return copy(connection, maxBytes, sink)
                    301, 302, 303, 307, 308 -> {
                        val location = connection.getHeaderField("Location") ?: throw Failure("redirect")
                        target = URL(URL(target), location).toString()
                    }
                    else -> throw Failure("http $code")
                }
            } catch (e: Failure) {
                throw e
            } catch (e: IOException) {
                throw Failure("io")
            } finally {
                connection.disconnect()
            }
        }
        throw Failure("redirects")
    }

    private fun copy(connection: HttpURLConnection, maxBytes: Long, sink: OutputStream): Long {
        val declared = connection.contentLengthLong
        if (declared > maxBytes) throw Failure("too big")
        val buffer = ByteArray(16 * 1024)
        var total = 0L
        connection.inputStream.use { input ->
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                total += n
                if (total > maxBytes) throw Failure("too big")
                sink.write(buffer, 0, n)
            }
        }
        return total
    }
}
