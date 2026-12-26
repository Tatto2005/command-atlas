package uicmd.ui;

import static uicmd.ui.AtlasView.*;
import java.io.IOException;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.Locale;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.transformation.FilteredList;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.*;
import javafx.stage.Stage;
import javafx.stage.Window;
import uicmd.catalog.CatalogCommand;
import uicmd.catalog.CommandCatalog;
import uicmd.catalog.InstalledCommands;
import uicmd.platform.PlatformSupport;

/** An offline reference. Browsing and copying never execute a command. */
final class CommandLibraryWindow {
    static void show(Window owner, Appearance appearance) throws IOException {
        var order = Comparator.comparing(CatalogCommand::name, String.CASE_INSENSITIVE_ORDER);
        var commands = CommandCatalog.load().stream().sorted(order).toList();
        var source = FXCollections.observableArrayList(commands);
        var filtered = new FilteredList<>(source);
        Stage stage = new Stage();
        stage.initOwner(owner);
        stage.setTitle("Command library");
        brandWindow(stage);
        TextField search = new TextField();
        search.setPromptText("Search by name or task, like copy or network");
        search.setAccessibleHelp("Search command reference");
        ComboBox<String> system = new ComboBox<>(FXCollections.observableArrayList("All", "Windows", "Linux", "macOS"));
        system.setValue("All");
        describeChoice(system, "Operating system");
        ComboBox<String> category = new ComboBox<>();
        category.getItems().add("All categories");
        commands.stream().map(CatalogCommand::category).distinct().sorted().forEach(category.getItems()::add);
        category.getSelectionModel().selectFirst();
        describeChoice(category, "Category");
        CheckBox local = new CheckBox("Include local tools");
        local.setTooltip(new Tooltip("Also show executable names found on this computer’s command path."));
        Label count = label("", "muted");
        var size = javafx.beans.binding.Bindings.size(filtered);
        count.textProperty().bind(javafx.beans.binding.Bindings.when(size.isEqualTo(1))
                .then("1 result").otherwise(size.asString("%d results")));

        ListView<CatalogCommand> list = new ListView<>(filtered);
        list.getStyleClass().add("command-list");
        list.setAccessibleText("Matching commands");
        list.setPlaceholder(label("No matching commands", "muted"));
        list.setCellFactory(view -> new ListCell<>() {
            final Label name = label("", "row-title");
            final Label summary = label("", "muted");
            final VBox line = new VBox(4, name, summary);
            {
                summary.setWrapText(true);
                name.setWrapText(true);
                line.prefWidthProperty().bind(view.widthProperty().subtract(68));
                line.setMaxWidth(Region.USE_PREF_SIZE);
            }
            @Override protected void updateItem(CatalogCommand command, boolean empty) {
                super.updateItem(command, empty);
                if (empty || command == null) {
                    setGraphic(null);
                    setAccessibleText(null);
                    return;
                }
                name.setText(command.name());
                summary.setText(command.category() + "   ·   " + command.systemNames());
                setGraphic(line);
                setAccessibleText(name.getText() + ", " + summary.getText());
            }
        });

        Label title = label("", "heading");
        Label systems = label("", "tag");
        Label description = label("", "description");
        Label example = label("", "snippet");
        example.setMaxWidth(Double.MAX_VALUE);
        Label note = label("", "note");
        Label caption = label("EXAMPLE", "caption");
        for (Label field : new Label[]{title, systems, description, example, note}) field.setWrapText(true);
        Button copy = new Button("Copy example");
        copy.getStyleClass().add("primary");
        VBox details = new VBox(14, title, systems, description, caption, example, note, copy);
        details.setPadding(new Insets(22));
        ScrollPane preview = new ScrollPane(details);
        preview.setFitToWidth(true);
        preview.getStyleClass().add("preview");
        HBox.setHgrow(preview, Priority.ALWAYS);
        list.getSelectionModel().selectedItemProperty().addListener((obs, old, command) -> {
            preview.setVvalue(0);
            boolean selected = command != null;
            boolean installed = selected && isLocal(command);
            title.setText(selected ? command.name() : "No command selected");
            description.setText(selected ? command.description() : "Try another search or change the filters.");
            systems.setText(selected ? command.systemNames() : "");
            example.setText(selected ? command.example() : "");
            caption.setText(installed ? "EXECUTABLE NAME" : "TERMINAL EXAMPLE");
            note.setText(selected ? command.note() : "");
            copy.setText(installed ? "Copy name" : "Copy example");
            for (var field : new Control[]{systems, caption, example, note, copy}) {
                boolean show = selected && (field != note || !note.getText().isBlank());
                field.setVisible(show);
                field.setManaged(show);
            }
        });
        copy.setOnAction(e -> {
            CatalogCommand command = list.getSelectionModel().getSelectedItem();
            if (command == null) return;
            ClipboardContent content = new ClipboardContent();
            content.putString(command.example());
            copy.setText(Clipboard.getSystemClipboard().setContent(content) ? "Copied" : "Copy failed");
        });

        var index = new IdentityHashMap<CatalogCommand, String>();
        Runnable filter = () -> {
            String term = search.getText().trim().toLowerCase(Locale.ROOT);
            String os = system.getValue();
            String group = category.getSelectionModel().getSelectedIndex() <= 0 ? null : category.getValue();
            boolean includeLocal = local.isSelected();
            filtered.setPredicate(command -> (includeLocal || !isLocal(command))
                    && command.supports(os)
                    && (group == null || command.category().equals(group))
                    && (term.isEmpty() || index.computeIfAbsent(command, CatalogCommand::searchText).contains(term)));
            list.getSelectionModel().clearSelection();
            if (!filtered.isEmpty()) {
                list.getSelectionModel().selectFirst();
                list.scrollTo(0);
            }
        };
        search.textProperty().addListener(obs -> filter.run());
        system.valueProperty().addListener(obs -> filter.run());
        category.valueProperty().addListener(obs -> filter.run());
        local.selectedProperty().addListener(obs -> filter.run());
        filter.run();
        HBox filters = row(search, label("OS", "muted"), system, category);
        HBox.setHgrow(search, Priority.ALWAYS);
        HBox content = row(list, preview);
        list.prefWidthProperty().bind(content.widthProperty().multiply(0.39));
        VBox.setVgrow(content, Priority.ALWAYS);
        HBox header = row(brand(), label("Command library", "app-title"), spacer(), count);
        header.getStyleClass().add("header");
        Label hint = label("Browse and copy examples without running them.", "muted");
        hint.setWrapText(true);
        hint.setMinWidth(0);
        VBox body = new VBox(14, filters, row(hint,
                spacer(), local), content);
        body.setPadding(new Insets(22));
        VBox.setVgrow(body, Priority.ALWAYS);
        VBox root = new VBox(header, body);
        appearance.apply(root);
        Scene scene = fittedScene(stage, root, 960, 620);
        searchShortcuts(scene, search, stage);
        scene.getStylesheets().add(java.util.Objects.requireNonNull(App.class.getResource("uicmd.css")).toExternalForm());
        stage.setMinWidth(740);
        stage.setMinHeight(480);
        stage.setScene(scene);
        stage.show();
        search.requestFocus();
        local.setOnAction(event -> {
            if (!local.isSelected()) return;
            local.setOnAction(null);
            hint.setText("Looking for tools on this computer…");
            Thread.ofVirtual().start(() -> {
                var discovered = InstalledCommands.discover(PlatformSupport.commandSearchDirectories(),
                        PlatformSupport.OS_TYPE, commands).stream().sorted(order).toList();
                Platform.runLater(() -> {
                    if (!stage.isShowing()) return;
                    hint.setText("Browse and copy examples without running them.");
                    source.addAll(discovered);
                    if (list.getSelectionModel().isEmpty() && !filtered.isEmpty()) list.getSelectionModel().selectFirst();
                });
            });
        });
    }

    private static boolean isLocal(CatalogCommand command) {
        return "Installed locally".equals(command.category());
    }

    private CommandLibraryWindow() {}
}
