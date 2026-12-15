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
 * Auszahlung (model in the test resources, code in {@code de.fourteen.fixture.auszahlung}) listens
 * to {@code Antrag geprüft} of Leistungsantrag, the second example, and is green; each test breaks
 * one thing. Neither has anything to do with the product.
 */
class EventStormingGateImportTest {

    private static final String FIXTURES = "de.fourteen.fixture";
    private static final String BASE = FIXTURES + ".auszahlung";
    private static final Path MODEL = Path.of("src/test/resources/contexts/Auszahlung.yaml");
    private static final Path NEIGHBOR =
            Path.of("src/test/resources/contexts/Leistungsantrag.yaml");
    private static final Path FRONTEND = Path.of("src/test/resources/contexts/frontend");
    private static final String NEIGHBOR_BASE = FIXTURES + ".leistungsantrag";

    private static final JavaClasses NEIGHBOR_MAIN =
            new ClassFileImporter()
                    .withImportOption(location -> !location.contains("/broken/"))
                    .importPackages(NEIGHBOR_BASE);

    @TempDir Path temp;

    @Test
    void the_context_that_imports_an_event_of_its_neighbor_has_no_finding() throws IOException {
        assertThat(check(read(), Files.readString(NEIGHBOR), null, true)).isEmpty();
    }

    @Test
    void an_import_whose_context_is_not_given_is_found() throws IOException {
        assertFinding(
                check(read(), Files.readString(NEIGHBOR), null, false),
                "Imports",
                "has no model of the context Leistungsantrag");
    }

    @Test
    void an_event_that_the_neighbor_does_not_have_is_found() throws IOException {
        String neighbor =
                Files.readString(NEIGHBOR).replace("Antrag geprüft", "Antrag kontrolliert");
        assertFinding(
                check(read(), neighbor, null, true), "Imports", "has no event 'Antrag geprüft'");
    }

    @Test
    void a_payload_type_that_differs_from_the_neighbor_is_found() throws IOException {
        assertFinding(
                check(
                        mutate(
                                "{ name: antragsnummer, type: long }",
                                "{ name: antragsnummer, type: String }"),
                        Files.readString(NEIGHBOR),
                        null,
                        true),
                "Imports",
                "this model says String, the context of the event says long");
    }

    @Test
    void a_payload_field_that_the_neighbor_does_not_have_is_found_in_both_directions()
            throws IOException {
        List<Violation> found =
                check(
                        mutate(
                                "{ name: antragsnummer, type: long }",
                                "{ name: nummer, type: long }"),
                        Files.readString(NEIGHBOR),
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
                          - name: Geprüfte Anträge vormerken
                            on: Antrag geprüft
                            issues: [Zahlung vormerken]
                            invariants:
                              - id: doppelte zustellung aendert nichts
                                rule: Zweimal zugestellt, merkt die Policy die Zahlung nur einmal vor.
                                test: Geprüfte_Anträge_vormerken_Test
                        """,
                        "");
        assertFinding(
                check(withoutPolicy, Files.readString(NEIGHBOR), null, true),
                "Imports",
                "no policy or read model of this context listens");
    }

    @Test
    void a_copy_of_the_event_in_the_own_domain_is_found() throws IOException {
        assertFinding(
                check(read(), Files.readString(NEIGHBOR), "copy", true),
                "Imports",
                "the events ring has its own copy of the event");
    }

    @Test
    void a_command_cannot_emit_an_imported_event() throws IOException {
        assertFinding(
                check(
                        mutate("emits: [Zahlung vorgemerkt]", "emits: [Antrag geprüft]"),
                        Files.readString(NEIGHBOR),
                        null,
                        true),
                "References",
                "emits names 'Antrag geprüft'");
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
            String model, String neighbor, String brokenPackage, boolean withNeighbor)
            throws IOException {
        Path file = temp.resolve("Auszahlung.yaml");
        Files.writeString(file, model);
        Path neighborFile =
                Files.createDirectories(temp.resolve("neighbor")).resolve("Leistungsantrag.yaml");
        Files.writeString(neighborFile, neighbor);
        JavaClasses classes = classes(brokenPackage);
        List<Neighbor> neighbors =
                withNeighbor
                        ? List.of(new Neighbor(neighborFile, NEIGHBOR_BASE, NEIGHBOR_MAIN))
                        : List.of();
        return Gate.check(file, FIXTURES, BASE, classes, classes, neighbors, FRONTEND);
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
