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
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DesktopSmoke {
    @Test
    void desktopRestoresPreferencesAndKeepsNavigationAvailable() throws Exception {
        FutureTask<Void> check = new FutureTask<>(() -> {
            Stage stage = new Stage();
            Preferences node = Preferences.userRoot().node("javelin-test-" + UUID.randomUUID());
            JavelinApplication app = new JavelinApplication(node);
            app.start(stage);
            Workspace root = (Workspace) stage.getScene().getRoot();
            WorkspaceSettings original = root.settings();
            try {
                MenuButton settings = (MenuButton) root.lookup(".menu-button");
                CheckMenuItem theme = (CheckMenuItem) settings.getItems().get(0);
                CheckMenuItem sessions = (CheckMenuItem) settings.getItems().get(2);
                CheckMenuItem inspector = (CheckMenuItem) settings.getItems().get(3);
                sessions.setSelected(true);
                inspector.setSelected(true);
                root.applyCss();
                root.layout();
                ((Button) root.lookup(".button")).fire();
                ListView<?> list = (ListView<?>) root.lookup(".list-view");
                assertEquals("Session 2", list.getSelectionModel().getSelectedItem());
                list.getSelectionModel().selectFirst();
                assertEquals("Session 1", ((Label) root.lookup(".session-title")).getText());
                TabPane tabs = (TabPane) root.lookup(".tab-pane");
                tabs.getSelectionModel().selectLast();
                assertEquals("Response", tabs.getSelectionModel().getSelectedItem().getText());
                Label title = (Label) root.lookup(".brand");
                var lightColor = title.getTextFill();
                theme.setSelected(!original.dark());
                root.applyCss();
                assertNotEquals(lightColor, title.getTextFill());
                sessions.setSelected(false);
                inspector.setSelected(false);
                assertEquals(1, ((SplitPane) root.getCenter()).getItems().size());
                assertTrue(settings.isVisible());
                app.stop();
                JavelinApplication reopened = new JavelinApplication(node);
                reopened.start(stage);
                Workspace restored = (Workspace) stage.getScene().getRoot();
                assertEquals(new WorkspaceSettings(!original.dark(), false, false), restored.settings());
            } finally {
                node.removeNode();
                stage.close();
            }
            return null;
        });
        Platform.startup(check);
        try {
            check.get(15, TimeUnit.SECONDS);
        } finally {
            Platform.exit();
        }
    }
}
