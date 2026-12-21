package de.fourteen.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

/**
 * The bounded contexts of the product: every package directly below {@code de.fourteen.notes} in
 * the production sources. The architecture checks run on each of them, so a new context is checked
 * without a change here.
 */
public final class Contexts {

    public static final Path SOURCES = Path.of("src/main/java/de/fourteen/notes");

    private Contexts() {}

    /** The package names in lower case, such as {@code notizen} and {@code erinnerungen}. */
    public static List<String> names() {
        try (Stream<Path> directories = Files.list(SOURCES)) {
            List<String> names =
                    directories
                            .filter(Files::isDirectory)
                            .map(p -> p.getFileName().toString())
                            .sorted()
                            .toList();
            assertThat(names).contains("notizen", "erinnerungen");
            return names;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static Path sources(String context) {
        return SOURCES.resolve(context);
    }

    public static String packageOf(String context) {
        return "de.fourteen.notes." + context;
    }
}
