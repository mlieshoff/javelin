package javelin;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.concurrent.Task;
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
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.shape.SVGPath;
import javafx.stage.FileChooser;

final class Workspace extends BorderPane {
    private static final PseudoClass DARK = PseudoClass.getPseudoClass("dark");
    private final CheckMenuItem dark = new CheckMenuItem("Dark theme");
    private final CheckMenuItem showSessions = new CheckMenuItem("Sessions panel");
    private final CheckMenuItem showInspector = new CheckMenuItem("Inspector panel");
    private final SplitPane panels = new SplitPane();
    private final ListView<String> sessions = new ListView<>();
    private final Label sessionTitle = label("", "session-title");
    private final Label status = label("Local workspace", "muted");
    private final List<List<Exchange>> captures = new ArrayList<>();
    private final TableView<Exchange> table = new TableView<>();
    private final Label count = label("", "muted");
    private final TextArea request = detailArea();
    private final TextArea response = detailArea();
    private final TextArea timings = detailArea();
    private final Button open = new Button("Import HAR");
    private Task<List<Exchange>> pending;
    private static final int MAX_IMPORTS = 5;
    private int imports;
    private int liveSession;
    private final CaptureBar capture = new CaptureBar(this::beginCapture, this::appendTraffic);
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
        setTop(bar(mark, label("Javelin", "brand"), spacer(), capture, settings));
        setCenter(panels);
        setBottom(bar(status, spacer(), count));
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
        add.setId("new-session");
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
        addSession(List.of());
    }

    private void addSession(List<Exchange> entries) {
        captures.add(entries);
        sessions.getItems().add("Session " + captures.size());
        sessions.getSelectionModel().selectLast();
        sessions.scrollTo(captures.size() - 1);
    }

    private void beginCapture() {
        liveSession = captures.size();
        addSession(new ArrayList<>());
    }

    private void appendTraffic(List<Exchange> batch) {
        captures.get(liveSession).addAll(batch);
        if (sessions.getSelectionModel().getSelectedIndex() == liveSession) {
            table.getItems().addAll(batch);
            updateCount();
        }
    }

    void shutdown() {
        cancelImport();
        capture.shutdown();
    }

    private void chooseFile() {
        if (pending != null) {
            cancelImport();
            return;
        }
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Import HTTP Archive");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("HTTP Archive", "*.har", "*.HAR"));
        var file = chooser.showOpenDialog(getScene().getWindow());
        if (file != null) {
            importHar(file.toPath());
        }
    }

    void importHar(Path path) {
        if (pending != null || imports >= MAX_IMPORTS) {
            return;
        }
        Task<List<Exchange>> task = new Task<>() {
            @Override
            protected List<Exchange> call() throws IOException {
                if (!Files.isRegularFile(path)) {
                    throw new IOException("Expected a regular file");
                }
                try (var input = Files.newInputStream(path)) {
                    return HarReader.read(input);
                }
            }
        };
        pending = task;
        open.setText("Cancel import");
        status.setText("Reading HAR…");
        task.setOnSucceeded(event -> {
            if (pending != task) {
                return;
            }
            addSession(task.getValue());
            imports++;
            open.setDisable(imports >= MAX_IMPORTS);
            finishImport(open.isDisabled() ? "Five imports reached • restart to import more" : "HAR imported");
        });
        task.setOnFailed(event -> {
            if (pending == task) {
                finishImport("Cannot open HAR • check format, access and size limits");
            }
        });
        Thread.startVirtualThread(task);
    }

    void cancelImport() {
        if (pending != null) {
            pending.cancel();
            finishImport("Import cancelled");
        }
    }

    private void finishImport(String message) {
        pending = null;
        open.setText("Import HAR");
        status.setText(message);
    }

    private VBox createTraffic() {
        open.setOnAction(event -> chooseFile());
        HBox heading = bar(label("Traffic", "heading"), sessionTitle, spacer(), open);
        table.setPlaceholder(emptyState("No traffic yet", "Start the proxy or import a HAR file."));
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.getColumns().add(column("Method", 85, Exchange::method));
        table.getColumns().add(column("URL", 280, Exchange::url));
        table.getColumns().add(column("Status", 70, entry -> Integer.toString(entry.status())));
        table.getColumns().add(column("Time (ms)", 100, entry -> Double.toString(entry.milliseconds())));
        table.getSelectionModel().selectedItemProperty().addListener((observable, old, entry) -> inspect(entry));
        sessions.getSelectionModel().selectedIndexProperty().addListener((observable, old, index) -> {
            table.getSelectionModel().clearSelection();
            table.getItems().setAll(index.intValue() < 0 ? List.of() : captures.get(index.intValue()));
            updateCount();
        });
        VBox.setVgrow(table, Priority.ALWAYS);
        VBox box = new VBox(heading, table);
        box.setMinWidth(320);
        return box;
    }

    private void updateCount() {
        int size = table.getItems().size();
        count.setText(size + (size == 1 ? " exchange" : " exchanges"));
    }

    private static TableColumn<Exchange, String> column(String title, int width, Function<Exchange, String> value) {
        var column = new TableColumn<Exchange, String>(title);
        column.setPrefWidth(width);
        column.setSortable(false);
        column.setCellValueFactory(cell -> new ReadOnlyStringWrapper(value.apply(cell.getValue())));
        return column;
    }

    private static TextArea detailArea() {
        TextArea area = new TextArea();
        area.setEditable(false);
        area.setWrapText(true);
        area.setPromptText("Select an exchange to inspect it.");
        return area;
    }

    private void inspect(Exchange entry) {
        request.setText(entry == null ? "" : entry.method() + " " + entry.url() + "\n\n" + entry.requestHeaders());
        response.setText(entry == null ? "" : "Status " + entry.status() + "\n\n" + entry.responseHeaders());
        timings.setText(entry == null ? "" : "Total: " + entry.milliseconds() + " ms\n\n" + entry.timings());
    }

    private VBox createInspector() {
        TabPane tabs = new TabPane(new Tab("Request", request), new Tab("Response", response),
                new Tab("Timings", timings));
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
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
