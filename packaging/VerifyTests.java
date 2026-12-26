import java.nio.file.*;
import java.util.*;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Element;

/** Check Maven's native test coverage before CI accepts an installer. Run with JDK 25. */
final class VerifyTests {
    private static final String FINDER = "uicmd.PhaseOneTest.finderPathKeepsInheritedToolsAndAddsCommonInstallLocations";
    private static final String UNIX = "uicmd.InstalledCommandsTest.unixDiscoveryHonorsExecutePermissionWithoutRunningFiles";

    public static void main(String[] args) throws Exception {
        var reports = Path.of("target/surefire-reports");
        var parser = DocumentBuilderFactory.newDefaultInstance();
        parser.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        var reader = parser.newDocumentBuilder();
        String os = System.getProperty("os.name");
        var expectedSkips = switch (os) {
            case "Mac OS X" -> Set.<String>of();
            case "Linux" -> Set.of(FINDER);
            default -> {
                if (!os.startsWith("Windows")) throw new IllegalStateException("Unsupported OS " + os);
                yield Set.of(FINDER, UNIX);
            }
        };
        var required = new HashSet<>(Set.of(FINDER, UNIX));
        int passed = 0, skipped = 0, desktop = 0;
        try (var files = Files.newDirectoryStream(reports, "TEST-*.xml")) {
            for (var file : files) {
                var suite = reader.parse(file.toFile()).getDocumentElement();
                var tests = suite.getElementsByTagName("testcase");
                for (int i = 0; i < tests.getLength(); i++) {
                    var test = (Element)tests.item(i);
                    String owner = test.getAttribute("classname");
                    String id = owner + "." + test.getAttribute("name");
                    if (test.getElementsByTagName("error").getLength() + test.getElementsByTagName("failure").getLength() > 0)
                        throw new IllegalStateException("Failed test: " + id);
                    boolean skip = test.getElementsByTagName("skipped").getLength() > 0;
                    if (skip != expectedSkips.contains(id))
                        throw new IllegalStateException("Unexpected platform test status: " + id);
                    required.remove(id);
                    if (skip) skipped++;
                    else {
                        passed++;
                        if (owner.equals("uicmd.ui.DesktopTest")) desktop++;
                    }
                }
            }
        }
        if (desktop == 0) throw new IllegalStateException("Desktop test report missing or empty");
        if (!required.isEmpty())
            throw new IllegalStateException("Missing platform tests: " + required);
        String result = "JUnit on %s (%s) - %d passed, including %d desktop tests. %d platform skips.%n"
                .formatted(os, System.getProperty("os.arch"), passed, desktop, skipped);
        System.out.print(result);
        String summary = System.getenv("GITHUB_STEP_SUMMARY");
        if (summary != null) Files.writeString(Path.of(summary), result, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    }
}
