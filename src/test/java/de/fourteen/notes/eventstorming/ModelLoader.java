package de.fourteen.notes.eventstorming;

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
import tools.jackson.databind.JsonNode;
import tools.jackson.dataformat.yaml.YAMLMapper;

/** Reads the YAML file: validates it against the JSON Schema, then builds the {@link Model}. */
public final class ModelLoader {

    public static final Path SCHEMA = Path.of("eventstorming/schema.json");

    private static final YAMLMapper YAML = YAMLMapper.builder().build();

    private ModelLoader() {}

    /** The findings of the schema; empty if the file is valid. */
    public static List<Violation> validate(Path model) {
        Schema schema =
                SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
                        .getSchema(read(SCHEMA));
        List<Violation> violations = new ArrayList<>();
        for (Error error : schema.validate(read(model), InputFormat.YAML)) {
            violations.add(
                    new Violation(
                            "Schema",
                            model.getFileName() + " " + error.getInstanceLocation(),
                            "-",
                            Violation.MODEL,
                            error.getMessage()));
        }
        return violations;
    }

    /** The model of a file that is valid against the schema. */
    public static Model load(Path model) {
        JsonNode tree = YAML.readTree(read(model));
        return YAML.treeToValue(tree, Model.class);
    }

    private static String read(Path file) {
        try {
            return Files.readString(file);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
