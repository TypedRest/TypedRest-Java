package net.typedrest.http

import okhttp3.Interceptor
import okhttp3.Response

/**
 * OkHttp interceptor that applies the current [RequestContext] to each request.
 *
 * Register it as an application interceptor, e.g., with [withRequestContext].
 */
class RequestContextInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val context = RequestContext.current ?: return chain.proceed(chain.request())

        val request = chain.request().newBuilder()
            .apply { context.headers.forEach { (name, value) -> header(name, value) } }
            .build()
        return chain.proceed(request)
    }
}
