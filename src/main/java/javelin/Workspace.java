package javelin;

import javafx.css.PseudoClass;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuButton;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.SplitPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.shape.SVGPath;

final class Workspace extends BorderPane {
    private static final PseudoClass DARK = PseudoClass.getPseudoClass("dark");
    private final CheckMenuItem dark = new CheckMenuItem("Dark theme");
    private final CheckMenuItem showSessions = new CheckMenuItem("Sessions panel");
    private final CheckMenuItem showInspector = new CheckMenuItem("Inspector panel");
    private final SplitPane panels = new SplitPane();
    private final ListView<String> sessions = new ListView<>();
    private final Label sessionTitle = label("", "session-title");
    private final Label status = label("Local workspace", "muted");
    private final VBox sidebar = createSidebar();
    private final VBox traffic = createTraffic();
    private final VBox inspector = createInspector();

    Workspace(WorkspaceSettings initial) {
        getStyleClass().add("workspace");
        dark.setSelected(initial.dark());
        showSessions.setSelected(initial.sessionsVisible());
        showInspector.setSelected(initial.inspectorVisible());
        pseudoClassStateChanged(DARK, dark.isSelected());
        dark.selectedProperty().addListener((observable, old, selected) ->
                pseudoClassStateChanged(DARK, selected));
        showSessions.selectedProperty().addListener(observable -> arrangePanels());
        showInspector.selectedProperty().addListener(observable -> arrangePanels());

        MenuButton settings = new MenuButton("Settings", null,
                dark, new SeparatorMenuItem(), showSessions, showInspector);
        SVGPath mark = new SVGPath();
        mark.setContent("M0 10 L24 0 L14 24 L10 14 L20 4 L8 12 Z");
        mark.getStyleClass().add("mark");
        setTop(bar(mark, label("Javelin", "brand"), spacer(), settings));
        setCenter(panels);
        setBottom(bar(status, spacer(), label("0 exchanges", "muted")));
        arrangePanels();
        newSession();
    }

    WorkspaceSettings settings() {
        return new WorkspaceSettings(dark.isSelected(), showSessions.isSelected(), showInspector.isSelected());
    }

    void showStorageWarning() {
        status.setText("Preferences unavailable • changes will last for this run");
    }

    private void arrangePanels() {
        panels.getItems().setAll(traffic);
        if (showSessions.isSelected()) {
            panels.getItems().addFirst(sidebar);
        }
        if (showInspector.isSelected()) {
            panels.getItems().add(inspector);
        }
        if (panels.getItems().size() == 3) {
            panels.setDividerPositions(0.19, 0.69);
        } else if (panels.getItems().size() == 2) {
            panels.setDividerPositions(showSessions.isSelected() ? 0.19 : 0.69);
        }
    }

    private VBox createSidebar() {
        Button add = new Button("+  New session");
        add.setMaxWidth(Double.MAX_VALUE);
        add.setOnAction(event -> newSession());
        sessions.setAccessibleText("Sessions");
        sessionTitle.textProperty().bind(sessions.getSelectionModel().selectedItemProperty());
        VBox.setVgrow(sessions, Priority.ALWAYS);
        VBox box = new VBox(12, label("SESSIONS", "caption"), add, sessions);
        box.getStyleClass().add("sidebar");
        box.setMinWidth(158);
        return box;
    }

    private void newSession() {
        sessions.getItems().add("Session " + (sessions.getItems().size() + 1));
        sessions.getSelectionModel().selectLast();
        sessions.scrollTo(sessions.getItems().size() - 1);
    }

    private VBox createTraffic() {
        HBox heading = bar(label("Traffic", "heading"), spacer(), sessionTitle);
        HBox columns = bar(label("METHOD", "caption"), label("URL", "caption"),
                spacer(), label("STATUS", "caption"), label("TIME", "caption"));
        columns.getStyleClass().add("columns");
        VBox empty = emptyState("No traffic yet", "This session contains no exchanges.");
        VBox box = new VBox(heading, columns, empty);
        box.setMinWidth(320);
        return box;
    }

    private VBox createInspector() {
        TabPane tabs = new TabPane();
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        for (String view : new String[]{"Request", "Response"}) {
            tabs.getTabs().add(new Tab(view, emptyState("No selection",
                    "Select an exchange to inspect its " + view.toLowerCase(java.util.Locale.ROOT) + ".")));
        }
        VBox.setVgrow(tabs, Priority.ALWAYS);
        VBox box = new VBox(bar(label("Inspector", "heading")), tabs);
        box.setMinWidth(240);
        return box;
    }

    private static VBox emptyState(String title, String detail) {
        Label description = label(detail, "muted");
        description.setWrapText(true);
        VBox content = new VBox(8, label(title, "empty-title"), description);
        content.setAlignment(Pos.CENTER);
        content.getStyleClass().add("empty");
        VBox.setVgrow(content, Priority.ALWAYS);
        return content;
    }

    private static HBox bar(Node... items) {
        HBox row = new HBox(12, items);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add("bar");
        return row;
    }

    private static Region spacer() {
        Region region = new Region();
        HBox.setHgrow(region, Priority.ALWAYS);
        return region;
    }

    private static Label label(String text, String style) {
        Label label = new Label(text);
        label.getStyleClass().add(style);
        return label;
    }
}
