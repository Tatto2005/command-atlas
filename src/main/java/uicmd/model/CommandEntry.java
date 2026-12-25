package uicmd.model;

import java.util.List;
import java.util.Map;

public record CommandEntry(String description, List<String> commandLine, String category,
                           boolean favorite, String workingDirectory, Map<String, String> environment,
                           int timeoutSeconds, boolean confirmRun) {
    public CommandEntry {
        if (description == null || commandLine == null) throw new IllegalArgumentException("Invalid command");
        commandLine = List.copyOf(commandLine);
        category = category == null || category.isBlank() ? "General" : category.trim();
        workingDirectory = workingDirectory == null ? "" : workingDirectory.trim();
        environment = environment == null ? Map.of() : Map.copyOf(environment);
        if (timeoutSeconds < 0) throw new IllegalArgumentException("Timeout cannot be negative");
    }
    public CommandEntry(String description, List<String> commandLine) {
        this(description, commandLine, "General", false, "", Map.of(), 0, false);
    }
    public CommandEntry withFavorite(boolean value) {
        return new CommandEntry(description, commandLine, category, value, workingDirectory, environment, timeoutSeconds, confirmRun);
    }
    @Override public String toString() {
        return description + "   ›   " + String.join(" ", commandLine);
    }
}
