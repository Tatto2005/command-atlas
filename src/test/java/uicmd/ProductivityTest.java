package uicmd;

import static org.junit.jupiter.api.Assertions.*;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.List;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import uicmd.model.CommandEntry;
import uicmd.runner.CommandRunner;
import uicmd.runner.RunSettings;
import uicmd.storage.CommandStore;

class ProductivityTest {
    @TempDir Path temp;

    private static List<CommandEntry> version(int number) {
        return List.of(new CommandEntry("Sample " + number, List.of("test", "value")));
    }

    @Test void rotatesThreeVersionsAndRestoresTheReviewedOne() throws Exception {
        var store = new CommandStore(temp.resolve("commands.txt"));
        for (int i = 1; i <= 6; i++) store.save(version(i));
        var files = store.backups();
        assertEquals(3, files.size());
        for (int i = 0; i < 3; i++) {
            assertEquals(version(5 - i), store.readPortable(files.get(i)));
            Path backup = files.get(i);
            assertThrows(IOException.class, () -> store.writePortable(backup, version(99)));
        }
        assertNull(store.restore(files.getLast(), version(3)));
        assertEquals(version(3), store.load());
        assertEquals(version(6), store.readPortable(files.getFirst()));
    }

    @Test void recoveryPreservesUnreadableDataAndLegacyFile() throws Exception {
        Path legacy = temp.resolve("commands.txt");
        var store = new CommandStore(legacy);
        store.save(version(1));
        store.save(version(2));
        Files.writeString(legacy, "original");
        Files.writeString(temp.resolve("commands.json"), "{broken");
        assertThrows(IOException.class, () -> store.save(version(3)));
        Path preserved = store.restore(store.backups().getFirst(), version(1));
        assertEquals("{broken", Files.readString(preserved));
        assertThrows(IOException.class, () -> store.writePortable(preserved, version(4)));
        assertEquals("original", Files.readString(legacy));
        assertEquals(version(1), store.load());
        assertEquals(version(1), store.readPortable(store.backups().getFirst()));
    }

    @Test void changedOrCorruptBackupCannotReplacePrimary() throws Exception {
        var store = new CommandStore(temp.resolve("commands.txt"));
        store.save(version(1));
        store.save(version(2));
        Path backup = store.backups().getFirst();
        assertThrows(IOException.class, () -> store.restore(backup, version(3)));
        Files.writeString(backup, "invalid");
        assertThrows(IOException.class, () -> store.restore(backup, version(1)));
        assertEquals(version(2), store.load());
    }

    @Test void interactiveInputPreservesLineOrderUnicodeBlankLinesAndEof() throws Exception {
        var runner = new CommandRunner();
        var done = new CompletableFuture<Integer>();
        var input = new CommandRunner.Input(message -> done.completeExceptionally(new IOException(message)));
        StringBuffer output = new StringBuffer();
        assertTrue(input.send("héllo 世界"));
        assertTrue(input.send(""));
        runner.run(PhaseOneTest.helper("lines"), RunSettings.defaults(), StandardCharsets.UTF_8, input, output::append,
                (code, error) -> done.complete(code));
        try {
            assertTrue(input.send("two words"));
            assertTrue(input.end());
            assertFalse(input.send("too late"));
            assertEquals(0, done.get(20, TimeUnit.SECONDS));
            assertEquals("received [héllo 世界]\nreceived []\nreceived [two words]\nend", output.toString());
        } finally { runner.cancel(); }
    }

    @Test void cancellationReleasesWaitingInteractiveRun() throws Exception {
        var runner = new CommandRunner();
        var done = new CountDownLatch(1);
        var ready = new CountDownLatch(1);
        var input = new CommandRunner.Input(message -> {});
        runner.run(PhaseOneTest.helper("lines"), RunSettings.defaults(), StandardCharsets.UTF_8, input,
                text -> ready.countDown(), (code, error) -> done.countDown());
        try {
            assertTrue(input.send("ready"));
            assertTrue(ready.await(15, TimeUnit.SECONDS));
        } finally { runner.cancel(); }
        assertTrue(done.await(15, TimeUnit.SECONDS));
        assertFalse(input.send("after stop"));
    }
}
