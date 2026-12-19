package javelin;

import java.util.Objects;
import java.util.prefs.BackingStoreException;
import java.util.prefs.Preferences;
import javafx.application.Application;
import javafx.scene.Scene;
import javafx.stage.Stage;

public final class JavelinApplication extends Application {
    private Workspace workspace;
    private Preferences preferences;

    public JavelinApplication() {
        // Resolve the user preferences at startup so access failures can be reported.
    }

    JavelinApplication(Preferences preferences) {
        this.preferences = preferences;
    }

    public static void main(String[] args) {
        launch(args);
    }

    @Override
    public void start(Stage stage) {
        try {
            if (preferences == null) {
                preferences = Preferences.userNodeForPackage(JavelinApplication.class);
            }
            workspace = new Workspace(WorkspaceSettings.load(preferences));
        } catch (SecurityException | IllegalStateException unavailable) {
            preferences = null;
            workspace = new Workspace(WorkspaceSettings.DEFAULTS);
            workspace.showStorageWarning();
        }
        Scene scene = new Scene(workspace, 1160, 720);
        scene.getStylesheets().add(Objects.requireNonNull(
                JavelinApplication.class.getResource("workspace.css")).toExternalForm());
        stage.setTitle("Javelin");
        stage.setMinWidth(840);
        stage.setMinHeight(480);
        stage.setScene(scene);
        stage.show();
    }

    @Override
    public void stop() {
        if (workspace != null) {
            workspace.cancelImport();
        }
        if (preferences != null && workspace != null) {
            try {
                workspace.settings().save(preferences);
            } catch (BackingStoreException | SecurityException | IllegalStateException unavailable) {
                System.err.println("Javelin could not save workspace preferences.");
            }
        }
    }
}
