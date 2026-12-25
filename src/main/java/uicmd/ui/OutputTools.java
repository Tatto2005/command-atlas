package uicmd.ui;

import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.HBox;
import javafx.stage.FileChooser;
import javafx.stage.Window;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Locale;
import uicmd.platform.PlatformSupport;

final class OutputTools {
    static HBox bar(TextArea area, Window owner) {
        TextField search = new TextField();
        search.setPromptText("Find in output");
        Button next = new Button("Find next");
        Runnable find = () -> {
            String needle = search.getText();
            if (needle.isEmpty()) return;
            String haystack = area.getText();
            int index = find(haystack, needle, area.getSelection().getEnd());
            if (index < 0) index = find(haystack, needle, 0);
            if (index >= 0) { area.selectRange(index, index + needle.length()); area.requestFocus(); }
            else search.setPromptText("No match");
        };
        next.setOnAction(e -> find.run());
        search.setOnAction(e -> find.run());
        Button copy = new Button("Copy");
        copy.setOnAction(e -> {
            ClipboardContent content = new ClipboardContent();
            content.putString(area.getSelectedText().isEmpty() ? area.getText() : area.getSelectedText());
            Clipboard.getSystemClipboard().setContent(content);
        });
        Button save = new Button("Save output");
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
        HBox bar = new HBox(8, search, next, copy, save);
        bar.setAlignment(Pos.CENTER_LEFT);
        return bar;
    }
    private static int find(String text, String needle, int start) {
        for (int i = start; i <= text.length() - needle.length(); i++)
            if (text.regionMatches(true, i, needle, 0, needle.length())) return i;
        return -1;
    }
    private OutputTools() {}
}
