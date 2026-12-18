package de.fourteen.architecture;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;

/**
 * The glossaries of the ubiquitous language. The technical terms in English ({@code
 * glossar/technisch-en.txt}) hold for the whole product. The domain terms in German ({@code
 * glossar/fachlich-<context>.txt}) hold for one bounded context: a term of another context is not
 * known here until this context lists it too, with its own explanation. One term per line: {@code
 * term: explanation}, the term in lower case, {@code #} starts a comment line. The explanation is
 * required for a domain term.
 *
 * <p>A name is split into words (at {@code _}, at a change from lower to upper case, at digits).
 * Every word must be known: a technical word as it is (or in the plural), a German word as a term
 * of the domain glossary or as a composition of such terms, with the linking sounds of German
 * between them ({@code Erinnerung + s + ziel}, {@code Notiz + en + zahl}).
 */
final class Glossary {

    private static final Pattern PARTS = Pattern.compile("[_$.]+");
    private static final Pattern WORDS =
            Pattern.compile(
                    "(?<=[a-zäöüß])(?=[A-ZÄÖÜ])"
                            + "|(?<=[A-ZÄÖÜ])(?=[A-ZÄÖÜ][a-zäöüß])"
                            + "|(?<=\\D)(?=\\d)|(?<=\\d)(?=\\D)");

    /** What a German word may have after its last term: the plural and the dative. */
    private static final List<String> ENDINGS = List.of("", "n", "en", "e", "se");

    private static final List<String> LINKS = List.of("", "s", "n", "en", "es", "e", "er", "ns");

    private final Map<String, String> domain;
    private final Set<String> technical;

    Glossary(Map<String, String> domain, Set<String> technical) {
        this.domain = domain;
        this.technical = technical;
    }

    /** The glossary of a bounded context: its domain terms and the technical ones. */
    static Glossary forContext(String context) {
        return new Glossary(read("glossar/fachlich-" + context + ".txt"), technicalTerms());
    }

    /** For the code that belongs to no context (the application, the configuration). */
    static Glossary withoutDomain() {
        return new Glossary(Map.of(), technicalTerms());
    }

    private static Set<String> technicalTerms() {
        return read("glossar/technisch-en.txt").keySet();
    }

    /** The terms of a glossary file with their explanations (empty when there is none). */
    static Map<String, String> read(String resource) {
        try (InputStream in = Glossary.class.getClassLoader().getResourceAsStream(resource)) {
            if (in == null) {
                throw new IllegalStateException("glossary not found: " + resource);
            }
            Map<String, String> terms = new TreeMap<>();
            String text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            for (String line : (Iterable<String>) text.lines()::iterator) {
                if (line.isBlank() || line.startsWith("#")) {
                    continue;
                }
                int colon = line.indexOf(':');
                String term = (colon < 0 ? line : line.substring(0, colon)).strip();
                String explanation = colon < 0 ? "" : line.substring(colon + 1).strip();
                terms.put(term.toLowerCase(Locale.ROOT), explanation);
            }
            return terms;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    Map<String, String> domainTerms() {
        return domain;
    }

    /** The words of a name in lower case: {@code Erinnerung_geplant}, {@code jdbcUrl}. */
    static List<String> words(String name) {
        List<String> words = new ArrayList<>();
        for (String part : PARTS.split(name)) {
            for (String word : WORDS.split(part)) {
                if (!word.isEmpty() && !word.chars().allMatch(Character::isDigit)) {
                    words.add(word.toLowerCase(Locale.ROOT));
                }
            }
        }
        return words;
    }

    /** The words of the name that are in neither glossary. */
    List<String> unknownWords(String name) {
        return words(name).stream().filter(w -> !known(w)).toList();
    }

    boolean known(String word) {
        return technical.contains(word)
                || (word.endsWith("s") && technical.contains(word.substring(0, word.length() - 1)))
                || (word.endsWith("es") && technical.contains(word.substring(0, word.length() - 2)))
                || composition(word);
    }

    private boolean composition(String rest) {
        for (String term : domain.keySet()) {
            if (rest.startsWith(term)) {
                String after = rest.substring(term.length());
                if (ENDINGS.contains(after)) {
                    return true;
                }
                for (String link : LINKS) {
                    if (after.startsWith(link) && composition(after.substring(link.length()))) {
                        return true;
                    }
                }
            }
        }
        return false;
    }
}
