package de.fourteen.eventstorming;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/** The shell commands in the docs: which Gradle tasks and pnpm scripts they name. */
final class DocCommands {

    private static final Set<String> SHELL = Set.of("sh", "bash", "shell");
    private static final Set<String> PNPM_COMMANDS =
            Set.of("add", "dlx", "exec", "i", "install", "remove", "run", "test", "update");

    private static final Pattern SEPARATOR = Pattern.compile("&&|;|\\|\\|?|\\n");

    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    private final Set<String> tasks;
    private final Set<String> scripts;
    private final List<String> findings = new ArrayList<>();
    private boolean inFrontend;

    private DocCommands(Set<String> tasks, Set<String> scripts) {
        this.tasks = tasks;
        this.scripts = scripts;
    }

    /** The commands of a Markdown text: shell blocks, and inline code that runs gradlew or pnpm. */
    static List<String> commands(String markdown) {
        List<String> commands = new ArrayList<>();
        MarkdownDocs.fencedBlocks(markdown, SHELL).forEach(block -> commands.add(block.strip()));
        for (String code : MarkdownDocs.inlineCode(markdown)) {
            if (code.contains("./gradlew") || code.startsWith("pnpm ")) {
                commands.add(code);
            }
        }
        return commands;
    }

    /** What is wrong in the command: a task or script that does not exist. */
    static List<String> check(String command, Set<String> tasks, Set<String> scripts) {
        DocCommands checker = new DocCommands(tasks, scripts);
        for (String segment : SEPARATOR.split(command)) {
            checker.segment(Arrays.asList(WHITESPACE.split(segment.strip())));
        }
        return checker.findings;
    }

    private void segment(List<String> words) {
        int gradlew = words.indexOf("./gradlew");
        int pnpm = words.indexOf("pnpm");
        if (words.size() > 1 && words.get(0).equals("cd")) {
            inFrontend = words.get(1).equals("frontend");
        } else if (gradlew >= 0) {
            gradle(words.subList(gradlew + 1, words.size()));
        } else if (pnpm >= 0 && inFrontend) {
            pnpm(words.subList(pnpm + 1, words.size()));
        }
    }

    private void gradle(List<String> arguments) {
        for (String task : taskNames(arguments)) {
            if (!exists(task)) {
                findings.add("Gradle task '" + task + "' does not exist");
            }
        }
    }

    private void pnpm(List<String> arguments) {
        script(arguments)
                .filter(script -> !scripts.contains(script))
                .ifPresent(script ->
                        findings.add(
                                "pnpm script '" + script + "' is not in frontend/package.json"));
    }

    private static List<String> taskNames(List<String> arguments) {
        List<String> names = new ArrayList<>();
        for (int i = 0; i < arguments.size(); i++) {
            String argument = arguments.get(i);
            if (argument.equals("--tests")) {
                i++; // its value is a test filter, no task
            } else if (!argument.startsWith("-") && !argument.startsWith("'")) {
                names.add(argument);
            }
        }
        return names;
    }

    private static Optional<String> script(List<String> arguments) {
        List<String> words = arguments.stream().filter(a -> !a.startsWith("-")).toList();
        if (words.isEmpty()
                || (PNPM_COMMANDS.contains(words.get(0)) && !words.get(0).equals("run"))) {
            return Optional.empty();
        }
        int name = words.get(0).equals("run") ? 1 : 0;
        return words.size() > name ? Optional.of(words.get(name)) : Optional.empty();
    }

    private boolean exists(String task) {
        String name = task.startsWith(":") ? task.substring(1) : task;
        // Gradle's clean rule: cleanTest cleans the task test.
        String cleaned =
                name.startsWith("clean") ? decapitalize(name.substring("clean".length())) : "";
        return tasks.contains(name) || (!cleaned.isEmpty() && tasks.contains(cleaned));
    }

    private static String decapitalize(String name) {
        return name.isEmpty() ? name : Character.toLowerCase(name.charAt(0)) + name.substring(1);
    }
}
