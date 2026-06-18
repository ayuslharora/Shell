import java.io.File;

public class Main {
    static class Job {
        int id;
        int pid;
        String command;
        String status;
        Process process;

        Job(int id, int pid, String command, String status, Process process) {
            this.id = id;
            this.pid = pid;
            this.command = command;
            this.status = status;
            this.process = process;
        }
    }

    static class Chunk {
        boolean isBuiltin;
        java.util.List<String> builtinArgs;
        java.util.List<java.util.List<String>> externalCmds;
    }
    private static java.util.List<Job> jobsList = new java.util.ArrayList<>();
    private static java.util.Map<String, String> registeredCompletions = new java.util.HashMap<>();
    private static java.util.List<String> historyList = new java.util.ArrayList<>();

    private static void setRawMode() {
        try {
            String[] cmd = {"/bin/sh", "-c", "stty raw -echo </dev/tty"};
            Process p = Runtime.getRuntime().exec(cmd);
            p.waitFor();
        } catch (Exception e) {}
    }

    private static void setCookedMode() {
        try {
            String[] cmd = {"/bin/sh", "-c", "stty sane </dev/tty"};
            Process p = Runtime.getRuntime().exec(cmd);
            p.waitFor();
        } catch (Exception e) {}
    }

    private static java.util.List<String> getCompletions(String prefix) {
        String[] builtins = {"echo", "exit", "type", "pwd", "cd", "complete"};
        java.util.Set<String> matches = new java.util.HashSet<>();
        for (String b : builtins) {
            if (b.startsWith(prefix)) {
                matches.add(b);
            }
        }
        String pathEnv = System.getenv("PATH");
        if (pathEnv != null && !pathEnv.isEmpty()) {
            for (String dir : pathEnv.split(":")) {
                File d = new File(dir);
                if (d.exists() && d.isDirectory()) {
                    File[] files = d.listFiles();
                    if (files != null) {
                        for (File f : files) {
                            if (f.getName().startsWith(prefix) && f.canExecute() && !f.isDirectory()) {
                                matches.add(f.getName());
                            }
                        }
                    }
                }
            }
        }
        java.util.List<String> result = new java.util.ArrayList<>(matches);
        java.util.Collections.sort(result);
        return result;
    }

    private static String getLCP(java.util.List<String> strings) {
        if (strings == null || strings.isEmpty()) return "";
        String prefix = strings.get(0);
        for (int i = 1; i < strings.size(); i++) {
            while (strings.get(i).indexOf(prefix) != 0) {
                prefix = prefix.substring(0, prefix.length() - 1);
                if (prefix.isEmpty()) return "";
            }
        }
        return prefix;
    }

    private static String readLineRaw() throws Exception {
        StringBuilder sb = new StringBuilder();
        boolean wasTabPressed = false;
        while (true) {
            int c = System.in.read();
            if (c == -1) {
                if (sb.length() == 0) {
                    return null;
                }
                break;
            }
            if (c == 4) { // Ctrl+D
                if (sb.length() == 0) {
                    return null;
                }
                wasTabPressed = false;
                continue;
            }
            if (c == 3) { // Ctrl+C
                System.out.print("^C\r\n");
                System.out.flush();
                return "";
            }
            if (c == 13 || c == 10) { // Enter key
                System.out.print("\r\n");
                System.out.flush();
                break;
            }
            if (c == 127 || c == 8) { // Backspace or Delete
                if (sb.length() > 0) {
                    sb.deleteCharAt(sb.length() - 1);
                    System.out.print("\b \b");
                    System.out.flush();
                }
                wasTabPressed = false;
                continue;
            }
            if (c == 9) { // Tab key
                String current = sb.toString();
                if (!current.contains(" ") && !current.isEmpty()) {
                    java.util.List<String> matches = getCompletions(current);
                    if (matches.isEmpty()) {
                        System.out.print("\u0007");
                        System.out.flush();
                        wasTabPressed = false;
                    } else {
                        String lcp = getLCP(matches);
                        if (lcp.length() > current.length()) {
                            String suffix = lcp.substring(current.length());
                            if (matches.size() == 1) {
                                suffix += " ";
                            }
                            sb.append(suffix);
                            System.out.print(suffix);
                            System.out.flush();
                            wasTabPressed = false;
                        } else {
                            if (matches.size() == 1) {
                                String suffix = " ";
                                sb.append(suffix);
                                System.out.print(suffix);
                                System.out.flush();
                                wasTabPressed = false;
                            } else {
                                if (wasTabPressed) {
                                    System.out.print("\r\n");
                                    System.out.print(String.join("  ", matches) + "\r\n");
                                    System.out.print("$ " + sb.toString());
                                    System.out.flush();
                                    wasTabPressed = false;
                                } else {
                                    System.out.print("\u0007");
                                    System.out.flush();
                                    wasTabPressed = true;
                                }
                            }
                        }
                    }
                } else if (current.contains(" ")) {
                    String[] parts = current.split(" ", -1);
                    String commandName = parts[0];
                    String partial = parts[parts.length - 1];
                    String prevWord = parts[parts.length - 2];

                    if (registeredCompletions.containsKey(commandName)) {
                        try {
                            String scriptPath = registeredCompletions.get(commandName);
                            ProcessBuilder pb = new ProcessBuilder(scriptPath, commandName, partial, prevWord);
                            pb.environment().put("COMP_LINE", current);
                            pb.environment().put("COMP_POINT", String.valueOf(current.getBytes(java.nio.charset.StandardCharsets.UTF_8).length));
                            Process p = pb.start();
                            java.io.BufferedReader reader = new java.io.BufferedReader(new java.io.InputStreamReader(p.getInputStream()));
                            java.util.List<String> scriptMatches = new java.util.ArrayList<>();
                            String line;
                            while ((line = reader.readLine()) != null) {
                                if (line.startsWith(partial)) {
                                    scriptMatches.add(line);
                                }
                            }
                            p.waitFor();
                            if (scriptMatches.isEmpty()) {
                                System.out.print("\u0007");
                                System.out.flush();
                                wasTabPressed = false;
                            } else {
                                String lcp = getLCP(scriptMatches);
                                if (lcp.length() > partial.length()) {
                                    String suffix = lcp.substring(partial.length());
                                    if (scriptMatches.size() == 1) {
                                        suffix += " ";
                                    }
                                    sb.append(suffix);
                                    System.out.print(suffix);
                                    System.out.flush();
                                    wasTabPressed = false;
                                } else {
                                    if (scriptMatches.size() == 1) {
                                        String suffix = " ";
                                        sb.append(suffix);
                                        System.out.print(suffix);
                                        System.out.flush();
                                        wasTabPressed = false;
                                    } else {
                                        if (wasTabPressed) {
                                            java.util.Collections.sort(scriptMatches);
                                            System.out.print("\r\n");
                                            System.out.print(String.join("  ", scriptMatches) + "\r\n");
                                            System.out.print("$ " + sb.toString());
                                            System.out.flush();
                                            wasTabPressed = false;
                                        } else {
                                            System.out.print("\u0007");
                                            System.out.flush();
                                            wasTabPressed = true;
                                        }
                                    }
                                }
                            }
                        } catch (Exception e) {
                            System.out.print("\u0007");
                            System.out.flush();
                            wasTabPressed = false;
                        }
                        continue;
                    }

                    String dirPath = "";
                    String prefix = partial;
                    int lastSlash = partial.lastIndexOf('/');
                    if (lastSlash != -1) {
                        dirPath = partial.substring(0, lastSlash + 1);
                        prefix = partial.substring(lastSlash + 1);
                    }
                    java.io.File currentDir = new java.io.File(System.getProperty("user.dir"));
                    java.io.File targetDir = dirPath.startsWith("/") ? new java.io.File(dirPath) : (dirPath.isEmpty() ? currentDir : new java.io.File(currentDir, dirPath));
                    java.io.File[] files = targetDir.listFiles();
                    java.util.List<String> fileMatches = new java.util.ArrayList<>();
                    if (files != null) {
                        for (java.io.File f : files) {
                            if (f.getName().startsWith(prefix)) {
                                fileMatches.add(f.isDirectory() ? f.getName() + "/" : f.getName());
                            }
                        }
                    }
                    java.util.Collections.sort(fileMatches);
                    if (fileMatches.isEmpty()) {
                        System.out.print("\u0007");
                        System.out.flush();
                        wasTabPressed = false;
                    } else {
                        String lcp = getLCP(fileMatches);
                        if (lcp.length() > prefix.length()) {
                            String suffix = lcp.substring(prefix.length());
                            if (fileMatches.size() == 1 && !suffix.endsWith("/")) {
                                suffix += " ";
                            }
                            sb.append(suffix);
                            System.out.print(suffix);
                            System.out.flush();
                            wasTabPressed = false;
                        } else {
                            if (fileMatches.size() == 1) {
                                String suffix = fileMatches.get(0).endsWith("/") ? "" : " ";
                                sb.append(suffix);
                                System.out.print(suffix);
                                System.out.flush();
                                wasTabPressed = false;
                            } else {
                                if (wasTabPressed) {
                                    System.out.print("\r\n");
                                    System.out.print(String.join("  ", fileMatches) + "\r\n");
                                    System.out.print("$ " + sb.toString());
                                    System.out.flush();
                                    wasTabPressed = false;
                                } else {
                                    System.out.print("\u0007");
                                    System.out.flush();
                                    wasTabPressed = true;
                                }
                            }
                        }
                    }
                } else {
                    System.out.print("\u0007");
                    System.out.flush();
                    wasTabPressed = false;
                }
                continue;
            }
            if (c == 27) { // Escape code
                if (System.in.available() > 0) System.in.read();
                if (System.in.available() > 0) System.in.read();
                wasTabPressed = false;
                continue;
            }
            sb.append((char)c);
            System.out.print((char)c);
            System.out.flush();
            wasTabPressed = false;
        }
        return sb.toString();
    }

    private static void reapJobs(java.io.PrintStream out, boolean printOnlyDone) {
        for (int j = 0; j < jobsList.size(); j++) {
            Job job = jobsList.get(j);
            boolean justFinished = false;
            if (!job.process.isAlive() && job.status.equals("Running")) {
                job.status = "Done";
                if (job.command.endsWith(" &")) {
                    job.command = job.command.substring(0, job.command.length() - 2);
                }
                justFinished = true;
            }
            if (printOnlyDone && !justFinished) {
                continue;
            }
            String statusStr = job.status;
            String paddedStatus = statusStr;
            while (paddedStatus.length() < 24) {
                paddedStatus += " ";
            }
            char marker = ' ';
            if (j == jobsList.size() - 1) {
                marker = '+';
            } else if (j == jobsList.size() - 2) {
                marker = '-';
            }
            out.print("[" + job.id + "]" + marker + "  " + paddedStatus + job.command + "\n");
        }
        jobsList.removeIf(job -> !job.process.isAlive());
    }

    private static boolean isBuiltin(String cmd) {
        return cmd.equals("echo") || cmd.equals("exit") || cmd.equals("pwd") || cmd.equals("cd") || cmd.equals("type") || cmd.equals("complete") || cmd.equals("jobs") || cmd.equals("history");
    }

    private static boolean executeBuiltin(String cmd, java.util.List<String> argsList, java.io.PrintStream out, java.io.PrintStream err) throws Exception {
        if (cmd.equals("echo")) {
            out.println(String.join(" ", argsList.subList(1, argsList.size())));
        } else if (cmd.equals("exit")) {
            System.exit(0);
        } else if (cmd.equals("pwd")) {
            out.println(System.getProperty("user.dir"));
        } else if (cmd.equals("cd")) {
            if (argsList.size() > 1) {
                String path = argsList.get(1);
                String resolvedPath = path.startsWith("~") ? System.getenv("HOME") + path.substring(1) : path;
                java.nio.file.Path newPath = java.nio.file.Path.of(System.getProperty("user.dir")).resolve(resolvedPath).normalize();
                if (java.nio.file.Files.exists(newPath) && java.nio.file.Files.isDirectory(newPath)) {
                    System.setProperty("user.dir", newPath.toString());
                } else {
                    err.println("cd: " + path + ": No such file or directory");
                }
            }
        } else if (cmd.equals("type")) {
            if (argsList.size() > 1) {
                String target = argsList.get(1);
                if (target.equals("cd") || target.equals("echo") || target.equals("exit") || target.equals("pwd") || target.equals("type") || target.equals("complete") || target.equals("jobs") || target.equals("history")) {
                    out.println(target + " is a shell builtin");
                } else {
                    String exePath = getPath(target);
                    if (exePath != null) {
                        out.println(target + " is " + exePath);
                    } else {
                        err.println(target + ": not found");
                    }
                }
            }
        } else if (cmd.equals("complete")) {
            if (argsList.size() > 2 && argsList.get(1).equals("-p")) {
                String target = argsList.get(2);
                if (registeredCompletions.containsKey(target)) {
                    out.println("complete -C '" + registeredCompletions.get(target) + "' " + target);
                } else {
                    out.println("complete: " + target + ": no completion specification");
                }
            } else if (argsList.size() > 3 && argsList.get(1).equals("-C")) {
                String scriptPath = argsList.get(2);
                String target = argsList.get(3);
                registeredCompletions.put(target, scriptPath);
            } else if (argsList.size() > 2 && argsList.get(1).equals("-r")) {
                String target = argsList.get(2);
                registeredCompletions.remove(target);
            }
        } else if (cmd.equals("jobs")) {
            reapJobs(out, false);
        } else if (cmd.equals("history")) {
            for (int i = 0; i < historyList.size(); i++) {
                out.printf("%5d  %s\n", i + 1, historyList.get(i));
            }
        } else {
            return false;
        }
        return true;
    }

    public static void main(String[] args) throws Exception {
        while (true) {
            reapJobs(System.out, true);
            setRawMode();
            System.out.print("$ ");
            System.out.flush();
            
            String command = readLineRaw();
            setCookedMode();
            
            if (command == null) {
                break;
            }
            if (!command.trim().isEmpty()) {
                historyList.add(command);
            }
            if (command.isEmpty()) {
                continue;
            }
            java.util.List<String> argsList = parseArguments(command);
            if (argsList.isEmpty()) {
                continue;
            }

            int pipeIndex = argsList.indexOf("|");
            if (pipeIndex != -1) {
                java.util.List<java.util.List<String>> segments = new java.util.ArrayList<>();
                java.util.List<String> currentSegment = new java.util.ArrayList<>();
                for (String arg : argsList) {
                    if (arg.equals("|")) {
                        segments.add(currentSegment);
                        currentSegment = new java.util.ArrayList<>();
                    } else {
                        currentSegment.add(arg);
                    }
                }
                segments.add(currentSegment);

                java.util.List<Chunk> chunks = new java.util.ArrayList<>();
                for (java.util.List<String> seg : segments) {
                    if (seg.isEmpty()) continue;
                    if (isBuiltin(seg.get(0))) {
                        Chunk c = new Chunk();
                        c.isBuiltin = true;
                        c.builtinArgs = seg;
                        chunks.add(c);
                    } else {
                        if (!chunks.isEmpty() && !chunks.get(chunks.size() - 1).isBuiltin) {
                            chunks.get(chunks.size() - 1).externalCmds.add(seg);
                        } else {
                            Chunk c = new Chunk();
                            c.isBuiltin = false;
                            c.externalCmds = new java.util.ArrayList<>();
                            c.externalCmds.add(seg);
                            chunks.add(c);
                        }
                    }
                }

                try {
                    byte[] previousOutput = null;
                    java.util.List<Process> allProcesses = new java.util.ArrayList<>();

                    for (int i = 0; i < chunks.size(); i++) {
                        Chunk c = chunks.get(i);
                        boolean isFirst = (i == 0);
                        boolean isLast = (i == chunks.size() - 1);

                        if (c.isBuiltin) {
                            if (isLast) {
                                executeBuiltin(c.builtinArgs.get(0), c.builtinArgs, System.out, System.err);
                                previousOutput = null;
                            } else {
                                java.io.ByteArrayOutputStream baos = new java.io.ByteArrayOutputStream();
                                executeBuiltin(c.builtinArgs.get(0), c.builtinArgs, new java.io.PrintStream(baos), System.err);
                                previousOutput = baos.toByteArray();
                            }
                        } else {
                            java.util.List<ProcessBuilder> pbs = new java.util.ArrayList<>();
                            for (java.util.List<String> extArgs : c.externalCmds) {
                                pbs.add(new ProcessBuilder(extArgs));
                            }
                            
                            if (isFirst) {
                                pbs.get(0).redirectInput(ProcessBuilder.Redirect.INHERIT);
                            }
                            
                            if (isLast) {
                                pbs.get(pbs.size() - 1).redirectOutput(ProcessBuilder.Redirect.INHERIT);
                            }
                            
                            for (ProcessBuilder pb : pbs) {
                                pb.redirectError(ProcessBuilder.Redirect.INHERIT);
                            }
                            
                            java.util.List<Process> processes;
                            if (pbs.size() == 1) {
                                processes = java.util.Arrays.asList(pbs.get(0).start());
                            } else {
                                processes = ProcessBuilder.startPipeline(pbs);
                            }
                            allProcesses.addAll(processes);
                            
                            if (!isFirst && previousOutput != null) {
                                Process firstProc = processes.get(0);
                                try (java.io.OutputStream os = firstProc.getOutputStream()) {
                                    os.write(previousOutput);
                                }
                                previousOutput = null;
                            }
                            
                            if (!isLast) {
                                Process lastProc = processes.get(processes.size() - 1);
                                lastProc.getInputStream().close();
                            }
                        }
                    }

                    for (Process p : allProcesses) {
                        p.waitFor();
                    }
                } catch (Exception e) {
                    System.out.println("Pipeline execution failed: " + e.getMessage());
                }
                continue;
            }

            String outputFile = null;
            String errorFile = null;
            boolean appendOutput = false;
            boolean appendError = false;
            for (int i = 0; i < argsList.size() - 1; ) {
                if (argsList.get(i).equals(">") || argsList.get(i).equals("1>")) {
                    outputFile = argsList.get(i + 1);
                    argsList.remove(i);
                    argsList.remove(i);
                    appendOutput = false;
                } else if (argsList.get(i).equals(">>") || argsList.get(i).equals("1>>")) {
                    outputFile = argsList.get(i + 1);
                    argsList.remove(i);
                    argsList.remove(i);
                    appendOutput = true;
                } else if (argsList.get(i).equals("2>")) {
                    errorFile = argsList.get(i + 1);
                    argsList.remove(i);
                    argsList.remove(i);
                    appendError = false;
                } else if (argsList.get(i).equals("2>>")) {
                    errorFile = argsList.get(i + 1);
                    argsList.remove(i);
                    argsList.remove(i);
                    appendError = true;
                } else {
                    i++;
                }
            }

            boolean runInBackground = false;
            if (!argsList.isEmpty() && argsList.get(argsList.size() - 1).equals("&")) {
                runInBackground = true;
                argsList.remove(argsList.size() - 1);
            }
            if (argsList.isEmpty()) continue;

            String cmd = argsList.get(0);
            java.io.PrintStream out = System.out;
            if (outputFile != null) {
                try {
                    out = new java.io.PrintStream(new java.io.FileOutputStream(outputFile, appendOutput));
                } catch (Exception e) {
                    System.out.println("bash: " + outputFile + ": No such file or directory");
                    continue;
                }
            }
            
            java.io.PrintStream err = System.err;
            if (errorFile != null) {
                try {
                    err = new java.io.PrintStream(new java.io.FileOutputStream(errorFile, appendError));
                } catch (Exception e) {
                    System.out.println("bash: " + errorFile + ": No such file or directory");
                    if (out != System.out) out.close();
                    continue;
                }
            }

            try {
                if (!executeBuiltin(cmd, argsList, out, err)) {
                    String exePath = getPath(cmd);
                    if (exePath != null) {
                        try {
                            ProcessBuilder pb = new ProcessBuilder(argsList);
                            pb.directory(new File(System.getProperty("user.dir")));
                            if (outputFile != null) {
                                if (appendOutput) {
                                    pb.redirectOutput(ProcessBuilder.Redirect.appendTo(new File(outputFile)));
                                } else {
                                    pb.redirectOutput(new File(outputFile));
                                }
                            } else if (runInBackground) {
                                pb.redirectOutput(ProcessBuilder.Redirect.INHERIT);
                            }
                            if (errorFile != null) {
                                if (appendError) {
                                    pb.redirectError(ProcessBuilder.Redirect.appendTo(new File(errorFile)));
                                } else {
                                    pb.redirectError(new File(errorFile));
                                }
                            } else if (runInBackground) {
                                pb.redirectError(ProcessBuilder.Redirect.INHERIT);
                            }
                            pb.redirectInput(ProcessBuilder.Redirect.INHERIT);
                            Process process = pb.start();
                            if (runInBackground) {
                                int jobId = 1;
                                while (true) {
                                    boolean found = false;
                                    for (Job j : jobsList) {
                                        if (j.id == jobId) {
                                            found = true;
                                            break;
                                        }
                                    }
                                    if (!found) break;
                                    jobId++;
                                }
                                jobsList.add(new Job(jobId, (int)process.pid(), String.join(" ", argsList) + " &", "Running", process));
                                jobsList.sort(java.util.Comparator.comparingInt(j -> j.id));
                                System.out.println("[" + jobId + "] " + process.pid());
                            } else {
                                if (outputFile == null) {
                                    process.getInputStream().transferTo(System.out);
                                }
                                if (errorFile == null) {
                                    process.getErrorStream().transferTo(System.err);
                                }
                                process.waitFor();
                            }
                        } catch (Exception e) {
                            err.println(command + ": command not found");
                        }
                    } else {
                        err.println(command + ": command not found");
                    }
                }
            } finally {
                if (out != System.out) {
                    out.close();
                }
                if (err != System.err) {
                    err.close();
                }
            }
        }
    }

    private static java.util.List<String> parseArguments(String input) {
        java.util.List<String> args = new java.util.ArrayList<>();
        StringBuilder currentArg = new StringBuilder();
        boolean inSingleQuotes = false;
        boolean inDoubleQuotes = false;
        boolean inArg = false;
        
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            
            if (c == '\\' && !inSingleQuotes) {
                if (inDoubleQuotes) {
                    if (i + 1 < input.length()) {
                        char nextC = input.charAt(i + 1);
                        if (nextC == '"' || nextC == '\\' || nextC == '$' || nextC == '`' || nextC == '\n') {
                            currentArg.append(nextC);
                            i++;
                        } else {
                            currentArg.append(c);
                        }
                    } else {
                        currentArg.append(c);
                    }
                    inArg = true;
                } else {
                    if (i + 1 < input.length()) {
                        currentArg.append(input.charAt(i + 1));
                        inArg = true;
                        i++;
                    }
                }
            } else if (c == '\'' && !inDoubleQuotes) {
                inSingleQuotes = !inSingleQuotes;
                inArg = true;
            } else if (c == '"' && !inSingleQuotes) {
                inDoubleQuotes = !inDoubleQuotes;
                inArg = true;
            } else if ((c == ' ' || c == '\t') && !inSingleQuotes && !inDoubleQuotes) {
                if (inArg) {
                    args.add(currentArg.toString());
                    currentArg.setLength(0);
                    inArg = false;
                }
            } else {
                currentArg.append(c);
                inArg = true;
            }
        }
        if (inArg) {
            args.add(currentArg.toString());
        }
        return args;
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
