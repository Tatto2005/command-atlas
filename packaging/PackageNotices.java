import java.io.IOException;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.ZipFile;

/** Stage notices and identify the actual dependency bytes included in the native image. */
public class PackageNotices {
    public static void main(String[] args) throws Exception {
        Path input = Path.of(args[0]);
        Path notices = Files.createDirectories(input.resolve("notices"));
        String fx = "25.0.1";
        Path sdk = Path.of("packaging/notices/openjfx-" + fx);
        for (String file : List.of("LICENSE", "ASSEMBLY_EXCEPTION", "ADDITIONAL_LICENSE_INFO",
                "jpeg_fx.md", "mesa3d.md", "pipewire.md")) {
            Path destination = Files.createDirectories(notices.resolve(sdk.getFileName()));
            Files.copy(sdk.resolve(file), destination.resolve(file), StandardCopyOption.REPLACE_EXISTING);
        }
        Files.copy(Path.of("packaging/notices/README.txt"), notices.resolve("README.txt"), StandardCopyOption.REPLACE_EXISTING);
        List<String> inventory = new ArrayList<>();
        try (var files = Files.list(input)) {
            for (Path file : files.filter(p -> p.toString().endsWith(".jar")).sorted().toList()) {
                String jar = file.getFileName().toString();
                var digest = MessageDigest.getInstance("SHA-256");
                try (var in = new java.security.DigestInputStream(Files.newInputStream(file), digest)) {
                    in.transferTo(java.io.OutputStream.nullOutputStream());
                }
                inventory.add(HexFormat.of().formatHex(digest.digest()) + "  " + jar);
                if (jar.startsWith("command-atlas-")) continue;
                if (jar.startsWith("javafx-")) {
                    if (!jar.matches("javafx-(base|graphics|controls)-" + java.util.regex.Pattern.quote(fx)
                            + "(-[a-z0-9-]+)?[.]jar")) throw new IOException("Review OpenJFX notices for " + jar);
                    continue;
                }
                if (!jar.startsWith("jna-") && !jar.startsWith("jackson-"))
                    throw new IOException("Review notices for new dependency " + jar);
                Path destination = Files.createDirectories(notices.resolve(jar.substring(0, jar.length() - 4)));
                try (var archive = new ZipFile(file.toFile())) {
                    if (archive.getEntry("META-INF/LICENSE") == null) throw new IOException("Missing license in " + jar);
                    for (var entry : Collections.list(archive.entries())) {
                        String name = entry.getName();
                        if (!name.matches("META-INF/[a-zA-Z0-9_.-]*(LICENSE|NOTICE)")) continue;
                        try (var in = archive.getInputStream(entry)) {
                            Files.copy(in, destination.resolve(name.substring(9)), StandardCopyOption.REPLACE_EXISTING);
                        }
                    }
                }
            }
        }
        Files.write(notices.resolve("jars.sha256"), inventory);
    }
}
