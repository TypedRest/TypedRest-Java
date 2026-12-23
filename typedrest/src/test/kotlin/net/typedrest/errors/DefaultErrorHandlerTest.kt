package net.typedrest.errors

import net.typedrest.MockEntity
import net.typedrest.endpoints.AbstractEndpointTest
import net.typedrest.endpoints.generic.ElementEndpointImpl
import net.typedrest.http.HttpStatusCode
import net.typedrest.tests.*
import okhttp3.mockwebserver.MockResponse
import kotlin.test.*

class DefaultErrorHandlerTest : AbstractEndpointTest() {
    private val endpoint = ElementEndpointImpl(entryEndpoint, "endpoint", MockEntity::class.java)

    private fun messageFor(contentType: String, body: String): String? {
        server.enqueue(
            MockResponse()
                .setResponseCode(HttpStatusCode.PreconditionFailed)
                .addHeader(contentTypeHeader, contentType)
                .setBody(body)
        )
        return assertFailsWith<ConcurrencyException> { endpoint.read() }.message
    }

    @Test
    fun testMessage() {
        assertEquals("A", messageFor("application/json", """{"message":"A","detail":"B","details":"C"}"""))
    }

    @Test
    fun testProblemDetail() {
        assertEquals("B", messageFor("application/problem+json", """{"title":"Conflict","status":412,"detail":"B"}"""))
    }

    @Test
    fun testDetails() {
        assertEquals("C", messageFor("application/json", """{"details":"C"}"""))
    }

    @Test
    fun testFallback() {
        val message = messageFor("application/problem+json", """{"title":"Conflict"}""")
        assertContains(message!!, "/endpoint responded with 412")
    }
}
