package uicmd.catalog;

import java.util.Locale;

public record CatalogCommand(String name, String systems, String category, String description,
                             String example, String note) {
    public boolean supports(String system) {
        return system.equals("All") || systems.contains(switch (system) {
            case "Windows" -> "W";
            case "Linux" -> "L";
            case "macOS" -> "M";
            default -> "?";
        });
    }

    public boolean matches(String query) {
        String term = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        return term.isEmpty() || searchText().contains(term);
    }

    public String searchText() {
        return (name + " " + category + " " + description + " " + example + " " + note)
                .toLowerCase(Locale.ROOT);
    }

    public String systemNames() {
        var names = new java.util.ArrayList<String>();
        if (systems.contains("W")) names.add("Windows");
        if (systems.contains("L")) names.add("Linux");
        if (systems.contains("M")) names.add("macOS");
        return String.join(", ", names);
    }
}
