package javelin;

import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ProxyMessagesTest {
    @Test
    void acceptsOnlyHostAndExplicitPortForTunnels() {
        for (String invalid : List.of("example.test", "example.test:0", "example.test:65536",
                "sample@example.test:443", "example.test:443/path", "example.test:443?q", "example.test:443#x")) {
            assertThrows(IllegalArgumentException.class, () -> ProxyMessages.tunnelTarget(invalid));
        }

        assertEquals("example.test", ProxyMessages.tunnelTarget("example.test:443").getHost());
        assertEquals(8443, ProxyMessages.tunnelTarget("[::1]:8443").getPort());
    }

    @Test
    void acceptsOnlyAbsolutePlainHttpTargets() {
        for (String invalid : List.of("/", "https://example.test", "http://example.test:0",
                "http://example.test:65536", "http://sample@example.test", "http://example.test/#part")) {
            assertThrows(IllegalArgumentException.class, () -> ProxyMessages.target(invalid));
        }

        assertEquals("example.test", ProxyMessages.target("http://example.test?q=test").getHost());
    }
}
