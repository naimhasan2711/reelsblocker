package com.nakibul.hassan.reelsblocker.core.network

import com.google.crypto.tink.subtle.Ed25519Sign
import com.nakibul.hassan.reelsblocker.core.common.result.Outcome
import java.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RulesSignatureVerifierTest {
    private val keys = Ed25519Sign.KeyPair.newKeyPair()
    private val verifier = RulesSignatureVerifier(mapOf(KEY_ID to keys.publicKey))
    private val rules = """{"version": 3}"""

    private fun envelope(
        payload: String = rules,
        signed: ByteArray = RulesSignatureVerifier.CONTEXT + payload.toByteArray(),
        keyId: String = KEY_ID,
        privateKey: ByteArray = keys.privateKey
    ): String {
        val signature = Ed25519Sign(privateKey).sign(signed)
        val b64 = Base64.getEncoder()
        return """{"keyId":"$keyId","version":3,"payload":"${b64.encodeToString(payload.toByteArray())}",""" +
            """"signature":"${b64.encodeToString(signature)}"}"""
    }

    @Test
    fun validSignatureReturnsThePayload() {
        val result = verifier.verify(envelope())
        assertEquals(Outcome.Success(VerifiedRules(3, rules)), result)
    }

    @Test
    fun tamperedPayloadIsRejected() {
        val forged = envelope().replace(
            Base64.getEncoder().encodeToString(rules.toByteArray()),
            b64("""{"version": 9}""")
        )
        assertEquals(Outcome.Failure(RulesVerifyError.BadSignature), verifier.verify(forged))
    }

    @Test
    fun signatureFromAnotherKeyIsRejected() {
        val other = Ed25519Sign.KeyPair.newKeyPair()
        assertEquals(
            Outcome.Failure(RulesVerifyError.BadSignature),
            verifier.verify(envelope(privateKey = other.privateKey))
        )
    }

    @Test
    fun signatureWithoutTheContextIsRejected() {
        val result = verifier.verify(envelope(signed = rules.toByteArray()))
        assertEquals(Outcome.Failure(RulesVerifyError.BadSignature), result)
    }

    @Test
    fun unknownKeyIdIsRejected() {
        assertEquals(Outcome.Failure(RulesVerifyError.UnknownKey("other")), verifier.verify(envelope(keyId = "other")))
    }

    @Test
    fun malformedInputIsRejected() {
        listOf(
            "",
            "not json",
            """{"keyId":"$KEY_ID"}""",
            """{"keyId":"$KEY_ID","version":1,"payload":"%%","signature":"%%"}"""
        )
            .forEach { assertEquals(it, Outcome.Failure(RulesVerifyError.Malformed), verifier.verify(it)) }
        val huge = "x".repeat(RulesSignatureVerifier.MAX_ENVELOPE_CHARS + 1)
        assertEquals(Outcome.Failure(RulesVerifyError.Malformed), verifier.verify(huge))
    }

    @Test
    fun bundledPublicKeyIsAValidEd25519Key() {
        assertTrue(RulesPublicKeys.all.isNotEmpty())
        RulesPublicKeys.all.values.forEach { assertEquals(32, it.size) }
    }

    private fun b64(text: String) = Base64.getEncoder().encodeToString(text.toByteArray())

    private companion object {
        const val KEY_ID = "test-key"
    }
}
