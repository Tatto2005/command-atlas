package uicmd.ui;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import uicmd.storage.CommandStore;
import uicmd.storage.HistoryStore;
import java.io.IOException;
import java.nio.file.*;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class HistoryPrivacyTest {
    @TempDir Path home;

    @Test void clearingHistoryDoesNotRemoveSavedCommandsOrBackups() throws IOException {
        var history = new HistoryStore(home.resolve("history.json"));
        var names = List.of("commands.json", "commands.json.bak", "commands.txt");
        for (String name : names) Files.writeString(home.resolve(name), "unchanged");
        history.append(new HistoryStore.Entry("now", "sample", "Exit 0", "private"));
        history.clear();
        history.clear();
        assertTrue(history.load().isEmpty());
        assertFalse(Files.exists(home.resolve("history.json")));
        for (String name : names) assertEquals("unchanged", Files.readString(home.resolve(name)));
    }

    @Test void clearRefusesUnexpectedDirectory() throws IOException {
        Path unexpected = Files.createDirectory(home.resolve("history.json"));
        assertThrows(IOException.class, new HistoryStore(unexpected)::clear);
        assertTrue(Files.isDirectory(unexpected));
    }

    @Test void pauseAndResumeNeverRecordRunsAcrossPrivacyChanges() {
        var recording = new HistoryWindow.Recording(true);
        long active = recording.begin();
        assertTrue(recording.accepts(active));
        recording.setEnabled(false);
        long paused = recording.begin();
        assertFalse(recording.accepts(active));
        assertFalse(recording.accepts(paused));
        recording.setEnabled(true);
        assertFalse(recording.accepts(active));
        assertFalse(recording.accepts(paused));
        long resumed = recording.begin();
        assertTrue(recording.accepts(resumed));
        recording.invalidate();
        assertFalse(recording.accepts(resumed));
        assertTrue(recording.accepts(recording.begin()));
    }

    @Test void emptySavedListIsDistinctFromFirstLaunch() throws IOException {
        var store = new CommandStore(home.resolve("commands.txt"));
        assertFalse(store.hasSavedList());
        store.save(List.of());
        assertTrue(store.hasSavedList());
        assertTrue(store.load().isEmpty());
    }
}
