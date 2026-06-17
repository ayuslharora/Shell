import java.util.Scanner;
import java.io.File;

public class Main {
    public static void main(String[] args) throws Exception {
        System.out.print("$ ");
        Scanner scanner = new Scanner(System.in);
        while (true) {
            String command = scanner.nextLine();
            if (command.startsWith("echo ")) {
                System.out.println(command.substring(5));
            } else if (command.equals("exit")) {
                break;
            } else if (command.equals("pwd")) {
                System.out.println(System.getProperty("user.dir"));
            } else if (command.startsWith("cd ")) {
                String path = command.substring(3);
                String resolvedPath = path.startsWith("~") ? System.getenv("HOME") + path.substring(1) : path;
                java.nio.file.Path newPath = java.nio.file.Path.of(System.getProperty("user.dir")).resolve(resolvedPath).normalize();
                if (java.nio.file.Files.exists(newPath) && java.nio.file.Files.isDirectory(newPath)) {
                    System.setProperty("user.dir", newPath.toString());
                } else {
                    System.out.println("cd: " + path + ": No such file or directory");
                }
            } else if (command.startsWith("type ")) {
                String cmd = command.substring(5);
                if (cmd.equals("cd") || cmd.equals("echo") || cmd.equals("exit") || cmd.equals("pwd") || cmd.equals("type")) {
                    System.out.println(cmd + " is a shell builtin");
                } else {
                    String exePath = getPath(cmd);
                    if (exePath != null) {
                        System.out.println(cmd + " is " + exePath);
                    } else {
                        System.out.println(cmd + ": not found");
                    }
                }
            } else {
                String[] parts = command.split(" ");
                String exePath = getPath(parts[0]);
                if (exePath != null) {
                    try {
                        ProcessBuilder pb = new ProcessBuilder(parts);
                        pb.directory(new File(System.getProperty("user.dir")));
                        Process process = pb.start();
                        process.getInputStream().transferTo(System.out);
                        process.getErrorStream().transferTo(System.err);
                        process.waitFor();
                    } catch (Exception e) {
                        System.out.println(command + ": command not found");
                    }
                } else {
                    System.out.println(command + ": command not found");
                }
            }
            System.out.print("$ ");
        }
    }

    private static String getPath(String cmd) {
        String pathEnv = System.getenv("PATH");
        if (pathEnv != null) {
            for (String dir : pathEnv.split(File.pathSeparator, -1)) {
                File file = dir.isEmpty() ? new File(cmd) : new File(dir, cmd);
                if (file.exists() && file.isFile() && file.canExecute()) {
                    return file.getPath();
                }
            }
        }
        return null;
    }
}
