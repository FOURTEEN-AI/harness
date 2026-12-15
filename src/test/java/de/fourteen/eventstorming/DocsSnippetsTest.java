package de.fourteen.eventstorming;

import static org.assertj.core.api.Assertions.assertThat;

import com.networknt.schema.Error;
import com.networknt.schema.InputFormat;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;
import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;
import tools.jackson.dataformat.yaml.YAMLMapper;

/**
 * The code in the Markdown files must not rot: a Gradle task or a pnpm script in a command of the
 * docs exists, and a YAML block in eventstorming/*.md is valid against eventstorming/schema.json.
 * (The diagrams are generated and checked by DomainModelTest and BoardTest, the links by
 * .github/links.sh.)
 */
class DocsSnippetsTest {

    private static final Set<String> SKIPPED_DIRECTORIES =
            Set.of(".git", ".gradle", "build", "node_modules");
    private static final Set<String> PNPM_COMMANDS =
            Set.of("add", "dlx", "exec", "i", "install", "remove", "run", "test", "update");
    private static final Pattern FENCE =
            Pattern.compile("^```(\\w*)\\n(.*?)^```$", Pattern.DOTALL | Pattern.MULTILINE);
    private static final Pattern INLINE_CODE = Pattern.compile("`([^`\\n]+)`");
    private static final YAMLMapper YAML = YAMLMapper.builder().build();
    private static final ObjectMapper JSON = new ObjectMapper();

    @Test
    void every_command_in_the_docs_names_a_task_or_script_that_exists() throws IOException {
        Set<String> tasks = gradleTasks();
        Set<String> scripts = frontendScripts();
        List<String> findings = new ArrayList<>();
        for (Path doc : markdownFiles()) {
            for (String command : commands(Files.readString(doc))) {
                for (String finding : checkCommand(command, tasks, scripts)) {
                    findings.add(doc + ": " + finding + " (in: " + command.strip() + ")");
                }
            }
        }
        assertThat(findings).isEmpty();
    }

    @Test
    void every_yaml_block_next_to_the_models_is_valid_against_the_schema() throws IOException {
        List<String> findings = new ArrayList<>();
        // Only the docs next to the models show model snippets; YAML elsewhere is another format.
        for (Path doc : markdownFiles()) {
            if (!doc.normalize().startsWith("eventstorming")) {
                continue;
            }
            for (String yaml : fencedBlocks(Files.readString(doc), "yaml")) {
                for (String finding : checkYaml(yaml)) {
                    findings.add(doc + ": " + finding + " (in: " + yaml.strip() + ")");
                }
            }
        }
        assertThat(findings).isEmpty();
    }

    // The sensors: the checks above would find a broken snippet.

    @Test
    void a_task_that_does_not_exist_is_found() {
        Set<String> tasks = Set.of("build", "test", "format");
        assertThat(checkCommand("./gradlew build && ./gradlew nosuchtask", tasks, Set.of()))
                .singleElement()
                .asString()
                .contains("nosuchtask");
        assertThat(
                        checkCommand(
                                "UPDATE=1 ./gradlew cleanTest test --tests '*Board*'",
                                tasks,
                                Set.of()))
                .isEmpty();
        assertThat(checkCommand("./gradlew cleanNoSuchTask", tasks, Set.of())).hasSize(1);
    }

    @Test
    void a_script_that_does_not_exist_is_found() {
        Set<String> scripts = Set.of("dev", "build");
        assertThat(checkCommand("cd frontend && pnpm dev", Set.of(), scripts)).isEmpty();
        assertThat(checkCommand("cd frontend && pnpm install", Set.of(), scripts)).isEmpty();
        assertThat(checkCommand("cd frontend && pnpm run serve", Set.of(), scripts))
                .singleElement()
                .asString()
                .contains("serve");
    }

    @Test
    void yaml_that_breaks_the_schema_is_found() {
        assertThat(
                        checkYaml(
                                """
                                imports:
                                  - context: Notizen
                                    event: Notiz entfernt
                                    payload:
                                      - { name: id, type: NotizId }
                                """))
                .isEmpty();
        assertThat(checkYaml("imports:\n  - { context: Notizen }\n")).isNotEmpty();
        assertThat(checkYaml("unknown: 1\n")).isNotEmpty();
    }

    @Test
    void commands_come_from_sh_blocks_and_inline_code() {
        String markdown =
                """
                Run `./gradlew build` first.

                ```sh
                ./gradlew format
                ```

                ```java
                ./gradlew nothing
                ```
                """;
        assertThat(commands(markdown))
                .containsExactlyInAnyOrder("./gradlew build", "./gradlew format");
    }

    static List<String> checkYaml(String yaml) {
        // A snippet shows a part of a model, so the required top-level keys are not required here.
        ObjectNode schema = (ObjectNode) readJson(ModelLoader.SCHEMA);
        schema.remove("required");
        Schema compiled =
                SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
                        .getSchema(schema.toString());
        List<String> findings = new ArrayList<>();
        for (Error error : compiled.validate(yaml, InputFormat.YAML)) {
            findings.add(error.getInstanceLocation() + " " + error.getMessage());
        }
        return findings;
    }

    static List<String> checkCommand(String command, Set<String> tasks, Set<String> scripts) {
        List<String> findings = new ArrayList<>();
        boolean inFrontend = false;
        for (String segment : command.split("&&|;|\\|\\|?|\\n")) {
            List<String> words = Arrays.stream(segment.strip().split("\\s+")).toList();
            int gradlew = words.indexOf("./gradlew");
            int pnpm = words.indexOf("pnpm");
            if (words.size() > 1 && words.get(0).equals("cd")) {
                inFrontend = words.get(1).equals("frontend");
            } else if (gradlew >= 0) {
                for (String task : gradleTaskNames(words.subList(gradlew + 1, words.size()))) {
                    if (!exists(task, tasks)) {
                        findings.add("Gradle task '" + task + "' does not exist");
                    }
                }
            } else if (pnpm >= 0 && inFrontend) {
                pnpmScript(words.subList(pnpm + 1, words.size()))
                        .filter(script -> !scripts.contains(script))
                        .ifPresent(script ->
                                findings.add(
                                        "pnpm script '"
                                                + script
                                                + "' is not in frontend/package.json"));
            }
        }
        return findings;
    }

    private static List<String> gradleTaskNames(List<String> arguments) {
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

    private static java.util.Optional<String> pnpmScript(List<String> arguments) {
        List<String> words = arguments.stream().filter(a -> !a.startsWith("-")).toList();
        if (words.isEmpty()) {
            return java.util.Optional.empty();
        }
        if (words.get(0).equals("run")) {
            return words.size() > 1
                    ? java.util.Optional.of(words.get(1))
                    : java.util.Optional.empty();
        }
        return PNPM_COMMANDS.contains(words.get(0))
                ? java.util.Optional.empty()
                : java.util.Optional.of(words.get(0));
    }

    private static boolean exists(String task, Set<String> tasks) {
        String name = task.startsWith(":") ? task.substring(1) : task;
        if (tasks.contains(name)) {
            return true;
        }
        // Gradle's clean rule: cleanTest cleans the task test.
        if (name.startsWith("clean") && name.length() > "clean".length()) {
            String target = name.substring("clean".length());
            return tasks.contains(Character.toLowerCase(target.charAt(0)) + target.substring(1));
        }
        return false;
    }

    static List<String> commands(String markdown) {
        List<String> commands = new ArrayList<>();
        Matcher fence = FENCE.matcher(markdown);
        StringBuilder withoutFences = new StringBuilder();
        int last = 0;
        while (fence.find()) {
            withoutFences.append(markdown, last, fence.start());
            last = fence.end();
            if (Set.of("sh", "bash", "shell").contains(fence.group(1))) {
                commands.add(fence.group(2).strip());
            }
        }
        withoutFences.append(markdown.substring(last));
        Matcher inline = INLINE_CODE.matcher(withoutFences);
        while (inline.find()) {
            String code = inline.group(1);
            if (code.contains("./gradlew") || code.startsWith("pnpm ")) {
                commands.add(code);
            }
        }
        return commands;
    }

    static List<String> fencedBlocks(String markdown, String language) {
        List<String> blocks = new ArrayList<>();
        Matcher fence = FENCE.matcher(markdown);
        while (fence.find()) {
            if (fence.group(1).equals(language)) {
                blocks.add(fence.group(2));
            }
        }
        return blocks;
    }

    private static Set<String> gradleTasks() {
        String tasks = System.getProperty("gradle.tasks");
        assertThat(tasks).as("system property gradle.tasks (set by build.gradle)").isNotNull();
        return Set.of(tasks.split(","));
    }

    private static Set<String> frontendScripts() throws IOException {
        JsonNode scripts = readJson(Path.of("frontend/package.json")).path("scripts");
        return Set.copyOf(scripts.propertyNames());
    }

    private static JsonNode readJson(Path file) {
        try {
            return JSON.readTree(Files.readString(file));
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    private static List<Path> markdownFiles() throws IOException {
        List<Path> files = new ArrayList<>();
        Files.walkFileTree(
                Path.of("."),
                new SimpleFileVisitor<>() {
                    @Override
                    public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                        Path name = dir.getFileName();
                        return name != null && SKIPPED_DIRECTORIES.contains(name.toString())
                                ? FileVisitResult.SKIP_SUBTREE
                                : FileVisitResult.CONTINUE;
                    }

                    @Override
                    public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                        if (file.toString().endsWith(".md")) {
                            files.add(file);
                        }
                        return FileVisitResult.CONTINUE;
                    }
                });
        assertThat(files).as("Markdown files").isNotEmpty();
        return files;
    }
}
