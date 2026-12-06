package io.github.zerchicken.lightlock.update

import io.github.zerchicken.lightlock.update.core.SignatureVerifier
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.util.Base64

class SignatureVerifierTest {
    private val key = Fixtures.text("fixture-public-key.b64")

    /** The fixture was signed by `openssl dgst -sha256 -sign`, as the CI does: the two sides must agree. */
    @Test
    fun acceptsWhatOpensslSigned() {
        assertTrue(SignatureVerifier.verify(Fixtures.bytes("manifest.json"), Fixtures.text("manifest.sig"), key))
    }

    @Test
    fun refusesAChangedManifest() {
        val bytes = Fixtures.bytes("manifest.json")
        bytes[10] = (bytes[10] + 1).toByte()
        assertFalse(SignatureVerifier.verify(bytes, Fixtures.text("manifest.sig"), key))
    }

    @Test
    fun refusesATrailingByte() {
        val bytes = Fixtures.bytes("manifest.json") + byteArrayOf(0x20)
        assertFalse(SignatureVerifier.verify(bytes, Fixtures.text("manifest.sig"), key))
    }

    @Test
    fun refusesAnotherKeysSignature() {
        val other = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
        val message = Fixtures.bytes("manifest.json")
        val signature = Signature.getInstance("SHA256withECDSA").run {
            initSign(other.private)
            update(message)
            sign()
        }
        val encoded = Base64.getEncoder().encodeToString(signature)
        assertFalse(SignatureVerifier.verify(message, encoded, key))
        // ... and it is a good signature for its own key, so the refusal above is about the key.
        assertTrue(SignatureVerifier.verify(message, encoded, Base64.getEncoder().encodeToString(other.public.encoded)))
    }

    @Test
    fun garbageIsNotASignature() {
        val message = Fixtures.bytes("manifest.json")
        assertFalse(SignatureVerifier.verify(message, "", key))
        assertFalse(SignatureVerifier.verify(message, "not base64 !!", key))
        assertFalse(SignatureVerifier.verify(message, Fixtures.text("manifest.sig"), "AAAA"))
        assertFalse(SignatureVerifier.verify(message, Fixtures.text("manifest.sig"), ""))
    }

    @Test
    fun aWrappedSignatureStillReads() {
        val wrapped = Fixtures.text("manifest.sig").chunked(40).joinToString("\n")
        assertTrue(SignatureVerifier.verify(Fixtures.bytes("manifest.json"), wrapped + "\n", key))
    }
}
