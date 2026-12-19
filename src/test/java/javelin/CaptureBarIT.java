package javelin;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CaptureBarIT {
    private static Stage stage;
    private static Workspace root;

    @BeforeAll
    static void startToolkit() throws Exception {
        Platform.startup(() -> Platform.setImplicitExit(false));
        onFx(() -> {
            stage = new Stage();
            root = new Workspace(WorkspaceSettings.DEFAULTS);
            stage.setScene(new Scene(root, 1160, 720));
            stage.show();
            return null;
        });
    }

    @AfterAll
    static void shutdown() throws Exception {
        onFx(() -> {
            root.shutdown();
            stage.close();
            return null;
        });
        Platform.exit();
    }

    @Test
    void displaysTrafficInItsOwnSessionAndReleasesPortOnStop() throws Exception {
        var origin = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        origin.createContext("/", request -> {
            try (request) {
                request.getResponseHeaders().add("Set-Cookie", "demo=two");
                request.sendResponseHeaders(204, -1);
            }
        });
        origin.start();
        try {
            String address = toggleProxy();
            assertTrue(address.startsWith("127.0.0.1:"));
            int port = Integer.parseInt(address.substring(address.indexOf(':') + 1));
            String url = "http://127.0.0.1:" + origin.getAddress().getPort() + "/?q=sample";
            CountDownLatch displayed = new CountDownLatch(1);
            onFx(() -> {
                table().getItems().addListener((javafx.beans.InvalidationListener) items -> displayed.countDown());
                return null;
            });

            String result = LocalProxyIT.send(port, "GET " + url + " HTTP/1.1\r\nHost: localhost\r\n"
                    + "Cookie: demo=one\r\n\r\n");

            assertTrue(result.startsWith("HTTP/1.1 204"));
            assertTrue(displayed.await(5, TimeUnit.SECONDS));
            onFx(() -> {
                var sessions = (ListView<?>) root.lookup(".list-view");
                assertEquals(2, sessions.getItems().size());
                table().getSelectionModel().selectFirst();
                var tabs = (TabPane) root.lookup(".tab-pane");
                String request = ((TextArea) tabs.getTabs().get(0).getContent()).getText();
                assertTrue(request.contains(url));
                assertTrue(request.contains("demo=one"));
                assertTrue(((TextArea) tabs.getTabs().get(1).getContent()).getText().contains("demo=two"));

                sessions.getSelectionModel().selectFirst();
                assertTrue(table().getItems().isEmpty());
                sessions.getSelectionModel().selectLast();
                assertEquals(1, table().getItems().size());
                return null;
            });

            assertEquals("HTTP only", toggleProxy());
            assertThrows(IOException.class, () -> LocalProxyIT.send(port, ""));

            String restarted = toggleProxy();
            int newPort = Integer.parseInt(restarted.substring(restarted.indexOf(':') + 1));
            try (Socket idle = new Socket("127.0.0.1", newPort)) {
                idle.setSoTimeout(4000);
                onFx(() -> {
                    root.shutdown();
                    return null;
                });

                assertEquals(-1, idle.getInputStream().read());
            }
        } finally {
            origin.stop(0);
        }
    }

    private static TableView<?> table() {
        return (TableView<?>) root.lookup(".table-view");
    }

    private static String toggleProxy() throws Exception {
        CountDownLatch ready = new CountDownLatch(1);
        onFx(() -> {
            Button button = (Button) root.lookup("#proxy-toggle");
            button.disableProperty().subscribe((old, disabled) -> {
                if (!disabled) {
                    ready.countDown();
                }
            });
            button.fire();
            return null;
        });
        assertTrue(ready.await(5, TimeUnit.SECONDS));
        return onFx(() -> ((Label) root.lookup("#proxy-address")).getText());
    }

    private static <T> T onFx(Callable<T> action) throws Exception {
        var task = new FutureTask<>(action);
        Platform.runLater(task);
        return task.get(10, TimeUnit.SECONDS);
    }
}
