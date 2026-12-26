package uicmd;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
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

    @Test void pathOrderWinsAndForeignReferenceEntriesDoNotHideLocalTools() throws Exception {
        var second = Files.createDirectory(directory.resolve("other folder"));
        Files.createFile(directory.resolve("Tool.CMD"));
        Files.createFile(second.resolve("tool.exe"));
        Files.createFile(second.resolve("GIT.EXE"));
        Files.createDirectory(second.resolve("folder.bat"));
        var reference = List.of(
                new CatalogCommand("git status", "WLM", "Development", "Status", "git status", ""),
                new CatalogCommand("tool", "LM", "System", "Unix tool", "tool", ""));
        var found = InstalledCommands.discover(List.of(directory.resolve("missing"), directory, second),
                OS.WINDOWS, reference);
        assertEquals(1, found.size());
        var local = found.getFirst();
        assertEquals("Tool.CMD", local.name());
        assertEquals("Windows", local.systemNames());
        assertTrue(local.note().contains("unavailable"));
    }

    @Test
    @EnabledOnOs({org.junit.jupiter.api.condition.OS.LINUX, org.junit.jupiter.api.condition.OS.MAC})
    void unixDiscoveryHonorsExecutePermissionWithoutRunningFiles() throws Exception {
        var marker = directory.resolve("my tool.executed");
        var tool = Files.writeString(directory.resolve("my tool"), "#!/bin/sh\n: > \"$0.executed\"\n");
        assertTrue(tool.toFile().setExecutable(true, true));
        Files.createFile(directory.resolve("plain"));
        for (OS os : List.of(OS.LINUX, OS.MAC)) {
            var found = InstalledCommands.discover(List.of(directory), os, List.of());
            assertEquals(1, found.size());
            assertEquals("my tool", found.getFirst().name());
            assertEquals(os == OS.LINUX ? "Linux" : "macOS", found.getFirst().systemNames());
            assertFalse(Files.exists(marker));
        }
    }
}
