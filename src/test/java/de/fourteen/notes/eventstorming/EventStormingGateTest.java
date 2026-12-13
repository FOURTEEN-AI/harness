package de.fourteen.notes.eventstorming;

import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * The gate on the code of this repository: the model {@code eventstorming/notes.yaml} and the code
 * say the same, in both directions. Every finding names the element of the model, the element of
 * the code and the direction.
 */
class EventStormingGateTest {

    static final String BASE = "de.fourteen.notes";

    @Test
    void the_code_is_the_model_of_the_notes_context() {
        JavaClasses main =
                new ClassFileImporter()
                        .withImportOption(new ImportOption.DoNotIncludeTests())
                        .importPackages(BASE);
        JavaClasses tests =
                new ClassFileImporter().withImportOption(new OnlyTests()).importPackages(BASE);

        List<Violation> violations =
                Gate.check(Path.of("eventstorming/notes.yaml"), BASE, main, tests);

        assertThat(violations).isEmpty();
    }

    /** The compiled test classes. */
    static final class OnlyTests implements ImportOption {
        @Override
        public boolean includes(com.tngtech.archunit.core.importer.Location location) {
            return location.matches(
                    java.util.regex.Pattern.compile(".*/build/classes/java/test/.*"));
        }
    }
}
