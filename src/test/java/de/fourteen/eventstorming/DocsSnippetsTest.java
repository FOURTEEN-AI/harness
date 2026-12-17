package de.fourteen.eventstorming;

import static org.assertj.core.api.Assertions.assertThat;

import com.networknt.schema.Error;
import com.networknt.schema.InputFormat;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * The code in the Markdown files must not rot: a Gradle task or a pnpm script in a command of the
 * docs exists, and a YAML block in eventstorming/*.md is valid against eventstorming/schema.json.
 * (The diagrams are generated and checked by DomainModelTest and BoardTest, the links by
 * .github/links.sh.)
 *
 * <p>What it reads: every Markdown file, the Gradle task names, frontend/package.json and
 * eventstorming/schema.json. The pre-commit hook runs it only when one of these, or this test and
 * its helpers, is staged (.githooks/pre-commit); a new input must be added there.
 */
class DocsSnippetsTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    @Test
    void every_command_in_the_docs_names_a_task_or_script_that_exists() throws IOException {
        Set<String> tasks = gradleTasks();
        Set<String> scripts = frontendScripts();
        List<String> findings = new ArrayList<>();
        for (Path doc : MarkdownDocs.files()) {
            for (String command : DocCommands.commands(Files.readString(doc))) {
                for (String finding : DocCommands.check(command, tasks, scripts)) {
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
        for (Path doc : MarkdownDocs.files()) {
            if (!doc.normalize().startsWith("eventstorming")) {
                continue;
            }
            for (String yaml : MarkdownDocs.fencedBlocks(Files.readString(doc), Set.of("yaml"))) {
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
        assertThat(DocCommands.check("./gradlew build && ./gradlew nosuchtask", tasks, Set.of()))
                .singleElement()
                .asString()
                .contains("nosuchtask");
        assertThat(
                        DocCommands.check(
                                "UPDATE=1 ./gradlew cleanTest test --tests '*Board*'",
                                tasks,
                                Set.of()))
                .isEmpty();
        assertThat(DocCommands.check("./gradlew cleanNoSuchTask", tasks, Set.of())).hasSize(1);
    }

    @Test
    void a_script_that_does_not_exist_is_found() {
        Set<String> scripts = Set.of("dev", "build");
        assertThat(DocCommands.check("cd frontend && pnpm dev", Set.of(), scripts)).isEmpty();
        assertThat(DocCommands.check("cd frontend && pnpm install", Set.of(), scripts)).isEmpty();
        assertThat(DocCommands.check("cd frontend && pnpm run serve", Set.of(), scripts))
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
        assertThat(DocCommands.commands(markdown))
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
            throw new UncheckedIOException(e);
        }
    }
}
