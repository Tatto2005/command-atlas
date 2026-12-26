package uicmd.ui;

import javafx.event.ActionEvent;
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.DirectoryChooser;
import uicmd.model.CommandEntry;
import uicmd.runner.CommandParser;
import java.util.*;
import java.util.stream.Collectors;

final class CommandEditor {
    static Optional<CommandEntry> show(CommandEntry existing, Collection<String> categories, String current, Appearance appearance) {
        Dialog<CommandEntry> dialog = new Dialog<>();
        App.styleDialog(dialog, appearance);
        dialog.setTitle(existing == null ? "Add command" : "Edit command");
        ButtonType save = new ButtonType("Save", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(save, ButtonType.CANCEL);
        TextField description = new TextField(existing == null ? "" : existing.description());
        TextField command = new TextField(existing == null ? "" : existing.commandLine().getFirst());
        TextField arguments = new TextField(existing == null ? "" : existing.commandLine().stream().skip(1)
                .map(CommandParser::format).collect(Collectors.joining(" ")));
        description.setPromptText("A name you’ll recognize");
        command.setPromptText("Program name or path, such as git");
        arguments.setPromptText("Optional, such as status or {filename}");
        arguments.setTooltip(new Tooltip("Use {name} for a field to fill in each time you run this command."));
        ComboBox<String> category = new ComboBox<>();
        category.getItems().addAll(categories);
        category.setMaxWidth(Double.MAX_VALUE);
        category.setEditable(true);
        category.setValue(existing == null ? Objects.requireNonNullElse(current, "General") : existing.category());
        category.setTooltip(new Tooltip("Choose a collection or type a new name."));
        category.getEditor().setPromptText("Choose or type a collection name");
        TextField directory = new TextField(existing == null ? "" : existing.workingDirectory());
        directory.setPromptText("Default working directory");
        Button browse = new Button("Browse");
        browse.setOnAction(e -> {
            DirectoryChooser chooser = new DirectoryChooser();
            var selected = chooser.showDialog(dialog.getOwner());
            if (selected != null) directory.setText(selected.toString());
        });
        HBox directoryBox = new HBox(6, directory, browse);
        HBox.setHgrow(directory, Priority.ALWAYS);
        TextArea environment = new TextArea();
        environment.setPrefRowCount(2);
        environment.setPrefColumnCount(28);
        environment.setPromptText("NAME=value, one per line");
        if (existing != null) environment.setText(existing.environment().entrySet().stream()
                .map(e -> e.getKey() + "=" + e.getValue()).collect(Collectors.joining("\n")));
        TextField timeout = new TextField(existing == null ? "0" : Integer.toString(existing.timeoutSeconds()));
        CheckBox confirm = new CheckBox("Confirm before running");
        confirm.setSelected(existing != null && existing.confirmRun());
        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(8);
        grid.setPadding(new Insets(15));
        grid.addRow(0, new Label("Display name"), description);
        grid.addRow(1, new Label("Executable"), command);
        grid.addRow(2, new Label("Arguments"), arguments);
        grid.addRow(3, new Label("Collection"), new VBox(3, category,
                AtlasView.label("Select a collection or type a new name.", "muted")));
        grid.addRow(4, new Label("Working directory"), directoryBox);
        grid.addRow(5, new Label("Environment"), environment);
        grid.addRow(6, new Label("Timeout (seconds, 0 = none)"), timeout);
        grid.add(confirm, 1, 7);
        GridPane.setHgrow(description, Priority.ALWAYS);
        for (var child : grid.getChildren()) {
            if (child instanceof Label label) {
                var field = grid.getChildren().get(grid.getChildren().indexOf(child) + 1);
                label.setLabelFor(field == directoryBox ? directory : field instanceof VBox ? category : field);
            }
        }
        Label validation = new Label();
        validation.setWrapText(true);
        validation.setMaxWidth(360);
        validation.getStyleClass().add("validation-error");
        validation.managedProperty().bind(validation.textProperty().isNotEmpty());
        var invalid = new javafx.beans.property.SimpleObjectProperty<TextInputControl>();
        invalid.addListener((obs, previous, currentField) -> {
            if (previous != null) previous.setAccessibleHelp(null);
            if (currentField == null) validation.setText("");
        });
        for (TextInputControl input : List.of(command, arguments, environment, timeout)) {
            input.textProperty().addListener(obs -> {
                if (invalid.get() == input) invalid.set(null);
            });
        }
        dialog.getDialogPane().setContent(new VBox(6, AtlasView.formViewport(grid), validation));
        Button saveButton = (Button) dialog.getDialogPane().lookupButton(save);
        saveButton.getStyleClass().add("primary");
        final CommandEntry[] result = new CommandEntry[1];
        saveButton.addEventFilter(ActionEvent.ACTION, event -> {
            TextInputControl field = command;
            try {
                List<String> args = new ArrayList<>();
                args.add(CommandParser.executable(command.getText()));
                field = arguments;
                args.addAll(CommandParser.parse(arguments.getText()));
                field = environment;
                Map<String, String> env = new LinkedHashMap<>();
                for (String line : environment.getText().split("\\R")) {
                    if (line.isBlank()) continue;
                    int equals = line.indexOf('=');
                    if (equals < 1 || !line.substring(0, equals).matches("[A-Za-z_][A-Za-z0-9_]*"))
                        throw new IllegalArgumentException("Use NAME=value for environment variables.");
                    env.put(line.substring(0, equals), line.substring(equals + 1));
                }
                field = timeout;
                int seconds = Integer.parseInt(timeout.getText().trim());
                String desc = description.getText().isBlank() ? String.join(" ", args) : description.getText().trim();
                result[0] = new CommandEntry(desc, args, category.getEditor().getText(),
                        existing != null && existing.favorite(), directory.getText(), env, seconds, confirm.isSelected());
            } catch (IllegalArgumentException ex) {
                invalid.set(field);
                validation.setText(ex instanceof NumberFormatException ? "Enter a whole number for the timeout." : ex.getMessage());
                field.setAccessibleHelp(validation.getText());
                field.requestFocus();
                field.selectAll();
                dialog.getDialogPane().getScene().getWindow().sizeToScene();
                event.consume();
            }
        });
        dialog.setResultConverter(button -> button == save ? result[0] : null);
        return dialog.showAndWait();
    }
    private CommandEditor() {}
}
