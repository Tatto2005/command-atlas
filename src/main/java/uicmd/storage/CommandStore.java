package uicmd.storage;

import tools.jackson.databind.json.JsonMapper;
import uicmd.model.CommandEntry;
import java.io.IOException;
import java.nio.file.*;
import java.util.List;

/** Versioned JSON storage with non-destructive migration from commands.txt. */
public final class CommandStore {
    public record Document(int version, List<CommandEntry> commands) {}
    private static final int VERSION = 2;
    private final JsonMapper mapper = JsonMapper.builder().build();
    private final Path legacy;
    private final Path json;

    public CommandStore(Path legacy) {
        this.legacy = legacy;
        String name = legacy.getFileName().toString();
        this.json = legacy.resolveSibling(name.replaceFirst("\\.txt$", "") + ".json");
    }

    public List<CommandEntry> load() throws IOException {
        byte[] bytes;
        try {
            bytes = Files.readAllBytes(json);
        } catch (NoSuchFileException missingJson) {
            try {
                Files.readAttributes(legacy, java.nio.file.attribute.BasicFileAttributes.class);
            } catch (NoSuchFileException missingLegacy) {
                return List.of();
            }
            List<CommandEntry> migrated = new LegacyCommandStore(legacy).load();
            save(migrated);
            return migrated;
        }
        return decode(bytes);
    }
    public List<CommandEntry> readPortable(Path file) throws IOException {
        return decode(Files.readAllBytes(file));
    }
    public void writePortable(Path file, List<CommandEntry> entries) throws IOException {
        validate(new Document(VERSION, entries));
        byte[] bytes;
        try {
            bytes = mapper.writeValueAsBytes(new Document(VERSION, entries));
            if (!decode(bytes).equals(entries)) throw new IOException("Export verification failed");
        } catch (RuntimeException ex) {
            throw new IOException("Could not export commands", ex);
        }
        Path target = file.toAbsolutePath().normalize();
        if (target.equals(json.toAbsolutePath().normalize()) || target.equals(legacy.toAbsolutePath().normalize())
                || target.equals(json.resolveSibling(json.getFileName() + ".bak").toAbsolutePath().normalize())
                || target.equals(legacy.resolveSibling("history.json").toAbsolutePath().normalize()))
            throw new IOException("Choose a file outside the application command store");
        Path temp = Files.createTempFile(target.getParent(), "export-", ".tmp");
        try {
            Files.write(temp, bytes);
            Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally { Files.deleteIfExists(temp); }
    }

    public void save(List<CommandEntry> entries) throws IOException {
        byte[] bytes;
        try {
            validate(new Document(VERSION, entries));
            bytes = mapper.writeValueAsBytes(new Document(VERSION, entries));
            if (!decode(bytes).equals(entries)) throw new IOException("JSON round-trip failed");
        } catch (RuntimeException ex) {
            throw new IOException("Could not encode commands", ex);
        }
        Path directory = json.toAbsolutePath().getParent();
        Files.createDirectories(directory);
        Path temp = Files.createTempFile(directory, "commands-", ".tmp");
        Path backupTemp = null;
        try {
            Files.write(temp, bytes);
            if (!decode(Files.readAllBytes(temp)).equals(entries)) throw new IOException("Written JSON failed verification");
            boolean previousJson;
            try {
                Files.readAttributes(json, java.nio.file.attribute.BasicFileAttributes.class);
                previousJson = true;
            } catch (NoSuchFileException absent) {
                previousJson = false;
            }
            if (previousJson) {
                backupTemp = Files.createTempFile(directory, "backup-", ".tmp");
                Files.copy(json, backupTemp, StandardCopyOption.REPLACE_EXISTING);
                Files.move(backupTemp, json.resolveSibling(json.getFileName() + ".bak"),
                        StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            }
            Files.move(temp, json, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temp);
            if (backupTemp != null) Files.deleteIfExists(backupTemp);
        }
    }

    private List<CommandEntry> decode(byte[] bytes) throws IOException {
        try {
            Document doc = mapper.readValue(bytes, Document.class);
            validate(doc);
            return List.copyOf(doc.commands());
        } catch (RuntimeException ex) {
            throw new IOException("Invalid command JSON", ex);
        }
    }
    private static void validate(Document doc) throws IOException {
        if (doc == null || (doc.version() != 1 && doc.version() != VERSION)) throw new IOException("Unsupported command storage version");
        if (doc.commands() == null) throw new IOException("Missing commands");
        for (CommandEntry entry : doc.commands()) {
            if (entry == null || entry.description() == null || entry.commandLine() == null
                    || entry.commandLine().isEmpty() || entry.commandLine().getFirst().isBlank())
                throw new IOException("Invalid command entry");
        }
    }
}
