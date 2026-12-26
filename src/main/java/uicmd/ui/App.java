package uicmd.ui;

import static uicmd.ui.AtlasView.*;
import uicmd.model.CommandEntry;
import uicmd.platform.PlatformSupport;
import uicmd.runner.CommandParser;
import uicmd.runner.CommandParameters;
import uicmd.runner.RunSettings;
import uicmd.storage.CommandStore;
import uicmd.storage.HistoryStore;
import javafx.collections.transformation.FilteredList;
import javafx.collections.transformation.SortedList;
import javafx.scene.input.KeyCombination;
import javafx.stage.FileChooser;
import java.util.*;
import java.util.prefs.Preferences;
import java.util.logging.Level;
import java.util.logging.Logger;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.*;
import javafx.stage.Stage;

import java.io.IOException;
import java.util.stream.Collectors;

/** JavaFX command manager. */
public class App extends Application {

    private static final Logger LOG = Logger.getLogger(App.class.getName());
    private final CommandStore store;
    private final javafx.beans.property.BooleanProperty storageAvailable = new javafx.beans.property.SimpleBooleanProperty(true);
    private boolean restoring;
    private final Shortcuts shortcuts;
    private String outputEncoding;

    private final ObservableList<CommandEntry> items = FXCollections.observableArrayList();
    private final Map<CommandEntry, String> searchText = new IdentityHashMap<>();
    private final FilteredList<CommandEntry> visible = new FilteredList<>(items);
    private final SortedList<CommandEntry> sorted = new SortedList<>(visible);
    private final ListView<CommandEntry> listView = new ListView<>(sorted);
    private Dashboard dashboard;
    private final TraySupport tray = new TraySupport();
    private final Preferences preferences;
    private final HistoryWindow history;
    private final OutputTabs outputs;
    private final Appearance appearance;
    private final CommandDrag drag = new CommandDrag(() -> dashboard.manual(), this::reorder, this::collect);

    public App() {
        this(new CommandStore(PlatformSupport.storeFile()), new HistoryStore(PlatformSupport.historyFile()),
                Preferences.userNodeForPackage(App.class));
    }

    App(CommandStore store, HistoryStore records, Preferences preferences) {
        this.store = store;
        this.preferences = preferences;
        shortcuts = new Shortcuts(preferences);
        appearance = new Appearance(preferences);
        history = new HistoryWindow(records, preferences, this::error);
        outputs = new OutputTabs(history, appearance);
    }

    // ------------------------------------------------------------------ UI

    @Override
    public void start(Stage primaryStage) {
        try {
            items.setAll(store.load());
        } catch (IOException | RuntimeException ex) {
            LOG.log(Level.WARNING, "Could not load command store", ex);
            storageAvailable.set(false);
            error("Could not load commands. Editing is disabled. Use File → Restore backup to review a previous copy.\n" + ex.getMessage());
        }
        boolean firstUse = storageAvailable.get() && items.isEmpty() && !store.hasSavedList();
        if (firstUse) {
            items.add(defaultEntry());
        }
        // Auto-save on every change (added AFTER loading so loading doesn't trigger saves)
        items.addListener((ListChangeListener<CommandEntry>) c -> {
            while (c.next()) c.getRemoved().forEach(searchText::remove);
            dashboard.refresh(items);
            if (!restoring) save();
        });

        Button addBtn = makeButton("Add command", this::addCommand);
        addBtn.setGraphic(icon("M1 8 H15 M8 1 V15"));
        addBtn.getStyleClass().add("primary");
        addBtn.disableProperty().bind(storageAvailable.not());
        Button editBtn = makeButton("Edit", this::editCommand);
        Button removeBtn = makeButton("Remove", this::removeCommand);
        removeBtn.getStyleClass().add("danger");
        Button favorite = makeButton("Favorite", this::toggleFavorite);
        listView.getSelectionModel().selectedItemProperty().addListener((obs, before, selected) ->
                favorite.setText(selected != null && selected.favorite() ? "Unfavorite" : "Favorite"));
        SplitMenuButton runBtn = new SplitMenuButton();
        runBtn.setText("Run");
        runBtn.setOnAction(e -> runCommand());
        runBtn.getStyleClass().add("primary");
        MenuItem shell = new MenuItem("Run in shell...");
        shell.setOnAction(e -> runSelected(true, false));
        MenuItem encoding = new MenuItem("Output encoding...");
        encoding.setOnAction(e -> chooseEncoding());
        runBtn.getItems().addAll(menuItem("Run with input", () -> runSelected(false, true)), shell, encoding);

        Button workflow = makeButton("Workflow…", this::workflow);
        workflow.disableProperty().bind(javafx.beans.binding.Bindings.isEmpty(sorted).or(storageAvailable.not()));
        HBox controls = row(editBtn, favorite, removeBtn, spacer(), workflow, runBtn);
        for (Control control : List.<Control>of(editBtn, favorite, removeBtn, runBtn))
            control.disableProperty().bind(listView.getSelectionModel().selectedItemProperty().isNull().or(storageAvailable.not()));
        listView.disableProperty().bind(storageAvailable.not());
        listView.setAccessibleText("Saved commands");
        listView.getStyleClass().add("command-list");
        Label emptyMessage = label("", "muted");
        emptyMessage.textProperty().bind(javafx.beans.binding.Bindings.when(javafx.beans.binding.Bindings.isEmpty(items))
                .then(javafx.beans.binding.Bindings.when(storageAvailable).then("Choose Add command to save your first command.").otherwise("Saved commands could not be loaded."))
                .otherwise("No matches. Try another search or clear the filters."));
        listView.setPlaceholder(emptyMessage);
        listView.setCellFactory(lv -> {
            SavedCommandCell cell = new SavedCommandCell(lv);
            drag.attach(cell);
            cell.setOnMouseClicked(e -> {
                if (!cell.isEmpty() && cell.isSelected() && e.getButton() == MouseButton.PRIMARY
                        && e.getClickCount() == 2) runCommand();
            });
            return cell;
        });
        listView.setOnKeyPressed(e -> {
            if (e.isAltDown() || e.isControlDown() || e.isMetaDown() || e.isShiftDown()) return;
            if (e.getCode() == KeyCode.ENTER) runCommand();
            else if (e.getCode() == KeyCode.DELETE) removeCommand();
        });

        listView.setContextMenu(commandMenu());
        MenuBar menu = applicationMenu(primaryStage);
        Runnable library = () -> {
            try { CommandLibraryWindow.show(primaryStage, appearance); }
            catch (IOException ex) { error("Could not open the command library.\n" + ex.getMessage()); }
        };
        dashboard = new Dashboard(this::applyFilter, this::showHistory, library, this::showGuide, drag);
        dashboard.refresh(items);
        HBox compactLinks = row(makeButton("History", this::showHistory), makeButton("Command library", library));
        Button privacy = makeButton("", this::showHistory);
        privacy.textProperty().bind(javafx.beans.binding.Bindings.when(history.enabledProperty())
                .then("History on").otherwise("History off"));
        privacy.setGraphic(icon("M3 8 H17 V18 H3 Z M6 8 V5 A4 4 0 0 1 14 5 V8 M10 12 V14"));
        privacy.setTooltip(new Tooltip("Manage local run history and recording"));
        privacy.visibleProperty().bind(dashboard.sidebar.visibleProperty());
        privacy.managedProperty().bind(privacy.visibleProperty());
        Label title = label("Command Atlas", "app-title");
        title.visibleProperty().bind(dashboard.sidebar.visibleProperty());
        title.managedProperty().bind(title.visibleProperty());
        HBox header = row(brand(), title, menu, spacer(), privacy, compactLinks);
        header.getStyleClass().add("header");
        Label count = label("", "tag");
        count.textProperty().bind(javafx.beans.binding.Bindings.size(visible).asString());
        HBox heading = row(dashboard.heading, count, spacer(), addBtn);
        VBox body = new VBox(16, heading, dashboard.filters, listView, controls);
        body.setPadding(new Insets(22));
        body.setMinWidth(0);
        if (firstUse && !preferences.getBoolean("guideDismissed", false)) {
            Label tip = label("Start with the library or add a command. Select a saved command to review it before running.", "muted");
            tip.setWrapText(true);
            tip.setMinWidth(0);
            HBox.setHgrow(tip, Priority.ALWAYS);
            Button dismiss = new Button("Dismiss");
            HBox welcome = row(tip, makeButton("Quick tour", this::showGuide), dismiss);
            welcome.getStyleClass().add("welcome");
            dismiss.setOnAction(e -> {
                body.getChildren().remove(welcome);
                preferences.putBoolean("guideDismissed", true);
            });
            body.getChildren().add(1, welcome);
        }
        BorderPane root = new BorderPane(body, header, null, null, dashboard.sidebar);
        dashboard.adapt(root, compactLinks);
        root.getStyleClass().add("app-root");
        appearance.apply(root);
        VBox.setVgrow(listView, Priority.ALWAYS);
        primaryStage.setMinWidth(800);
        primaryStage.setMinHeight(510);
        Scene scene = fittedScene(primaryStage, root, 1080, 660);
        scene.getStylesheets().add(stylesheet());
        shortcuts.add("Search", dashboard.search::requestFocus);
        shortcuts.add("Add command", this::addCommand);
        shortcuts.add("Edit command", this::editCommand);
        shortcuts.add("Duplicate", this::duplicateCommand);
        shortcuts.add("History", this::showHistory);
        shortcuts.add("Run", this::runCommand);
        shortcuts.add("Move up", () -> moveCommand(-1));
        shortcuts.add("Move down", () -> moveCommand(1));
        shortcuts.install(scene);

        primaryStage.setTitle("Command Atlas");
        brandWindow(primaryStage);
        primaryStage.setScene(scene);
        primaryStage.setOnCloseRequest(e -> {
            if (tray.enabled()) { e.consume(); primaryStage.hide(); }
        });
        primaryStage.setOnHiding(e -> {
            if (!tray.enabled()) outputs.closeAll();
        });
        primaryStage.show();
        if (preferences.getBoolean("tray", false)) setTray(true, primaryStage);
    }

    private Button makeButton(String text, Runnable action) {
        Button btn = new Button(text);
        btn.getStyleClass().add("action-button");
        btn.setOnAction(e -> action.run());
        return btn;
    }

    private String stylesheet() {
        return java.util.Objects.requireNonNull(App.class.getResource("uicmd.css")).toExternalForm();
    }
    static <T extends Dialog<?>> T styleDialog(T dialog, Appearance appearance) {
        DialogPane pane = dialog.getDialogPane();
        pane.getStylesheets().add(java.util.Objects.requireNonNull(App.class.getResource("uicmd.css")).toExternalForm());
        appearance.apply(pane);
        if (pane.getButtonTypes().contains(ButtonType.YES)) {
            ((Button)pane.lookupButton(ButtonType.YES)).setDefaultButton(false);
            ButtonType decline = pane.getButtonTypes().contains(ButtonType.NO) ? ButtonType.NO : ButtonType.CANCEL;
            if (pane.lookupButton(decline) instanceof Button button) button.setDefaultButton(true);
        }
        return dialog;
    }
    private <T extends Dialog<?>> T styleDialog(T dialog) { return styleDialog(dialog, appearance); }

    // ------------------------------------------------------------ Actions

    private void addCommand() {
        if (!storageAvailable.get()) return;
        showEditor(null).ifPresent(entry -> {
            items.add(entry);
            reveal(entry);
        });
    }

    private void editCommand() {
        int index = selectedIndex();
        if (index < 0) {
            info("Select a command first.");
            return;
        }
        showEditor(items.get(index)).ifPresent(updated -> {
            items.set(index, updated);
            reveal(updated);
        });
    }

    private void removeCommand() {
        int index = selectedIndex();
        if (index < 0) return;
        Alert confirm = styleDialog(new Alert(Alert.AlertType.CONFIRMATION,
                "Remove “" + items.get(index).description() + "”?", ButtonType.YES, ButtonType.NO));
        confirm.setHeaderText(null);
        if (confirm.showAndWait().orElse(ButtonType.NO) == ButtonType.YES) {
            items.remove(index);
        }
    }

    private int selectedIndex() {
        return identityIndex(listView.getSelectionModel().getSelectedItem());
    }

    private Set<String> categories() {
        Set<String> result = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        result.add("General");
        items.forEach(entry -> result.add(entry.category()));
        return result;
    }
    private void reveal(CommandEntry entry) {
        if (!visible.contains(entry)) dashboard.reset();
        selectExact(entry);
        listView.scrollTo(listView.getSelectionModel().getSelectedIndex());
    }
    private void selectExact(CommandEntry entry) {
        // Identical saved commands can occupy different rows.
        if (entry != null) for (int i = 0; i < sorted.size(); i++) {
            if (sorted.get(i) == entry) {
                listView.getSelectionModel().select(i);
                return;
            }
        }
        listView.getSelectionModel().clearSelection();
    }
    private void applyFilter() {
        String query = dashboard.search.getText().strip().toLowerCase(Locale.ROOT);
        String category = dashboard.current();
        CommandEntry selected = listView.getSelectionModel().getSelectedItem();
        sorted.setComparator(dashboard.options.comparator());
        visible.setPredicate(entry -> dashboard.options.includes(entry) && (!dashboard.favorites.isSelected() || entry.favorite())
                && (category == null || entry.category().equalsIgnoreCase(category))
                && (query.isEmpty() || searchText.computeIfAbsent(entry, App::searchable).contains(query)));
        selectExact(selected);
    }
    private static String searchable(CommandEntry entry) {
        return (entry.description() + " " + entry.category() + " " + String.join(" ", entry.commandLine()))
                .toLowerCase(Locale.ROOT);
    }
    private void duplicateCommand() {
        int index = selectedIndex();
        if (!storageAvailable.get() || index < 0) return;
        CommandEntry e = items.get(index);
        CommandEntry copy = new CommandEntry(e.description() + " (copy)", e.commandLine(), e.category(),
                false, e.workingDirectory(), e.environment(), e.timeoutSeconds(), e.confirmRun());
        items.add(index + 1, copy);
        reveal(copy);
    }
    private void toggleFavorite() {
        int index = selectedIndex();
        if (!storageAvailable.get() || index < 0) return;
        CommandEntry entry = items.get(index);
        CommandEntry updated = entry.withFavorite(!entry.favorite());
        items.set(index, updated);
        selectExact(updated);
    }
    private void moveCommand(int direction) {
        int index = selectedIndex();
        if (index < 0) return;
        if (!dashboard.manual()) { info("Choose Reset to restore saved order before moving commands."); return; }
        reorder(items.get(index), direction < 0 ? index - 1 : index + 2);
    }

    private int identityIndex(CommandEntry entry) {
        for (int i = 0; i < items.size(); i++) if (items.get(i) == entry) return i;
        return -1;
    }

    void reorder(CommandEntry entry, int boundary) {
        if (!storageAvailable.get() || !dashboard.manual() || boundary < 0 || boundary > items.size()) return;
        int index = identityIndex(entry);
        if (index < 0) return;
        int destination = index < boundary ? boundary - 1 : boundary;
        if (destination == index) return;
        List<CommandEntry> reordered = new ArrayList<>(items);
        reordered.remove(index);
        reordered.add(destination, entry);
        items.setAll(reordered);
        reveal(entry);
    }

    void collect(CommandEntry entry, String name) {
        int index = identityIndex(entry);
        if (!storageAvailable.get() || index < 0 || name.equalsIgnoreCase(entry.category())) return;
        CommandEntry moved = new CommandEntry(entry.description(), entry.commandLine(), name, entry.favorite(),
                entry.workingDirectory(), entry.environment(), entry.timeoutSeconds(), entry.confirmRun());
        items.set(index, moved);
        dashboard.select(name, false);
        reveal(moved);
    }
    private ContextMenu commandMenu() {
        ContextMenu menu = new ContextMenu();
        menu.getItems().addAll(menuItem("Run", this::runCommand), menuItem("Edit", this::editCommand),
                menuItem("Duplicate", this::duplicateCommand), menuItem("Toggle favorite", this::toggleFavorite),
                menuItem("Move up", () -> moveCommand(-1)), menuItem("Move down", () -> moveCommand(1)),
                menuItem("Remove", this::removeCommand));
        menu.setOnShowing(e -> menu.getItems().forEach(item -> item.setDisable(!storageAvailable.get() || selectedIndex() < 0)));
        return menu;
    }
    private MenuItem menuItem(String label, Runnable action) {
        MenuItem item = new MenuItem(label);
        item.setOnAction(e -> action.run());
        return item;
    }
    private MenuBar applicationMenu(Stage stage) {
        Menu file = new Menu("File");
        file.getItems().addAll(menuItem("Import commands...", this::importCommands),
                menuItem("Export commands...", this::exportCommands),
                menuItem("Restore backup...", this::restoreBackup), new SeparatorMenuItem(),
                menuItem("Run history...", this::showHistory), new SeparatorMenuItem(),
                menuItem("Exit", () -> exitApplication(stage)));
        Menu view = new Menu("View");
        appearance.addTo(view);
        CheckMenuItem trayOption = new CheckMenuItem("Use system tray");
        trayOption.setSelected(preferences.getBoolean("tray", false) && tray.available());
        trayOption.setDisable(!tray.available());
        trayOption.setOnAction(e -> {
            if (!setTray(trayOption.isSelected(), stage)) trayOption.setSelected(false);
        });
        view.getItems().addAll(menuItem("Keyboard shortcuts...", () -> shortcuts.edit(appearance)), trayOption);
        Menu commands = new Menu("Commands");
        commands.getItems().addAll(menuItem("Add", this::addCommand), menuItem("Edit", this::editCommand),
                menuItem("Duplicate", this::duplicateCommand), menuItem("Toggle favorite", this::toggleFavorite),
                menuItem("Move up", () -> moveCommand(-1)), menuItem("Move down", () -> moveCommand(1)),
                menuItem("Remove", this::removeCommand));
        commands.getItems().addAll(new SeparatorMenuItem(), menuItem("Workflow...", this::workflow));
        commands.disableProperty().bind(storageAvailable.not());
        Menu help = new Menu("Help");
        help.getItems().add(menuItem("Getting started", this::showGuide));
        return new MenuBar(file, commands, view, help);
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
        if (!storageAvailable.get()) return;
        var file = commandChooser().showOpenDialog(listView.getScene().getWindow());
        if (file == null) return;
        try {
            List<CommandEntry> incoming = store.readPortable(file.toPath()).stream().distinct()
                    .filter(entry -> !items.contains(entry)).toList();
            if (incoming.isEmpty()) { info("No new commands to import."); return; }
            if (preview("Import preview", incoming)) items.addAll(incoming);
        } catch (IOException | RuntimeException ex) { error("Could not import commands: " + ex.getMessage()); }
    }
    private void restoreBackup() {
        try {
            var available = store.backups();
            if (available.isEmpty()) {
                info("No backup yet. Command Atlas keeps up to three previous versions when you change a saved list.");
                return;
            }
            List<String> labels = new ArrayList<>();
            var format = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
                    .withZone(java.time.ZoneId.systemDefault());
            for (var path : available) labels.add(path.getFileName() + "   ·   " +
                    format.format(java.nio.file.Files.getLastModifiedTime(path).toInstant()));
            var choose = styleDialog(new ChoiceDialog<>(labels.getFirst(), labels));
            choose.setTitle("Restore backup");
            choose.setHeaderText("Choose a backup to preview. Newest copy first.");
            var choice = choose.showAndWait();
            if (choice.isEmpty()) return;
            var path = available.get(labels.indexOf(choice.get()));
            var entries = store.readPortable(path);
            if (!preview("Backup preview", entries)) return;
            var confirm = styleDialog(new Alert(Alert.AlertType.CONFIRMATION,
                    "Replace your current list with these " + entries.size() +
                    " commands? Unsaved changes will be lost. The original commands.txt will stay untouched.",
                    ButtonType.CANCEL, ButtonType.YES));
            confirm.setHeaderText("Restore " + path.getFileName() + "?");
            if (confirm.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.YES) return;
            var preserved = store.restore(path, entries);
            restoring = true;
            try {
                items.setAll(entries);
                storageAvailable.set(true);
                dashboard.reset();
                listView.getSelectionModel().clearSelection();
            } finally { restoring = false; }
            info("Backup restored." + (preserved == null ? "" : "\nPrevious unreadable file saved at " + preserved));
        } catch (IOException | RuntimeException ex) { error("Could not restore backup. " + ex.getMessage()); }
    }

    private void exportCommands() {
        if (!storageAvailable.get() || !preview("Export preview", List.copyOf(items))) return;
        FileChooser chooser = commandChooser();
        chooser.setInitialFileName("commands-export.json");
        var file = chooser.showSaveDialog(listView.getScene().getWindow());
        if (file == null) return;
        try { store.writePortable(file.toPath(), List.copyOf(items)); }
        catch (IOException | RuntimeException ex) { error("Could not export commands: " + ex.getMessage()); }
    }
    private void showGuide() {
        Dialog<Void> guide = styleDialog(new Dialog<>());
        guide.setTitle("Getting started");
        guide.initOwner(listView.getScene().getWindow());
        guide.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        VBox steps = new VBox(12, label("Your first command", "heading"));
        steps.setPadding(new Insets(16));
        for (String[] step : new String[][] {
                {"1   Explore the library", "Look up a task and choose your operating system. Copying an example does not run it."},
                {"2   Save a program", "Choose Add command. If Git is installed, enter git as the executable and --version as the argument. Type a new collection name or choose an existing one."},
                {"3   Review and run", "Select a command and choose Run, or press Enter. Use the Run menu for shell features such as pipes. Only run commands you trust."},
                {"4   Control your history", "History saves recent output locally. Turn off Save run history before working with sensitive information."}
        }) {
            Label text = label(step[1], "muted");
            text.setMaxWidth(450);
            text.setWrapText(true);
            steps.getChildren().addAll(label(step[0], "row-title"), text);
        }
        guide.getDialogPane().setContent(steps);
        guide.showAndWait();
    }

    private void showHistory() {
        history.show((Stage) listView.getScene().getWindow(), appearance, stylesheet());
    }

    private void runCommand() { runSelected(false, false); }

    private void runSelected(boolean forceShell, boolean interactive) {
        if (!storageAvailable.get()) return;
        CommandEntry entry = listView.getSelectionModel().getSelectedItem();
        if (entry == null) { info("Select a command first."); return; }
        runEntry(entry, forceShell, interactive, "", null);
    }

    private void workflow() {
        if (sorted.isEmpty()) { info("Choose a view with saved commands first."); return; }
        RunDialogs.workflow(List.copyOf(sorted), appearance, listView.getScene().getWindow())
                .ifPresent(steps -> runStep(steps, 0));
    }

    private void runStep(List<CommandEntry> steps, int index) {
        String step = "Step " + (index + 1) + " of " + steps.size() + "   ·   ";
        Runnable next = index + 1 == steps.size() ? null : () -> runStep(steps, index + 1);
        runEntry(steps.get(index), false, false, step, next);
    }

    private void runEntry(CommandEntry entry, boolean forceShell, boolean interactive, String step, Runnable next) {
        var parameters = RunDialogs.parameters(entry, appearance, listView.getScene().getWindow());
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
        outputs.open(entry, commandLine, settings, PlatformSupport.outputCharset(outputEncoding), interactive, step, next);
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

    private Optional<CommandEntry> showEditor(CommandEntry existing) {
        return CommandEditor.show(existing, categories(), dashboard.current(), appearance);
    }

    @Override
    public void stop() {
        outputs.closeAll();
        tray.disable();
        history.shutdown();
    }

    private void info(String message) {
        Alert alert = styleDialog(new Alert(Alert.AlertType.INFORMATION, message));
        alert.setHeaderText(null);
        alert.show();
    }

    private void error(String message) {
        Alert alert = styleDialog(new Alert(Alert.AlertType.ERROR, message));
        alert.setHeaderText(null);
        alert.show();
    }

    // ---------------------------------------------------- Persistence

    private static CommandEntry defaultEntry() {
        return new CommandEntry("Display network configuration", PlatformSupport.defaultCommand());
    }

    private void save() {
        if (!storageAvailable.get()) return;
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
