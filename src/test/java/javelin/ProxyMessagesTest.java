package javelin;

import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ProxyMessagesTest {
    @Test
    void acceptsOnlyAbsolutePlainHttpTargets() {
        for (String invalid : List.of("/", "https://example.test", "http://example.test:0",
                "http://example.test:65536", "http://sample@example.test", "http://example.test/#part")) {
            assertThrows(IllegalArgumentException.class, () -> ProxyMessages.target(invalid));
        }

        assertEquals("example.test", ProxyMessages.target("http://example.test?q=test").getHost());
    }
}
