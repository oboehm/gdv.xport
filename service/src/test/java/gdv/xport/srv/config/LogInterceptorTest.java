/*
 * Copyright (c) 2017 by Oliver Boehm
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 * (c)reated 02.07.2017 by oboehm (ob@oasd.de)
 */
package gdv.xport.srv.config;

import org.apache.logging.log4j.*;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.mock.web.*;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Unit-Teests fuer {@link LogInterceptor}.
 *
 * @author oboehm
 */
public final class LogInterceptorTest {

    private static final Logger LOG = LogManager.getLogger(LogInterceptorTest.class);
    private final LogInterceptor interceptor = new LogInterceptor();
    private final MockHttpServletRequest request = new MockHttpServletRequest();
    private final MockHttpServletResponse response = new MockHttpServletResponse();

    /**
     * Hier setzen wir den Request auf.
     */
    @BeforeEach
    public void setUpRequest() {
        request.setRequestURI("/gdv/xport");
        request.setMethod("GET");
        request.addParameter("hello", "world");
        request.addHeader("user-agent", "007");
    }

    /**
     * Hier testen wir nur, ob der Aufruf ohne Exception durchlaeuft und
     * beobachten das Log.
     */
    @org.junit.jupiter.api.Test
    public void testPreHandle() {
        interceptor.preHandle(request, response, "testPreHandle");
    }

    /**
     * Auch hier beobachten wir nur die Log-Ausgabe.
     */
    @org.junit.jupiter.api.Test
    public void testAfterCompletion() {
        interceptor.afterCompletion(request, response, "testAfterCompletion", null);
    }

    /**
     * Hier testen wir (manuell) die Log-Ausgabe einer Exception.
     */
    @org.junit.jupiter.api.Test
    public void testAfterCompletionWithException() {
        LOG.info("Simulating an exception for testing...");
        interceptor.afterCompletion(request, response, "testAfterCompletion", new IllegalStateException("bumm"));
    }

    /**
     * Dieser Test steht den Fall nach, wenn eine falsche URL aufgerufen wird.
     * Intern wird dies auf "/error" abgebildet. Im Log sollte aber nicht der
     * "/error"-Path zu sehen sein, sondern der Aufruf des falschen Pfades
     * (in diesem Beispiel "GET /not/existing/path 404").
     */
    @org.junit.jupiter.api.Test
    public void testError() {
        response.setStatus(404);
        request.setRequestURI("/error");
        request.setAttribute("jakarta.servlet.error.request_uri", "/gibts/net");
        interceptor.preHandle(request, response, "testError");
    }

    @org.junit.jupiter.api.Test
    public void testSanitizeRemovesLineBreaks() {
        assertEquals("ab", LogInterceptor.sanitize("a\r\nb"));
        assertEquals("", LogInterceptor.sanitize(null));
    }

    @org.junit.jupiter.api.Test
    public void testQueryParametersAreMasked() {
        String params = LogInterceptor.toParameterString(Map.of(
                "uri", new String[]{"http://example.org/data"},
                "text", new String[]{"sensitive body"}));
        assertTrue(params.contains("uri=***"));
        assertTrue(params.contains("text=***"));
        assertFalse(params.contains("example.org"));
        assertFalse(params.contains("sensitive"));
    }

    @org.junit.jupiter.api.Test
    public void testSensitiveHeadersAreMasked() {
        assertEquals("***", LogInterceptor.maskHeader("Authorization", "Bearer secret"));
        assertEquals("***", LogInterceptor.maskHeader("Cookie", "session=secret"));
        assertEquals("text/plain", LogInterceptor.maskHeader("Content-Type", "text/plain"));
    }

    @org.junit.jupiter.api.Test
    public void testHeaderLineBreaksAreRemoved() {
        assertEquals("value", LogInterceptor.maskHeader("user-agent", "val\r\nue"));
    }

}
