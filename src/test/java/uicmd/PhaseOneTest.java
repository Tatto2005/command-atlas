package uicmd;

import uicmd.model.CommandEntry;
import uicmd.platform.PlatformSupport;
import uicmd.runner.CommandParser;
import uicmd.runner.CommandRunner;
import uicmd.storage.CommandStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.io.TempDir;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;

class PhaseOneTest {
    @TempDir Path temp;

    @Test void parsesAndFormatsArguments() {
        List<String> args = List.of("", "two words", "C:\\Program Files\\app\\", "a\"b", "plain", "é");
        String line = String.join(" ", args.stream().map(CommandParser::format).toList());
        assertEquals(args, CommandParser.parse(line));
        assertThrows(IllegalArgumentException.class, () -> CommandParser.parse("\"unfinished"));
        assertEquals(List.of("C:\\tools\\app"), CommandParser.parse("C:\\tools\\app"));
        assertEquals("C:\\Program Files\\app.exe", CommandParser.executable("\"C:\\Program Files\\app.exe\""));
    }
    @Test void storageRoundTripAndBackup() throws Exception {
        Path file = temp.resolve("commands.txt");
        CommandStore store = new CommandStore(file);
        var first = List.of(new CommandEntry("é\tname", List.of("C:\\tools\\app", "", "a\nb")));
        store.save(first);
        assertEquals(first, store.load());
        String originalJson = Files.readString(temp.resolve("commands.json"));
        var second = List.of(new CommandEntry("next", List.of("echo", "hello")));
        store.save(second);
        assertEquals(second, store.load());
        assertEquals(originalJson, Files.readString(temp.resolve("commands.json.bak")));
        assertFalse(Files.exists(file));
    }
    @Test void invalidOrUnwritableStoreFailsWithoutReplacingOriginal() throws Exception {
        Path file = temp.resolve("commands.txt");
        Files.writeString(file, "invalid record\n");
        CommandStore store = new CommandStore(file);
        assertThrows(IOException.class, store::load);
        assertThrows(IOException.class, () -> store.save(List.of(new CommandEntry("bad", List.of()))));
        assertEquals("invalid record\n", Files.readString(file));
        assertThrows(IOException.class, () -> new CommandStore(file.resolve("child")).save(List.of()));
    }
    @Test void failedBackupPreservesOriginalStoreAndCleansTemporaryFiles() throws Exception {
        var store = new CommandStore(temp.resolve("commands.txt"));
        var original = List.of(new CommandEntry("Original", List.of("echo", "one")));
        store.save(original);
        Path backup = Files.createDirectory(temp.resolve("commands.json.bak"));
        Files.writeString(backup.resolve("block"), "do not overwrite");
        assertThrows(IOException.class, () -> store.save(List.of()));
        assertEquals(original, store.load());
        assertEquals("do not overwrite", Files.readString(backup.resolve("block")));
        try (var paths = Files.list(temp)) {
            assertFalse(paths.anyMatch(p -> p.toString().endsWith(".tmp")));
        }
    }
    @Test void migratesLegacyWithoutChangingIt() throws Exception {
        Path legacy = temp.resolve("commands.txt");
        String original = "Example\tping\t-n\t4\texample.com\n";
        Files.writeString(legacy, original);
        CommandStore store = new CommandStore(legacy);
        var expected = List.of(new CommandEntry("Example", List.of("ping", "-n", "4", "example.com")));
        assertEquals(expected, store.load());
        assertEquals(original, Files.readString(legacy));
        assertTrue(Files.readString(temp.resolve("commands.json")).contains("\"version\""));
        assertEquals(expected, store.load());
    }
    @Test void corruptOrFutureJsonDoesNotFallBackToLegacy() throws Exception {
        Path legacy = temp.resolve("commands.txt");
        Path json = temp.resolve("commands.json");
        Files.writeString(legacy, "Example\tping\n");
        Files.writeString(json, "{\"version\":999,\"commands\":[]}");
        CommandStore store = new CommandStore(legacy);
        assertThrows(IOException.class, store::load);
        assertEquals("{\"version\":999,\"commands\":[]}", Files.readString(json));
        Files.writeString(json, "{broken");
        assertThrows(IOException.class, store::load);
        assertEquals("Example\tping\n", Files.readString(legacy));
    }
    @Test void platformPolicies() {
        assertEquals(PlatformSupport.OS.WINDOWS, PlatformSupport.detect("Windows 11"));
        assertEquals(PlatformSupport.OS.LINUX, PlatformSupport.detect("Linux"));
        assertEquals(PlatformSupport.OS.MAC, PlatformSupport.detect("Mac OS X"));
        assertTrue(PlatformSupport.shellCommand(PlatformSupport.OS.MAC, "a | b").contains("-c"));
        assertTrue(PlatformSupport.shellCommand(PlatformSupport.OS.LINUX, "a | b").contains("/bin/sh"));
        assertTrue(PlatformSupport.shellCommand(PlatformSupport.OS.WINDOWS, "a | b").contains("/c"));
        assertFalse(PlatformSupport.portabilityWarning(PlatformSupport.OS.LINUX, List.of("ping", "-n", "4")).isEmpty());
        assertFalse(PlatformSupport.portabilityWarning(PlatformSupport.OS.WINDOWS, List.of("ping", "-c", "4")).isEmpty());
    }
    @Test
    @EnabledOnOs(OS.MAC)
    void finderPathKeepsInheritedToolsAndAddsCommonInstallLocations() {
        ProcessBuilder builder = new ProcessBuilder();
        builder.environment().put("PATH", "/usr/bin:/bin");
        PlatformSupport.prepareEnvironment(builder);
        var paths = List.of(builder.environment().get("PATH").split(":"));
        for (String directory : List.of("/opt/homebrew/bin", "/usr/local/bin", "/usr/bin", "/bin")) {
            assertTrue(paths.contains(directory), directory);
            assertTrue(PlatformSupport.commandSearchDirectories().contains(Path.of(directory)), directory);
        }
        assertTrue(paths.indexOf("/usr/bin") < paths.indexOf("/opt/homebrew/bin"));
    }
    static List<String> helper(String mode) throws Exception {
        String java = Path.of(System.getProperty("java.home"), "bin",
                PlatformSupport.OS_TYPE == PlatformSupport.OS.WINDOWS ? "java.exe" : "java").toString();
        String classes = Path.of(PhaseOneTest.class.getProtectionDomain().getCodeSource().getLocation().toURI()).toString();
        return List.of(java, "-cp", classes, "uicmd.RunFixture", mode);
    }
    @Test void executesWithClosedInputAndUnicode() throws Exception {
        CommandRunner runner = new CommandRunner();
        StringBuffer output = new StringBuffer();
        CountDownLatch done = new CountDownLatch(1);
        AtomicInteger code = new AtomicInteger(-2);
        runner.run(helper("echo"), StandardCharsets.UTF_8, output::append, (c, error) -> {
            code.set(c); done.countDown();
        });
        assertTrue(done.await(20, TimeUnit.SECONDS), output.toString());
        assertEquals(0, code.get(), output.toString());
        assertTrue(output.toString().contains("héllo"), output.toString());
    }
    @Test void cancelBeforeStartupCompletes() throws Exception {
        CommandRunner runner = new CommandRunner();
        CountDownLatch done = new CountDownLatch(1);
        runner.cancel();
        runner.run(helper("sleep"), StandardCharsets.UTF_8, s -> {}, (c, e) -> done.countDown());
        assertTrue(done.await(5, TimeUnit.SECONDS));
        assertTrue(runner.cancelled());
    }
    @Test void shellPipesAndDirectArguments() throws Exception {
        String script = PlatformSupport.OS_TYPE == PlatformSupport.OS.WINDOWS
                ? "echo hello | findstr hello" : "printf hello | cat";
        List<String> direct = new java.util.ArrayList<>(helper("args"));
        direct.add("literal & | >");
        for (List<String> command : List.of(PlatformSupport.shellCommand(PlatformSupport.OS_TYPE, script), direct)) {
            CommandRunner runner = new CommandRunner();
            CountDownLatch done = new CountDownLatch(1);
            StringBuffer output = new StringBuffer();
            AtomicInteger code = new AtomicInteger(-2);
            runner.run(command, PlatformSupport.outputCharset(null), output::append, (c, e) -> {
                code.set(c); done.countDown();
            });
            try {
                assertTrue(done.await(20, TimeUnit.SECONDS));
                assertEquals(0, code.get(), output.toString());
                assertTrue(output.toString().contains(command == direct
                        ? "literal & | >" : "hello"), output.toString());
            } finally { runner.cancel(); }
        }
    }
    @Test void executesFromPathWithSpaces() throws Exception {
        Path classes = Files.createDirectories(temp.resolve("classes with spaces"));
        Path fixture = Path.of(RunFixture.class.getProtectionDomain().getCodeSource().getLocation().toURI()).resolve("uicmd/RunFixture.class");
        Files.createDirectories(classes.resolve("uicmd"));
        Files.copy(fixture, classes.resolve("uicmd/RunFixture.class"));
        List<String> command = new java.util.ArrayList<>(helper("args"));
        command.set(2, classes.toString());
        command.add("two words");
        CountDownLatch done = new CountDownLatch(1);
        StringBuffer output = new StringBuffer();
        CommandRunner runner = new CommandRunner();
        runner.run(command, StandardCharsets.UTF_8, output::append, (c, e) -> done.countDown());
        try {
            assertTrue(done.await(20, TimeUnit.SECONDS));
            assertEquals("two words", output.toString());
        } finally { runner.cancel(); }
    }
    @Test void drainsLargeOutput() throws Exception {
        CountDownLatch done = new CountDownLatch(1);
        AtomicInteger count = new AtomicInteger();
        CommandRunner runner = new CommandRunner();
        runner.run(helper("large"), StandardCharsets.UTF_8, s -> count.addAndGet(s.length()), (c, e) -> done.countDown());
        try {
            assertTrue(done.await(20, TimeUnit.SECONDS));
            assertEquals(1000000, count.get());
        } finally { runner.cancel(); }
    }
    @ParameterizedTest
    @ValueSource(ints = {0, 7})
    void silentCommandRetainsExitStatus(int expected) throws Exception {
        var command = new java.util.ArrayList<>(helper("silent"));
        command.add(Integer.toString(expected));
        CommandRunner runner = new CommandRunner();
        var result = new java.util.concurrent.CompletableFuture<Integer>();
        StringBuffer output = new StringBuffer();
        runner.run(command, StandardCharsets.UTF_8, output::append, (code, error) -> {
            if (error == null) result.complete(code);
            else result.completeExceptionally(new IOException(error));
        });
        try {
            assertEquals(expected, result.get(20, TimeUnit.SECONDS));
            assertEquals("", output.toString());
        } finally { runner.cancel(); }
    }
    @ParameterizedTest
    @ValueSource(strings = {"parent", "detachingParent"})
    void cancellationOrNormalExitStopsDescendantHoldingOutputOpen(String mode) throws Exception {
        CommandRunner runner = new CommandRunner();
        CountDownLatch childStarted = new CountDownLatch(1), done = new CountDownLatch(1);
        StringBuffer output = new StringBuffer();
        runner.run(helper(mode), StandardCharsets.UTF_8, s -> {
            output.append(s);
            if (output.toString().contains("\n")) childStarted.countDown();
        }, (c, e) -> done.countDown());
        try {
            assertTrue(childStarted.await(20, TimeUnit.SECONDS), output.toString());
            long pid = Long.parseLong(output.toString().trim().split("\\s+")[0]);
            if (mode.equals("parent")) runner.cancel();
            assertTrue(done.await(20, TimeUnit.SECONDS));
            for (int i = 0; i < 50 && RunFixture.isRunning(pid); i++)
                Thread.sleep(100);
            assertFalse(RunFixture.isRunning(pid), "Descendant still running");
        } finally {
            runner.cancel();
        }
    }
    @Test void guardianStopsRunningTreeWhenApplicationExits() throws Exception {
        // Use a disposable JVM as the watched application. Only fixture processes are started.
        var command = PlatformSupport.guardianCommand(helper("parent"));
        Process app = new ProcessBuilder(helper("sleep")).start();
        try {
            int parentIndex = command.indexOf("uicmd.runner.ProcessGuardian") + 1;
            assertTrue(parentIndex > 0);
            command.set(parentIndex, Long.toString(app.pid()));
            Process guardian = new ProcessBuilder(command).redirectError(ProcessBuilder.Redirect.INHERIT).start();
            try (var output = guardian.inputReader()) {
                for (int i = 0; i < 200 && guardian.isAlive() && !output.ready(); i++)
                    Thread.sleep(50);
                assertTrue(output.ready(), "Guardian did not start the fixture");
                long child = Long.parseLong(output.readLine());
                assertTrue(RunFixture.isRunning(child));
                app.destroyForcibly();
                assertTrue(guardian.waitFor(20, TimeUnit.SECONDS), "Guardian outlived the application");
                for (int i = 0; i < 50 && RunFixture.isRunning(child); i++) Thread.sleep(100);
                assertFalse(RunFixture.isRunning(child), "Descendant outlived the application");
            } finally {
                if (guardian.isAlive()) PlatformSupport.terminate(guardian);
            }
        } finally {
            if (app.isAlive()) app.destroyForcibly();
        }
    }
}
