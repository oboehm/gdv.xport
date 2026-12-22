/*
 * Copyright (c) 2017-2022 by Oliver Boehm
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express orimplied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 * (c)reated 17.06.17 by oliver (ob@oasd.de)
 */
package gdv.xport.srv.config;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.springframework.web.servlet.HandlerInterceptor;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Enumeration;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Der LogInterceptor protokolliert die ein- und ausgehenden Requests.
 *
 * @author <a href="ob@aosd.de">oliver</a>
 */
public final class LogInterceptor implements HandlerInterceptor {

    private static final Logger LOG = LogManager.getLogger(LogInterceptor.class);
    static final String MASKED_VALUE = "***";
    private static final Set<String> SENSITIVE_HEADERS =
            Set.of("authorization", "proxy-authorization", "cookie", "set-cookie");

    /**
     * Hierueber wird die Anfrage mitprotokolliert.
     *
     * @param request reinkommender Request
     * @param response uninteressant
     * @param handler ebenfalls uninteressant
     * @return immer true
     */
    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        logAccess("<-", request, response);
        if (LOG.isDebugEnabled()) {
            LOG.debug("Headers:");
            Enumeration<String> headerNames = request.getHeaderNames();
            while (headerNames.hasMoreElements()) {
                String name = headerNames.nextElement();
                LOG.debug("\t{}=\"{}\"", sanitize(name), MASKED_VALUE);
            }
        }
        return true;
    }

    /**
     * Hierueber wird der Status-Code der Anfrage protokolliert.
     *
     * @param request reinkommender Request
     * @param response fuer den Status-Code
     * @param handler uninteressant
     * @param ex Exception im Fehlerfall
     */
    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        if (ex == null) {
            logAccess("->", request, response);
        } else {
            LOG.error("{} ** \"{} {} {}\" {}:", sanitize(request.getRemoteHost()), sanitize(request.getMethod()),
                    sanitize(request.getRequestURI()), sanitize(request.getProtocol()), response.getStatus(), ex);
        }
    }

    private static void logAccess(String prefix, HttpServletRequest request, HttpServletResponse response) {
        int status = response.getStatus();
        String remoteHost = sanitize(request.getRemoteHost());
        String method = sanitize(request.getMethod());
        String requestURI = sanitize(getRequestURIwithParams(request));
        String protocol = sanitize(request.getProtocol());
        String contentType = getHeader(request, "Content-Type");
        String accept = getHeader(request, "accept");
        String userAgent = getHeader(request, "user-agent");
        if (status >= 500) {
            LOG.error("{} {} \"{} {} {}\" {} {} {} {} {}", remoteHost, prefix, method, requestURI, protocol, status,
                    request.getContentLength(), contentType, accept, userAgent);
        } else if (status >= 400) {
            LOG.warn("{} {} \"{} {} {}\" {} {} {} {} {}", remoteHost, prefix, method, requestURI, protocol, status,
                    request.getContentLength(), contentType, accept, userAgent);
        } else {
            LOG.info("{} {} \"{} {} {}\" {} {} {} {} {}", remoteHost, prefix, method, requestURI, protocol, status,
                    request.getContentLength(), contentType, accept, userAgent);
        }
    }

    private static String getRequestURIwithParams(HttpServletRequest request) {
        String requestURI = request.getRequestURI();
        if ("/error".equals(requestURI)) {
            Object errorRequestURI = request.getAttribute("jakarta.servlet.error.request_uri");
            if (errorRequestURI != null) {
                LOG.debug("Request '{}' is mapped to '{}'.", sanitize(requestURI),
                        sanitize(errorRequestURI.toString()));
                requestURI = errorRequestURI.toString();
            }
        }
        if ("GET".equalsIgnoreCase(request.getMethod())) {
            requestURI += toParameterString(request.getParameterMap());
        }
        return sanitize(requestURI);
    }

    static String toParameterString(Map<String, String[]> parameterMap) {
        if (parameterMap.isEmpty()) {
            return "";
        }
        StringBuilder buf = new StringBuilder();
        for (Map.Entry<String, String[]> entry : parameterMap.entrySet()) {
            buf.append('&');
            buf.append(sanitize(entry.getKey()));
            buf.append('=');
            buf.append(MASKED_VALUE);
        }
        buf.setCharAt(0, '?');
        return buf.toString();
    }

    private static String getHeader(HttpServletRequest request, String name) {
        return name + "=\"" + maskHeader(name, request.getHeader(name)) + '"';
    }

    static String maskHeader(final String name, final String value) {
        if (value == null) {
            return "null";
        }
        if (SENSITIVE_HEADERS.contains(name.toLowerCase(Locale.ROOT))) {
            return MASKED_VALUE;
        }
        return sanitize(value);
    }

    static String sanitize(final String value) {
        if (value == null) {
            return "";
        }
        return value.replace("\r", "").replace("\n", "");
    }

}
