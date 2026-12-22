/*
 * Copyright (c) 2017 by Oli B.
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
 * (c)reated 13.02.2017 by Oli B. (ob@aosd.de)
 */

package gdv.xport.srv;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestClient;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.text.IsEmptyString.emptyOrNullString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;


/**
 * Integrtations-Tests fuer die gesamte Anwendung, die ueber
 * {@link XPortApplication} gestartet wird. Integrations-Test deswegen,
 * weil hier zum Testen Spring-Boot hochgefahren wird und der Test
 * dementsprechend laenger dauert.
 *
 * @author oboehm
 */
@SpringBootTest(classes = XPortApplication.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
public class XPortApplicationIT {

    private static final Logger LOG = LogManager.getLogger(XPortApplicationIT.class);

    @Autowired
    private Environment env;

    @Autowired
    private XPortApplication application;

    @LocalServerPort
    private int port;

    private RestClient client;

    @BeforeEach
    public void setUpClient() {
        client = RestClient.builder()
                .baseUrl("http://localhost:" + port)
                .defaultStatusHandler(HttpStatusCode::isError, (request, response) -> { })
                .build();
    }

    /**
     * Hier ueberpruefen wir die Spring-Konfiguration aus 'application.yml'.
     */
	@Test
    public void testApplicationConfig() {
        String applName = env.getProperty("spring.application.name");
        LOG.info("applName = \"{}\".", applName);
        assertThat(applName, not(emptyOrNullString()));
    }

    /**
     * Der Health-Endpoint des Actuators muss erreichbar sein.
     */
    @Test
    public void testHealth() {
        ResponseEntity<String> response = client.get()
                .uri("/actuator/health")
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .toEntity(String.class);
        LOG.info("health = \"{}\"", response.getBody());
        assertEquals(200, response.getStatusCode().value());
        assertNotNull(response.getBody());
    }

    /**
     * Weitere Actuator-Endpunkte und die OpenAPI-Dokumentation duerfen
     * standardmaessig nicht exponiert sein.
     */
    @Test
    public void testExposureIsRestricted() {
        ResponseEntity<String> info = client.get()
                .uri("/actuator/info")
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .toEntity(String.class);
        assertEquals(404, info.getStatusCode().value());
        ResponseEntity<String> apiDocs = client.get()
                .uri("/v3/api-docs")
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .toEntity(String.class);
        assertEquals(404, apiDocs.getStatusCode().value());
    }

    /**
     * Wenn die Datenpaket-Resource aufgerufen wird, sollte kein Response-Code 500
     * zurueckkommen.
     */
    @Test
    public void testDatenpaketError() {
        ResponseEntity<String> response = client.post()
                .uri("/api/v1/Datenpaket.json")
                .contentType(MediaType.TEXT_PLAIN)
                .body("xxxx")
                .retrieve()
                .toEntity(String.class);
        assertThat(response.getStatusCode().value(), not(500));
        assertEquals(400, response.getStatusCode().value());
        LOG.info("response = '{}'", response.getBody());
    }

}
