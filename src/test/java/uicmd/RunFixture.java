package uicmd;

import java.nio.file.Path;
import java.nio.file.Files;
import java.io.IOException;
import uicmd.platform.PlatformSupport;

public class RunFixture {
    public static void main(String[] args) throws Exception {
        switch (args[0]) {
            case "lines" -> {
                var reader = new java.io.BufferedReader(new java.io.InputStreamReader(System.in, java.nio.charset.StandardCharsets.UTF_8));
                String line;
                while ((line = reader.readLine()) != null) {
                    System.out.write(("received [" + line + "]\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));
                    System.out.flush();
                }
                System.out.print("end");
            }
            case "echo" -> {
                if (System.in.read() != -1) System.exit(2);
                System.out.write("héllo\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));
            }
            case "sleep" -> Thread.sleep(120000);
            case "silent" -> System.exit(Integer.parseInt(args[1]));
            case "args" -> System.out.print(args[1]);
            case "settings" -> System.out.print(System.getenv("UICMD_TEST_VALUE") + "|" + Path.of("").toAbsolutePath());
            case "large" -> {
                for (int i = 0; i < 100000; i++) System.out.print("0123456789");
            }
            case "parent", "detachingParent" -> {
                String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
                Process child = new ProcessBuilder(java, "-cp", System.getProperty("java.class.path"), "uicmd.RunFixture", "sleep")
                        .inheritIO().start();
                System.out.println(child.pid());
                System.out.flush();
                if (args[0].equals("parent")) Thread.sleep(120000);
            }
        }
    }
    public static boolean isRunning(long pid) {
        if (!ProcessHandle.of(pid).map(ProcessHandle::isAlive).orElse(false)) return false;
        if (PlatformSupport.OS_TYPE == PlatformSupport.OS.LINUX) {
            try {
                String stat = Files.readString(Path.of("/proc", Long.toString(pid), "stat"));
                int end = stat.lastIndexOf(')');
                if (end >= 0 && stat.charAt(end + 2) == 'Z') return false;
            } catch (IOException | IndexOutOfBoundsException ignored) {
                return ProcessHandle.of(pid).map(ProcessHandle::isAlive).orElse(false);
            }
        }
        return true;
    }
}
