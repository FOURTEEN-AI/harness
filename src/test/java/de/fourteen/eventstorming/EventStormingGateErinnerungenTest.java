package de.fourteen.eventstorming;

import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The gate on the context Erinnerungen, which listens to {@code Notiz entfernt} of Notizen. */
class EventStormingGateErinnerungenTest {

    static final String BASE = "de.fourteen.erinnerungen";

    @Test
    void the_code_is_the_model_of_the_reminders_context() {
        JavaClasses main =
                new ClassFileImporter()
                        .withImportOption(new ImportOption.DoNotIncludeTests())
                        .importPackages(BASE);
        JavaClasses tests =
                new ClassFileImporter()
                        .withImportOption(new EventStormingGateTest.OnlyTests())
                        .importPackages(BASE);
        JavaClasses notesMain =
                new ClassFileImporter()
                        .withImportOption(new ImportOption.DoNotIncludeTests())
                        .importPackages(EventStormingGateTest.BASE);

        List<Violation> violations =
                Gate.check(
                        Path.of("eventstorming/Erinnerungen.yaml"),
                        BASE,
                        main,
                        tests,
                        List.of(
                                new Neighbor(
                                        Path.of("eventstorming/Notizen.yaml"),
                                        EventStormingGateTest.BASE,
                                        notesMain)));

        assertThat(violations).isEmpty();
    }
}
