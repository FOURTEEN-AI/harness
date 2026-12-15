package de.fourteen.eventstorming;

import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The gate must fail for every kind of violation. The context Leistungsantrag (model in the test
 * resources, code in {@code de.fourteen.fixture.leistungsantrag}) is green; each test breaks it in
 * one way, in the model (the YAML text is changed) or in the code (a class of a package {@code
 * broken.*} is added), and expects the finding. A change that does nothing fails the test, so no
 * variant is silent.
 */
class EventStormingGateNegativeTest {

    private static final String FIXTURES = "de.fourteen.fixture";
    private static final String BASE = FIXTURES + ".leistungsantrag";
    private static final Path MODEL = Path.of("src/test/resources/contexts/Leistungsantrag.yaml");

    private static final Path FRONTEND = Path.of("src/test/resources/contexts/frontend");

    @TempDir Path temp;

    // ---- The fixture is green --------------------------------------------------------------

    @Test
    void the_fixture_context_has_no_finding() throws IOException {
        assertThat(check(Files.readString(MODEL), null)).isEmpty();
    }

    // ---- Broken in the model ----------------------------------------------------------------

    @Test
    void a_file_that_is_not_named_after_its_context_is_found() throws IOException {
        List<Violation> found = check(read(), null, "antrag.yaml");
        assertThat(found)
                .anySatisfy(v -> {
                    assertThat(v.check()).isEqualTo("File");
                    assertThat(v.toString()).contains("Leistungsantrag.yaml, not antrag.yaml");
                });
    }

    @Test
    void a_context_whose_package_is_not_its_name_is_found() throws IOException {
        assertFinding(
                mutate("context: Leistungsantrag", "context: Antragswesen"),
                null,
                "Package",
                "de.fourteen.fixture.antragswesen");
    }

    @Test
    void a_file_that_breaks_the_schema_is_found() throws IOException {
        assertFinding(mutate("    kind: service\n", ""), null, "Schema", "kind");
    }

    @Test
    void a_reference_into_the_void_is_found() throws IOException {
        assertFinding(
                mutate("emits: [Antrag eingereicht]", "emits: [Gibt es nicht]"),
                null,
                "References",
                "Gibt es nicht");
    }

    @Test
    void a_name_used_twice_is_found() throws IOException {
        assertFinding(
                mutate("name: Antrag geprüft", "name: Antrag prüfen")
                        .replace("emits: [Antrag geprüft]", "emits: [Antrag prüfen]")
                        .replace("on: Antrag eingereicht", "on: Antrag eingereicht"),
                null,
                "References",
                "used twice");
    }

    @Test
    void two_commands_for_one_decider_are_found() throws IOException {
        assertFinding(
                mutate("handledBy: Prüfung", "handledBy: Antrag"),
                null,
                "References",
                "exactly one command");
    }

    @Test
    void an_element_missing_in_the_code_is_found() throws IOException {
        assertFinding(
                mutate(
                        "policies:\n",
                        "  - name: Antrag widerrufen\n    payload: []\n\npolicies:\n"),
                null,
                "Elements",
                "Antrag_widerrufen");
    }

    @Test
    void an_element_missing_in_the_model_is_found() throws IOException {
        String withoutPolicy =
                mutate(
                        """
                        policies:
                          - name: Eingereichte Anträge prüfen
                            on: Antrag eingereicht
                            issues: [Antrag prüfen]
                            invariants:
                              - id: doppelte zustellung aendert nichts
                                rule: Zweimal zugestellt, löst die Policy das Command nur einmal aus.
                                test: Eingereichte_Anträge_prüfen_Test
                        """,
                        "");
        assertFinding(withoutPolicy, null, "Elements", "Eingereichte_Anträge_prüfen");
    }

    @Test
    void a_class_that_the_model_does_not_know_is_found() throws IOException {
        assertFinding(read(), "extraevent", "Elements", "Antrag_widerrufen");
    }

    @Test
    void a_payload_field_with_another_name_is_found_in_both_directions() throws IOException {
        List<Violation> found =
                check(
                        mutate(
                                "{ name: antragsnummer, type: Antragsnummer }",
                                "{ name: nummer, type: Antragsnummer }"),
                        null);
        assertThat(found)
                .anySatisfy(v -> {
                    assertThat(v.check()).isEqualTo("Payload");
                    assertThat(v.direction()).isEqualTo(Violation.MODEL_TO_CODE);
                })
                .anySatisfy(v -> {
                    assertThat(v.check()).isEqualTo("Payload");
                    assertThat(v.direction()).isEqualTo(Violation.CODE_TO_MODEL);
                });
    }

    @Test
    void a_payload_type_that_differs_is_found() throws IOException {
        assertFinding(
                mutate(
                        "{ name: antragsnummer, type: Antragsnummer }",
                        "{ name: antragsnummer, type: Antrag }"),
                null,
                "Payload",
                "the model says Antrag");
    }

    @Test
    void a_payload_type_that_is_no_value_object_is_found() throws IOException {
        assertFinding(
                mutate(
                        "{ name: antragsnummer, type: Antragsnummer }",
                        "{ name: antragsnummer, type: Antrag }"),
                null,
                "Business type",
                "@ValueObject");
    }

    @Test
    void an_optional_field_that_is_not_nullable_is_found() throws IOException {
        assertFinding(
                mutate(
                        "{ name: antragsnummer, type: Antragsnummer }",
                        "{ name: antragsnummer, type: Antragsnummer, optional: true }"),
                null,
                "Payload",
                "not @Nullable");
    }

    @Test
    void an_invariant_without_a_test_class_is_found() throws IOException {
        assertFinding(
                mutate("test: Antrag_einreichen_Test", "test: Gibt_es_nicht_Test"),
                null,
                "Invariant",
                "Gibt_es_nicht_Test");
    }

    @Test
    void an_invariant_without_a_nested_class_is_found() throws IOException {
        assertFinding(
                mutate("id: nur entwurf einreichbar", "id: ganz anderer name"),
                null,
                "Invariant",
                "ganz_anderer_name");
    }

    @Test
    void a_decider_of_the_wrong_kind_is_found() throws IOException {
        assertFinding(
                mutate("kind: service", "kind: aggregate"),
                null,
                "Elements",
                "the model says aggregate");
    }

    @Test
    void a_command_for_another_decider_than_the_code_has_is_found() throws IOException {
        String swapped =
                mutate("handledBy: Antrag\n", "handledBy: SWAP\n")
                        .replace("handledBy: Prüfung", "handledBy: Antrag")
                        .replace("handledBy: SWAP", "handledBy: Prüfung");
        List<Violation> found = check(swapped, null);
        assertThat(found).extracting(Violation::check).contains("Command → decider");
        assertThat(found).extracting(Violation::check).contains("Command ↔ application service");
    }

    @Test
    void an_event_that_a_decider_does_not_send_is_found() throws IOException {
        assertFinding(
                mutate("emits: [Antrag eingereicht]", "emits: [Antrag geprüft]"),
                null,
                "Decider → event",
                "no handler of the decider returns Antrag_geprüft");
        assertFinding(
                mutate("emits: [Antrag eingereicht]", "emits: [Antrag geprüft]"),
                null,
                "Decider → event",
                "returns Antrag_eingereicht");
    }

    @Test
    void a_policy_that_issues_another_command_is_found() throws IOException {
        assertFinding(
                mutate("issues: [Antrag prüfen]", "issues: [Antrag einreichen]"),
                null,
                "Policy → command",
                "Antrag_einreichen");
    }

    @Test
    void a_policy_on_another_event_is_found() throws IOException {
        assertFinding(
                mutate("on: Antrag eingereicht", "on: Antrag geprüft"),
                null,
                "Event → policy",
                "Antrag_geprüft");
    }

    @Test
    void a_read_model_from_other_events_is_found() throws IOException {
        assertFinding(
                mutate("from: [Antrag eingereicht, Antrag geprüft]", "from: [Antrag eingereicht]"),
                null,
                "Event → read model",
                "from");
    }

    @Test
    void an_overload_without_an_event_in_the_model_is_found() throws IOException {
        String withoutEvent =
                mutate(
                                """
                                  - name: Antrag geprüft
                                    payload:
                                      - { name: antragsnummer, type: long }
                                """,
                                "")
                        .replace("emits: [Antrag geprüft]", "emits: [Antrag eingereicht]")
                        .replace(
                                "from: [Antrag eingereicht, Antrag geprüft]",
                                "from: [Antrag eingereicht]");
        assertFinding(withoutEvent, null, "Port", "Antrag_geprüft");
    }

    // ---- Broken in the code -----------------------------------------------------------------

    @Test
    void an_event_without_an_overload_is_found() throws IOException {
        String withEvent =
                mutate(
                        "policies:\n",
                        "  - name: Antrag widerrufen\n    payload:\n      - { name: antragsnummer, type: Antragsnummer }\n\npolicies:\n");
        assertFinding(withEvent, "extraevent", "Port", "exactly one publish(Antrag_widerrufen)");
    }

    @Test
    void a_type_of_the_domain_without_a_role_is_found() throws IOException {
        assertFinding(read(), "norole", "Role", "Ohne_Rolle");
    }

    @Test
    void the_publisher_of_spring_outside_the_adapter_is_found() throws IOException {
        assertFinding(read(), "publisher", "Dependencies", "ApplicationEventPublisher");
    }

    @Test
    void a_handler_called_past_the_application_service_is_found() throws IOException {
        assertFinding(read(), "bypass", "Dependencies", "not by Vorbei");
    }

    @Test
    void the_port_in_the_wrong_place_is_found() throws IOException {
        assertFinding(read(), "bypass", "Dependencies", "depend on DomainEvents");
    }

    @Test
    void a_decider_that_holds_the_port_is_found() throws IOException {
        assertFinding(read(), "portindomain", "Dependencies", "not Lauscher");
    }

    @Test
    void a_use_case_that_does_not_send_the_returned_event_is_found() throws IOException {
        String model =
                mutate(
                                "  - name: Prüfung\n    kind: service\n",
                                "  - name: Prüfung\n    kind: service\n  - name: Rücknahme\n    kind: service\n")
                        .replace(
                                "\nevents:\n",
                                """

                                  - name: Antrag zurücknehmen
                                    handledBy: Rücknahme
                                    emits: [Antrag geprüft]
                                    payload:
                                      - { name: antragsnummer, type: Antragsnummer }

                                events:
                                """);
        assertFinding(
                model,
                "silent",
                "Decider → event",
                "never calls DomainEvents.publish(Antrag_geprüft), which the handler returns");
    }

    @Test
    void a_second_application_service_for_a_command_is_found() throws IOException {
        assertFinding(read(), "seconduse", "Command ↔ application service", "found 2");
    }

    @Test
    void a_command_as_a_type_is_found() throws IOException {
        assertFinding(read(), "commandtype", "Role", "not a type");
    }

    @Test
    void a_command_without_a_use_case_is_found() throws IOException {
        assertFinding(
                mutate("name: Antrag einreichen", "name: Antrag zurückziehen"),
                null,
                "Elements",
                "Antrag_zurückziehen");
    }

    @Test
    void a_use_case_that_the_model_does_not_know_is_found() throws IOException {
        assertFinding(
                mutate("name: Antrag einreichen", "name: Antrag zurückziehen"),
                null,
                "Elements",
                "no command 'Antrag einreichen'");
    }

    @Test
    void a_domain_service_that_makes_an_aggregate_is_found() throws IOException {
        assertFinding(read(), "serviceaccess", "Dependencies", "repository port");
    }

    @Test
    void a_handler_without_the_listener_of_the_outbox_is_found() throws IOException {
        assertFinding(read(), "nolistener", "Event handler", "ApplicationModuleListener");
    }

    // ---- Helpers ----------------------------------------------------------------------------

    private static String read() throws IOException {
        return Files.readString(MODEL);
    }

    /** The model with the first occurrence of the text replaced; fails if there is none. */
    private static String mutate(String old, String replacement) throws IOException {
        String model = read();
        assertThat(model).as("the change must find its text: %s", old).contains(old);
        return model.replaceFirst(
                Pattern.quote(old), java.util.regex.Matcher.quoteReplacement(replacement));
    }

    @Test
    void an_event_that_holds_a_type_of_the_domain_is_found() throws IOException {
        assertFinding(read(), "domaindep", "Events", "the events ring knows no other ring");
    }

    @Test
    void an_event_in_the_domain_ring_is_found() throws IOException {
        assertFinding(read(), "domainevent", "Events", "belongs in the ring events");
    }

    // ---- Entry points: actor, ui and usedBy need an endpoint and a frontend --------------------

    @Test
    void an_actor_without_a_ui_is_found() throws IOException {
        assertFinding(
                mutate("    ui: Antragsformular\n", ""),
                null,
                "Entry points",
                "has an actor (Versicherter) but no ui");
    }

    @Test
    void a_command_with_an_actor_that_no_endpoint_calls_is_found() throws IOException {
        assertFinding(
                mutate(
                        "  - name: Antrag prüfen\n",
                        "  - name: Antrag prüfen\n    actor: Prüfer\n    ui: Prüfliste\n"),
                null,
                "Entry points",
                "a method of a @RestController in the ring web calls");
    }

    @Test
    void an_endpoint_for_a_command_without_actor_and_ui_is_found() throws IOException {
        assertFinding(
                mutate("    actor: Versicherter\n    ui: Antragsformular\n", ""),
                null,
                "Entry points",
                "the model gives the command no actor and no ui");
    }

    @Test
    void a_read_model_with_usedBy_and_no_ui_is_found() throws IOException {
        assertFinding(
                mutate("    ui: Antragsliste\n", ""),
                null,
                "Entry points",
                "is used by [Sachbearbeiter] but has no ui");
    }

    @Test
    void an_endpoint_that_reads_a_read_model_without_usedBy_is_found() throws IOException {
        assertFinding(
                mutate("    usedBy: [Sachbearbeiter]\n    ui: Antragsliste\n", ""),
                null,
                "Entry points",
                "the model gives it no usedBy");
    }

    @Test
    void a_ui_the_frontend_does_not_have_is_found() throws IOException {
        assertThat(checkFrontend(appSource().replace("data-ui=\"Antragsformular\"", "")))
                .anySatisfy(v -> {
                    assertThat(v.check()).isEqualTo("Entry points");
                    assertThat(v.toString()).contains("data-ui=\"Antragsformular\"");
                });
    }

    @Test
    void an_endpoint_the_frontend_does_not_use_is_found() throws IOException {
        assertThat(
                        checkFrontend(
                                appSource()
                                        .replace(
                                                "paths['/api/claims/{number}/submission']['post']",
                                                "paths['/api/claims/open']['get']")))
                .anySatisfy(v -> {
                    assertThat(v.check()).isEqualTo("Entry points");
                    assertThat(v.toString())
                            .contains(
                                    "does not use the endpoint POST /api/claims/{number}/submission");
                });
    }

    @Test
    void a_missing_frontend_is_found() throws IOException {
        assertThat(check(read(), null, "Leistungsantrag.yaml", temp.resolve("nowhere")))
                .anySatisfy(v -> assertThat(v.check()).isEqualTo("Entry points"));
    }

    private static String appSource() throws IOException {
        return Files.readString(FRONTEND.resolve("App.tsx"));
    }

    private List<Violation> checkFrontend(String app) throws IOException {
        Path directory = Files.createDirectories(temp.resolve("frontend"));
        Files.writeString(directory.resolve("App.tsx"), app);
        return check(read(), null, "Leistungsantrag.yaml", directory);
    }

    private void assertFinding(String model, String brokenPackage, String check, String text)
            throws IOException {
        List<Violation> found = check(model, brokenPackage);
        assertThat(found)
                .as("findings of the gate")
                .anySatisfy(v -> {
                    assertThat(v.check()).isEqualTo(check);
                    assertThat(v.toString()).contains(text);
                });
    }

    private List<Violation> check(String model, String brokenPackage) throws IOException {
        return check(model, brokenPackage, "Leistungsantrag.yaml");
    }

    private List<Violation> check(String model, String brokenPackage, String fileName)
            throws IOException {
        return check(model, brokenPackage, fileName, FRONTEND);
    }

    private List<Violation> check(
            String model, String brokenPackage, String fileName, Path frontend) throws IOException {
        Path file = temp.resolve(fileName);
        Files.writeString(file, model);
        JavaClasses classes = classes(brokenPackage);
        return Gate.check(file, FIXTURES, BASE, classes, classes, List.of(), frontend);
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
