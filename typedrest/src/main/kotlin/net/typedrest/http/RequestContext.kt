package net.typedrest.http

import java.util.concurrent.Callable

/**
 * Per-call settings applied by [RequestContextInterceptor].
 *
 * Use [RequestContext.use] to make a context current for a block of code, so it applies to every request sent on that thread until the block returns.
 *
 * ```kotlin
 * RequestContext.use(RequestContext(headers = mapOf("X-Request-Id" to requestId))) {
 *     client.contacts["1"].read()
 * }
 * ```
 *
 * @param headers HTTP headers to set on every request. Replaces pre-existing headers with the same name.
 */
class RequestContext @JvmOverloads constructor(
    val headers: Map<String, String> = emptyMap()
) {
    companion object {
        private val threadLocal = ThreadLocal<RequestContext?>()

        /**
         * The context for the current thread. null if there is none.
         */
        @JvmStatic
        val current: RequestContext? get() = threadLocal.get()

        /**
         * Makes [context] the [current] context while [block] runs on the current thread.
         *
         * Calls may be nested. The innermost context replaces outer ones completely; they are not merged.
         * Work that [block] hands off to other threads (e.g., RxJava schedulers or coroutine dispatchers) does not see the context.
         *
         * @param context The context to apply to requests.
         * @param block The code to run with the context.
         * @return The result of [block].
         */
        @JvmSynthetic
        fun <T> use(context: RequestContext, block: () -> T): T {
            val previous = threadLocal.get()
            threadLocal.set(context)
            try {
                return block()
            } finally {
                if (previous == null) threadLocal.remove()
                else threadLocal.set(previous)
            }
        }

        /**
         * Makes [context] the [current] context while [callable] runs on the current thread.
         *
         * Calls may be nested. The innermost context replaces outer ones completely; they are not merged.
         * Work that [callable] hands off to other threads does not see the context.
         *
         * @param context The context to apply to requests.
         * @param callable The code to run with the context.
         * @return The result of [callable].
         */
        @JvmStatic
        @Throws(Exception::class)
        fun <T> use(context: RequestContext, callable: Callable<T>): T =
            use(context) { callable.call() }
    }
}
