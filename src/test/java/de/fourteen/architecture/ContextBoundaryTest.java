package de.fourteen.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * A context knows the events of another context and nothing else of it: the ring {@code events} is
 * its published language. Every name of the form {@code de.fourteen.notes.<other>.<ring>} in the
 * source of a context, import or not, must have the ring {@code events}.
 */
class ContextBoundaryTest {

    static List<String> contexts() {
        return Contexts.names();
    }

    @ParameterizedTest
    @MethodSource("contexts")
    void a_context_knows_only_the_events_of_another_context(String context) throws IOException {
        List<String> others = Contexts.names().stream().filter(c -> !c.equals(context)).toList();
        Pattern other =
                Pattern.compile(
                        "de\\.fourteen\\.notes\\.(" + String.join("|", others) + ")\\.(\\w+)");
        assertThat(others).isNotEmpty();
        assertThat(references(context, other))
                .as("references of %s to another context that are not an event", context)
                .isEmpty();
    }

    @Test
    void the_check_finds_a_reference_to_the_domain_of_another_context() {
        Pattern other = Pattern.compile("de\\.fourteen\\.notes\\.(notizen)\\.(\\w+)");
        Matcher m = other.matcher("import de.fourteen.notes.notizen.domain.NotizId;");
        assertThat(m.find()).isTrue();
        assertThat(m.group(2)).isNotEqualTo("events");
    }

    private static List<String> references(String context, Pattern other) throws IOException {
        try (Stream<Path> files = Files.walk(Contexts.sources(context))) {
            return files.filter(p -> p.toString().endsWith(".java"))
                    .flatMap(p -> violations(p, other))
                    .toList();
        }
    }

    private static Stream<String> violations(Path file, Pattern other) {
        try {
            return other.matcher(Files.readString(file))
                    .results()
                    .filter(r -> !r.group(2).equals("events"))
                    .map(r -> file.getFileName() + ": " + r.group());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
