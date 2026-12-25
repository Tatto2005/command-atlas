package uicmd;

import java.nio.file.Path;

public class RunFixture {
    public static void main(String[] args) throws Exception {
        switch (args[0]) {
            case "echo" -> {
                if (System.in.read() != -1) System.exit(2);
                System.out.write("héllo\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));
            }
            case "sleep" -> Thread.sleep(120000);
            case "args" -> System.out.print(args[1]);
            case "settings" -> System.out.print(System.getenv("UICMD_TEST_VALUE") + "|" + Path.of("").toAbsolutePath());
            case "large" -> {
                for (int i = 0; i < 100000; i++) System.out.print("0123456789");
            }
            case "parent" -> {
                String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
                Process child = new ProcessBuilder(java, "-cp", System.getProperty("java.class.path"), "uicmd.RunFixture", "sleep").start();
                System.out.println(child.pid());
                System.out.flush();
                Thread.sleep(120000);
            }
        }
    }
}
