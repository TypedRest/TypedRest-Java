package net.typedrest.http;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Ensures {@link RequestContext} can be used from Java.
 */
class RequestContextJavaTest {
    @Test
    void useWithCallable() throws Exception {
        RequestContext context = new RequestContext(Map.of("X-Request-Id", "123"));

        assertEquals("result", RequestContext.use(context, () -> "result"));
    }
}
