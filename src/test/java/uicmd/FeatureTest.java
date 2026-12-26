package uicmd;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import uicmd.model.CommandEntry;
import uicmd.runner.*;
import uicmd.storage.*;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

class FeatureTest {
    @TempDir Path temp;

    @Test void parametersAreLiteralAndOrdered() {
        assertEquals(List.of("host", "port"), CommandParameters.names(List.of("{host}", "{port}:{host}")));
        assertEquals("$1 & x", CommandParameters.expand("{host}", Map.of("host", "$1 & x")));
        assertThrows(IllegalArgumentException.class, () -> CommandParameters.expand("{host}", Map.of()));
        assertTrue(CommandParameters.risky(List.of("rm", "file")));
        assertFalse(CommandParameters.risky(List.of("echo", "hello")));
    }
    @Test void readsVersionOneAndExportsAllSettings() throws Exception {
        Path legacy = temp.resolve("commands.txt");
        Files.writeString(temp.resolve("commands.json"), "{\"version\":1,\"commands\":[{\"description\":\"Old\",\"commandLine\":[\"echo\",\"hi\"]}]}");
        CommandStore store = new CommandStore(legacy);
        assertEquals(List.of(new CommandEntry("Old", List.of("echo", "hi"))), store.load());
        var entry = new CommandEntry("Build", List.of("echo", "{host}"), "Builds", true,
                temp.toString(), Map.of("MODE", "test"), 12, true);
        store.save(List.of(entry));
        assertEquals(List.of(entry), store.load());
        Path export = temp.resolve("export.json");
        store.writePortable(export, List.of(entry));
        assertEquals(List.of(entry), store.readPortable(export));
        assertThrows(IOException.class, () -> store.writePortable(temp.resolve("commands.json"), List.of(entry)));
    }
    @Test void historyIsBoundedAndCorruptionIsPreserved() throws Exception {
        Path file = temp.resolve("history.json");
        HistoryStore history = new HistoryStore(file);
        history.append(new HistoryStore.Entry("0", "first", "Exit 0", "x".repeat(110000)));
        assertEquals(100000, history.load().getFirst().output().length());
        for (int i = 1; i <= 50; i++) history.append(new HistoryStore.Entry("" + i, "run", "Exit 0", ""));
        assertEquals(50, history.load().size());
        assertEquals("50", history.load().getFirst().time());
        Files.writeString(file, "{broken");
        assertThrows(IOException.class, () -> history.append(new HistoryStore.Entry("x", "x", "x", "")));
        assertEquals("{broken", Files.readString(file));
    }
    @Test void executesWithDirectoryAndEnvironment() throws Exception {
        CommandRunner runner = new CommandRunner();
        CountDownLatch done = new CountDownLatch(1);
        StringBuffer output = new StringBuffer();
        runner.run(PhaseOneTest.helper("settings"), new RunSettings(temp.toString(), Map.of("UICMD_TEST_VALUE", "value"), 20),
                StandardCharsets.UTF_8, output::append, (c, e) -> done.countDown());
        try {
            assertTrue(done.await(20, TimeUnit.SECONDS));
            String[] values = output.toString().split("\\|", 2);
            assertEquals(2, values.length, output.toString());
            assertEquals("value", values[0]);
            assertTrue(Files.isSameFile(temp, Path.of(values[1])), output.toString());
        } finally { runner.cancel(); }
    }
    @Test void timeoutCancelsRun() throws Exception {
        CommandRunner runner = new CommandRunner();
        CountDownLatch done = new CountDownLatch(1);
        runner.run(PhaseOneTest.helper("sleep"), new RunSettings("", Map.of(), 1), StandardCharsets.UTF_8,
                s -> {}, (c, e) -> done.countDown());
        try {
            assertTrue(done.await(15, TimeUnit.SECONDS));
            assertTrue(runner.timedOut());
            assertTrue(runner.cancelled());
        } finally { runner.cancel(); }
    }
}
