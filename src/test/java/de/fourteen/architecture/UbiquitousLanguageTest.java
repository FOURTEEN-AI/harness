package de.fourteen.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * The ubiquitous language: every name we give in the production code (packages, classes, methods,
 * fields, parameters) consists of known words. A domain term is German and must be in {@code
 * glossar/fachlich-de.txt}, a technical term is English and must be in {@code
 * glossar/technisch-en.txt}; compositions of known terms are known ({@link Glossary}). So
 * "Reminder" fails: it is the English word for a domain term, and it is in neither list.
 *
 * <p>Not checked: names a framework or the JDK dictates (a method that overrides one of a type
 * outside {@code de.fourteen}), local variables (the byte code does not have them), the tests.
 * Parameter names need {@code -parameters}, which the build sets.
 */
class UbiquitousLanguageTest {

    private static JavaClasses production(String packageName) {
        return new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages(packageName);
    }

    private static boolean inAContext(String location) {
        return Contexts.names().stream()
                .anyMatch(c -> location.contains("/de/fourteen/notes/" + c + "/"));
    }

    private static final String ROOT = "de.fourteen";

    static List<String> contexts() {
        return Contexts.names();
    }

    @ParameterizedTest
    @MethodSource("contexts")
    void every_name_of_a_context_consists_of_known_words(String context) {
        JavaClasses classes = production(Contexts.packageOf(context));
        assertThat(classes.size()).isGreaterThan(10);
        assertThat(NameViolations.of(classes, Glossary.forContext(context)))
                .as(
                        "names of %s with a word that is in neither glossary. A German domain"
                                + " term belongs in the code (rename the English name); a missing"
                                + " German term goes with its explanation into"
                                + " src/test/resources/glossar/fachlich-%s.txt, a missing"
                                + " technical English term into technisch-en.txt",
                        context, context)
                .isEmpty();
    }

    @Test
    void the_code_outside_the_contexts_uses_technical_words_only() {
        JavaClasses classes =
                new ClassFileImporter()
                        .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                        .withImportOption(location -> !inAContext(location.asURI().toString()))
                        .importPackages(ROOT);
        assertThat(classes.size()).isGreaterThan(2);
        assertThat(NameViolations.of(classes, Glossary.withoutDomain())).isEmpty();
    }

    @ParameterizedTest
    @MethodSource("contexts")
    void every_domain_term_of_a_context_is_explained(String context) {
        Map<String, String> terms = Glossary.forContext(context).domainTerms();
        assertThat(terms).isNotEmpty();
        assertThat(terms.entrySet())
                .as("terms of fachlich-%s.txt without an explanation", context)
                .allSatisfy(e -> assertThat(e.getValue()).as(e.getKey()).isNotBlank());
    }

    @Test
    void the_check_finds_the_english_name_of_a_domain_term() {
        Glossary glossary =
                new Glossary(
                        Map.of("erinnerung", "x", "ziel", "x", "notiz", "x", "planen", "x"),
                        Set.of("id"));
        JavaClasses fixture = new ClassFileImporter().importPackages("de.fourteen.fixture.sprache");
        assertThat(NameViolations.of(fixture, glossary))
                .anyMatch(
                        v -> v.contains("class ReminderPlaner") && v.contains("[reminder, planer]"))
                .anyMatch(v -> v.contains("planReminder") && v.contains("reminder"))
                .anyMatch(v -> v.contains("dueAt") && v.contains("[due, at]"))
                .noneMatch(v -> v.contains("class ErinnerungPlanen"))
                .noneMatch(v -> v.contains("class Erinnerungsziel"));
    }

    @Test
    void a_term_of_another_context_is_not_known_without_its_own_entry() {
        Glossary erinnerungen = new Glossary(Map.of("erinnerung", "x"), Set.of());
        assertThat(erinnerungen.unknownWords("NotizId")).containsExactly("notiz", "id");
    }

    @Test
    void words_are_split_at_underscores_case_changes_and_digits() {
        assertThat(Glossary.words("Erinnerung_geplant")).containsExactly("erinnerung", "geplant");
        assertThat(Glossary.words("jdbcUrl2")).containsExactly("jdbc", "url");
        assertThat(Glossary.words("HTTPServer")).containsExactly("http", "server");
        assertThat(Glossary.words("MAX_LENGTH")).containsExactly("max", "length");
    }

    @Test
    void a_german_composition_of_known_terms_is_known() {
        Glossary glossary =
                new Glossary(
                        Map.of("erinnerung", "x", "ziel", "x", "notiz", "x", "zahl", "x"),
                        Set.of("controller"));
        assertThat(glossary.unknownWords("ErinnerungszielController")).isEmpty();
        assertThat(glossary.unknownWords("Notizenzahl")).isEmpty();
        assertThat(glossary.unknownWords("Controllers")).isEmpty();
        assertThat(glossary.unknownWords("ReminderController")).containsExactly("reminder");
        assertThat(glossary.unknownWords("Erinnerungsfoo")).containsExactly("erinnerungsfoo");
    }
}
