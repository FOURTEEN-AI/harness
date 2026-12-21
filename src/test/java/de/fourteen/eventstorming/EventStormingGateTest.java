package de.fourteen.eventstorming;

import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.core.importer.Location;
import de.fourteen.architecture.Contexts;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * The gate on the code of this repository, for every context: the model {@code
 * eventstorming/<Context>.yaml} and the code of {@code de.fourteen.notes.<context>} say the same,
 * in both directions. Every finding names the element of the model, the element of the code and the
 * direction. A new context is checked without a change here: the contexts are the packages below
 * {@code de.fourteen}, the neighbors are the contexts named in {@code imports} of the model.
 */
class EventStormingGateTest {

    private static final Path MODELS = Path.of("eventstorming");

    static List<String> contexts() {
        return Contexts.names();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("contexts")
    void the_code_is_the_model_of_the_context(String context) {
        Path modelFile = modelOf(context);
        String base = Contexts.packageOf(context);

        List<Violation> violations =
                Gate.check(modelFile, base, main(base), tests(base), neighborsOf(modelFile));

        assertThat(violations).isEmpty();
    }

    @Test
    void every_model_is_the_model_of_a_context_with_code() {
        List<String> packages = Contexts.names();
        List<String> models =
                files().map(f -> f.getFileName().toString())
                        .map(n -> n.substring(0, n.length() - ".yaml".length()))
                        .map(n -> n.toLowerCase(Locale.ROOT))
                        .toList();

        assertThat(models).containsExactlyInAnyOrderElementsOf(packages);
    }

    /** The model of a context: {@code eventstorming/<Context>.yaml}, the name in any case. */
    private static Path modelOf(String context) {
        return files().filter(f -> nameOf(f).toLowerCase(Locale.ROOT).equals(context))
                .findFirst()
                .orElseThrow(() ->
                        new AssertionError(
                                "the package de.fourteen.notes."
                                        + context
                                        + " has no model "
                                        + MODELS
                                        + "/<Context>.yaml"));
    }

    private static List<Neighbor> neighborsOf(Path modelFile) {
        if (!ModelLoader.validate(modelFile).isEmpty()) {
            return List.of();
        }
        return ModelLoader.load(modelFile).imports().stream()
                .map(Model.Import::context)
                .distinct()
                .flatMap(name ->
                        files().filter(f -> nameOf(f).equals(name)).map(f -> neighbor(name, f)))
                .toList();
    }

    private static Neighbor neighbor(String name, Path modelFile) {
        String base = Contexts.packageOf(name.toLowerCase(Locale.ROOT));
        return new Neighbor(modelFile, base, main(base));
    }

    private static String nameOf(Path file) {
        String name = file.getFileName().toString();
        return name.substring(0, name.length() - ".yaml".length());
    }

    private static Stream<Path> files() {
        try (Stream<Path> found = Files.list(MODELS)) {
            return found.filter(f -> f.toString().endsWith(".yaml")).sorted().toList().stream();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static JavaClasses main(String base) {
        return new ClassFileImporter()
                .withImportOption(new ImportOption.DoNotIncludeTests())
                .importPackages(base);
    }

    private static JavaClasses tests(String base) {
        return new ClassFileImporter().withImportOption(new OnlyTests()).importPackages(base);
    }

    /** The compiled test classes. */
    static final class OnlyTests implements ImportOption {
        @Override
        public boolean includes(Location location) {
            return location.matches(Pattern.compile(".*/build/classes/java/test/.*"));
        }
    }
}
