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

import org.junit.jupiter.api.Test;

import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Unit-Tests fuer {@link UriPolicy}.
 *
 * @author oboehm
 */
public final class UriPolicyTest {

    @Test
    public void testRejectNonHttpSchemes() {
        UriPolicy policy = UriPolicy.PUBLIC_HTTP;
        assertThrows(IllegalArgumentException.class, () -> policy.check(URI.create("file:///etc/passwd")));
        assertThrows(IllegalArgumentException.class, () -> policy.check(URI.create("ftp://example.com/file")));
        assertThrows(IllegalArgumentException.class, () -> policy.check(URI.create("jar:file:/tmp/test.jar!/x")));
    }

    @Test
    public void testRejectRelativeUri() {
        assertThrows(IllegalArgumentException.class, () -> UriPolicy.PUBLIC_HTTP.check(URI.create("/etc/passwd")));
    }

    @Test
    public void testRejectPrivateAndLocalAddresses() {
        UriPolicy policy = UriPolicy.PUBLIC_HTTP;
        String[] blocked = {
                "http://127.0.0.1/", "http://10.1.2.3/", "http://172.16.0.1/", "http://192.168.1.1/",
                "http://169.254.169.254/latest/meta-data/", "http://100.64.0.1/", "http://198.18.0.1/",
                "http://192.0.0.1/", "http://0.0.0.0/", "http://224.0.0.1/", "http://255.255.255.255/",
                "http://[::1]/", "http://[fc00::1]/", "http://[fe80::1]/", "http://[::ffff:127.0.0.1]/"
        };
        for (String uri : blocked) {
            assertThrows(IllegalArgumentException.class, () -> policy.check(URI.create(uri)), uri);
        }
    }

    @Test
    public void testAllowPublicAddresses() {
        UriPolicy policy = UriPolicy.PUBLIC_HTTP;
        assertDoesNotThrow(() -> policy.check(URI.create("http://8.8.8.8/")));
        assertDoesNotThrow(() -> policy.check(URI.create("https://1.1.1.1/")));
        assertDoesNotThrow(() -> policy.check(URI.create("http://[2001:4860:4860::8888]/")));
    }

    @Test
    public void testPermissivePolicyAllowsFiles() {
        assertDoesNotThrow(() -> UriPolicy.PERMISSIVE.check(URI.create("file:///etc/passwd")));
    }

    @Test
    public void testIsPublicAddress() throws UnknownHostException {
        assertTrue(UriPolicy.isPublicAddress(InetAddress.getByName("8.8.8.8")));
        assertFalse(UriPolicy.isPublicAddress(InetAddress.getByName("127.0.0.1")));
        assertFalse(UriPolicy.isPublicAddress(InetAddress.getByName("192.168.0.1")));
        assertFalse(UriPolicy.isPublicAddress(InetAddress.getByName("fc00::1")));
    }

}
