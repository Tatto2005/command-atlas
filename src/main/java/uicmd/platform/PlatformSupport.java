package uicmd.platform;

import uicmd.runner.ProcessGuardian;
import com.sun.jna.Library;
import com.sun.jna.Memory;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.WString;
import com.sun.jna.platform.win32.Kernel32;
import com.sun.jna.platform.win32.WinNT;
import com.sun.jna.win32.StdCallLibrary;
import java.io.File;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** All OS-dependent execution and location decisions live here. */
public final class PlatformSupport {
    public enum OS { WINDOWS, LINUX, MAC }
    public static OS detect(String name) {
        String os = name.toLowerCase(Locale.ROOT);
        if (os.startsWith("windows")) return OS.WINDOWS;
        if (os.contains("mac") || os.contains("darwin")) return OS.MAC;
        if (os.contains("linux")) return OS.LINUX;
        throw new IllegalStateException("Unsupported operating system: " + name);
    }
    public static final OS OS_TYPE = detect(System.getProperty("os.name"));
    public static Path storeFile() {
        return Path.of(System.getProperty("user.home"), ".uicmd", "commands.txt");
    }
    public static Path historyFile() { return storeFile().resolveSibling("history.json"); }
    public static List<Path> commandBackups(Path json) {
        String name = json.getFileName().toString();
        return List.of(json.resolveSibling(name + ".bak"), json.resolveSibling(name + ".bak.2"),
                json.resolveSibling(name + ".bak.3"));
    }
    public static boolean isRecoveryCopy(Path target, Path directory) {
        return directory.equals(target.getParent()) && target.getFileName().toString()
                .toLowerCase(Locale.ROOT).matches("before-restore-[0-9]+[.]json");
    }
    public static boolean isProtectedStorePath(Path path) {
        Path candidate = path.toAbsolutePath().normalize();
        Path legacy = storeFile().toAbsolutePath().normalize();
        if (isRecoveryCopy(candidate, legacy.getParent())) return true;
        Path json = legacy.resolveSibling("commands.json");
        List<Path> protectedFiles = new ArrayList<>(commandBackups(json));
        protectedFiles.addAll(List.of(legacy, json, historyFile().toAbsolutePath().normalize()));
        for (Path protectedPath : protectedFiles) {
            if (candidate.equals(protectedPath)) return true;
            try { if (Files.exists(candidate) && Files.exists(protectedPath) && Files.isSameFile(candidate, protectedPath)) return true; }
            catch (IOException ignored) { return true; }
        }
        return false;
    }
    public static List<String> defaultCommand() {
        return switch (OS_TYPE) {
            case WINDOWS -> List.of("ipconfig");
            case MAC -> List.of("ifconfig");
            case LINUX -> List.of("ip", "addr");
        };
    }
    public static Charset outputCharset(String override) {
        if (override != null && !override.isBlank()) return Charset.forName(override);
        String configured = System.getProperty("uicmd.outputCharset");
        if (configured != null) return Charset.forName(configured);
        if (OS_TYPE == OS.WINDOWS) {
            int codePage = Native.load("kernel32", Jobs.class).GetOEMCP();
            if (codePage != 65001 && Charset.isSupported("Cp" + codePage)) return Charset.forName("Cp" + codePage);
        }
        return StandardCharsets.UTF_8;
    }
    public static List<String> shellCommand(OS os, String script) {
        return os == OS.WINDOWS
                ? List.of(System.getenv().getOrDefault("ComSpec", "cmd.exe"), "/d", "/s", "/c", script)
                : List.of("/bin/sh", "-c", script);
    }
    public static String portabilityWarning(OS os, List<String> args) {
        if (args.isEmpty()) return "";
        String executable = args.getFirst().replace('\\', '/');
        executable = executable.substring(executable.lastIndexOf('/') + 1).toLowerCase(Locale.ROOT);
        if (!executable.equals("ping") && !executable.equals("ping.exe")) return "";
        if (os == OS.WINDOWS && hasCountFlag(args, "-c")) return "Windows ping uses -n for the count. Linux and macOS use -c.";
        if (os != OS.WINDOWS && hasCountFlag(args, "-n")) return "Linux and macOS ping use -c for the count. Windows uses -n.";
        return "";
    }
    private static boolean hasCountFlag(List<String> args, String flag) {
        for (int i = 1; i + 1 < args.size(); i++)
            if (args.get(i).equals(flag) && args.get(i + 1).matches("[0-9]+")) return true;
        return false;
    }
    public static boolean mayNeedShell(List<String> args) {
        if (args.isEmpty()) return false;
        String exe = args.getFirst().toLowerCase(Locale.ROOT);
        if (OS_TYPE == OS.WINDOWS && List.of("dir", "copy", "echo", "set", "del", "type", "cd").contains(exe)) return true;
        return args.stream().anyMatch(s -> s.matches(".*[&|<>$%\\x60].*"));
    }
    public static String shellHelp() {
        return OS_TYPE == OS.WINDOWS
                ? "cmd.exe syntax applies. | and > are interpreted by cmd."
                : "/bin/sh syntax applies. | and > are interpreted by the shell.";
    }
    public static List<String> guardianCommand(List<String> command) throws IOException {
        String java = javaExecutable().toString();
        List<String> paths = new ArrayList<>();
        try {
            for (Class<?> type : List.of(ProcessGuardian.class, Native.class, Kernel32.class)) {
                paths.add(Path.of(type.getProtectionDomain().getCodeSource().getLocation().toURI()).toString());
            }
        } catch (URISyntaxException | RuntimeException ex) {
            throw new IOException("Cannot locate process guardian classes", ex);
        }
        List<String> result = new ArrayList<>(List.of(java, "--enable-native-access=ALL-UNNAMED", "-cp",
                String.join(File.pathSeparator, paths), "uicmd.runner.ProcessGuardian", Long.toString(ProcessHandle.current().pid())));
        result.addAll(command);
        return result;
    }
    public static Path javaExecutable() {
        return Path.of(System.getProperty("java.home"), "bin", OS_TYPE == OS.WINDOWS ? "java.exe" : "java");
    }
    public static List<Path> commandSearchDirectories() {
        String path = System.getenv("PATH");
        if (path == null) path = "";
        List<Path> directories = new ArrayList<>();
        for (String part : path.split(Pattern.quote(File.pathSeparator))) {
            if (!part.isBlank()) {
                try { directories.add(Path.of(part)); } catch (RuntimeException ignored) {}
            }
        }
        if (OS_TYPE == OS.MAC) {
            for (String dir : List.of("/opt/homebrew/bin", "/usr/local/bin", "/usr/bin", "/bin", "/usr/sbin", "/sbin"))
                directories.add(Path.of(dir));
        }
        return directories.stream().distinct().toList();
    }
    public static void prepareEnvironment(ProcessBuilder builder) {
        if (OS_TYPE != OS.MAC) return;
        String inherited = builder.environment().getOrDefault("PATH", "");
        // Finder normally supplies a minimal PATH. Preserve it and append common tool locations.
        String path = inherited + ":/opt/homebrew/bin:/usr/local/bin:/usr/bin:/bin:/usr/sbin:/sbin";
        String extra = System.getProperty("uicmd.extraPath", "");
        builder.environment().put("PATH", extra.isBlank() ? path : extra + ":" + path);
    }
    public static List<String> resolveExecutable(List<String> command) {
        if (command.isEmpty() || OS_TYPE == OS.WINDOWS) return command;
        String executable = command.getFirst();
        if (executable.contains("/")) return command;
        String path = System.getenv().getOrDefault("PATH", "");
        if (OS_TYPE == OS.MAC) {
            path = System.getProperty("uicmd.extraPath", "") + ":" + path
                    + ":/opt/homebrew/bin:/usr/local/bin:/usr/bin:/bin:/usr/sbin:/sbin";
        }
        for (String dir : path.split(":")) {
            if (dir.isEmpty()) continue;
            Path candidate = Path.of(dir, executable);
            if (Files.isRegularFile(candidate) && Files.isExecutable(candidate)) {
                List<String> resolved = new ArrayList<>(command);
                resolved.set(0, candidate.toAbsolutePath().toString());
                return resolved;
            }
        }
        return command;
    }

    interface Posix extends Library {
        int setsid();
        int kill(int pid, int signal);
    }
    interface Jobs extends StdCallLibrary {
        int GetOEMCP();
        WinNT.HANDLE CreateJobObjectW(Pointer attributes, WString name);
        boolean SetInformationJobObject(WinNT.HANDLE job, int infoClass, Pointer info, int size);
        boolean AssignProcessToJobObject(WinNT.HANDLE job, WinNT.HANDLE process);
    }
    // The guardian owns this non-inheritable job handle until its process exits.
    private static WinNT.HANDLE job;
    public static void containGuardian() throws IOException {
        if (OS_TYPE != OS.WINDOWS) {
            if (Native.load("c", Posix.class).setsid() < 0)
                throw new IOException("Could not create a process session, errno " + Native.getLastError());
            return;
        }
        if (Native.POINTER_SIZE != 8) throw new IOException("64-bit Windows is required for job containment");
        Jobs api = Native.load("kernel32", Jobs.class);
        job = api.CreateJobObjectW(null, null);
        if (job == null) throw new IOException("CreateJobObject failed: " + Native.getLastError());
        // JOBOBJECT_EXTENDED_LIMIT_INFORMATION on 64-bit Windows.
        try (Memory limits = new Memory(144)) {
            limits.clear();
            limits.setInt(16, 0x2000); // JOB_OBJECT_LIMIT_KILL_ON_JOB_CLOSE
            if (!api.SetInformationJobObject(job, 9, limits, 144)
                    || !api.AssignProcessToJobObject(job, Kernel32.INSTANCE.GetCurrentProcess())) {
                throw new IOException("Could not assign guardian to job: " + Native.getLastError());
            }
        }
    }
    public static void terminate(Process guardian) {
        if (OS_TYPE != OS.WINDOWS) {
            try {
                // Signal the session's process group, including children that outlive their parent.
                Native.load("c", Posix.class).kill(Math.toIntExact(-guardian.pid()), 9);
            } finally {
                guardian.destroyForcibly(); // also handles cancellation before setsid
            }
        } else {
            guardian.destroyForcibly(); // closing its job handle terminates the job
        }
    }
    public static void cleanupAfterExit(Process guardian) {
        if (OS_TYPE != OS.WINDOWS) terminate(guardian);
    }
    public static void terminateGuardianSession() {
        if (OS_TYPE != OS.WINDOWS) Native.load("c", Posix.class).kill(0, 9);
        System.exit(1);
    }
    private PlatformSupport() {}
}
