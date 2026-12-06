package io.github.zerchicken.lightlock.update.core

import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

/**
 * Checks that a manifest was signed by the owner of the key built into the app (ECDSA on P-256 with SHA-256,
 * the signature in DER form, as `openssl dgst -sha256 -sign` writes it). The public key is the app's pinned
 * trust: nothing downloaded can replace it, and without the private key nothing downloaded can pass.
 */
object SignatureVerifier {
    /** [publicKeyBase64] is the key in X.509 SubjectPublicKeyInfo form; [signatureBase64] may be wrapped on several lines. */
    fun verify(message: ByteArray, signatureBase64: String, publicKeyBase64: String): Boolean = try {
        val decoder = Base64.getMimeDecoder()
        val key = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(decoder.decode(publicKeyBase64)))
        Signature.getInstance("SHA256withECDSA").run {
            initVerify(key)
            update(message)
            verify(decoder.decode(signatureBase64.trim()))
        }
    } catch (e: Exception) {
        // A malformed key, signature or encoding is simply not a valid signature.
        false
    }
}
