package io.github.zerchicken.lightlock.update

import io.github.zerchicken.lightlock.update.core.Hosts
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HostsTest {
    @Test
    fun githubAndItsDownloadHostsAreAllowed() {
        assertTrue(Hosts.isAllowedUrl("https://github.com/ZerChicken/LightLock/releases/latest/download/manifest.json"))
        assertTrue(Hosts.isAllowedUrl("https://release-assets.githubusercontent.com/github-production-release-asset/1/2?x=y"))
        assertTrue(Hosts.isAllowedUrl("https://objects.githubusercontent.com/a"))
        assertTrue(Hosts.isAllowedUrl("https://GITHUB.com/x"))
    }

    @Test
    fun anythingElseIsRefused() {
        assertFalse(Hosts.isAllowedUrl("http://github.com/x"))
        assertFalse(Hosts.isAllowedUrl("https://example.com/x"))
        assertFalse(Hosts.isAllowedUrl("https://github.com.evil.example/x"))
        assertFalse(Hosts.isAllowedUrl("https://evilgithub.com/x"))
        assertFalse(Hosts.isAllowedUrl("https://githubusercontent.com/x"))
        assertFalse(Hosts.isAllowedUrl("https://.githubusercontent.com/x"))
        assertFalse(Hosts.isAllowedUrl("https://evilgithubusercontent.com/x"))
        assertFalse(Hosts.isAllowedUrl("https://user:pw@github.com/x"))
        assertFalse(Hosts.isAllowedUrl("https://github.com:8443/x"))
        assertFalse(Hosts.isAllowedUrl("https://github.com/x#frag"))
        assertFalse(Hosts.isAllowedUrl("ftp://github.com/x"))
        assertFalse(Hosts.isAllowedUrl("not a url"))
        assertFalse(Hosts.isAllowedUrl(""))
    }

    @Test
    fun aReleaseBaseIsAFolderOfThisRepository() {
        assertTrue(Hosts.isReleaseBase("https://github.com/ZerChicken/LightLock/releases/download/build-7/"))
        assertTrue(Hosts.isReleaseBase("https://github.com/ZerChicken/LightLock/releases/download/v0.19/"))
        assertFalse(Hosts.isReleaseBase("https://github.com/ZerChicken/LightLock/releases/download/build-7"))
        assertFalse(Hosts.isReleaseBase("https://github.com/ZerChicken/LightLock/releases/download/build-7/x/"))
        assertFalse(Hosts.isReleaseBase("https://github.com/ZerChicken/LightLock/releases/download/../x/"))
        assertFalse(Hosts.isReleaseBase("https://github.com/Other/LightLock/releases/download/build-7/"))
        assertFalse(Hosts.isReleaseBase("https://github.com/ZerChicken/LightLock-fork/releases/download/build-7/"))
        assertFalse(Hosts.isReleaseBase("https://github.com/ZerChicken/LightLock/releases/download//"))
    }
}
