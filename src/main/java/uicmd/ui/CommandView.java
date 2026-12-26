package uicmd.ui;

import java.util.*;
import javafx.scene.control.*;
import uicmd.model.CommandEntry;
import uicmd.platform.PlatformSupport;
import uicmd.runner.CommandParameters;

/** View-only options. Changing these never rewrites the saved list. */
final class CommandView {
    final MenuButton menu = new MenuButton("Filter & sort");
    private final ToggleGroup order = new ToggleGroup();
    private final RadioMenuItem manual;
    private final CheckMenuItem parameters = new CheckMenuItem("Has parameters");
    private final CheckMenuItem confirmation = new CheckMenuItem("Confirmation enabled");
    private final CheckMenuItem specific = new CheckMenuItem("OS-specific");
    private final List<CheckMenuItem> conditions = List.of(parameters, confirmation, specific);

    CommandView(Runnable changed) {
        menu.getStyleClass().add("view-options");
        menu.setMaxWidth(168);
        manual = sort("Saved order", null);
        manual.setSelected(true);
        Comparator<CommandEntry> names = Comparator.comparing(CommandEntry::description, String.CASE_INSENSITIVE_ORDER);
        sort("Name A–Z", names);
        sort("Name Z–A", names.reversed());
        sort("Collection", Comparator.comparing(CommandEntry::category, String.CASE_INSENSITIVE_ORDER).thenComparing(names));
        menu.getItems().add(new SeparatorMenuItem());
        menu.getItems().addAll(conditions);
        order.selectedToggleProperty().addListener((o, before, after) -> changed.run());
        for (var option : conditions) option.selectedProperty().addListener((o, before, after) -> changed.run());
    }

    private RadioMenuItem sort(String label, Comparator<CommandEntry> comparator) {
        RadioMenuItem option = new RadioMenuItem(label);
        option.setUserData(comparator);
        option.setToggleGroup(order);
        menu.getItems().add(option);
        return option;
    }

    @SuppressWarnings("unchecked")
    Comparator<CommandEntry> comparator() {
        Toggle selected = order.getSelectedToggle();
        return selected == null ? null : (Comparator<CommandEntry>) selected.getUserData();
    }

    boolean defaults() { return comparator() == null && conditions.stream().noneMatch(CheckMenuItem::isSelected); }

    void reset() {
        manual.setSelected(true);
        conditions.forEach(option -> option.setSelected(false));
    }

    boolean includes(CommandEntry entry) {
        if (confirmation.isSelected() && !entry.confirmRun()) return false;
        if (specific.isSelected() && !osSpecific(entry)) return false;
        if (!parameters.isSelected()) return true;
        return !CommandParameters.names(entry).isEmpty();
    }

    static boolean osSpecific(CommandEntry entry) {
        return Arrays.stream(PlatformSupport.OS.values())
                .anyMatch(os -> !PlatformSupport.portabilityWarning(os, entry.commandLine()).isEmpty());
    }

    void describe() {
        List<String> labels = new ArrayList<>();
        if (comparator() != null) labels.add(((RadioMenuItem) order.getSelectedToggle()).getText());
        for (var condition : conditions) if (condition.isSelected()) labels.add(condition.getText());
        menu.setText(labels.isEmpty() ? "Filter & sort" : labels.size() == 1 && labels.getFirst().length() <= 14
                ? labels.getFirst() : "Options (" + labels.size() + ")");
        menu.setTooltip(new Tooltip(labels.isEmpty() ? "Sort or narrow the saved list" : String.join(", ", labels)));
    }
}
