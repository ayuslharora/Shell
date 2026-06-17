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
            } else if (command.startsWith("type ")) {
                String cmd = command.substring(5);
                if (cmd.equals("echo") || cmd.equals("exit") || cmd.equals("type")) {
                    System.out.println(cmd + " is a shell builtin");
                } else {
                    String path = System.getenv("PATH");
                    boolean found = false;
                    if (path != null) {
                        for (String dir : path.split(File.pathSeparator, -1)) {
                            File file = dir.isEmpty() ? new File(cmd) : new File(dir, cmd);
                            if (file.exists() && file.isFile() && file.canExecute()) {
                                System.out.println(cmd + " is " + file.getPath());
                                found = true;
                                break;
                            }
                        }
                    }
                    if (!found) {
                        System.out.println(cmd + ": not found");
                    }
                }
            } else {
                System.out.println(command + ": command not found");
            }
            System.out.print("$ ");
        }
    }
}
