package uicmd.ui;

import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.scene.layout.Region;
import javafx.stage.FileChooser;
import javafx.stage.Window;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import uicmd.platform.PlatformSupport;

final class OutputTools {
    static VBox bar(TextArea area, Window owner) {
        TextField search = new TextField();
        search.setId("find-output");
        search.setPromptText("Find in output");
        search.setAccessibleHelp("Find in output");
        search.setMinWidth(70);
        HBox.setHgrow(search, javafx.scene.layout.Priority.ALWAYS);
        Label feedback = AtlasView.label("", "warning");
        feedback.managedProperty().bind(feedback.textProperty().isNotEmpty());
        search.textProperty().addListener(obs -> feedback.setText(""));
        area.textProperty().addListener(obs -> feedback.setText(""));
        CheckBox wrap = new CheckBox("Wrap");
        wrap.setSelected(area.isWrapText());
        area.wrapTextProperty().bind(wrap.selectedProperty());
        Button next = new Button("Find next");
        Runnable find = () -> {
            String needle = search.getText();
            if (needle.isEmpty()) return;
            String haystack = area.getText();
            int index = find(haystack, needle, area.getSelection().getEnd());
            if (index < 0) index = find(haystack, needle, 0);
            feedback.setText(index < 0 ? "No match" : "");
            if (index >= 0) { area.selectRange(index, index + needle.length()); area.requestFocus(); }
        };
        next.setOnAction(e -> find.run());
        search.setOnAction(e -> find.run());
        Button copy = new Button("Copy");
        copy.setTooltip(new Tooltip("Copy selected text, or all output if nothing is selected."));
        copy.disableProperty().bind(area.textProperty().isEmpty());
        copy.setOnAction(e -> {
            ClipboardContent content = new ClipboardContent();
            content.putString(area.getSelectedText().isEmpty() ? area.getText() : area.getSelectedText());
            feedback.setText(Clipboard.getSystemClipboard().setContent(content) ? "Copied" : "Copy failed");
        });
        Button save = new Button("Save output");
        save.disableProperty().bind(area.textProperty().isEmpty());
        save.setOnAction(e -> {
            FileChooser chooser = new FileChooser();
            chooser.setInitialFileName("output.txt");
            var file = chooser.showSaveDialog(owner);
            if (file == null) return;
            if (PlatformSupport.isProtectedStorePath(file.toPath())) {
                new Alert(Alert.AlertType.ERROR, "Choose a file outside the application data store.").show();
                return;
            }
            try { Files.writeString(file.toPath(), area.getText(), StandardCharsets.UTF_8); }
            catch (IOException ex) { new Alert(Alert.AlertType.ERROR, "Could not save output: " + ex.getMessage()).show(); }
        });
        HBox bar = new HBox(8, search, next, wrap, copy, save);
        for (Control control : java.util.List.of(next, wrap, copy, save))
            control.setMinWidth(Region.USE_PREF_SIZE);
        bar.getStyleClass().add("output-tools");
        bar.setAlignment(Pos.CENTER_LEFT);
        return new VBox(4, feedback, bar);
    }
    private static int find(String text, String needle, int start) {
        for (int i = start; i <= text.length() - needle.length(); i++)
            if (text.regionMatches(true, i, needle, 0, needle.length())) return i;
        return -1;
    }
    private OutputTools() {}
}
