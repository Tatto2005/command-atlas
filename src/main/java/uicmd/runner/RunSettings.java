package uicmd.runner;

import java.util.Map;

public record RunSettings(String directory, Map<String, String> environment, int timeoutSeconds) {
    public RunSettings {
        directory = directory == null ? "" : directory;
        environment = environment == null ? Map.of() : Map.copyOf(environment);
        if (timeoutSeconds < 0) throw new IllegalArgumentException("Negative timeout");
    }
    public static RunSettings defaults() { return new RunSettings("", Map.of(), 0); }
}
