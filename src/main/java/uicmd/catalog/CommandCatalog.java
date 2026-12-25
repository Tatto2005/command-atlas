package uicmd.catalog;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Built-in offline reference. It never reads or changes the user's saved commands. */
public final class CommandCatalog {
    public static List<CatalogCommand> load() throws IOException {
        var stream = CommandCatalog.class.getResourceAsStream("commands.txt");
        if (stream == null) throw new IOException("Command library resource is missing.");
        var result = new ArrayList<CatalogCommand>();
        try (var reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            int number = 0;
            while ((line = reader.readLine()) != null) {
                number++;
                if (line.isBlank() || line.startsWith("#")) continue;
                String[] fields = line.split("\\|", 5);
                int noteStart = fields.length == 5 ? fields[4].lastIndexOf('|') : -1;
                if (noteStart < 0 || fields[0].isBlank() || !fields[1].matches("[WLM]+")
                        || fields[2].isBlank() || fields[3].isBlank() || fields[4].substring(0, noteStart).isBlank())
                    throw new IOException("Invalid command library row " + number);
                result.add(new CatalogCommand(fields[0], fields[1], fields[2], fields[3],
                        fields[4].substring(0, noteStart), fields[4].substring(noteStart + 1)));
            }
        }
        return List.copyOf(result);
    }
    private CommandCatalog() {}
}
