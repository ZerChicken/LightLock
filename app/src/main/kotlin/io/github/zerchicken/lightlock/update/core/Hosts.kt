package io.github.zerchicken.lightlock.update.core

import java.net.URI

/**
 * The only places LightLock may talk to: the releases of its own repository on GitHub, and the hosts GitHub
 * redirects a release download to. Everything is HTTPS, nothing carries credentials or a port.
 */
object Hosts {
    const val REPO = "ZerChicken/LightLock"

    /** Where the newest release's files are; GitHub redirects "latest" to the release's own download address. */
    const val LATEST = "https://github.com/$REPO/releases/latest/download/"

    private const val DOWNLOADS = "https://github.com/$REPO/releases/download/"
    private val TAG_FOLDER = Regex("[A-Za-z0-9._-]{1,64}/")

    /** A host a request, or the redirect of one, may go to. */
    fun isAllowedHost(host: String?): Boolean {
        val h = host?.lowercase() ?: return false
        return h == "github.com" || (h.endsWith(".githubusercontent.com") && h.length > ".githubusercontent.com".length)
    }

    fun isAllowedUrl(url: String): Boolean {
        val uri = try {
            URI(url)
        } catch (e: Exception) {
            return false
        }
        return uri.scheme == "https" && uri.userInfo == null && (uri.port == -1 || uri.port == 443) &&
            uri.fragment == null && isAllowedHost(uri.host)
    }

    /** The folder of one release of the repository, as a manifest names it. */
    fun isReleaseBase(base: String): Boolean =
        base.startsWith(DOWNLOADS) && TAG_FOLDER.matches(base.removePrefix(DOWNLOADS)) && isAllowedUrl(base)
}
