/*
 * Copyright (c) 2026 by Oliver Boehm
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
 */
package gdv.xport.util;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * Prueft URIs, bevor sie von einem {@link URLReader} gelesen werden.
 * <p>
 * Fuer nicht vertrauenswuerdige Eingaben (z. B. aus einer Web-API) sollte
 * {@link #PUBLIC_HTTP} verwendet werden. Diese Policy erlaubt nur
 * {@code http}- und {@code https}-URIs und lehnt Ziele ab, die auf lokale,
 * private oder reservierte Adressbereiche aufloesen. Damit werden Zugriffe auf
 * lokale Dateien ({@code file:}) und SSRF-Angriffe auf interne Netze bzw.
 * Cloud-Metadaten verhindert.
 * </p>
 *
 * @author oboehm
 * @since 7.4
 */
public final class UriPolicy {

    private static final Logger LOG = LogManager.getLogger(UriPolicy.class);

    /**
     * Erlaubt nur {@code http} und {@code https} zu oeffentlichen Adressen.
     * Fuer nicht vertrauenswuerdige URIs aus dem Web gedacht.
     */
    public static final UriPolicy PUBLIC_HTTP = new UriPolicy(true, true);

    /**
     * Erlaubt alle Schemata (inkl. {@code file}) und alle Ziele. Nur fuer
     * vertrauenswuerdige Eingaben oder lokale Dateien verwenden.
     */
    public static final UriPolicy PERMISSIVE = new UriPolicy(false, false);

    private static final Set<String> HTTP_SCHEMES = Set.of("http", "https");

    private final boolean restrictToHttp;
    private final boolean requirePublicAddress;

    private UriPolicy(final boolean restrictToHttp, final boolean requirePublicAddress) {
        this.restrictToHttp = restrictToHttp;
        this.requirePublicAddress = requirePublicAddress;
    }

    /**
     * Erzeugt eine Policy, die nur HTTP(S)-URIs zu oeffentlichen Adressen
     * erlaubt, aber zusaetzlich optionale Host-Regeln beruecksichtigt.
     *
     * @param requirePublicAddress falls {@code true}, werden lokale/private
     *                             Adressen abgelehnt
     * @return neue Policy (immer HTTP(S)-only)
     */
    public static UriPolicy httpOnly(final boolean requirePublicAddress) {
        return new UriPolicy(true, requirePublicAddress);
    }

    /**
     * Prueft die uebergebene URI.
     *
     * @param uri zu pruefende URI
     * @throws IllegalArgumentException falls die URI nach dieser Policy nicht
     *                                  erlaubt ist
     */
    public void check(final URI uri) {
        Objects.requireNonNull(uri, "uri must not be null");
        checkScheme(uri);
        if (requirePublicAddress) {
            checkAddress(uri);
        }
    }

    private void checkScheme(final URI uri) {
        String scheme = uri.getScheme();
        if (scheme == null || scheme.isBlank()) {
            throw new IllegalArgumentException("URI has no scheme");
        }
        if (restrictToHttp && !HTTP_SCHEMES.contains(scheme.toLowerCase(Locale.ROOT))) {
            throw new IllegalArgumentException("URI scheme '" + scheme + "' is not allowed");
        }
    }

    private static void checkAddress(final URI uri) {
        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            throw new IllegalArgumentException("URI has no host");
        }
        InetAddress[] addresses;
        try {
            addresses = InetAddress.getAllByName(host);
        } catch (UnknownHostException ex) {
            throw new IllegalArgumentException("Cannot resolve host '" + host + "'", ex);
        }
        for (InetAddress address : addresses) {
            if (!isPublicAddress(address)) {
                LOG.warn("Rejected URI '{}' because host '{}' resolves to non-public address {}.",
                        uri, host, address.getHostAddress());
                throw new IllegalArgumentException("URI target is not a public address");
            }
        }
    }

    /**
     * Prueft, ob die uebergebene Adresse oeffentlich ist. Loopback-, private,
     * link-locale, Multicast-, CGNAT- und reservierte Bereiche gelten als
     * nicht oeffentlich.
     *
     * @param address zu pruefende Adresse
     * @return {@code true}, wenn die Adresse oeffentlich ist
     */
    static boolean isPublicAddress(final InetAddress address) {
        if (address.isAnyLocalAddress() || address.isLoopbackAddress() || address.isLinkLocalAddress()
                || address.isSiteLocalAddress() || address.isMulticastAddress()) {
            return false;
        }
        byte[] bytes = address.getAddress();
        if (bytes.length == 4) {
            return isPublicIPv4(bytes, 0);
        }
        if (bytes.length == 16) {
            int first = bytes[0] & 0xff;
            // IPv4-mapped (::ffff:a.b.c.d) oder IPv4-compatible (::a.b.c.d)
            if (isIPv4MappedOrCompatible(bytes)) {
                return isPublicIPv4(bytes, 12);
            }
            // fc00::/7 (Unique Local Addresses)
            return (first & 0xfe) != 0xfc;
        }
        return false;
    }

    private static boolean isIPv4MappedOrCompatible(final byte[] bytes) {
        for (int i = 0; i < 10; i++) {
            if (bytes[i] != 0) {
                return false;
            }
        }
        boolean mapped = (bytes[10] & 0xff) == 0xff && (bytes[11] & 0xff) == 0xff;
        boolean compatible = bytes[10] == 0 && bytes[11] == 0;
        return mapped || compatible;
    }

    private static boolean isPublicIPv4(final byte[] bytes, final int offset) {
        int b0 = bytes[offset] & 0xff;
        int b1 = bytes[offset + 1] & 0xff;
        int b2 = bytes[offset + 2] & 0xff;
        if (b0 == 0 || b0 == 255) {
            return false;
        }
        // 100.64.0.0/10 (Carrier-Grade NAT)
        if (b0 == 100 && b1 >= 64 && b1 <= 127) {
            return false;
        }
        // 192.0.0.0/24 (IETF Protocol Assignments)
        if (b0 == 192 && b1 == 0 && b2 == 0) {
            return false;
        }
        // 198.18.0.0/15 (Benchmarking)
        if (b0 == 198 && (b1 == 18 || b1 == 19)) {
            return false;
        }
        // 224.0.0.0/4 (Multicast) und 240.0.0.0/4 (reserviert)
        return b0 < 224;
    }

}
