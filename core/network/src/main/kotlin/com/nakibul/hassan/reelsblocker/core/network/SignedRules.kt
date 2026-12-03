package com.nakibul.hassan.reelsblocker.core.network

import com.google.crypto.tink.subtle.Ed25519Verify
import com.nakibul.hassan.reelsblocker.core.common.result.Outcome
import java.security.GeneralSecurityException
import java.util.Base64
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** What the rules server sends (ADR-049). `payload` is the rules JSON, base64-encoded. */
@Serializable
data class SignedRulesEnvelope(val keyId: String, val version: Int, val payload: String, val signature: String)

/** A rules document whose Ed25519 signature checked out. Still needs schema validation. */
data class VerifiedRules(val version: Int, val json: String)

sealed interface RulesVerifyError {
    data object Malformed : RulesVerifyError

    data class UnknownKey(val keyId: String) : RulesVerifyError

    data object BadSignature : RulesVerifyError
}

/**
 * Checks the signature with a public key bundled in the app (THREAT_MODEL S4). The private key
 * stays offline with the maintainer, so neither a network attacker nor whoever controls the host
 * can produce rules the app accepts.
 */
class RulesSignatureVerifier(private val publicKeys: Map<String, ByteArray>) {
    fun verify(envelopeText: String): Outcome<VerifiedRules, RulesVerifyError> {
        val envelope =
            envelopeText.takeIf { it.length <= MAX_ENVELOPE_CHARS }?.let(::decode)
                ?: return Outcome.Failure(RulesVerifyError.Malformed)
        val key =
            publicKeys[envelope.keyId]
                ?: return Outcome.Failure(RulesVerifyError.UnknownKey(envelope.keyId))
        val payload = base64(envelope.payload)
        val signature = base64(envelope.signature)
        if (payload == null || signature == null) return Outcome.Failure(RulesVerifyError.Malformed)
        return try {
            Ed25519Verify(key).verify(signature, CONTEXT + payload)
            Outcome.Success(VerifiedRules(envelope.version, payload.toString(Charsets.UTF_8)))
        } catch (_: GeneralSecurityException) {
            Outcome.Failure(RulesVerifyError.BadSignature)
        }
    }

    private fun decode(text: String): SignedRulesEnvelope? =
        try {
            json.decodeFromString(SignedRulesEnvelope.serializer(), text)
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }

    private fun base64(text: String): ByteArray? =
        try {
            Base64.getDecoder().decode(text)
        } catch (_: IllegalArgumentException) {
            null
        }

    companion object {
        /** Domain separation: a signature over rules can't be reused for anything else. */
        val CONTEXT = "reelsblocker-rules-v1\n".toByteArray(Charsets.UTF_8)

        /** 256 KB of rules, base64-encoded, plus the envelope fields. */
        const val MAX_ENVELOPE_CHARS = 360 * 1024

        private val json = Json { ignoreUnknownKeys = true }
    }
}
