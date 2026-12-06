package io.github.zerchicken.lightlock.update.core

import java.security.MessageDigest

object Hashing {
    fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it) }

    fun sha256(bytes: ByteArray): String = hex(MessageDigest.getInstance("SHA-256").digest(bytes))

    /** A running hash, for a download too big to hold in memory. */
    fun newSha256(): MessageDigest = MessageDigest.getInstance("SHA-256")
}
