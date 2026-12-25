package uicmd.runner;

import uicmd.platform.PlatformSupport;
import java.util.Arrays;

/** Starts commands only after establishing OS-level containment. */
public final class ProcessGuardian {
    public static void main(String[] args) {
        try {
            if (args.length < 2) throw new IllegalArgumentException("Missing parent or command");
            PlatformSupport.containGuardian();
            long parentPid = Long.parseLong(args[0]);
            ProcessHandle parent = ProcessHandle.of(parentPid).orElse(null);
            if (parent == null || !parent.isAlive()) PlatformSupport.terminateGuardianSession();
            parent.onExit().thenRun(PlatformSupport::terminateGuardianSession);
            Process child = new ProcessBuilder(PlatformSupport.resolveExecutable(
                    Arrays.asList(args).subList(1, args.length))).inheritIO().start();
            System.exit(child.waitFor());
        } catch (Exception | LinkageError ex) {
            System.err.println("Process guardian failed: " + ex.getMessage());
            System.exit(1);
        }
    }
}
