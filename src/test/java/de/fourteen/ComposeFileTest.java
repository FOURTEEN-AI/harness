package de.fourteen;

import static org.assertj.core.api.Assertions.assertThat;

import com.networknt.schema.Error;
import com.networknt.schema.InputFormat;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * compose.yaml is valid against the Compose Specification. The schema is a copy of
 * https://github.com/compose-spec/compose-spec/blob/main/schema/compose-spec.json (taken on
 * 2026-12-20); a newer one replaces the file. Its {@code $id} is relative, which the validator
 * refuses, so it is made absolute on loading.
 */
class ComposeFileTest {

    private static final Path SCHEMA = Path.of("src/test/resources/schemas/compose-spec.json");

    @Test
    void compose_yaml_is_valid() throws IOException {
        assertThat(findings(Files.readString(Path.of("compose.yaml")))).isEmpty();
    }

    @Test
    void finds_an_unknown_key_of_a_service() {
        assertThat(findings("services:\n  app:\n    imag: postgres:18\n")).isNotEmpty();
    }

    @Test
    void finds_a_wrong_type() {
        assertThat(findings("services:\n  app:\n    image: postgres:18\n    mem_limit: [512m]\n"))
                .isNotEmpty();
    }

    private static List<String> findings(String yaml) {
        try {
            Schema schema =
                    SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
                            .getSchema(
                                    Files.readString(SCHEMA)
                                            .replace(
                                                    "\"$id\": \"compose_spec.json\"",
                                                    "\"$id\": \"https://compose-spec.io/schema/compose-spec.json\""));
            return schema.validate(yaml, InputFormat.YAML).stream().map(Error::getMessage).toList();
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }
}
