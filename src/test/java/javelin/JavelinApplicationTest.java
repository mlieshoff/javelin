package javelin;

import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JavelinApplicationTest {
    @Test
    void initialWindowContentIsEmptyWithAUsablePreferredSize() {
        StackPane content = JavelinApplication.createContent();

        assertTrue(content.getChildren().isEmpty());
        assertEquals(960, content.prefWidth(-1));
        assertEquals(640, content.prefHeight(-1));
    }
}
