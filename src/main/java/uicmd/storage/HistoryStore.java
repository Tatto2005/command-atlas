package uicmd.storage;

import tools.jackson.databind.json.JsonMapper;
import java.io.IOException;
import java.nio.file.*;
import java.util.ArrayList;
import java.util.List;

/** Bounded local run history. Output may contain sensitive information. */
public final class HistoryStore {
    public record Entry(String time, String description, String status, String output) {
        public Entry {
            output = output == null ? "" : output;
            if (output.length() > 100000) output = output.substring(output.length() - 100000);
        }
        @Override public String toString() { return time + "  " + description + "  (" + status + ")"; }
    }
    private final Path file;
    private final JsonMapper mapper = JsonMapper.builder().build();
    public HistoryStore(Path file) { this.file = file; }
    public synchronized void clear() throws IOException {
        if (Files.isDirectory(file, LinkOption.NOFOLLOW_LINKS))
            throw new IOException("Expected a history file, found a directory.");
        Files.deleteIfExists(file);
    }
    public synchronized List<Entry> load() throws IOException {
        try {
            return List.of(mapper.readValue(Files.readAllBytes(file), Entry[].class));
        } catch (NoSuchFileException absent) {
            return List.of();
        } catch (RuntimeException ex) {
            throw new IOException("Invalid run history", ex);
        }
    }
    public synchronized void append(Entry entry) throws IOException {
        List<Entry> entries = new ArrayList<>();
        entries.add(entry);
        entries.addAll(load());
        if (entries.size() > 50) entries.subList(50, entries.size()).clear();
        Path directory = file.toAbsolutePath().getParent();
        Files.createDirectories(directory);
        Path temp = Files.createTempFile(directory, "history-", ".tmp");
        try {
            Files.write(temp, mapper.writeValueAsBytes(entries));
            Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (RuntimeException ex) {
            throw new IOException("Could not encode history", ex);
        } finally { Files.deleteIfExists(temp); }
    }
}
