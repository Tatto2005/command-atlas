package uicmd.ui;

import uicmd.model.CommandEntry;
import uicmd.platform.PlatformSupport;
import uicmd.runner.CommandParser;
import uicmd.runner.CommandRunner;
import uicmd.runner.CommandParameters;
import uicmd.runner.RunSettings;
import uicmd.storage.CommandStore;
import uicmd.storage.HistoryStore;
import javafx.collections.transformation.FilteredList;
import javafx.scene.input.KeyCombination;
import javafx.stage.FileChooser;
import java.nio.file.Files;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.prefs.Preferences;
import java.util.logging.Level;
import java.util.logging.Logger;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.*;
import javafx.stage.Stage;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/** JavaFX command manager. */
public class App extends Application {

    private static final Logger LOG = Logger.getLogger(App.class.getName());
    private final CommandStore store = new CommandStore(PlatformSupport.storeFile());
    private final Set<CommandRunner> activeRuns = ConcurrentHashMap.newKeySet();
    private boolean storageAvailable = true;
    private String outputEncoding;

    private final ObservableList<CommandEntry> items = FXCollections.observableArrayList();
    private final FilteredList<CommandEntry> visible = new FilteredList<>(items);
    private final ListView<CommandEntry> listView = new ListView<>(visible);
    private final TextField search = new TextField();
    private final ComboBox<String> categoryFilter = new ComboBox<>();
    private final CheckBox favoritesOnly = new CheckBox("Favorites");
    private final HistoryStore history = new HistoryStore(PlatformSupport.historyFile());
    private final ExecutorService historyWriter = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "command-history");
        thread.setDaemon(true);
        return thread;
    });
    private final TraySupport tray = new TraySupport();
    private final Preferences preferences = Preferences.userNodeForPackage(App.class);
    private boolean light;

    // ------------------------------------------------------------------ UI

    @Override
    public void start(Stage primaryStage) {
        try {
            items.setAll(store.load());
        } catch (IOException | RuntimeException ex) {
            LOG.log(Level.WARNING, "Could not load command store", ex);
            storageAvailable = false;
            error("Could not load commands. Editing is disabled to protect your saved file.\n" + ex.getMessage());
        }
        if (storageAvailable && items.isEmpty()) {
            items.add(defaultEntry());
        }
        // Auto-save on every change (added AFTER loading so loading doesn't trigger saves)
        items.addListener((ListChangeListener<CommandEntry>) c -> {
            refreshCategories();
            save();
        });
        light = preferences.getBoolean("light", false);

        Label title = new Label("Command Atlas");
        title.getStyleClass().add("app-title");
        title.setPadding(new Insets(10, 0, 20, 0));

        Button addBtn = makeButton("➕ Add", this::addCommand);
        Button editBtn = makeButton("✏ Edit", this::editCommand);
        Button removeBtn = makeButton("🗑 Remove", this::removeCommand);
        SplitMenuButton runBtn = new SplitMenuButton();
        runBtn.setText("Run");
        runBtn.setOnAction(e -> runCommand());
        runBtn.setPrefSize(150, 40);
        MenuItem shell = new MenuItem("Run in shell...");
        shell.setOnAction(e -> runCommand(true));
        MenuItem encoding = new MenuItem("Output encoding...");
        encoding.setOnAction(e -> chooseEncoding());
        runBtn.getItems().addAll(shell, encoding);

        HBox controls = new HBox(20, addBtn, editBtn, removeBtn, runBtn);
        controls.setDisable(!storageAvailable);
        listView.setDisable(!storageAvailable);
        controls.setAlignment(Pos.CENTER);
        controls.setPadding(new Insets(20, 0, 10, 0));

        listView.getStyleClass().add("command-list");
        listView.setPrefHeight(250);
        listView.setPlaceholder(new Label("No commands yet. Click “Add” to create one."));
        listView.setCellFactory(lv -> {
            ListCell<CommandEntry> cell = new ListCell<>() {
                @Override
                protected void updateItem(CommandEntry item, boolean empty) {
                    super.updateItem(item, empty);
                    boolean portable = item == null || (PlatformSupport.portabilityWarning(PlatformSupport.OS.WINDOWS, item.commandLine()).isEmpty()
                            && PlatformSupport.portabilityWarning(PlatformSupport.OS.LINUX, item.commandLine()).isEmpty());
                    setText(empty || item == null ? null : (getIndex() + 1) + ". " + item + "  [" + item.category() + (item.favorite() ? ", favorite" : "") + "]" + (portable ? "" : " [OS-specific]"));
                }
            };
            return cell;
        });

        // Shortcuts: double-click / Enter = run, Delete = remove
        listView.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY && e.getClickCount() == 2) runCommand();
        });
        listView.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER) runCommand();
            else if (e.getCode() == KeyCode.DELETE) removeCommand();
        });

        search.setPromptText("Search saved commands");
        categoryFilter.setOnAction(e -> applyFilter());
        search.textProperty().addListener((obs, old, value) -> applyFilter());
        favoritesOnly.setOnAction(e -> applyFilter());
        refreshCategories();
        HBox filters = new HBox(10, search, categoryFilter, favoritesOnly);
        filters.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(search, Priority.ALWAYS);
        listView.setContextMenu(commandMenu());
        MenuBar menu = applicationMenu(primaryStage);
        Button library = new Button("Explore command library");
        library.getStyleClass().add("action-button");
        library.setOnAction(e -> {
            try { CommandLibraryWindow.show(primaryStage, light); }
            catch (IOException ex) { error("Could not open the command library.\n" + ex.getMessage()); }
        });
        VBox root = new VBox(10, menu, title, library, filters, listView, controls);
        root.setAlignment(Pos.TOP_CENTER);
        root.setPadding(new Insets(25));
        root.getStyleClass().add("app-root");
        applyTheme(root);
        VBox.setVgrow(listView, Priority.ALWAYS);
        Scene scene = new Scene(root, 850, 560);
        scene.getStylesheets().add(stylesheet());
        shortcut(scene, "F", search::requestFocus);
        shortcut(scene, "N", this::addCommand);
        shortcut(scene, "E", this::editCommand);
        shortcut(scene, "D", this::duplicateCommand);
        shortcut(scene, "Shift+H", this::showHistory);
        shortcut(scene, "R", this::runCommand);
        shortcut(scene, "Shift+Up", () -> moveCommand(-1));
        shortcut(scene, "Shift+Down", () -> moveCommand(1));

        primaryStage.setTitle("Command Atlas");
        primaryStage.setScene(scene);
        primaryStage.setOnCloseRequest(e -> {
            if (tray.enabled()) { e.consume(); primaryStage.hide(); }
        });
        primaryStage.show();
        if (preferences.getBoolean("tray", false)) setTray(true, primaryStage);
    }

    private Button makeButton(String text, Runnable action) {
        Button btn = new Button(text);
        btn.getStyleClass().add("action-button");
        btn.setPrefSize(150, 40);
        btn.setOnAction(e -> action.run());
        return btn;
    }

    private String stylesheet() {
        return java.util.Objects.requireNonNull(App.class.getResource("uicmd.css")).toExternalForm();
    }
    static <T extends Dialog<?>> T styleDialog(T dialog, boolean light) {
        DialogPane pane = dialog.getDialogPane();
        pane.getStylesheets().add(java.util.Objects.requireNonNull(App.class.getResource("uicmd.css")).toExternalForm());
        if (light) pane.getStyleClass().add("light");
        return dialog;
    }
    private <T extends Dialog<?>> T styleDialog(T dialog) { return styleDialog(dialog, light); }

    // ------------------------------------------------------------ Actions

    private void addCommand() {
        if (!storageAvailable) return;
        showEditor("Add Command", null).ifPresent(items::add);
    }

    private void editCommand() {
        int index = selectedIndex();
        if (index < 0) {
            info("Select a command first.");
            return;
        }
        showEditor("Edit Command", items.get(index)).ifPresent(updated -> {
            items.set(index, updated);
            listView.getSelectionModel().select(updated);
        });
    }

    private void removeCommand() {
        int index = selectedIndex();
        if (index < 0) return;
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION,
                "Remove “" + items.get(index).description() + "”?", ButtonType.YES, ButtonType.NO);
        confirm.setHeaderText(null);
        if (confirm.showAndWait().orElse(ButtonType.NO) == ButtonType.YES) {
            items.remove(index);
        }
    }

    private int selectedIndex() {
        CommandEntry selected = listView.getSelectionModel().getSelectedItem();
        for (int i = 0; i < items.size(); i++) if (items.get(i) == selected) return i;
        return -1;
    }

    private Set<String> categories() {
        Set<String> result = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        result.add("General");
        items.forEach(entry -> result.add(entry.category()));
        return result;
    }
    private void refreshCategories() {
        String selected = categoryFilter.getValue();
        List<String> choices = new ArrayList<>(List.of("All categories"));
        choices.addAll(categories());
        categoryFilter.getItems().setAll(choices);
        categoryFilter.setValue(choices.contains(selected) ? selected : choices.getFirst());
        applyFilter();
    }
    private void applyFilter() {
        String query = search.getText().strip().toLowerCase(Locale.ROOT);
        String category = categoryFilter.getValue();
        visible.setPredicate(entry -> (!favoritesOnly.isSelected() || entry.favorite())
                && (category == null || category.equals("All categories") || entry.category().equalsIgnoreCase(category))
                && (entry.description() + " " + entry.category() + " " + String.join(" ", entry.commandLine()))
                    .toLowerCase(Locale.ROOT).contains(query));
    }
    private void duplicateCommand() {
        int index = selectedIndex();
        if (!storageAvailable || index < 0) return;
        CommandEntry e = items.get(index);
        CommandEntry copy = new CommandEntry(e.description() + " (copy)", e.commandLine(), e.category(),
                false, e.workingDirectory(), e.environment(), e.timeoutSeconds(), e.confirmRun());
        items.add(index + 1, copy);
        listView.getSelectionModel().select(copy);
    }
    private void toggleFavorite() {
        int index = selectedIndex();
        if (!storageAvailable || index < 0) return;
        CommandEntry entry = items.get(index);
        CommandEntry updated = entry.withFavorite(!entry.favorite());
        items.set(index, updated);
        listView.getSelectionModel().select(updated);
    }
    private void moveCommand(int direction) {
        int index = selectedIndex();
        int destination = index + direction;
        if (!storageAvailable || index < 0 || destination < 0 || destination >= items.size()) return;
        if (visible.size() != items.size()) { info("Clear filters to reorder commands."); return; }
        List<CommandEntry> reordered = new ArrayList<>(items);
        Collections.swap(reordered, index, destination);
        CommandEntry selected = items.get(index);
        items.setAll(reordered);
        listView.getSelectionModel().select(selected);
    }
    private ContextMenu commandMenu() {
        ContextMenu menu = new ContextMenu();
        menu.getItems().addAll(menuItem("Run", this::runCommand), menuItem("Edit", this::editCommand),
                menuItem("Duplicate", this::duplicateCommand), menuItem("Toggle favorite", this::toggleFavorite),
                menuItem("Move up", () -> moveCommand(-1)), menuItem("Move down", () -> moveCommand(1)),
                menuItem("Remove", this::removeCommand));
        menu.setOnShowing(e -> menu.getItems().forEach(item -> item.setDisable(!storageAvailable || selectedIndex() < 0)));
        return menu;
    }
    private MenuItem menuItem(String label, Runnable action) {
        MenuItem item = new MenuItem(label);
        item.setOnAction(e -> action.run());
        return item;
    }
    private void shortcut(Scene scene, String key, Runnable action) {
        scene.getAccelerators().put(KeyCombination.keyCombination("Shortcut+" + key), () -> {
            if (storageAvailable) action.run();
        });
    }
    private MenuBar applicationMenu(Stage stage) {
        Menu file = new Menu("File");
        file.getItems().addAll(menuItem("Import commands...", this::importCommands),
                menuItem("Export commands...", this::exportCommands), new SeparatorMenuItem(),
                menuItem("Run history...", this::showHistory), new SeparatorMenuItem(),
                menuItem("Exit", () -> exitApplication(stage)));
        Menu view = new Menu("View");
        CheckMenuItem theme = new CheckMenuItem("Light theme");
        theme.setSelected(light);
        theme.setOnAction(e -> {
            light = theme.isSelected();
            preferences.putBoolean("light", light);
            applyTheme(stage.getScene().getRoot());
        });
        CheckMenuItem trayOption = new CheckMenuItem("Use system tray");
        trayOption.setSelected(preferences.getBoolean("tray", false) && tray.available());
        trayOption.setDisable(!tray.available());
        trayOption.setOnAction(e -> {
            if (!setTray(trayOption.isSelected(), stage)) trayOption.setSelected(false);
        });
        view.getItems().addAll(theme, trayOption);
        Menu commands = new Menu("Commands");
        commands.getItems().addAll(menuItem("Add", this::addCommand), menuItem("Edit", this::editCommand),
                menuItem("Duplicate", this::duplicateCommand), menuItem("Toggle favorite", this::toggleFavorite),
                menuItem("Move up", () -> moveCommand(-1)), menuItem("Move down", () -> moveCommand(1)),
                menuItem("Remove", this::removeCommand));
        commands.setDisable(!storageAvailable);
        return new MenuBar(file, commands, view);
    }
    private void applyTheme(Node root) {
        root.getStyleClass().remove("light");
        if (light) root.getStyleClass().add("light");
    }
    private boolean setTray(boolean enable, Stage stage) {
        if (!enable) {
            tray.disable();
            Platform.setImplicitExit(true);
            preferences.putBoolean("tray", false);
            return true;
        }
        boolean ok = tray.enabled() || tray.enable(() -> { stage.show(); stage.toFront(); }, () -> exitApplication(stage));
        if (!ok) { preferences.putBoolean("tray", false); info("System tray is unavailable. The main window will remain open."); return false; }
        Platform.setImplicitExit(false);
        preferences.putBoolean("tray", true);
        return true;
    }
    private void exitApplication(Stage stage) {
        tray.disable();
        Platform.setImplicitExit(true);
        stage.hide();
        Platform.exit();
    }

    private FileChooser commandChooser() {
        FileChooser chooser = new FileChooser();
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Command JSON", "*.json"));
        return chooser;
    }
    private boolean preview(String title, List<CommandEntry> entries) {
        Dialog<ButtonType> dialog = styleDialog(new Dialog<>());
        dialog.setTitle(title);
        dialog.setHeaderText(entries.size() + " commands");
        ListView<CommandEntry> list = new ListView<>(FXCollections.observableArrayList(entries));
        TextArea details = new TextArea();
        details.setEditable(false);
        details.setPrefRowCount(6);
        list.getSelectionModel().selectedItemProperty().addListener((obs, old, entry) -> {
            if (entry == null) { details.clear(); return; }
            details.setText("Command: " + String.join(" ", entry.commandLine())
                    + "\nCategory: " + entry.category() + "\nDirectory: " + entry.workingDirectory()
                    + "\nEnvironment: " + entry.environment() + "\nTimeout: " + entry.timeoutSeconds()
                    + "s\nConfirm: " + entry.confirmRun());
        });
        list.getSelectionModel().selectFirst();
        list.setPrefSize(600, 240);
        dialog.getDialogPane().setContent(new VBox(8, list, details));
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        return dialog.showAndWait().orElse(ButtonType.CANCEL) == ButtonType.OK;
    }
    private void importCommands() {
        if (!storageAvailable) return;
        var file = commandChooser().showOpenDialog(listView.getScene().getWindow());
        if (file == null) return;
        try {
            List<CommandEntry> incoming = store.readPortable(file.toPath()).stream().distinct()
                    .filter(entry -> !items.contains(entry)).toList();
            if (incoming.isEmpty()) { info("No new commands to import."); return; }
            if (preview("Import preview", incoming)) items.addAll(incoming);
        } catch (IOException | RuntimeException ex) { error("Could not import commands: " + ex.getMessage()); }
    }
    private void exportCommands() {
        if (!storageAvailable || !preview("Export preview", List.copyOf(items))) return;
        FileChooser chooser = commandChooser();
        chooser.setInitialFileName("commands-export.json");
        var file = chooser.showSaveDialog(listView.getScene().getWindow());
        if (file == null) return;
        try { store.writePortable(file.toPath(), List.copyOf(items)); }
        catch (IOException | RuntimeException ex) { error("Could not export commands: " + ex.getMessage()); }
    }
    private void showHistory() {
        List<HistoryStore.Entry> entries;
        try { entries = history.load(); }
        catch (IOException ex) { error("Could not load history: " + ex.getMessage()); return; }
        Stage stage = new Stage();
        stage.setTitle("Run history");
        TextField query = new TextField();
        query.setPromptText("Search history and output");
        var source = FXCollections.observableArrayList(entries);
        FilteredList<HistoryStore.Entry> filtered = new FilteredList<>(source);
        query.textProperty().addListener((obs, old, value) -> filtered.setPredicate(entry ->
                (entry.toString() + " " + entry.output()).toLowerCase(Locale.ROOT).contains(value.toLowerCase(Locale.ROOT))));
        ListView<HistoryStore.Entry> list = new ListView<>(filtered);
        TextArea area = new TextArea();
        area.setEditable(false);
        area.getStyleClass().add("output-area");
        list.getSelectionModel().selectedItemProperty().addListener((obs, old, selected) ->
                area.setText(selected == null ? "" : selected.output()));
        SplitPane split = new SplitPane(list, area);
        split.setOrientation(javafx.geometry.Orientation.VERTICAL);
        split.setDividerPositions(.35);
        VBox root = new VBox(8, new Label("History is stored locally and may contain sensitive output."),
                query, split, OutputTools.bar(area, stage));
        root.setPadding(new Insets(12));
        VBox.setVgrow(split, Priority.ALWAYS);
        Scene scene = new Scene(root, 760, 520);
        scene.getStylesheets().add(stylesheet());
        applyTheme(root);
        stage.setScene(scene);
        stage.show();
    }

    private Optional<Map<String, String>> promptParameters(CommandEntry entry) {
        List<String> fields = new ArrayList<>(entry.commandLine());
        fields.add(entry.workingDirectory());
        fields.addAll(entry.environment().values());
        Map<String, String> values = new LinkedHashMap<>();
        for (String name : CommandParameters.names(fields)) {
            TextInputDialog dialog = styleDialog(new TextInputDialog());
            dialog.setTitle("Command parameter");
            dialog.setHeaderText("Enter a value for {" + name + "}");
            var value = dialog.showAndWait();
            if (value.isEmpty()) return Optional.empty();
            values.put(name, value.get());
        }
        return Optional.of(values);
    }

    private void runCommand() { runCommand(false); }

    private void runCommand(boolean forceShell) {
        CommandEntry entry = listView.getSelectionModel().getSelectedItem();
        if (entry == null) {
            info("Select a command first.");
            return;
        }
        Optional<Map<String, String>> parameters = promptParameters(entry);
        if (parameters.isEmpty()) return;
        Map<String, String> values = parameters.get();
        List<String> commandLine = entry.commandLine().stream().map(s -> CommandParameters.expand(s, values)).toList();
        Map<String, String> environment = new LinkedHashMap<>();
        entry.environment().forEach((key, value) -> environment.put(key, CommandParameters.expand(value, values)));
        RunSettings settings = new RunSettings(CommandParameters.expand(entry.workingDirectory(), values), environment, entry.timeoutSeconds());
        String warning = PlatformSupport.portabilityWarning(PlatformSupport.OS_TYPE, commandLine);
        if (!warning.isEmpty()) {
            Alert confirm = styleDialog(new Alert(Alert.AlertType.CONFIRMATION, warning + "\nRun anyway?", ButtonType.YES, ButtonType.NO));
            if (confirm.showAndWait().orElse(ButtonType.NO) != ButtonType.YES) return;
        }
        boolean shellSelected = false;
        if (forceShell) {
            Optional<String> script = reviewShell(commandLine);
            if (script.isEmpty()) return;
            commandLine = PlatformSupport.shellCommand(PlatformSupport.OS_TYPE, script.get());
            shellSelected = true;
        } else if (PlatformSupport.mayNeedShell(commandLine)) {
            ChoiceDialog<String> mode = styleDialog(new ChoiceDialog<>("Direct execution", "Direct execution", "Shell execution"));
            mode.setTitle("Execution mode");
            mode.setHeaderText("This command may use shell syntax.");
            mode.setContentText(PlatformSupport.shellHelp());
            Optional<String> choice = mode.showAndWait();
            if (choice.isEmpty()) return;
            if (choice.get().equals("Shell execution")) {
                Optional<String> script = reviewShell(commandLine);
                if (script.isEmpty()) return;
                commandLine = PlatformSupport.shellCommand(PlatformSupport.OS_TYPE, script.get());
                shellSelected = true;
            }
        }
        if (shellSelected || entry.confirmRun() || CommandParameters.risky(commandLine)) {
            Alert confirm = styleDialog(new Alert(Alert.AlertType.CONFIRMATION, "Run this command?\n" + String.join(" ", commandLine),
                    ButtonType.YES, ButtonType.NO));
            if (confirm.showAndWait().orElse(ButtonType.NO) != ButtonType.YES) return;
        }
        showOutputWindow(entry, commandLine, settings);
    }

    private Optional<String> reviewShell(List<String> commandLine) {
        TextInputDialog script = styleDialog(new TextInputDialog(commandLine.stream().map(CommandParser::format).collect(Collectors.joining(" "))));
        script.setTitle("Review shell command");
        script.setHeaderText(PlatformSupport.shellHelp());
        script.setContentText("Shell command:");
        return script.showAndWait().filter(s -> !s.isBlank());
    }

    private void chooseEncoding() {
        TextInputDialog dialog = styleDialog(new TextInputDialog(outputEncoding == null ? "" : outputEncoding));
        dialog.setTitle("Output encoding");
        dialog.setHeaderText("Enter a Java charset name such as UTF-8 or Cp850. Leave blank for the platform default.");
        dialog.showAndWait().ifPresent(value -> {
            try {
                PlatformSupport.outputCharset(value.trim());
                outputEncoding = value.trim();
            } catch (IllegalArgumentException ex) {
                error("Unsupported encoding: " + value);
            }
        });
    }

    private Optional<CommandEntry> showEditor(String title, CommandEntry existing) {
        return CommandEditor.show(existing, categories(), light);
    }

    /** Runs the command on a background thread and streams its output live into a window. */
    private void showOutputWindow(CommandEntry entry, List<String> commandLine, RunSettings settings) {
        TextArea area = new TextArea();
        area.setEditable(false);
        area.setWrapText(true);
        area.getStyleClass().add("output-area");

        Label status = new Label("Running…");
        Button stopBtn = new Button("⏹ Stop");
        Button closeBtn = new Button("Close");
        HBox bar = new HBox(10, status, new Region(), stopBtn, closeBtn);
        HBox.setHgrow(bar.getChildren().get(1), Priority.ALWAYS);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setPadding(new Insets(8));

        BorderPane pane = new BorderPane(area);

        Stage stage = new Stage();
        stage.setTitle("Output: " + entry.description());
        VBox bottom = new VBox(6, OutputTools.bar(area, stage), bar);
        bottom.setPadding(new Insets(8));
        pane.setBottom(bottom);
        applyTheme(pane);
        Scene scene = new Scene(pane, 760, 480);
        scene.getStylesheets().add(stylesheet());
        stage.setScene(scene);
        stage.show();

        CommandRunner runner = new CommandRunner();
        activeRuns.add(runner);
        UiOutput output = new UiOutput(area);
        runner.run(commandLine, settings, PlatformSupport.outputCharset(outputEncoding), output::accept, (code, failure) -> {
            activeRuns.remove(runner);
            if (failure != null) output.accept("\nError executing command: " + failure + "\n");
            Platform.runLater(() -> {
                String result = runner.timedOut() ? "Timed out" : runner.cancelled() ? "Stopped" : failure != null ? "Failed" : "Exit " + code;
                status.setText(result);
                stopBtn.setDisable(true);
                var record = new HistoryStore.Entry(Instant.now().toString(), entry.description(), result, area.getText());
                if (!historyWriter.isShutdown()) historyWriter.submit(() -> {
                    try { history.append(record); }
                    catch (IOException ex) { LOG.log(Level.WARNING, "Could not save run history", ex); }
                });
            });
        });
        stopBtn.setOnAction(e -> runner.cancel());
        closeBtn.setOnAction(e -> stage.close());
        stage.setOnHiding(e -> {
            output.close();
            runner.cancel();
        });
    }

    /** Coalesce output updates and retain a bounded tail in the text area. */
    private static final class UiOutput {
        private static final int PENDING_LIMIT = 65536, DISPLAY_LIMIT = 250000;
        private final TextArea area;
        private final StringBuilder pending = new StringBuilder();
        private boolean scheduled, closed, dropped;
        UiOutput(TextArea area) { this.area = area; }
        synchronized void accept(String text) {
            if (closed) return;
            pending.append(text);
            if (pending.length() > PENDING_LIMIT) {
                pending.delete(0, pending.length() - PENDING_LIMIT);
                dropped = true;
            }
            if (!scheduled) {
                scheduled = true;
                Platform.runLater(this::flush);
            }
        }
        private void flush() {
            String text;
            synchronized (this) {
                if (closed) return;
                text = (dropped ? "\n[Output truncated]\n" : "") + pending;
                pending.setLength(0);
                dropped = false;
                scheduled = false;
            }
            area.appendText(text);
            if (area.getLength() > DISPLAY_LIMIT) area.deleteText(0, area.getLength() - DISPLAY_LIMIT);
        }
        synchronized void close() { closed = true; pending.setLength(0); }
    }

    @Override
    public void stop() {
        activeRuns.forEach(CommandRunner::cancel);
        tray.disable();
        historyWriter.shutdown();
        try { historyWriter.awaitTermination(3, java.util.concurrent.TimeUnit.SECONDS); }
        catch (InterruptedException ex) { Thread.currentThread().interrupt(); }
    }

    private void info(String message) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION, message);
        alert.setHeaderText(null);
        alert.show();
    }

    private void error(String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR, message);
        alert.setHeaderText(null);
        alert.show();
    }

    // ---------------------------------------------------- Persistence

    private static CommandEntry defaultEntry() {
        return new CommandEntry("Display network configuration", PlatformSupport.defaultCommand());
    }

    private void save() {
        if (!storageAvailable) return;
        try {
            store.save(List.copyOf(items));
        } catch (IOException | RuntimeException ex) {
            LOG.log(Level.WARNING, "Could not save command store", ex);
            error("Could not save commands. Your changes are only in memory.\n" + ex.getMessage());
        }
    }

    public static void main(String[] args) {
        launch(args);
    }
}
