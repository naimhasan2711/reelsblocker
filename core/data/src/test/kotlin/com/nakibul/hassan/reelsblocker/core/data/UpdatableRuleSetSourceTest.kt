package com.nakibul.hassan.reelsblocker.core.data

import com.google.crypto.tink.subtle.Ed25519Sign
import com.nakibul.hassan.reelsblocker.blocker.engine.rules.BundledRules
import com.nakibul.hassan.reelsblocker.core.common.result.Outcome
import com.nakibul.hassan.reelsblocker.core.data.repository.AppVersionCode
import com.nakibul.hassan.reelsblocker.core.data.rules.RemoteRulesStore
import com.nakibul.hassan.reelsblocker.core.data.rules.UpdatableRuleSetSource
import com.nakibul.hassan.reelsblocker.core.model.RulesCheckResult
import com.nakibul.hassan.reelsblocker.core.model.RulesOrigin
import com.nakibul.hassan.reelsblocker.core.network.RulesPublicKeys
import com.nakibul.hassan.reelsblocker.core.network.RulesSignatureVerifier
import com.nakibul.hassan.reelsblocker.core.testing.FakeTimeSource
import java.io.File
import java.util.Base64
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdatableRuleSetSourceTest {
    private val keys = Ed25519Sign.KeyPair.newKeyPair()
    private val verifier = RulesSignatureVerifier(mapOf(KEY_ID to keys.publicKey))
    private val store = MemoryStore()
    private val time = FakeTimeSource()
    private var served: String? = null

    private fun source(app: Int = APP_VERSION) =
        UpdatableRuleSetSource(AppVersionCode(app), store, { served }, verifier, time)

    private fun rules(
        version: Int,
        minApp: Int = 1,
        expiresOn: String? = "2026-06-30"
    ): String =
        BundledRules.text()
            .replaceFirst(Regex(""""version":\s*\d+"""), "\"version\": $version")
            .replaceFirst(
                Regex(""""minAppVersion":\s*\d+"""),
                "\"minAppVersion\": $minApp" + (expiresOn?.let { ", \"expiresOn\": \"$it\"" } ?: "")
            )

    private fun signed(
        json: String,
        envelopeVersion: Int = Regex(""""version":\s*(\d+)""").find(json)!!.groupValues[1].toInt(),
        privateKey: ByteArray = keys.privateKey
    ): String {
        val payload = json.toByteArray()
        val signature = Ed25519Sign(privateKey).sign(RulesSignatureVerifier.CONTEXT + payload)
        val b64 = Base64.getEncoder()
        return """{"keyId":"$KEY_ID","version":$envelopeVersion,"payload":"${b64.encodeToString(payload)}",""" +
            """"signature":"${b64.encodeToString(signature)}"}"""
    }

    @Test
    fun startsWithBundledRules() {
        val source = source()
        assertTrue("com.google.android.youtube" in source.rules.value.packages)
        assertEquals(RulesOrigin.BUNDLED, source.status.value.origin)
        assertEquals(BundledRules.load().version, source.status.value.version)
        assertNull(source.status.value.lastCheckedAt)
    }

    @Test
    fun rulesWithoutExpiryOrPastItAreRefusedAndDroppedOnceExpired() =
        runTest {
            served = signed(rules(7, expiresOn = null))
            assertEquals(RulesCheckResult.FAILED, source().checkForUpdate())

            served = signed(rules(7, expiresOn = "2026-01-20"))
            val source = source()
            assertEquals(RulesCheckResult.UPDATED, source.checkForUpdate())
            assertEquals(7, source.rules.value.version)

            // A month later the stored rules have expired: the bundled rules take over again.
            time.advance(java.time.Duration.ofDays(30))
            served = null
            source.checkForUpdate()
            assertEquals(BundledRules.load().version, source.rules.value.version)
            assertEquals(RulesOrigin.BUNDLED, source().status.value.origin)
        }

    @Test
    fun newerSignedRulesAreAppliedStoredAndReloaded() =
        runTest {
            served = signed(rules(7))
            val source = source()
            assertEquals(RulesCheckResult.UPDATED, source.checkForUpdate())
            assertEquals(7, source.rules.value.version)
            assertEquals(RulesOrigin.REMOTE, source.status.value.origin)
            assertEquals(time.now().toEpochMilli(), source.status.value.lastCheckedAt)

            served = null
            val restarted = source()
            assertEquals(7, restarted.rules.value.version)
            assertEquals(RulesOrigin.REMOTE, restarted.status.value.origin)
        }

    @Test
    fun sameOrOlderVersionIsUpToDate() =
        runTest {
            served = signed(rules(7))
            val source = source()
            source.checkForUpdate()
            served = signed(rules(6))
            assertEquals(RulesCheckResult.UP_TO_DATE, source.checkForUpdate())
            served = signed(rules(7))
            assertEquals(RulesCheckResult.UP_TO_DATE, source.checkForUpdate())
            assertEquals(7, source.rules.value.version)
        }

    @Test
    fun badSignatureFailsAndKeepsTheActiveRules() =
        runTest {
            served = signed(rules(7), privateKey = Ed25519Sign.KeyPair.newKeyPair().privateKey)
            val source = source()
            assertEquals(RulesCheckResult.FAILED, source.checkForUpdate())
            assertEquals(RulesOrigin.BUNDLED, source.status.value.origin)
            assertNull(store.envelope)
            assertNull(source.status.value.lastCheckedAt)
        }

    @Test
    fun networkFailureKeepsTheActiveRules() =
        runTest {
            val source = source()
            assertEquals(RulesCheckResult.FAILED, source.checkForUpdate())
            assertEquals(RulesOrigin.BUNDLED, source.status.value.origin)
        }

    @Test
    fun signedButUnsafeRulesAreRejected() =
        runTest {
            served = signed(rules(7).replace("youtube-nocookie.com", "evil.example"))
            val source = source()
            assertEquals(RulesCheckResult.FAILED, source.checkForUpdate())
            assertEquals(RulesOrigin.BUNDLED, source.status.value.origin)
        }

    @Test
    fun envelopeVersionMustMatchThePayload() =
        runTest {
            served = signed(rules(7), envelopeVersion = 8)
            assertEquals(RulesCheckResult.FAILED, source().checkForUpdate())
        }

    @Test
    fun rulesForANewerAppAreSkipped() =
        runTest {
            served = signed(rules(6, minApp = APP_VERSION + 1))
            val source = source()
            assertEquals(RulesCheckResult.UP_TO_DATE, source.checkForUpdate())
            assertEquals(RulesOrigin.BUNDLED, source.status.value.origin)
        }

    @Test
    fun tamperedStoredFileIsIgnoredOnStart() {
        store.envelope = signed(rules(7)).replace("\"version\":7", "\"version\":8")
        assertEquals(RulesOrigin.BUNDLED, source().status.value.origin)
        store.envelope = "garbage"
        assertEquals(RulesOrigin.BUNDLED, source().status.value.origin)
    }

    @Test
    fun storedRulesOlderThanABundledUpdateAreIgnored() {
        store.envelope = signed(rules(1))
        assertEquals(RulesOrigin.BUNDLED, source().status.value.origin)
    }

    /** Guards the published file: it must verify with the key shipped in the app and be valid. */
    @Test
    fun publishedRulesFileIsSignedAndValid() {
        val text = File("../../rules/remote-rules.signed.json").readText()
        val verified = RulesSignatureVerifier(RulesPublicKeys.all).verify(text)
        assertTrue("published rules must verify: $verified", verified is Outcome.Success)
        val payload = (verified as Outcome.Success).value
        val parsed =
            com.nakibul.hassan.reelsblocker.blocker.engine.rules.RuleSetLoader
                .parse(payload.json, Int.MAX_VALUE)
        assertTrue("published rules must be valid: $parsed", parsed is Outcome.Success)
        assertEquals(payload.version, (parsed as Outcome.Success).value.version)
    }

    private class MemoryStore : RemoteRulesStore {
        var envelope: String? = null
        var checked: Long? = null

        override fun readEnvelope() = envelope

        override fun writeEnvelope(text: String) {
            envelope = text
        }

        override fun lastCheckedAt() = checked

        override fun writeLastCheckedAt(epochMillis: Long) {
            checked = epochMillis
        }
    }

    private companion object {
        const val KEY_ID = "test-key"
        const val APP_VERSION = 4_000
    }
}
