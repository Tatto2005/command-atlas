package uicmd;

import org.junit.jupiter.api.Test;
import uicmd.catalog.CommandCatalog;
import java.util.HashSet;
import java.util.Locale;
import static org.junit.jupiter.api.Assertions.*;

class CommandCatalogTest {
    @Test void libraryContainsValidUniqueEntriesForEachSystem() throws Exception {
        var commands = CommandCatalog.load();
        assertTrue(commands.size() >= 150);
        var keys = new HashSet<String>();
        for (var command : commands) {
            assertFalse(command.description().isBlank());
            assertFalse(command.example().isBlank());
            for (String os : new String[]{"Windows", "Linux", "macOS"}) {
                if (command.supports(os))
                    assertTrue(keys.add(command.name().toLowerCase(Locale.ROOT) + ":" + os),
                            "Duplicate entry: " + command.name() + " on " + os);
            }
        }
        for (String os : new String[]{"Windows", "Linux", "macOS"})
            assertTrue(commands.stream().filter(c -> c.supports(os)).count() >= 40, os);
    }

    @Test void searchMatchesAnyPositionAndIsCaseInsensitive() throws Exception {
        var commands = CommandCatalog.load();
        var ipconfig = commands.stream().filter(c -> c.name().equals("ipconfig")).findFirst().orElseThrow();
        assertTrue(ipconfig.matches("CONFIG"));
        assertTrue(ipconfig.matches("network"));
        assertFalse(ipconfig.supports("macOS"));
        assertTrue(ipconfig.supports("Windows"));
        assertTrue(commands.stream().filter(c -> c.name().equals("ping") && c.supports("Windows"))
                .allMatch(c -> c.example().contains("-n")));
        assertTrue(commands.stream().filter(c -> c.name().equals("ping") && c.supports("Linux"))
                .allMatch(c -> c.example().contains("-c")));
    }
}
