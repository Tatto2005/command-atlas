package uicmd.ui;

import static uicmd.ui.AtlasView.*;
import java.util.*;
import java.util.prefs.Preferences;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.input.KeyCombination;
import javafx.scene.layout.*;

final class Shortcuts {
    private static final String KEY = "shortcuts.v1";
    private static final List<String> DEFAULTS = List.of("F", "N", "E", "D", "Shift+H", "R", "Shift+Up", "Shift+Down");
    private static final List<String> CHOICES = choices();
    private final Preferences preferences;
    private final Map<String,Runnable> actions = new LinkedHashMap<>();
    private List<String> current;
    private Scene scene;

    Shortcuts(Preferences preferences) {
        this.preferences = preferences;
        var keys = List.of(preferences.get(KEY, "").split(",", -1));
        current = valid(keys) ? keys : DEFAULTS;
    }

    private static List<String> choices() {
        var choices = new ArrayList<String>();
        for (String key : "B D E F G H I J K L M N O P R S T U Y".split(" ")) {
            choices.add(key);
            choices.add("Shift+" + key);
        }
        choices.addAll(List.of("Shift+Up", "Shift+Down"));
        return List.copyOf(choices);
    }

    static boolean valid(List<String> keys) {
        return keys.size() == DEFAULTS.size() && CHOICES.containsAll(keys) && new HashSet<>(keys).size() == keys.size();
    }

    void add(String label, Runnable action) { actions.put(label, action); }
    private static KeyCombination combination(String value) {
        return KeyCombination.keyCombination("Shortcut+" + value);
    }

    void install(Scene scene) {
        this.scene = scene;
        int i = 0;
        for (Runnable action : actions.values()) scene.getAccelerators().put(combination(current.get(i++)), action);
    }

    void edit(Appearance appearance) {
        Dialog<ButtonType> dialog = App.styleDialog(new Dialog<>(), appearance);
        dialog.initOwner(scene.getWindow());
        dialog.setTitle("Keyboard shortcuts");
        GridPane grid = new GridPane();
        grid.setHgap(32);
        grid.setVgap(6);
        var fields = new ArrayList<ComboBox<String>>();
        for (String label : actions.keySet()) {
            ComboBox<String> field = new ComboBox<>();
            field.getItems().addAll(CHOICES);
            field.setConverter(new javafx.util.StringConverter<>() {
                public String toString(String value) { return value == null ? "" : combination(value).getDisplayText(); }
                public String fromString(String value) { throw new UnsupportedOperationException(); }
            });
            field.setValue(current.get(fields.size()));
            field.setPrefWidth(195);
            Label caption = new Label(label);
            caption.setLabelFor(field);
            grid.addRow(fields.size(), caption, field);
            fields.add(field);
        }
        Button defaults = new Button("Restore defaults");
        defaults.setOnAction(e -> {
            for (int i = 0; i < fields.size(); i++) fields.get(i).setValue(DEFAULTS.get(i));
        });
        Label warning = label("", "validation-error");
        dialog.getDialogPane().setContent(formViewport(new VBox(10,
                label("Dashboard shortcuts", "heading"), grid, warning, defaults)));
        ButtonType accept = new ButtonType("Save", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.CANCEL, accept);
        var save = dialog.getDialogPane().lookupButton(accept);
        save.getStyleClass().add("primary");
        for (var field : fields) field.valueProperty().addListener((obs, old, value) -> {
            boolean conflict = !valid(fields.stream().map(ComboBox::getValue).toList());
            save.setDisable(conflict);
            warning.setText(conflict ? "Choose a different shortcut for each action." : "");
        });
        if (dialog.showAndWait().orElse(ButtonType.CANCEL) != accept) return;
        var selected = fields.stream().map(ComboBox::getValue).toList();
        if (!valid(selected)) return;
        current.forEach(key -> scene.getAccelerators().remove(combination(key)));
        current = selected;
        install(scene);
        preferences.put(KEY, String.join(",", current));
    }
}
