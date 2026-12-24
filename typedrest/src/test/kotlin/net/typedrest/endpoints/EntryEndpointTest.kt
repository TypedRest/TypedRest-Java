package net.typedrest.endpoints

import net.typedrest.endpoints.rpc.ActionEndpointImpl
import net.typedrest.http.*
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.*
import java.net.URI
import kotlin.test.*

class EntryEndpointTest : AbstractEndpointTest() {
    private val credentials = HttpCredentials("user", "password")
    private val authorizationHeader = "Basic dXNlcjpwYXNzd29yZA=="

    @Test
    fun testBasicAuth() {
        val uri = server.url("/").toUri()
        val uriWithCredentials = URI(uri.toString().replace("http://", "http://user:password@"))
        for (endpoint in listOf(EntryEndpoint(uri, credentials), EntryEndpoint(uriWithCredentials))) {
            server.enqueue(MockResponse())
            endpoint.readMeta()
            assertEquals(authorizationHeader, server.takeRequest().getHeader("Authorization"))
        }
    }

    @Test
    fun testBasicAuthOtherHost() {
        val uri = server.url("/").toUri()
        MockWebServer().use { otherServer ->
            otherServer.enqueue(MockResponse())
            ActionEndpointImpl(EntryEndpoint(uri, credentials), otherServer.url("/endpoint").toUri()).invoke()
            assertNull(otherServer.takeRequest().getHeader("Authorization"))

            otherServer.enqueue(MockResponse())
            val httpClient = OkHttpClient().withBasicAuth(credentials)
            ActionEndpointImpl(EntryEndpoint(uri, httpClient), otherServer.url("/endpoint").toUri()).invoke()
            assertEquals(authorizationHeader, otherServer.takeRequest().getHeader("Authorization"))
        }
    }
}
