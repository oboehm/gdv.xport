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
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express orimplied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 * (c)reated 16.02.17 by oliver (ob@oasd.de)
 */
package gdv.xport.srv.web;

import gdv.xport.Datenpaket;
import gdv.xport.config.Config;
import org.apache.commons.io.FilenameUtils;
import org.apache.commons.lang3.ArrayUtils;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import java.io.IOException;
import java.io.StringWriter;

import static gdv.xport.srv.config.AppConfig.TEXT_CSV;
import static org.hamcrest.CoreMatchers.notNullValue;
import static org.hamcrest.CoreMatchers.startsWith;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.emptyString;
import static org.hamcrest.core.IsEqual.equalTo;
import static org.hamcrest.core.IsNot.not;
import static org.hamcrest.core.StringContains.containsString;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * Integrationstests fuer den {@link DatenpaketController}.
 *
 * @author <a href="ob@aosd.de">oliver</a>
 */
public final class DatenpaketControllerIT extends AbstractControllerIT {

    private static final Logger LOG = LogManager.getLogger(DatenpaketControllerIT.class);

    /**
     * Hier testen wir, ob wir mit dem Musterdatensatz eine leere Liste von
     * Violations zurueckbekommen. Aus folgenden Gruenden kann dieser Test
     * fehlschlagen:
     * <ul>
     *     <li>keine Internetverbindung,</li>
     *     <li>die verwendete URI ist nicht (mehr) erreichbar,</li>
     *     <li>Programmierfehler.</li>
     * </ul>
     *
     * @throws Exception im Fehlerfall
     */
    @Test
    public void testValidateURI() throws Exception {
        String response = getResponseStringFor(
                "/api/v1/Abweichungen?uri=http://www.gdv-online.de/vuvm/musterdatei_bestand/musterdatei_041222.txt",
                MediaType.APPLICATION_JSON);
        assertThat(response, equalTo("[]"));
    }

    /**
     * Hier testen wir ein leeres Dummy-Datenpaket, bei dem die VU-Nummer nicht
     * gesetzt ist. Dies sollte zu einem Validierungs-Fehler fuehren.
     *
     * @throws Exception im Fehlerfall
     */
    @Test
    public void testValidatePost() throws Exception {
        String response = callRestWithDummyDatenpaket("/api/v1/Abweichungen", MediaType.APPLICATION_JSON);
        assertThat(response, containsString("VU-Nummer is not set"));
    }

    /**
     * Hier schicken wir ein leeres Dummy-Paket und erwarten als Antwort das
     * Datenpaket wieder zurueck.
     *
     * @throws Exception im Fehlerfall
     */
    @Test
    public void testFormat() throws Exception {
        String response = callRestWithDummyDatenpaket("/api/v1/Datenpaket");
        assertThat(response, not(emptyString()));
    }

    /**
     * Hier testen wir die HTML-Formatierung.
     *
     * @throws Exception im Fehlerfall
     */
    @Test
    public void testDatenpaketAsHtml() throws Exception {
        String response = callRestWithDummyDatenpaket("/api/v1/Datenpaket.html", MediaType.TEXT_HTML);
        assertThat(response, containsString("<html"));
    }

    @Test
    public void testDatenpaketV2() throws Exception {
        String response = callRestWithDummyDatenpaket("/api/v2/Datenpaket", MediaType.TEXT_HTML);
        assertThat(response, containsString("<html"));
    }

    /**
     * Hier schicken wir eine URI und erwarten als Antwort CSV-Datei. Aus
     * folgenden Gruenden kann dieser Tes fehlschlagen:
     * <ul>
     *     <li>keine Internetverbindung,</li>
     *     <li>die verwendete URI ist nicht (mehr) erreichbar,</li>
     *     <li>Programmierfehler.</li>
     * </ul>
     *
     * @throws Exception im Fehlerfall
     */
    @Test
    public void testDatenpaketFromURI() throws Exception {
        String response = getResponseStringFor(
                "/api/v1/Datenpaket.csv?uri=http://www.gdv-online.de/vuvm/musterdatei_bestand/musterdatei_041222.txt");
        assertThat(response, containsString(";"));
    }

    /**
     * Hier testen wir, ob die Fehlermeldung im bevorzugten Format (JSON)
     * zurueckgegeben wird.
     *
     * @throws Exception im Fehlerfall
     */
    @Test
    public void testErrorDetailAsJSON() throws Exception {
        checkMalformedURL("json");
    }

    /**
     * Fuer die XML-Serialisierung muessen die entsprechenden XML-Bibliotheken
     * eingebunden sein. Falls dies nicht der Fall ist, kommt eine
     * "ClassNotFoundException: com.fasterxml.jackson.dataformat.xml.XmlMapper"
     * oder eine HttpMediaTypeNotAcceptableException.
     *
     * @throws Exception im Fehlerfall
     */
    @Test
    public void testErrorDetailAsXML() throws Exception {
        checkMalformedURL("xml");
    }

    /**
     * Test, ob ErorDetail auch als HTML geliefert wird.
     *
     * @throws Exception im Fehlerfall
     */
    @Test
    public void testErrorDetailAsHTML() throws Exception {
        checkMalformedURL("html");
    }

    /**
     * HTML-Sonderzeichen in der Fehlermeldung duerfen nicht unescaped
     * zurueckgeliefert werden (Schutz vor XSS).
     *
     * @throws Exception im Fehlerfall
     */
    @Test
    public void testErrorDetailAsHTMLShouldEscapeScriptInput() throws Exception {
        MvcResult result = mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/Datenpaket")
                        .param("uri", "<script>alert(1)</script>")
                        .accept(MediaType.TEXT_HTML))
                .andReturn();
        assertThat(result.getResponse().getStatus(), Matchers.is(HttpStatus.BAD_REQUEST.value()));
        assertThat(result.getResponse().getContentType(), Matchers.is("text/html;charset=UTF-8"));
        assertThat(result.getResponse().getHeader("X-Content-Type-Options"), Matchers.is("nosniff"));
        assertThat(result.getResponse().getContentAsString(), not(containsString("<script>")));
    }

    private void checkMalformedURL(String format) throws Exception {
        String response =
                getResponseStringFor("/api/v1/Datenpaket." + format + "?uri=xxx:gibts.net");
        assertNotNull(response);
        assertThat(response.toLowerCase(), containsString("bad"));
        assertThat(response, not(containsString("500")));
    }

    /**
     * Lokale Dateien duerfen ueber die Web-API nicht gelesen werden.
     *
     * @throws Exception im Fehlerfall
     */
    @Test
    public void testRejectFileUri() throws Exception {
        MvcResult result = mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/Datenpaket")
                        .param("uri", "file:///etc/passwd"))
                .andReturn();
        assertThat(result.getResponse().getStatus(), Matchers.is(HttpStatus.BAD_REQUEST.value()));
        assertThat(result.getResponse().getContentAsString(), not(containsString("root:")));
    }

    /**
     * Adressen im lokalen Netz duerfen ueber die Web-API nicht erreichbar sein
     * (Schutz vor SSRF).
     *
     * @throws Exception im Fehlerfall
     */
    @Test
    public void testRejectPrivateAddress() throws Exception {
        MvcResult result = mockMvc.perform(MockMvcRequestBuilders.get("/api/v1/Datenpaket")
                        .param("uri", "http://127.0.0.1:2517/"))
                .andReturn();
        assertThat(result.getResponse().getStatus(), Matchers.is(HttpStatus.BAD_REQUEST.value()));
    }

    /**
     * Zu grosse Request-Bodies werden mit 413 abgelehnt.
     *
     * @throws Exception im Fehlerfall
     */
    @Test
    public void testRejectOversizedRequestBody() throws Exception {
        byte[] body = new byte[DatenpaketController.MAX_REQUEST_BODY_SIZE + 1];
        MvcResult result = mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/Datenpaket")
                        .contentType(MediaType.TEXT_PLAIN)
                        .content(body))
                .andReturn();
        assertThat(result.getResponse().getStatus(), Matchers.is(HttpStatus.CONTENT_TOO_LARGE.value()));
    }

    /**
     * Hier testen wir den Exceptionhandler direkt. Im Gegensatz zur vorigen
     * Version dieser Testmethode testen wir nicht mehr das zurueckgegebene
     * Format (JSON), sondern das zurueckgegebenen Objekt. Trotzdem setzen
     * wir hier im accept-Header das bevorzugte Format, falls wir den Test
     * nochmal umschreiben wollen. Da hier Wildcards angegeben werden, sollte
     * dabei JSON zurueckgegeben werden.
     */
    @Test
    public void testHandleExceptions() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRequestURI("/testHandleExceptions");
        request.addHeader("accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8");
        IllegalArgumentException cause = new IllegalArgumentException("test accepted");
        DatenpaketController controller = new DatenpaketController();
        ErrorDetail response = controller.handleException(request, cause);
        assertThat(response.getStatus(), Matchers.is(HttpStatus.BAD_REQUEST));
    }

    /**
     * Mit der Endung ".txt" soll der Restservice ein Datenpaket in Textform
     * zurueckliefern.
     *
     * @throws Exception im Fehlerfall
     */
    @Test
    public void testGetDatenpaketAsText() throws Exception {
        checkGetDatenpaketAs(".txt");
    }

    /**
     * Mit der Endung ".xml" soll der Restservice ein Datenpaket als XML
     * zurueckliefern.
     *
     * @throws Exception im Fehlerfall
     */
    @Test
    public void testGetDatenpaketAsXML() throws Exception {
        String response = checkGetDatenpaketAs(".xml");
        assertThat(response, containsString("<"));
    }

    /**
     * Mit der Endung ".csv" soll der Restservice ein Datenpaket als CSV
     * zurueckliefern.
     *
     * @throws Exception sollte nicht passieren
     */
    @Test
    public void testGetDatenpaketAsCSV() throws Exception {
        String response = checkGetDatenpaketAs(".csv");
        assertThat(response, containsString(";"));
    }

    private String checkGetDatenpaketAs(String suffix) throws Exception {
        String response = callRestWithDummyDatenpaket("/api/v1/Datenpaket" + suffix);
        assertThat(response, not(emptyString()));
        assertThat(response, not(containsString("error")));
        return response;
    }

    private String callRestWithDummyDatenpaket(String path, MediaType... mediaTypes) throws Exception {
        String text = createDummyDatenpaketText();
        mediaTypes = addMediaTypeFor(path, mediaTypes);
        //String response = postResponseObjectFor(path, text, String.class, mediaTypes);
        String response = postResponseStringFor(path, text, mediaTypes);
        LOG.info("Response of '{}' is '{}'.", path, response);
        assertThat(response, not(containsString("Internal Server Error")));
        assertThat(response, notNullValue());
        return response;
    }

    private static MediaType[] addMediaTypeFor(String path, MediaType[] mediaTypes) {
        String extension = FilenameUtils.getExtension(path);
        switch (extension.toLowerCase()) {
            case "xml":
                mediaTypes = ArrayUtils.add(mediaTypes, MediaType.TEXT_XML);
                break;
            case "csv":
                mediaTypes = ArrayUtils.add(mediaTypes, MediaType.valueOf(TEXT_CSV));
                break;
        }
        return mediaTypes;
    }

    private static String createDummyDatenpaketText() throws IOException {
        Datenpaket dummy = new Datenpaket(Config.DUMMY_VU_NUMMER);
        StringWriter writer = new StringWriter();
        dummy.export(writer);
        writer.flush();
        writer.close();
        return writer.toString();
    }

    /**
     * Hier setzen wir nur den Accept-Header auf XML, um die Funktionsweise
     * der Content-Negotiation zu testen.
     *
     * @throws Exception sollte nicht passieren
     */
    @Test
    public void testContentNegotiation() throws Exception {
        String response = postResponseStringFor("/api/v1/Datenpaket", createDummyDatenpaketText(), MediaType.TEXT_XML);
        assertThat(response, containsString("<"));
    }

    /**
     * Dies ist der Testfall fuer Issue 48.
     *
     * @throws Exception im Fehlerfall
     */
    @Test
    public void testFormatArgument() throws Exception {
        String response = getResponseStringFor(
                "/api/v1/Datenpaket*?format=JSON&uri=http://www.gdv-online.de/vuvm/musterdatei_bestand/musterdatei_041222.txt");
        String json = response.trim();
        assertThat(json, startsWith("{"));
    }

}
