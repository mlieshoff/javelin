package javelin;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.time.Duration;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import static java.nio.charset.StandardCharsets.US_ASCII;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Timeout(10)
class LocalProxyIT {
    @Test
    void forwardsBodiesAndCapturesOnlyMetadata() throws Exception {
        var received = new AtomicReference<String>();
        var exchanges = new ArrayBlockingQueue<Exchange>(1);
        var origin = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        origin.createContext("/", request -> {
            try (request) {
                var headers = request.getRequestHeaders();
                received.set(request.getRequestURI() + " " + headers.getFirst("Authorization") + " "
                        + headers.getFirst("Proxy-Authorization") + " " + headers.getFirst("X-Hop") + " "
                        + new String(request.getRequestBody().readAllBytes(), US_ASCII));
                request.getResponseHeaders().add("Set-Cookie", "demo=two");
                request.sendResponseHeaders(201, 4);
                request.getResponseBody().write("done".getBytes(US_ASCII));
            }
        });
        origin.start();
        try (var proxy = new LocalProxy(exchanges::add)) {
            String url = "http://127.0.0.1:" + origin.getAddress().getPort() + "/test?q=a%20b";
            String response = send(proxy.port(), "POST " + url + " HTTP/1.1\r\nHost: example.test\r\n"
                    + "Authorization: example\r\nProxy-Authorization: sample\r\nConnection: X-Hop\r\n"
                    + "X-Hop: remove\r\nContent-Length: 4\r\n\r\ndata");
            Exchange entry = exchanges.poll(2, TimeUnit.SECONDS);

            assertEquals("/test?q=a%20b example null null data", received.get());
            assertTrue(response.startsWith("HTTP/1.1 201"));
            assertTrue(response.endsWith("done"));
            assertEquals("POST", entry.method());
            assertEquals(url, entry.url());
            assertEquals(201, entry.status());
            assertTrue(entry.milliseconds() >= 0);
            assertTrue(entry.requestHeaders().contains("Authorization: example"));
            assertTrue(entry.responseHeaders().contains("demo=two"));
            assertFalse(entry.requestHeaders().contains("data"));
            assertFalse(entry.responseHeaders().contains("done"));
        } finally {
            origin.stop(0);
        }
    }

    @Test
    void rejectsTunnelsInvalidTargetsAndSelfForwarding() throws Exception {
        try (var proxy = new LocalProxy(entry -> {})) {
            String end = " HTTP/1.1\r\nHost: example.test\r\n\r\n";

            assertTrue(send(proxy.port(), "CONNECT example.test:443" + end).startsWith("HTTP/1.1 501"));
            assertTrue(send(proxy.port(), "GET /" + end).startsWith("HTTP/1.1 400"));
            assertTrue(send(proxy.port(), "GET http://127.0.0.1:" + proxy.port() + end).startsWith("HTTP/1.1 502"));
            assertTrue(send(proxy.port(), "POST http://127.0.0.1/ HTTP/1.1\r\nHost: localhost\r\n"
                    + "Content-Length: 3000000\r\n\r\n").startsWith("HTTP/1.1 413"));
        }
    }

    @Test
    void expiresIdleClientsAndClosesListener() throws Exception {
        var proxy = new LocalProxy(entry -> {}, Duration.ofMillis(300));
        try (proxy) {
            assertTrue(send(proxy.port(), "").startsWith("HTTP/1.1 408"));
        }
        proxy.awaitTermination();

        assertThrows(IOException.class, () -> send(proxy.port(), ""));
    }

    @Test
    void timesOutWhenOriginNeverResponds() throws Exception {
        try (var origin = new ServerSocket();
             var proxy = new LocalProxy(entry -> {}, Duration.ofMillis(600))) {
            origin.bind(new InetSocketAddress("127.0.0.1", 0));

            String result = send(proxy.port(), "GET http://127.0.0.1:" + origin.getLocalPort()
                    + "/ HTTP/1.1\r\nHost: localhost\r\n\r\n");

            assertTrue(result.startsWith("HTTP/1.1 504"));
        }
    }

    static String send(int port, String request) throws IOException {
        try (var socket = new Socket("127.0.0.1", port)) {
            socket.setSoTimeout(4000);
            socket.getOutputStream().write(request.getBytes(US_ASCII));
            return new String(socket.getInputStream().readAllBytes(), US_ASCII);
        }
    }
}
