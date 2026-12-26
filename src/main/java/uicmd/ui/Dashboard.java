package uicmd.ui;

import static uicmd.ui.AtlasView.*;
import java.util.*;
import javafx.beans.value.ObservableBooleanValue;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import uicmd.model.CommandEntry;

/** Both layouts use the same search, collection and favorite filters. */
final class Dashboard {
    final TextField search = new TextField();
    final ComboBox<String> collection = new ComboBox<>();
    final CheckBox favorites = new CheckBox("Favorites");
    final VBox sidebar = new VBox(4);
    final Label heading = label("Saved commands", "heading");
    final HBox filters;
    final CommandView options = new CommandView(this::update);
    private final Button clear = new Button("Reset");
    private final CommandDrag drag;
    private final VBox folders = new VBox(3);
    private final Button all;
    private final Button starred;
    private final Runnable changed;
    private final Map<String, Button> links = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
    private boolean refreshing;

    Dashboard(Runnable changed, Runnable history, Runnable library, Runnable help, CommandDrag drag) {
        this.drag = drag;
        this.changed = changed;
        search.setPromptText("Search commands");
        search.setAccessibleHelp("Search saved commands");
        search.setMinWidth(80);
        HBox.setHgrow(search, Priority.ALWAYS);
        describeChoice(collection, "Filter by collection");
        collection.setPrefWidth(166);
        clear.setOnAction(e -> reset());
        filters = row(search, collection, favorites, options.menu, clear);
        all = link("All commands", "M1 2 H7 V8 H1 Z M11 2 H17 V8 H11 Z M1 12 H7 V18 H1 Z M11 12 H17 V18 H11 Z",
                () -> select(null, false));
        starred = link("Favorites", "M10 1 L13 7 L19 8 L14 13 L15 19 L10 16 L4 19 L5 13 L1 8 L7 7 Z",
                () -> select(null, true));
        ScrollPane scroll = new ScrollPane(folders);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setMinHeight(40);
        VBox.setVgrow(scroll, Priority.ALWAYS);
        sidebar.getStyleClass().add("sidebar");
        sidebar.setPrefWidth(228);
        sidebar.setMinWidth(228);
        sidebar.setMaxWidth(228);
        sidebar.getChildren().addAll(label("WORKSPACE", "caption"), all, starred,
                link("History", "M9 1 A8 8 0 1 0 9.01 1 M9 5 V10 L13 12", history),
                link("Command library", "M1 2 Q6 1 10 4 Q14 1 19 2 V16 Q14 15 10 18 Q6 15 1 16 Z M10 4 V18", library),
                label("COLLECTIONS", "caption"), scroll,
                link("Getting started", "M10 1 A9 9 0 1 0 10.01 1 M7 7 Q7 4 10 4 Q15 5 10 10 V11 M10 15 V15.2", help));
        search.textProperty().addListener((o, a, b) -> {
            if (refreshing) return;
            clear.setDisable(manual() && b.isEmpty());
            changed.run();
        });
        collection.getSelectionModel().selectedIndexProperty().addListener((o, a, b) -> update());
        favorites.selectedProperty().addListener((o, a, b) -> update());
    }

    private Button link(String text, String shape, Runnable action) {
        Button button = new Button(text, icon(shape));
        button.setMinWidth(0);
        button.setMaxWidth(Double.MAX_VALUE);
        button.setOnAction(e -> action.run());
        return button;
    }

    void adapt(Region root, HBox shortcuts) {
        var compact = root.widthProperty().lessThan(900);
        showWhen(sidebar, compact.not());
        showWhen(shortcuts, compact);
        showWhen(collection, compact);
        showWhen(favorites, compact);
    }

    private void showWhen(Region node, ObservableBooleanValue condition) {
        node.visibleProperty().bind(condition);
        node.managedProperty().bind(condition);
    }

    String current() {
        int index = collection.getSelectionModel().getSelectedIndex();
        return index > 0 && index < collection.getItems().size() ? collection.getItems().get(index) : null;
    }

    boolean manual() {
        return options.defaults() && current() == null && !favorites.isSelected() && search.getText().isBlank();
    }

    void reset() {
        refreshing = true;
        options.reset();
        select(null, false);
    }

    void select(String name, boolean onlyFavorites) {
        refreshing = true;
        search.clear();
        favorites.setSelected(onlyFavorites);
        collection.getSelectionModel().selectFirst();
        for (int i = 1; i < collection.getItems().size(); i++) {
            if (collection.getItems().get(i).equalsIgnoreCase(name)) collection.getSelectionModel().select(i);
        }
        refreshing = false;
        update();
    }

    void refresh(List<CommandEntry> items) {
        String active = current();
        refreshing = true;
        links.clear();
        folders.getChildren().clear();
        collection.getItems().setAll("All collections");
        collection.getSelectionModel().selectFirst();
        Set<String> names = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        items.forEach(item -> names.add(item.category()));
        for (String name : names) {
            Button button = link(name, "M1 4 H8 L10 7 H19 V18 H1 Z", () -> select(name, false));
            button.setTooltip(new Tooltip("Drop a command here to move it to " + name));
            drag.folder(button, name);
            folders.getChildren().add(button);
            links.put(name, button);
            collection.getItems().add(name);
            if (name.equalsIgnoreCase(active)) collection.getSelectionModel().selectLast();
        }
        refreshing = false;
        update();
    }

    private void update() {
        if (refreshing) return;
        String active = current();
        boolean only = favorites.isSelected();
        options.describe();
        clear.setDisable(manual() && search.getText().isEmpty());
        heading.setText(active == null ? only ? "Favorites" : "Saved commands" : active + (only ? " · Favorites" : ""));
        heading.setMinWidth(0);
        heading.setTooltip(active == null ? null : new Tooltip(active));
        highlight(all, active == null && !only);
        highlight(starred, only);
        links.forEach((name, button) -> highlight(button, name.equalsIgnoreCase(active)));
        changed.run();
    }

    private void highlight(Button button, boolean active) {
        button.pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("active"), active);
        button.setAccessibleText(button.getText() + (active ? ", selected" : ""));
    }
}
