package uicmd.ui;

import static uicmd.ui.AtlasView.*;
import java.util.stream.Collectors;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import uicmd.model.CommandEntry;
import uicmd.runner.CommandParser;

final class SavedCommandCell extends ListCell<CommandEntry> {
    private final Label title = label("", "row-title");
    private final Label code = label("", "code");
    private final Label category = label("", "tag");
    private final Label warning = label("OS-specific", "warning");
    private final VBox details = new VBox(4, title, code);
    private final HBox line = row(icon("M1 1 H2 M1 7 H2 M1 13 H2 M7 1 H8 M7 7 H8 M7 13 H8"), details, warning, category);

    SavedCommandCell(ListView<CommandEntry> list) {
        details.setMinWidth(0);
        HBox.setHgrow(details, Priority.ALWAYS);
        category.setMaxWidth(150);
        warning.managedProperty().bind(warning.visibleProperty());
        line.prefWidthProperty().bind(list.widthProperty().subtract(60));
        line.setMaxWidth(Region.USE_PREF_SIZE);
    }

    @Override protected void updateItem(CommandEntry item, boolean empty) {
        super.updateItem(item, empty);
        if (empty || item == null) {
            setGraphic(null);
            setAccessibleText(null);
            setTooltip(null);
            return;
        }
        String command = item.commandLine().stream().map(CommandParser::format).collect(Collectors.joining(" "));
        title.setText((item.favorite() ? "★  " : "") + item.description());
        code.setText(command);
        category.setText(item.category());
        warning.setVisible(CommandView.osSpecific(item));
        setGraphic(line);
        setAccessibleText(title.getText() + ", " + command + ", " + item.category()
                + (warning.isVisible() ? ", OS-specific" : ""));
        setTooltip(new Tooltip(getAccessibleText()));
    }
}
