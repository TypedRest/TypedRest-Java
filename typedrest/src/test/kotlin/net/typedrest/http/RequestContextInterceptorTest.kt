package net.typedrest.http

import net.typedrest.MockEntity
import net.typedrest.endpoints.EntryEndpoint
import net.typedrest.endpoints.generic.ElementEndpointImpl
import net.typedrest.tests.*
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.*
import kotlin.test.*

class RequestContextInterceptorTest {
    private val server = MockWebServer()
    private val client = EntryEndpoint(server.url("/").toUri(), OkHttpClient().withRequestContext())
    private val endpoint = ElementEndpointImpl(client, "endpoint", MockEntity::class.java)

    @AfterTest
    fun after() = server.close()

    @Test
    fun testHeaders() {
        server.enqueue(MockResponse().setJsonBody("""{"id":5,"name":"test"}"""))

        RequestContext.use(RequestContext(headers = mapOf("X-Request-Id" to "123"))) {
            endpoint.read()
        }

        server.assertRequest(HttpMethod.GET).withHeader("X-Request-Id", "123")
    }

    @Test
    fun testNoHeadersAfterUse() {
        assertFailsWith<IllegalStateException> {
            RequestContext.use(RequestContext(headers = mapOf("X-Request-Id" to "123"))) { throw IllegalStateException() }
        }

        server.enqueue(MockResponse().setJsonBody("""{"id":5,"name":"test"}"""))
        endpoint.read()
        assertNull(server.assertRequest(HttpMethod.GET).getHeader("X-Request-Id"))
    }

    @Test
    fun testNestedReplacesOuter() {
        server.enqueue(MockResponse().setJsonBody("""{"id":5,"name":"test"}"""))
        server.enqueue(MockResponse().setJsonBody("""{"id":5,"name":"test"}"""))

        RequestContext.use(RequestContext(headers = mapOf("X-Outer" to "1"))) {
            RequestContext.use(RequestContext(headers = mapOf("X-Inner" to "2"))) { endpoint.read() }
            endpoint.read()
        }

        val innerRequest = server.assertRequest(HttpMethod.GET)
        assertEquals("2", innerRequest.getHeader("X-Inner"))
        assertNull(innerRequest.getHeader("X-Outer"))
        val outerRequest = server.assertRequest(HttpMethod.GET)
        assertEquals("1", outerRequest.getHeader("X-Outer"))
        assertNull(outerRequest.getHeader("X-Inner"))
    }

}
