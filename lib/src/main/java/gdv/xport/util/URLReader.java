/*
 * Copyright (c) 2009 - 2026 by Oli B.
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
 * (c)reated 21.11.2009 by Oli B. (ob@aosd.de)
 */

package gdv.xport.util;

import gdv.xport.config.Config;
import org.apache.commons.io.FileUtils;
import org.apache.hc.client5.http.fluent.Request;
import org.apache.hc.client5.http.fluent.Response;
import org.apache.hc.client5.http.impl.classic.AbstractHttpClientResponseHandler;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.HttpEntity;
import org.apache.hc.core5.util.Timeout;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.*;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.net.URLConnection;
import java.nio.charset.Charset;

/**
 * Da mit den Hausmitteln des JDKs das Lesen einer URL nicht immer so einfach
 * ist, stuetzt sich diese Klasse dazu auf Apaches HTTP-Client ab.
 *
 * @author oliver (ob@aosd.de)
 * @since 0.3 (21.11.2009)
 */
public class URLReader {

    private static final Logger LOG = LogManager.getLogger(URLReader.class);
    private static final int CONNECT_TIMEOUT_MILLIS = 10_000;
    private static final int READ_TIMEOUT_MILLIS = 30_000;
    /** Maximale Antwortgroesse, die von {@link #read()} verarbeitet wird. */
    public static final int DEFAULT_MAX_RESPONSE_BYTES = 10 * 1024 * 1024;
    private static final CloseableHttpClient HTTP_CLIENT = HttpClients.custom()
            .disableRedirectHandling()
            .disableCookieManagement()
            .build();

    private final URI url;
    private final UriPolicy policy;
    private final int maxResponseBytes;

    /**
     * @param url URL, von der gelesen werden soll
     */
    public URLReader(final URL url) {
        this(url, UriPolicy.PERMISSIVE);
    }

    /**
     * @param url    URL, von der gelesen werden soll
     * @param policy Policy, die vor dem Lesen geprueft wird
     */
    public URLReader(final URL url, final UriPolicy policy) {
        this(URI.create(url.toString()), policy);
    }

    /**
     * Erzeugt einen URLReader mit permissiver Policy (Kompatibilitaetsmodus).
     * Fuer nicht vertrauenswuerdige URIs bitte {@link #URLReader(URI, UriPolicy)}
     * mit {@link UriPolicy#PUBLIC_HTTP} verwenden.
     *
     * @param uri URI, von der gelesen werden soll
     */
    public URLReader(final URI uri) {
        this(uri, UriPolicy.PERMISSIVE);
    }

    /**
     * Erzeugt einen URLReader, der die URI vor dem Lesen gegen die angegebene
     * Policy prueft.
     *
     * @param uri    URI, von der gelesen werden soll
     * @param policy Policy, die vor dem Lesen geprueft wird
     */
    public URLReader(final URI uri, final UriPolicy policy) {
        this(uri, policy, DEFAULT_MAX_RESPONSE_BYTES);
    }

    URLReader(final URI uri, final UriPolicy policy, final int maxResponseBytes) {
        if (maxResponseBytes <= 0) {
            throw new IllegalArgumentException("maxResponseBytes must be positive");
        }
        this.url = uri;
        this.policy = policy;
        this.maxResponseBytes = maxResponseBytes;
    }

    /**
     * Liest die komplette URL und gibt die gelesen Seite als String zurueck.
     *
     * @return gelesene Seite
     * @throws IOException falls die URL nicht erreichbar ist
     * @throws IllegalArgumentException falls die URI gegen die Policy verstoesst
     */
    public String read() throws IOException {
        policy.check(url);
        if ("file".equals(url.getScheme())) {
            return readFile();
        }
        try {
            Response response = Request.get(url)
                    .connectTimeout(Timeout.ofMilliseconds(CONNECT_TIMEOUT_MILLIS))
                    .responseTimeout(Timeout.ofMilliseconds(READ_TIMEOUT_MILLIS))
                    .execute(HTTP_CLIENT);
            String content = response.handleResponse(new LimitedContentResponseHandler(maxResponseBytes));
            return content == null ? "" : content;
        } catch(IOException ioe) {
            LOG.info(ioe + " - fallback to URLConnection");
            URLConnection connection = url.toURL().openConnection();
            return read(connection, maxResponseBytes);
        }
    }

    @SuppressWarnings("javasecurity:S2083")
    private String readFile() throws IOException {
        File file = new File(url);
        if (file.length() > maxResponseBytes) {
            throw contentTooLarge(maxResponseBytes);
        }
        return FileUtils.readFileToString(file, Config.DEFAULT_ENCODING);
    }

    private static String read(final URLConnection connection, final int maxResponseBytes) throws IOException {
        if (connection instanceof HttpURLConnection httpConnection) {
            httpConnection.setInstanceFollowRedirects(false);
            httpConnection.setConnectTimeout(CONNECT_TIMEOUT_MILLIS);
            httpConnection.setReadTimeout(READ_TIMEOUT_MILLIS);
        }
        connection.connect();
        byte[] content;
        try (InputStream istream = connection.getInputStream()) {
            content = readLimited(istream, maxResponseBytes);
        }
        try (BufferedReader in = new BufferedReader(new StringReader(new String(content, Config.DEFAULT_ENCODING)))) {
            StringBuilder sbuf = new StringBuilder();
            String line;
            while ((line = in.readLine()) != null) {
                LOG.debug(line);
                sbuf.append(line);
                sbuf.append('\n');
            }
            return sbuf.toString().trim();
        }
    }

    private static byte[] readLimited(final InputStream istream, final int maxBytes) throws IOException {
        byte[] content = istream.readNBytes(maxBytes + 1);
        if (content.length > maxBytes) {
            throw contentTooLarge(maxBytes);
        }
        return content;
    }

    private static IOException contentTooLarge(final int maxBytes) {
        return new IOException("Content exceeds maximum size of " + maxBytes + " bytes");
    }

    private static String decode(final byte[] content, final String contentType) {
        Charset charset = Config.DEFAULT_ENCODING;
        if (contentType != null) {
            Charset parsed = ContentType.parse(contentType).getCharset();
            if (parsed != null) {
                charset = parsed;
            }
        }
        return new String(content, charset);
    }

    private static final class LimitedContentResponseHandler extends AbstractHttpClientResponseHandler<String> {

        private final int maxBytes;

        private LimitedContentResponseHandler(final int maxBytes) {
            this.maxBytes = maxBytes;
        }

        @Override
        public String handleEntity(final HttpEntity entity) throws IOException {
            try (InputStream content = entity.getContent()) {
                return decode(readLimited(content, maxBytes), entity.getContentType());
            }
        }
    }

}

