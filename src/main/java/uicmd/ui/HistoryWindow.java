package uicmd.ui;

import static uicmd.ui.AtlasView.*;
import java.io.IOException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.Locale;
import java.util.concurrent.*;
import java.util.function.Consumer;
import java.util.prefs.Preferences;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Stage;
import uicmd.storage.HistoryStore;
import uicmd.storage.HistoryStore.Entry;

/** All disk operations are ordered, including reads following a clear or an append. */
final class HistoryWindow {
    private final HistoryStore store;
    private final Preferences preferences;
    private final Consumer<String> error;
    private final ExecutorService queue = Executors.newSingleThreadExecutor(
            Thread.ofPlatform().name("command-history").daemon().factory());
    private final ObservableList<Entry> entries = FXCollections.observableArrayList();
    private final Recording recording;
    private Stage stage;
    private long revision;

    // Tokens are issued and checked only on the JavaFX application thread.
    static final class Recording {
        private final ReadOnlyBooleanWrapper enabled;
        private long generation;
        Recording(boolean enabled) { this.enabled = new ReadOnlyBooleanWrapper(enabled); }
        long begin() { return enabled.get() ? generation : -1; }
        boolean accepts(long token) { return enabled.get() && token == generation; }
        void invalidate() { generation++; }
        void setEnabled(boolean value) { enabled.set(value); invalidate(); }
    }

    HistoryWindow(HistoryStore store, Preferences preferences, Consumer<String> error) {
        this.store = store;
        this.preferences = preferences;
        this.error = error;
        recording = new Recording(preferences.getBoolean("recordHistory", true));
    }

    long begin() { return recording.begin(); }
    ReadOnlyBooleanProperty enabledProperty() { return recording.enabled.getReadOnlyProperty(); }

    void finish(long token, Entry entry) {
        if (!recording.accepts(token) || queue.isShutdown()) return;
        queue.execute(() -> {
            try {
                store.append(entry);
                Platform.runLater(() -> {
                    if (stage != null && recording.accepts(token)) reload();
                });
            } catch (IOException | RuntimeException ex) {
                Platform.runLater(() -> error.accept("Could not save run history. " + ex.getMessage()));
            }
        });
    }

    private void reload() {
        long request = ++revision;
        queue.execute(() -> {
            try {
                var loaded = store.load();
                Platform.runLater(() -> {
                    if (request == revision) entries.setAll(loaded);
                });
            } catch (IOException | RuntimeException ex) {
                Platform.runLater(() -> {
                    if (request == revision) error.accept("Could not read run history. " + ex.getMessage());
                });
            }
        });
    }

    private void clear(Appearance appearance, Button button) {
        Alert confirm = App.styleDialog(new Alert(Alert.AlertType.CONFIRMATION,
                "Delete all local run history, including hidden results? Saved commands and exported files will stay."
                + " Runs already in progress will be excluded.", ButtonType.CANCEL, ButtonType.YES), appearance);
        confirm.initOwner(stage);
        confirm.setHeaderText("Clear all history?");
        if (confirm.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.YES) return;
        recording.invalidate();
        revision++;
        button.setDisable(true);
        queue.execute(() -> {
            try {
                store.clear();
                Platform.runLater(entries::clear);
            } catch (IOException | RuntimeException ex) {
                Platform.runLater(() -> error.accept("Could not clear run history. " + ex.getMessage()));
            } finally {
                Platform.runLater(() -> button.setDisable(false));
            }
        });
    }

    void show(Stage owner, Appearance appearance, String stylesheet) {
        if (stage != null) { stage.setIconified(false); stage.toFront(); stage.requestFocus(); return; }
        stage = new Stage();
        stage.initOwner(owner);
        stage.setTitle("Run history");
        brandWindow(stage);
        CheckBox save = new CheckBox("Save run history");
        save.setSelected(enabledProperty().get());
        save.setOnAction(e -> {
            recording.setEnabled(save.isSelected());
            try {
                preferences.putBoolean("recordHistory", save.isSelected());
                preferences.flush();
            } catch (java.util.prefs.BackingStoreException | RuntimeException ex) {
                error.accept("History preference changed for this session but could not be saved. " + ex.getMessage());
            }
        });
        Button clear = new Button("Clear history");
        clear.getStyleClass().add("danger");
        clear.setOnAction(e -> clear(appearance, clear));
        Label privacy = label("", "muted");
        privacy.setWrapText(true);
        privacy.textProperty().bind(javafx.beans.binding.Bindings.when(save.selectedProperty())
                .then("The last 50 runs are saved locally. Output can contain sensitive information.")
                .otherwise("Recording is off. Existing history stays here until you clear it."));
        TextField query = new TextField();
        query.setPromptText("Search history and output");
        query.setAccessibleHelp("Search history and output");
        FilteredList<Entry> filtered = new FilteredList<>(entries);
        query.textProperty().addListener((obs, old, value) -> {
            String term = value.strip().toLowerCase(Locale.ROOT);
            filtered.setPredicate(entry -> term.isEmpty() ||
                    (entry + " " + entry.output()).toLowerCase(Locale.ROOT).contains(term));
        });
        ListView<Entry> list = new ListView<>(filtered);
        list.getStyleClass().add("command-list");
        list.setAccessibleText("Recent runs");
        Label placeholder = label("", "muted");
        placeholder.textProperty().bind(javafx.beans.binding.Bindings.when(javafx.beans.binding.Bindings.isEmpty(entries))
                .then("No saved runs").otherwise("No matches"));
        list.setPlaceholder(placeholder);
        list.setCellFactory(view -> new ListCell<>() {
            @Override protected void updateItem(Entry entry, boolean empty) {
                super.updateItem(entry, empty);
                setText(empty || entry == null ? null : entry.status() + "   ·   " + date(entry.time())
                        + "\n" + entry.description());
            }
        });
        TextArea area = new TextArea();
        area.setEditable(false);
        area.setWrapText(true);
        area.setAccessibleHelp("Recorded output");
        area.getStyleClass().add("output-area");
        area.setPromptText("Select a run to review its output.");
        list.getSelectionModel().selectedItemProperty().addListener((obs, old, entry) -> {
            area.setText(entry == null ? "" : entry.output());
            area.setPromptText(entry == null ? "Select a run to review its output." : "No output was recorded.");
            area.positionCaret(0);
        });
        SplitPane split = new SplitPane(list, area);
        split.setDividerPositions(.39);
        split.widthProperty().addListener((obs, old, width) -> split.setOrientation(width.doubleValue() < 740
                ? javafx.geometry.Orientation.VERTICAL : javafx.geometry.Orientation.HORIZONTAL));
        VBox root = new VBox(14, row(label("Run history", "heading"), spacer(), save, clear), privacy,
                query, split, OutputTools.bar(area, stage));
        root.setPadding(new Insets(22));
        VBox.setVgrow(split, Priority.ALWAYS);
        appearance.apply(root);
        Scene scene = fittedScene(stage, root, 950, 590);
        searchShortcuts(scene, query, stage);
        scene.getStylesheets().add(stylesheet);
        stage.setMinWidth(640);
        stage.setMinHeight(460);
        stage.setScene(scene);
        stage.setOnHidden(e -> { revision++; entries.clear(); stage = null; });
        stage.show();
        reload();
    }

    private static String date(String value) {
        try {
            return DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT)
                    .withZone(ZoneId.systemDefault()).format(Instant.parse(value));
        } catch (java.time.DateTimeException | NullPointerException ignored) { return String.valueOf(value); }
    }

    void shutdown() {
        queue.shutdown();
        try { queue.awaitTermination(3, TimeUnit.SECONDS); }
        catch (InterruptedException ex) { Thread.currentThread().interrupt(); }
    }
}
