package uicmd.ui;

import java.io.IOException;
import java.util.Comparator;
import javafx.collections.FXCollections;
import javafx.collections.transformation.FilteredList;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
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
    static void show(Window owner, boolean light) throws IOException {
        var commands = CommandCatalog.load().stream()
                .sorted(Comparator.comparing(CatalogCommand::name, String.CASE_INSENSITIVE_ORDER)).toList();
        var source = FXCollections.observableArrayList(commands);
        var filtered = new FilteredList<>(source);
        Stage stage = new Stage();
        stage.initOwner(owner);
        stage.setTitle("Command library");
        TextField search = new TextField();
        search.setPromptText("Type any letters, e.g. copy, network, files");
        ComboBox<String> system = new ComboBox<>(FXCollections.observableArrayList("All", "Windows", "Linux", "macOS"));
        system.setValue("All");
        Label count = new Label();
        Runnable filter = () -> {
            filtered.setPredicate(command -> command.supports(system.getValue()) && command.matches(search.getText()));
            count.setText(filtered.size() + " commands");
        };
        search.textProperty().addListener((obs, old, value) -> filter.run());
        system.valueProperty().addListener((obs, old, value) -> filter.run());
        filter.run();
        HBox filters = new HBox(10, search, system);
        HBox.setHgrow(search, Priority.ALWAYS);
        ListView<CatalogCommand> list = new ListView<>(filtered);
        list.setPlaceholder(new Label("No matches. Try a different word or operating system."));
        list.setCellFactory(view -> new ListCell<>() {
            @Override protected void updateItem(CatalogCommand command, boolean empty) {
                super.updateItem(command, empty);
                setText(empty || command == null ? null :
                        command.name() + "   •   " + command.systemNames() + "\n" + command.description());
                setWrapText(true);
            }
        });
        Label example = new Label("Select a command to see its example.");
        example.setWrapText(true);
        Label note = new Label();
        note.setWrapText(true);
        Button copy = new Button("Copy example");
        copy.setDisable(true);
        list.getSelectionModel().selectedItemProperty().addListener((obs, old, command) -> {
            copy.setDisable(command == null);
            example.setText(command == null ? "Select a command to see its example." : "Example  " + command.example());
            note.setText(command == null ? "" : command.note());
        });
        copy.setOnAction(e -> {
            CatalogCommand command = list.getSelectionModel().getSelectedItem();
            if (command != null) {
                ClipboardContent content = new ClipboardContent();
                content.putString(command.example());
                Clipboard.getSystemClipboard().setContent(content);
                copy.setText("Copied");
            }
        });
        list.getSelectionModel().selectedItemProperty().addListener((obs, old, value) -> copy.setText("Copy example"));
        HBox actions = new HBox(10, count, new Region(), copy);
        HBox.setHgrow(actions.getChildren().get(1), Priority.ALWAYS);
        actions.setAlignment(Pos.CENTER_LEFT);
        VBox root = new VBox(10, new Label("Explore commands by name or purpose. Examples are for reference and are never run here."),
                filters, list, example, note, actions);
        root.setPadding(new Insets(18));
        root.getStyleClass().add("library-root");
        if (light) root.getStyleClass().add("light");
        VBox.setVgrow(list, Priority.ALWAYS);
        Scene scene = new Scene(root, 760, 570);
        scene.getStylesheets().add(java.util.Objects.requireNonNull(App.class.getResource("uicmd.css")).toExternalForm());
        stage.setScene(scene);
        stage.show();
        search.requestFocus();
        Thread.ofVirtual().start(() -> {
            var local = InstalledCommands.discover(PlatformSupport.commandSearchDirectories(),
                    PlatformSupport.OS_TYPE, commands);
            Platform.runLater(() -> {
                if (!stage.isShowing()) return;
                source.addAll(local);
                FXCollections.sort(source, Comparator.comparing(CatalogCommand::name, String.CASE_INSENSITIVE_ORDER));
                count.setText(filtered.size() + " commands");
            });
        });
    }
    private CommandLibraryWindow() {}
}
