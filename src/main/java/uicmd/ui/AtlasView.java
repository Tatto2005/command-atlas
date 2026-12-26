package uicmd.ui;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.TextField;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;
import javafx.stage.Screen;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.stage.Stage;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.shape.SVGPath;

final class AtlasView {
    private static final Image LOGO = new Image(java.util.Objects.requireNonNull(
            AtlasView.class.getResource("command-atlas.png")).toExternalForm());

    static void brandWindow(Stage stage) {
        stage.getIcons().add(LOGO);
    }

    static Scene fittedScene(Stage stage, Parent root, double width, double height) {
        var owner = stage.getOwner();
        var screen = owner == null ? Screen.getPrimary()
                : Screen.getScreensForRectangle(owner.getX() + owner.getWidth() / 2,
                        owner.getY() + owner.getHeight() / 2, 1, 1).stream().findFirst().orElse(Screen.getPrimary());
        var bounds = screen.getVisualBounds();
        // JavaFX reports logical pixels. Reserve room for the native frame and title bar.
        return new Scene(root, Math.min(width, bounds.getWidth() - 32),
                Math.min(height, bounds.getHeight() - 56));
    }

    static void searchShortcuts(Scene scene, TextField search, Stage stage) {
        var escape = new KeyCodeCombination(KeyCode.ESCAPE);
        scene.getAccelerators().put(KeyCombination.keyCombination("Shortcut+F"), search::requestFocus);
        scene.getAccelerators().put(escape, stage::close);
        // TextField consumes Escape before scene accelerators see it.
        scene.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (scene.getFocusOwner() == search && escape.match(event)) {
                event.consume();
                stage.close();
            }
        });
    }

    // Keep dialog actions reachable on short screens, including at high display scales.
    static ScrollPane formViewport(Region form) {
        var scroll = new ScrollPane(form);
        scroll.setFitToWidth(true);
        scroll.setFocusTraversable(false);
        scroll.getStyleClass().add("form-viewport");
        scroll.setMaxHeight(Math.max(160, Screen.getPrimary().getVisualBounds().getHeight() - 158));
        return scroll;
    }

    // A static accessibleText would replace the selection reported by the JavaFX skin.
    static void describeChoice(ComboBox<?> choice, String name) {
        choice.accessibleTextProperty().bind(javafx.beans.binding.Bindings.createStringBinding(
                () -> choice.getValue() == null ? name : name + ", " + choice.getValue(), choice.valueProperty()));
    }

    static Label label(String text, String style) {
        Label label = new Label(text);
        label.getStyleClass().add(style);
        return label;
    }

    static Region spacer() {
        Region space = new Region();
        HBox.setHgrow(space, Priority.ALWAYS);
        return space;
    }

    static HBox row(Node... nodes) {
        HBox row = new HBox(12, nodes);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    static SVGPath icon(String path) {
        SVGPath shape = new SVGPath();
        shape.setContent(path);
        shape.getStyleClass().add("icon");
        return shape;
    }

    static ImageView brand() {
        ImageView mark = new ImageView(LOGO);
        mark.setFitWidth(42);
        mark.setPreserveRatio(true);
        mark.setSmooth(true);
        return mark;
    }

    private AtlasView() {}
}
