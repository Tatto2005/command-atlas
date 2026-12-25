package uicmd.runner;

import java.util.ArrayList;
import java.util.List;

/** UiCmd's editable argument syntax uses double quotes and escapes inside quotes. */
public final class CommandParser {
    public static String executable(String input) {
        String value = input.trim();
        if (value.isEmpty()) throw new IllegalArgumentException("Command is required");
        if (!value.startsWith("\"")) return value;
        List<String> parsed = parse(value);
        if (parsed.size() != 1 || parsed.getFirst().isBlank())
            throw new IllegalArgumentException("Enter one executable path");
        return parsed.getFirst();
    }
    public static List<String> parse(String input) {
        List<String> result = new ArrayList<>();
        StringBuilder token = new StringBuilder();
        boolean quoted = false, present = false;
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            if (quoted && c == '\\' && i + 1 < input.length()
                    && (input.charAt(i + 1) == '"' || input.charAt(i + 1) == '\\')) {
                token.append(input.charAt(++i));
                present = true;
            } else if (c == '"') {
                quoted = !quoted;
                present = true;
            } else if (!quoted && Character.isWhitespace(c)) {
                if (present) {
                    result.add(token.toString());
                    token.setLength(0);
                    present = false;
                }
            } else {
                token.append(c);
                present = true;
            }
        }
        if (quoted) throw new IllegalArgumentException("Unclosed double quote");
        if (present) result.add(token.toString());
        return result;
    }
    public static String format(String value) {
        if (value.isEmpty() || value.chars().anyMatch(c -> Character.isWhitespace(c) || c == '"' || c == '\\'))
            return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
        return value;
    }
    private CommandParser() {}
}
