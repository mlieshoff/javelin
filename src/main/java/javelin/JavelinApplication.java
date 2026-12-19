package javelin;

import javafx.application.Application;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

public final class JavelinApplication extends Application {
    public static void main(String[] args) {
        launch(args);
    }

    @Override
    public void start(Stage stage) {
        stage.setTitle("Javelin");
        stage.setScene(new Scene(createContent()));
        stage.show();
    }

    static StackPane createContent() {
        StackPane content = new StackPane();
        content.setPrefSize(960, 640);
        return content;
    }
}
