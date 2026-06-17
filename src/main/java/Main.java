import java.util.Scanner;

public class Main {
    public static void main(String[] args) throws Exception {
        System.out.print("$ ");
        Scanner scanner = new Scanner(System.in);
        while (true) {
            String command = scanner.nextLine();
            if (command.equals("exit")) {
                break;
            } else if (command.startsWith("type")) {
                if (command.equals("type echo") || command.equals("type type") || command.equals("type exit")) {
                    System.out.println(command.substring(5) + " is a shell builtin");
                } else {
                    System.out.println(command.substring(5) + ": not found");
                }
            } else if (command.startsWith("echo ")) {
                System.out.println(command.substring(5));
            } else {
                System.out.println(command + ": command not found");
            }
            System.out.print("$ ");
        }
    }
}
