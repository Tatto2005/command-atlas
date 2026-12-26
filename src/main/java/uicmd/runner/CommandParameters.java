package uicmd.runner;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import uicmd.model.CommandEntry;

public final class CommandParameters {
    private static final Pattern PLACEHOLDER = Pattern.compile("\\{([A-Za-z][A-Za-z0-9_]*)}");
    public static List<String> names(CommandEntry entry) {
        var fields = new ArrayList<>(entry.commandLine());
        fields.add(entry.workingDirectory());
        fields.addAll(entry.environment().values());
        return names(fields);
    }
    public static List<String> names(Collection<String> values) {
        Set<String> names = new LinkedHashSet<>();
        for (String value : values) {
            Matcher matcher = PLACEHOLDER.matcher(value);
            while (matcher.find()) names.add(matcher.group(1));
        }
        return List.copyOf(names);
    }
    public static String expand(String value, Map<String, String> replacements) {
        Matcher matcher = PLACEHOLDER.matcher(value);
        StringBuilder result = new StringBuilder();
        while (matcher.find()) {
            String replacement = replacements.get(matcher.group(1));
            if (replacement == null) throw new IllegalArgumentException("Missing value: " + matcher.group(1));
            matcher.appendReplacement(result, Matcher.quoteReplacement(replacement));
        }
        return matcher.appendTail(result).toString();
    }
    public static boolean risky(List<String> args) {
        if (args.isEmpty()) return false;
        String name = args.getFirst().replace('\\', '/');
        name = name.substring(name.lastIndexOf('/') + 1).toLowerCase(Locale.ROOT).replaceFirst("\\.exe$", "");
        return Set.of("rm", "rmdir", "del", "erase", "format", "shutdown", "reboot", "mkfs", "diskpart",
                "reg", "chmod", "chown", "sudo", "sudoedit", "kill", "taskkill").contains(name);
    }
    private CommandParameters() {}
}
