package de.fourteen.notes;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.dataformat.yaml.YAMLMapper;

/**
 * Every key of application.yml is a property that the libraries on the classpath know (their
 * META-INF/spring-configuration-metadata.json). Spring ignores a key it does not know, so a typo
 * such as {@code hikary} would switch the setting off without a message. Names are compared the way
 * Spring binds them: case, dashes and underscores do not count. A key below a map property ({@code
 * logging.level.*}) is free.
 */
class ApplicationYamlTest {

    private static final Path APPLICATION_YAML = Path.of("src/main/resources/application.yml");

    @Test
    void every_key_of_application_yml_is_a_known_property() throws IOException {
        assertThat(unknownKeys(Files.readString(APPLICATION_YAML))).isEmpty();
    }

    @Test
    void finds_a_misspelled_key() {
        assertThat(unknownKeys("spring:\n  datasource:\n    hikary:\n      maximum-pool-size: 3\n"))
                .containsExactly("spring.datasource.hikary.maximum-pool-size");
    }

    @Test
    void accepts_other_spellings_of_a_known_key_and_keys_below_a_map() {
        assertThat(
                        unknownKeys(
                                """
                                spring:
                                  datasource:
                                    hikari:
                                      maximumPoolSize: 3
                                logging:
                                  level:
                                    de.fourteen: debug
                                """))
                .isEmpty();
    }

    private static List<String> unknownKeys(String yaml) {
        Metadata metadata = Metadata.ofClasspath();
        List<String> unknown = new ArrayList<>();
        for (String key : leafKeys(YAMLMapper.builder().build().readTree(yaml), "")) {
            if (!metadata.knows(key)) {
                unknown.add(key);
            }
        }
        return unknown;
    }

    private static List<String> leafKeys(JsonNode node, String path) {
        if (!node.isObject() || node.isEmpty()) {
            return new ArrayList<>(List.of(path));
        }
        List<String> keys = new ArrayList<>();
        for (Map.Entry<String, JsonNode> entry : node.properties()) {
            keys.addAll(
                    leafKeys(
                            entry.getValue(),
                            path.isEmpty() ? entry.getKey() : path + "." + entry.getKey()));
        }
        return keys;
    }

    private record Metadata(Set<String> properties, Set<String> maps) {

        static Metadata ofClasspath() {
            Set<String> properties = new HashSet<>();
            Set<String> maps = new HashSet<>();
            JsonMapper json = JsonMapper.builder().build();
            for (String file :
                    List.of(
                            "META-INF/spring-configuration-metadata.json",
                            "META-INF/additional-spring-configuration-metadata.json")) {
                try {
                    for (URL url :
                            Collections.list(
                                    ApplicationYamlTest.class
                                            .getClassLoader()
                                            .getResources(file))) {
                        for (JsonNode property :
                                json.readTree(url.openStream()).path("properties")) {
                            String name = normalize(property.path("name").asString());
                            properties.add(name);
                            if (property.path("type").asString().startsWith("java.util.Map")) {
                                maps.add(name);
                            }
                        }
                    }
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            }
            return new Metadata(properties, maps);
        }

        boolean knows(String key) {
            String name = normalize(key);
            return properties.contains(name)
                    || maps.stream()
                            .anyMatch(map -> name.startsWith(map) && name.length() > map.length());
        }

        private static String normalize(String name) {
            return name.replaceAll("[^A-Za-z0-9]", "").toLowerCase(java.util.Locale.ROOT);
        }
    }
}
