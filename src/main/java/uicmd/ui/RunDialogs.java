package uicmd.ui;

import static uicmd.ui.AtlasView.*;
import java.util.*;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Window;
import uicmd.model.CommandEntry;
import uicmd.runner.CommandParameters;

final class RunDialogs {
    static Optional<Map<String,String>> parameters(CommandEntry entry, Appearance appearance, Window owner) {
        var names = CommandParameters.names(entry);
        if (names.isEmpty()) return Optional.of(Map.of());
        Dialog<Map<String,String>> dialog = App.styleDialog(new Dialog<>(), appearance);
        dialog.initOwner(owner);
        dialog.setTitle("Template inputs");
        Map<String,TextField> fields = new LinkedHashMap<>();
        VBox form = new VBox(8);
        form.setPadding(new Insets(12));
        for (String name : names) {
            TextField input = new TextField();
            Label caption = label(name, "row-title");
            caption.setLabelFor(input);
            input.setPromptText("Value for {" + name + "}");
            fields.put(name, input);
            form.getChildren().addAll(caption, input);
        }
        ScrollPane scroll = new ScrollPane(form);
        scroll.getStyleClass().add("preview");
        scroll.setFitToWidth(true);
        scroll.setPrefViewportHeight(Math.min(330, names.size() * 88 + 26));
        Label title = label(entry.description(), "heading");
        title.setWrapText(true);
        Label hint = label("Repeated fields share one value. Inputs are used for this run only. Output may be saved in history.", "muted");
        hint.setWrapText(true);
        VBox content = new VBox(10, title, hint, scroll);
        content.setPrefWidth(460);
        dialog.getDialogPane().setContent(content);
        ButtonType proceed = new ButtonType("Continue", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(proceed, ButtonType.CANCEL);
        dialog.getDialogPane().lookupButton(proceed).getStyleClass().add("primary");
        dialog.setResultConverter(button -> {
            if (button != proceed) return null;
            Map<String,String> values = new LinkedHashMap<>();
            fields.forEach((name, input) -> values.put(name, input.getText()));
            return values;
        });
        dialog.setOnShown(e -> fields.values().iterator().next().requestFocus());
        return dialog.showAndWait();
    }

    static Optional<List<CommandEntry>> workflow(List<CommandEntry> choices, Appearance appearance, Window owner) {
        Dialog<List<CommandEntry>> dialog = App.styleDialog(new Dialog<>(), appearance);
        dialog.initOwner(owner);
        dialog.setTitle("Build a workflow");
        var queue = FXCollections.<CommandEntry>observableArrayList();
        ListView<CommandEntry> steps = new ListView<>(queue);
        steps.setAccessibleText("Workflow steps");
        steps.setPlaceholder(label("Choose a command and add your first step.", "muted"));
        steps.getStyleClass().add("command-list");
        steps.setPrefHeight(225);
        steps.setCellFactory(v -> new ListCell<>() {
            @Override protected void updateItem(CommandEntry entry, boolean empty) {
                super.updateItem(entry, empty);
                setText(empty || entry == null ? null : (getIndex() + 1) + "    " + entry.description()
                        + "\n      " + String.join(" ", entry.commandLine()));
                setWrapText(true);
            }
        });
        ComboBox<CommandEntry> available = new ComboBox<>(FXCollections.observableArrayList(choices));
        describeChoice(available, "Available commands from the current view");
        available.setMinWidth(100);
        available.setPrefWidth(360);
        available.setMaxWidth(Double.MAX_VALUE);
        available.getSelectionModel().selectFirst();
        HBox.setHgrow(available, Priority.ALWAYS);
        Button add = new Button("Add step");
        add.disableProperty().bind(available.valueProperty().isNull());
        add.setOnAction(e -> {
            queue.add(available.getValue());
            steps.getSelectionModel().selectLast();
            steps.scrollTo(queue.size() - 1);
        });
        Button all = new Button("Add all");
        all.setOnAction(e -> {
            queue.addAll(choices);
            steps.getSelectionModel().selectLast();
            steps.scrollTo(queue.size() - 1);
        });
        Button up = new Button("Move up");
        Button down = new Button("Move down");
        Button remove = new Button("Remove");
        var index = steps.getSelectionModel().selectedIndexProperty();
        up.disableProperty().bind(index.lessThanOrEqualTo(0));
        down.disableProperty().bind(index.lessThan(0).or(index.greaterThanOrEqualTo(
                javafx.beans.binding.Bindings.size(queue).subtract(1))));
        remove.disableProperty().bind(index.lessThan(0));
        up.setOnAction(e -> move(steps, -1));
        down.setOnAction(e -> move(steps, 1));
        remove.setOnAction(e -> queue.remove(index.get()));
        Label hint = label("Add commands from the current view in the order you want. Each step starts only after the previous one succeeds. Stop or close the active step to cancel the rest.", "muted");
        hint.setWrapText(true);
        VBox body = new VBox(12, label("Run a sequence", "heading"), hint, row(available, add, all),
                steps, row(up, down, spacer(), remove));
        body.setPrefWidth(630);
        VBox.setVgrow(steps, Priority.ALWAYS);
        dialog.getDialogPane().setContent(AtlasView.formViewport(body));
        dialog.setResizable(true);
        ButtonType run = new ButtonType("Run workflow", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.CANCEL, run);
        Button start = (Button)dialog.getDialogPane().lookupButton(run);
        start.setDefaultButton(false);
        start.getStyleClass().add("primary");
        start.disableProperty().bind(javafx.beans.binding.Bindings.isEmpty(queue));
        dialog.setResultConverter(button -> button == run ? List.copyOf(queue) : null);
        return dialog.showAndWait();
    }

    private static void move(ListView<CommandEntry> steps, int direction) {
        int from = steps.getSelectionModel().getSelectedIndex();
        int to = from + direction;
        var entries = steps.getItems();
        if (from < 0 || to < 0 || to >= entries.size()) return;
        Collections.swap(entries, from, to);
        steps.getSelectionModel().select(to);
        steps.scrollTo(to);
    }

    private RunDialogs() {}
}
