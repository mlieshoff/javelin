package javelin;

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
            ((Button) root.lookup(".button")).fire();

            assertEquals("Session 2", sessions.getSelectionModel().getSelectedItem());

            sessions.getSelectionModel().selectFirst();

            assertEquals("Session 1", ((Label) root.lookup(".session-title")).getText());
        });
    }

    @Test
    void inspectorCanSwitchToTheResponseTab() throws Exception {
        withWorkspace((stage, root, app) -> {
            TabPane tabs = (TabPane) root.lookup(".tab-pane");
            tabs.getSelectionModel().selectLast();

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
