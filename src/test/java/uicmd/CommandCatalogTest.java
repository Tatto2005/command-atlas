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
    }

    @Test void combinedSearchAndSystemFilterSelectTheRightPingExample() throws Exception {
        var commands = CommandCatalog.load();
        for (String os : new String[]{"Windows", "Linux", "macOS"}) {
            var matches = commands.stream().filter(c -> c.matches("  PiNg  ") && c.supports(os))
                    .filter(c -> c.name().equals("ping")).toList();
            assertEquals(1, matches.size(), os);
            assertTrue(matches.getFirst().example().contains(os.equals("Windows") ? "-n " : "-c "), os);
        }
    }

    @Test void examplePipesArePreservedAndSearchCoversExamplesAndNotes() throws Exception {
        var select = CommandCatalog.load().stream().filter(c -> c.name().equals("Select-Object"))
                .findFirst().orElseThrow();
        assertTrue(select.example().contains(" | Select-Object"));
        assertTrue(select.matches(" | SELECT-OBJECT"));
        assertTrue(select.matches(select.note().toUpperCase(Locale.ROOT)));
        assertFalse(select.note().isBlank());
        assertTrue(select.supports("All"));
        assertTrue(select.matches("  "));
        assertFalse(select.matches("no-such-command-or-term"));
    }
}
