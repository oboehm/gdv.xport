package gdv.xport.srv.web.converter;/*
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
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express orimplied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 * (c)reated 15.10.17 by oliver (ob@oasd.de)
 */

import gdv.xport.*;
import gdv.xport.srv.config.AppConfig;
import org.apache.commons.lang3.*;
import org.apache.logging.log4j.*;
import org.springframework.http.*;
import org.springframework.mock.http.*;

import java.io.*;
import java.nio.charset.*;
import java.util.*;
import java.util.concurrent.*;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.*;

/**
 * Unit-Tests fuer {@link DatenpaketHttpMessageConverter}-Klasse.
 *
 * @author <a href="ob@aosd.de">oliver</a>
 */
public final class DatenpaketHttpMessageConverterTest {

    private static final Logger LOG = LogManager.getLogger(DatenpaketHttpMessageConverterTest.class);

    /**
     * Testmethode fuer {@link DatenpaketHttpMessageConverter#supports(Class)}.
     */
    @org.junit.jupiter.api.Test
    public void testSupports() {
        DatenpaketHttpMessageConverter converter = new DatenpaketHttpMessageConverter(MediaType.TEXT_PLAIN);
        assertThat(converter.supports(Datenpaket.class), is(true));
    }

    /**
     * Als Text soll der urspruengliche Input eines Datenpakets wieder
     * ausgegeben werden.
     *
     * @throws IOException sollte nicht passieren
     */
    @org.junit.jupiter.api.Test
    public void testWriteInternalText() throws IOException {
        String output = convertEmptyDatenpaketFor(MediaType.TEXT_PLAIN);
        assertThat(output, startsWith("0001"));
    }

    /**
     * Bei XML sollen im Output spitze Klammern zu finden sein.
     *
     * @throws IOException sollte nicht passieren
     */
    @org.junit.jupiter.api.Test
    public void testWriteInternalXML() throws IOException {
        String output = convertEmptyDatenpaketFor(MediaType.TEXT_XML);
        assertThat(output, startsWith("<"));
    }

    /**
     * Der HTML-Output sollte mit &lt;html&gt; anfangen.
     *
     * @throws IOException sollte nicht passieren
     */
    @org.junit.jupiter.api.Test
    public void testWriteInternalHTML() throws IOException {
        String output = convertEmptyDatenpaketFor(MediaType.TEXT_HTML);
        assertThat(output, containsString("<html"));
    }

    /**
     * Hier sollte der Output im JSON-Format sein.
     *
     * @throws IOException sollte nicht passieren
     */
    @org.junit.jupiter.api.Test
    public void testWriteInternalJSON() throws IOException {
        String output = convertEmptyDatenpaketFor(MediaType.APPLICATION_JSON);
        assertThat(output, startsWith("{"));
    }

    /**
     * Hier testen wir den CSV-Export.
     *
     * @throws IOException sollte nicht passieren
     */
    @org.junit.jupiter.api.Test
    public void testWriteInternalCSV() throws IOException {
        String output = convertEmptyDatenpaketFor(AppConfig.MEDIA_TYPE_TEXT_CSV);
        assertThat(output, containsString(";"));
    }

    private static String convertEmptyDatenpaketFor(MediaType mediaType) throws IOException {
        DatenpaketHttpMessageConverter converter = new DatenpaketHttpMessageConverter(mediaType);
        return convertFor(converter, new Datenpaket("Empty"));
    }

    /**
     * Der Converter wird als Singleton verwendet. Formatter duerfen deshalb
     * keinen Zustand zwischen zwei Requests teilen.
     *
     * @throws IOException sollte nicht passieren
     */
    @org.junit.jupiter.api.Test
    public void testFormatterStateIsNotShared() throws IOException {
        DatenpaketHttpMessageConverter converter = new DatenpaketHttpMessageConverter(MediaType.TEXT_HTML);
        String first = convertFor(converter, new Datenpaket("One"));
        String second = convertFor(converter, new Datenpaket("Two"));
        assertThat(first, containsString("One"));
        assertThat(second, containsString("Two"));
        assertThat(second, not(containsString("One")));
    }

    private static String convertFor(DatenpaketHttpMessageConverter converter, Datenpaket datenpaket)
            throws IOException {
        MockHttpOutputMessage outputMessage = new MockHttpOutputMessage();
        converter.writeInternal(datenpaket, outputMessage);
        String output = outputMessage.getBodyAsString(StandardCharsets.ISO_8859_1);
        LOG.info("output = \"{}\"", StringUtils.abbreviate(output, 40));
        return output;
    }

    /**
     * Parallele Requests duerfen ihre Ausgaben nicht vermischen.
     *
     * @throws Exception sollte nicht passieren
     */
    @org.junit.jupiter.api.Test
    public void testConcurrentWritesAreIsolated() throws Exception {
        DatenpaketHttpMessageConverter converter = new DatenpaketHttpMessageConverter(MediaType.TEXT_HTML);
        int requests = 4;
        ExecutorService executor = Executors.newFixedThreadPool(requests);
        try {
            List<Future<String>> outputs = new ArrayList<>();
            for (int i = 0; i < requests; i++) {
                String vuNummer = "VU" + i;
                outputs.add(executor.submit(() -> convertFor(converter, new Datenpaket(vuNummer))));
            }
            for (int i = 0; i < requests; i++) {
                String output = outputs.get(i).get(30, TimeUnit.SECONDS);
                assertThat(output, containsString("VU" + i));
                for (int j = 0; j < requests; j++) {
                    if (j != i) {
                        assertThat(output, not(containsString("VU" + j)));
                    }
                }
            }
        } finally {
            executor.shutdownNow();
        }
    }

}
