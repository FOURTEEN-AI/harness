package de.fourteen.notes;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Snapshot of a JSON answer of the API: status and body, in src/test/resources/snapshots/.
 *
 * <p>Values that change from run to run are replaced before the comparison: every instant (ISO 8601
 * with a Z) by {@code <instant>}, and the numbers of the keys in {@link #VARYING_NUMBERS} by {@code
 * <number>}, so the snapshot shows the shape of the answer (fields, types, formats), not the data
 * of a run. The path in the field {@code instance} loses its numbers the same way.
 *
 * <p>A snapshot that is missing or differs fails the test. An intended change is accepted with
 * {@code SNAPSHOT_UPDATE=true ./gradlew test}; the changed files are then a visible diff of the
 * pull request.
 */
public final class JsonSnapshot {

    private static final Path DIRECTORY = Path.of("src/test/resources/snapshots");
    private static final Set<String> VARYING_NUMBERS = Set.of("id", "noteId", "count");
    private static final Pattern INSTANT =
            Pattern.compile("\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}(\\.\\d+)?Z");
    private static final ObjectMapper MAPPER = JsonMapper.builder().build();

    private JsonSnapshot() {}

    /** Compares status and body of the response with the snapshot of that name. */
    public static void assertMatches(String name, MockHttpServletResponse response) {
        String content = contentOf(response);
        assertMatches(
                name, response.getStatus(), content.isBlank() ? null : MAPPER.readTree(content));
    }

    /** Compares the status and the given part of a body with the snapshot of that name. */
    public static void assertMatches(String name, int status, JsonNode body) {
        ObjectNode snapshot = MAPPER.createObjectNode();
        snapshot.put("status", status);
        if (body != null) {
            snapshot.set("body", masked(null, body));
        }
        String actual = MAPPER.writerWithDefaultPrettyPrinter().writeValueAsString(snapshot) + "\n";
        Path file = DIRECTORY.resolve(name + ".json");
        try {
            if ("true".equals(System.getenv("SNAPSHOT_UPDATE"))) {
                Files.createDirectories(DIRECTORY);
                Files.writeString(file, actual, StandardCharsets.UTF_8);
                return;
            }
            assertThat(file)
                    .as(
                            "snapshot %s is missing; create it with SNAPSHOT_UPDATE=true"
                                    .formatted(file))
                    .exists();
            assertThat(actual)
                    .as("snapshot %s; accept an intended change with SNAPSHOT_UPDATE=true", file)
                    .isEqualTo(Files.readString(file, StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String contentOf(MockHttpServletResponse response) {
        try {
            return response.getContentAsString(StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static JsonNode masked(String key, JsonNode node) {
        if (node.isObject()) {
            ObjectNode copy = MAPPER.createObjectNode();
            for (Map.Entry<String, JsonNode> entry : node.properties()) {
                copy.set(entry.getKey(), masked(entry.getKey(), entry.getValue()));
            }
            return copy;
        }
        if (node.isArray()) {
            ArrayNode copy = MAPPER.createArrayNode();
            node.forEach(element -> copy.add(masked(key, element)));
            return copy;
        }
        if (node.isNumber() && VARYING_NUMBERS.contains(key)) {
            return MAPPER.getNodeFactory().stringNode("<number>");
        }
        if (node.isString()) {
            String text = node.stringValue();
            if (INSTANT.matcher(text).matches()) {
                return MAPPER.getNodeFactory().stringNode("<instant>");
            }
            if ("instance".equals(key)) {
                return MAPPER.getNodeFactory().stringNode(text.replaceAll("\\d+", "<number>"));
            }
        }
        return node;
    }
}
