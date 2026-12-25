package uicmd;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import uicmd.catalog.CatalogCommand;
import uicmd.catalog.InstalledCommands;
import uicmd.platform.PlatformSupport.OS;
import static org.junit.jupiter.api.Assertions.*;

class InstalledCommandsTest {
    @TempDir Path directory;

    @Test void windowsDiscoveryFindsExecutablesWithoutDuplicatingReference() throws Exception {
        Files.writeString(directory.resolve("known.exe"), "");
        Files.writeString(directory.resolve("extra.exe"), "");
        Files.writeString(directory.resolve("notes.txt"), "");
        var reference = List.of(new CatalogCommand("known", "W", "System", "Known", "known", ""));
        var found = InstalledCommands.discover(List.of(directory), OS.WINDOWS, reference);
        assertEquals(1, found.size());
        assertEquals("extra.exe", found.getFirst().name());
        assertTrue(found.getFirst().supports("Windows"));
    }
}
