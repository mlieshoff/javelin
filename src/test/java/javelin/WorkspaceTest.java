package javelin;

import java.nio.file.Path;
import java.util.UUID;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.prefs.Preferences;
import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuButton;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkspaceTest {
    @BeforeAll
    static void startToolkit() {
        Platform.startup(() -> Platform.setImplicitExit(false));
    }

    @AfterAll
    static void stopToolkit() {
        Platform.exit();
    }

    @Test
    void newSessionIsSelectedAndSwitchingUpdatesTheTitle() throws Exception {
        withWorkspace((stage, root, app) -> {
            ListView<?> sessions = (ListView<?>) root.lookup(".list-view");
            ((Button) root.lookup("#new-session")).fire();

            assertEquals("Session 2", sessions.getSelectionModel().getSelectedItem());

            sessions.getSelectionModel().selectFirst();

            assertEquals("Session 1", ((Label) root.lookup(".session-title")).getText());
        });
    }

    @Test
    void inspectorCanSwitchToTheResponseTab() throws Exception {
        withWorkspace((stage, root, app) -> {
            TabPane tabs = (TabPane) root.lookup(".tab-pane");
            tabs.getSelectionModel().select(1);

            assertEquals("Response", tabs.getSelectionModel().getSelectedItem().getText());
        });
    }

    @Test
    void darkThemeUpdatesTheRenderedTitleColor() throws Exception {
        withWorkspace((stage, root, app) -> {
            Label title = (Label) root.lookup(".brand");
            var lightColor = title.getTextFill();
            option(root, "Dark theme").setSelected(true);
            root.applyCss();

            assertNotEquals(lightColor, title.getTextFill());
        });
    }

    @Test
    void hidingBothPanelsKeepsSettingsAccessibleAndRestoresChoicesOnRestart() throws Exception {
        withWorkspace((stage, root, app) -> {
            option(root, "Dark theme").setSelected(true);
            option(root, "Sessions panel").setSelected(false);
            option(root, "Inspector panel").setSelected(false);

            assertEquals(1, ((SplitPane) root.getCenter()).getItems().size());
            assertTrue(root.lookup(".menu-button").isVisible());

            stage.close();
            app.stop();
            app.start(stage);
            Workspace restored = (Workspace) stage.getScene().getRoot();

            assertEquals(new WorkspaceSettings(true, false, false), restored.settings());
        });
    }

    @Test
    void importedRowsAndDetailsFollowSessionSelection() throws Exception {
        withWorkspace((stage, root, app) -> {
            importAndWait(root, Path.of("src/test/resources/sample.har"));
            TableView<?> table = (TableView<?>) root.lookup(".table-view");
            TabPane tabs = (TabPane) root.lookup(".tab-pane");
            ListView<?> sessions = (ListView<?>) root.lookup(".list-view");

            assertEquals(1, table.getItems().size());
            table.getSelectionModel().selectFirst();
            assertEquals("POST https://example.test/?x=sample\n\nAuthorization: example\nCookie: demo=one",
                    detail(tabs, 0).strip());
            assertEquals("Status 201\n\nSet-Cookie: demo=two", detail(tabs, 1).strip());
            assertTrue(detail(tabs, 2).contains("wait: 6.0 ms"));

            importAndWait(root, Path.of("src/test/resources/missing.har"));

            assertEquals(2, sessions.getItems().size());
            assertEquals("Status 201\n\nSet-Cookie: demo=two", detail(tabs, 1).strip());
            sessions.getSelectionModel().selectFirst();
            assertTrue(table.getItems().isEmpty());
            assertEquals("", detail(tabs, 0));
            sessions.getSelectionModel().selectLast();
            assertEquals(1, table.getItems().size());
        });
    }

    @Test
    void cancellingBeforeTheWorkerFinishesKeepsTheOriginalSession() throws Exception {
        withWorkspace((stage, root, app) -> {
            root.importHar(Path.of("src/test/resources/sample.har"));
            root.cancelImport();

            assertEquals(1, ((ListView<?>) root.lookup(".list-view")).getItems().size());
            assertTrue(root.lookupAll(".muted").stream().filter(Label.class::isInstance)
                    .map(Label.class::cast).anyMatch(label -> "Import cancelled".equals(label.getText())));
        });
    }

    private static String detail(TabPane tabs, int index) {
        return ((TextArea) tabs.getTabs().get(index).getContent()).getText();
    }

    private static void importAndWait(Workspace root, Path file) {
        Button open = root.lookupAll(".button").stream().filter(Button.class::isInstance)
                .map(Button.class::cast).filter(button -> "Import HAR".equals(button.getText()))
                .findFirst().orElseThrow();
        Object key = new Object();
        root.importHar(file);
        var subscription = open.textProperty().subscribe((old, text) -> {
            if ("Import HAR".equals(text)) {
                Platform.runLater(() -> Platform.exitNestedEventLoop(key, null));
            }
        });
        Platform.enterNestedEventLoop(key);
        subscription.unsubscribe();
    }

    private static CheckMenuItem option(Workspace root, String text) {
        MenuButton menu = (MenuButton) root.lookup(".menu-button");
        return menu.getItems().stream()
                .filter(item -> text.equals(item.getText()))
                .map(CheckMenuItem.class::cast)
                .findFirst().orElseThrow();
    }

    private static void withWorkspace(WorkspaceCheck check) throws Exception {
        FutureTask<Void> task = new FutureTask<>(() -> {
            Stage stage = new Stage();
            Preferences node = Preferences.userRoot().node("javelin-test-" + UUID.randomUUID());
            try {
                JavelinApplication app = new JavelinApplication(node);
                app.start(stage);
                check.run(stage, (Workspace) stage.getScene().getRoot(), app);
            } finally {
                stage.close();
                node.removeNode();
            }
            return null;
        });
        Platform.runLater(task);
        task.get(15, TimeUnit.SECONDS);
    }

    @FunctionalInterface
    private interface WorkspaceCheck {
        void run(Stage stage, Workspace root, JavelinApplication app);
    }
}
