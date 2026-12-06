package io.github.zerchicken.lightlock.update

/**
 * The public half of the key that signs every release manifest (ECDSA P-256, X.509 form, base64). The
 * private half lives only in the CI's secrets and with the owner; see docs/UPDATES.md. To change it, a
 * new APK must be installed: nothing downloaded can replace this value.
 */
internal object UpdateKey {
    const val PUBLIC_KEY_BASE64 = "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEGf3P9vyvxHTF4pmEqDmbQZKQuSnMdEFdS9Cagepw2sKnqGQhTN056p1/PT+jX/GSkm+RRf3+zWxlwBKit2Gv/Q=="
}
