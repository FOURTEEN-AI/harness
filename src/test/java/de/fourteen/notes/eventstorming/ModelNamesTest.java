package de.fourteen.notes.eventstorming;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The naming rule: a space becomes an underscore, umlauts are allowed, other characters are not.
 */
class ModelNamesTest {

    @TempDir Path temp;

    @Test
    void a_space_becomes_an_underscore_and_umlauts_stay() {
        assertThat(Model.className("Antrag prüfen")).isEqualTo("Antrag_prüfen");
        assertThat(Model.className("Note created")).isEqualTo("Note_created");
    }

    @Test
    void the_schema_accepts_umlauts_and_rejects_characters_that_are_no_java_name()
            throws IOException {
        assertThat(ModelLoader.validate(file("Antrag prüfen"))).isEmpty();
        assertThat(ModelLoader.validate(file("Antrag-prüfen"))).isNotEmpty();
        assertThat(ModelLoader.validate(file("Antrag  prüfen"))).isNotEmpty();
    }

    private Path file(String eventName) throws IOException {
        Path file = Files.createTempFile(temp, "model", ".yaml");
        Files.writeString(
                file,
                """
                context: C
                deciders:
                  - { name: D, kind: service }
                commands:
                  - { name: K, handledBy: D, emits: [%s], payload: [] }
                events:
                  - { name: %s, payload: [] }
                """
                        .formatted(eventName, eventName));
        return file;
    }
}
