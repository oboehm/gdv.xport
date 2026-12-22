/*
 * Copyright (c) 2018 - 2026 by Oliver Boehm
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
 * (c)reated 05.10.2018 by oboehm (ob@oasd.de)
 */
package gdv.xport.util;

import com.sun.net.httpserver.HttpServer;
import org.apache.commons.io.FileUtils;
import org.junit.jupiter.api.Test;
import patterntesting.runtime.junit.FileTester;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Unit-Tests fuer {@link URLReader}-Klasse.
 *
 * @author oboehm
 */
public final class URLReaderTest {

    /**
     * Dies ist ein Testfall fuer Issue 37.
     *
     * @throws IOException bei Lesefehlern
     */
    @Test
    public void testReadFile() throws IOException {
        File file = new File("src/test/resources", "musterdatei_041222.txt");
        URLReader urlReader = new URLReader(file.toURI().toURL());
        String content = urlReader.read();
        File targetFile = new File("target", "musterdatei_041222.txt");
        FileUtils.write(targetFile, content, StandardCharsets.ISO_8859_1);
        FileTester.assertContentEquals(file, targetFile);
    }

    /**
     * Fuer nicht vertrauenswuerdige URIs darf die Policy keine lokalen Dateien
     * zulassen (Schutz vor SSRF und lokalem Datei-Lesen).
     *
     * @throws IOException bei Lesefehlern
     */
    @Test
    public void testReadFileWithPublicPolicy() throws IOException {
        File file = new File("src/test/resources", "musterdatei_041222.txt");
        URLReader urlReader = new URLReader(file.toURI().toURL(), UriPolicy.PUBLIC_HTTP);
        assertThrows(IllegalArgumentException.class, urlReader::read);
    }

    @Test
    public void testReadFileExceedingMaxSize() {
        File file = new File("src/test/resources", "musterdatei_041222.txt");
        URLReader urlReader = new URLReader(file.toURI(), UriPolicy.PERMISSIVE, 10);
        IOException ex = assertThrows(IOException.class, urlReader::read);
        assertTrue(ex.getMessage().contains("maximum size"));
    }

    @Test
    public void testReadHttpResponseWithinMaxSize() throws IOException {
        HttpServer server = startServer("0123456789");
        try {
            URLReader urlReader = new URLReader(createUri(server), UriPolicy.PERMISSIVE, 10);
            assertEquals("0123456789", urlReader.read());
        } finally {
            server.stop(0);
        }
    }

    @Test
    public void testReadHttpResponseExceedingMaxSize() throws IOException {
        HttpServer server = startServer("0123456789");
        try {
            URLReader urlReader = new URLReader(createUri(server), UriPolicy.PERMISSIVE, 5);
            IOException ex = assertThrows(IOException.class, urlReader::read);
            assertTrue(ex.getMessage().contains("maximum size"));
        } finally {
            server.stop(0);
        }
    }

    private static HttpServer startServer(String content) throws IOException {
        byte[] body = content.getBytes(StandardCharsets.ISO_8859_1);
        HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(body);
            }
        });
        server.start();
        return server;
    }

    private static URI createUri(HttpServer server) {
        return URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/");
    }

}
