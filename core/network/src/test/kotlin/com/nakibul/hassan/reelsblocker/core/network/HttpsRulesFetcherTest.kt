package com.nakibul.hassan.reelsblocker.core.network

import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class HttpsRulesFetcherTest {
    private lateinit var server: HttpServer
    private var status = 200
    private var body = "{}"

    @Before
    fun start() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/rules") { exchange ->
            val bytes = body.toByteArray()
            exchange.sendResponseHeaders(status, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
    }

    @After
    fun stop() = server.stop(0)

    private fun fetcher(path: String = "/rules") =
        HttpsRulesFetcher("http://127.0.0.1:${server.address.port}$path", Dispatchers.IO, requireHttps = false)

    @Test
    fun returnsTheBodyOn200() =
        runTest {
            body = """{"keyId":"k"}"""
            assertEquals(body, fetcher().fetch())
        }

    @Test
    fun returnsNullOnErrorStatus() =
        runTest {
            status = 404
            assertNull(fetcher().fetch())
        }

    @Test
    fun returnsNullWhenTheFileIsTooLarge() =
        runTest {
            body = "x".repeat(HttpsRulesFetcher.MAX_BYTES + 1)
            assertNull(fetcher().fetch())
        }

    @Test
    fun returnsNullWhenUnreachable() =
        runTest {
            val url = "http://127.0.0.1:${server.address.port}/rules"
            server.stop(0)
            assertNull(HttpsRulesFetcher(url, Dispatchers.IO, requireHttps = false).fetch())
        }

    @Test
    fun refusesPlainHttpInProduction() =
        runTest {
            val production = HttpsRulesFetcher("http://127.0.0.1:${server.address.port}/rules", Dispatchers.IO, true)
            assertNull(production.fetch())
        }

    @Test
    fun productionUrlIsHttps() {
        assertEquals(true, HttpsRulesFetcher.RULES_URL.startsWith("https://"))
    }
}
