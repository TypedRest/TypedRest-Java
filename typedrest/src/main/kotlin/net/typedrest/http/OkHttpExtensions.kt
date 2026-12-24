package net.typedrest.http

import okhttp3.*
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.net.URI

/**
 * Returns a new client that sends an `Accept` header listing [mediaTypes] on every request that does not set one itself.
 *
 * @param mediaTypes The media types to advertise as acceptable response formats.
 */
fun OkHttpClient.withAccept(mediaTypes: List<MediaType>): OkHttpClient =
    if (mediaTypes.isEmpty()) {
        this
    } else {
        val mediaTypeHeader = mediaTypes.joinToString(separator = ", ")
        this.newBuilder()
            .addInterceptor { chain ->
                val request = chain.request()
                chain.proceed(
                    if (request.header("Accept") == null)
                        request.newBuilder().header("Accept", mediaTypeHeader).build()
                    else request
                )
            }.build()
    }

/**
 * Returns a new client that sends an `Authorization` header with [credentials] on every request.
 *
 * @param credentials The credentials to include, or null to leave the client unmodified.
 * @param uri If set, the credentials are only sent to the origin of this URI.
 */
@JvmOverloads
fun OkHttpClient.withBasicAuth(credentials: HttpCredentials?, uri: URI? = null): OkHttpClient =
    if (credentials == null) {
        this
    } else {
        val origin = uri?.toURL()?.toHttpUrlOrNull()
        this.newBuilder()
            .addInterceptor { chain ->
                val request = chain.request()
                chain.proceed(
                    if (origin == null || request.url.isSameOrigin(origin))
                        request.newBuilder().header("Authorization", credentials.toString()).build()
                    else request
                )
            }.build()
    }

private fun HttpUrl.isSameOrigin(other: HttpUrl): Boolean =
    scheme == other.scheme && host == other.host && port == other.port

/**
 * Returns a new client that applies the current [RequestContext] to each request, using a [RequestContextInterceptor].
 */
fun OkHttpClient.withRequestContext(): OkHttpClient =
    this.newBuilder()
        .addInterceptor(RequestContextInterceptor())
        .build()

/**
 * Sets the request URL from a [URI].
 *
 * @param uri The URI to use as the request URL.
 */
fun Request.Builder.uri(uri: URI): Request.Builder = this.url(uri.toURL())

/**
 * Sets the request method to `OPTIONS` with no body.
 */
fun Request.Builder.options(): Request.Builder = this.method("OPTIONS", null)

/**
 * The media type without parameters, i.e., `type/subtype`.
 */
val MediaType.essence: String get() = "$type/$subtype"

/**
 * Whether this media type represents JSON, including structured-syntax suffixes such as `application/problem+json`.
 */
val MediaType.isJson: Boolean
    get() = essence == "application/json" || subtype.endsWith("+json")
