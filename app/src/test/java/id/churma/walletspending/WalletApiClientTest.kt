package id.churma.walletspending

import id.churma.walletspending.data.FetchResult
import id.churma.walletspending.data.WalletApiClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

class WalletApiClientTest {
    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun fallsBackToLimit20WhenFirstRequestReturns400() {
        server.enqueue(MockResponse().setResponseCode(400).setBody("""{"error":"bad limit"}"""))
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"records":[{"id":"1","recordDate":"2026-12-05T00:00:00Z","category":{"id":"c","group":{"id":"food_and_drinks"}},"amount":{"value":-50,"currencyCode":"USD"}}]}"""
            )
        )

        val client = WalletApiClient(baseUrl = server.url("/records").toString())
        val result = client.fetchCurrentMonth("Bearer my-secret-token", today = LocalDate.of(2026, 12, 27))

        assertTrue(result is FetchResult.Ok)
        val ok = result as FetchResult.Ok
        assertEquals(5000L, ok.data.totalCents)

        val req1 = server.takeRequest()
        val req2 = server.takeRequest()
        assertEquals("Bearer my-secret-token", req1.getHeader("Authorization"))
        assertTrue(req1.path!!.contains("limit=200"))
        assertTrue(req2.path!!.contains("limit=20"))
    }

    @Test
    fun paginatesUsingNextOffset() {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"records":[{"id":"1","recordDate":"2026-12-05T00:00:00Z","category":{"id":"c","group":{"id":"food_and_drinks"}},"amount":{"value":-10,"currencyCode":"USD"}}],"nextOffset":1}"""
            )
        )
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"records":[{"id":"2","recordDate":"2026-12-06T00:00:00Z","category":{"id":"c","group":{"id":"shopping"}},"amount":{"value":-25,"currencyCode":"USD"}}]}"""
            )
        )

        val client = WalletApiClient(baseUrl = server.url("/records").toString())
        val result = client.fetchCurrentMonth("tok", today = LocalDate.of(2026, 12, 27))

        assertTrue(result is FetchResult.Ok)
        assertEquals(3500L, (result as FetchResult.Ok).data.totalCents)
        server.takeRequest()
        assertTrue(server.takeRequest().path!!.contains("offset=1"))
    }

    @Test
    fun mapsHttpErrorsCleanly() {
        val client = WalletApiClient(baseUrl = server.url("/records").toString())

        server.enqueue(MockResponse().setResponseCode(401))
        assertEquals(FetchResult.AuthError, client.fetchCurrentMonth("tok"))

        server.enqueue(MockResponse().setResponseCode(409))
        assertEquals(FetchResult.SyncError, client.fetchCurrentMonth("tok"))

        server.enqueue(MockResponse().setResponseCode(429))
        assertEquals(FetchResult.RateLimited, client.fetchCurrentMonth("tok"))
    }

    @Test
    fun stopsPaginationWhenNextOffsetDoesNotAdvance() {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"records":[{"id":"1","recordDate":"2026-12-05T00:00:00Z","category":{"id":"c","group":{"id":"food_and_drinks"}},"amount":{"value":-15,"currencyCode":"USD"}}],"nextOffset":0}"""
            )
        )

        val client = WalletApiClient(baseUrl = server.url("/records").toString())
        val result = client.fetchCurrentMonth("tok", today = LocalDate.of(2026, 12, 27))

        assertTrue(result is FetchResult.Ok)
        assertEquals(1500L, (result as FetchResult.Ok).data.totalCents)
        assertEquals(1, server.requestCount)
    }
}
