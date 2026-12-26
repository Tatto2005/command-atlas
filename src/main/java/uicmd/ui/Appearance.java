package uicmd.ui;

import java.util.*;
import java.util.prefs.Preferences;
import javafx.scene.Node;
import javafx.scene.control.*;

/** Apply the same preferences to open windows without retaining closed ones. */
final class Appearance {
    private final Preferences prefs;
    private final Set<Node> roots = Collections.newSetFromMap(new WeakHashMap<>());
    private boolean light;
    private int size;
    private String accent;

    Appearance(Preferences prefs) {
        this.prefs = prefs;
        light = prefs.getBoolean("light", false);
        size = Math.clamp(prefs.getInt("fontSize", 14), 12, 16);
        accent = prefs.get("accent", "Mint");
        if (!List.of("Mint", "Blue", "Violet").contains(accent)) accent = "Mint";
    }

    void apply(Node root) {
        roots.add(root);
        update(root);
    }

    private void update(Node root) {
        var styles = root.getStyleClass();
        styles.removeAll("light", "blue", "violet");
        if (light) styles.add("light");
        if (!accent.equals("Mint")) styles.add(accent.toLowerCase(Locale.ROOT));
        root.setStyle("-fx-font-size: " + size + "px;");
    }

    private void save() {
        roots.forEach(this::update);
        prefs.putBoolean("light", light);
        prefs.putInt("fontSize", size);
        prefs.put("accent", accent);
    }

    void addTo(Menu view) {
        CheckMenuItem theme = new CheckMenuItem("Light theme");
        theme.setSelected(light);
        theme.setOnAction(e -> { light = theme.isSelected(); save(); });
        Menu font = new Menu("Text size");
        ToggleGroup sizes = new ToggleGroup();
        for (int n : new int[]{12, 14, 16}) {
            RadioMenuItem item = new RadioMenuItem(n == 12 ? "Small" : n == 14 ? "Standard" : "Large");
            item.setToggleGroup(sizes);
            item.setSelected(size == n);
            item.setOnAction(e -> { size = n; save(); });
            font.getItems().add(item);
        }
        Menu colors = new Menu("Accent color");
        ToggleGroup accents = new ToggleGroup();
        for (String color : List.of("Mint", "Blue", "Violet")) {
            RadioMenuItem item = new RadioMenuItem(color);
            item.setToggleGroup(accents);
            item.setSelected(accent.equals(color));
            item.setOnAction(e -> { accent = color; save(); });
            colors.getItems().add(item);
        }
        view.getItems().addAll(theme, font, colors);
    }
}
