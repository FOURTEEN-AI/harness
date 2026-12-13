package de.fourteen.eventstorming;

import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * A context that listens to an event of another context imports it: the model lists it under {@code
 * imports}, and the gate compares it with the model and the code of that context. The context
 * Erinnerungen (model in the test resources, code in {@code de.fourteen.fixture.erinnerungen})
 * listens to {@code Notiz entfernt} of Notizen and is green; each test breaks one thing.
 */
class EventStormingGateImportTest {

    private static final String FIXTURES = "de.fourteen.fixture";
    private static final String BASE = FIXTURES + ".erinnerungen";
    private static final Path MODEL = Path.of("src/test/resources/contexts/Erinnerungen.yaml");
    private static final Path NOTES = Path.of("eventstorming/Notizen.yaml");

    private static final JavaClasses NOTES_MAIN =
            new ClassFileImporter()
                    .withImportOption(new ImportOption.DoNotIncludeTests())
                    .importPackages("de.fourteen.notizen");

    @TempDir Path temp;

    @Test
    void the_context_that_imports_an_event_of_its_neighbor_has_no_finding() throws IOException {
        assertThat(check(read(), Files.readString(NOTES), null, true)).isEmpty();
    }

    @Test
    void an_import_whose_context_is_not_given_is_found() throws IOException {
        assertFinding(
                check(read(), Files.readString(NOTES), null, false),
                "Imports",
                "has no model of the context Notizen");
    }

    @Test
    void an_event_that_the_neighbor_does_not_have_is_found() throws IOException {
        String notes = Files.readString(NOTES).replace("Notiz entfernt", "Notiz gelöscht");
        assertFinding(check(read(), notes, null, true), "Imports", "has no event 'Notiz entfernt'");
    }

    @Test
    void a_payload_type_that_differs_from_the_neighbor_is_found() throws IOException {
        assertFinding(
                check(
                        mutate("{ name: id, type: NotizId }", "{ name: id, type: Anzahl }"),
                        Files.readString(NOTES),
                        null,
                        true),
                "Imports",
                "this model says Anzahl, the context of the event says NotizId");
    }

    @Test
    void a_payload_field_that_the_neighbor_does_not_have_is_found_in_both_directions()
            throws IOException {
        List<Violation> found =
                check(
                        mutate("{ name: id, type: NotizId }", "{ name: nummer, type: NotizId }"),
                        Files.readString(NOTES),
                        null,
                        true);
        assertThat(found)
                .anySatisfy(v -> {
                    assertThat(v.check()).isEqualTo("Imports");
                    assertThat(v.direction()).isEqualTo(Violation.MODEL_TO_CODE);
                })
                .anySatisfy(v -> {
                    assertThat(v.check()).isEqualTo("Imports");
                    assertThat(v.direction()).isEqualTo(Violation.CODE_TO_MODEL);
                });
    }

    @Test
    void an_import_that_nothing_listens_to_is_found() throws IOException {
        String withoutPolicy =
                mutate(
                        """
                        policies:
                          - name: Erinnerungen zu entfernter Notiz verwerfen
                            on: Notiz entfernt
                            issues: [Erinnerungen verwerfen]
                            invariants:
                              - id: doppelte zustellung aendert nichts
                                rule: Zweimal zugestellt, verwirft die Policy die Erinnerungen der Notiz nur einmal.
                                test: Erinnerungen_zu_entfernter_Notiz_verwerfen_Test
                        """,
                        "");
        assertFinding(
                check(withoutPolicy, Files.readString(NOTES), null, true),
                "Imports",
                "no policy or read model of this context listens");
    }

    @Test
    void a_copy_of_the_event_in_the_own_domain_is_found() throws IOException {
        assertFinding(
                check(read(), Files.readString(NOTES), "copy", true),
                "Imports",
                "the domain has its own copy of the event");
    }

    @Test
    void a_command_cannot_emit_an_imported_event() throws IOException {
        assertFinding(
                check(
                        mutate("emits: [Erinnerung verworfen]", "emits: [Notiz entfernt]"),
                        Files.readString(NOTES),
                        null,
                        true),
                "References",
                "emits names 'Notiz entfernt'");
    }

    // ---- Helpers ----------------------------------------------------------------------------

    private static String read() throws IOException {
        return Files.readString(MODEL);
    }

    private static String mutate(String old, String replacement) throws IOException {
        String model = read();
        assertThat(model).as("the change must find its text: %s", old).contains(old);
        return model.replaceFirst(Pattern.quote(old), Matcher.quoteReplacement(replacement));
    }

    private static void assertFinding(List<Violation> found, String check, String text) {
        assertThat(found)
                .as("findings of the gate")
                .anySatisfy(v -> {
                    assertThat(v.check()).isEqualTo(check);
                    assertThat(v.toString()).contains(text);
                });
    }

    private List<Violation> check(
            String model, String notes, String brokenPackage, boolean withNeighbor)
            throws IOException {
        Path file = temp.resolve("Erinnerungen.yaml");
        Files.writeString(file, model);
        Path notesFile = Files.createDirectories(temp.resolve("neighbor")).resolve("Notizen.yaml");
        Files.writeString(notesFile, notes);
        JavaClasses classes = classes(brokenPackage);
        List<Neighbor> neighbors =
                withNeighbor
                        ? List.of(new Neighbor(notesFile, "de.fourteen.notizen", NOTES_MAIN))
                        : List.of();
        return Gate.check(file, FIXTURES, BASE, classes, classes, neighbors);
    }

    /** The fixture classes, plus the classes of one package of {@code broken}. */
    private static JavaClasses classes(String brokenPackage) {
        ImportOption only =
                location ->
                        !location.contains("/broken/")
                                || (brokenPackage != null
                                        && location.contains("/broken/" + brokenPackage + "/"));
        return new ClassFileImporter().withImportOption(only).importPackages(BASE);
    }
}
