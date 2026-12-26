package uicmd.ui;

import javafx.application.Application;
import uicmd.platform.PlatformSupport;
import uicmd.runner.CommandRunner;
import uicmd.storage.CommandStore;
import uicmd.model.CommandEntry;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** Classpath-friendly entry point for IDEs and packaged launchers. */
public final class Launcher {
    public static void main(String[] args) {
        if (args.length > 0 && args[0].equals("--self-test")) {
            if (args.length != 2) { System.err.println("Usage: --self-test <report-file>"); System.exit(2); }
            Path report = Path.of(args[1]).toAbsolutePath();
            try {
                if (App.class.getResource("uicmd.css") == null) throw new IllegalStateException("Missing stylesheet");
                if (javax.imageio.ImageIO.read(App.class.getResource("command-atlas.png")).getWidth() != 256)
                    throw new IllegalStateException("Invalid application icon");
                if (uicmd.catalog.CommandCatalog.load().isEmpty()) throw new IllegalStateException("Empty command library");
                Path directory = Files.createTempDirectory(report.getParent(), "atlas-check-");
                Path json = directory.resolve("commands.json");
                try {
                    CommandStore store = new CommandStore(directory.resolve("commands.txt"));
                    var entries = List.of(new CommandEntry("Package check", List.of("example")));
                    store.save(entries);
                    if (!store.load().equals(entries)) throw new IllegalStateException("Storage round trip failed");
                } finally { Files.deleteIfExists(json); Files.deleteIfExists(directory); }
                CommandRunner runner = new CommandRunner();
                CountDownLatch done = new CountDownLatch(1);
                StringBuffer output = new StringBuffer();
                int[] exit = {-1};
                runner.run(List.of(PlatformSupport.javaExecutable().toString(), "-version"), StandardCharsets.UTF_8,
                        output::append, (code, error) -> { exit[0] = code; done.countDown(); });
                if (!done.await(30, TimeUnit.SECONDS)) { runner.cancel(); throw new IllegalStateException("Guardian timed out"); }
                if (exit[0] != 0 || output.isEmpty()) throw new IllegalStateException("Guardian failed: " + output);
                Files.writeString(report, "Command Atlas package self-test passed\n");
                System.exit(0);
            } catch (Exception | LinkageError ex) {
                try { Files.writeString(report, "Package self-test failed: " + ex + "\n"); }
                catch (Exception ignored) {}
                System.exit(1);
            }
        }
        Application.launch(App.class, args);
    }
}
