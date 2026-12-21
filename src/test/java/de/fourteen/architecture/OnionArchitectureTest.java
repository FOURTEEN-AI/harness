package de.fourteen.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Of every context: dependencies point inwards only: web and infrastructure → application → domain.
 * Checked on the imports of the sources, so no other ring is reached by name either.
 */
class OnionArchitectureTest {

    private static final Pattern IMPORT =
            Pattern.compile("^import\\s+(?:static\\s+)?([\\w.]+)", Pattern.MULTILINE);

    static List<String> contexts() {
        return Contexts.names();
    }

    @ParameterizedTest
    @MethodSource("contexts")
    void domain_uses_only_the_jdk(String context) throws IOException {
        assertThat(imports(context, "domain"))
                .allSatisfy(i ->
                        assertThat(i)
                                .matches(
                                        "(java\\.|org\\.jspecify\\.annotations\\.|org\\.jmolecules\\.|"
                                                + "de\\.fourteen\\.notes\\."
                                                + context
                                                + "\\.(domain|events)\\.).*"));
    }

    /**
     * The events are what other contexts see: they know the JDK, jMolecules, the annotation of the
     * named interface and each other, and no other ring of the context.
     */
    @ParameterizedTest
    @MethodSource("contexts")
    void events_know_no_other_ring(String context) throws IOException {
        assertThat(imports(context, "events"))
                .allSatisfy(i ->
                        assertThat(i)
                                .matches(
                                        "(java\\.|org\\.jspecify\\.annotations\\.|org\\.jmolecules\\.|"
                                                + "org\\.springframework\\.modulith\\.NamedInterface|"
                                                + "de\\.fourteen\\.notes\\."
                                                + context
                                                + "\\.events\\.).*"));
    }

    @ParameterizedTest
    @MethodSource("contexts")
    void application_knows_neither_web_nor_infrastructure(String context) throws IOException {
        assertThat(imports(context, "application"))
                .noneMatch(i ->
                        i.startsWith(Contexts.packageOf(context) + ".web.")
                                || i.startsWith(Contexts.packageOf(context) + ".infrastructure.")
                                || i.startsWith("org.springframework.web.")
                                || i.startsWith("org.springframework.http.")
                                || i.startsWith("org.springframework.jdbc."));
    }

    @ParameterizedTest
    @MethodSource("contexts")
    void infrastructure_implements_only_ports(String context) throws IOException {
        String port = Contexts.packageOf(context) + ".application.DomainEvents";
        assertThat(imports(context, "infrastructure"))
                .noneMatch(i ->
                        i.startsWith(Contexts.packageOf(context) + ".web.")
                                || (i.startsWith(Contexts.packageOf(context) + ".application.")
                                        && !i.equals(port)));
    }

    @ParameterizedTest
    @MethodSource("contexts")
    void web_does_not_reach_into_infrastructure(String context) throws IOException {
        assertThat(imports(context, "web"))
                .noneMatch(i -> i.startsWith(Contexts.packageOf(context) + ".infrastructure."));
    }

    @ParameterizedTest
    @MethodSource("contexts")
    void every_class_lives_in_a_ring(String context) throws IOException {
        try (Stream<Path> files = Files.list(Contexts.sources(context))) {
            assertThat(
                            files.filter(Files::isRegularFile)
                                    .map(p -> p.getFileName().toString())
                                    .filter(n -> !n.equals("package-info.java")))
                    .allMatch(n -> n.endsWith("Application.java"));
        }
    }

    /** The imports of a ring; a context need not have every ring, but it has a domain. */
    private static List<String> imports(String context, String ring) throws IOException {
        Path directory = Contexts.sources(context).resolve(ring);
        if (!Files.exists(directory)) {
            assertThat(ring).isNotEqualTo("domain");
            return List.of();
        }
        try (Stream<Path> files = Files.walk(directory)) {
            List<Path> sources = files.filter(p -> p.toString().endsWith(".java")).toList();
            assertThat(sources).isNotEmpty();
            return sources.stream()
                    .flatMap(p -> {
                        try {
                            Matcher m = IMPORT.matcher(Files.readString(p));
                            return m.results().map(r -> r.group(1)).toList().stream();
                        } catch (IOException e) {
                            throw new java.io.UncheckedIOException(e);
                        }
                    })
                    .toList();
        }
    }
}
