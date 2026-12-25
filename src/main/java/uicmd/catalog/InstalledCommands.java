package uicmd.catalog;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.Stream;
import uicmd.platform.PlatformSupport.OS;

/** Discovers local command filenames without executing them. */
public final class InstalledCommands {
    public static List<CatalogCommand> discover(List<Path> directories, OS os, List<CatalogCommand> reference) {
        String system = switch (os) { case WINDOWS -> "Windows"; case LINUX -> "Linux"; case MAC -> "macOS"; };
        String code = switch (os) { case WINDOWS -> "W"; case LINUX -> "L"; case MAC -> "M"; };
        Set<String> known = new HashSet<>();
        for (var command : reference) {
            if (command.supports(system)) known.add(normalize(command.name().split(" ", 2)[0], os));
        }
        List<CatalogCommand> found = new ArrayList<>();
        for (Path directory : directories) {
            try (Stream<Path> files = Files.list(directory)) {
                files.filter(Files::isRegularFile).limit(20000).forEach(file -> {
                    String name = file.getFileName().toString();
                    boolean executable = os == OS.WINDOWS
                            ? name.toLowerCase(Locale.ROOT).matches(".*\\.(exe|com|cmd|bat)")
                            : Files.isExecutable(file);
                    if (!executable || !known.add(normalize(name, os))) return;
                    found.add(new CatalogCommand(name, code, "Installed locally",
                            "An executable found on this computer's command path.", name,
                            "Description unavailable. Check the tool's documentation before running it."));
                });
            } catch (IOException | SecurityException ignored) {
                // Some PATH directories may be inaccessible or no longer exist.
            }
        }
        return List.copyOf(found);
    }
    private static String normalize(String name, OS os) {
        return os == OS.WINDOWS ? name.toLowerCase(Locale.ROOT).replaceFirst("\\.(exe|com|cmd|bat)$", "") : name;
    }
    private InstalledCommands() {}
}
