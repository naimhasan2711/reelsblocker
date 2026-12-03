package com.nakibul.hassan.reelsblocker.core.network

import com.nakibul.hassan.reelsblocker.core.common.dispatchers.Dispatcher
import com.nakibul.hassan.reelsblocker.core.common.dispatchers.ReelsDispatcher
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/** Downloads the signed rules envelope. Returns null on any failure; never throws. */
fun interface RemoteRulesFetcher {
    suspend fun fetch(): String?
}

/**
 * Plain HTTPS GET of one small file from GitHub (ADR-049). No cookies, no identifiers, nothing
 * sent but the request itself. Integrity comes from the Ed25519 signature, not the transport.
 */
class HttpsRulesFetcher
internal constructor(
    private val url: String,
    private val dispatcher: CoroutineDispatcher,
    private val requireHttps: Boolean
) : RemoteRulesFetcher {
    @Inject
    constructor(
        @Dispatcher(ReelsDispatcher.IO) dispatcher: CoroutineDispatcher
    ) : this(RULES_URL, dispatcher, requireHttps = true)

    override suspend fun fetch(): String? =
        withContext(dispatcher) {
            if (requireHttps && !url.startsWith("https://")) return@withContext null
            try {
                download()
            } catch (_: IOException) {
                null
            } catch (_: SecurityException) {
                null
            }
        }

    private fun download(): String? {
        val connection = URL(url).openConnection() as HttpURLConnection
        return try {
            connection.connectTimeout = TIMEOUT_MILLIS
            connection.readTimeout = TIMEOUT_MILLIS
            connection.useCaches = false
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("Accept", "application/json")
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                null
            } else {
                val bytes = connection.inputStream.use { it.readAtMost(MAX_BYTES + 1) }
                if (bytes.size > MAX_BYTES) null else bytes.toString(Charsets.UTF_8)
            }
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        const val RULES_URL =
            "https://raw.githubusercontent.com/naimhasan2711/reelsblocker/main/rules/remote-rules.signed.json"
        const val MAX_BYTES = RulesSignatureVerifier.MAX_ENVELOPE_CHARS
        private const val TIMEOUT_MILLIS = 15_000
    }
}

/** `InputStream.readNBytes` needs API 33; this reads at most [limit] bytes on any version. */
private fun InputStream.readAtMost(limit: Int): ByteArray {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(BUFFER_BYTES)
    while (out.size() < limit) {
        val read = read(buffer, 0, minOf(buffer.size, limit - out.size()))
        if (read < 0) break
        out.write(buffer, 0, read)
    }
    return out.toByteArray()
}

private const val BUFFER_BYTES = 8 * 1024
