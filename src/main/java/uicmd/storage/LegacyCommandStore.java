package uicmd.storage;

import uicmd.model.CommandEntry;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.ArrayList;
import java.util.List;

/** Reads the legacy commands file without modifying it. */
final class LegacyCommandStore {
    private final Path file;
    LegacyCommandStore(Path file) { this.file = file; }

    List<CommandEntry> load() throws IOException {
        List<String> lines;
        try {
            lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        } catch (NoSuchFileException absent) {
            return List.of();
        }
        List<CommandEntry> entries = new ArrayList<>();
        int number = 0;
        for (String line : lines) {
            number++;
            if (line.isBlank()) continue;
            String[] fields = line.split("\\t", -1);
            if (fields.length < 2 || fields[1].isBlank())
                throw new IOException("Invalid command record on line " + number);
            List<String> args = new ArrayList<>();
            for (int i = 1; i < fields.length; i++) args.add(decode(fields[i]));
            entries.add(new CommandEntry(decode(fields[0]), List.copyOf(args)));
        }
        return entries;
    }

    static String decode(String s) {
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length()) {
                char next = s.charAt(i + 1);
                if (next == 't' || next == 'n' || next == 'r' || next == '\\') {
                    i++;
                    result.append(switch (next) {
                        case 't' -> '\t'; case 'n' -> '\n'; case 'r' -> '\r'; default -> '\\';
                    });
                    continue;
                }
            }
            result.append(c);
        }
        return result.toString();
    }
}
