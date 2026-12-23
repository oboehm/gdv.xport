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
 * (c)reated 21.02.2017 by oliver (ob@oasd.de)
 */

package gdv.xport.srv.service;

import gdv.xport.Datenpaket;
import gdv.xport.srv.web.ErrorModel;
import gdv.xport.util.*;
import net.sf.oval.ConstraintViolation;
import net.sf.oval.context.IterableElementContext;
import net.sf.oval.context.MapKeyContext;
import net.sf.oval.context.MapValueContext;
import net.sf.oval.context.OValContext;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.springframework.context.annotation.Description;
import org.springframework.stereotype.Service;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.ui.Model;
import org.springframework.util.MimeType;

import java.io.IOException;
import java.io.StringWriter;
import java.io.Writer;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;

/**
 * Die Implementierung der Service-Klasse fuer das {@link gdv.xport.Datenpaket}.
 *
 * @author oboehm
 * @since 3.0.0 (21.02.2017)
 */
@Service
@Description("Default-Implementierung des Datenpaket-Services")
public final class DefaultDatenpaketService implements DatenpaketService {

    private static final Logger LOG = LogManager.getLogger(DefaultDatenpaketService.class);

    /**
     * Validiert die uebergebene URI.
     *
     * @param uri z.B. http://www.gdv-online.de/vuvm/musterdatei_bestand/musterdatei_041222.txt
     * @return List mit Constraint-Verletzungen
     */
    @Override
    public List<Model> validate(URI uri) {
        Datenpaket datenpaket = new Datenpaket();
        try {
            datenpaket.importFrom(uri);
            return validate(datenpaket);
        } catch (IOException | IllegalArgumentException ex) {
            LOG.warn("Cannot validate '{}':", uri, ex);
            return ErrorModel.asModelList(ex);
        }
    }

    /**
     * Validiert die eingelesenen Datenpakete.
     *
     * @param text Text, der ueber die Leitung reinkommt.
     * @return the response entity
     */
    @Override
    public List<Model> validate(String text) {
        Datenpaket datenpaket = new Datenpaket();
        try {
            datenpaket.importFrom(text);
            return validate(datenpaket);
        } catch (IOException ioe) {
            LOG.warn("Cannot validate the given input:", ioe);
            return ErrorModel.asModelList(ioe);
        }
    }

    /**
     * Holt sich das Datenpaket von der angegebenen URI und formattiert das
     * Datenpaket anhand des uebergebenen Formatters.
     *
     * @param uri z.B. http://www.gdv-online.de/vuvm/musterdatei_bestand/musterdatei_041222.txt
     * @param mimeType gewuenschte Formatierung
     * @return string formatiertes Datenpaket
     * @throws IOException kann beim Lesen der URI auftreten
     */
    @Override
    public String format(URI uri, MimeType mimeType) throws IOException {
        Datenpaket datenpaket = new Datenpaket();
        datenpaket.importFrom(uri);
        return format(datenpaket, mimeType);
    }

    /**
     * Holt sich das Datenpaket, das als Text im GDV-Format uebergeben wird
     * und formattiert das Datenpaket anhand des uebergebenen Formatters.
     *
     * @param text Text, der ueber die Leitung reinkommt.
     * @param mimeType gewuenschte Formatierung
     * @return string formatiertes Datenpaket
     */
    @Override
    public String format(String text, MimeType mimeType) {
        Datenpaket datenpaket = importDatenpaket(text);
        try {
            return format(datenpaket, mimeType);
        } catch (IOException ioe) {
            throw new IllegalArgumentException("cannot format the given input", ioe);
        }
    }

    @Override
    public Datenpaket importDatenpaket(String text) {
        Datenpaket datenpaket = new Datenpaket();
        try {
            datenpaket.importFrom(text);
            return datenpaket;
        } catch (IOException ioe) {
            throw new IllegalArgumentException("the given input is not a valid GDV data package", ioe);
        }
    }

    private static String format(Datenpaket datenpaket, MimeType mimeType) throws IOException {
        StringWriter swriter = new StringWriter();
        try (swriter) {
            AbstractFormatter formatter = getFormatterFor(mimeType, swriter);
            formatter.write(datenpaket);
        }
        return swriter.toString();
    }

    private static AbstractFormatter getFormatterFor(MimeType mimeType, Writer writer) {
        String type = mimeType.getSubtype().toLowerCase();
        return switch (type) {
            case "html" -> new HtmlFormatter(writer);
            case "plain" -> new NullFormatter(writer);
            case "xml" -> new XmlFormatter(writer);
            case "csv", "comma-separated-values" -> new CsvFormatter(writer);
            case "json" -> new JsonFormatter(writer);
            default -> throw new UnsupportedOperationException("mime-type '" + mimeType + "' is not (yet) supported");
        };
    }

    private static List<Model> validate(Datenpaket datenpaket) {
        List<ConstraintViolation> violations = datenpaket.validate();
        return toModelList(violations);
    }

    private static List<Model> toModelList(List<ConstraintViolation> violations) {
        List<Model> models = new ArrayList<>();
        for (ConstraintViolation cv : violations) {
            Model m = new ExtendedModelMap();
            m.addAttribute("context", getContext(cv).getCompileTimeType());
            m.addAttribute("invalidValue", cv.getInvalidValue());
            m.addAttribute("message", cv.getMessage());
            m.addAttribute("validatedObject", cv.getValidatedObject().toString());
            m.addAttribute("causes", cv.getContextPath());
            models.add(m);
        }
        return models;
    }

    private static OValContext getContext(ConstraintViolation cv) {
        List<OValContext> contextPath = cv.getContextPath();
        for (int i = contextPath.size() - 1; i >= 0; i--) {
            OValContext context = contextPath.get(i);
            if (!(context instanceof IterableElementContext || context instanceof MapKeyContext
                    || context instanceof MapValueContext)) {
                return context;
            }
        }
        return null;
    }

}
