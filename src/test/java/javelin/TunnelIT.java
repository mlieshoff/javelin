package javelin;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocket;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import static java.nio.charset.StandardCharsets.US_ASCII;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Timeout(15)
class TunnelIT {
    private static final String ESTABLISHED = "HTTP/1.1 200 Connection Established\r\n\r\n";

    @Test
    void relaysBinaryTrafficBothWaysAndCapturesOnlyConnectionMetadata() throws Exception {
        var entries = new ArrayBlockingQueue<Exchange>(1);
        try (var origin = listener(); var proxy = new LocalProxy(entries::add)) {
            String destination = "127.0.0.1:" + origin.getLocalPort();
            try (var browser = connect(proxy.port(), destination); var server = origin.accept()) {
                server.setSoTimeout(4000);
                byte[] payload = new byte[256 * 1024];
                for (int i = 0; i < payload.length; i++) {
                    payload[i] = (byte) i;
                }

                browser.getOutputStream().write(payload);
                assertArrayEquals(payload, server.getInputStream().readNBytes(payload.length));
                server.getOutputStream().write(payload);
                assertArrayEquals(payload, browser.getInputStream().readNBytes(payload.length));
                assertTrue(entries.isEmpty());
            }
            Exchange entry = entries.poll(4, TimeUnit.SECONDS);

            assertEquals("CONNECT", entry.method());
            assertEquals(destination, entry.url());
            assertEquals(200, entry.status());
            assertTrue(entry.milliseconds() > 0);
            assertEquals("", entry.requestHeaders());
            assertEquals("", entry.responseHeaders());
        }
    }

    @Test
    void passesTlsClientHelloAndClosesBothEndpointsOnStop() throws Exception {
        try (var origin = listener(); var proxy = new LocalProxy(entry -> {});
             var browser = connect(proxy.port(), "127.0.0.1:" + origin.getLocalPort());
             var server = origin.accept()) {
            server.setSoTimeout(4000);
            var factory = SSLContext.getDefault().getSocketFactory();
            try (var tls = (SSLSocket) factory.createSocket(browser, "example.test", 443, false)) {
                var handshake = Thread.startVirtualThread(() -> {
                    try {
                        tls.startHandshake();
                    } catch (IOException expectedOnStop) {
                        // This fixture reads the ClientHello and never sends a certificate.
                    }
                });
                byte[] header = server.getInputStream().readNBytes(6);
                assertEquals(22, header[0]);
                assertEquals(1, header[5]);

                proxy.close();
                proxy.awaitTermination();
                handshake.join(4000);
                assertFalse(handshake.isAlive());
                server.getInputStream().readAllBytes();
                assertEquals(-1, browser.getInputStream().read());
            }
        }
    }

    @Test
    void closesBrowserConnectionAfterOriginSendsLastBytes() throws Exception {
        try (var origin = listener(); var proxy = new LocalProxy(entry -> {});
             var browser = connect(proxy.port(), "127.0.0.1:" + origin.getLocalPort())) {
            byte[] finalRecord = {21, 3, 3, 0, 2, 1, 0};
            try (var server = origin.accept()) {
                server.getOutputStream().write(finalRecord);
            }

            assertArrayEquals(finalRecord, browser.getInputStream().readAllBytes());
        }
    }

    @Test
    void rejectsUnreachableDestinationBeforeAcknowledgingTunnel() throws Exception {
        try (var proxy = new LocalProxy(entry -> {})) {
            int port;
            try (var origin = listener()) {
                port = origin.getLocalPort();
            }

            String response = LocalProxyIT.send(proxy.port(), request("127.0.0.1:" + port));

            assertTrue(response.startsWith("HTTP/1.1 502"));
        }
    }

    private static ServerSocket listener() throws IOException {
        var server = new ServerSocket();
        server.bind(new InetSocketAddress("127.0.0.1", 0));
        server.setSoTimeout(4000);
        return server;
    }

    private static Socket connect(int port, String target) throws IOException {
        Socket browser = new Socket("127.0.0.1", port);
        browser.setSoTimeout(4000);
        browser.getOutputStream().write(request(target).getBytes(US_ASCII));
        assertEquals(ESTABLISHED, new String(browser.getInputStream().readNBytes(ESTABLISHED.length()), US_ASCII));
        return browser;
    }

    private static String request(String target) {
        return "CONNECT " + target + " HTTP/1.1\r\nHost: " + target + "\r\nProxy-Connection: keep-alive\r\n\r\n";
    }
}
